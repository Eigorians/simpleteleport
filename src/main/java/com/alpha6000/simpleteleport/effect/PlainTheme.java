package com.alpha6000.simpleteleport.effect;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.List;

/** Free and plain: used in a category where the player has nothing on. */
final class PlainTheme {
    private PlainTheme() {
    }

    static List<WarpEffect> all() {
        return List.of(sound(), warp(), destination());
    }

    private static WarpEffect sound() {
        return new WarpEffect("plain_sound", EffectCategory.SOUND, "いつもの音", Material.ENDER_PEARL,
                "エンダーマンのワープ音") {
            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.6f, 1.0f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.6f, 1.0f);
            }
        };
    }

    private static WarpEffect warp() {
        return new WarpEffect("plain_warp", EffectCategory.WARP, "ふつうの粒", Material.ENDER_PEARL,
                "紫の粒がまわりにただよう") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 4 == 0) {
                    Location body = player.getLocation().add(0, 1, 0);
                    body.getWorld().spawnParticle(Particle.PORTAL, body, 4, 0.4, 0.6, 0.4, 0.2);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().spawnParticle(Particle.PORTAL, from.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.4);
            }
        };
    }

    private static WarpEffect destination() {
        return new WarpEffect("plain_destination", EffectCategory.DESTINATION, "ふつうの粒", Material.ENDER_PEARL,
                "到着した時に紫の粒が出る") {
            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                world.spawnParticle(Particle.PORTAL, at.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.4);
            }
        };
    }
}
