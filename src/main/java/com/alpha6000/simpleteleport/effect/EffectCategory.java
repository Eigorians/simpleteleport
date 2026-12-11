package com.alpha6000.simpleteleport.effect;

import org.bukkit.Material;

/** The three kinds of warp effect sold in the shop; a player wears up to a few of each at once. */
public enum EffectCategory {
    SOUND("sound", "ワープ音", Material.NOTE_BLOCK, "待機中・出発・到着の音"),
    WARP("warp", "ワープパーティクル", Material.BLAZE_POWDER, "待機中と出発の時、自分のまわり（や体）に出る"),
    DESTINATION("destination", "ワープ先パーティクル", Material.ENDER_EYE, "待機中と到着の時、ワープ先に出る");

    private final String id;
    private final String label;
    private final Material icon;
    private final String description;

    EffectCategory(String id, String label, Material icon, String description) {
        this.id = id;
        this.label = label;
        this.icon = icon;
        this.description = description;
    }

    /** Key in config.yml and data.yml. */
    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public Material icon() {
        return icon;
    }

    public String description() {
        return description;
    }
}
