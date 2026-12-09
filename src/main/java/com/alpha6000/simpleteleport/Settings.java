package com.alpha6000.simpleteleport;

import org.bukkit.configuration.file.FileConfiguration;

/** Values from config.yml's teleport section, read again on /stp admin reload. */
public final class Settings {
    /** Most slots the menu has room for. */
    public static final int MAX_TELEPORT_SLOTS = 5;
    public static final int MAX_NAME_LENGTH = 64;

    private int cooldownSeconds;
    private int warmupSeconds;
    private int slotCount;

    public void load(FileConfiguration config) {
        cooldownSeconds = Math.max(0, config.getInt("teleport.cooldown-seconds", 30));
        warmupSeconds = Math.max(0, config.getInt("teleport.warmup-seconds", 3));
        slotCount = Math.max(1, Math.min(MAX_TELEPORT_SLOTS, config.getInt("teleport.slot-count", MAX_TELEPORT_SLOTS)));
    }

    /** Seconds after a personal teleport before the next one; 0 for none. */
    public int cooldownSeconds() {
        return cooldownSeconds;
    }

    /** Countdown before a personal teleport; 0 for instant. */
    public int warmupSeconds() {
        return warmupSeconds;
    }

    /** Slots each player can register, 1 to {@link #MAX_TELEPORT_SLOTS}. */
    public int slotCount() {
        return slotCount;
    }

    public boolean isEnabledSlot(int slot) {
        return slot >= 1 && slot <= slotCount;
    }

    /** "1-5", or "1" with a single slot. */
    public String slotRange() {
        return slotCount == 1 ? "1" : "1-" + slotCount;
    }
}
