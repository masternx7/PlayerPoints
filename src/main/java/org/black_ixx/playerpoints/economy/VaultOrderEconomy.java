package org.black_ixx.playerpoints.economy;

import java.util.Locale;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.PlayerPointsVaultLayer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Vault implementation of {@link OrderEconomy}.
 *
 * <p>This class is only loaded when Vault is enabled, keeping the plugin usable without Vault.</p>
 */
public final class VaultOrderEconomy implements OrderEconomy {

    private final PlayerPoints plugin;
    private final Economy economy;
    private final int fractionalDigits;

    private VaultOrderEconomy(PlayerPoints plugin, Economy economy) {
        this.plugin = plugin;
        this.economy = economy;
        this.fractionalDigits = Math.max(0, Math.min(8, economy.fractionalDigits()));
    }

    /**
     * Selects a Vault economy provider, excluding the PlayerPoints Vault layer.
     *
     * @param plugin The plugin instance
     * @param desiredProvider An optional plugin or provider name to prefer
     * @return the selected economy, or null if none is available
     */
    public static OrderEconomy create(PlayerPoints plugin, String desiredProvider) {
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault"))
            return null;

        String desired = desiredProvider == null ? "" : desiredProvider.trim();
        Economy best = null;
        int bestPriority = Integer.MIN_VALUE;

        for (RegisteredServiceProvider<Economy> registration : Bukkit.getServicesManager().getRegistrations(Economy.class)) {
            Economy provider = registration.getProvider();
            if (provider == null || provider instanceof PlayerPointsVaultLayer)
                continue;

            String pluginName = registration.getPlugin() == null ? "" : registration.getPlugin().getName();
            String providerName;
            try {
                providerName = provider.getName() == null ? "" : provider.getName();
            } catch (RuntimeException | LinkageError e) {
                providerName = "";
            }
            if (!desired.isEmpty()
                    && !pluginName.equalsIgnoreCase(desired)
                    && !providerName.equalsIgnoreCase(desired)
                    && !provider.getClass().getSimpleName().equalsIgnoreCase(desired)) {
                continue;
            }

            int priority = registration.getPriority() == null ? 0 : registration.getPriority().ordinal();
            if (best == null || priority > bestPriority) {
                best = provider;
                bestPriority = priority;
            }
        }

        if (best == null) {
            if (!desired.isEmpty())
                plugin.getLogger().warning("Could not find the Vault economy provider '" + desired + "' for the order system.");
            return null;
        }

        return new VaultOrderEconomy(plugin, best);
    }

    @Override
    public boolean isAvailable() {
        try {
            return this.economy.isEnabled();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    @Override
    public String getProviderName() {
        try {
            String name = this.economy.getName();
            return name == null || name.trim().isEmpty() ? this.economy.getClass().getSimpleName() : name;
        } catch (RuntimeException | LinkageError e) {
            return this.economy.getClass().getSimpleName();
        }
    }

    @Override
    public int fractionalDigits() {
        return this.fractionalDigits;
    }

    @Override
    public double getBalance(OfflinePlayer player) {
        try {
            return this.economy.getBalance(player);
        } catch (RuntimeException | LinkageError e) {
            this.plugin.getLogger().warning("Vault balance query failed for " + player.getName() + ": " + e.getMessage());
            return 0D;
        }
    }

    @Override
    public boolean has(OfflinePlayer player, double amount) {
        if (amount <= 0D)
            return true;

        try {
            return this.economy.has(player, amount);
        } catch (RuntimeException | LinkageError e) {
            this.plugin.getLogger().warning("Vault balance query failed for " + player.getName() + ": " + e.getMessage());
            return false;
        }
    }

    @Override
    public boolean withdraw(OfflinePlayer player, double amount) {
        if (amount <= 0D)
            return true;

        try {
            EconomyResponse response = this.economy.withdrawPlayer(player, amount);
            if (response == null || !response.transactionSuccess()) {
                if (response != null && response.errorMessage != null)
                    this.plugin.getLogger().warning("Vault withdraw failed for " + player.getName() + ": " + response.errorMessage);
                return false;
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            this.plugin.getLogger().warning("Vault withdraw failed for " + player.getName() + ": " + e.getMessage());
            return false;
        }
    }

    @Override
    public boolean deposit(OfflinePlayer player, double amount) {
        if (amount <= 0D)
            return true;

        try {
            EconomyResponse response = this.economy.depositPlayer(player, amount);
            if (response == null || !response.transactionSuccess()) {
                if (response != null && response.errorMessage != null)
                    this.plugin.getLogger().warning("Vault deposit failed for " + player.getName() + ": " + response.errorMessage);
                return false;
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            this.plugin.getLogger().warning("Vault deposit failed for " + player.getName() + ": " + e.getMessage());
            return false;
        }
    }

    @Override
    public String format(double amount) {
        try {
            String formatted = this.economy.format(amount);
            if (formatted != null && !formatted.trim().isEmpty())
                return formatted;
        } catch (RuntimeException | LinkageError ignored) {
        }

        StringBuilder pattern = new StringBuilder("#,##0");
        if (this.fractionalDigits > 0) {
            pattern.append('.');
            for (int i = 0; i < this.fractionalDigits; i++)
                pattern.append('0');
        }
        return new java.text.DecimalFormat(pattern.toString(), new java.text.DecimalFormatSymbols(Locale.US)).format(amount);
    }

}
