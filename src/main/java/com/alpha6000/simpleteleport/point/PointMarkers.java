package com.alpha6000.simpleteleport.point;

import com.alpha6000.simpleteleport.book.TeleportBooks;
import com.alpha6000.simpleteleport.map.MapIcons;
import com.alpha6000.simpleteleport.util.Perms;
import com.alpha6000.simpleteleport.util.Msg;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * A flat, clickable Interaction on the ground at every shared point; clicking it shows the
 * point's details. The entities are not saved with the world: they are (re)placed while the
 * point's chunk is loaded and kept in step with books.yml.
 */
public final class PointMarkers implements Listener {
    private static final float WIDTH = 0.9f;
    private static final float HEIGHT = 0.1f;
    private static final long SYNC_TICKS = 40;
    private static final ClickCallback.Options BUTTON_OPTIONS = ClickCallback.Options.builder()
            .uses(1).lifetime(Duration.ofMinutes(10)).build();

    private final Plugin plugin;
    private final TeleportBooks books;
    private final NamespacedKey pointKey;
    private final Map<String, Interaction> markers = new HashMap<>();
    private final Supplier<MapIcons> mapIcons;
    private static final String ICON_INPUT = "icon_url";

    public PointMarkers(Plugin plugin, TeleportBooks books, Supplier<MapIcons> mapIcons) {
        this.plugin = plugin;
        this.books = books;
        this.mapIcons = mapIcons;
        pointKey = new NamespacedKey(plugin, "point_marker");
        Bukkit.getScheduler().runTaskTimer(plugin, this::sync, 20L, SYNC_TICKS);
    }

    /** Places missing markers, moves moved ones, and removes those of deleted points. */
    void sync() {
        Set<String> live = new HashSet<>();
        for (String id : books.pointIds()) {
            Location location = books.pointLocation(id);
            if (location == null || !location.isChunkLoaded()) {
                continue;
            }
            live.add(id);
            Interaction marker = markers.get(id);
            if (marker == null || !marker.isValid()) {
                markers.put(id, spawn(id, location));
            } else if (!marker.getWorld().equals(location.getWorld())
                    || marker.getLocation().distanceSquared(location) > 0.0001) {
                marker.teleport(location);
            }
        }
        markers.entrySet().removeIf(entry -> {
            if (live.contains(entry.getKey()) && entry.getValue().isValid()) {
                return false;
            }
            entry.getValue().remove();
            return true;
        });
    }

    private Interaction spawn(String id, Location location) {
        Location at = location.clone();
        at.setYaw(0);
        at.setPitch(0);
        return at.getWorld().spawn(at, Interaction.class, interaction -> {
            interaction.setPersistent(false);
            interaction.setInteractionWidth(WIDTH);
            interaction.setInteractionHeight(HEIGHT);
            interaction.setResponsive(true);
            interaction.getPersistentDataContainer().set(pointKey, PersistentDataType.STRING, id);
        });
    }

    public void removeAll() {
        markers.values().forEach(Entity::remove);
        markers.clear();
    }

    // ---- Clicks

    @EventHandler(ignoreCancelled = true)
    public void onRightClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        String id = pointId(event.getRightClicked());
        if (id != null) {
            event.setCancelled(true);
            showDetails(event.getPlayer(), id);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLeftClick(PrePlayerAttackEntityEvent event) {
        String id = pointId(event.getAttacked());
        if (id != null) {
            event.setCancelled(true);
            showDetails(event.getPlayer(), id);
        }
    }

    private String pointId(Entity entity) {
        if (!(entity instanceof Interaction)) {
            return null;
        }
        return entity.getPersistentDataContainer().get(pointKey, PersistentDataType.STRING);
    }

    private void showDetails(Player player, String id) {
        if (!books.exists(id)) {
            return;
        }
        String creator = books.pointCreator(id);
        Component details = Component.text()
                .append(row("グループ", books.pointGroup(id)))
                .append(row("場所", books.describe(id)))
                .append(creator == null || creator.isBlank() ? Component.empty() : row("登録者", creator))
                .append(Component.text("\n共有テレポートの本から、この地点へ移動できます。", NamedTextColor.GRAY))
                .build();

        ActionButton index = ActionButton.builder(Component.text("共有テレポートを開く", NamedTextColor.LIGHT_PURPLE))
                .tooltip(Component.text("行き先の一覧（本）を開きます"))
                .width(180)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> books.openIndexFor(p));
                    }
                }, BUTTON_OPTIONS))
                .build();
        ActionButton close = ActionButton.builder(Component.text("閉じる")).width(180).build();

        List<ActionButton> buttons = new ArrayList<>(List.of(index));
        List<DialogInput> inputs = new ArrayList<>();
        if (Perms.isAdmin(player)) {
            // Admins can give the point a map icon from an imgur image.
            String current = books.pointIconUrl(id);
            inputs.add(DialogInput.text(ICON_INPUT, Component.text("マップのアイコン画像（imgur のURL・空で元に戻す）"))
                    .initial(current == null ? "" : current)
                    .maxLength(200)
                    .width(300)
                    .build());
            buttons.add(ActionButton.builder(Component.text("アイコンを保存", NamedTextColor.GREEN))
                    .tooltip(Component.text("imgur の画像を Dynmap のアイコンにします"))
                    .width(180)
                    .action(DialogAction.customClick((view, audience) -> {
                        if (audience instanceof Player p && Perms.isAdmin(p)) {
                            String text = view.getText(ICON_INPUT);
                            Bukkit.getScheduler().runTask(plugin, () -> saveIcon(p, id, text == null ? "" : text.trim()));
                        }
                    }, BUTTON_OPTIONS))
                    .build());
        }

        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(books.pointName(id), NamedTextColor.DARK_PURPLE)
                                .decoration(TextDecoration.BOLD, true))
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(details, 260)))
                        .inputs(inputs)
                        .build())
                .type(DialogType.multiAction(buttons).columns(1).exitAction(close).build()));
        player.showDialog(dialog);
    }

    private void saveIcon(Player player, String id, String input) {
        if (!books.exists(id)) {
            Msg.error(player, "この地点はもうありません。");
            return;
        }
        String url = null;
        if (!input.isEmpty()) {
            url = MapIcons.normalizeImgur(input);
            if (url == null) {
                Msg.error(player, "imgur の画像URLを入れてください（例: https://i.imgur.com/abc1234.png）。");
                showDetails(player, id);
                return;
            }
        }
        String error = books.setPointIconUrl(id, url);
        if (error != null) {
            Msg.error(player, error);
            return;
        }
        MapIcons icons = mapIcons.get();
        if (icons == null) {
            Msg.warn(player, url == null ? "アイコンを元に戻しました。" : "アイコンを保存しました（Dynmap が入っていないため、地図には出ません）。");
            return;
        }
        if (url == null) {
            Msg.ok(player, "アイコンを元に戻しました。");
        } else {
            Msg.info(player, "画像を読み込んでいます…");
        }
        icons.iconChanged(id, player);
    }

    private static Component row(String label, String value) {
        return Component.text()
                .append(Component.text(label + ": ", NamedTextColor.GOLD))
                .append(Component.text(value + "\n", NamedTextColor.YELLOW))
                .build();
    }
}
