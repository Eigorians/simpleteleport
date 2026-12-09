package com.alpha6000.simpleteleport.book;

import com.alpha6000.simpleteleport.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.plugin.Plugin;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerTakeLecternBookEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shared-teleport stands: a lectern that opens the book of every group, with a table of contents.
 * The book is rebuilt on each use, so it always shows the current points and can never be taken.
 */
public final class Stands implements Listener {
    private static final Component LABEL = Component.text("[共有テレポート]", NamedTextColor.GOLD)
            .decoration(TextDecoration.BOLD, true);

    /** About 1.4 blocks wide: the bold label is roughly 80 pixels at 0.025 blocks per pixel. */
    private static final Transformation LABEL_SCALE = new Transformation(new Vector3f(),
            new Quaternionf(), new Vector3f(0.7f), new Quaternionf());
    private static final float EYE_SCALE = 0.5f;
    /** The eyes turn a quarter turn per step; the client interpolates in between, so it looks smooth. */
    private static final int SPIN_STEP_TICKS = 20;
    /**
     * Stored on the decorations (label and ender eye). Bump it when their look changes: older ones
     * are rebuilt when their chunk loads.
     */
    private static final byte DECORATION_VERSION = 4;

    private final TeleportBooks books;
    /** Ender eyes above stands in loaded chunks; they are turned by a repeating task. */
    private final Set<ItemDisplay> eyes = new HashSet<>();
    private float spinAngle;
    /**
     * Marks the stand item and the placed lectern. Stands placed by earlier versions stored a group
     * name here; any value counts as a stand.
     */
    private final NamespacedKey standKey;
    /** On the TextDisplay above a stand. Same key the earlier lectern labels used, so they get cleaned up. */
    private final NamespacedKey labelKey;
    /** Entities of the removed floor teleporters; deleted when their chunk loads. */
    private final NamespacedKey legacyTeleporterKey;

    public Stands(Plugin plugin, TeleportBooks books) {
        this.books = books;
        standKey = new NamespacedKey(plugin, "stand_group");
        labelKey = new NamespacedKey(plugin, "lectern_label");
        legacyTeleporterKey = new NamespacedKey(plugin, "teleporter_pair");
        // Eyes in chunks that were already loaded before the plugin was enabled.
        for (World world : Bukkit.getWorlds()) {
            world.getEntitiesByClass(ItemDisplay.class).forEach(this::track);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::spin, SPIN_STEP_TICKS, SPIN_STEP_TICKS);
    }

    private void spin() {
        spinAngle = (spinAngle + (float) (Math.PI / 2)) % (float) (Math.PI * 2);
        Transformation turned = eyeTransformation(spinAngle);
        eyes.removeIf(eye -> !eye.isValid());
        for (ItemDisplay eye : eyes) {
            eye.setInterpolationDelay(0);
            eye.setInterpolationDuration(SPIN_STEP_TICKS);
            eye.setTransformation(turned);
        }
    }

    private static Transformation eyeTransformation(float angle) {
        return new Transformation(new Vector3f(), new Quaternionf().rotateY(angle),
                new Vector3f(EYE_SCALE), new Quaternionf());
    }

    /** Starts turning the entity if it is a current-version stand eye. */
    private void track(Entity entity) {
        if (entity instanceof ItemDisplay eye && isLabel(eye) && Byte.valueOf(DECORATION_VERSION)
                .equals(eye.getPersistentDataContainer().get(labelKey, PersistentDataType.BYTE))) {
            eyes.add(eye);
        }
    }

    /** /stp admin stand */
    public void give(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            Msg.error(sender, "プレイヤーから実行してください。");
            return;
        }
        player.getInventory().addItem(standItem()).values().forEach(leftover ->
                player.getWorld().dropItemNaturally(player.getLocation(), leftover));
        Msg.ok(sender, "共有テレポート台を受け取りました。");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        ItemMeta meta = event.getItemInHand().getItemMeta();
        if (block.getType() != Material.LECTERN || meta == null
                || !meta.getPersistentDataContainer().has(standKey, PersistentDataType.STRING)) {
            return;
        }

