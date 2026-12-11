package com.alpha6000.simpleteleport.effect;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.List;

/** Snow and ice: a blizzard around the player and a snow crystal at the destination. */
final class SnowTheme {
    private SnowTheme() {
    }

    private static final Particle.DustOptions ICE = new Particle.DustOptions(Color.fromRGB(190, 235, 255), 0.8f);

    static List<WarpEffect> all() {
        return List.of(sound(), warp(), destination());
    }

    private static WarpEffect sound() {
        return new WarpEffect("snow_sound", EffectCategory.SOUND, "氷の音", Material.ICE,
                "氷がきしむ音がして、割れる音で飛ぶ") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 10 == 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_POWDER_SNOW_STEP, SoundCategory.PLAYERS,
                            0.8f, 0.8f + (float) elapsed / total * 0.8f);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 0.6f, 1.4f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 0.5f, 1.8f);
                at.getWorld().playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 1.8f);
            }
        };
    }

    private static WarpEffect warp() {
        return new WarpEffect("snow_warp", EffectCategory.WARP, "吹雪", Material.SNOWBALL,
                "雪がうずを巻いて、だんだん激しくなる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location feet = player.getLocation();
                World world = feet.getWorld();
                double progress = (double) elapsed / total;
                int flakes = 1 + (int) Math.round(progress * 3);
                for (int i = 0; i < flakes; i++) {
                    double a = elapsed * 0.3 + i * (Math.PI * 2 / flakes);
                    double y = 0.2 + Fx.random().nextDouble(2.0);
                    // Tangent direction, so the flakes are blown round the player.
                    Fx.shoot(world, Particle.SNOWFLAKE, feet.getX() + Math.cos(a) * 1.2, feet.getY() + y,
                            feet.getZ() + Math.sin(a) * 1.2, -Math.sin(a), 0, Math.cos(a), 0.12 + progress * 0.1);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                World world = from.getWorld();
                world.spawnParticle(Particle.SNOWFLAKE, from.clone().add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.08);
                world.spawnParticle(Particle.ITEM_SNOWBALL, from.clone().add(0, 1, 0), 15, 0.3, 0.6, 0.3, 0.1);
                world.spawnParticle(Particle.CLOUD, from.clone().add(0, 0.2, 0), 8, 0.3, 0.05, 0.3, 0.02);
            }
        };
    }

    private static WarpEffect destination() {
        return new WarpEffect("snow_destination", EffectCategory.DESTINATION, "雪の結晶", Material.PACKED_ICE,
                "ワープ先に雪の結晶が浮かび、到着で砕け散る") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (!Fx.loaded(destination) || elapsed % 4 != 0) {
                    return;
                }
                crystal(destination, elapsed * 0.05, Math.min(1, (double) elapsed / total * 1.5));
                destination.getWorld().spawnParticle(Particle.SNOWFLAKE, destination.clone().add(0, 2.5, 0),
                        1, 0.6, 0.2, 0.6, 0);
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                crystal(at, 0, 1);
                world.spawnParticle(Particle.SNOWFLAKE, at.clone().add(0, 0.3, 0), 30, 0.2, 0.1, 0.2, 0.15);
                world.spawnParticle(Particle.ITEM_SNOWBALL, at.clone().add(0, 0.5, 0), 12, 0.4, 0.3, 0.4, 0.1);
            }
        };
    }

    /** A six-armed snow crystal lying flat on the ground; grown says how far the arms reach. */
    private static void crystal(Location centre, double turn, double grown) {
        World world = centre.getWorld();
        double length = 1.2 * grown;
        for (int arm = 0; arm < 6; arm++) {
            double a = turn + arm * (Math.PI / 3);
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            for (double d = 0.15; d <= length; d += 0.15) {
                Fx.dot(world, Particle.DUST, centre.getX() + cos * d, centre.getY() + 0.05, centre.getZ() + sin * d, ICE);
            }
            // Two small branches on each arm.
            double branchAt = length * 0.6;
            for (int side = -1; side <= 1; side += 2) {
                double b = a + side * 0.6;
                for (double d = 0.15; d <= length * 0.35; d += 0.15) {
                    Fx.dot(world, Particle.DUST, centre.getX() + cos * branchAt + Math.cos(b) * d, centre.getY() + 0.05,
                            centre.getZ() + sin * branchAt + Math.sin(b) * d, ICE);
                }
            }
        }
    }
}
