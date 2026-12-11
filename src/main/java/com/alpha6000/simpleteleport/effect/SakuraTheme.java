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

/** Cherry blossom: petals in a whirl, wind chimes. */
final class SakuraTheme {
    private SakuraTheme() {
    }

    private static final Particle.DustOptions PINK = new Particle.DustOptions(Color.fromRGB(255, 170, 205), 0.9f);

    static List<WarpEffect> all() {
        return List.of(sound(), warp(), destination());
    }

    private static WarpEffect sound() {
        return new WarpEffect("sakura_sound", EffectCategory.SOUND, "風鈴", Material.BELL,
                "待機中に風鈴が鳴り、花びらの音で到着") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 12 == 0) {
                    float pitch = 1.5f + Fx.random().nextFloat() * 0.5f;
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME,
                            SoundCategory.PLAYERS, 0.7f, pitch);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.BLOCK_CHERRY_LEAVES_BREAK, SoundCategory.PLAYERS, 1f, 1.2f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.BLOCK_CHERRY_LEAVES_BREAK, SoundCategory.PLAYERS, 1f, 0.9f);
                at.getWorld().playSound(at, Sound.BLOCK_BELL_RESONATE, SoundCategory.PLAYERS, 0.4f, 2.0f);
            }
        };
    }

    private static WarpEffect warp() {
        return new WarpEffect("sakura_warp", EffectCategory.WARP, "桜吹雪", Material.CHERRY_SAPLING,
                "花びらがうずを巻いて舞い上がる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location feet = player.getLocation();
                World world = feet.getWorld();
                double progress = (double) elapsed / total;
                // Two arms of petals climb and tighten as the countdown runs out.
                for (int arm = 0; arm < 2; arm++) {
                    double a = elapsed * 0.35 + arm * Math.PI;
                    double radius = 1.3 - progress * 0.7;
                    double y = (elapsed % 20) / 20.0 * 2.2;
                    Fx.dot(world, Particle.DUST, feet.getX() + Math.cos(a) * radius, feet.getY() + y,
                            feet.getZ() + Math.sin(a) * radius, PINK);
                }
                if (elapsed % 3 == 0) {
                    world.spawnParticle(Particle.CHERRY_LEAVES, feet.clone().add(0, 2.2, 0), 2, 0.8, 0.3, 0.8, 0);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                World world = from.getWorld();
                world.spawnParticle(Particle.CHERRY_LEAVES, from.clone().add(0, 1, 0), 40, 0.6, 0.8, 0.6, 0);
                world.spawnParticle(Particle.DUST, from.clone().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0, PINK);
            }
        };
    }

    private static WarpEffect destination() {
        return new WarpEffect("sakura_destination", EffectCategory.DESTINATION, "花びらの舞", Material.PINK_PETALS,
                "ワープ先に花びらが降り、到着で花が開く") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (Fx.loaded(destination) && elapsed % 3 == 0) {
                    destination.getWorld().spawnParticle(Particle.CHERRY_LEAVES, destination.clone().add(0, 3, 0),
                            2, 0.7, 0.2, 0.7, 0);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                ThreadLocalRandom random = Fx.random();
                // Five petals opening outward from the feet, like a flower.
                for (int petal = 0; petal < 5; petal++) {
                    double a = petal * (Math.PI * 2 / 5);
                    for (int d = 1; d <= 6; d++) {
                        double r = d * 0.18;
                        double spread = Math.sin(d / 6.0 * Math.PI) * 0.25;
                        for (int side = -1; side <= 1; side += 2) {
                            double b = a + side * spread;
                            Fx.dot(world, Particle.DUST, at.getX() + Math.cos(b) * r, at.getY() + 0.1,
                                    at.getZ() + Math.sin(b) * r, PINK);
                        }
                    }
                }
                world.spawnParticle(Particle.CHERRY_LEAVES, at.clone().add(0, 1.2, 0), 25, 0.6, 0.5, 0.6, 0);
                for (int i = 0; i < 6; i++) {
                    Fx.shoot(world, Particle.END_ROD, at.getX(), at.getY() + 0.2, at.getZ(),
                            random.nextDouble(-0.3, 0.3), 1, random.nextDouble(-0.3, 0.3), 0.1);
                }
            }
        };
    }
}
