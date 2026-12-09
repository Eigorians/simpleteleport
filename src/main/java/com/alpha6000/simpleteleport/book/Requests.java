package com.alpha6000.simpleteleport.book;

import com.alpha6000.simpleteleport.Settings;
import com.alpha6000.simpleteleport.util.Locations;
import com.alpha6000.simpleteleport.util.Yamls;
import com.alpha6000.simpleteleport.util.Perms;
import com.alpha6000.simpleteleport.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Shared-point registration requests from players, kept in requests.yml until an admin decides. */
public final class Requests implements Listener {
    /** Pending requests one player may have at a time, against spam. */
    static final int MAX_PER_PLAYER = 3;
    static final int MAX_COMMENT_LENGTH = 100;

    record Request(String id, UUID playerId, String playerName, String group, String name,
                   String comment, Location location) {
    }

    private final Plugin plugin;
    private final File file;
    private YamlConfiguration data;

    public Requests(Plugin plugin) {
        this.plugin = plugin;
        file = new File(plugin.getDataFolder(), "requests.yml");
        data = YamlConfiguration.loadConfiguration(file);
    }

    public boolean reload() {
        try {
            data = Yamls.load(file);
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
        if (group.length() > Settings.MAX_NAME_LENGTH || name.length() > Settings.MAX_NAME_LENGTH) {
            return "グループと名前は" + Settings.MAX_NAME_LENGTH + "文字以内にしてください。";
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
            yaml.set(id + ".location", Locations.tidy(player.getLocation()));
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

    /** Tells admins who join that requests are waiting (a little later, so it is not buried in join messages). */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            int pending = count();
            if (pending > 0 && player.isOnline() && Perms.isAdmin(player)) {
                Msg.info(player, "共有地点の登録申請が " + pending + " 件あります（スタンドの本の「申請」から確認）。");
            }
        }, 40L);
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
