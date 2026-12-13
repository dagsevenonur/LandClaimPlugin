package org.ayosynk.landClaimPlugin.listeners.protections;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.managers.ConfigManager;
import org.ayosynk.landClaimPlugin.managers.PermissionResolver;
import org.ayosynk.landClaimPlugin.managers.WildernessProtection;

import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;

import java.util.UUID;

public class VehicleProtectionListener implements Listener {

    private final ClaimManager claimManager;
    private final ConfigManager configManager;

    public VehicleProtectionListener(LandClaimPlugin plugin, ClaimManager claimManager,
            ConfigManager configManager) {
        this.claimManager = claimManager;
        this.configManager = configManager;
    }

    private Player resolveAttacker(Entity attacker) {
        if (attacker instanceof Player player) {
            return player;
        }
        if (attacker instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    private boolean checkPermission(Player player, ChunkPosition pos, org.bukkit.event.Cancellable event,
            String permission) {
        if (player.hasPermission("landclaim.admin"))
            return true;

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
        World world = Bukkit.getWorld(pos.world());
        if (WildernessProtection.isDenied(world, player, permission)) {
            event.setCancelled(true);
            player.sendMessage(configManager.getMessage("wilderness-protected"));
            return false;
        }

        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleDamage(VehicleDamageEvent event) {
        Entity attacker = event.getAttacker();
        ChunkPosition pos = new ChunkPosition(event.getVehicle().getLocation());
        Player player = resolveAttacker(attacker);
        if (player != null) {
            checkPermission(player, pos, event, "DESTROY_VEHICLES");
        } else if (attacker != null && claimManager.isChunkClaimed(pos)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleDestroy(VehicleDestroyEvent event) {
        Entity attacker = event.getAttacker();
        ChunkPosition pos = new ChunkPosition(event.getVehicle().getLocation());
        Player player = resolveAttacker(attacker);
        if (player != null) {
            checkPermission(player, pos, event, "DESTROY_VEHICLES");
        } else if (attacker != null && claimManager.isChunkClaimed(pos)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerEnterVehicle(PlayerInteractEntityEvent event) {
        if (event.getRightClicked() instanceof Vehicle) {
            Player player = event.getPlayer();
            ChunkPosition pos = new ChunkPosition(event.getRightClicked().getLocation());
            checkPermission(player, pos, event, "RIDE_VEHICLES");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent event) {
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        if (event.getEntity() instanceof Vehicle) {
            ChunkPosition pos = new ChunkPosition(event.getEntity().getLocation());
            checkPermission(player, pos, event, "PLACE_VEHICLES");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onVehicleMove(VehicleMoveEvent event) {
        ChunkPosition fromChunk = new ChunkPosition(event.getFrom());
        ChunkPosition toChunk = new ChunkPosition(event.getTo());
        if (fromChunk.equals(toChunk)) {
            return;
        }

        ClaimProfile toProfile = claimManager.getProfileAt(toChunk);
        if (toProfile == null) {
            return;
        }

        // Prevent banned players from riding vehicles into claims they are banned from
        for (Entity passenger : event.getVehicle().getPassengers()) {
            if (passenger instanceof Player p && !p.hasPermission("landclaim.admin")
                    && toProfile.isBanned(p.getUniqueId())) {
                event.getVehicle().setVelocity(new org.bukkit.util.Vector(0, 0, 0));
                event.getVehicle().teleportAsync(event.getFrom());
                return;
            }
        }

        // Prevent hopper and TNT minecarts from entering claims they didn't originate from
        if (event.getVehicle() instanceof HopperMinecart || event.getVehicle() instanceof ExplosiveMinecart) {
            UUID toOwner = toProfile.getProfileId();
            UUID fromOwner = claimManager.isChunkClaimed(fromChunk) ? claimManager.getChunkOwner(fromChunk) : null;

            if (fromOwner == null || !fromOwner.equals(toOwner)) {
                event.getVehicle().setVelocity(new org.bukkit.util.Vector(0, 0, 0));
                event.getVehicle().teleportAsync(event.getFrom());
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerPlaceVehicle(PlayerInteractEvent event) {
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK)
            return;

        if (event.getItem() == null || event.getClickedBlock() == null)
            return;

        String materialName = event.getItem().getType().name();
        if (materialName.endsWith("_BOAT") || materialName.endsWith("_CHEST_BOAT")
                || materialName.endsWith("_RAFT") || materialName.endsWith("_CHEST_RAFT")
                || materialName.endsWith("_MINECART") || materialName.equals("MINECART")) {
            Player player = event.getPlayer();
            org.bukkit.block.Block placedBlock = event.getClickedBlock().getRelative(event.getBlockFace());
            ChunkPosition pos = new ChunkPosition(placedBlock.getLocation());
            checkPermission(player, pos, event, "PLACE_VEHICLES");
        }
    }
}
