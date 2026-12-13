package org.ayosynk.landClaimPlugin.managers;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.config.PluginConfig;
import org.ayosynk.landClaimPlugin.hooks.economy.EconomyHook;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimFarmer;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages Claim Farmers (Çiftçi): purchase, 5-tier upgrades, item collection,
 * withdrawal, optional selling, Folia-safe Villager NPC + TextDisplay hologram,
 * and batched async DB persistence.
 */
public class FarmerManager {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final ConfigManager configManager;

    private final NamespacedKey npcKey;
    private final NamespacedKey hologramKey;
    private final NamespacedKey playerDropKey;

    private final Map<UUID, ClaimFarmer> farmers = new ConcurrentHashMap<>();
    private final Set<UUID> dirtyFarmers = ConcurrentHashMap.newKeySet();
    private final Map<ChunkPosition, Set<UUID>> farmerChunkIndex = new ConcurrentHashMap<>();
    private final Map<UUID, ChunkPosition> farmerReverseChunkIndex = new ConcurrentHashMap<>();

    private final Map<UUID, Villager> activeNpcs = new ConcurrentHashMap<>();
    private final Map<UUID, TextDisplay> activeHolograms = new ConcurrentHashMap<>();

    private volatile Set<Material> collectableMaterials = Collections.emptySet();
    private volatile List<Material> orderedCollectableMaterials = Collections.emptyList();
    private volatile Map<Material, Double> sellPrices = Collections.emptyMap();

    private FoliaScheduler.ScheduledHandle flushHandle;

    public FarmerManager(LandClaimPlugin plugin, ClaimManager claimManager, ConfigManager configManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
        this.configManager = configManager;
        this.npcKey = new NamespacedKey(plugin, "claim_farmer_npc");
        this.hologramKey = new NamespacedKey(plugin, "claim_farmer_hologram");
        this.playerDropKey = new NamespacedKey(plugin, "claim_farmer_player_drop");
        refreshConfigCaches();
    }

    // --- Lifecycle ---

    public CompletableFuture<Void> loadFromDatabase() {
        return plugin.getDatabaseManager().getFarmerDao().loadAllFarmers()
                .thenAccept(loaded -> {
                    farmers.clear();
                    farmers.putAll(loaded);
                    rebuildFarmerChunkIndex();
                    plugin.getLogger().info("Loaded " + farmers.size() + " claim farmers.");
                    startFlushTask();
                    spawnAllLoadedNpcs();
                })
                .exceptionally(ex -> {
                    plugin.getLogger().severe("Failed to load claim farmers: " + ex.getMessage());
                    ex.printStackTrace();
                    return null;
                });
    }

    public void reloadConfig() {
        refreshConfigCaches();
        startFlushTask();
        if (!isEnabled()) {
            cleanupAllEntities();
        } else {
            spawnAllLoadedNpcs();
        }
    }

    public void shutdown() {
        if (flushHandle != null) {
            flushHandle.cancel();
            flushHandle = null;
        }
        try {
            flushDirtySync();
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to flush dirty farmers during shutdown: " + e.getMessage());
            e.printStackTrace();
        }
        cleanupAllEntities();
    }

    private void startFlushTask() {
        if (flushHandle != null) {
            flushHandle.cancel();
            flushHandle = null;
        }
        PluginConfig.FarmerSettings cfg = getSettings();
        int intervalSeconds = cfg != null ? Math.max(10, cfg.saveIntervalSeconds) : 60;
        long ticks = intervalSeconds * 20L;
        flushHandle = FoliaScheduler.runTaskTimer(plugin, this::flushDirtyAsync, ticks, ticks);
    }

    private void flushDirtyAsync() {
        if (dirtyFarmers.isEmpty()) return;
        List<UUID> snapshot = new ArrayList<>(dirtyFarmers);
        for (UUID profileId : snapshot) {
            dirtyFarmers.remove(profileId);
            ClaimFarmer farmer = farmers.get(profileId);
            if (farmer != null) {
                plugin.getDatabaseManager().getFarmerDao().saveFarmer(farmer);
            }
        }
    }

    private void flushDirtySync() {
        if (dirtyFarmers.isEmpty()) return;
        List<UUID> snapshot = new ArrayList<>(dirtyFarmers);
        dirtyFarmers.clear();
        for (UUID profileId : snapshot) {
            ClaimFarmer farmer = farmers.get(profileId);
            if (farmer != null) {
                plugin.getDatabaseManager().getFarmerDao().saveFarmerSync(farmer);
            }
        }
    }

