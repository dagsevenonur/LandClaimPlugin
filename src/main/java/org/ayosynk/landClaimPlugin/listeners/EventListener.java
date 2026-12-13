package org.ayosynk.landClaimPlugin.listeners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.managers.ConfigManager;
import org.ayosynk.landClaimPlugin.managers.PermissionResolver;

import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class EventListener implements Listener {

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final ConfigManager configManager;
    private final Map<UUID, ChunkPosition> lastChunkMap = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastActionBarMap = new ConcurrentHashMap<>();
    private final Map<UUID, Component> lastActionBarComponentMap = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> lastClaimStatusMap = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastPlayerStatusMap = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> chatNotifyPreferences = new ConcurrentHashMap<>();

    public EventListener(LandClaimPlugin plugin, ClaimManager claimManager,
            ConfigManager configManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
        this.configManager = configManager;

        startActionBarTask();
    }

    private void startActionBarTask() {
        int interval = configManager.getActionBarUpdateInterval();
        // Folia: dispatch per-player work to each player's region thread.
        // Paper: a single global timer that iterates online players.
        // Initial delay is 1 tick (not 0): Folia's GlobalRegionScheduler.runAtFixedRate
        // rejects delays <= 0. On Paper, delay=1 just means "fire next tick" — same effect.
        FoliaScheduler.runPlayerTaskTimer(plugin, this::updateActionBar, 1L, interval);
    }

    private void updateActionBar(Player player) {
        UUID playerId = player.getUniqueId();
        ChunkPosition currentPos = new ChunkPosition(player.getLocation());
        ChunkPosition lastPos = lastChunkMap.get(playerId);

        boolean isClaimed = claimManager.isChunkClaimed(currentPos);
        ClaimProfile newProfile = claimManager.getProfileAt(currentPos);

        String currentStatus;
        if (!isClaimed || newProfile == null) {
            currentStatus = "wilderness";
        } else {
            UUID profileId = newProfile.getProfileId();
            String relation = PermissionResolver.getPlayerStatus(newProfile, playerId);
            boolean isAdmin = player.hasPermission("landclaim.admin");
            boolean isOwner = playerId.equals(newProfile.getOwnerId());
            currentStatus = (profileId != null ? profileId.toString() : "null") + ":" + (isOwner ? "owner" : (isAdmin ? "admin" : relation));
        }

        String lastStatus = lastPlayerStatusMap.get(playerId);
        boolean chunkChanged = lastPos == null || !currentPos.equals(lastPos);
        boolean statusChanged = lastStatus == null || !currentStatus.equals(lastStatus);
        boolean isClaimedChanged = lastClaimStatusMap.get(playerId) == null || isClaimed != lastClaimStatusMap.get(playerId);

        // If chunk, claim status, or relationship status changed, compute the new actionbar string and handle titles
        if (chunkChanged || statusChanged || isClaimedChanged) {
            ClaimProfile oldProfile = lastPos != null ? claimManager.getProfileAt(lastPos) : null;

            // Handle entry/leave titles if transitioning between different claims or wilderness
            if (oldProfile != newProfile) {
                // Fire PlayerLeaveClaimEvent if leaving a claim
                if (oldProfile != null) {
                    org.ayosynk.landClaimPlugin.api.event.PlayerLeaveClaimEvent leaveEvent = new org.ayosynk.landClaimPlugin.api.event.PlayerLeaveClaimEvent(player, oldProfile, currentPos, newProfile);
                    Bukkit.getPluginManager().callEvent(leaveEvent);
                }

                // Fire PlayerEnterClaimEvent if entering a claim
                if (newProfile != null) {
                    org.ayosynk.landClaimPlugin.api.event.PlayerEnterClaimEvent enterEvent = new org.ayosynk.landClaimPlugin.api.event.PlayerEnterClaimEvent(player, newProfile, currentPos, oldProfile);
                    Bukkit.getPluginManager().callEvent(enterEvent);
                }

                net.kyori.adventure.title.Title.Times times = net.kyori.adventure.title.Title.Times.times(
                        java.time.Duration.ofMillis(500),
                        java.time.Duration.ofMillis(1000),
                        java.time.Duration.ofMillis(500));

                if (oldProfile != null && oldProfile.isEnterTitleEnabled()) {
                    String ownerName = oldProfile.getColoredOwnerName();
                    String claimName = oldProfile.getColoredName();
                    String leaveTxt = oldProfile.getLeaveTitle()
                            .replace("<owner>", ownerName)
                            .replace("<claim>", claimName)
                            .replace("<name>", claimName);
                    Component leaveComp = MiniMessage.miniMessage().deserialize(leaveTxt);
                    boolean leaveSub = "SUBTITLE".equalsIgnoreCase(oldProfile.getLeaveTitleMode());
                    player.showTitle(net.kyori.adventure.title.Title.title(
                            leaveSub ? Component.empty() : leaveComp,
                            leaveSub ? leaveComp : Component.empty(),
                            times));
                }

                if (newProfile != null && newProfile.isEnterTitleEnabled()) {
                    String ownerName = newProfile.getColoredOwnerName();
                    String claimName = newProfile.getColoredName();
                    String enterTxt = newProfile.getEnterTitle()
                            .replace("<owner>", ownerName)
                            .replace("<claim>", claimName)
                            .replace("<name>", claimName);
                    Component enterComp = MiniMessage.miniMessage().deserialize(enterTxt);
                    boolean enterSub = "SUBTITLE".equalsIgnoreCase(newProfile.getEnterTitleMode());
                    player.showTitle(net.kyori.adventure.title.Title.title(
                            enterSub ? Component.empty() : enterComp,
                            enterSub ? enterComp : Component.empty(),
                            times));
                }

                if (isChatNotifyEnabled(playerId)) {
                    if (oldProfile != null) {
                        String rawLeave = configManager.getMessagesConfig().claimLeaveChat;
                        if (rawLeave != null && !rawLeave.isBlank()) {
                            String leaveMsg = configManager.getMessage("claim-leave-chat",
                                    "<owner>", oldProfile.getColoredOwnerName(),
                                    "<claim>", oldProfile.getColoredName(),
                                    "<name>", oldProfile.getColoredName());
                            player.sendMessage(leaveMsg);
                        }
                    }
                    if (newProfile != null) {
                        String rawEnter = configManager.getMessagesConfig().claimEnterChat;
                        if (rawEnter != null && !rawEnter.isBlank()) {
                            String enterMsg = configManager.getMessage("claim-enter-chat",
                                    "<owner>", newProfile.getColoredOwnerName(),
                                    "<claim>", newProfile.getColoredName(),
                                    "<name>", newProfile.getColoredName());
                            player.sendMessage(enterMsg);
                        }
                    } else if (oldProfile != null) {
                        String rawWild = configManager.getMessagesConfig().wildernessEnterChat;
                        if (rawWild != null && !rawWild.isBlank()) {
                            String wildMsg = configManager.getMessage("wilderness-enter-chat");
                            player.sendMessage(wildMsg);
                        }
                    }
                }
            }

            lastChunkMap.put(playerId, currentPos);
            lastClaimStatusMap.put(playerId, isClaimed);
            lastPlayerStatusMap.put(playerId, currentStatus);

            String message;
            if (isClaimed && newProfile != null) {
                String ownerName = newProfile.getColoredOwnerName();
                String claimName = newProfile.getColoredName();

                if (newProfile.isOwner(playerId)) {
                    message = configManager.getActionBarMessage("actionbar-owned-by-you")
                            .replace("<claim>", claimName)
                            .replace("<name>", claimName);
                } else {
                    String status = PermissionResolver.getPlayerStatus(newProfile, playerId);
                    if (status.equals("banned")) {
                        message = configManager.getActionBarMessage("actionbar-banned")
                                .replace("<owner>", ownerName)
                                .replace("<claim>", claimName)
                                .replace("<name>", claimName);
                    } else if (status.equals("member") || status.equals("trusted")) {
                        message = configManager.getActionBarMessage("actionbar-trusted")
                                .replace("<owner>", ownerName)
                                .replace("<claim>", claimName)
                                .replace("<name>", claimName);
                    } else if (player.hasPermission("landclaim.admin")) {
                        message = configManager.getActionBarMessage("actionbar-admin")
                                .replace("<owner>", ownerName)
                                .replace("<claim>", claimName)
                                .replace("<name>", claimName);
                    } else {
                        message = configManager.getActionBarMessage("actionbar-owned-by-other")
                                .replace("<owner>", ownerName)
                                .replace("<claim>", claimName)
                                .replace("<name>", claimName);
                    }
                }
            } else {
                message = configManager.getActionBarMessage("actionbar-wilderness");
            }

            String previous = lastActionBarMap.put(playerId, message);
            if (!Objects.equals(previous, message)) {
                lastActionBarComponentMap.put(playerId, MiniMessage.miniMessage().deserialize(message));
            }
        }

        // Always send the cached pre-deserialized Component to avoid re-parsing MiniMessage every tick
        Component cachedComp = lastActionBarComponentMap.get(playerId);
        if (cachedComp != null && configManager.isActionBarEnabled()) {
            player.sendActionBar(cachedComp);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Location to = event.getTo();
        if (to == null || to.getWorld() == null) {
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission("landclaim.admin")) {
            return;
        }
        ClaimProfile toProfile = claimManager.getProfileAt(new ChunkPosition(to));
        if (toProfile != null && toProfile.isBanned(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage(configManager.getMessage("banned-from-claim",
                    "<owner>", toProfile.getDisplayOwnerName()));
        }
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getWorld() == null || to.getWorld() == null)
            return;

        // Fast bit-shift chunk comparison: avoids getChunk() lookup on every movement tick
        if ((from.getBlockX() >> 4) == (to.getBlockX() >> 4)
                && (from.getBlockZ() >> 4) == (to.getBlockZ() >> 4)
                && from.getWorld().equals(to.getWorld()))
            return;

        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        ChunkPosition toPos = new ChunkPosition(to);

        // Ban enforcement: if the player is banned from the destination claim, push
        // them back to their previous position. Admins with landclaim.admin bypass
        // this — they're not subject to a regular player's ban list.
        if (!player.hasPermission("landclaim.admin")) {
            ClaimProfile toProfile = claimManager.getProfileAt(toPos);
            if (toProfile != null && toProfile.isBanned(playerId)) {
                event.setTo(from);
                return;
            }
        }

        // Instantly update action bar and titles on chunk crossing
        updateActionBar(player);

        if (plugin.getCommandHandler().isAutoClaimEnabled(playerId)) {
            if (!claimManager.isChunkClaimed(toPos)) {
                Chunk toChunk = to.getChunk();
                if (claimManager.claimChunk(player, toChunk)) {
                    ClaimProfile profile = claimManager.getActiveProfile(player);
                    int count = profile != null ? profile.getOwnedChunks().size() : 1;
                    int limit = claimManager.getClaimLimit(player);
                    player.sendMessage(configManager.getMessage("chunk-claimed",
                            "<chunks>", String.valueOf(count),
                            "<limit>", String.valueOf(limit)));
                    plugin.getVisualizationManager().showTemporary(player);
                    player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.5f);
                }
            }
        }

        if (plugin.getCommandHandler().isAutoUnclaimEnabled(playerId)) {
            ClaimProfile activeProfile = claimManager.getActiveProfile(player);
            if (activeProfile != null && activeProfile.getOwnedChunks().contains(toPos) && activeProfile.isOwner(playerId)) {
                if (claimManager.unclaimChunk(to.getChunk())) {
                    int count = activeProfile.getOwnedChunks().size();
                    int limit = claimManager.getClaimLimit(player);
                    player.sendMessage(configManager.getMessage("chunk-unclaimed",
                            "<chunks>", String.valueOf(count),
                            "<limit>", String.valueOf(limit)));
                    plugin.getVisualizationManager().showTemporary(player);
                    player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, 0.8f);
                }
            }
        }
    }

    private boolean isConnectedToOtherClaims(ChunkPosition pos, ClaimProfile profile) {
        if (!configManager.requireConnectedClaims())
            return false;

        if (profile == null)
            return false;
        Set<ChunkPosition> claims = profile.getOwnedChunks();
        if (claims.isEmpty())
            return false;

        Set<ChunkPosition> neighbors = new HashSet<>(pos.getNeighbors(configManager.allowDiagonalConnections()));
        neighbors.retainAll(claims);
        neighbors.remove(pos);

        return !neighbors.isEmpty();
    }

    public void cleanupPlayer(UUID playerId) {
        lastChunkMap.remove(playerId);
        lastActionBarMap.remove(playerId);
        lastActionBarComponentMap.remove(playerId);
        lastClaimStatusMap.remove(playerId);
        lastPlayerStatusMap.remove(playerId);
        chatNotifyPreferences.remove(playerId);
    }

    public boolean isChatNotifyEnabled(UUID playerId) {
        return chatNotifyPreferences.getOrDefault(playerId, configManager.isClaimChatNotificationsEnabled());
    }

    public void setChatNotifyEnabled(UUID playerId, boolean enabled) {
        chatNotifyPreferences.put(playerId, enabled);
    }

    /**
     * Invalidate player's action bar cache so the next periodic tick recomputes.
     * Called by commands that change claim state (claim/unclaim).
     */
    public void updatePlayerClaimCache(Player player) {
        UUID playerId = player.getUniqueId();
        // Remove cached state to force full recomputation on next periodic tick
        lastChunkMap.remove(playerId);
        lastActionBarMap.remove(playerId);
        lastActionBarComponentMap.remove(playerId);
        lastClaimStatusMap.remove(playerId);
        lastPlayerStatusMap.remove(playerId);
    }

    /**
     * Teleport a banned player out of a claim they are currently standing in.
     * Used by the ban flow when a player is banned while still inside the claim
     * (e.g. an owner bans a member who happens to be online). Looks at the four
     * adjacent chunks first; falls back to a small BFS if all are claimed.
     */
    public void ejectBannedPlayer(Player player, ClaimProfile bannedFrom) {
        if (player == null || !player.isOnline() || bannedFrom == null) return;

        FoliaScheduler.runForPlayer(plugin, player, () -> {
            ChunkPosition current = new ChunkPosition(player.getLocation());

            // Already outside? Nothing to do.
            if (!bannedFrom.ownsChunk(current)) {
                return;
            }

            ChunkPosition safe = findNearbySafeChunk(current, bannedFrom);
            if (safe == null) {
                player.sendMessage(configManager.getMessage("banned-no-escape"));
                return;
            }

            final ChunkPosition target = safe;
            FoliaScheduler.runForPlayer(plugin, player, () -> {
                org.bukkit.World world = player.getWorld();
                int blockX = (target.x() << 4) + 8;
                int blockZ = (target.z() << 4) + 8;
                FoliaScheduler.runAtLocation(plugin,
                        new org.bukkit.Location(world, blockX + 0.5, 0, blockZ + 0.5), () -> {
                    org.bukkit.Location safeLoc = org.ayosynk.landClaimPlugin.util.SafeTeleportUtil
                            .findSafeLocationInChunk(world, target);
                    if (safeLoc == null) {
                        player.sendMessage(configManager.getMessage("banned-no-escape"));
                        return;
                    }
                    player.teleportAsync(safeLoc).thenAccept(success -> {
                        if (success) {
                            player.sendMessage(configManager.getMessage("banned-teleported-out",
                                    "<owner>", bannedFrom.getDisplayOwnerName()));
                        }
                    });
                });
            });
        });
    }

    private boolean isAdjacentTo(ChunkPosition pos, ClaimProfile profile) {
        for (ChunkPosition neighbor : pos.getNeighbors(false)) {
            if (profile.ownsChunk(neighbor)) return true;
        }
        return false;
    }

    private ChunkPosition findNearbySafeChunk(ChunkPosition start, ClaimProfile profile) {
        // BFS outward up to 16 chunks — well past any normal claim footprint.
        java.util.Set<ChunkPosition> visited = new java.util.HashSet<>();
        java.util.Queue<ChunkPosition> queue = new java.util.LinkedList<>();
        queue.add(start);
        visited.add(start);

        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int maxRadius = 16;

        while (!queue.isEmpty()) {
            ChunkPosition current = queue.poll();
            if (!profile.ownsChunk(current)) {
                return current;
            }
            if (Math.abs(current.x() - start.x()) > maxRadius
                    || Math.abs(current.z() - start.z()) > maxRadius) {
                continue;
            }
            for (int[] dir : dirs) {
                ChunkPosition neighbor = new ChunkPosition(current.world(), current.x() + dir[0], current.z() + dir[1]);
                if (visited.add(neighbor)) {
                    queue.add(neighbor);
                }
            }
        }
        return null;
    }
}
