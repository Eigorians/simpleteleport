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

/** Darkness: rising smoke and souls, a gate of shadow at the destination. */
final class ShadowTheme {
    private ShadowTheme() {
    }

    private static final Particle.DustOptions DARK = new Particle.DustOptions(Color.fromRGB(40, 10, 60), 1.3f);

    static List<WarpEffect> all() {
        return List.of(sound(), warp(), destination());
    }

    private static WarpEffect sound() {
        return new WarpEffect("shadow_sound", EffectCategory.SOUND, "鼓動", Material.SCULK_SENSOR,
                "心臓の音がだんだん速くなり、闇に消える") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                // The heartbeat quickens from one a second to about three.
                int interval = Math.max(7, 20 - (int) ((double) elapsed / total * 13));
                if (elapsed % interval == 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.PLAYERS,
                            1f, 1f);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.BLOCK_SCULK_CATALYST_BLOOM, SoundCategory.PLAYERS, 1f, 0.8f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, SoundCategory.PLAYERS, 0.6f, 0.8f);
            }
        };
    }

    private static WarpEffect warp() {
        return new WarpEffect("shadow_warp", EffectCategory.WARP, "闇の霧", Material.BLACK_DYE,
                "黒い霧と魂が足元から立ちのぼる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location feet = player.getLocation();
                World world = feet.getWorld();
                double progress = (double) elapsed / total;
                if (elapsed % 2 == 0) {
                    world.spawnParticle(Particle.DUST, feet.clone().add(0, 0.2, 0), 3, 0.8, 0.1, 0.8, 0, DARK);
                    world.spawnParticle(Particle.SMOKE, feet.clone().add(0, 0.3, 0), 2, 0.6, 0.1, 0.6, 0.01);
                }
                if (elapsed % (progress > 0.5 ? 5 : 10) == 0) {
                    world.spawnParticle(Particle.SOUL, feet.clone().add(0, 0.3, 0), 1, 0.6, 0.2, 0.6, 0.02);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                World world = from.getWorld();
                world.spawnParticle(Particle.SQUID_INK, from.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.05);
                world.spawnParticle(Particle.LARGE_SMOKE, from.clone().add(0, 1, 0), 15, 0.3, 0.6, 0.3, 0.03);
                world.spawnParticle(Particle.SOUL, from.clone().add(0, 0.5, 0), 6, 0.3, 0.3, 0.3, 0.03);
            }
        };
    }

    private static WarpEffect destination() {
        return new WarpEffect("shadow_destination", EffectCategory.DESTINATION, "影の門", Material.CRYING_OBSIDIAN,
                "ワープ先に青い炎の輪が開き、闇から現れる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (!Fx.loaded(destination) || elapsed % 3 != 0) {
                    return;
                }
                double radius = 0.4 + Math.min(1, (double) elapsed / total * 1.3) * 0.8;
                Fx.ring(destination.getWorld(), Particle.SOUL_FIRE_FLAME, destination, 0.1, radius, 10, elapsed * 0.08, null);
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                world.spawnParticle(Particle.SQUID_INK, at.clone().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.05);
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, at.clone().add(0, 0.2, 0), 20, 0.4, 0.1, 0.4, 0.04);
                Fx.ripple(at, Particle.DUST, 4, 0.5, 0.4, DARK);
            }
        };
    }
}
