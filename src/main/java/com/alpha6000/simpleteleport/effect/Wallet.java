package com.alpha6000.simpleteleport.effect;

import org.bukkit.OfflinePlayer;

/**
 * The server's money, through Vault. Kept behind this interface so Vault's classes are only
 * loaded when Vault is installed.
 */
public interface Wallet {
    /** False while no economy plugin is registered with Vault (or Vault is not installed). */
    boolean available();

    double balance(OfflinePlayer player);

    /** Takes the money; false (and nothing taken) if the player cannot pay. */
    boolean withdraw(OfflinePlayer player, double amount);

    /** The amount with the economy's currency, e.g. "1,000 円". */
    String format(double amount);

    /** Used without Vault: nothing can be bought. */
    Wallet NONE = new Wallet() {
        @Override
        public boolean available() {
            return false;
        }

        @Override
        public double balance(OfflinePlayer player) {
            return 0;
        }

        @Override
        public boolean withdraw(OfflinePlayer player, double amount) {
            return false;
        }

        @Override
        public String format(double amount) {
            return String.format("%,.0f", amount);
        }
    };
}
