package org.black_ixx.playerpoints.economy;

import org.bukkit.OfflinePlayer;

/**
 * A small abstraction around the Vault economy used by the points order system.
 */
public interface OrderEconomy {

    boolean isAvailable();

    String getProviderName();

    int fractionalDigits();

    double getBalance(OfflinePlayer player);

    boolean has(OfflinePlayer player, double amount);

    boolean withdraw(OfflinePlayer player, double amount);

    boolean deposit(OfflinePlayer player, double amount);

    String format(double amount);

}
