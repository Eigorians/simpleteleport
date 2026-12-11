package com.alpha6000.simpleteleport.effect;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * One item of the shop: a sound, the particles around the player, or the particles at the
 * destination. Each step of a teleport calls the matching method; the defaults do nothing.
 * The same object serves every player, so per-player state must be kept by player id and
 * dropped in {@link #end}.
 */
public abstract class WarpEffect {
    private final String id;
    private final EffectCategory category;
    private final String name;
    private final Material icon;
    private final String description;

    protected WarpEffect(String id, EffectCategory category, String name, Material icon, String description) {
        this.id = id;
        this.category = category;
        this.name = name;
        this.icon = icon;
        this.description = description;
    }

    /** Unique across all categories; stored in data.yml and used for prices in config.yml. */
    public final String id() {
        return id;
    }

    public final EffectCategory category() {
        return category;
    }

    public final String name() {
        return name;
    }

    public final Material icon() {
        return icon;
    }

    public final String description() {
        return description;
    }

    /** The countdown begins. */
    public void start(Player player) {
    }

    /** Every tick of the countdown, from 1 to total - 1. */
    public void tick(Player player, Location destination, int elapsed, int total) {
    }

    /** The countdown is over, finished or cancelled. */
    public void end(Player player) {
    }

    /** The player has just left this place. */
    public void departure(Player player, Location from) {
    }

    /** The player has just arrived. */
    public void arrival(Player player, Location at) {
    }
}
