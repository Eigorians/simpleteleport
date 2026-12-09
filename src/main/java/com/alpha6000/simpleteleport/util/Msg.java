package com.alpha6000.simpleteleport.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

/** Every chat notice goes through here so the prefix and colors stay consistent. */
public final class Msg {
    public static final String DEFAULT_PREFIX = "&b[STP] &r";

    private static String prefix = color(DEFAULT_PREFIX);

    private Msg() {
    }

    /** Reads "prefix" from config.yml; & color codes are allowed. */
    public static void load(FileConfiguration config) {
        prefix = color(config.getString("prefix", DEFAULT_PREFIX));
    }

    public static String prefix() {
        return prefix;
    }

    /** Done as asked: registered, teleported, received. */
    public static void ok(CommandSender to, String text) {
        to.sendMessage(prefix + ChatColor.GREEN + text);
    }

    /** Could not do it: missing, not allowed, invalid. */
    public static void error(CommandSender to, String text) {
        to.sendMessage(prefix + ChatColor.RED + text);
    }

    /** Heads-up: deleted, waiting, something to be aware of. */
    public static void warn(CommandSender to, String text) {
        to.sendMessage(prefix + ChatColor.YELLOW + text);
    }

    /** Neutral information. */
    public static void info(CommandSender to, String text) {
        to.sendMessage(prefix + ChatColor.AQUA + text);
    }

    /** Teleport progress (waiting, done, cancelled) goes to the action bar instead of chat. */
    public static void bar(Player to, NamedTextColor color, String text) {
        to.sendActionBar(Component.text(text, color));
    }

    /** How to type a command. */
    public static void usage(CommandSender to, String text) {
        to.sendMessage(prefix + ChatColor.GOLD + text);
    }

    public static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
