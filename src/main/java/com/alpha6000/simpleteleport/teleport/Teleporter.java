package com.alpha6000.simpleteleport.teleport;

import com.alpha6000.simpleteleport.Settings;
import com.alpha6000.simpleteleport.data.Places;
import com.alpha6000.simpleteleport.util.Msg;
import com.alpha6000.simpleteleport.world.WorldRules;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Every teleport goes through here. Personal ones count down and set a cooldown; shared ones (points,
 * lobby, event) are instant where /stp is allowed and count down elsewhere.
 */
public final class Teleporter implements Listener {
    /** Countdown for a shared teleport started in a world where /stp is not allowed. */
    private static final int SHARED_WARMUP_SECONDS = 3;
    /** Blocks a player may move during the countdown before it is cancelled. */
    private static final int MAX_WARMUP_MOVE = 3;

    private final Plugin plugin;
    private final Settings settings;
    private final WorldRules worldRules;
    private final Places places;
    private final Map<UUID, Long> cooldownUntil = new HashMap<>();
    private final Map<UUID, PendingTeleport> pendingTeleports = new HashMap<>();

    public Teleporter(Plugin plugin, Settings settings, WorldRules worldRules, Places places) {
        this.plugin = plugin;
        this.settings = settings;
        this.worldRules = worldRules;
        this.places = places;
    }

    /** The main world's spawn, or null before any world is loaded. */
    public static Location initialSpawn() {
        World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        return world == null ? null : world.getSpawnLocation();
    }

    public long cooldownRemainingSeconds(UUID playerId) {
        long remaining = cooldownUntil.getOrDefault(playerId, 0L) - System.currentTimeMillis();
        return remaining <= 0 ? 0 : (remaining + 999L) / 1000L;
    }

    // ---- Destinations

    public void toSpawn(Player player) {
        request(player, initialSpawn(), "初期スポーン");
    }

    public void toRespawn(Player player) {
        Location respawnLocation = player.getRespawnLocation();
        if (respawnLocation == null) {
            Msg.error(player, "リスポーン地点が設定されていません。");
            return;
        }
        request(player, respawnLocation, "リスポーン地点");
    }

    /** Same rules as the shared teleport: works anywhere, counts down where /stp is not allowed. */
    public void toLobby(Player player) {
        Location lobby = places.lobby();
        if (lobby == null) {
            Msg.bar(player, NamedTextColor.RED, "ロビーが設定されていません");
            return;
        }
        shared(player, lobby, "ロビー");
    }

    /** Same rules as the shared teleport: works anywhere, counts down where /stp is not allowed. */
    public void toEvent(Player player) {
        Places.EventSpot event = places.activeEvent();
        if (event == null) {
            Msg.bar(player, NamedTextColor.RED, "開催中のイベントはありません");
            return;
        }
        shared(player, event.location(), event.name());
    }

    // ---- Kinds of teleport

    /** A personal teleport: countdown (if configured) and cooldown. */
    public void request(Player player, Location destination, String label) {
        if (!checkDestination(player, destination) || isWaiting(player) || !checkCooldown(player)) {
            return;
        }
        Location target = destination.clone();
        if (settings.warmupSeconds() <= 0) {
            perform(player, target, label, true);
            return;
        }
        startWarmup(player, target, label, settings.warmupSeconds(), true);
    }

    /** Shared points: instant where /stp is allowed, otherwise a fixed countdown (no cooldown either way). */
    public void shared(Player player, Location destination, String label) {
        if (worldRules.canUse(player.getWorld())) {
            immediately(player, destination, label);
            return;
        }
        if (!checkDestination(player, destination) || isWaiting(player)) {
            return;
        }
        startWarmup(player, destination.clone(), label, SHARED_WARMUP_SECONDS, false);
    }

    /** Now, with no countdown or cooldown (editors jumping to a point, the void rescue). */
    public void immediately(Player player, Location destination, String label) {
        if (!checkDestination(player, destination)) {
            return;
        }
        // Prevent an earlier personal teleport from firing after the instant move.
        cancelPending(player, null);
        perform(player, destination, label, false);
    }

