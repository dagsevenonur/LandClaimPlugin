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
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Handles automatic farm item collection inside claim boundaries,
 * right-click interaction on Farmer NPCs, NPC protection, and chunk lifecycle.
 */
public class FarmerListener implements Listener {

    private static final long EXEMPT_DROP_WINDOW_MS = 300L;
    private static final double EXEMPT_DROP_RADIUS_SQ = 9.0; // 3 blocks
    private static final long HOLOGRAM_REFRESH_THROTTLE_MS = 2000L;

    private static final class ExemptDropWindow {
        final String worldName;
        final double x;
        final double y;
        final double z;
        final long expiresAt;
        final Map<Material, Integer> remaining;

        ExemptDropWindow(String worldName, double x, double y, double z, long expiresAt, Map<Material, Integer> remaining) {
            this.worldName = worldName;
            this.x = x;
            this.y = y;
            this.z = z;
            this.expiresAt = expiresAt;
            this.remaining = remaining;
        }
    }

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final FarmerManager farmerManager;
    private final ConfigManager configManager;
    private final List<ExemptDropWindow> exemptDropWindows = new CopyOnWriteArrayList<>();
    private final Map<UUID, Long> lastHologramRefresh = new ConcurrentHashMap<>();

    public FarmerListener(LandClaimPlugin plugin, ClaimManager claimManager,
            FarmerManager farmerManager, ConfigManager configManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
        this.farmerManager = farmerManager;
        this.configManager = configManager;
    }

    private void registerExemptDrops(Location loc, Iterable<ItemStack> items) {
        if (loc == null || loc.getWorld() == null) return;
        Map<Material, Integer> counts = new EnumMap<>(Material.class);
        for (ItemStack item : items) {
            if (item == null || item.getType().isAir() || item.getAmount() <= 0 || item.hasItemMeta()) {
                continue;
            }
            if (farmerManager.isCollectable(item.getType())) {
                counts.merge(item.getType(), item.getAmount(), Integer::sum);
            }
        }
        if (!counts.isEmpty()) {
            long now = System.currentTimeMillis();
            exemptDropWindows.removeIf(w -> w.expiresAt < now || w.remaining.isEmpty());
            exemptDropWindows.add(new ExemptDropWindow(
                    loc.getWorld().getName(),
                    loc.getX(), loc.getY(), loc.getZ(),
                    now + EXEMPT_DROP_WINDOW_MS,
                    counts));
        }
    }

    private boolean consumeExemptDrop(Location loc, Material material, int amount) {
        if (exemptDropWindows.isEmpty() || loc == null || loc.getWorld() == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        String worldName = loc.getWorld().getName();

        for (ExemptDropWindow window : exemptDropWindows) {
            if (window.expiresAt < now) {
                exemptDropWindows.remove(window);
                continue;
            }
            if (!window.worldName.equals(worldName)) continue;
            double dx = loc.getX() - window.x;
            double dy = loc.getY() - window.y;
            double dz = loc.getZ() - window.z;
            if ((dx * dx + dy * dy + dz * dz) > EXEMPT_DROP_RADIUS_SQ) continue;

            synchronized (window) {
                Integer avail = window.remaining.get(material);
                if (avail != null && avail > 0) {
                    int left = avail - amount;
                    if (left <= 0) {
                        window.remaining.remove(material);
                    } else {
                        window.remaining.put(material, left);
                    }
                    if (window.remaining.isEmpty()) {
                        exemptDropWindows.remove(window);
                    }
                    return true;
                }
            }
        }
        return false;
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

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (!farmerManager.isEnabled() || event.getKeepInventory() || event.getDrops().isEmpty()) {
            return;
        }
        registerExemptDrops(event.getEntity().getLocation(), event.getDrops());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onContainerBreak(BlockBreakEvent event) {
        if (!farmerManager.isEnabled()) {
            return;
        }
        if (event.getBlock().getState(false) instanceof InventoryHolder holder) {
            ItemStack[] contents = holder.getInventory().getContents();
            if (contents != null && contents.length > 0) {
                registerExemptDrops(
                        event.getBlock().getLocation().add(0.5, 0.5, 0.5),
                        java.util.Arrays.asList(contents));
            }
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

        // Never swallow items spilled by player death or breaking a container
        if (consumeExemptDrop(event.getLocation(), stack.getType(), stack.getAmount())) {
            return;
        }

        ChunkPosition chunkPos = new ChunkPosition(event.getLocation());
        ClaimProfile profile = claimManager.getProfileAt(chunkPos);
        if (profile == null) return;

        ClaimFarmer farmer = farmerManager.getFarmer(profile.getProfileId());
        if (farmer == null || !farmer.isEnabled()) return;

        int originalAmount = stack.getAmount();
        int added = farmerManager.collectItem(profile, stack.getType(), originalAmount);

        if (added > 0) {
            long now = System.currentTimeMillis();
            Long last = lastHologramRefresh.get(profile.getProfileId());
            if (last == null || (now - last) >= HOLOGRAM_REFRESH_THROTTLE_MS) {
                lastHologramRefresh.put(profile.getProfileId(), now);
                farmerManager.updateHologram(profile);
            }
        }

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
