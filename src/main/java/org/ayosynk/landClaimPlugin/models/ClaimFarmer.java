package org.ayosynk.landClaimPlugin.models;

import org.bukkit.Material;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/**
 * Represents a Claim's Farmer (Çiftçi) — stores its level, enabled state,
 * NPC location inside the claim, and per-material item storage.
 */
public class ClaimFarmer {

    private final UUID profileId;
    private boolean enabled;
    private int level;

    private String world;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;

    private final Map<Material, Long> storage = new EnumMap<>(Material.class);

    public ClaimFarmer(UUID profileId) {
        this.profileId = profileId;
        this.enabled = true;
        this.level = 1;
    }

    public ClaimFarmer(UUID profileId, boolean enabled, int level,
            String world, double x, double y, double z, float yaw, float pitch) {
        this.profileId = profileId;
        this.enabled = enabled;
        this.level = Math.max(1, level);
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public UUID getProfileId() {
        return profileId;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getLevel() {
        return level;
    }

    public void setLevel(int level) {
        this.level = Math.max(1, level);
    }

    public boolean hasLocation() {
        return world != null && !world.isEmpty();
    }

    public String getWorld() {
        return world;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    public float getYaw() {
        return yaw;
    }

    public float getPitch() {
        return pitch;
    }

    public void setLocation(String world, double x, double y, double z, float yaw, float pitch) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public void clearLocation() {
        this.world = null;
        this.x = 0;
        this.y = 0;
        this.z = 0;
        this.yaw = 0;
        this.pitch = 0;
    }

    // --- Thread-safe storage operations ---

    public synchronized long getStoredAmount(Material material) {
        if (material == null) return 0L;
        return storage.getOrDefault(material, 0L);
    }

    public synchronized void setStoredAmount(Material material, long amount) {
        if (material == null) return;
        if (amount <= 0L) {
            storage.remove(material);
        } else {
            storage.put(material, amount);
        }
    }

    /**
     * Attempts to add {@code amount} of {@code material} up to {@code perItemLimit}.
     *
     * @return the actual number of items added (0 if already full)
     */
    public synchronized int addItem(Material material, int amount, long perItemLimit) {
        if (material == null || amount <= 0 || perItemLimit <= 0) return 0;
        long current = storage.getOrDefault(material, 0L);
        long space = perItemLimit - current;
        if (space <= 0L) return 0;
        int toAdd = (int) Math.min(amount, space);
        storage.put(material, current + toAdd);
        return toAdd;
    }

    /**
     * Attempts to remove up to {@code requested} items of {@code material}.
     *
     * @return the actual number of items removed (0 if none stored)
     */
    public synchronized int removeItem(Material material, int requested) {
        if (material == null || requested <= 0) return 0;
        long current = storage.getOrDefault(material, 0L);
        if (current <= 0L) return 0;
        int toRemove = (int) Math.min(requested, current);
        long remaining = current - toRemove;
        if (remaining <= 0L) {
            storage.remove(material);
        } else {
            storage.put(material, remaining);
        }
        return toRemove;
    }

    public synchronized Map<Material, Long> getStorageSnapshot() {
        if (storage.isEmpty()) return Collections.emptyMap();
        return new EnumMap<>(storage);
    }

    public synchronized long getTotalStoredItems() {
        long total = 0L;
        for (Long v : storage.values()) {
            if (v != null && v > 0L) {
                total += v;
            }
        }
        return total;
    }

    public synchronized int getDistinctItemCount() {
        int count = 0;
        for (Long v : storage.values()) {
            if (v != null && v > 0L) {
                count++;
            }
        }
        return count;
    }

    public synchronized void clearStorage() {
        storage.clear();
    }
}