        Lectern lectern = (Lectern) block.getState();
        lectern.getPersistentDataContainer().set(standKey, PersistentDataType.STRING, "all");
        lectern.update();
        // Only for looks: interaction is intercepted and opens a fresh book instead.
        ItemStack book = books.createIndexBook(false, false);
        if (book != null) {
            ((Lectern) block.getState()).getInventory().setItem(0, book);
        }

        decorate(block);
    }

    /** Replaces whatever is above the stand with the current label and ender eye. */
    private void decorate(Block block) {
        removeLabel(block);
        block.getWorld().spawn(labelLocation(block), TextDisplay.class, display -> {
            display.text(LABEL);
            display.setTransformation(LABEL_SCALE);
            display.setBillboard(Display.Billboard.CENTER);
            display.setPersistent(true);
            display.getPersistentDataContainer().set(labelKey, PersistentDataType.BYTE, DECORATION_VERSION);
        });
        ItemDisplay eye = block.getWorld().spawn(block.getLocation().add(0.5, 2.05, 0.5), ItemDisplay.class, display -> {
            display.setItemStack(new ItemStack(Material.ENDER_EYE));
            display.setTransformation(eyeTransformation(spinAngle));
            // FIXED so the spin is visible; billboarding would keep it facing the viewer.
            display.setBillboard(Display.Billboard.FIXED);
            display.setPersistent(true);
            display.getPersistentDataContainer().set(labelKey, PersistentDataType.BYTE, DECORATION_VERSION);
        });
        eyes.add(eye);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || !isStand(event.getClickedBlock())) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }

        books.openIndexFor(event.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onTakeBook(PlayerTakeLecternBookEvent event) {
        if (isStand(event.getLectern().getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!isStand(block)) {
            return;
        }
        clear(block);
        // Give the stand back instead of a plain lectern.
        event.setDropItems(false);
        if (event.getPlayer().getGameMode() != GameMode.CREATIVE) {
            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), standItem());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        clear(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().forEach(this::clear);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().forEach(this::clear);
    }

    /**
     * Removes labels left without a stand (e.g. WorldEdit) and the removed floor teleporters, and
     * brings labels made by earlier versions to the current height and text.
     */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity.getPersistentDataContainer().has(legacyTeleporterKey, PersistentDataType.STRING)) {
                entity.remove();
            } else if (isLabel(entity)) {
                // Decorations sit between 1.0 and 2.0 above their lectern, old and new heights alike.
                // Labels sit 1.1-1.5 above the lectern and eyes 1.85-2.05, across versions.
                double offset = entity instanceof ItemDisplay ? 1.5 : 1.0;
                Block below = entity.getLocation().subtract(0, offset, 0).getBlock();
                if (!isStand(below)) {
                    entity.remove();
                    continue;
                }
                Byte version = entity.getPersistentDataContainer().get(labelKey, PersistentDataType.BYTE);
                if (entity instanceof TextDisplay && (version == null || version != DECORATION_VERSION)) {
                    decorate(below);
                } else {
                    track(entity);
                }
            }
        }
    }

    private ItemStack standItem() {
        ItemStack item = new ItemStack(Material.LECTERN);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("共有テレポート台", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("置くと全グループの行き先一覧になります", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(standKey, PersistentDataType.STRING, "all");
        item.setItemMeta(meta);
        return item;
    }

    /** Drops the display book and the label of a stand that is going away. */
    private void clear(Block block) {
        if (!isStand(block)) {
            return;
        }
        ((Lectern) block.getState()).getInventory().clear();
        removeLabel(block);
    }

    private boolean isStand(Block block) {
        return block != null && block.getType() == Material.LECTERN
                && block.getState() instanceof Lectern lectern
                && lectern.getPersistentDataContainer().has(standKey, PersistentDataType.STRING);
    }

    private void removeLabel(Block block) {
        // Tall enough to also catch labels at the earlier height (+1.1).
        block.getWorld().getNearbyEntities(block.getLocation().add(0.5, 1.65, 0.5), 0.3, 0.7, 0.3, this::isLabel)
                .forEach(Entity::remove);
    }

    private boolean isLabel(Entity entity) {
        return entity instanceof Display
                && entity.getPersistentDataContainer().has(labelKey, PersistentDataType.BYTE);
    }

    private static Location labelLocation(Block block) {
        return block.getLocation().add(0.5, 1.45, 0.5);
    }
}
