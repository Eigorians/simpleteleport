package com.alpha6000.simpleteleport.teleport;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Sounds, particles and the countdown bar around a teleport. */
public final class TeleportEffects {
    private TeleportEffects() {
    }

    static BossBar countdownBar(String label, int seconds) {
        return BossBar.bossBar(countdownTitle(label, seconds), 1f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
    }

    static Component countdownTitle(String label, int seconds) {
        return Component.text("テレポート: ", NamedTextColor.LIGHT_PURPLE)
                .append(Component.text(label, NamedTextColor.WHITE))
                .append(Component.text("  あと " + seconds + " 秒", NamedTextColor.YELLOW));
    }

    static void warmupStart(Player player) {
        // A low, shimmering build-up while the countdown runs; stopped by warmupEnd.
        player.getWorld().playSound(player, Sound.BLOCK_TRIAL_SPAWNER_ABOUT_TO_SPAWN_ITEM, SoundCategory.PLAYERS, 1.0f, 0.6f);
    }

    private static final Particle.DustOptions RING = new Particle.DustOptions(Color.fromRGB(170, 60, 255), 1.0f);
    private static final double RING_START_RADIUS = 1.6;
    private static final int RING_POINTS = 28;
    /** Motes of light per player: {angle, height, tick born}. */
    private static final Map<UUID, List<double[]>> motes = new HashMap<>();
    /** No new motes this many ticks before the end, so the last ones still have time to fly in. */
    private static final int MOTE_LAST_SPAWN = 10;
    private static final Particle.DustOptions MOTE = new Particle.DustOptions(Color.fromRGB(255, 248, 225), 0.7f);

    /** The ring fades from purple to pale lavender as each speck lives out. */
    private static final Particle.DustTransition RING_FADE = new Particle.DustTransition(
            Color.fromRGB(150, 50, 255), Color.fromRGB(235, 215, 255), 1.0f);

    /**
     * One tick of the charge-up: a purple ring on the ground gives off motes of light. At first
     * they hang in the air around the player; as the countdown runs out they are pulled faster
     * and faster into the centre. A rain of light falls on the destination for anyone there.
     */
    static void warmupTick(Player player, Location destination, int elapsed, int total) {
        Location feet = player.getLocation();
        World world = feet.getWorld();
        double progress = (double) elapsed / total;
        double angle = elapsed * 0.1;
        ThreadLocalRandom random = ThreadLocalRandom.current();

        // The ring itself, holding its size until the very end.
        double radius = RING_START_RADIUS * (progress < 0.75 ? 1 : 1 - (progress - 0.75) / 0.25 * 0.6);
        if (elapsed % 2 == 0) {
            for (int i = 0; i < RING_POINTS; i++) {
                double a = angle + i * (Math.PI * 2 / RING_POINTS);
                world.spawnParticle(Particle.DUST_COLOR_TRANSITION, feet.getX() + Math.cos(a) * radius,
                        feet.getY() + 0.05, feet.getZ() + Math.sin(a) * radius, 1, 0, 0, 0, 0, RING_FADE);
            }
        }

        // Motes of light: each is born on the ring, hangs there, and is moved by us every tick
        // along an ease-in path so that all of them reach the centre exactly as the teleport fires.
        List<double[]> list = motes.computeIfAbsent(player.getUniqueId(), key -> new ArrayList<>());
        if (elapsed <= total - MOTE_LAST_SPAWN) {
            list.add(new double[]{random.nextDouble(Math.PI * 2), 0.1 + random.nextDouble(0.7), elapsed});
        }
        double centreY = feet.getY() + 1.0;
        for (double[] mote : list) {
            double born = mote[2];
            double u = Math.min(1, (elapsed - born) / Math.max(1, total - born));
            double k = u * u * u; // lingers, then rushes in
            double a = mote[0] + u * 1.2; // a slight swirl as it is drawn in
            double startX = feet.getX() + Math.cos(a) * radius;
            double startZ = feet.getZ() + Math.sin(a) * radius;
            double startY = feet.getY() + mote[1] + Math.sin((elapsed + born) * 0.25) * 0.05;
            world.spawnParticle(Particle.DUST, startX + (feet.getX() - startX) * k,
                    startY + (centreY - startY) * k, startZ + (feet.getZ() - startZ) * k,
                    1, 0, 0, 0, 0, MOTE);
        }

        if (destination.getWorld() != null && destination.isChunkLoaded() && elapsed % 2 == 0) {
            // Light falls from above onto the destination, more of it as the countdown runs out.
            World target = destination.getWorld();
            int drops = 1 + (int) Math.round(progress * 3);
            for (int i = 0; i < drops; i++) {
                double a = random.nextDouble(Math.PI * 2);
                double r = Math.sqrt(random.nextDouble()) * 0.9;
                double x = destination.getX() + Math.cos(a) * r;
                double z = destination.getZ() + Math.sin(a) * r;
                double y = destination.getY() + 2.8 + random.nextDouble(0.6);
                // Count 0: the offset is the direction, the last number the speed.
                target.spawnParticle(Particle.END_ROD, x, y, z, 0, 0, -1, 0, 0.14 + random.nextDouble(0.06));
            }
            target.spawnParticle(Particle.DUST_COLOR_TRANSITION, destination.getX(), destination.getY() + 0.05,
                    destination.getZ(), 2, 0.35, 0, 0.35, 0, RING_FADE);
        }
    }

    /** Stops the countdown sound for the player and anyone near enough to have heard it. */
    static void warmupEnd(Player player) {
        motes.remove(player.getUniqueId());
        for (Player listener : player.getWorld().getPlayers()) {
            if (listener.equals(player) || listener.getLocation().distanceSquared(player.getLocation()) < 48 * 48) {
                listener.stopSound(Sound.BLOCK_TRIAL_SPAWNER_ABOUT_TO_SPAWN_ITEM, SoundCategory.PLAYERS);
            }
        }
    }

    static void departure(Location from) {
        World world = from.getWorld();
        Location body = from.clone().add(0, 1, 0);
        // The ring has closed: a puff where the player stood as they vanish.
        world.spawnParticle(Particle.REVERSE_PORTAL, body, 40, 0.2, 0.7, 0.2, 0.04);
        world.spawnParticle(Particle.DUST, from.clone().add(0, 0.1, 0), 12, 0.1, 0.05, 0.1, 0, RING);
        world.spawnParticle(Particle.CLOUD, from.clone().add(0, 0.2, 0), 6, 0.15, 0.05, 0.15, 0.02);
        world.playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.0f);
    }

