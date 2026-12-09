package com.alpha6000.simpleteleport.data;

import com.alpha6000.simpleteleport.util.Locations;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Each player's registered slots, and the names of players seen, kept under "players" in data.yml. */
public final class PlayerSlots implements Listener {
    public record TeleportEntry(String name, Location location) {
    }

    private final Plugin plugin;
    private final DataStore store;

    public PlayerSlots(Plugin plugin, DataStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    private FileConfiguration data() {
        return store.config();
    }

    private static String playerPath(UUID playerId) {
        return "players." + playerId;
    }

    private static String slotPath(UUID ownerId, int slot) {
        return playerPath(ownerId) + ".slots." + slot;
    }

    // ---- Slots

    public void save(UUID ownerId, String ownerName, int slot, String name, Location rawLocation) {
        Location location = Locations.tidy(rawLocation);
        rememberName(ownerId, ownerName);
        String path = slotPath(ownerId, slot);
        data().set(path + ".name", name);
        data().set(path + ".world", location.getWorld().getName());
        data().set(path + ".x", location.getX());
        data().set(path + ".y", location.getY());
        data().set(path + ".z", location.getZ());
        data().set(path + ".yaw", location.getYaw());
        data().set(path + ".pitch", location.getPitch());
        Material ground = groundBlock(location);
        data().set(path + ".ground", ground == null ? null : ground.getKey().getKey());
        store.save();
    }

    /** The slot, or null if it is not registered or its world is not loaded. */
    public TeleportEntry load(UUID ownerId, int slot) {
        String path = slotPath(ownerId, slot);
        if (!data().isConfigurationSection(path)) {
            return null;
        }
        String worldName = data().getString(path + ".world");
        World world = worldName == null ? null : Bukkit.getWorld(worldName);
        if (world == null) {
            return null;
        }
        String name = data().getString(path + ".name", "登録地点 " + slot);
        Location location = new Location(
                world,
                data().getDouble(path + ".x"),
                data().getDouble(path + ".y"),
                data().getDouble(path + ".z"),
                (float) data().getDouble(path + ".yaw"),
                (float) data().getDouble(path + ".pitch")
        );
        return new TeleportEntry(name, location);
    }

    public void delete(UUID ownerId, int slot) {
        data().set(slotPath(ownerId, slot), null);
        store.save();
    }

    public void rename(UUID ownerId, int slot, String name) {
        data().set(slotPath(ownerId, slot) + ".name", name);
        store.save();
    }

    public boolean isRegistered(UUID ownerId, int slot) {
        return data().isConfigurationSection(slotPath(ownerId, slot));
    }

    public String storedName(UUID ownerId, int slot) {
        return data().getString(slotPath(ownerId, slot) + ".name", "登録地点 " + slot);
    }

    public String storedWorld(UUID ownerId, int slot) {
        return data().getString(slotPath(ownerId, slot) + ".world", "?");
    }

    /** The icon chosen for the slot, or null to pick one from its ground or world. */
    public Material icon(UUID ownerId, int slot) {
        return itemOrNull(data().getString(slotPath(ownerId, slot) + ".icon"));
    }

    /** The block the slot was registered on, or null if unknown or not an item. */
    public Material ground(UUID ownerId, int slot) {
        return itemOrNull(data().getString(slotPath(ownerId, slot) + ".ground"));
    }

    public void setIcon(UUID ownerId, int slot, Material icon) {
        data().set(slotPath(ownerId, slot) + ".icon", icon == null ? null : icon.getKey().getKey());
        store.save();
    }

    private static Material itemOrNull(String raw) {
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

    /**
     * Slots without a chosen icon whose ground block is unknown (registered before it was recorded)
     * or grass get the block now under the saved spot. Chunks are loaded asynchronously.
     */
    public void refreshGroundIcons() {
        ConfigurationSection players = data().getConfigurationSection("players");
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
                    if (key != null && !key.equals(data().getString(path))) {
                        data().set(path, key);
                        changed[0]++;
                    }
                    if (--pending[0] == 0 && changed[0] > 0) {
                        store.save();
                        plugin.getLogger().info("スロットのアイコンを足元のブロックで " + changed[0] + " 件更新しました。");
                    }
                });
            }
        }
    }

    // ---- Player names (for /stp admin player)

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        remember(event.getPlayer());
        store.save();
    }

    /** Kept in memory until the next save. */
    public void remember(Player player) {
        rememberName(player.getUniqueId(), player.getName());
    }

    /** After a reload, names of players already online. */
    public void rememberOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            remember(player);
        }
    }

    private void rememberName(UUID playerId, String playerName) {
        data().set(playerPath(playerId) + ".name", playerName);
    }

    /** An online player by name, else one saved in data.yml; null if neither. */
    public UUID findPlayerId(String playerName) {
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (onlinePlayer.getName().equalsIgnoreCase(playerName)) {
                remember(onlinePlayer);
                return onlinePlayer.getUniqueId();
            }
        }
        ConfigurationSection playersSection = data().getConfigurationSection("players");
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

    public List<String> knownPlayerNames() {
        Set<String> names = new LinkedHashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        ConfigurationSection playersSection = data().getConfigurationSection("players");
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

    public String storedPlayerName(UUID playerId, String fallback) {
        return data().getString(playerPath(playerId) + ".name", fallback);
    }
}
