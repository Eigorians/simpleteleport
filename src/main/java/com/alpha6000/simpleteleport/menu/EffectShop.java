package com.alpha6000.simpleteleport.menu;

import com.alpha6000.simpleteleport.effect.EffectCatalog;
import com.alpha6000.simpleteleport.effect.EffectCategory;
import com.alpha6000.simpleteleport.effect.EffectSet;
import com.alpha6000.simpleteleport.effect.Effects;
import com.alpha6000.simpleteleport.effect.WarpEffect;
import com.alpha6000.simpleteleport.effect.Wallet;
import com.alpha6000.simpleteleport.util.Msg;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The warp effect shop. The first page picks a category; each category has its own page with
 * the free plain effect first and the ones for sale after it. Left click buys, puts on or takes
 * off; right click tries the effect on the spot.
 *
 * <pre>
 * ▪ ▪ ▪ ▪ [所持金] ▪ ▪ ▪ ▪        ▪ ▪ ▪ [種類] ▪ [所持金] ▪ ▪ ▪
 *                                 ▪ [無料] [1] [2] [3] [4] [5] [6] ▪
 *   [音]   [ワープ]   [ワープ先]   ▪ [7] ...                      ▪
 *                                 ▪ ...                           ▪
 *                                 ▪ ...                           ▪
 * [戻る] ▪ ▪ ▪ [?] ▪ ▪ ▪ [×]      [戻る] ▪ ▪ ▪ [?] ▪ ▪ ▪ [×]
 * </pre>
 */
public final class EffectShop implements Listener {
    private static final int SIZE = 54;
    private static final int BALANCE = 4;
    private static final int PAGE_CATEGORY = 3;
    private static final int PAGE_BALANCE = 5;
    private static final int BACK = 45;
    private static final int HELP = 49;
    private static final int CLOSE = 53;
    /** Where the three categories sit on the first page. */
    private static final int[] CATEGORY_SLOTS = {20, 22, 24};
    /** A preview counts down this long before the effect "teleports". */
    private static final int PREVIEW_TICKS = 40;
    /** The preview arrives this many blocks in front of the player. */
    private static final double PREVIEW_DISTANCE = 4;

    private static final ClickCallback.Options BUTTON_OPTIONS = ClickCallback.Options.builder()
            .uses(1).lifetime(Duration.ofMinutes(5)).build();

    private final Plugin plugin;
    private final Effects effects;
    private final Consumer<Player> openMenu;
    private final Set<UUID> previewing = new HashSet<>();

    /** openMenu: the /stp menu, for the back button. */
    public EffectShop(Plugin plugin, Effects effects, Consumer<Player> openMenu) {
        this.plugin = plugin;
        this.effects = effects;
        this.openMenu = openMenu;
    }

    /** The inventory index of the n-th effect on a category page: 4 rows of 7 inside the border. */
    private static int effectSlot(int n) {
        return 10 + (n / 7) * 9 + n % 7;
    }

    /** Free plain effect first, then the ones for sale. */
    private static List<WarpEffect> pageEffects(EffectCategory category) {
        List<WarpEffect> list = new ArrayList<>();
        list.add(EffectCatalog.plain(category));
        list.addAll(EffectCatalog.sold(category));
        return list.subList(0, Math.min(list.size(), 28));
    }

    /** The first page: pick a category. */
    public void open(Player player) {
        Inventory inventory = frame(player, null, Component.text("ワープ演出", NamedTextColor.DARK_PURPLE));
        inventory.setItem(BALANCE, balanceItem(player));
        EffectCategory[] categories = EffectCategory.values();
        for (int i = 0; i < categories.length; i++) {
            inventory.setItem(CATEGORY_SLOTS[i], categoryItem(player, categories[i], true));
        }
        inventory.setItem(BACK, item(Material.ARROW, plain("テレポートメニューに戻る", NamedTextColor.WHITE), List.of()));
        player.openInventory(inventory);
    }

