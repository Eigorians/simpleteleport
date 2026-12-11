package com.alpha6000.simpleteleport.effect;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** TNT: only sounds and particles; nothing is ever really blown up. */
final class TntTheme {
    private TntTheme() {
    }

    private static final ItemStack TNT = new ItemStack(Material.TNT);
    private static final Particle.DustOptions BLINK = new Particle.DustOptions(Color.WHITE, 1.3f);
    private static final Particle.DustOptions RED = new Particle.DustOptions(Color.fromRGB(220, 40, 30), 1.3f);

    static List<WarpEffect> all() {
        return List.of(fuseSound(), boomSound(), fuseWarp(), blastDestination());
    }

    private static WarpEffect fuseSound() {
        return new WarpEffect("tnt_fuse_sound", EffectCategory.SOUND, "TNT着火", Material.FLINT_AND_STEEL,
                "火打石で火をつけ、導火線がシューッと燃える") {
            @Override
            public void start(Player player) {
                World world = player.getWorld();
                world.playSound(player.getLocation(), Sound.ITEM_FLINTANDSTEEL_USE, SoundCategory.PLAYERS, 1f, 1f);
                world.playSound(player.getLocation(), Sound.ENTITY_TNT_PRIMED, SoundCategory.PLAYERS, 1f, 1f);
            }

            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                // The fuse sound lasts about 4 seconds; light it again for longer countdowns.
                if (elapsed % 80 == 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_TNT_PRIMED, SoundCategory.PLAYERS, 1f, 1f);
                }
            }

            @Override
            public void end(Player player) {
                Fx.stopNearby(player, Sound.ENTITY_TNT_PRIMED);
            }
        };
    }

    private static WarpEffect boomSound() {
        return new WarpEffect("tnt_boom_sound", EffectCategory.SOUND, "爆発音", Material.TNT,
                "出発と到着でドカン（音だけ）") {
            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.7f, 1f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.6f, 1.2f);
            }
        };
    }

    private static WarpEffect fuseWarp() {
        return new WarpEffect("tnt_warp", EffectCategory.WARP, "導火線", Material.TNT_MINECART,
                "頭の上で導火線の火花が散り、爆発して消える") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location top = player.getLocation().add(0, 2.3, 0);
                World world = top.getWorld();
                world.spawnParticle(Particle.SMOKE, top, 1, 0.05, 0.05, 0.05, 0.01);
                if (elapsed % 2 == 0) {
                    world.spawnParticle(Particle.SMALL_FLAME, top, 1, 0.05, 0.05, 0.05, 0.01);
                    world.spawnParticle(Particle.FIREWORK, top, 1, 0.05, 0.05, 0.05, 0.05);
                }
                // Like primed TNT, the player blinks white, faster near the end.
                int blink = elapsed > total * 2 / 3 ? 4 : 10;
                if (elapsed % blink == 0) {
                    world.spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0, BLINK);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                World world = from.getWorld();
                world.spawnParticle(Particle.EXPLOSION, from.clone().add(0, 1, 0), 3, 0.4, 0.4, 0.4, 0);
                world.spawnParticle(Particle.LARGE_SMOKE, from.clone().add(0, 1, 0), 15, 0.4, 0.5, 0.4, 0.03);
                world.spawnParticle(Particle.ITEM, from.clone().add(0, 1, 0), 10, 0.2, 0.3, 0.2, 0.2, TNT);
            }
        };
    }

    private static WarpEffect blastDestination() {
        return new WarpEffect("tnt_destination", EffectCategory.DESTINATION, "爆心地", Material.FIRE_CHARGE,
                "ワープ先に赤い印が点滅し、到着と同時に大爆発（見た目だけ）") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                int blink = elapsed > total * 2 / 3 ? 4 : 10;
                if (Fx.loaded(destination) && elapsed % blink == 0) {
                    // A red cross-hair on the ground.
                    World world = destination.getWorld();
                    Fx.ring(world, Particle.DUST, destination, 0.05, 0.9, 16, 0, RED);
                    for (double d = -0.6; d <= 0.6; d += 0.2) {
                        Fx.dot(world, Particle.DUST, destination.getX() + d, destination.getY() + 0.05, destination.getZ(), RED);
                        Fx.dot(world, Particle.DUST, destination.getX(), destination.getY() + 0.05, destination.getZ() + d, RED);
                    }
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                world.spawnParticle(Particle.EXPLOSION_EMITTER, at.clone().add(0, 0.5, 0), 1, 0, 0, 0, 0);
                world.spawnParticle(Particle.LARGE_SMOKE, at.clone().add(0, 0.5, 0), 25, 0.8, 0.3, 0.8, 0.05);
                world.spawnParticle(Particle.FLAME, at.clone().add(0, 0.3, 0), 20, 0.6, 0.2, 0.6, 0.08);
            }
        };
    }
}
