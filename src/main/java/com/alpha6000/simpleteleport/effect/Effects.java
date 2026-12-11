package com.alpha6000.simpleteleport.effect;

import com.alpha6000.simpleteleport.data.PlayerEffects;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Who owns and wears which effects, what they cost, and buying them. */
public final class Effects {
    /** Holders of this may wear every effect without buying it. */
    public static final String ALL_PERMISSION = "simpleteleport.effects.all";

    private static final int DEFAULT_MAX_EQUIPPED = 3;
    private static final Map<EffectCategory, Double> DEFAULT_PRICES = Map.of(
            EffectCategory.SOUND, 500.0,
            EffectCategory.WARP, 1000.0,
            EffectCategory.DESTINATION, 1000.0);

    public enum BuyResult { BOUGHT, ALREADY_OWNED, NO_ECONOMY, NOT_ENOUGH_MONEY }

    public enum WearResult { PUT_ON, TOOK_OFF, NOT_OWNED, FULL }

    private final PlayerEffects store;
    private final Wallet wallet;
    private int maxEquipped = DEFAULT_MAX_EQUIPPED;
    private final Map<EffectCategory, Double> categoryPrices = new EnumMap<>(EffectCategory.class);
    private final Map<String, Double> itemPrices = new HashMap<>();

    public Effects(PlayerEffects store, Wallet wallet) {
        this.store = store;
        this.wallet = wallet;
    }

    /** config.yml's "effects" section; read again on /stp admin reload. */
    public void load(FileConfiguration config) {
        maxEquipped = Math.max(1, config.getInt("effects.max-equipped", DEFAULT_MAX_EQUIPPED));
        for (EffectCategory category : EffectCategory.values()) {
            categoryPrices.put(category, Math.max(0, config.getDouble("effects.price." + category.id(),
                    DEFAULT_PRICES.get(category))));
        }
        itemPrices.clear();
        ConfigurationSection items = config.getConfigurationSection("effects.prices");
        if (items != null) {
            for (String id : items.getKeys(false)) {
                itemPrices.put(id, Math.max(0, items.getDouble(id)));
            }
        }
    }

    public Wallet wallet() {
        return wallet;
    }

    /** How many effects of one category a player may wear at once. */
    public int maxEquipped() {
        return maxEquipped;
    }

    public double price(WarpEffect effect) {
        if (EffectCatalog.isPlain(effect)) {
            return 0;
        }
        return itemPrices.getOrDefault(effect.id(), categoryPrices.getOrDefault(effect.category(), 0.0));
    }

    /** Free with the all-effects permission; otherwise bought (or free by price). */
    public boolean owns(Player player, WarpEffect effect) {
        return EffectCatalog.isPlain(effect) || player.hasPermission(ALL_PERMISSION) || price(effect) <= 0
                || store.owned(player.getUniqueId()).contains(effect.id());
    }

    /** What the player has on in a category, without the plain stand-in. */
    public List<WarpEffect> worn(Player player, EffectCategory category) {
        List<WarpEffect> worn = new ArrayList<>();
        for (String id : store.equipped(player.getUniqueId(), category.id())) {
            WarpEffect effect = EffectCatalog.byId(id);
            if (effect != null && effect.category() == category && owns(player, effect) && worn.size() < maxEquipped) {
                worn.add(effect);
            }
        }
        return worn;
    }

    /** Everything to play for this player's teleport; the plain effect fills an empty category. */
    public EffectSet forPlayer(Player player) {
        List<WarpEffect> effects = new ArrayList<>();
        for (EffectCategory category : EffectCategory.values()) {
            List<WarpEffect> worn = worn(player, category);
            effects.addAll(worn.isEmpty() ? List.of(EffectCatalog.plain(category)) : worn);
        }
        return new EffectSet(effects);
    }

    /** A set of just these effects, for trying one on in the shop. */
    public static EffectSet only(WarpEffect... effects) {
        return new EffectSet(List.of(effects));
    }

    public BuyResult buy(Player player, WarpEffect effect) {
        if (owns(player, effect)) {
            return BuyResult.ALREADY_OWNED;
        }
        if (!wallet.available()) {
            return BuyResult.NO_ECONOMY;
        }
        if (!wallet.withdraw(player, price(effect))) {
            return BuyResult.NOT_ENOUGH_MONEY;
        }
        store.addOwned(player.getUniqueId(), effect.id());
        return BuyResult.BOUGHT;
    }

    /** Puts the effect on, or takes it off if it is already on. */
    public WearResult toggle(Player player, WarpEffect effect) {
        if (!owns(player, effect)) {
            return WearResult.NOT_OWNED;
        }
        EffectCategory category = effect.category();
        List<String> ids = new ArrayList<>(worn(player, category).stream().map(WarpEffect::id).toList());
        if (ids.remove(effect.id())) {
            store.setEquipped(player.getUniqueId(), category.id(), ids);
            return WearResult.TOOK_OFF;
        }
        if (ids.size() >= maxEquipped) {
            return WearResult.FULL;
        }
        ids.add(effect.id());
        store.setEquipped(player.getUniqueId(), category.id(), ids);
        return WearResult.PUT_ON;
    }

    /** Back to the plain effect in a category. */
    public void takeOffAll(Player player, EffectCategory category) {
        store.setEquipped(player.getUniqueId(), category.id(), List.of());
    }
}
