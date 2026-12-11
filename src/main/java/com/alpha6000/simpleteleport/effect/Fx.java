package com.alpha6000.simpleteleport.effect;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.ThreadLocalRandom;

/** Small drawing helpers shared by the themes. */
final class Fx {
    private Fx() {
    }

    static ThreadLocalRandom random() {
        return ThreadLocalRandom.current();
    }

    /** Particles at the destination are skipped while nobody has its chunk loaded. */
    static boolean loaded(Location location) {
        return location.getWorld() != null && location.isChunkLoaded();
    }

    static void later(long ticks, Runnable action) {
        Plugin plugin = JavaPlugin.getProvidingPlugin(Fx.class);
        Bukkit.getScheduler().runTaskLater(plugin, action, ticks);
    }

    /** Stops a long sound for the player and anyone near enough to have heard it. */
    static void stopNearby(Player player, Sound sound) {
        for (Player listener : player.getWorld().getPlayers()) {
            if (listener.equals(player) || listener.getLocation().distanceSquared(player.getLocation()) < 48 * 48) {
                listener.stopSound(sound, SoundCategory.PLAYERS);
            }
        }
    }

    /** One particle, no spread. */
    static <T> void dot(World world, Particle particle, double x, double y, double z, T data) {
        world.spawnParticle(particle, x, y, z, 1, 0, 0, 0, 0, data);
    }

    /** One particle sent off in a direction: with a count of 0 the offset is the direction. */
    static void shoot(World world, Particle particle, double x, double y, double z,
                      double dx, double dy, double dz, double speed) {
        world.spawnParticle(particle, x, y, z, 0, dx, dy, dz, speed);
    }

    /** A flat circle around a point. */
    static <T> void ring(World world, Particle particle, Location centre, double y, double radius,
                         int points, double turn, T data) {
        for (int i = 0; i < points; i++) {
            double a = turn + i * (Math.PI * 2 / points);
            dot(world, particle, centre.getX() + Math.cos(a) * radius, centre.getY() + y,
                    centre.getZ() + Math.sin(a) * radius, data);
        }
    }

    /** A circle drawn outward over a few ticks, like a ripple. */
    static <T> void ripple(Location centre, Particle particle, int steps, double start, double grow, T data) {
        World world = centre.getWorld();
        for (int step = 0; step < steps; step++) {
            double radius = start + step * grow;
            later(step * 2L, () -> ring(world, particle, centre, 0.05, radius, (int) Math.round(radius * 18), 0, data));
        }
    }

    /** A jagged line from top to bottom, like a lightning bolt. */
    static <T> void bolt(Location top, Location bottom, Particle particle, T data) {
        World world = top.getWorld();
        ThreadLocalRandom random = random();
        int segments = 8;
        double x = top.getX();
        double y = top.getY();
        double z = top.getZ();
        for (int s = 1; s <= segments; s++) {
            double u = (double) s / segments;
            double nx = s == segments ? bottom.getX() : top.getX() + (bottom.getX() - top.getX()) * u + random.nextDouble(-0.6, 0.6);
            double ny = top.getY() + (bottom.getY() - top.getY()) * u;
            double nz = s == segments ? bottom.getZ() : top.getZ() + (bottom.getZ() - top.getZ()) * u + random.nextDouble(-0.6, 0.6);
            int dots = 6;
            for (int d = 0; d < dots; d++) {
                double k = (double) d / dots;
                dot(world, particle, x + (nx - x) * k, y + (ny - y) * k, z + (nz - z) * k, data);
            }
            x = nx;
            y = ny;
            z = nz;
        }
    }
}
