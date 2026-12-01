package org.ayosynk.landClaimPlugin.hooks.economy;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.text.DecimalFormat;

/**
 * Zero-dependency economy bridge.
 * <p>
 * Resolves Vault ({@code net.milkbowl.vault.economy.Economy}) first via Bukkit's
 * {@link org.bukkit.plugin.ServicesManager}. If Vault or an economy provider is
 * absent, falls back to {@code LandClaimPlugin-Economy}.
 */
public class EconomyHook {

    private static final DecimalFormat FALLBACK_FORMAT = new DecimalFormat("#,##0.##");

    private final LandClaimPlugin plugin;

    // Vault reflection handles
    private Object vaultEconomy;
    private Method vaultGetBalance;
    private Method vaultWithdraw;
    private Method vaultDeposit;
    private Method vaultFormat;
    private Method responseSuccess;

    // LandClaimPlugin-Economy fallback handles
    private Class<?> addonEconomyClass;

    public EconomyHook(LandClaimPlugin plugin) {
        this.plugin = plugin;
    }

    public void init() {
        setupVault();
        if (vaultEconomy == null) {
            setupAddonFallback();
        }
    }

    private void setupVault() {
        vaultEconomy = null;
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            return;
        }
        try {
            Class<?> economyClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(economyClass);
            if (rsp == null || rsp.getProvider() == null) {
                return;
            }
            Object provider = rsp.getProvider();
            Method getBal = economyClass.getMethod("getBalance", OfflinePlayer.class);
            Method withdraw = economyClass.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            Method deposit = economyClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            Method format = economyClass.getMethod("format", double.class);
            Class<?> responseClass = Class.forName("net.milkbowl.vault.economy.EconomyResponse");
            Method txSuccess = responseClass.getMethod("transactionSuccess");

            this.vaultEconomy = provider;
            this.vaultGetBalance = getBal;
            this.vaultWithdraw = withdraw;
            this.vaultDeposit = deposit;
            this.vaultFormat = format;
            this.responseSuccess = txSuccess;
            plugin.getLogger().info("Vault Economy hooked successfully (" + provider.getClass().getSimpleName() + ").");
        } catch (Exception e) {
            plugin.getLogger().warning("Vault detected, but failed to hook Economy provider: " + e.getMessage());
            vaultEconomy = null;
        }
    }

    private void setupAddonFallback() {
        addonEconomyClass = null;
        Plugin ecoPlugin = Bukkit.getPluginManager().getPlugin("LandClaimPlugin-Economy");
        if (ecoPlugin == null || !ecoPlugin.isEnabled()) {
            return;
        }
        try {
            addonEconomyClass = Class.forName("org.ayosynk.landclaimeconomy.util.EconomyHook");
            plugin.getLogger().info("Using LandClaimPlugin-Economy as fallback economy provider.");
        } catch (Exception e) {
            addonEconomyClass = null;
        }
    }

    private void ensureInitialized() {
        if (vaultEconomy == null && addonEconomyClass == null) {
            init();
        }
    }

    public boolean isAvailable() {
        ensureInitialized();
        return vaultEconomy != null || addonEconomyClass != null;
    }

    public double getBalance(OfflinePlayer player) {
        if (player == null) return 0.0;
        ensureInitialized();
        try {
            if (vaultEconomy != null) {
                return ((Number) vaultGetBalance.invoke(vaultEconomy, player)).doubleValue();
            }
            if (addonEconomyClass != null) {
                Method m = addonEconomyClass.getMethod("getBalance", OfflinePlayer.class);
                return ((Number) m.invoke(null, player)).doubleValue();
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Economy getBalance failed: " + e.getMessage());
        }
        return 0.0;
    }

    public boolean has(OfflinePlayer player, double amount) {
        if (amount <= 0.0) return true;
        return getBalance(player) >= amount;
    }

    public boolean withdraw(OfflinePlayer player, double amount) {
        if (amount <= 0.0) return true;
        if (player == null) return false;
        ensureInitialized();
        try {
            if (vaultEconomy != null) {
                Object resp = vaultWithdraw.invoke(vaultEconomy, player, amount);
                return resp != null && (boolean) responseSuccess.invoke(resp);
            }
            if (addonEconomyClass != null) {
                Method m = addonEconomyClass.getMethod("withdraw", OfflinePlayer.class, double.class);
                return (boolean) m.invoke(null, player, amount);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Economy withdraw failed: " + e.getMessage());
        }
        return false;
    }

    public boolean deposit(OfflinePlayer player, double amount) {
        if (amount <= 0.0) return true;
        if (player == null) return false;
        ensureInitialized();
        try {
            if (vaultEconomy != null) {
                Object resp = vaultDeposit.invoke(vaultEconomy, player, amount);
                return resp != null && (boolean) responseSuccess.invoke(resp);
            }
            if (addonEconomyClass != null) {
                Method m = addonEconomyClass.getMethod("deposit", OfflinePlayer.class, double.class);
                return (boolean) m.invoke(null, player, amount);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Economy deposit failed: " + e.getMessage());
        }
        return false;
    }

    public String format(double amount) {
        ensureInitialized();
        try {
            if (vaultEconomy != null && vaultFormat != null) {
                Object formatted = vaultFormat.invoke(vaultEconomy, amount);
                if (formatted != null) {
                    return formatted.toString();
                }
            }
            if (addonEconomyClass != null) {
                Method m = addonEconomyClass.getMethod("format", double.class);
                Object formatted = m.invoke(null, amount);
                if (formatted != null) {
                    return formatted.toString();
                }
            }
        } catch (Exception ignored) {
        }
        return FALLBACK_FORMAT.format(amount);
    }
}
