package com.alpha6000.simpleteleport.effect;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** The purple magic circle: the plugin's original effect, now sold in three parts. */
final class MagicTheme {
    private MagicTheme() {
    }

    private static final Particle.DustOptions RING = new Particle.DustOptions(Color.fromRGB(170, 60, 255), 1.0f);
    /** The ring fades from purple to pale lavender as each speck lives out. */
    private static final Particle.DustTransition RING_FADE = new Particle.DustTransition(
            Color.fromRGB(150, 50, 255), Color.fromRGB(235, 215, 255), 1.0f);
    private static final Particle.DustOptions MOTE = new Particle.DustOptions(Color.fromRGB(255, 248, 225), 0.7f);
    private static final double RING_START_RADIUS = 1.6;
    private static final int RING_POINTS = 28;
    /** No new motes this many ticks before the end, so the last ones still have time to fly in. */
    private static final int MOTE_LAST_SPAWN = 10;

    static List<WarpEffect> all() {
        return List.of(sound(), warp(), destination());
    }

    private static WarpEffect sound() {
        return new WarpEffect("magic_sound", EffectCategory.SOUND, "魔法陣の音", Material.AMETHYST_SHARD,
                "きらめく音がたまっていき、鈴の音で到着") {
            @Override
            public void start(Player player) {
                // A low, shimmering build-up while the countdown runs; stopped by end.
                player.getWorld().playSound(player, Sound.BLOCK_TRIAL_SPAWNER_ABOUT_TO_SPAWN_ITEM, SoundCategory.PLAYERS, 1.0f, 0.6f);
            }

            @Override
            public void end(Player player) {
                Fx.stopNearby(player, Sound.BLOCK_TRIAL_SPAWNER_ABOUT_TO_SPAWN_ITEM);
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.8f, 1.0f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.8f, 1.0f);
                at.getWorld().playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1f, 1.4f);
            }
        };
    }

    /**
     * A purple ring on the ground gives off motes of light. At first they hang in the air around
     * the player; as the countdown runs out they are pulled faster and faster into the centre.
     */
    private static WarpEffect warp() {
        return new WarpEffect("magic_warp", EffectCategory.WARP, "紫の魔法陣", Material.PURPLE_DYE,
                "足元の魔法陣から光の粒が集まってくる") {
            /** Motes of light per player: {angle, height, tick born}. */
            private final Map<UUID, List<double[]>> motes = new HashMap<>();

            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location feet = player.getLocation();
                World world = feet.getWorld();
                double progress = (double) elapsed / total;
                double angle = elapsed * 0.1;
                ThreadLocalRandom random = Fx.random();

                // The ring itself, holding its size until the very end.
                double radius = RING_START_RADIUS * (progress < 0.75 ? 1 : 1 - (progress - 0.75) / 0.25 * 0.6);
                if (elapsed % 2 == 0) {
                    Fx.ring(world, Particle.DUST_COLOR_TRANSITION, feet, 0.05, radius, RING_POINTS, angle, RING_FADE);
                }

                // Each mote is born on the ring, hangs there, and is moved every tick along an
                // ease-in path so that all of them reach the centre exactly as the teleport fires.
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
                    Fx.dot(world, Particle.DUST, startX + (feet.getX() - startX) * k,
                            startY + (centreY - startY) * k, startZ + (feet.getZ() - startZ) * k, MOTE);
                }
            }

            @Override
            public void end(Player player) {
                motes.remove(player.getUniqueId());
            }

            @Override
            public void departure(Player player, Location from) {
                World world = from.getWorld();
                // The ring has closed: a puff where the player stood as they vanish.
                world.spawnParticle(Particle.REVERSE_PORTAL, from.clone().add(0, 1, 0), 40, 0.2, 0.7, 0.2, 0.04);
                world.spawnParticle(Particle.DUST, from.clone().add(0, 0.1, 0), 12, 0.1, 0.05, 0.1, 0, RING);
                world.spawnParticle(Particle.CLOUD, from.clone().add(0, 0.2, 0), 6, 0.15, 0.05, 0.15, 0.02);
            }
        };
    }

    /** Light falls from above onto the destination; on arrival it lands with a flash and a ripple. */
    private static WarpEffect destination() {
        return new WarpEffect("magic_destination", EffectCategory.DESTINATION, "光の雨", Material.END_ROD,
                "ワープ先に光が降りそそぎ、到着で波紋が広がる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (!Fx.loaded(destination) || elapsed % 2 != 0) {
                    return;
                }
                World target = destination.getWorld();
                ThreadLocalRandom random = Fx.random();
                int drops = 1 + (int) Math.round((double) elapsed / total * 3);
                for (int i = 0; i < drops; i++) {
                    double a = random.nextDouble(Math.PI * 2);
                    double r = Math.sqrt(random.nextDouble()) * 0.9;
                    Fx.shoot(target, Particle.END_ROD, destination.getX() + Math.cos(a) * r,
                            destination.getY() + 2.8 + random.nextDouble(0.6), destination.getZ() + Math.sin(a) * r,
                            0, -1, 0, 0.14 + random.nextDouble(0.06));
                }
                target.spawnParticle(Particle.DUST_COLOR_TRANSITION, destination.getX(), destination.getY() + 0.05,
                        destination.getZ(), 2, 0.35, 0, 0.35, 0, RING_FADE);
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                world.spawnParticle(Particle.FLASH, at.clone().add(0, 0.2, 0), 1, 0, 0, 0, 0, Color.WHITE);
                ThreadLocalRandom random = Fx.random();
                for (int i = 0; i < 10; i++) {
                    double a = random.nextDouble(Math.PI * 2);
                    double r = random.nextDouble(0.5);
                    Fx.shoot(world, Particle.END_ROD, at.getX() + Math.cos(a) * r, at.getY() + 0.1,
                            at.getZ() + Math.sin(a) * r, 0, 1, 0, 0.08 + random.nextDouble(0.08));
                }
                Fx.ripple(at, Particle.DUST_COLOR_TRANSITION, 5, 0.4, 0.35, RING_FADE);
            }
        };
    }
}
