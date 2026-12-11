package com.alpha6000.simpleteleport.effect;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * The effects worn for one teleport, fixed when it starts. A broken effect is logged once and
 * skipped, so it can never stop the teleport itself.
 */
public final class EffectSet {
    private static final Set<String> reported = new HashSet<>();

    private final List<WarpEffect> effects;

    EffectSet(List<WarpEffect> effects) {
        this.effects = List.copyOf(effects);
    }

    public void start(Player player) {
        each(effect -> effect.start(player));
    }

    public void tick(Player player, Location destination, int elapsed, int total) {
        each(effect -> effect.tick(player, destination, elapsed, total));
    }

    public void end(Player player) {
        each(effect -> effect.end(player));
    }

    public void departure(Player player, Location from) {
        each(effect -> effect.departure(player, from));
    }

    public void arrival(Player player, Location at) {
        each(effect -> effect.arrival(player, at));
    }

    private void each(Consumer<WarpEffect> step) {
        for (WarpEffect effect : effects) {
            try {
                step.accept(effect);
            } catch (RuntimeException exception) {
                if (reported.add(effect.id())) {
                    JavaPlugin.getProvidingPlugin(EffectSet.class).getLogger().log(Level.WARNING,
                            "ワープ演出 " + effect.id() + " でエラーが起きました", exception);
                }
            }
        }
    }
}
