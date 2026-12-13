package org.ayosynk.landClaimPlugin.managers;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.api.event.ClaimDeleteEvent;
import org.ayosynk.landClaimPlugin.models.ClaimPlayer;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class ClaimDecayManager {

    private record DecayCandidate(UUID profileId, UUID ownerId, String profileName, String ownerName, long inactiveDays) {}

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final ConfigManager configManager;
    private final AtomicBoolean isRunning = new AtomicBoolean(false);
    private FoliaScheduler.ScheduledHandle decayHandle;

    public ClaimDecayManager(LandClaimPlugin plugin, ClaimManager claimManager, ConfigManager configManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
        this.configManager = configManager;
    }

    public void start() {
        if (!configManager.getPluginConfig().decay.enabled) {
            return;
        }

        long checkIntervalHours = Math.max(1, configManager.getPluginConfig().decay.checkIntervalHours);
        long intervalTicks = checkIntervalHours * 3600L * 20L;
        long initialDelayTicks = 300L * 20L;

        decayHandle = FoliaScheduler.runTaskTimer(plugin, () -> {
            runDecayCheck(null);
        }, initialDelayTicks, intervalTicks);
    }

    public void shutdown() {
        if (decayHandle != null) {
            decayHandle.cancel();
            decayHandle = null;
        }
    }

    public void runDecayCheck(CommandSender notifySender) {
        if (isRunning.getAndSet(true)) {
            if (notifySender != null) {
                notifySender.sendMessage(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                        .deserialize("<red>A claim decay scan is already in progress."));
            }
            return;
        }

        if (notifySender != null) {
            notifySender.sendMessage(configManager.getMessage("admin-decay-run-started"));
        }

        FoliaScheduler.runAsync(plugin, () -> {
            boolean handedOffToSync = false;
            try {
                int inactiveDaysConfig = configManager.getPluginConfig().decay.inactiveDays;
                boolean onlyCheckOwner = configManager.getPluginConfig().decay.onlyCheckOwner;
                String exemptPermission = configManager.getPluginConfig().decay.exemptPermission;

                List<DecayCandidate> candidates = new ArrayList<>();

                for (ClaimProfile profile : new ArrayList<>(claimManager.getAllProfiles())) {
                    if (profile == null) continue;
                    UUID ownerId = profile.getOwnerId();
                    if (ownerId == null || ownerId.equals(ClaimProfile.ADMIN_PROFILE_ID)) {
                        continue;
                    }

                    if (isExempt(ownerId, exemptPermission)) {
                        continue;
                    }

                    OfflinePlayer owner = Bukkit.getOfflinePlayer(ownerId);
                    if (owner.isOnline()) {
                        continue;
                    }

                    long lastSeen = getPlayerLastSeen(owner);
                    if (lastSeen <= 0) {
                        continue;
                    }

                    long inactiveMillis = System.currentTimeMillis() - lastSeen;
                    long inactiveDays = TimeUnit.MILLISECONDS.toDays(inactiveMillis);

                    if (inactiveDays < inactiveDaysConfig) {
                        continue;
                    }

                    if (!onlyCheckOwner) {
                        boolean activeMemberFound = false;
                        for (UUID memberId : new ArrayList<>(profile.getMemberRoles().keySet())) {
                            if (memberId.equals(ownerId)) continue;
                            OfflinePlayer member = Bukkit.getOfflinePlayer(memberId);
                            if (member.isOnline()) {
                                activeMemberFound = true;
                                break;
                            }
                            long memberLastSeen = getPlayerLastSeen(member);
                            if (memberLastSeen > 0 && TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - memberLastSeen) < inactiveDaysConfig) {
                                activeMemberFound = true;
                                break;
                            }
                        }
                        if (activeMemberFound) {
                            continue;
                        }
                    }

                    String ownerName = owner.getName() != null ? owner.getName() : ownerId.toString();
                    candidates.add(new DecayCandidate(profile.getProfileId(), ownerId, profile.getName(), ownerName, inactiveDays));
                }

                if (candidates.isEmpty() || !plugin.isEnabled()) {
                    if (notifySender != null) {
                        notifySender.sendMessage(configManager.getMessage("admin-decay-run-finished",
                                "<claims>", "0",
                                "<chunks>", "0"));
                    }
                    return;
                }

                // Perform profile deletion synchronously on the main/global thread so
                // synchronous Bukkit events (ClaimDeleteEvent) and world cleanup are thread-safe.
                handedOffToSync = true;
                try {
                    FoliaScheduler.runTask(plugin, () -> {
                        try {
                            int decayedClaims = 0;
                            int freedChunks = 0;

                            for (DecayCandidate candidate : candidates) {
                                // Re-check online status in case the player logged in during the async scan
                                if (Bukkit.getOfflinePlayer(candidate.ownerId()).isOnline()) {
                                    continue;
                                }
                                int chunks = claimManager.deleteProfile(candidate.profileId(), ClaimDeleteEvent.DeleteReason.INACTIVITY_DECAY);
                                decayedClaims++;
                                freedChunks += chunks;

                                plugin.getLogger().info("Decayed claim '" + candidate.profileName()
                                        + "' belonging to inactive player " + candidate.ownerName()
                                        + " (offline for " + candidate.inactiveDays() + " days). Freed " + chunks + " chunks.");
                            }

                            if (notifySender != null) {
                                notifySender.sendMessage(configManager.getMessage("admin-decay-run-finished",
                                        "<claims>", String.valueOf(decayedClaims),
                                        "<chunks>", String.valueOf(freedChunks)));
                            }

                            if (decayedClaims > 0) {
                                plugin.getLogger().info("Claim decay sweep finished. " + decayedClaims + " claims decayed, " + freedChunks + " chunks freed.");
                            }
                        } catch (Exception e) {
                            plugin.getLogger().severe("Error occurred while applying claim decay: " + e.getMessage());
                            e.printStackTrace();
                        } finally {
                            isRunning.set(false);
                        }
                    });
                } catch (Throwable t) {
                    handedOffToSync = false;
                    throw t;
                }
            } catch (Exception e) {
                plugin.getLogger().severe("Error occurred during claim decay check: " + e.getMessage());
                e.printStackTrace();
            } finally {
                if (!handedOffToSync) {
                    isRunning.set(false);
                }
            }
        });
    }

    public boolean isExempt(UUID playerId, String exemptPermission) {
        ClaimPlayer cp = plugin.getCacheManager().getPlayerCache().getIfPresent(playerId);
        if (cp == null) {
            try {
                cp = plugin.getDatabaseManager().getPlayerDao().getPlayer(playerId).join();
            } catch (Exception ignored) {}
        }
        if (cp != null && cp.isDecayExempt()) {
            return true;
        }

        if (exemptPermission != null && !exemptPermission.isBlank()) {
            Player online = Bukkit.getPlayer(playerId);
            if (online != null) {
                return online.hasPermission(exemptPermission);
            }
            return hasOfflinePermission(playerId, exemptPermission);
        }

        return false;
    }

    /**
     * Evaluates a permission node for an offline player via Vault Permission or LuckPerms API
     * (zero compile-time dependency), falling back to OP status if neither is installed.
     */
    private boolean hasOfflinePermission(UUID playerId, String permission) {
        OfflinePlayer offline = Bukkit.getOfflinePlayer(playerId);

        // 1. Try Vault Permission provider (supports LuckPerms, PEX, GroupManager offline lookups)
        try {
            if (Bukkit.getPluginManager().getPlugin("Vault") != null) {
                Class<?> permClass = Class.forName("net.milkbowl.vault.permission.Permission");
                org.bukkit.plugin.RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(permClass);
                if (rsp != null && rsp.getProvider() != null) {
                    Method playerHas = permClass.getMethod("playerHas", String.class, OfflinePlayer.class, String.class);
                    Object result = playerHas.invoke(rsp.getProvider(), null, offline, permission);
                    if (result instanceof Boolean b) {
                        return b;
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        // 2. Try LuckPerms API directly (when LuckPerms is installed without Vault)
        try {
            if (Bukkit.getPluginManager().getPlugin("LuckPerms") != null) {
                Class<?> providerClass = Class.forName("net.luckperms.api.LuckPermsProvider");
                Object lp = providerClass.getMethod("get").invoke(null);
                Object userManager = lp.getClass().getMethod("getUserManager").invoke(lp);
                Object future = userManager.getClass().getMethod("loadUser", UUID.class).invoke(userManager, playerId);
                Object user = future.getClass().getMethod("join").invoke(future);
                if (user != null) {
                    Object cachedData = user.getClass().getMethod("getCachedData").invoke(user);
                    Object permData = cachedData.getClass().getMethod("getPermissionData").invoke(cachedData);
                    Object tristate = permData.getClass().getMethod("checkPermission", String.class).invoke(permData, permission);
                    Object allowed = tristate.getClass().getMethod("asBoolean").invoke(tristate);
                    if (allowed instanceof Boolean b) {
                        return b;
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        // 3. Fallback for offline server operators
        return offline.isOp();
    }

    public void setExempt(UUID playerId, boolean exempt) {
        ClaimPlayer cp = plugin.getCacheManager().getPlayerCache().getIfPresent(playerId);
        if (cp == null) {
            try {
                cp = plugin.getDatabaseManager().getPlayerDao().getPlayer(playerId).join();
            } catch (Exception ignored) {}
        }
        if (cp == null) {
            cp = new ClaimPlayer(playerId);
        }
        cp.setDecayExempt(exempt);
        plugin.getDatabaseManager().getPlayerDao().savePlayer(cp).join();
        plugin.getCacheManager().getPlayerCache().put(playerId, cp);
    }

    private long getPlayerLastSeen(OfflinePlayer player) {
        long lastPlayed = player.getLastPlayed();
        if (lastPlayed > 0) {
            return lastPlayed;
        }
        try {
            Method m = player.getClass().getMethod("getLastLogin");
            Object val = m.invoke(player);
            if (val instanceof Long l && l > 0) {
                return l;
            }
        } catch (Throwable ignored) {}
        return 0L;
    }
}