    /** One category's page. */
    public void open(Player player, EffectCategory category) {
        Inventory inventory = frame(player, category, Component.text("ワープ演出: " + category.label(), NamedTextColor.DARK_PURPLE));
        inventory.setItem(PAGE_CATEGORY, categoryItem(player, category, false));
        inventory.setItem(PAGE_BALANCE, balanceItem(player));
        List<WarpEffect> list = pageEffects(category);
        for (int n = 0; n < list.size(); n++) {
            WarpEffect effect = list.get(n);
            inventory.setItem(effectSlot(n), EffectCatalog.isPlain(effect) ? plainItem(player, category) : effectItem(player, effect));
        }
        inventory.setItem(BACK, item(Material.ARROW, plain("種類の選択に戻る", NamedTextColor.WHITE), List.of()));
        player.openInventory(inventory);
    }

    private void open(Player player, Holder holder) {
        if (holder.category == null) {
            open(player);
        } else {
            open(player, holder.category);
        }
    }

    /** The border, help and close buttons shared by both pages. */
    private Inventory frame(Player player, EffectCategory category, Component title) {
        Holder holder = new Holder(category);
        Inventory inventory = Bukkit.createInventory(holder, SIZE, title);
        holder.inventory = inventory;
        ItemStack border = filler(Material.BLACK_STAINED_GLASS_PANE);
        for (int index = 0; index < SIZE; index++) {
            if (index < 9 || index >= 45 || (category != null && (index % 9 == 0 || index % 9 == 8))) {
                inventory.setItem(index, border);
            }
        }
        inventory.setItem(HELP, item(Material.KNOWLEDGE_BOOK, plain("使い方", NamedTextColor.YELLOW), List.of(
                gray("ワープ音・ワープパーティクル・ワープ先パーティクルを"),
                gray("それぞれ " + effects.maxEquipped() + " つまで同時に付けられます。"),
                gray("何も付けていない種類は無料の地味な演出になります。"),
                gray(""),
                hint("左クリック", "購入 / 付ける / 外す"),
                hint("右クリック", "その場で試す"))));
        inventory.setItem(CLOSE, item(Material.BARRIER, plain("閉じる", NamedTextColor.RED), List.of()));
        return inventory;
    }

    private ItemStack balanceItem(Player player) {
        Wallet wallet = effects.wallet();
        List<Component> lore = new ArrayList<>();
        if (wallet.available()) {
            lore.add(info("所持金", wallet.format(wallet.balance(player))));
        } else {
            lore.add(plain("経済プラグインが無いため購入できません", NamedTextColor.RED));
        }
        if (player.hasPermission(Effects.ALL_PERMISSION)) {
            lore.add(plain("権限により全ての演出を無料で使えます", NamedTextColor.GREEN));
        }
        return item(Material.GOLD_INGOT, plain("ワープ演出ショップ", NamedTextColor.GOLD), lore);
    }

    private ItemStack categoryItem(Player player, EffectCategory category, boolean button) {
        List<WarpEffect> worn = effects.worn(player, category);
        int owned = 0;
        for (WarpEffect effect : EffectCatalog.sold(category)) {
            if (effects.owns(player, effect)) {
                owned++;
            }
        }
        List<Component> lore = new ArrayList<>();
        lore.add(gray(category.description()));
        lore.add(info("持っている", owned + " / " + EffectCatalog.sold(category).size()));
        lore.add(info("装備中", worn.size() + " / " + effects.maxEquipped()));
        for (WarpEffect effect : worn) {
            lore.add(plain("・" + effect.name(), NamedTextColor.AQUA));
        }
        if (button) {
            lore.add(gray(""));
            lore.add(hint("クリック", "一覧を開く"));
        }
        return item(category.icon(), plain(category.label(), NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.BOLD, true), lore);
    }

    private ItemStack plainItem(Player player, EffectCategory category) {
        WarpEffect effect = EffectCatalog.plain(category);
        boolean inUse = effects.worn(player, category).isEmpty();
        List<Component> lore = new ArrayList<>();
        lore.add(gray(effect.description()));
        lore.add(plain("無料・何も付けていない時に使われます", NamedTextColor.GREEN));
        lore.add(gray(""));
        lore.add(inUse ? plain("使用中", NamedTextColor.GREEN) : hint("左クリック", "全部外してこれに戻す"));
        lore.add(hint("右クリック", "試す"));
        ItemStack stack = item(effect.icon(), plain(effect.name(), NamedTextColor.WHITE), lore);
        if (inUse) {
            stack.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        }
        return stack;
    }

