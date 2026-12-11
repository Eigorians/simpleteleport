package com.alpha6000.simpleteleport.map;

import com.alpha6000.simpleteleport.book.TeleportBooks;
import com.alpha6000.simpleteleport.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.dynmap.DynmapCommonAPI;
import org.dynmap.DynmapCommonAPIListener;
import org.dynmap.markers.Marker;
import org.dynmap.markers.MarkerAPI;
import org.dynmap.markers.MarkerIcon;
import org.dynmap.markers.MarkerSet;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Shows every shared point as a marker on Dynmap, in a "共有テレポート" layer. A point may have
 * an imgur image as its icon; it is downloaded, shrunk to 32x32 and registered with Dynmap.
 * Only loaded when Dynmap is installed (see {@link #start}), so the plugin runs without it.
 */
public final class DynmapBridge extends DynmapCommonAPIListener implements MapIcons {
    private static final String SET_ID = "simpleteleport.shared";
    private static final String SET_LABEL = "共有テレポート";
    private static final String DEFAULT_ICON = "portal";
    private static final String ICON_PREFIX = "stp_";
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final long SYNC_TICKS = 100;

    private final Plugin plugin;
    private final TeleportBooks books;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    /** Point id → the icon URL whose image is now registered with Dynmap. */
    private final Map<String, String> loadedIcons = new HashMap<>();
    /** Point id → URL being downloaded, or that failed (not retried until the URL changes). */
    private final Map<String, String> pendingOrFailed = new HashMap<>();
    private MarkerAPI markers;
    private BukkitTask task;

    private DynmapBridge(Plugin plugin, TeleportBooks books) {
        this.plugin = plugin;
        this.books = books;
    }

    public static MapIcons start(Plugin plugin, TeleportBooks books) {
        DynmapBridge bridge = new DynmapBridge(plugin, books);
        DynmapCommonAPIListener.register(bridge);
        plugin.getLogger().info("Dynmap と連携します（共有テレポートをマーカー表示）。");
        return bridge;
    }

    /**
     * On disable. Dynmap keeps its listeners in a static list, so without this Dynmap would call
     * this (already disabled) plugin when Dynmap itself stops.
     */
    @Override
    public void stop() {
        DynmapCommonAPIListener.unregister(this);
        clear();
    }

    private void clear() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        markers = null;
        loadedIcons.clear();
        pendingOrFailed.clear();
    }

    @Override
    public void apiEnabled(DynmapCommonAPI api) {
        if (!plugin.isEnabled()) {
            return;
        }
        // Dynmap may call this off the main thread; work with Bukkit from the main thread only.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!plugin.isEnabled()) {
                return;
            }
            markers = api.getMarkerAPI();
            if (markers == null) {
                plugin.getLogger().warning("Dynmap のマーカー機能が使えません。");
                return;
            }
            if (task != null) {
                task.cancel();
            }
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::sync, 1L, SYNC_TICKS);
        });
    }

    /**
     * Called from Dynmap's own onDisable (on /reload or shutdown). It must never throw: an exception
     * here stops Dynmap's shutdown halfway, leaving its web server holding the port.
     */
    @Override
    public void apiDisabled(DynmapCommonAPI api) {
        try {
            if (Bukkit.isPrimaryThread() || !plugin.isEnabled()) {
                // A task cannot be scheduled for a disabled plugin; there is nothing left to run then anyway.
                clear();
            } else {
                Bukkit.getScheduler().runTask(plugin, this::clear);
            }
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Dynmap 停止時の後片付けに失敗しました: " + exception);
        }
    }

    // ---- Icons

    @Override
    public void reloadIcons() {
        if (markers == null) {
            return;
        }
        // Forget what was loaded so every custom icon is fetched again (e.g. at a new size).
        loadedIcons.clear();
        pendingOrFailed.clear();
        sync();
    }

    @Override
    public void iconChanged(String id, Player who) {
        if (markers == null) {
            if (who != null) {
                Msg.warn(who, "Dynmap の準備ができていません。少し待つと自動で反映されます。");
            }
            return;
        }
        String url = books.pointIconUrl(id);
        pendingOrFailed.remove(id);
        if (url == null) {
            loadedIcons.remove(id);
            MarkerIcon custom = markers.getMarkerIcon(iconId(id));
            if (custom != null) {
                custom.deleteIcon();
            }
            sync();
            return;
        }
        loadIcon(id, url, who);
    }

    /** Downloads the image off the main thread, then registers it with Dynmap on the main thread. */
    private void loadIcon(String id, String url, Player who) {
        pendingOrFailed.put(id, url);
        int size = iconSize();
        CompletableFuture.supplyAsync(() -> {
            try {
                return shrink(download(url), size);
            } catch (IOException | InterruptedException exception) {
                throw new RuntimeException(exception.getMessage(), exception);
            }
        }).whenComplete((png, failure) -> {
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> registerIcon(id, url, who, png, failure));
            }
        });
    }

    private void registerIcon(String id, String url, Player who, byte[] png, Throwable failure) {
        if (markers == null || !url.equals(books.pointIconUrl(id))) {
            return; // Dynmap went away, or the URL was changed again meanwhile.
        }
        if (failure != null) {
            Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
            plugin.getLogger().warning("アイコン画像を読み込めませんでした (" + url + "): " + cause.getMessage());
            if (who != null && who.isOnline()) {
                Msg.error(who, "画像を読み込めませんでした: " + cause.getMessage());
            }
            return; // Stays in pendingOrFailed so sync() does not retry every few seconds.
        }
        String iconId = iconId(id);
        // Recreated rather than updated, since Dynmap picks the display size when an icon is made.
        MarkerIcon old = markers.getMarkerIcon(iconId);
        if (old != null) {
            old.deleteIcon();
        }
        MarkerIcon icon = markers.createMarkerIcon(iconId, books.pointName(id), new ByteArrayInputStream(png));
        if (icon == null) {
            if (who != null && who.isOnline()) {
                Msg.error(who, "Dynmap にアイコンを登録できませんでした。");
            }
            return;
        }
        pendingOrFailed.remove(id);
        loadedIcons.put(id, url);
        sync();
        if (who != null && who.isOnline()) {
            Msg.ok(who, "アイコンを地図に反映しました。");
        }
    }

    private byte[] download(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "SimpleTeleport (Minecraft server plugin)")
                .GET()
                .build();
        HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode());
        }
        byte[] body = response.body();
        if (body.length > MAX_IMAGE_BYTES) {
            throw new IOException("画像が大きすぎます（5MBまで）");
        }
        return body;
    }

    /** config: dynmap.icon-size, one of the sizes Dynmap shows (8, 16, 32). */
    private int iconSize() {
        int size = plugin.getConfig().getInt("dynmap.icon-size", 32);
        return size <= 8 ? 8 : size <= 16 ? 16 : 32;
    }

    /** Fits the image into a transparent size x size PNG, keeping its proportions. */
    private static byte[] shrink(byte[] data, int size) throws IOException {
        BufferedImage source = ImageIO.read(new ByteArrayInputStream(data));
        if (source == null) {
            throw new IOException("画像として読み込めません（PNG / JPG / GIF のみ）");
        }
        double scale = Math.min((double) size / source.getWidth(), (double) size / source.getHeight());
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage icon = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = icon.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, (size - width) / 2, (size - height) / 2, width, height, null);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(icon, "png", out);
        return out.toByteArray();
    }

    /** Dynmap icon ids allow only simple characters; point ids may be anything. */
    private static String iconId(String pointId) {
        return ICON_PREFIX + UUID.nameUUIDFromBytes(pointId.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString().replace("-", "");
    }

    // ---- Markers

    /**
     * Adds, moves, relabels and removes markers so they match books.yml. Each group is its own
     * layer ("共有テレポート: グループ"), visible from the start only if config says so.
     */
    private void sync() {
        if (markers == null) {
            return;
        }
        MarkerIcon defaultIcon = markers.getMarkerIcon(DEFAULT_ICON);

        Set<String> live = new HashSet<>();
        Map<String, Set<String>> liveBySet = new HashMap<>();
        for (String id : books.pointIds()) {
            Location location = books.pointLocation(id);
            if (location == null) {
                continue;
            }
            MarkerSet set = groupSet(books.pointGroup(id));
            if (set == null) {
                continue;
            }
            live.add(id);
            liveBySet.computeIfAbsent(set.getMarkerSetID(), key -> new HashSet<>()).add(id);
            MarkerIcon icon = iconFor(id, defaultIcon);
            String world = location.getWorld().getName();
            String label = books.pointName(id);
            String description = description(id);
            Marker marker = set.findMarker(id);
            if (marker == null) {
                marker = set.createMarker(id, label, false, world, location.getX(), location.getY(), location.getZ(),
                        icon, false);
                if (marker != null) {
                    marker.setDescription(description);
                }
                continue;
            }
            if (!world.equals(marker.getWorld()) || marker.getX() != location.getX()
                    || marker.getY() != location.getY() || marker.getZ() != location.getZ()) {
                marker.setLocation(world, location.getX(), location.getY(), location.getZ());
            }
            if (!Objects.equals(marker.getLabel(), label)) {
                marker.setLabel(label);
            }
            if (!Objects.equals(marker.getDescription(), description)) {
                marker.setDescription(description);
            }
            if (icon != null && marker.getMarkerIcon() != icon) {
                marker.setMarkerIcon(icon);
            }
        }
        // Our layers: drop emptied groups (and the old single layer), and markers that left a group.
        for (MarkerSet set : new HashSet<>(markers.getMarkerSets())) {
            String setId = set.getMarkerSetID();
            if (!setId.startsWith(SET_ID)) {
                continue;
            }
            Set<String> keep = liveBySet.getOrDefault(setId, Set.of());
            for (Marker marker : new HashSet<>(set.getMarkers())) {
                if (!keep.contains(marker.getMarkerID())) {
                    marker.deleteMarker();
                }
            }
            if (keep.isEmpty()) {
                set.deleteMarkerSet();
            }
        }
        // Custom icons of points that no longer exist.
        for (String id : new HashSet<>(loadedIcons.keySet())) {
            if (!live.contains(id)) {
                MarkerIcon custom = markers.getMarkerIcon(iconId(id));
                if (custom != null) {
                    custom.deleteIcon();
                }
                loadedIcons.remove(id);
                pendingOrFailed.remove(id);
            }
        }
    }

    /** The group's layer, created if missing; its label and start visibility kept up to date. */
    private MarkerSet groupSet(String group) {
        String setId = SET_ID + ".group." + UUID.nameUUIDFromBytes(group.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString().replace("-", "");
        String label = SET_LABEL + ": " + group;
        MarkerSet set = markers.getMarkerSet(setId);
        if (set == null) {
            set = markers.createMarkerSet(setId, label, null, false);
            if (set == null) {
                return null;
            }
        }
        if (!label.equals(set.getMarkerSetLabel())) {
            set.setMarkerSetLabel(label);
        }
        boolean hide = !MapSettings.shownByDefault(plugin, group);
        if (set.getHideByDefault() != hide) {
            set.setHideByDefault(hide);
        }
        return set;
    }

    /**
     * The point's own icon once its image is loaded; otherwise the default, starting a download
     * when the URL has not been tried yet (for example after a restart).
     */
    private MarkerIcon iconFor(String id, MarkerIcon defaultIcon) {
        String url = books.pointIconUrl(id);
        if (url == null) {
            return defaultIcon;
        }
        MarkerIcon custom = markers.getMarkerIcon(iconId(id));
        if (custom != null && url.equals(loadedIcons.get(id))) {
            return custom;
        }
        if (!url.equals(pendingOrFailed.get(id))) {
            loadIcon(id, url, null);
        }
        return custom != null ? custom : defaultIcon;
    }

    /** The popup shown when the marker is clicked on the map. */
    private String description(String id) {
        StringBuilder html = new StringBuilder()
                .append("<div style=\"font-weight:bold;font-size:120%\">").append(escape(books.pointName(id))).append("</div>")
                .append("<div>グループ: ").append(escape(books.pointGroup(id))).append("</div>");
        String creator = books.pointCreator(id);
        if (creator != null && !creator.isBlank()) {
            html.append("<div>登録者: ").append(escape(creator)).append("</div>");
        }
        html.append("<div style=\"color:#888\">共有テレポートの本から移動できます</div>");
        return html.toString();
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
