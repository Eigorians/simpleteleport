package com.alpha6000.simpleteleport;

import com.alpha6000.simpleteleport.util.Msg;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Quick teleport items were removed in 2.0. Any still around are taken away: from the
 * inventory and ender chest on join, and from the hand when someone tries to use one.
 */
public final class LegacyItems implements Listener {
    private final NamespacedKey quickSlotKey;

    public LegacyItems(Plugin plugin) {
        quickSlotKey = new NamespacedKey(plugin, "quick_slot");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        int removed = purge(player.getInventory()) + purge(player.getEnderChest());
        if (removed > 0) {
            Msg.info(player, "廃止されたクイックテレポートアイテムを " + removed + " 個回収しました。/stp から移動できます。");
        }
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (isLegacy(item)) {
            event.setCancelled(true);
            item.setAmount(0);
            Msg.info(event.getPlayer(), "クイックテレポートアイテムは廃止されました。/stp から移動できます。");
        }
    }

    private int purge(Inventory inventory) {
        int removed = 0;
        ItemStack[] contents = inventory.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isLegacy(contents[i])) {
                removed += contents[i].getAmount();
                inventory.setItem(i, null);
            }
        }
        return removed;
    }

    private boolean isLegacy(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(quickSlotKey);
    }
}