    private ItemStack effectItem(Player player, WarpEffect effect) {
        boolean owned = effects.owns(player, effect);
        boolean worn = effects.worn(player, effect.category()).contains(effect);
        List<Component> lore = new ArrayList<>();
        lore.add(gray(effect.description()));
        lore.add(gray(""));
        if (worn) {
            lore.add(plain("装備中", NamedTextColor.GREEN));
            lore.add(hint("左クリック", "外す"));
        } else if (owned) {
            lore.add(plain("購入済み", NamedTextColor.AQUA));
            lore.add(hint("左クリック", "付ける"));
        } else {
            lore.add(info("値段", effects.wallet().format(effects.price(effect))));
            lore.add(hint("左クリック", "購入"));
        }
        lore.add(hint("右クリック", "試す"));
        TextColor color = worn ? NamedTextColor.GREEN : owned ? NamedTextColor.AQUA : NamedTextColor.GRAY;
        ItemStack stack = item(effect.icon(), plain(effect.name(), color).decoration(TextDecoration.BOLD, owned), lore);
        if (worn) {
            stack.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        }
        return stack;
    }

    /** The effect at an inventory index of a category page, or null. */
    private static WarpEffect effectAt(EffectCategory category, int index) {
        List<WarpEffect> list = pageEffects(category);
        for (int n = 0; n < list.size(); n++) {
            if (effectSlot(n) == index) {
                return list.get(n);
            }
        }
        return null;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != holder.inventory) {
            return;
        }
        int index = event.getRawSlot();
        if (index == CLOSE) {
            player.closeInventory();
            return;
        }
        if (index == BACK) {
            if (holder.category == null) {
                openMenu.accept(player);
            } else {
                open(player);
            }
            return;
        }
        if (holder.category == null) {
            for (int i = 0; i < CATEGORY_SLOTS.length; i++) {
                if (CATEGORY_SLOTS[i] == index) {
                    open(player, EffectCategory.values()[i]);
                }
            }
            return;
        }
        WarpEffect effect = effectAt(holder.category, index);
        if (effect == null) {
            return;
        }
        if (event.isRightClick()) {
            preview(player, effect);
        } else if (EffectCatalog.isPlain(effect)) {
            effects.takeOffAll(player, effect.category());
            open(player, holder);
        } else if (!effects.owns(player, effect)) {
            confirmPurchase(player, effect);
        } else {
            wear(player, effect);
            open(player, holder);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    private void wear(Player player, WarpEffect effect) {
        switch (effects.toggle(player, effect)) {
            case PUT_ON -> {
                player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 0.8f, 1.2f);
                Msg.ok(player, "「" + effect.name() + "」を付けました。");
            }
            case TOOK_OFF -> {
                player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.8f, 0.8f);
                Msg.warn(player, "「" + effect.name() + "」を外しました。");
            }
            case FULL -> Msg.error(player, effect.category().label() + "は " + effects.maxEquipped()
                    + " つまでです。どれかを外してから付けてください。");
            case NOT_OWNED -> Msg.error(player, "まだ購入していません。");
        }
    }

    private void confirmPurchase(Player player, WarpEffect effect) {
        Wallet wallet = effects.wallet();
        if (!wallet.available()) {
            Msg.error(player, "経済プラグインが無いため購入できません。");
            return;
        }
        double price = effects.price(effect);
        List<DialogBody> body = List.of(
                DialogBody.plainMessage(Component.text(effect.category().label() + "「" + effect.name() + "」")),
                DialogBody.plainMessage(Component.text(effect.description(), NamedTextColor.GRAY)),
                DialogBody.plainMessage(Component.text("値段: " + wallet.format(price), NamedTextColor.YELLOW)),
                DialogBody.plainMessage(Component.text("所持金: " + wallet.format(wallet.balance(player)), NamedTextColor.GRAY)));
        ActionButton yes = button("購入する", NamedTextColor.GREEN, wallet.format(price) + " を支払います", p -> {
            switch (effects.buy(p, effect)) {
                case BOUGHT -> {
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
                    Msg.ok(p, "「" + effect.name() + "」を " + wallet.format(price) + " で購入しました。");
                    // Bought to be used: put it on straight away when there is room.
                    if (effects.worn(p, effect.category()).size() < effects.maxEquipped()) {
                        wear(p, effect);
                    }
                }
                case ALREADY_OWNED -> Msg.info(p, "すでに持っています。");
                case NOT_ENOUGH_MONEY -> Msg.error(p, "お金が足りません。");
                case NO_ECONOMY -> Msg.error(p, "経済プラグインが無いため購入できません。");
            }
            reopen(p, effect.category());
        });
        ActionButton no = button("やめる", NamedTextColor.WHITE, "ショップに戻る", p -> reopen(p, effect.category()));
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text("購入の確認", NamedTextColor.GOLD))
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.confirmation(yes, no)));
        player.closeInventory();
        player.showDialog(dialog);
    }

    /** Plays the effect on the spot: a short countdown, then a "teleport" a few blocks ahead. */
    private void preview(Player player, WarpEffect effect) {
        if (!previewing.add(player.getUniqueId())) {
            Msg.bar(player, NamedTextColor.RED, "試している途中です");
            return;
        }
        player.closeInventory();
        Msg.bar(player, NamedTextColor.LIGHT_PURPLE, "お試し: " + effect.name());
        EffectSet set = Effects.only(effect);
        Vector ahead = player.getLocation().getDirection().setY(0);
        if (ahead.lengthSquared() < 1.0E-4) {
            ahead = new Vector(1, 0, 0);
        }
        Location arrival = player.getLocation().add(ahead.normalize().multiply(PREVIEW_DISTANCE));
        set.start(player);
        int[] elapsed = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            int tick = ++elapsed[0];
            if (!player.isOnline()) {
                task.cancel();
                set.end(player);
                previewing.remove(player.getUniqueId());
                return;
            }
            if (tick < PREVIEW_TICKS) {
                set.tick(player, arrival, tick, PREVIEW_TICKS);
                return;
            }
            task.cancel();
            set.end(player);
            set.departure(player, player.getLocation());
            set.arrival(player, arrival);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                previewing.remove(player.getUniqueId());
                if (player.isOnline()) {
                    open(player, effect.category());
                }
            }, 30L);
        }, 1L, 1L);
    }

    /** Next tick, so the chest opens after the client has closed the dialog. */
    private void reopen(Player player, EffectCategory category) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                open(player, category);
            }
        });
    }

    private static ActionButton button(String label, NamedTextColor color, String tooltip, Consumer<Player> action) {
        return ActionButton.builder(Component.text(label, color))
                .tooltip(Component.text(tooltip))
                .width(150)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player player) {
                        action.accept(player);
                    }
                }, BUTTON_OPTIONS))
                .build();
    }

    // ---- Item helpers

    private static ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        meta.lore(lore.stream().map(line -> line.decoration(TextDecoration.ITALIC, false)).toList());
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack filler(Material material) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setHideTooltip(true);
        stack.setItemMeta(meta);
        return stack;
    }

    private static Component plain(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static Component gray(String text) {
        return plain(text, NamedTextColor.GRAY);
    }

    private static Component info(String label, String value) {
        return Component.text(label + ": ", NamedTextColor.GRAY).append(Component.text(value, NamedTextColor.WHITE));
    }

    private static Component hint(String action, String result) {
        return Component.text("▶ " + action + ": ", NamedTextColor.YELLOW).append(Component.text(result, NamedTextColor.WHITE));
    }

    private static final class Holder implements InventoryHolder {
        /** Null on the first page. */
        private final EffectCategory category;
        private Inventory inventory;

        private Holder(EffectCategory category) {
            this.category = category;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
