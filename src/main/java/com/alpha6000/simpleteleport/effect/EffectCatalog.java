package com.alpha6000.simpleteleport.effect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Every effect, in shop order. The plain theme is free; everything else is sold. */
public final class EffectCatalog {
    private static final Map<String, WarpEffect> BY_ID = new LinkedHashMap<>();
    private static final Map<EffectCategory, WarpEffect> PLAIN = new EnumMap<>(EffectCategory.class);
    private static final Map<EffectCategory, List<WarpEffect>> SOLD = new EnumMap<>(EffectCategory.class);

    static {
        for (WarpEffect effect : PlainTheme.all()) {
            PLAIN.put(effect.category(), effect);
            BY_ID.put(effect.id(), effect);
        }
        for (EffectCategory category : EffectCategory.values()) {
            SOLD.put(category, new ArrayList<>());
        }
        List<List<WarpEffect>> themes = List.of(MagicTheme.all(), SakuraTheme.all(), FlameTheme.all(),
                SnowTheme.all(), ThunderTheme.all(), ShadowTheme.all(), MobTheme.all(), TntTheme.all(), FunTheme.all(),
                SillyTheme.all());
        for (List<WarpEffect> theme : themes) {
            for (WarpEffect effect : theme) {
                SOLD.get(effect.category()).add(effect);
                BY_ID.put(effect.id(), effect);
            }
        }
    }

    private EffectCatalog() {
    }

    /** On disable: undo anything an effect changed on a player (the shrinking). */
    public static void shutdown() {
        FunTheme.resetAll();
    }

    /** Null for an unknown id (an effect removed in a later version). */
    public static WarpEffect byId(String id) {
        return BY_ID.get(id);
    }

    /** The free effect used in a category where nothing is worn. */
    public static WarpEffect plain(EffectCategory category) {
        return PLAIN.get(category);
    }

    public static boolean isPlain(WarpEffect effect) {
        return PLAIN.get(effect.category()) == effect;
    }

    /** The effects for sale in a category. */
    public static List<WarpEffect> sold(EffectCategory category) {
        return Collections.unmodifiableList(SOLD.get(category));
    }

    public static List<String> soldIds() {
        List<String> ids = new ArrayList<>();
        for (EffectCategory category : EffectCategory.values()) {
            for (WarpEffect effect : SOLD.get(category)) {
                ids.add(effect.id());
            }
        }
        return ids;
    }
}
