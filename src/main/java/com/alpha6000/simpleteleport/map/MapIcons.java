package com.alpha6000.simpleteleport.map;

import com.alpha6000.simpleteleport.Settings;
import org.bukkit.entity.Player;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A web map that can show a custom icon for a shared point (Dynmap, when installed).
 * Kept free of Dynmap classes so callers work without Dynmap.
 */
public interface MapIcons {
    /** Only direct images or single-image pages on imgur. */
    Pattern IMGUR = Pattern.compile("^https?://(?:i\\.|www\\.)?imgur\\.com/([A-Za-z0-9]{5,10})(?:\\.(png|jpe?g|gif|webp))?(?:\\?.*)?$",
            Pattern.CASE_INSENSITIVE);

    /**
     * The point's icon URL changed: load the new image (or go back to the default icon) and tell
     * {@code who}, if not null, how it went.
     */
    void iconChanged(String id, Player who);

    /** Settings were reloaded: rebuild every custom icon. */
    void reloadIcons();

    /** On disable: stop listening to the map and drop everything loaded. */
    default void stop() {
    }

    /**
     * A direct i.imgur.com image URL for what the player typed, or null if it is not an imgur
     * image. Page links become the image link; webp and missing extensions are asked for as PNG.
     */
    static String normalizeImgur(String input) {
        Matcher matcher = IMGUR.matcher(input.trim());
        if (!matcher.matches()) {
            return null;
        }
        String extension = matcher.group(2);
        if (extension == null || extension.equalsIgnoreCase("webp")) {
            extension = "png";
        }
        return "https://i.imgur.com/" + matcher.group(1) + "." + extension.toLowerCase();
    }
}
