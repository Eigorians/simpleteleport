package com.alpha6000.simpleteleport.effect;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Fire: a rising spiral of flame and a pillar at the destination. */
final class FlameTheme {
    private FlameTheme() {
    }

    static List<WarpEffect> all() {
        return List.of(sound(), warp(), destination());
    }

    private static WarpEffect sound() {
        return new WarpEffect("flame_sound", EffectCategory.SOUND, "燃える音", Material.FIRE_CHARGE,
                "炎がごうごうと燃え、火の玉の音で飛ぶ") {
            @Override
            public void start(Player player) {
                player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 0.6f, 0.7f);
            }

            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 15 == 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_FIRE_AMBIENT, SoundCategory.PLAYERS, 1f,
                            0.8f + (float) elapsed / total * 0.6f);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.8f, 0.8f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.8f, 1.2f);
                at.getWorld().playSound(at, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.4f, 1.0f);
            }
        };
    }

    private static WarpEffect warp() {
        return new WarpEffect("flame_warp", EffectCategory.WARP, "炎の渦", Material.BLAZE_POWDER,
                "二本の炎がらせんを描いて燃え上がる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location feet = player.getLocation();
                World world = feet.getWorld();
                double progress = (double) elapsed / total;
                double speed = 0.25 + progress * 0.35;
                for (int strand = 0; strand < 2; strand++) {
                    double a = elapsed * speed + strand * Math.PI;
                    double y = (elapsed * 0.08) % 2.2;
                    Fx.dot(world, Particle.FLAME, feet.getX() + Math.cos(a) * 1.0, feet.getY() + y,
                            feet.getZ() + Math.sin(a) * 1.0, null);
                }
                if (elapsed % 4 == 0) {
                    world.spawnParticle(Particle.SMALL_FLAME, feet.clone().add(0, 0.1, 0), 3, 0.7, 0, 0.7, 0.01);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                World world = from.getWorld();
                world.spawnParticle(Particle.FLAME, from.clone().add(0, 1, 0), 40, 0.2, 0.6, 0.2, 0.08);
                world.spawnParticle(Particle.LAVA, from.clone().add(0, 0.5, 0), 6, 0.3, 0.2, 0.3, 0);
                world.spawnParticle(Particle.LARGE_SMOKE, from.clone().add(0, 1, 0), 8, 0.2, 0.5, 0.2, 0.02);
            }
        };
    }

    private static WarpEffect destination() {
        return new WarpEffect("flame_destination", EffectCategory.DESTINATION, "火柱", Material.MAGMA_BLOCK,
                "ワープ先に火柱が立ち、到着で炎の輪が広がる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (!Fx.loaded(destination) || elapsed % 2 != 0) {
                    return;
                }
                World world = destination.getWorld();
                double height = 0.5 + (double) elapsed / total * 2.5;
                ThreadLocalRandom random = Fx.random();
                for (int i = 0; i < 2; i++) {
                    Fx.dot(world, Particle.FLAME, destination.getX() + random.nextDouble(-0.25, 0.25),
                            destination.getY() + random.nextDouble(height),
                            destination.getZ() + random.nextDouble(-0.25, 0.25), null);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                ThreadLocalRandom random = Fx.random();
                for (int i = 0; i < 24; i++) {
                    double a = i * (Math.PI * 2 / 24);
                    Fx.shoot(world, Particle.FLAME, at.getX(), at.getY() + 0.1, at.getZ(),
                            Math.cos(a), 0.05, Math.sin(a), 0.18);
                }
                world.spawnParticle(Particle.LAVA, at.clone().add(0, 0.3, 0), 5, 0.4, 0.1, 0.4, 0);
                for (int i = 0; i < 8; i++) {
                    Fx.shoot(world, Particle.SMALL_FLAME, at.getX() + random.nextDouble(-0.3, 0.3), at.getY(),
                            at.getZ() + random.nextDouble(-0.3, 0.3), 0, 1, 0, 0.12);
                }
            }
        };
    }
}
