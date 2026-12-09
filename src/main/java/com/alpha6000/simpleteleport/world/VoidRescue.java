package com.alpha6000.simpleteleport.world;

import com.alpha6000.simpleteleport.teleport.Teleporter;
import com.alpha6000.simpleteleport.util.Msg;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

/**
 * Worlds with "void-rescue" on: void damage is cancelled and the player is sent to their respawn
 * point (bed or anchor, else the main world spawn) instead of falling to death.
 */
public final class VoidRescue implements Listener {
    private final WorldRules worldRules;
    private final Teleporter teleporter;

    public VoidRescue(WorldRules worldRules, Teleporter teleporter) {
        this.worldRules = worldRules;
        this.teleporter = teleporter;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVoidDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.VOID
                || !(event.getEntity() instanceof Player player)
                || !worldRules.allowed(player.getWorld(), WorldRules.Rule.VOID_RESCUE)) {
            return;
        }
        Location respawn = player.getRespawnLocation();
        if (respawn == null) {
            respawn = Teleporter.initialSpawn();
        }
        if (respawn == null) {
            return;
        }
        event.setCancelled(true);
        player.setFallDistance(0);
        player.setVelocity(new Vector());
        teleporter.immediately(player, respawn, "リスポーン地点");
        Msg.bar(player, NamedTextColor.AQUA, "奈落に落ちたのでリスポーン地点へ戻しました");
    }
}
