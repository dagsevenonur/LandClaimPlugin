package org.ayosynk.landClaimPlugin.listeners.protections;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.managers.ConfigManager;
import org.ayosynk.landClaimPlugin.managers.PermissionResolver;
import org.ayosynk.landClaimPlugin.managers.WildernessProtection;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ItemProtectionListener implements Listener {

    private static final long PICKUP_MSG_COOLDOWN_MS = 2000L;

    private final ClaimManager claimManager;
    private final ConfigManager configManager;
    private final Map<UUID, Long> lastPickupDeniedMsg = new ConcurrentHashMap<>();

    public ItemProtectionListener(LandClaimPlugin plugin, ClaimManager claimManager, ConfigManager configManager) {
        this.claimManager = claimManager;
        this.configManager = configManager;
    }

    private boolean checkPermission(Player player, ChunkPosition pos, org.bukkit.event.Cancellable event,
            String permission) {
        return checkPermission(player, pos, event, permission, false);
    }

    private boolean checkPermission(Player player, ChunkPosition pos, org.bukkit.event.Cancellable event,
            String permission, boolean rateLimitMessage) {
        if (player.hasPermission("landclaim.admin"))
            return true;

        ClaimProfile profile = claimManager.getProfileAt(pos);
        if (profile != null) {
            if (PermissionResolver.hasPermission(profile, player.getUniqueId(), permission)) {
                return true;
            }

            event.setCancelled(true);
            if (!rateLimitMessage || canNotifyPickup(player.getUniqueId())) {
                player.sendMessage(configManager.getMessage("access-denied"));
            }
            return false;
        }

        // No claim at this chunk — fall through to wilderness protection.
        World world = Bukkit.getWorld(pos.world());
        if (WildernessProtection.isDenied(world, player, permission)) {
            event.setCancelled(true);
            if (!rateLimitMessage || canNotifyPickup(player.getUniqueId())) {
                player.sendMessage(configManager.getMessage("wilderness-protected"));
            }
            return false;
        }

        return true;
    }

    private boolean canNotifyPickup(UUID playerId) {
        long now = System.currentTimeMillis();
        Long last = lastPickupDeniedMsg.get(playerId);
        if (last != null && (now - last) < PICKUP_MSG_COOLDOWN_MS) {
            return false;
        }
        lastPickupDeniedMsg.put(playerId, now);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        ChunkPosition pos = new ChunkPosition(event.getItemDrop().getLocation());
        checkPermission(player, pos, event, "DROP_ITEMS");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPickupItem(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) {
            ChunkPosition pos = new ChunkPosition(event.getItem().getLocation());
            checkPermission(player, pos, event, "PICKUP_ITEMS", true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity().getShooter() instanceof Player player) {
            if (event.getEntity() instanceof org.bukkit.entity.EnderPearl) {
                ChunkPosition pos = new ChunkPosition(player.getLocation());
                checkPermission(player, pos, event, "USE_ENDER_PEARLS");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerConsumeItem(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (event.getItem().getType() == Material.CHORUS_FRUIT) {
            ChunkPosition pos = new ChunkPosition(player.getLocation());
            checkPermission(player, pos, event, "USE_CHORUS_FRUIT");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        if (event.getTo() == null || event.getTo().getWorld() == null) {
            return;
        }
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL) {
            checkPermission(event.getPlayer(), new ChunkPosition(event.getTo()), event, "USE_ENDER_PEARLS");
        } else if (event.getCause() == PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT
                || "CHORUS_FRUIT".equals(event.getCause().name())) {
            checkPermission(event.getPlayer(), new ChunkPosition(event.getTo()), event, "USE_CHORUS_FRUIT");
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        lastPickupDeniedMsg.remove(event.getPlayer().getUniqueId());
    }
}
