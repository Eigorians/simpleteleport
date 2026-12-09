package com.alpha6000.simpleteleport.map;

import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Which shared-teleport groups are visible on the web map from the start
 * (config: dynmap.shown-groups). Groups not listed start hidden.
 */
public final class MapSettings {
    private static final String PATH = "dynmap.shown-groups";

    private MapSettings() {
    }

    public static boolean shownByDefault(Plugin plugin, String group) {
        return plugin.getConfig().getStringList(PATH).contains(group);
    }

    public static void setShownByDefault(Plugin plugin, String group, boolean shown) {
        List<String> groups = new ArrayList<>(plugin.getConfig().getStringList(PATH));
        groups.remove(group);
        if (shown) {
            groups.add(group);
        }
        plugin.getConfig().set(PATH, groups);
        plugin.saveConfig();
    }

    /** Keeps the setting when a group is renamed. */
    public static void renamed(Plugin plugin, String from, String to) {
        if (shownByDefault(plugin, from)) {
            setShownByDefault(plugin, from, false);
            setShownByDefault(plugin, to, true);
        }
    }
}
