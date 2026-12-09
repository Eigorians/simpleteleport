package com.alpha6000.simpleteleport.util;

import org.bukkit.Location;

public final class Locations {
    private Locations() {
    }

    /**
     * The centre of the block the location is in (height unchanged), facing the nearest of the four
     * directions and looking straight ahead.
     */
    public static Location tidy(Location location) {
        Location tidy = location.clone();
        tidy.setX(Math.floor(location.getX()) + 0.5);
        tidy.setZ(Math.floor(location.getZ()) + 0.5);
        float yaw = Math.round(location.getYaw() / 90f) * 90f;
        tidy.setYaw(((yaw % 360f) + 360f) % 360f);
        tidy.setPitch(0f);
        return tidy;
    }

    /** "world x:1 y:64 z:-3" */
    public static String format(Location location) {
        return location.getWorld().getName()
                + " x:" + location.getBlockX()
                + " y:" + location.getBlockY()
                + " z:" + location.getBlockZ();
    }
}
