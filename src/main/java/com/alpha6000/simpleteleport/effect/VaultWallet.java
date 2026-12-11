package com.alpha6000.simpleteleport.effect;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Vault's economy. Only created when Vault is installed. The economy plugin may register after
 * this plugin has started, so it is looked up each time rather than once.
 */
public final class VaultWallet implements Wallet {
    private Economy economy() {
        RegisteredServiceProvider<Economy> provider = Bukkit.getServicesManager().getRegistration(Economy.class);
        return provider == null ? null : provider.getProvider();
    }

    @Override
    public boolean available() {
        return economy() != null;
    }

    @Override
    public double balance(OfflinePlayer player) {
        Economy economy = economy();
        return economy == null ? 0 : economy.getBalance(player);
    }

    @Override
    public boolean withdraw(OfflinePlayer player, double amount) {
        Economy economy = economy();
        if (economy == null || !economy.has(player, amount)) {
            return false;
        }
        EconomyResponse response = economy.withdrawPlayer(player, amount);
        return response != null && response.transactionSuccess();
    }

    @Override
    public String format(double amount) {
        Economy economy = economy();
        return economy == null ? NONE.format(amount) : economy.format(amount);
    }
}
