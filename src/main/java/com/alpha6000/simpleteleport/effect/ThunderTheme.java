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
import java.util.concurrent.ThreadLocalRandom;

/** Thunder: sparks crackle around the player and a bolt strikes the destination (no real lightning). */
final class ThunderTheme {
    private ThunderTheme() {
    }

    private static final Particle.DustOptions BOLT = new Particle.DustOptions(Color.fromRGB(255, 250, 170), 1.2f);

    static List<WarpEffect> all() {
        return List.of(sound(), warp(), destination());
    }

    private static WarpEffect sound() {
        return new WarpEffect("thunder_sound", EffectCategory.SOUND, "雷鳴", Material.LIGHTNING_ROD,
                "バチバチと電気がたまり、雷の音で飛ぶ") {
            @Override
            public void start(Player player) {
                player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.6f, 1.6f);
            }

            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 8 == 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_COPPER_BULB_TURN_ON, SoundCategory.PLAYERS,
                            0.4f, 1.2f + Fx.random().nextFloat() * 0.6f);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.PLAYERS, 0.5f, 1.4f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 0.4f, 1.5f);
                at.getWorld().playSound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.PLAYERS, 0.6f, 1.2f);
            }
        };
    }

    private static WarpEffect warp() {
        return new WarpEffect("thunder_warp", EffectCategory.WARP, "放電", Material.COPPER_BLOCK,
                "まわりに火花が走り、空へ稲妻が昇る") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location feet = player.getLocation();
                World world = feet.getWorld();
                ThreadLocalRandom random = Fx.random();
                double progress = (double) elapsed / total;
                if (elapsed % 2 == 0) {
                    world.spawnParticle(Particle.ELECTRIC_SPARK, feet.clone().add(0, 1, 0), 2 + (int) (progress * 4),
                            0.6, 0.8, 0.6, 0.05);
                }
                // Now and then a short arc jumps between two points around the player.
                if (elapsed % (progress > 0.6 ? 6 : 12) == 0) {
                    double a = random.nextDouble(Math.PI * 2);
                    Location top = feet.clone().add(Math.cos(a) * 1.2, 2.0 + random.nextDouble(0.5), Math.sin(a) * 1.2);
                    Location bottom = feet.clone().add(Math.cos(a + 0.8) * 0.9, 0.1, Math.sin(a + 0.8) * 0.9);
                    Fx.bolt(top, bottom, Particle.ELECTRIC_SPARK, null);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                // A bolt going up out of where the player stood.
                Fx.bolt(from.clone().add(0, 10, 0), from.clone(), Particle.DUST, BOLT);
                from.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, from.clone().add(0, 1, 0), 30, 0.3, 0.8, 0.3, 0.3);
            }
        };
    }

    private static WarpEffect destination() {
        return new WarpEffect("thunder_destination", EffectCategory.DESTINATION, "落雷", Material.TRIDENT,
                "ワープ先に火花が散り、到着と同時に雷が落ちる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (Fx.loaded(destination) && elapsed % 3 == 0) {
                    destination.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, destination.clone().add(0, 0.2, 0),
                            3, 0.4, 0.1, 0.4, 0.1);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                Fx.bolt(at.clone().add(0, 12, 0), at.clone(), Particle.DUST, BOLT);
                world.spawnParticle(Particle.FLASH, at.clone().add(0, 0.5, 0), 1, 0, 0, 0, 0, Color.WHITE);
                world.spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 0.3, 0), 40, 0.5, 0.2, 0.5, 0.4);
                world.spawnParticle(Particle.CLOUD, at.clone().add(0, 0.1, 0), 10, 0.4, 0, 0.4, 0.03);
            }
        };
    }
}
