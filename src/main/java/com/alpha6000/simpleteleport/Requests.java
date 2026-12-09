package com.alpha6000.simpleteleport;

import org.bukkit.Location;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Shared-point registration requests from players, kept in requests.yml until an admin decides. */
final class Requests {
    /** Pending requests one player may have at a time, against spam. */
    static final int MAX_PER_PLAYER = 3;
    static final int MAX_COMMENT_LENGTH = 100;

    record Request(String id, UUID playerId, String playerName, String group, String name,
                   String comment, Location location) {
    }

    private final Plugin plugin;
    private final File file;
    private YamlConfiguration data;

    Requests(Plugin plugin) {
        this.plugin = plugin;
        file = new File(plugin.getDataFolder(), "requests.yml");
        data = YamlConfiguration.loadConfiguration(file);
    }

    boolean reload() {
        try {
            data = TeleportBooks.loadYaml(file);
            return true;
        } catch (IOException | InvalidConfigurationException exception) {
            plugin.getLogger().warning("requests.yml の再読み込みに失敗しました: " + exception.getMessage());
            return false;
        }
    }

    /** Files a request for the player's current location; returns an error message, or null. */
    String submit(Player player, String group, String name, String comment) {
        if (group.isBlank() || name.isBlank()) {
            return "グループと地点の名前を入力してください。";
        }
        if (group.length() > Simpleteleport.MAX_NAME_LENGTH || name.length() > Simpleteleport.MAX_NAME_LENGTH) {
            return "グループと名前は" + Simpleteleport.MAX_NAME_LENGTH + "文字以内にしてください。";
        }
        if (comment.length() > MAX_COMMENT_LENGTH) {
            return "コメントは" + MAX_COMMENT_LENGTH + "文字以内にしてください。";
        }
        long pending = all().stream().filter(request -> request.playerId().equals(player.getUniqueId())).count();
        if (pending >= MAX_PER_PLAYER) {
            return "審査待ちの申請が" + MAX_PER_PLAYER + "件あります。結果が出るまでお待ちください。";
        }
        String id = UUID.randomUUID().toString();
        return update(yaml -> {
            yaml.set(id + ".player", player.getUniqueId().toString());
            yaml.set(id + ".player-name", player.getName());
            yaml.set(id + ".group", group);
            yaml.set(id + ".name", name);
            yaml.set(id + ".comment", comment);
            yaml.set(id + ".location", Spots.tidy(player.getLocation()));
        }) ? null : "申請の保存に失敗しました。";
    }

    /** Oldest first. Requests whose world is not loaded are listed with a null location. */
    List<Request> all() {
        List<Request> requests = new ArrayList<>();
        for (String id : data.getKeys(false)) {
            Request request = get(id);
            if (request != null) {
                requests.add(request);
            }
        }
        return requests;
    }

    Request get(String id) {
        if (!data.isConfigurationSection(id)) {
            return null;
        }
        UUID playerId;
        try {
            playerId = UUID.fromString(data.getString(id + ".player", ""));
        } catch (IllegalArgumentException exception) {
            return null;
        }
        Location location;
        try {
            location = data.getLocation(id + ".location");
        } catch (IllegalArgumentException exception) {
            location = null;
        }
        return new Request(id, playerId, data.getString(id + ".player-name", "?"),
                data.getString(id + ".group", ""), data.getString(id + ".name", ""),
                data.getString(id + ".comment", ""), location);
    }

    int count() {
        return data.getKeys(false).size();
    }

    boolean remove(String id) {
        return update(yaml -> yaml.set(id, null));
    }

    private boolean update(Consumer<YamlConfiguration> change) {
        YamlConfiguration updated = new YamlConfiguration();
        try {
            updated.loadFromString(data.saveToString());
            change.accept(updated);
            updated.save(file);
            data = updated;
            return true;
        } catch (Exception exception) {
            plugin.getLogger().warning("requests.yml の保存に失敗しました: " + exception.getMessage());
            return false;
        }
    }
}
