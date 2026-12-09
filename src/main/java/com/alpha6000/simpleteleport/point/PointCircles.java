package com.alpha6000.simpleteleport.point;

import com.alpha6000.simpleteleport.book.TeleportBooks;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/** Draws a purple circle on shared points for players nearby. */
public final class PointCircles {
    /** How close a player must be to see a shared point's circle. */
    private static final double VIEW_DISTANCE = 4;
    private static final double CIRCLE_RADIUS = 0.75;
    private static final int CIRCLE_POINTS = 24;
    private static final long INTERVAL_TICKS = 4;
    /** Point locations are re-read from books.yml this often (in runs), so edits show up quickly. */
    private static final int REFRESH_RUNS = 10;
    private static final Particle.DustOptions PURPLE = new Particle.DustOptions(Color.fromRGB(170, 60, 255), 0.9f);

    private PointCircles() {
    }

    public static BukkitTask start(Plugin plugin, TeleportBooks books) {
        List<Location> points = new ArrayList<>();
        int[] run = {0};
        return Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (run[0]++ % REFRESH_RUNS == 0) {
                points.clear();
                points.addAll(books.pointLocations());
            }
            if (points.isEmpty()) {
                return;
            }
            double spin = run[0] * 0.12;
            for (Player player : Bukkit.getOnlinePlayers()) {
                Location eyes = player.getLocation();
                for (Location point : points) {
                    World world = point.getWorld();
                    if (world == null || !world.equals(eyes.getWorld())
                            || point.distanceSquared(eyes) > VIEW_DISTANCE * VIEW_DISTANCE) {
                        continue;
                    }
                    drawCircle(player, point, spin);
                }
            }
        }, INTERVAL_TICKS, INTERVAL_TICKS);
    }

    private static void drawCircle(Player player, Location point, double spin) {
        double y = point.getY() + 0.05;
        for (int i = 0; i < CIRCLE_POINTS; i++) {
            double angle = spin + i * (Math.PI * 2 / CIRCLE_POINTS);
            player.spawnParticle(Particle.DUST, point.getX() + Math.cos(angle) * CIRCLE_RADIUS, y,
                    point.getZ() + Math.sin(angle) * CIRCLE_RADIUS, 1, 0, 0, 0, 0, PURPLE);
        }
        // A few sparks drifting up from the middle.
        player.spawnParticle(Particle.WITCH, point.getX(), y + 0.1, point.getZ(), 1, 0.2, 0.05, 0.2, 0);
    }
}
