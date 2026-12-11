package com.alpha6000.simpleteleport.teleport;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** The countdown bar and the cancel effect; the warp effects themselves are in the effect package. */
public final class TeleportEffects {
    private TeleportEffects() {
    }

    static BossBar countdownBar(String label, int seconds) {
        return BossBar.bossBar(countdownTitle(label, seconds), 1f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
    }

    static Component countdownTitle(String label, int seconds) {
        return Component.text("テレポート: ", NamedTextColor.LIGHT_PURPLE)
                .append(Component.text(label, NamedTextColor.WHITE))
                .append(Component.text("  あと " + seconds + " 秒", NamedTextColor.YELLOW))
                .append(Component.text("  （スニーク2回でキャンセル）", NamedTextColor.GRAY));
    }

    static void cancelled(Player player) {
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.6f);
        player.getWorld().spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
    }
}