    public void refreshConfigCaches() {
        PluginConfig.FarmerSettings cfg = getSettings();
        if (cfg == null) {
            collectableMaterials = Collections.emptySet();
            orderedCollectableMaterials = Collections.emptyList();
            sellPrices = Collections.emptyMap();
            return;
        }

        Set<Material> mats = EnumSet.noneOf(Material.class);
        List<Material> ordered = new ArrayList<>();
        if (cfg.collectableItems != null) {
            for (String raw : cfg.collectableItems) {
                if (raw == null || raw.isBlank()) continue;
                Material m = Material.matchMaterial(raw.trim());
                if (m != null && m.isItem() && !m.isAir() && mats.add(m)) {
                    ordered.add(m);
                }
            }
        }
        this.collectableMaterials = Collections.unmodifiableSet(mats);
        this.orderedCollectableMaterials = Collections.unmodifiableList(ordered);

        Map<Material, Double> prices = new ConcurrentHashMap<>();
        if (cfg.sellPrices != null) {
            for (Map.Entry<String, Double> entry : cfg.sellPrices.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0) continue;
                Material m = Material.matchMaterial(entry.getKey().trim());
                if (m != null && m.isItem()) {
                    prices.put(m, entry.getValue());
                }
            }
        }
        this.sellPrices = Collections.unmodifiableMap(prices);
    }

    // --- Config & Query Helpers ---

    public PluginConfig.FarmerSettings getSettings() {
        PluginConfig cfg = configManager.getPluginConfig();
        return cfg != null ? cfg.farmer : null;
    }

    public boolean isEnabled() {
        PluginConfig.FarmerSettings cfg = getSettings();
        return cfg != null && cfg.enabled;
    }

    public boolean isSellEnabled() {
        PluginConfig.FarmerSettings cfg = getSettings();
        return cfg != null && cfg.sellEnabled;
    }

    public double getPurchaseCost() {
        PluginConfig.FarmerSettings cfg = getSettings();
        return cfg != null ? Math.max(0.0, cfg.purchaseCost) : 1500.0;
    }

    public int getMaxLevel() {
        PluginConfig.FarmerSettings cfg = getSettings();
        if (cfg == null) return 5;
        int limitCount = cfg.levelLimits != null ? cfg.levelLimits.size() : 5;
        return Math.max(1, Math.min(cfg.maxLevel, limitCount));
    }

    public int getStorageLimit(int level) {
        PluginConfig.FarmerSettings cfg = getSettings();
        if (cfg == null || cfg.levelLimits == null || cfg.levelLimits.isEmpty()) {
            return 256 * Math.max(1, level);
        }
        int idx = Math.max(0, Math.min(level - 1, cfg.levelLimits.size() - 1));
        return Math.max(1, cfg.levelLimits.get(idx));
    }

    public double getNextUpgradeCost(int currentLevel) {
        PluginConfig.FarmerSettings cfg = getSettings();
        if (cfg == null || currentLevel >= getMaxLevel()) return -1.0;
        if (cfg.upgradeCosts == null || cfg.upgradeCosts.isEmpty()) return 1000.0 * currentLevel;
        int idx = Math.max(0, Math.min(currentLevel - 1, cfg.upgradeCosts.size() - 1));
        return Math.max(0.0, cfg.upgradeCosts.get(idx));
    }

    public double getSellPrice(Material material) {
        if (material == null) return 0.0;
        return sellPrices.getOrDefault(material, 0.0);
    }

    public boolean isCollectable(Material material) {
        return material != null && collectableMaterials.contains(material);
    }

    public List<Material> getOrderedCollectableMaterials() {
        return orderedCollectableMaterials;
    }

    public NamespacedKey getPlayerDropKey() {
        return playerDropKey;
    }

    public ClaimFarmer getFarmer(UUID profileId) {
        return profileId != null ? farmers.get(profileId) : null;
    }

    public boolean hasFarmer(UUID profileId) {
        return profileId != null && farmers.containsKey(profileId);
    }

    public boolean canUseFarmer(ClaimProfile profile, Player player) {
        if (profile == null || player == null) return false;
        if (profile.canManage(player)) return true;
        return PermissionResolver.hasPermission(profile, player.getUniqueId(), "USE_FARMER")
                || PermissionResolver.hasPermission(profile, player.getUniqueId(), "MANAGE_FARMER");
    }

    public boolean canManageFarmer(ClaimProfile profile, Player player) {
        if (profile == null || player == null) return false;
        if (profile.canManage(player)) return true;
        return PermissionResolver.hasPermission(profile, player.getUniqueId(), "MANAGE_FARMER");
    }

    public Location getFarmerLocation(ClaimFarmer farmer) {
        if (farmer == null || !farmer.hasLocation()) return null;
        World world = Bukkit.getWorld(farmer.getWorld());
        if (world == null) return null;
        return new Location(world, farmer.getX(), farmer.getY(), farmer.getZ(), farmer.getYaw(), farmer.getPitch());
    }

    public boolean isFarmerNpc(Entity entity) {
        if (!(entity instanceof Villager)) return false;
        return entity.getPersistentDataContainer().has(npcKey, PersistentDataType.STRING);
    }

    public UUID getProfileIdFromNpc(Entity entity) {
        if (!(entity instanceof Villager)) return null;
        String raw = entity.getPersistentDataContainer().get(npcKey, PersistentDataType.STRING);
        if (raw == null || raw.isEmpty()) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // --- Core Gameplay Actions ---

    /**
     * Purchases and spawns a Farmer NPC for the given claim profile at {@code spawnLoc}.
     * Must be invoked on the player's region thread (or main thread on Paper).
     */
    public boolean purchaseFarmer(Player player, ClaimProfile profile, Location spawnLoc) {
        if (!isEnabled()) {
            player.sendMessage(configManager.getMessage("farmer-disabled-server"));
            return false;
        }
        if (profile == null || spawnLoc == null || spawnLoc.getWorld() == null) return false;

        if (!canManageFarmer(profile, player)) {
            player.sendMessage(configManager.getMessage("farmer-no-manage-permission"));
            return false;
        }
        if (hasFarmer(profile.getProfileId())) {
            player.sendMessage(configManager.getMessage("farmer-already-owned"));
            return false;
        }
        ChunkPosition pos = new ChunkPosition(spawnLoc);
        if (!profile.ownsChunk(pos)) {
            player.sendMessage(configManager.getMessage("farmer-must-be-in-claim"));
            return false;
        }

        double cost = getPurchaseCost();
        EconomyHook eco = plugin.getHookManager().getEconomyHook();
        if (cost > 0.0) {
            if (eco == null || !eco.isAvailable()) {
                player.sendMessage(configManager.getMessage("farmer-economy-unavailable"));
                return false;
            }
            double balance = eco.getBalance(player);
            if (balance < cost) {
                player.sendMessage(configManager.getMessage("farmer-insufficient-funds",
                        "<cost>", eco.format(cost),
                        "<balance>", eco.format(balance)));
                return false;
            }
            if (!eco.withdraw(player, cost)) {
                player.sendMessage(configManager.getMessage("farmer-economy-unavailable"));
                return false;
            }
        }

        ClaimFarmer farmer = new ClaimFarmer(profile.getProfileId());
        farmer.setEnabled(true);
        farmer.setLevel(1);
        farmer.setLocation(
                spawnLoc.getWorld().getName(),
                spawnLoc.getX(),
                spawnLoc.getY(),
                spawnLoc.getZ(),
                spawnLoc.getYaw(),
                0f);

        farmers.put(profile.getProfileId(), farmer);
        indexFarmerChunk(farmer);
        plugin.getDatabaseManager().getFarmerDao().saveFarmer(farmer);

        spawnOrUpdateNpc(profile, farmer);

        String formattedCost = eco != null ? eco.format(cost) : String.valueOf(cost);
        player.sendMessage(configManager.getMessage("farmer-purchased", "<cost>", formattedCost));
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_YES, 1.0f, 1.1f);
        return true;
    }

    /**
     * Upgrades the claim's Farmer to the next tier (up to {@link #getMaxLevel()}).
     */
    public boolean upgradeFarmer(Player player, ClaimProfile profile) {
        if (!isEnabled()) {
            player.sendMessage(configManager.getMessage("farmer-disabled-server"));
            return false;
        }
        if (profile == null) return false;
        if (!canManageFarmer(profile, player)) {
            player.sendMessage(configManager.getMessage("farmer-no-manage-permission"));
            return false;
        }

        ClaimFarmer farmer = getFarmer(profile.getProfileId());
        if (farmer == null) {
            EconomyHook eco = plugin.getHookManager().getEconomyHook();
            String costStr = eco != null ? eco.format(getPurchaseCost()) : String.valueOf(getPurchaseCost());
            player.sendMessage(configManager.getMessage("farmer-not-owned", "<cost>", costStr));
            return false;
        }

        int maxLevel = getMaxLevel();
        if (farmer.getLevel() >= maxLevel) {
            player.sendMessage(configManager.getMessage("farmer-max-level", "<level>", String.valueOf(maxLevel)));
            return false;
        }

        double cost = getNextUpgradeCost(farmer.getLevel());
        EconomyHook eco = plugin.getHookManager().getEconomyHook();
        if (cost > 0.0) {
            if (eco == null || !eco.isAvailable()) {
                player.sendMessage(configManager.getMessage("farmer-economy-unavailable"));
                return false;
            }
            double balance = eco.getBalance(player);
            if (balance < cost) {
                player.sendMessage(configManager.getMessage("farmer-insufficient-funds",
                        "<cost>", eco.format(cost),
                        "<balance>", eco.format(balance)));
                return false;
            }
            if (!eco.withdraw(player, cost)) {
                player.sendMessage(configManager.getMessage("farmer-economy-unavailable"));
                return false;
            }
        }

        int newLevel = farmer.getLevel() + 1;
        farmer.setLevel(newLevel);
        dirtyFarmers.remove(profile.getProfileId());
        plugin.getDatabaseManager().getFarmerDao().saveFarmer(farmer);

        spawnOrUpdateNpc(profile, farmer);

        player.sendMessage(configManager.getMessage("farmer-upgraded",
                "<level>", String.valueOf(newLevel),
                "<limit>", String.valueOf(getStorageLimit(newLevel))));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.2f);
        return true;
    }

    /**
     * Toggles the Farmer between active and disabled.
     */
    public boolean toggleFarmer(Player player, ClaimProfile profile) {
        if (!isEnabled()) {
            player.sendMessage(configManager.getMessage("farmer-disabled-server"));
            return false;
        }
        if (profile == null) return false;
        if (!canManageFarmer(profile, player)) {
            player.sendMessage(configManager.getMessage("farmer-no-manage-permission"));
            return false;
        }

        ClaimFarmer farmer = getFarmer(profile.getProfileId());
        if (farmer == null) {
            EconomyHook eco = plugin.getHookManager().getEconomyHook();
            String costStr = eco != null ? eco.format(getPurchaseCost()) : String.valueOf(getPurchaseCost());
            player.sendMessage(configManager.getMessage("farmer-not-owned", "<cost>", costStr));
            return false;
        }

        boolean newState = !farmer.isEnabled();
        farmer.setEnabled(newState);
        dirtyFarmers.remove(profile.getProfileId());
        plugin.getDatabaseManager().getFarmerDao().saveFarmer(farmer);

        spawnOrUpdateNpc(profile, farmer);

        player.sendMessage(configManager.getMessage(newState ? "farmer-enabled" : "farmer-disabled"));
        player.playSound(player.getLocation(),
                newState ? Sound.BLOCK_NOTE_BLOCK_PLING : Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, newState ? 1.4f : 0.8f);
        return true;
    }

    /**
     * Relocates the Farmer NPC to {@code newLoc} inside the claim.
     */
    public boolean relocateFarmer(Player player, ClaimProfile profile, Location newLoc) {
        if (!isEnabled()) {
            if (player != null) player.sendMessage(configManager.getMessage("farmer-disabled-server"));
            return false;
        }
        if (profile == null || newLoc == null || newLoc.getWorld() == null) return false;

        if (player != null && !canManageFarmer(profile, player)) {
            player.sendMessage(configManager.getMessage("farmer-no-manage-permission"));
            return false;
        }

        ClaimFarmer farmer = getFarmer(profile.getProfileId());
        if (farmer == null) {
            if (player != null) {
                EconomyHook eco = plugin.getHookManager().getEconomyHook();
                String costStr = eco != null ? eco.format(getPurchaseCost()) : String.valueOf(getPurchaseCost());
                player.sendMessage(configManager.getMessage("farmer-not-owned", "<cost>", costStr));
            }
            return false;
        }

        ChunkPosition pos = new ChunkPosition(newLoc);
        if (!profile.ownsChunk(pos)) {
            if (player != null) player.sendMessage(configManager.getMessage("farmer-must-be-in-claim"));
            return false;
        }

        Location oldLoc = getFarmerLocation(farmer);
        if (oldLoc != null) {
            final UUID pid = profile.getProfileId();
            FoliaScheduler.runAtLocation(plugin, oldLoc, () -> removeEntitiesAt(pid, oldLoc));
        }

        farmer.setLocation(
                newLoc.getWorld().getName(),
                newLoc.getX(),
                newLoc.getY(),
                newLoc.getZ(),
                newLoc.getYaw(),
                0f);
        indexFarmerChunk(farmer);
        dirtyFarmers.remove(profile.getProfileId());
        plugin.getDatabaseManager().getFarmerDao().saveFarmer(farmer);

        spawnOrUpdateNpc(profile, farmer);

        if (player != null) {
            player.sendMessage(configManager.getMessage("farmer-moved",
                    "<x>", String.valueOf(newLoc.getBlockX()),
                    "<y>", String.valueOf(newLoc.getBlockY()),
                    "<z>", String.valueOf(newLoc.getBlockZ())));
            player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.2f);
        }
        return true;
    }

    /**
     * Attempts to collect a dropped farm item into the profile's Farmer storage.
     *
     * @return the number of items actually absorbed into storage
     */
    public int collectItem(ClaimProfile profile, Material material, int amount) {
        if (!isEnabled() || profile == null || material == null || amount <= 0) return 0;
        if (!isCollectable(material)) return 0;

        ClaimFarmer farmer = farmers.get(profile.getProfileId());
        if (farmer == null || !farmer.isEnabled()) return 0;

        int limit = getStorageLimit(farmer.getLevel());
        int added = farmer.addItem(material, amount, limit);
        if (added > 0) {
            dirtyFarmers.add(profile.getProfileId());
        }
        return added;
    }

    /**
     * Withdraws up to {@code requestedAmount} of {@code material} into the player's inventory.
     * Must run on the player's region thread (or main thread on Paper).
     */
    public int withdrawItem(Player player, ClaimProfile profile, Material material, int requestedAmount) {
        if (player == null || profile == null || material == null) return 0;
        if (!canUseFarmer(profile, player)) {
            player.sendMessage(configManager.getMessage("farmer-no-permission"));
            return 0;
        }
        if (requestedAmount <= 0) {
            player.sendMessage(configManager.getMessage("farmer-invalid-amount"));
            return 0;
        }

        ClaimFarmer farmer = getFarmer(profile.getProfileId());
        if (farmer == null) return 0;

        long stored = farmer.getStoredAmount(material);
        if (stored <= 0) {
            player.sendMessage(configManager.getMessage("farmer-item-empty"));
            return 0;
        }

        int freeSpace = computeInventorySpace(player, material);
        if (freeSpace <= 0) {
            player.sendMessage(configManager.getMessage("farmer-inventory-full"));
            return 0;
        }

        int target = (int) Math.min(Math.min(requestedAmount, freeSpace), stored);
        int removed = farmer.removeItem(material, target);
        if (removed <= 0) {
            player.sendMessage(configManager.getMessage("farmer-item-empty"));
            return 0;
        }

        int maxStack = Math.max(1, material.getMaxStackSize());
        int remainingToGive = removed;
        int leftover = 0;

        while (remainingToGive > 0) {
            int batch = Math.min(maxStack, remainingToGive);
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(new ItemStack(material, batch));
            if (!overflow.isEmpty()) {
                for (ItemStack extra : overflow.values()) {
                    leftover += extra.getAmount();
                }
            }
            remainingToGive -= batch;
        }

        // Refund any unexpected overflow back to Farmer storage so zero items are lost
        if (leftover > 0) {
            farmer.setStoredAmount(material, farmer.getStoredAmount(material) + leftover);
        }

        int actualGiven = removed - leftover;
        if (actualGiven > 0) {
            dirtyFarmers.add(profile.getProfileId());
            player.sendMessage(configManager.getMessage("farmer-withdrew",
                    "<amount>", String.valueOf(actualGiven),
                    "<item>", formatMaterialName(material)));
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.7f, 1.2f);
        } else {
            player.sendMessage(configManager.getMessage("farmer-inventory-full"));
        }
        return actualGiven;
    }

    /**
     * Sells a specific material from Farmer storage (when sellEnabled is true).
     */
    public boolean sellItem(Player player, ClaimProfile profile, Material material) {
        if (!isSellEnabled()) {
            player.sendMessage(configManager.getMessage("farmer-sell-disabled"));
            return false;
        }
        if (!canUseFarmer(profile, player)) {
            player.sendMessage(configManager.getMessage("farmer-no-permission"));
            return false;
        }
        ClaimFarmer farmer = getFarmer(profile.getProfileId());
        if (farmer == null) return false;

        double unitPrice = getSellPrice(material);
        if (unitPrice <= 0.0) {
            player.sendMessage(configManager.getMessage("farmer-cannot-sell-item"));
            return false;
        }

        EconomyHook eco = plugin.getHookManager().getEconomyHook();
        if (eco == null || !eco.isAvailable()) {
            player.sendMessage(configManager.getMessage("farmer-economy-unavailable"));
            return false;
        }

        long stored = farmer.getStoredAmount(material);
        if (stored <= 0) {
            player.sendMessage(configManager.getMessage("farmer-item-empty"));
            return false;
        }

        int toSell = (int) Math.min(Integer.MAX_VALUE, stored);
        int removed = farmer.removeItem(material, toSell);
        if (removed <= 0) {
            player.sendMessage(configManager.getMessage("farmer-item-empty"));
            return false;
        }

        double earned = removed * unitPrice;
        if (!eco.deposit(player, earned)) {
            farmer.setStoredAmount(material, farmer.getStoredAmount(material) + removed);
            player.sendMessage(configManager.getMessage("farmer-economy-unavailable"));
            return false;
        }

        dirtyFarmers.add(profile.getProfileId());
        player.sendMessage(configManager.getMessage("farmer-sold",
                "<amount>", String.valueOf(removed),
                "<item>", formatMaterialName(material),
                "<earned>", eco.format(earned)));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
        return true;
    }

    /**
     * Sells all sellable items in the Farmer storage (when sellEnabled is true).
     */
    public boolean sellAllItems(Player player, ClaimProfile profile) {
        if (!isSellEnabled()) {
            player.sendMessage(configManager.getMessage("farmer-sell-disabled"));
            return false;
        }
        if (!canUseFarmer(profile, player)) {
            player.sendMessage(configManager.getMessage("farmer-no-permission"));
            return false;
        }
        ClaimFarmer farmer = getFarmer(profile.getProfileId());
        if (farmer == null) return false;

        EconomyHook eco = plugin.getHookManager().getEconomyHook();
        if (eco == null || !eco.isAvailable()) {
            player.sendMessage(configManager.getMessage("farmer-economy-unavailable"));
            return false;
        }

        Map<Material, Long> snapshot = farmer.getStorageSnapshot();
        long totalSold = 0L;
        double totalEarned = 0.0;
        List<Map.Entry<Material, Integer>> deducted = new ArrayList<>();

        for (Map.Entry<Material, Long> entry : snapshot.entrySet()) {
            double unitPrice = getSellPrice(entry.getKey());
            if (unitPrice <= 0.0 || entry.getValue() == null || entry.getValue() <= 0) continue;
            int toSell = (int) Math.min(Integer.MAX_VALUE, entry.getValue());
            int removed = farmer.removeItem(entry.getKey(), toSell);
            if (removed > 0) {
                deducted.add(Map.entry(entry.getKey(), removed));
                totalSold += removed;
                totalEarned += removed * unitPrice;
            }
        }

        if (totalSold <= 0L) {
            player.sendMessage(configManager.getMessage("farmer-item-empty"));
            return false;
        }

        if (!eco.deposit(player, totalEarned)) {
            for (Map.Entry<Material, Integer> entry : deducted) {
                farmer.setStoredAmount(entry.getKey(), farmer.getStoredAmount(entry.getKey()) + entry.getValue());
            }
            player.sendMessage(configManager.getMessage("farmer-economy-unavailable"));
            return false;
        }

        dirtyFarmers.add(profile.getProfileId());
        player.sendMessage(configManager.getMessage("farmer-sold-all",
                "<amount>", String.valueOf(totalSold),
                "<earned>", eco.format(totalEarned)));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.3f);
        return true;
    }

    public double calculateTotalSellValue(ClaimFarmer farmer) {
        if (farmer == null) return 0.0;
        double total = 0.0;
        for (Map.Entry<Material, Long> entry : farmer.getStorageSnapshot().entrySet()) {
            double price = getSellPrice(entry.getKey());
            if (price > 0.0 && entry.getValue() != null && entry.getValue() > 0) {
                total += entry.getValue() * price;
            }
        }
        return total;
    }

    // --- Claim Lifecycle Hooks ---

    public void handleChunkUnclaimed(ClaimProfile profile, ChunkPosition unclaimedChunk) {
        if (profile == null || unclaimedChunk == null) return;
        ClaimFarmer farmer = farmers.get(profile.getProfileId());
        if (farmer == null || !farmer.hasLocation()) return;

        ChunkPosition npcChunk = new ChunkPosition(
                farmer.getWorld(),
                ((int) Math.floor(farmer.getX())) >> 4,
                ((int) Math.floor(farmer.getZ())) >> 4);

        if (!npcChunk.equals(unclaimedChunk)) return;

        Location oldLoc = getFarmerLocation(farmer);
        if (oldLoc != null) {
            final UUID pid = profile.getProfileId();
            FoliaScheduler.runAtLocation(plugin, oldLoc, () -> removeEntitiesAt(pid, oldLoc));
        }

        if (profile.getOwnedChunks().isEmpty()) {
            farmer.clearLocation();
            unindexFarmerChunk(profile.getProfileId());
            dirtyFarmers.remove(profile.getProfileId());
            plugin.getDatabaseManager().getFarmerDao().saveFarmer(farmer);
            return;
        }

        ChunkPosition nextChunk = profile.getOwnedChunks().iterator().next();
        World world = Bukkit.getWorld(nextChunk.world());
        if (world == null) {
            farmer.clearLocation();
            unindexFarmerChunk(profile.getProfileId());
            plugin.getDatabaseManager().getFarmerDao().saveFarmer(farmer);
            return;
        }

        Location fallback = findChunkCenterLocation(world, nextChunk);
        farmer.setLocation(world.getName(), fallback.getX(), fallback.getY(), fallback.getZ(), 0f, 0f);
        indexFarmerChunk(farmer);
        dirtyFarmers.remove(profile.getProfileId());
        plugin.getDatabaseManager().getFarmerDao().saveFarmer(farmer);
        spawnOrUpdateNpc(profile, farmer);
    }

    public void handleProfileDeleted(UUID profileId) {
        if (profileId == null) return;
        dirtyFarmers.remove(profileId);
        unindexFarmerChunk(profileId);
        ClaimFarmer farmer = farmers.remove(profileId);
        if (farmer == null) return;

        Location oldLoc = getFarmerLocation(farmer);
        if (oldLoc != null) {
            FoliaScheduler.runAtLocation(plugin, oldLoc, () -> removeEntitiesAt(profileId, oldLoc));
        } else {
            removeTrackedOnly(profileId);
        }

        plugin.getDatabaseManager().getFarmerDao().deleteFarmer(profileId);
    }

    public void onChunkLoad(Chunk chunk) {
        if (!isEnabled() || chunk == null) return;
        ChunkPosition chunkPos = new ChunkPosition(chunk);
        Set<UUID> profileIds = farmerChunkIndex.get(chunkPos);
        if (profileIds == null || profileIds.isEmpty()) {
            return;
        }

        for (UUID profileId : profileIds) {
            ClaimFarmer farmer = farmers.get(profileId);
            if (farmer == null || !farmer.hasLocation()) continue;
            ClaimProfile profile = claimManager.getProfileById(profileId);
            if (profile != null) {
                Location loc = getFarmerLocation(farmer);
                if (loc != null) {
                    spawnOrUpdateAtLocation(profile, farmer, loc);
                }
            }
        }
    }

    public void onChunkUnload(Chunk chunk) {
        if (chunk == null) return;
        ChunkPosition chunkPos = new ChunkPosition(chunk);
        Set<UUID> profileIds = farmerChunkIndex.get(chunkPos);
        if (profileIds == null || profileIds.isEmpty()) {
            return;
        }

        for (UUID profileId : profileIds) {
            removeTrackedOnly(profileId);
        }
    }

    private void rebuildFarmerChunkIndex() {
        farmerChunkIndex.clear();
        farmerReverseChunkIndex.clear();
        for (ClaimFarmer farmer : farmers.values()) {
            indexFarmerChunk(farmer);
        }
    }

    private void indexFarmerChunk(ClaimFarmer farmer) {
        if (farmer == null) return;
        UUID profileId = farmer.getProfileId();
        unindexFarmerChunk(profileId);
        if (!farmer.hasLocation() || farmer.getWorld() == null) return;
        ChunkPosition pos = new ChunkPosition(
                farmer.getWorld(),
                ((int) Math.floor(farmer.getX())) >> 4,
                ((int) Math.floor(farmer.getZ())) >> 4);
        farmerReverseChunkIndex.put(profileId, pos);
        farmerChunkIndex.computeIfAbsent(pos, k -> ConcurrentHashMap.newKeySet()).add(profileId);
    }

    private void unindexFarmerChunk(UUID profileId) {
        if (profileId == null) return;
        ChunkPosition oldPos = farmerReverseChunkIndex.remove(profileId);
        if (oldPos != null) {
            farmerChunkIndex.computeIfPresent(oldPos, (k, set) -> {
                set.remove(profileId);
                return set.isEmpty() ? null : set;
            });
        }
    }

    public void spawnAllLoadedNpcs() {
        if (!isEnabled()) return;
        for (ClaimFarmer farmer : farmers.values()) {
            if (!farmer.hasLocation()) continue;
            ClaimProfile profile = claimManager.getProfileById(farmer.getProfileId());
            if (profile == null) continue;
            Location loc = getFarmerLocation(farmer);
            if (loc != null && loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                FoliaScheduler.runAtLocation(plugin, loc, () -> spawnOrUpdateAtLocation(profile, farmer, loc));
            }
        }
    }

    public void updateHologram(ClaimProfile profile) {
        if (!isEnabled() || profile == null) return;
        ClaimFarmer farmer = farmers.get(profile.getProfileId());
        if (farmer == null || !farmer.hasLocation()) return;
        spawnOrUpdateNpc(profile, farmer);
    }

    public void cleanupAllEntities() {
        for (Villager v : activeNpcs.values()) {
            try {
                if (v != null && !v.isDead()) {
                    v.remove();
                }
            } catch (Exception ignored) {
                // Best-effort during shutdown (NPCs are non-persistent)
            }
        }
        activeNpcs.clear();

        for (TextDisplay td : activeHolograms.values()) {
            try {
                if (td != null && !td.isDead()) {
                    td.remove();
                }
            } catch (Exception ignored) {
                // Best-effort during shutdown (holograms are non-persistent)
            }
        }
        activeHolograms.clear();
    }

    // --- Internal NPC & Hologram Management ---

    private void spawnOrUpdateNpc(ClaimProfile profile, ClaimFarmer farmer) {
        if (!isEnabled() || profile == null || farmer == null || !farmer.hasLocation()) return;
        Location loc = getFarmerLocation(farmer);
        if (loc == null) return;
        if (!loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;

        FoliaScheduler.runAtLocation(plugin, loc, () -> spawnOrUpdateAtLocation(profile, farmer, loc));
    }

    private void spawnOrUpdateAtLocation(ClaimProfile profile, ClaimFarmer farmer, Location loc) {
        if (loc.getWorld() == null) return;
        UUID pid = profile.getProfileId();

        // 1. Villager NPC
        Villager existingNpc = activeNpcs.get(pid);
        Villager.Profession profession = resolveProfession();
        Villager.Type biomeType = resolveVillagerType();
        int badgeLevel = Math.max(1, Math.min(5, farmer.getLevel()));

        if (existingNpc != null && existingNpc.isValid() && !existingNpc.isDead()) {
            existingNpc.setProfession(profession);
            existingNpc.setVillagerType(biomeType);
            existingNpc.setVillagerLevel(badgeLevel);
            if (!existingNpc.getLocation().getWorld().equals(loc.getWorld())
                    || existingNpc.getLocation().distanceSquared(loc) > 0.04) {
                existingNpc.teleportAsync(loc);
            }
        } else {
            removeOrphanedEntities(pid, loc);
            Villager spawned = loc.getWorld().spawn(loc, Villager.class, v -> {
                v.setAdult();
                v.setAgeLock(true);
                v.setProfession(profession);
                v.setVillagerType(biomeType);
                v.setVillagerLevel(badgeLevel);
                v.setAI(false);
                v.setInvulnerable(true);
                v.setSilent(true);
                v.setCollidable(false);
                v.setCanPickupItems(false);
                v.setRemoveWhenFarAway(false);
                v.setPersistent(false);
                v.setRotation(loc.getYaw(), 0f);
                v.getPersistentDataContainer().set(npcKey, PersistentDataType.STRING, pid.toString());
            });
            activeNpcs.put(pid, spawned);
        }

        // 2. Hologram TextDisplay above the Farmer
        double height = getSettings() != null ? getSettings().hologramHeight : 2.25;
        Location holoLoc = loc.clone().add(0.0, height, 0.0);
        Component text = buildHologramText(profile, farmer);

        TextDisplay existingHolo = activeHolograms.get(pid);
        if (existingHolo != null && existingHolo.isValid() && !existingHolo.isDead()) {
            existingHolo.text(text);
            if (!existingHolo.getLocation().getWorld().equals(holoLoc.getWorld())
                    || existingHolo.getLocation().distanceSquared(holoLoc) > 0.04) {
                existingHolo.teleportAsync(holoLoc);
            }
        } else {
            TextDisplay spawnedHolo = loc.getWorld().spawn(holoLoc, TextDisplay.class, td -> {
                td.text(text);
                td.setBillboard(Display.Billboard.CENTER);
                td.setShadowed(true);
                td.setSeeThrough(false);
                td.setDefaultBackground(false);
                td.setPersistent(false);
                td.getPersistentDataContainer().set(hologramKey, PersistentDataType.STRING, pid.toString());
            });
            activeHolograms.put(pid, spawnedHolo);
        }
    }

    private void removeEntitiesAt(UUID profileId, Location loc) {
        removeTrackedOnly(profileId);
        if (loc != null && loc.getWorld() != null) {
            removeOrphanedEntities(profileId, loc);
        }
    }

    private void removeTrackedOnly(UUID profileId) {
        Villager v = activeNpcs.remove(profileId);
        if (v != null && !v.isDead()) {
            v.remove();
        }
        TextDisplay td = activeHolograms.remove(profileId);
        if (td != null && !td.isDead()) {
            td.remove();
        }
    }

    private void removeOrphanedEntities(UUID profileId, Location loc) {
        if (loc.getWorld() == null) return;
        String expected = profileId.toString();
        Collection<Entity> nearby = loc.getWorld().getNearbyEntities(loc, 3.0, 4.0, 3.0);
        for (Entity e : nearby) {
            if (e instanceof Villager) {
                String tag = e.getPersistentDataContainer().get(npcKey, PersistentDataType.STRING);
                if (expected.equals(tag)) {
                    e.remove();
                }
            } else if (e instanceof TextDisplay) {
                String tag = e.getPersistentDataContainer().get(hologramKey, PersistentDataType.STRING);
                if (expected.equals(tag)) {
                    e.remove();
                }
            }
        }
    }

    private Component buildHologramText(ClaimProfile profile, ClaimFarmer farmer) {
        List<String> lines = getSettings() != null && getSettings().hologramLines != null
                ? getSettings().hologramLines
                : List.of("<gold><bold>Farmer</bold></gold>");

        String claimName = profile.getColoredName() != null ? profile.getColoredName() : profile.getName();
        String ownerName = profile.getDisplayOwnerName() != null ? profile.getDisplayOwnerName() : "Unknown";
        var farmerCfg = configManager.getFarmerConfig();
        String status = farmer.isEnabled()
                ? (farmerCfg != null ? farmerCfg.statusActive : "<green>Active")
                : (farmerCfg != null ? farmerCfg.statusDisabled : "<red>Disabled");
        int level = farmer.getLevel();
        int maxLevel = getMaxLevel();
        int limit = getStorageLimit(level);
        long totalItems = farmer.getTotalStoredItems();

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append("\n");
            String line = lines.get(i)
                    .replace("<claim_name>", claimName)
                    .replace("<owner>", ownerName)
                    .replace("<level>", String.valueOf(level))
                    .replace("<max_level>", String.valueOf(maxLevel))
                    .replace("<limit>", String.valueOf(limit))
                    .replace("<total_items>", String.valueOf(totalItems))
                    .replace("<status>", status);
            sb.append(line);
        }
        return MM.deserialize(sb.toString());
    }

    private Villager.Profession resolveProfession() {
        PluginConfig.FarmerSettings cfg = getSettings();
        if (cfg != null && cfg.villagerProfession != null && !cfg.villagerProfession.isBlank()) {
            Villager.Profession prof = Registry.VILLAGER_PROFESSION.get(
                    NamespacedKey.minecraft(cfg.villagerProfession.trim().toLowerCase(Locale.ROOT)));
            if (prof != null) return prof;
        }
        return Villager.Profession.FARMER;
    }

    private Villager.Type resolveVillagerType() {
        PluginConfig.FarmerSettings cfg = getSettings();
        if (cfg != null && cfg.villagerType != null && !cfg.villagerType.isBlank()) {
            Villager.Type type = Registry.VILLAGER_TYPE.get(
                    NamespacedKey.minecraft(cfg.villagerType.trim().toLowerCase(Locale.ROOT)));
            if (type != null) return type;
        }
        return Villager.Type.PLAINS;
    }

    private Location findChunkCenterLocation(World world, ChunkPosition chunk) {
        int cx = chunk.x() * 16 + 8;
        int cz = chunk.z() * 16 + 8;
        int y = world.getHighestBlockYAt(cx, cz) + 1;
        y = Math.max(world.getMinHeight() + 1, Math.min(world.getMaxHeight() - 2, y));
        return new Location(world, cx + 0.5, y, cz + 0.5);
    }

    public static int computeInventorySpace(Player player, Material material) {
        int maxStack = Math.max(1, material.getMaxStackSize());
        int space = 0;
        for (ItemStack slot : player.getInventory().getStorageContents()) {
            if (slot == null || slot.getType().isAir()) {
                space += maxStack;
            } else if (slot.getType() == material && !slot.hasItemMeta() && slot.getAmount() < maxStack) {
                space += (maxStack - slot.getAmount());
            }
        }
        return space;
    }

    public static String formatMaterialName(Material material) {
        if (material == null) return "Unknown";
        String[] parts = material.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
        }
        return sb.toString();
    }
}
