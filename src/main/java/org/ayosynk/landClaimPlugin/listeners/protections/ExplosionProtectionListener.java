package org.ayosynk.landClaimPlugin.listeners.protections;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;

public class ExplosionProtectionListener implements Listener {

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;

    public ExplosionProtectionListener(LandClaimPlugin plugin, ClaimManager claimManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
    }

    private boolean isPvpActive(ClaimProfile profile) {
        if (plugin.getConfigManager().getPluginConfig().pvp.forceEnabled) {
            return true;
        }
        if (!profile.isPvpEnabled()) {
            return false;
        }
        return profile.getPvpTimerEnd() == 0L || System.currentTimeMillis() <= profile.getPvpTimerEnd();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        Location explosionLoc = event.getLocation();
        ChunkPosition explosionChunk = new ChunkPosition(explosionLoc);

        // Quick bounding box check: if the explosion chunk or any adjacent chunk is
        // claimed
        boolean nearClaim = false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                ChunkPosition checkPos = new ChunkPosition(
                        explosionLoc.getWorld().getName(),
                        explosionChunk.x() + dx,
                        explosionChunk.z() + dz);
                if (claimManager.isChunkClaimed(checkPos)) {
                    nearClaim = true;
                    break;
                }
            }
            if (nearClaim)
                break;
        }

        if (!nearClaim)
            return;

        // If near a claim, strictly filter the block destruction list
        event.blockList().removeIf(b -> claimManager.isChunkClaimed(new ChunkPosition(b)));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        Location explosionLoc = event.getBlock().getLocation();
        ChunkPosition explosionChunk = new ChunkPosition(explosionLoc);

        boolean nearClaim = false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                ChunkPosition checkPos = new ChunkPosition(
                        explosionLoc.getWorld().getName(),
                        explosionChunk.x() + dx,
                        explosionChunk.z() + dz);
                if (claimManager.isChunkClaimed(checkPos)) {
                    nearClaim = true;
                    break;
                }
            }
            if (nearClaim)
                break;
        }

        if (!nearClaim)
            return;

        event.blockList().removeIf(b -> claimManager.isChunkClaimed(new ChunkPosition(b)));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplosionDamageEntity(EntityDamageEvent event) {
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause != EntityDamageEvent.DamageCause.BLOCK_EXPLOSION
                && cause != EntityDamageEvent.DamageCause.ENTITY_EXPLOSION) {
            return;
        }

        Entity entity = event.getEntity();
        ClaimProfile profile = claimManager.getProfileAt(new ChunkPosition(entity.getLocation()));
        if (profile == null) {
            return;
        }

        if (entity instanceof Player) {
            if (!isPvpActive(profile)) {
                event.setCancelled(true);
            }
            return;
        }

        if (entity instanceof AbstractVillager
                || entity instanceof Animals
                || entity instanceof Tameable
                || entity instanceof Fish
                || entity instanceof WaterMob
                || entity instanceof Allay
                || entity instanceof Golem
                || entity instanceof ArmorStand
                || entity instanceof Hanging
                || entity instanceof Vehicle) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingBreakByExplosion(HangingBreakEvent event) {
        if (event.getCause() == HangingBreakEvent.RemoveCause.EXPLOSION
                && claimManager.isChunkClaimed(new ChunkPosition(event.getEntity().getLocation()))) {
            event.setCancelled(true);
        }
    }
}
