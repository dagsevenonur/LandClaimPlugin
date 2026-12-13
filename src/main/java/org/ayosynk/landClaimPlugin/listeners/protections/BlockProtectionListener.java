package org.ayosynk.landClaimPlugin.listeners.protections;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.managers.ConfigManager;
import org.ayosynk.landClaimPlugin.managers.PermissionResolver;
import org.ayosynk.landClaimPlugin.managers.WildernessProtection;

import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.StructureGrowEvent;

public class BlockProtectionListener implements Listener {

    private final ClaimManager claimManager;
    private final ConfigManager configManager;

    public BlockProtectionListener(LandClaimPlugin plugin, ClaimManager claimManager,
            ConfigManager configManager) {
        this.claimManager = claimManager;
        this.configManager = configManager;
    }

    private boolean isSameClaim(ClaimProfile from, ClaimProfile to) {
        return from != null && to != null && from.getProfileId().equals(to.getProfileId());
    }

    private boolean checkPermission(Player player, Block block, org.bukkit.event.Cancellable event, String permission) {
        if (player.hasPermission("landclaim.admin"))
            return true;

        ChunkPosition pos = new ChunkPosition(block);
        ClaimProfile profile = claimManager.getProfileAt(pos);
        if (profile != null) {
            if (PermissionResolver.hasPermission(profile, player.getUniqueId(), permission)) {
                return true;
            }

            event.setCancelled(true);
            player.sendMessage(configManager.getMessage("access-denied"));
            return false;
        }

        // No claim at this chunk — fall through to wilderness protection.
        if (WildernessProtection.isDenied(block.getWorld(), player, permission)) {
            event.setCancelled(true);
            player.sendMessage(configManager.getMessage("wilderness-protected"));
            return false;
        }

        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        checkPermission(event.getPlayer(), event.getBlock(), event, "BLOCK_BREAK");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        checkPermission(event.getPlayer(), event.getBlock(), event, "BLOCK_PLACE");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        if (event.getPlayer() != null) {
            checkPermission(event.getPlayer(), event.getBlock(), event, "BLOCK_IGNITE");
            return;
        }

        // Flaming arrows / fireballs shot by players
        if (event.getIgnitingEntity() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            checkPermission(shooter, event.getBlock(), event, "BLOCK_IGNITE");
            return;
        }

        // Environmental / spread ignition into a claim
        ClaimProfile targetProfile = claimManager.getProfileAt(new ChunkPosition(event.getBlock()));
        if (targetProfile != null) {
            Block ignitingBlock = event.getIgnitingBlock();
            ClaimProfile sourceProfile = ignitingBlock != null
                    ? claimManager.getProfileAt(new ChunkPosition(ignitingBlock))
                    : null;
            if (!isSameClaim(sourceProfile, targetProfile)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        ClaimProfile targetProfile = claimManager.getProfileAt(new ChunkPosition(event.getBlock()));
        if (targetProfile == null) {
            return;
        }
        Block ignitingBlock = event.getIgnitingBlock();
        ClaimProfile sourceProfile = ignitingBlock != null
                ? claimManager.getProfileAt(new ChunkPosition(ignitingBlock))
                : null;
        if (!isSameClaim(sourceProfile, targetProfile)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockSpread(BlockSpreadEvent event) {
        ClaimProfile targetProfile = claimManager.getProfileAt(new ChunkPosition(event.getBlock()));
        if (targetProfile == null) {
            return;
        }
        ClaimProfile sourceProfile = claimManager.getProfileAt(new ChunkPosition(event.getSource()));
        if (!isSameClaim(sourceProfile, targetProfile)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockFromTo(BlockFromToEvent event) {
        // Prevent liquid flow (water/lava) and dragon egg teleportation across claim borders
        ClaimProfile targetProfile = claimManager.getProfileAt(new ChunkPosition(event.getToBlock()));
        if (targetProfile == null) {
            return;
        }
        ClaimProfile sourceProfile = claimManager.getProfileAt(new ChunkPosition(event.getBlock()));
        if (!isSameClaim(sourceProfile, targetProfile)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDispense(BlockDispenseEvent event) {
        Block dispenser = event.getBlock();
        if (!(dispenser.getBlockData() instanceof Directional directional)) {
            return;
        }
        Block target = dispenser.getRelative(directional.getFacing());
        ClaimProfile targetProfile = claimManager.getProfileAt(new ChunkPosition(target));
        if (targetProfile == null) {
            return;
        }
        ClaimProfile sourceProfile = claimManager.getProfileAt(new ChunkPosition(dispenser));
        if (!isSameClaim(sourceProfile, targetProfile)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStructureGrow(StructureGrowEvent event) {
        ClaimProfile sourceProfile = claimManager.getProfileAt(new ChunkPosition(event.getLocation()));
        Player player = event.getPlayer();
        boolean admin = player != null && player.hasPermission("landclaim.admin");
        if (admin) {
            return;
        }

        event.getBlocks().removeIf(state -> {
            ClaimProfile targetProfile = claimManager.getProfileAt(new ChunkPosition(state.getLocation()));
            if (targetProfile == null) {
                return false;
            }
            if (isSameClaim(sourceProfile, targetProfile)) {
                return false;
            }
            return player == null || !PermissionResolver.hasPermission(targetProfile, player.getUniqueId(), "BLOCK_PLACE");
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpongeAbsorb(SpongeAbsorbEvent event) {
        ClaimProfile sourceProfile = claimManager.getProfileAt(new ChunkPosition(event.getBlock()));
        event.getBlocks().removeIf(state -> {
            ClaimProfile targetProfile = claimManager.getProfileAt(new ChunkPosition(state.getLocation()));
            return targetProfile != null && !isSameClaim(sourceProfile, targetProfile);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityBlockForm(EntityBlockFormEvent event) {
        if (event.getEntity() instanceof Player player) {
            checkPermission(player, event.getBlock(), event, "BLOCK_PLACE");
        } else if (claimManager.isChunkClaimed(new ChunkPosition(event.getBlock()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Block block = event.getBlockClicked().getRelative(event.getBlockFace());
        if (!checkPermission(event.getPlayer(), block, event, "USE_BUCKETS")) {
            event.getPlayer().sendMessage(configManager.getMessage("bucket-denied"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        Block block = event.getBlockClicked();
        if (!checkPermission(event.getPlayer(), block, event, "USE_BUCKETS")) {
            event.getPlayer().sendMessage(configManager.getMessage("bucket-denied"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSignChange(SignChangeEvent event) {
        checkPermission(event.getPlayer(), event.getBlock(), event, "MODIFY_SIGNS");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInteractForFertilizer(PlayerInteractEvent event) {
        if (event.getClickedBlock() == null || event.getItem() == null)
            return;

        if (event.getItem().getType() == Material.BONE_MEAL) {
            checkPermission(event.getPlayer(), event.getClickedBlock(), event, "USE_FERTILIZER");
        }
    }
}