    private static boolean checkDestination(Player player, Location destination) {
        if (destination == null || destination.getWorld() == null) {
            Msg.bar(player, NamedTextColor.RED, "テレポート先のワールドが見つかりません");
            return false;
        }
        return true;
    }

    private boolean isWaiting(Player player) {
        if (pendingTeleports.containsKey(player.getUniqueId())) {
            Msg.bar(player, NamedTextColor.RED, "すでにテレポート待機中です");
            return true;
        }
        return false;
    }

    private boolean checkCooldown(Player player) {
        long remainingSeconds = cooldownRemainingSeconds(player.getUniqueId());
        if (settings.cooldownSeconds() <= 0 || remainingSeconds <= 0) {
            return true;
        }
        Msg.bar(player, NamedTextColor.RED, "次のテレポートまで " + remainingSeconds + " 秒待ってください");
        return false;
    }

    // ---- Countdown

    private void startWarmup(Player player, Location target, String label, int warmupSeconds, boolean applyCooldown) {
        Msg.bar(player, NamedTextColor.YELLOW, "ダメージを受けるか、" + MAX_WARMUP_MOVE + "ブロック以上動くとキャンセル");
        Location start = player.getLocation();
        int totalTicks = warmupSeconds * 20;
        PendingTeleport pending = new PendingTeleport(player, TeleportEffects.countdownBar(label, warmupSeconds));
        player.showBossBar(pending.bar);
        TeleportEffects.warmupStart(player);
        int[] elapsed = {0};
        pending.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) {
                cancelPending(player, null);
                return;
            }
            if (movedTooFar(start, player.getLocation())) {
                cancelPending(player, "動きすぎたためテレポートをキャンセルしました");
                return;
            }
            int tick = ++elapsed[0];
            if (tick >= totalTicks) {
                PendingTeleport done = pendingTeleports.remove(player.getUniqueId());
                if (done != null) {
                    done.cancel();
                    perform(player, target, label, applyCooldown);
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

    private void perform(Player player, Location destination, String label, boolean applyCooldown) {
        if (!player.isOnline()) {
            return;
        }
        Location from = player.getLocation();
        if (!player.teleport(destination)) {
            Msg.bar(player, NamedTextColor.RED, "テレポートに失敗しました");
            return;
        }
        TeleportEffects.departure(from);
        TeleportEffects.arrival(player, destination);
        if (applyCooldown && settings.cooldownSeconds() > 0) {
            cooldownUntil.put(player.getUniqueId(), System.currentTimeMillis() + settings.cooldownSeconds() * 1000L);
        }
        Msg.bar(player, NamedTextColor.GREEN, label + " へテレポートしました");
    }

    /** Message null: stop quietly (no notice, no cancel effect). */
    private void cancelPending(Player player, String message) {
        PendingTeleport pending = pendingTeleports.remove(player.getUniqueId());
        if (pending == null) {
            return;
        }
        pending.cancel();
        if (message != null && player.isOnline()) {
            Msg.bar(player, NamedTextColor.RED, message);
            TeleportEffects.cancelled(player);
        }
    }

    /** On disable. */
    public void cancelAll() {
        for (PendingTeleport pending : pendingTeleports.values()) {
            pending.cancel();
        }
        pendingTeleports.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancelPending(event.getPlayer(), null);
    }

    // MONITOR + ignoreCancelled: only damage that other plugins let through cancels the warmup.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            cancelPending(player, "ダメージを受けたためテレポートをキャンセルしました");
        }
    }

    private static final class PendingTeleport {
        private final Player player;
        private final BossBar bar;
        private BukkitTask task;

        private PendingTeleport(Player player, BossBar bar) {
            this.player = player;
            this.bar = bar;
        }

        /** Stops the countdown, removes the bar and stops the effects. */
        private void cancel() {
            task.cancel();
            player.hideBossBar(bar);
            TeleportEffects.warmupEnd(player);
        }
    }
}
