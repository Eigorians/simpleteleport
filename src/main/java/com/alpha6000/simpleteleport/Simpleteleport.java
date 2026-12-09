package com.alpha6000.simpleteleport;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class Simpleteleport extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final String ADMIN_PERMISSION = "simpleteleport.admin";
    static final int MAX_TELEPORT_SLOTS = 5;
    static final int MAX_NAME_LENGTH = 64;
    static final int SPAWN_TARGET = 0;
    static final int HOME_TARGET = -2;

    private final Map<UUID, Long> cooldownUntil = new HashMap<>();
    private final Map<UUID, PendingTeleport> pendingTeleports = new HashMap<>();

    private File dataFile;
    private FileConfiguration dataConfig;
    private TeleportBooks teleportBooks;

    TeleportBooks teleportBooks() {
        return teleportBooks;
    }
    private Stands stands;
    private PersonalMenu menu;
    private Requests requests;

    private int cooldownSeconds;
    private int warmupSeconds;
    private int enabledTeleportSlots;
    private WorldRules worldRules;
    private PointMarkers pointMarkers;
    /** Dynmap, when installed; null otherwise. */
    private MapIcons mapIcons;
    /** Countdown for a shared teleport started in a world where /stp is not allowed. */
    private static final int SHARED_WARMUP_SECONDS = 3;
    /** Blocks a player may move during the countdown before it is cancelled. */
    private static final int MAX_WARMUP_MOVE = 3;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        loadData();
        worldRules = new WorldRules(this);
        getServer().getPluginManager().registerEvents(worldRules, this);
        reloadSettings();
        teleportBooks = new TeleportBooks(this);
        requests = new Requests(this);
        teleportBooks.setEditor(new Editor(this, teleportBooks, requests, this::teleportImmediately));
        stands = new Stands(this, teleportBooks);
        Spots.startMarkers(this, teleportBooks);
        refreshGroundIcons();
        // Checked here so DynmapBridge (which needs Dynmap's classes) is only loaded when Dynmap is installed.
        if (getServer().getPluginManager().getPlugin("dynmap") != null) {
            mapIcons = DynmapBridge.start(this, teleportBooks);
        }
        pointMarkers = new PointMarkers(this, teleportBooks, () -> mapIcons);
        getServer().getPluginManager().registerEvents(pointMarkers, this);
        getServer().getPluginManager().registerEvents(stands, this);
        menu = new PersonalMenu(this);
        getServer().getPluginManager().registerEvents(new LegacyItems(this), this);
        getServer().getPluginManager().registerEvents(menu, this);

        PluginCommand stpCommand = getCommand("stp");
        if (stpCommand != null) {
            stpCommand.setExecutor(this);
            stpCommand.setTabCompleter(this);
        }

        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        if (pointMarkers != null) {
            pointMarkers.removeAll();
        }
        for (PendingTeleport pendingTeleport : pendingTeleports.values()) {
            pendingTeleport.cancel();
        }
        pendingTeleports.clear();
        saveData();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("help")) {
            sendHelp(sender);
            return true;
        }
        if (sub.equals("admin")) {
            return handleAdminCommand(sender, args);
        }

        if (!(sender instanceof Player player)) {
            Msg.error(sender, "このコマンドはプレイヤーのみ使用できます。");
            return true;
        }
        rememberPlayer(player);

        // Run by the clickable links in teleport books; not meant to be typed.
        if (sub.equals("warp")) {
            return teleportBooks.teleport(player, args, this::teleportShared);
        }

        // Like the shared teleport, the lobby works from every world.
        if (sub.equals("lobby")) {
            teleportToLobby(player);
            return true;
        }
        if (sub.equals("event")) {
            teleportToEvent(player);
            return true;
        }

        // The menu itself opens anywhere, so the shared teleport is always reachable.
        if (!sub.isEmpty() && !isUsableWorld(player.getWorld())) {
            Msg.error(player, "このワールドでは個人テレポートを使えません。/stp から共有テレポートは使えます。");
            return true;
        }

        switch (sub) {
            case "" -> menu.open(player, player.getUniqueId(), player.getName(), false);
            case "tp" -> {
                if (args.length < 2) {
                    Msg.usage(player, "/stp tp <" + slotRange() + "|home|spawn>");
                } else {
                    teleportToTarget(player, args[1]);
                }
            }
            case "set" -> handleSetCommand(player, args);
            case "delete" -> handleDeleteCommand(player, args);
            case "list" -> handleListCommand(player);
            // Shortcut: /stp 1, /stp home, /stp spawn
            default -> teleportToTarget(player, args[0]);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            List<String> suggestions = new ArrayList<>(List.of("help", "tp", "lobby", "event", "set", "delete", "list"));
            if (hasAdminPermission(sender)) {
                suggestions.add("admin");
            }
            return matching(suggestions, args[0]);
        }

        if (args.length == 2) {
            switch (sub) {
                case "tp" -> {
                    List<String> targets = new ArrayList<>(slotNumbers());
                    targets.add("home");
                    targets.add("spawn");
                    return matching(targets, args[1]);
                }
                case "set", "delete" -> {
                    return matching(slotNumbers(), args[1]);
                }
                default -> {
                }
            }
        }

        if (args.length == 3 && sub.equals("set")) {
            return List.of("[名前]");
        }

        if (sub.equals("admin") && hasAdminPermission(sender)) {
            return completeAdmin(args);
        }
        return Collections.emptyList();
    }

    private List<String> completeAdmin(String[] args) {
        if (args.length == 2) {
            return matching(List.of("point", "book", "stand", "lobby", "event", "player", "world", "reload"), args[1]);
        }
        String target = args[1].toLowerCase(Locale.ROOT);
        String last = args[args.length - 1];
        switch (target) {
            case "point" -> {
                if (args.length == 3) {
                    return matching(List.of("add", "remove", "list"), last);
                }
                if (args.length == 4) {
                    return matching(quoted(teleportBooks.groups()), last);
                }
                if (args.length == 5 && args[2].equalsIgnoreCase("remove")) {
                    return matching(quoted(teleportBooks.names(unquote(args[3]))), last);
                }
                if (args.length == 5 && args[2].equalsIgnoreCase("add")) {
                    return List.of("<名前>");
                }
            }
            case "book" -> {
                if (args.length == 3) {
                    return matching(quoted(teleportBooks.groups()), last);
                }
            }
            case "player" -> {
                if (args.length == 3) {
                    return matching(knownPlayerNames(), last);
                }
            }
            default -> {
            }
        }
        return Collections.emptyList();
    }

    private boolean handleAdminCommand(CommandSender sender, String[] args) {
        if (!hasAdminPermission(sender)) {
            Msg.error(sender, "このコマンドを実行する権限がありません。");
            return true;
        }

        String target = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT);
        switch (target) {
            case "reload" -> handleReload(sender);
            case "point" -> teleportBooks.point(sender, args);
            case "book" -> teleportBooks.book(sender, args);
            case "stand" -> stands.give(sender);
            case "lobby" -> handleSetLobby(sender);
            case "event" -> handleAdminEvent(sender, args);
            case "player" -> handleAdminPlayer(sender, args);
            case "world" -> worldRules.command(sender, args);
            default -> sendAdminHelp(sender);
        }
        return true;
    }

    private void handleReload(CommandSender sender) {
        reloadConfig();
        reloadSettings();
        List<String> failed = new ArrayList<>();
        if (!reloadData()) {
            failed.add("data.yml");
        } else {
            refreshGroundIcons();
            if (mapIcons != null) {
                mapIcons.reloadIcons();
            }
        }
        if (!teleportBooks.reload()) {
            failed.add("books.yml");
        }
        if (!requests.reload()) {
            failed.add("requests.yml");
        }
        if (!worldRules.reload()) {
            failed.add("worlds.yml");
        }
        if (failed.isEmpty()) {
            Msg.ok(sender, "config.yml / data.yml / books.yml / requests.yml / worlds.yml をリロードしました。");
        } else {
            Msg.error(sender, String.join(", ", failed)
                    + " の読み込みに失敗したため、以前の内容を維持しました。サーバーログを確認してください。");
        }
    }

    private void handleAdminPlayer(CommandSender sender, String[] args) {
        if (!(sender instanceof Player admin)) {
            Msg.error(sender, "プレイヤーから実行してください。");
            return;
        }
        if (args.length < 3) {
            Msg.usage(admin, "/stp admin player <プレイヤー名>");
            return;
        }

        UUID targetId = findKnownPlayerId(args[2]);
        if (targetId == null) {
            Msg.error(admin, "保存済みデータ内にそのプレイヤーが見つかりません。");
            return;
        }

        String targetName = storedPlayerName(targetId, args[2]);
        menu.open(admin, targetId, targetName, true);
        Msg.info(admin, targetName + " のGUIを開きました。");
    }

    private void sendHelp(CommandSender sender) {
        String range = slotRange();
        sender.sendMessage(ChatColor.AQUA + "==== Simple Teleport ====");
        helpLine(sender, ChatColor.YELLOW, "/stp", "テレポートGUIを開く");
        helpLine(sender, ChatColor.YELLOW, "/stp tp <" + range + "|home|spawn>", "テレポートする（/stp 1 などの省略形も可）");
        helpLine(sender, ChatColor.YELLOW, "/stp lobby", "ロビーへテレポートする（どのワールドからでも）");
        helpLine(sender, ChatColor.YELLOW, "/stp event", "開催中のイベント地へテレポートする");
        helpLine(sender, ChatColor.YELLOW, "/stp set <" + range + "> [名前]", "現在地をスロットに登録する");
        helpLine(sender, ChatColor.YELLOW, "/stp delete <" + range + ">", "スロットの登録を削除する");
        helpLine(sender, ChatColor.YELLOW, "/stp list", "登録したスロットの一覧");
        if (hasAdminPermission(sender)) {
            sendAdminHelp(sender);
        }
    }

    private void sendAdminHelp(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "---- 管理者 ----");
        helpLine(sender, ChatColor.GOLD, "/stp admin point add <グループ> <名前>", "現在地を共有地点に追加（同名は上書き）");
        helpLine(sender, ChatColor.GOLD, "/stp admin point remove <グループ> <名前>", "共有地点を削除");
        helpLine(sender, ChatColor.GOLD, "/stp admin point list [グループ]", "共有地点の一覧");
        helpLine(sender, ChatColor.GOLD, "/stp admin book [グループ]", "テレポート本をもらう（省略で全グループの目次付き）");
        helpLine(sender, ChatColor.GOLD, "/stp admin stand", "置くと全グループの行き先一覧になる書見台をもらう");
        helpLine(sender, ChatColor.GOLD, "/stp admin lobby", "現在地をロビーに設定する");
        helpLine(sender, ChatColor.GOLD, "/stp admin event <日数> [名前]", "現在地をイベント地にする（今日から日数分）");
        helpLine(sender, ChatColor.GOLD, "/stp admin event end", "イベント地を終了する");
        helpLine(sender, ChatColor.GOLD, "/stp admin player <プレイヤー名>", "そのプレイヤーのGUIを開く");
        helpLine(sender, ChatColor.GOLD, "/stp admin world", "ワールドごとの許可・禁止を編集（GUI）");
        helpLine(sender, ChatColor.GOLD, "/stp admin reload", "設定とデータを読み直す");
        sender.sendMessage(ChatColor.GRAY + "空白を含む名前は \"...\" で囲んでください。");
    }

    private void helpLine(CommandSender sender, ChatColor color, String usage, String description) {
        sender.sendMessage(color + usage + ChatColor.GRAY + " - " + description);
    }

    private void teleportToTarget(Player player, String rawTarget) {
        if (rawTarget.equalsIgnoreCase("home")) {
            teleportToRespawn(player);
            return;
        }
        if (rawTarget.equalsIgnoreCase("spawn")) {
            requestTeleport(player, initialSpawnLocation(), "初期スポーン");
            return;
        }

        int slot = parseSlot(rawTarget);
        if (!isEnabledSlot(slot)) {
            Msg.usage(player, "/stp help で使い方を確認できます。");
            return;
        }

        TeleportEntry entry = loadTeleportSlot(player.getUniqueId(), slot);
        if (entry == null) {
            Msg.error(player, "そのスロットは未登録、またはワールドが見つかりません。");
            return;
        }
        requestTeleport(player, entry.location(), entry.name());
    }

    private void handleSetCommand(Player player, String[] args) {
        int slot = args.length < 2 ? -1 : parseSlot(args[1]);
        if (!isEnabledSlot(slot)) {
            Msg.usage(player, "/stp set <" + slotRange() + "> [名前]");
            return;
        }

        if (!isDestinationWorld(player.getWorld())) {
            Msg.error(player, "このワールドはテレポート先として登録できません。");
            return;
        }

        List<String> words = TeleportBooks.parseArguments(args, 2);
        if (words == null) {
            Msg.error(player, "引用符 \" が閉じられていません。");
            return;
        }
        String name = words.isEmpty() ? storedSlotName(player.getUniqueId(), slot) : String.join(" ", words);
        if (name.length() > MAX_NAME_LENGTH) {
            Msg.error(player, "名前は" + MAX_NAME_LENGTH + "文字以内にしてください。");
            return;
        }

        saveTeleportSlot(player.getUniqueId(), player.getName(), slot, name, player.getLocation());
        Msg.ok(player, "スロット " + slot + " に「" + name + "」を登録しました。");
    }

    private void handleDeleteCommand(Player player, String[] args) {
        int slot = args.length < 2 ? -1 : parseSlot(args[1]);
        if (!isEnabledSlot(slot)) {
            Msg.usage(player, "/stp delete <" + slotRange() + ">");
            return;
        }
        if (!isSlotRegistered(player.getUniqueId(), slot)) {
            Msg.error(player, "スロット " + slot + " は未登録です。");
            return;
        }

        String name = storedSlotName(player.getUniqueId(), slot);
        deleteTeleportSlot(player.getUniqueId(), slot);
        Msg.warn(player, "スロット " + slot + "「" + name + "」を削除しました。");
    }

    private void handleListCommand(Player player) {
        UUID playerId = player.getUniqueId();
        player.sendMessage(ChatColor.AQUA + "==== 登録スロット ====");
        for (int slot = 1; slot <= enabledTeleportSlots; slot++) {
            String line;
            if (!isSlotRegistered(playerId, slot)) {
                line = ChatColor.DARK_GRAY + "未登録";
            } else {
                TeleportEntry entry = loadTeleportSlot(playerId, slot);
                line = entry == null
                        ? ChatColor.RED + storedSlotName(playerId, slot) + ChatColor.GRAY
                                + " （ワールドが見つかりません: " + storedSlotWorld(playerId, slot) + "）"
                        : ChatColor.WHITE + entry.name() + ChatColor.GRAY + " （" + formatLocation(entry.location()) + "）";
            }
            player.sendMessage(ChatColor.YELLOW + String.valueOf(slot) + ". " + line);
        }
    }

    // ---- Used by PersonalMenu

    int slotCount() {
        return enabledTeleportSlots;
    }

    int warmupSeconds() {
        return warmupSeconds;
    }

    long cooldownRemainingSeconds(UUID playerId) {
        long remaining = cooldownUntil.getOrDefault(playerId, 0L) - System.currentTimeMillis();
        return remaining <= 0 ? 0 : (remaining + 999L) / 1000L;
    }

    void renameTeleportSlot(UUID ownerId, int slot, String name) {
        dataConfig.set(playerPath(ownerId) + ".slots." + slot + ".name", name);
        saveData();
    }

    /** The icon chosen for the slot, or null to pick one from its world. */
    Material slotIcon(UUID ownerId, int slot) {
        String raw = dataConfig.getString(playerPath(ownerId) + ".slots." + slot + ".icon");
        Material material = raw == null ? null : Material.matchMaterial(raw);
        return material != null && material.isItem() ? material : null;
    }

    /** The block the slot was registered on, or null if unknown or not an item. */
    Material slotGround(UUID ownerId, int slot) {
        String raw = dataConfig.getString(playerPath(ownerId) + ".slots." + slot + ".ground");
        Material material = raw == null ? null : Material.matchMaterial(raw);
        return material != null && material.isItem() ? material : null;
    }

    /**
     * The block at the feet (a carpet, slab, snow layer...), or the one below when the feet are in
     * air (or something with no item, like water). Null when neither makes an icon.
     */
    private static Material groundBlock(Location location) {
        Material atFeet = location.getBlock().getType();
        if (atFeet.isItem() && !atFeet.isAir()) {
            return atFeet;
        }
        Material below = location.clone().subtract(0, 1, 0).getBlock().getType();
        return below.isItem() && !below.isAir() ? below : null;
    }

    void setSlotIcon(UUID ownerId, int slot, Material icon) {
        dataConfig.set(playerPath(ownerId) + ".slots." + slot + ".icon",
                icon == null ? null : icon.getKey().getKey());
        saveData();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        rememberPlayer(player);
        saveData();

        // A couple of seconds later, so the notice is not buried under the join messages.
        Bukkit.getScheduler().runTaskLater(this, () -> {
            int pending = requests.count();
            if (pending > 0 && player.isOnline() && Editor.canEdit(player)) {
                Msg.info(player, "共有地点の登録申請が " + pending + " 件あります（スタンドの本の「申請」から確認）。");
            }
        }, 40L);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        cancelPendingTeleport(event.getPlayer(), null);
    }

    // Worlds with "void-rescue" on: void damage is cancelled and the player is sent to their
    // respawn point (bed or anchor, else the main world spawn) instead of falling to death.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVoidDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.VOID
                || !(event.getEntity() instanceof Player player)
                || !worldRules.allowed(player.getWorld(), WorldRules.Rule.VOID_RESCUE)) {
            return;
        }
        Location respawn = player.getRespawnLocation();
        if (respawn == null) {
            respawn = initialSpawnLocation();
        }
        if (respawn == null) {
            return;
        }
        event.setCancelled(true);
        player.setFallDistance(0);
        player.setVelocity(new org.bukkit.util.Vector());
        teleportImmediately(player, respawn, "リスポーン地点");
        Msg.bar(player, NamedTextColor.AQUA, "奈落に落ちたのでリスポーン地点へ戻しました");
    }

    // MONITOR + ignoreCancelled: only damage that other plugins let through cancels the warmup.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            cancelPendingTeleport(player, "ダメージを受けたためテレポートをキャンセルしました");
        }
    }



    private void reloadSettings() {
        Msg.load(getConfig());
        cooldownSeconds = Math.max(0, getConfig().getInt("teleport.cooldown-seconds", 30));
        warmupSeconds = Math.max(0, getConfig().getInt("teleport.warmup-seconds", 3));
        enabledTeleportSlots = clamp(getConfig().getInt("teleport.slot-count", MAX_TELEPORT_SLOTS), 1, MAX_TELEPORT_SLOTS);
    }

    private void loadData() {
        dataFile = new File(getDataFolder(), "data.yml");
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
    }

    /**
     * Slots without a chosen icon whose ground block is unknown (registered before it was recorded)
     * or grass get the block now under the saved spot. Chunks are loaded asynchronously.
     */
    private void refreshGroundIcons() {
        ConfigurationSection players = dataConfig.getConfigurationSection("players");
        if (players == null) {
            return;
        }
        int[] changed = {0};
        int[] pending = {0};
        for (String playerId : players.getKeys(false)) {
            ConfigurationSection slots = players.getConfigurationSection(playerId + ".slots");
            if (slots == null) {
                continue;
            }
            for (String slot : slots.getKeys(false)) {
                ConfigurationSection entry = slots.getConfigurationSection(slot);
                if (entry == null || entry.isSet("icon")) {
                    continue;
                }
                String ground = entry.getString("ground");
                if (ground != null && Material.matchMaterial(ground) != Material.GRASS_BLOCK) {
                    continue;
                }
                World world = Bukkit.getWorld(entry.getString("world", ""));
                if (world == null) {
                    continue;
                }
                Location location = new Location(world, entry.getDouble("x"), entry.getDouble("y"), entry.getDouble("z"));
                String path = "players." + playerId + ".slots." + slot + ".ground";
                pending[0]++;
                world.getChunkAtAsync(location.getBlockX() >> 4, location.getBlockZ() >> 4).thenAccept(chunk -> {
                    Material block = groundBlock(location);
                    String key = block == null ? null : block.getKey().getKey();
                    if (key != null && !key.equals(dataConfig.getString(path))) {
                        dataConfig.set(path, key);
                        changed[0]++;
                    }
                    if (--pending[0] == 0 && changed[0] > 0) {
                        saveData();
                        getLogger().info("スロットのアイコンを足元のブロックで " + changed[0] + " 件更新しました。");
                    }
                });
            }
        }
    }

    private boolean reloadData() {
        try {
            dataConfig = TeleportBooks.loadYaml(dataFile);
        } catch (IOException | InvalidConfigurationException exception) {
            getLogger().warning("data.yml の再読み込みに失敗しました: " + exception.getMessage());
            return false;
        }
        // Names of online players are only kept in memory until the next save.
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            rememberPlayer(onlinePlayer);
        }
        return true;
    }

    private void saveData() {
        if (dataConfig == null || dataFile == null) {
            return;
        }

        try {
            File parent = dataFile.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            dataConfig.save(dataFile);
        } catch (IOException exception) {
            getLogger().warning("data.yml の保存に失敗しました: " + exception.getMessage());
        }
    }







    /** The lobby set with /stp admin lobby, or null if unset or its world is not loaded. */
    Location lobbyLocation() {
        try {
            Location lobby = dataConfig.getLocation("lobby");
            return lobby != null && lobby.getWorld() != null ? lobby : null;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    /** Same rules as the shared teleport: works anywhere, counts down where /stp is not allowed. */
    void teleportToLobby(Player player) {
        Location lobby = lobbyLocation();
        if (lobby == null) {
            Msg.bar(player, NamedTextColor.RED, "ロビーが設定されていません");
            return;
        }
        teleportShared(player, lobby, "ロビー");
    }

    // ---- Event location: set by admins, open until the end of its last day

    static final int MAX_EVENT_DAYS = 60;

    /** An event location, open through {@code lastDay} (server time zone). */
    record EventSpot(String name, Location location, LocalDate lastDay) {
    }

    /** The event if one is set, its world is loaded and its last day has not passed. */
    EventSpot activeEvent() {
        EventSpot event = storedEvent();
        return event != null && !LocalDate.now().isAfter(event.lastDay()) ? event : null;
    }

    /** The stored event even if it has expired (null if none or unreadable). */
    EventSpot storedEvent() {
        try {
            Location location = dataConfig.getLocation("event.location");
            String until = dataConfig.getString("event.until");
            if (location == null || location.getWorld() == null || until == null) {
                return null;
            }
            return new EventSpot(dataConfig.getString("event.name", "イベント"), location, LocalDate.parse(until));
        } catch (IllegalArgumentException | java.time.format.DateTimeParseException exception) {
            return null;
        }
    }

    /** Sets the event at the location, open for {@code days} days counting today. */
    EventSpot setEvent(String name, Location location, int days) {
        LocalDate lastDay = LocalDate.now().plusDays(Math.max(1, Math.min(MAX_EVENT_DAYS, days)) - 1L);
        Location tidy = Spots.tidy(location);
        String label = name == null || name.isBlank() ? "イベント" : name.trim();
        dataConfig.set("event.name", label);
        dataConfig.set("event.location", tidy);
        dataConfig.set("event.until", lastDay.toString());
        saveData();
        return new EventSpot(label, tidy, lastDay);
    }

    void clearEvent() {
        dataConfig.set("event", null);
        saveData();
    }

    static String formatDay(LocalDate day) {
        return day.getMonthValue() + "月" + day.getDayOfMonth() + "日";
    }

    /** Same rules as the shared teleport: works anywhere, counts down where /stp is not allowed. */
    void teleportToEvent(Player player) {
        EventSpot event = activeEvent();
        if (event == null) {
            Msg.bar(player, NamedTextColor.RED, "開催中のイベントはありません");
            return;
        }
        teleportShared(player, event.location(), event.name());
    }

    /** /stp admin event <日数> [名前] | /stp admin event end */
    private void handleAdminEvent(CommandSender sender, String[] args) {
        if (args.length >= 3 && args[2].equalsIgnoreCase("end")) {
            clearEvent();
            Msg.ok(sender, "イベント地を終了しました。");
            return;
        }
        if (!(sender instanceof Player player)) {
            Msg.error(sender, "このコマンドはプレイヤーのみ使用できます。");
            return;
        }
        if (args.length < 3) {
            Msg.usage(sender, "/stp admin event <日数> [名前]  または  /stp admin event end");
            return;
        }
        int days;
        try {
            days = Integer.parseInt(args[2]);
        } catch (NumberFormatException exception) {
            days = 0;
        }
        if (days < 1 || days > MAX_EVENT_DAYS) {
            Msg.error(sender, "日数は 1～" + MAX_EVENT_DAYS + " で指定してください。");
            return;
        }
        String name = args.length >= 4 ? String.join(" ", Arrays.copyOfRange(args, 3, args.length)) : null;
        EventSpot event = setEvent(name, player.getLocation(), days);
        Msg.ok(player, "イベント地「" + event.name() + "」を現在地に設定しました（" + formatDay(event.lastDay()) + "まで）。");
    }

    /** Sets the lobby (block centre, facing tidied) and returns where it ended up. */
    Location setLobby(Location location) {
        Location lobby = Spots.tidy(location);
        dataConfig.set("lobby", lobby);
        saveData();
        return lobby;
    }

    private void handleSetLobby(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            Msg.error(sender, "このコマンドはプレイヤーのみ使用できます。");
            return;
        }
        Location lobby = setLobby(player.getLocation());
        Msg.ok(player, "ロビーを現在地に設定しました（" + lobby.getWorld().getName() + " x:" + lobby.getBlockX()
                + " y:" + lobby.getBlockY() + " z:" + lobby.getBlockZ() + "）。");
    }

    void teleportToRespawn(Player player) {
        Location respawnLocation = player.getRespawnLocation();
        if (respawnLocation == null) {
            Msg.error(player, "リスポーン地点が設定されていません。");
            return;
        }
        requestTeleport(player, respawnLocation, "リスポーン地点");
    }

    void requestTeleport(Player player, Location destination, String label) {
        if (destination == null || destination.getWorld() == null) {
            Msg.bar(player, NamedTextColor.RED, "テレポート先のワールドが見つかりません");
            return;
        }

        if (pendingTeleports.containsKey(player.getUniqueId())) {
            Msg.bar(player, NamedTextColor.RED, "すでにテレポート待機中です");
            return;
        }

        if (!checkCooldown(player)) {
            return;
        }

        Location target = destination.clone();
        if (warmupSeconds <= 0) {
            performTeleport(player, target, label);
            return;
        }
        startWarmup(player, target, label, warmupSeconds, true);
    }

    /** Shared points: instant where /stp is allowed, otherwise a fixed countdown (no cooldown either way). */
    private void teleportShared(Player player, Location destination, String label) {
        if (isUsableWorld(player.getWorld())) {
            teleportImmediately(player, destination, label);
            return;
        }
        if (destination == null || destination.getWorld() == null) {
            Msg.bar(player, NamedTextColor.RED, "テレポート先のワールドが見つかりません");
            return;
        }
        if (pendingTeleports.containsKey(player.getUniqueId())) {
            Msg.bar(player, NamedTextColor.RED, "すでにテレポート待機中です");
            return;
        }
        startWarmup(player, destination.clone(), label, SHARED_WARMUP_SECONDS, false);
    }

    private void startWarmup(Player player, Location target, String label, int warmupSeconds, boolean applyCooldown) {
        Msg.bar(player, NamedTextColor.YELLOW, "ダメージを受けるか、" + MAX_WARMUP_MOVE + "ブロック以上動くとキャンセル");
        Location start = player.getLocation();
        int totalTicks = warmupSeconds * 20;
        PendingTeleport pending = new PendingTeleport();
        pending.bar = TeleportEffects.countdownBar(label, warmupSeconds);
        pending.player = player;
        player.showBossBar(pending.bar);
        TeleportEffects.warmupStart(player);
        int[] elapsed = {0};
        pending.task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!player.isOnline()) {
                cancelPendingTeleport(player, null);
                return;
            }
            if (movedTooFar(start, player.getLocation())) {
                cancelPendingTeleport(player, "動きすぎたためテレポートをキャンセルしました");
                return;
            }
            int tick = ++elapsed[0];
            if (tick >= totalTicks) {
                PendingTeleport done = pendingTeleports.remove(player.getUniqueId());
                if (done != null) {
                    done.cancel();
                    performTeleport(player, target, label, applyCooldown);
                }
                return;
            }
            TeleportEffects.warmupTick(player, target, tick, totalTicks);
            if (tick % 20 == 0) {
                // The bar drops one step per second (a third each second for a 3-second countdown).
                int secondsLeft = (totalTicks - tick + 19) / 20;
                pending.bar.progress(Math.max(0f, (float) secondsLeft / warmupSeconds));
                pending.bar.name(TeleportEffects.countdownTitle(label, secondsLeft));
            }
        }, 1L, 1L);
        pendingTeleports.put(player.getUniqueId(), pending);
    }

    /** Walking around a little during the countdown is fine; wandering off cancels it. */
    private static boolean movedTooFar(Location start, Location now) {
        return !start.getWorld().equals(now.getWorld()) || start.distanceSquared(now) > MAX_WARMUP_MOVE * MAX_WARMUP_MOVE;
    }

    private boolean checkCooldown(Player player) {
        if (cooldownSeconds <= 0) {
            return true;
        }

        long now = System.currentTimeMillis();
        long until = cooldownUntil.getOrDefault(player.getUniqueId(), 0L);
        if (until <= now) {
            return true;
        }

        long remainingSeconds = Math.max(1L, (until - now + 999L) / 1000L);
        Msg.bar(player, NamedTextColor.RED, "次のテレポートまで " + remainingSeconds + " 秒待ってください");
        return false;
    }

    private void performTeleport(Player player, Location destination, String label) {
        performTeleport(player, destination, label, true);
    }

    private void teleportImmediately(Player player, Location destination, String label) {
        if (destination == null || destination.getWorld() == null) {
            Msg.bar(player, NamedTextColor.RED, "テレポート先のワールドが見つかりません");
            return;
        }
        // Prevent an earlier personal teleport from firing after the instant move.
        cancelPendingTeleport(player, null);
        performTeleport(player, destination, label, false);
    }

    private void performTeleport(Player player, Location destination, String label, boolean applyCooldown) {
        if (!player.isOnline()) {
            return;
        }

        Location from = player.getLocation();
        boolean teleported = player.teleport(destination);
        if (!teleported) {
            Msg.bar(player, NamedTextColor.RED, "テレポートに失敗しました");
            return;
        }
        TeleportEffects.departure(from);
        TeleportEffects.arrival(player, destination);

        if (applyCooldown && cooldownSeconds > 0) {
            cooldownUntil.put(player.getUniqueId(), System.currentTimeMillis() + cooldownSeconds * 1000L);
        }
        Msg.bar(player, NamedTextColor.GREEN, label + " へテレポートしました");
    }

    private void cancelPendingTeleport(Player player, String message) {
        PendingTeleport pendingTeleport = pendingTeleports.remove(player.getUniqueId());
        if (pendingTeleport == null) {
            return;
        }

        pendingTeleport.cancel();
        if (message != null && player.isOnline()) {
            Msg.bar(player, NamedTextColor.RED, message);
            TeleportEffects.cancelled(player);
        }
    }

    void saveTeleportSlot(UUID ownerId, String ownerName, int slot, String name, Location rawLocation) {
        Location location = Spots.tidy(rawLocation);
        rememberKnownPlayer(ownerId, ownerName);
        String path = playerPath(ownerId) + ".slots." + slot;
        dataConfig.set(path + ".name", name);
        dataConfig.set(path + ".world", location.getWorld().getName());
        dataConfig.set(path + ".x", location.getX());
        dataConfig.set(path + ".y", location.getY());
        dataConfig.set(path + ".z", location.getZ());
        dataConfig.set(path + ".yaw", location.getYaw());
        dataConfig.set(path + ".pitch", location.getPitch());
        Material ground = groundBlock(location);
        dataConfig.set(path + ".ground", ground == null ? null : ground.getKey().getKey());
        saveData();
    }

    TeleportEntry loadTeleportSlot(UUID ownerId, int slot) {
        String path = playerPath(ownerId) + ".slots." + slot;
        if (!dataConfig.isConfigurationSection(path)) {
            return null;
        }

        String worldName = dataConfig.getString(path + ".world");
        World world = worldName == null ? null : Bukkit.getWorld(worldName);
        if (world == null) {
            return null;
        }

        String name = dataConfig.getString(path + ".name", "登録地点 " + slot);
        Location location = new Location(
                world,
                dataConfig.getDouble(path + ".x"),
                dataConfig.getDouble(path + ".y"),
                dataConfig.getDouble(path + ".z"),
                (float) dataConfig.getDouble(path + ".yaw"),
                (float) dataConfig.getDouble(path + ".pitch")
        );
        return new TeleportEntry(name, location);
    }

    void deleteTeleportSlot(UUID ownerId, int slot) {
        dataConfig.set(playerPath(ownerId) + ".slots." + slot, null);
        saveData();
    }


    boolean isSlotRegistered(UUID ownerId, int slot) {
        return dataConfig.isConfigurationSection(playerPath(ownerId) + ".slots." + slot);
    }

    String storedSlotName(UUID ownerId, int slot) {
        return dataConfig.getString(playerPath(ownerId) + ".slots." + slot + ".name", "登録地点 " + slot);
    }

    String storedSlotWorld(UUID ownerId, int slot) {
        return dataConfig.getString(playerPath(ownerId) + ".slots." + slot + ".world", "?");
    }

    private void rememberPlayer(Player player) {
        rememberKnownPlayer(player.getUniqueId(), player.getName());
    }

    private void rememberKnownPlayer(UUID playerId, String playerName) {
        dataConfig.set(playerPath(playerId) + ".name", playerName);
    }

    private UUID findKnownPlayerId(String playerName) {
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (onlinePlayer.getName().equalsIgnoreCase(playerName)) {
                rememberPlayer(onlinePlayer);
                return onlinePlayer.getUniqueId();
            }
        }

        ConfigurationSection playersSection = dataConfig.getConfigurationSection("players");
        if (playersSection == null) {
            return null;
        }

        for (String key : playersSection.getKeys(false)) {
            String storedName = playersSection.getString(key + ".name");
            if (storedName != null && storedName.equalsIgnoreCase(playerName)) {
                try {
                    return UUID.fromString(key);
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private List<String> knownPlayerNames() {
        Set<String> names = new LinkedHashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }

        ConfigurationSection playersSection = dataConfig.getConfigurationSection("players");
        if (playersSection != null) {
            for (String key : playersSection.getKeys(false)) {
                String name = playersSection.getString(key + ".name");
                if (name != null && !name.isBlank()) {
                    names.add(name);
                }
            }
        }
        return new ArrayList<>(names);
    }

    private String storedPlayerName(UUID playerId, String fallback) {
        return dataConfig.getString(playerPath(playerId) + ".name", fallback);
    }

    private String playerPath(UUID playerId) {
        return "players." + playerId;
    }

    boolean isUsableWorld(World world) {
        return worldRules.allowed(world, WorldRules.Rule.USE);
    }

    boolean isDestinationWorld(World world) {
        return worldRules.allowed(world, WorldRules.Rule.REGISTER);
    }

    Location initialSpawnLocation() {
        World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        return world == null ? null : world.getSpawnLocation();
    }

    private int parseSlot(String rawSlot) {
        try {
            int slot = Integer.parseInt(rawSlot);
            return slot >= 1 && slot <= MAX_TELEPORT_SLOTS ? slot : -1;
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private boolean isEnabledSlot(int slot) {
        return slot >= 1 && slot <= enabledTeleportSlots;
    }

    private String slotRange() {
        return enabledTeleportSlots == 1 ? "1" : "1-" + enabledTeleportSlots;
    }

    /** Tab suggestions must be quoted when they contain spaces, matching TeleportBooks.parseArguments. */
    private static List<String> quoted(List<String> values) {
        return values.stream()
                .map(value -> value.chars().anyMatch(Character::isWhitespace) ? "\"" + value + "\"" : value)
                .collect(Collectors.toList());
    }

    private static String unquote(String raw) {
        List<String> parsed = TeleportBooks.parseArguments(new String[]{raw}, 0);
        return parsed == null || parsed.isEmpty() ? raw : parsed.get(0);
    }

    private List<String> slotNumbers() {
        List<String> numbers = new ArrayList<>();
        for (int slot = 1; slot <= enabledTeleportSlots; slot++) {
            numbers.add(String.valueOf(slot));
        }
        return numbers;
    }

    static List<String> matching(List<String> values, String token) {
        String lowerToken = token.toLowerCase(Locale.ROOT);
        return values.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(lowerToken))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
    }

    boolean hasAdminPermission(CommandSender sender) {
        return sender.isOp() || sender.hasPermission(ADMIN_PERMISSION);
    }

    private String formatLocation(Location location) {
        return location.getWorld().getName()
                + " x:" + location.getBlockX()
                + " y:" + location.getBlockY()
                + " z:" + location.getBlockZ();
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    record TeleportEntry(String name, Location location) {
    }

    private static final class PendingTeleport {
        private BukkitTask task;
        private BossBar bar;
        private Player player;

        /** Stops the countdown and removes the bar. */
        private void cancel() {
            task.cancel();
            player.hideBossBar(bar);
            TeleportEffects.warmupEnd(player);
        }
    }

}
