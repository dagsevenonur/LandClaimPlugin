package org.ayosynk.landClaimPlugin.listeners;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.config.PluginConfig;
import org.ayosynk.landClaimPlugin.gui.FarmerGUI;
import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.managers.ConfigManager;
import org.ayosynk.landClaimPlugin.managers.FarmerManager;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimFarmer;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;

/**
 * Handles automatic farm item collection inside claim boundaries,
 * right-click interaction on Farmer NPCs, NPC protection, and chunk lifecycle.
 */
public class FarmerListener implements Listener {

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final FarmerManager farmerManager;
    private final ConfigManager configManager;

    public FarmerListener(LandClaimPlugin plugin, ClaimManager claimManager,
            FarmerManager farmerManager, ConfigManager configManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
        this.farmerManager = farmerManager;
        this.configManager = configManager;
    }

    // --- Farm Item Collection ---

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        PluginConfig.FarmerSettings cfg = farmerManager.getSettings();
        if (cfg != null && cfg.ignorePlayerDrops) {
            event.getItemDrop().getPersistentDataContainer().set(
                    farmerManager.getPlayerDropKey(), PersistentDataType.BYTE, (byte) 1);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        if (!farmerManager.isEnabled()) return;

        Item itemEntity = event.getEntity();
        PluginConfig.FarmerSettings cfg = farmerManager.getSettings();
        boolean ignorePlayerDrops = cfg == null || cfg.ignorePlayerDrops;

        if (ignorePlayerDrops) {
            // Player-dropped items carry a thrower UUID (and/or our PDC marker)
            if (itemEntity.getThrower() != null) {
                return;
            }
            if (itemEntity.getPersistentDataContainer().has(farmerManager.getPlayerDropKey(), PersistentDataType.BYTE)) {
                return;
            }
        }

        ItemStack stack = itemEntity.getItemStack();
        if (stack.getType().isAir() || stack.getAmount() <= 0) return;

        // Never swallow custom/named/enchanted items
        if (stack.hasItemMeta()) return;

        if (!farmerManager.isCollectable(stack.getType())) return;

        ChunkPosition chunkPos = new ChunkPosition(event.getLocation());
        ClaimProfile profile = claimManager.getProfileAt(chunkPos);
        if (profile == null) return;

        ClaimFarmer farmer = farmerManager.getFarmer(profile.getProfileId());
        if (farmer == null || !farmer.isEnabled()) return;

        int originalAmount = stack.getAmount();
        int added = farmerManager.collectItem(profile, stack.getType(), originalAmount);

        if (added >= originalAmount) {
            event.setCancelled(true);
            return;
        }

        boolean deleteOverflow = cfg != null && cfg.deleteOverflowWhenFull;
        if (deleteOverflow) {
            event.setCancelled(true);
        } else if (added > 0) {
            stack.setAmount(originalAmount - added);
            itemEntity.setItemStack(stack);
        }
    }

    // --- NPC Right-Click Interaction ---

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        Entity target = event.getRightClicked();
        if (!farmerManager.isFarmerNpc(target)) return;

        // Always cancel villager trade UI and prevent EntityProtectionListener from rejecting
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;

        Player player = event.getPlayer();
        if (!farmerManager.isEnabled()) {
            player.sendMessage(configManager.getMessage("farmer-disabled-server"));
            return;
        }

        UUID profileId = farmerManager.getProfileIdFromNpc(target);
        if (profileId == null) return;

        ClaimProfile profile = claimManager.getProfileById(profileId);
        if (profile == null) return;

        if (!farmerManager.canUseFarmer(profile, player)) {
            player.sendMessage(configManager.getMessage("farmer-no-permission"));
            return;
        }

        FoliaScheduler.runForPlayer(plugin, player, () -> FarmerGUI.open(player, profile, plugin));
    }

    // --- NPC Protections ---

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityDamage(EntityDamageEvent event) {
        if (farmerManager.isFarmerNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (farmerManager.isFarmerNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityTarget(EntityTargetEvent event) {
        if (event.getTarget() != null && farmerManager.isFarmerNpc(event.getTarget())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityTransform(EntityTransformEvent event) {
        if (farmerManager.isFarmerNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityPortal(EntityPortalEvent event) {
        if (farmerManager.isFarmerNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerLeash(PlayerLeashEntityEvent event) {
        if (farmerManager.isFarmerNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (farmerManager.isFarmerNpc(event.getEntered())) {
            event.setCancelled(true);
        }
    }

    // --- Chunk Lifecycle ---

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        farmerManager.onChunkLoad(event.getChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent event) {
        farmerManager.onChunkUnload(event.getChunk());
    }
}
