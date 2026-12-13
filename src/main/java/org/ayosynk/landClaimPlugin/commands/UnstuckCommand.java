package org.ayosynk.landClaimPlugin.commands;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.managers.ConfigManager;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.ayosynk.landClaimPlugin.util.SafeTeleportUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.incendo.cloud.Command;
import org.incendo.cloud.paper.PaperCommandManager;
import org.incendo.cloud.paper.util.sender.PlayerSource;
import org.incendo.cloud.paper.util.sender.Source;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class UnstuckCommand implements LandClaimCommand {

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final ConfigManager configManager;
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();

    public UnstuckCommand(LandClaimPlugin plugin, ClaimManager claimManager, ConfigManager configManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
        this.configManager = configManager;
    }

    @Override
    public void register(PaperCommandManager<Source> manager, Command.Builder<PlayerSource> claimBuilder) {
        manager.command(claimBuilder.literal("unstuck")
                .handler(ctx -> {
                    Player player = ctx.sender().source();
                    if (!org.ayosynk.landClaimPlugin.gui.GuiHelper.checkPermission(player, "landclaim.unstuck", plugin)) return;

                    UUID playerId = player.getUniqueId();
                    int cooldownSec = configManager.getPluginConfig().cooldownUnstuck;
                    if (cooldownSec > 0 && !player.hasPermission("landclaim.admin")) {
                        long now = System.currentTimeMillis();
                        Long expiresAt = cooldowns.get(playerId);
                        if (expiresAt != null && expiresAt > now) {
                            long remaining = (expiresAt - now + 999L) / 1000L;
                            player.sendMessage(configManager.getMessage("unstuck-cooldown",
                                    "<seconds>", String.valueOf(remaining)));
                            return;
                        }
                    }

                    ChunkPosition startPos = new ChunkPosition(player.getLocation());
                    FoliaScheduler.runAsync(plugin, () -> unstuckPlayer(player, startPos, cooldownSec));
                }));
    }

    private void unstuckPlayer(Player player, ChunkPosition startPos, int cooldownSec) {
        if (!claimManager.isChunkClaimed(startPos)) {
            player.sendMessage(configManager.getMessage("unstuck-not-in-claim"));
            return;
        }

        player.sendMessage(configManager.getMessage("unstuck-searching"));

        Queue<ChunkPosition> queue = new LinkedList<>();
        Set<ChunkPosition> visited = new HashSet<>();

        queue.add(startPos);
        visited.add(startPos);

        int maxRadiusChunks = 50;
        ChunkPosition safeChunk = null;

        while (!queue.isEmpty()) {
            ChunkPosition current = queue.poll();

            if (!claimManager.isChunkClaimed(current)) {
                safeChunk = current;
                break;
            }

            if (Math.abs(current.x() - startPos.x()) > maxRadiusChunks
                    || Math.abs(current.z() - startPos.z()) > maxRadiusChunks) {
                continue;
            }

            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] dir : dirs) {
                ChunkPosition neighbor = new ChunkPosition(current.world(), current.x() + dir[0], current.z() + dir[1]);
                if (visited.add(neighbor)) {
                    queue.add(neighbor);
                }
            }
        }

        if (safeChunk != null) {
            final ChunkPosition target = safeChunk;
            final Player targetPlayer = player;
            FoliaScheduler.runTask(plugin, () -> {
                World world = Bukkit.getWorld(target.world());
                if (world == null) {
                    targetPlayer.sendMessage(configManager.getMessage("unstuck-failed"));
                    return;
                }
                int blockX = (target.x() << 4) + 8;
                int blockZ = (target.z() << 4) + 8;
                Location regionAnchor = new Location(world, blockX + 0.5, 0, blockZ + 0.5);
                FoliaScheduler.runAtLocation(plugin, regionAnchor, () -> {
                    Location safeLoc = SafeTeleportUtil.findSafeLocationInChunk(world, target);
                    if (safeLoc == null) {
                        targetPlayer.sendMessage(configManager.getMessage("unstuck-failed"));
                        return;
                    }
                    targetPlayer.teleportAsync(safeLoc).thenAccept(success -> {
                        if (success) {
                            if (cooldownSec > 0 && !targetPlayer.hasPermission("landclaim.admin")) {
                                cooldowns.put(targetPlayer.getUniqueId(),
                                        System.currentTimeMillis() + (cooldownSec * 1000L));
                            }
                            targetPlayer.sendMessage(configManager.getMessage("unstuck-success"));
                        } else {
                            targetPlayer.sendMessage(configManager.getMessage("unstuck-failed"));
                        }
                    });
                });
            });
        } else {
            player.sendMessage(configManager.getMessage("unstuck-failed"));
        }
    }
}
