package org.ayosynk.landClaimPlugin.managers;

import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.hooks.economy.EconomyHook;
import org.ayosynk.landClaimPlugin.hooks.map.BlueMapHook;
import org.ayosynk.landClaimPlugin.hooks.map.DynmapHook;
import org.ayosynk.landClaimPlugin.hooks.map.Pl3xMapHook;
import org.ayosynk.landClaimPlugin.hooks.map.SquaremapHook;
import org.bukkit.Bukkit;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages integrations with third-party plugins (Map plugins, WorldGuard,
 * etc.).
 */
public class HookManager {

    private static final long MAP_REFRESH_DEBOUNCE_TICKS = 40L; // 2 seconds

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final ConfigManager configManager;

    private boolean worldGuardEnabled = false;

    private BlueMapHook blueMapHook;
    private DynmapHook dynmapHook;
    private SquaremapHook squaremapHook;
    private Pl3xMapHook pl3xmapHook;
    private EconomyHook economyHook;

    private final AtomicBoolean mapRefreshScheduled = new AtomicBoolean(false);
    private final AtomicBoolean mapRefreshDirty = new AtomicBoolean(false);
    private final Object mapRefreshLock = new Object();

    public HookManager(LandClaimPlugin plugin, ClaimManager claimManager, ConfigManager configManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
        this.configManager = configManager;
    }

    public void init() {
        if (Bukkit.getPluginManager().isPluginEnabled("WorldGuard")) {
            worldGuardEnabled = true;
            plugin.getLogger().info("WorldGuard detected. Enabling region gap protection.");
        }

        this.economyHook = new EconomyHook(plugin);

        FoliaScheduler.runTask(plugin, () -> {
            economyHook.init();
            if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
                new org.ayosynk.landClaimPlugin.hooks.papi.LandClaimExpansion(plugin).register();
                new org.ayosynk.landClaimPlugin.hooks.papi.ClaimPluginExpansion(plugin).register();
                plugin.getLogger().info("PlaceholderAPI detected. Expansions registered.");
            }
            if (Bukkit.getPluginManager().isPluginEnabled("MiniPlaceholders")) {
                new org.ayosynk.landClaimPlugin.hooks.papi.MiniPlaceholdersHook(plugin);
                plugin.getLogger().info("MiniPlaceholders detected. Expansion registered.");
            }
            if (configManager.getPluginConfig().bluemap.enabled
                    && Bukkit.getPluginManager().getPlugin("BlueMap") != null) {
                blueMapHook = new BlueMapHook(plugin, claimManager);
                plugin.getLogger().info("BlueMap detected. Enabling map integration.");
            }
            if (configManager.getPluginConfig().dynmap.enabled
                    && Bukkit.getPluginManager().getPlugin("dynmap") != null) {
                dynmapHook = new DynmapHook(plugin, claimManager);
                plugin.getLogger().info("Dynmap detected. Enabling map integration.");
            }
            if (configManager.getPluginConfig().squaremap.enabled
                    && Bukkit.getPluginManager().getPlugin("squaremap") != null) {
                squaremapHook = new SquaremapHook(plugin, claimManager);
                plugin.getLogger().info("Squaremap detected. Enabling map integration.");
            }
            if (configManager.getPluginConfig().pl3xmap.enabled
                    && Bukkit.getPluginManager().getPlugin("Pl3xMap") != null) {
                pl3xmapHook = new Pl3xMapHook(plugin, claimManager);
                plugin.getLogger().info("Pl3xMap detected. Enabling map integration.");
            }
        });
    }

    public boolean isWorldGuardEnabled() {
        return worldGuardEnabled;
    }

    /**
     * Schedules a debounced, asynchronous refresh of all active web map hooks.
     * Multiple rapid claim/unclaim actions collapse into a single map update.
     */
    public void refreshMapHooks() {
        if (!plugin.isEnabled()) {
            return;
        }
        boolean hasAnyHook = (blueMapHook != null && blueMapHook.isActive())
                || (dynmapHook != null && dynmapHook.isActive())
                || (squaremapHook != null && squaremapHook.isActive())
                || (pl3xmapHook != null && pl3xmapHook.isActive());
        if (!hasAnyHook) {
            return;
        }
        mapRefreshDirty.set(true);
        if (mapRefreshScheduled.compareAndSet(false, true)) {
            FoliaScheduler.runAsyncLater(plugin, this::executeMapRefresh, MAP_REFRESH_DEBOUNCE_TICKS);
        }
    }

    private void executeMapRefresh() {
        synchronized (mapRefreshLock) {
            mapRefreshDirty.set(false);
            if (!plugin.isEnabled()) {
                mapRefreshScheduled.set(false);
                return;
            }
            try {
                if (blueMapHook != null && blueMapHook.isActive()) {
                    blueMapHook.update();
                }
            } catch (Exception e) {
                plugin.getLogger().warning("BlueMap refresh failed: " + e.getMessage());
            }
            try {
                if (dynmapHook != null && dynmapHook.isActive()) {
                    dynmapHook.update();
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Dynmap refresh failed: " + e.getMessage());
            }
            try {
                if (squaremapHook != null && squaremapHook.isActive()) {
                    squaremapHook.update();
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Squaremap refresh failed: " + e.getMessage());
            }
            try {
                if (pl3xmapHook != null && pl3xmapHook.isActive()) {
                    pl3xmapHook.update();
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Pl3xMap refresh failed: " + e.getMessage());
            }
        }

        mapRefreshScheduled.set(false);
        if (mapRefreshDirty.get() && plugin.isEnabled() && mapRefreshScheduled.compareAndSet(false, true)) {
            FoliaScheduler.runAsyncLater(plugin, this::executeMapRefresh, MAP_REFRESH_DEBOUNCE_TICKS);
        }
    }

    public BlueMapHook getBlueMapHook() {
        return blueMapHook;
    }

    public DynmapHook getDynmapHook() {
        return dynmapHook;
    }

    public EconomyHook getEconomyHook() {
        return economyHook;
    }
}