    static void arrival(Player player, Location at) {
        World world = at.getWorld();
        // The light that fell during the countdown lands: a flash at the feet, a few motes
        // rising back up, and a purple ring rippling outward over the next few ticks.
        world.spawnParticle(Particle.FLASH, at.clone().add(0, 0.2, 0), 1, 0, 0, 0, 0, Color.WHITE);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 10; i++) {
            double a = random.nextDouble(Math.PI * 2);
            double r = random.nextDouble(0.5);
            world.spawnParticle(Particle.END_ROD, at.getX() + Math.cos(a) * r, at.getY() + 0.1,
                    at.getZ() + Math.sin(a) * r, 0, 0, 1, 0, 0.08 + random.nextDouble(0.08));
        }
        Plugin plugin = JavaPlugin.getProvidingPlugin(TeleportEffects.class);
        for (int step = 0; step < 5; step++) {
            double radius = 0.4 + step * 0.35;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                int points = (int) Math.round(radius * 18);
                for (int i = 0; i < points; i++) {
                    double a = i * (Math.PI * 2 / points);
                    world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at.getX() + Math.cos(a) * radius,
                            at.getY() + 0.05, at.getZ() + Math.sin(a) * radius, 1, 0, 0, 0, 0, RING_FADE);
                }
            }, step * 2L);
        }
        world.playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.0f);
        player.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
    }

    static void cancelled(Player player) {
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.6f);
        player.getWorld().spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
    }
}
