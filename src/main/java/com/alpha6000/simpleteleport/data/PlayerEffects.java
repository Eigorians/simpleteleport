package com.alpha6000.simpleteleport.data;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The warp effects each player has bought and has on, kept under "effects" in data.yml by effect id. */
public final class PlayerEffects {
    private final DataStore store;

    public PlayerEffects(DataStore store) {
        this.store = store;
    }

    private FileConfiguration data() {
        return store.config();
    }

    private static String path(UUID playerId) {
        return "effects." + playerId;
    }

    public Set<String> owned(UUID playerId) {
        return new LinkedHashSet<>(data().getStringList(path(playerId) + ".owned"));
    }

    public void addOwned(UUID playerId, String effectId) {
        Set<String> owned = owned(playerId);
        if (owned.add(effectId)) {
            data().set(path(playerId) + ".owned", new ArrayList<>(owned));
            store.save();
        }
    }

    /** The ids worn in a category, in the order they were put on. */
    public List<String> equipped(UUID playerId, String categoryId) {
        return new ArrayList<>(data().getStringList(path(playerId) + ".equipped." + categoryId));
    }

    public void setEquipped(UUID playerId, String categoryId, List<String> effectIds) {
        data().set(path(playerId) + ".equipped." + categoryId, effectIds.isEmpty() ? null : new ArrayList<>(effectIds));
        store.save();
    }
}
