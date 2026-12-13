package org.ayosynk.landClaimPlugin.managers;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.config.PluginConfig;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages physical Claim Stones and their above-block TextDisplay holograms.
 * All world/entity mutations are dispatched via {@link FoliaScheduler#runAtLocation}.
 */
public class ClaimStoneManager {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    public record BlockKey(String world, int x, int y, int z) {
        public static BlockKey of(Block block) {
            return new BlockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        }

        public static BlockKey of(Location loc) {
            return new BlockKey(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        }
    }

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final ConfigManager configManager;
    private final NamespacedKey hologramKey;

    private final Map<BlockKey, ClaimProfile> stoneLocationMap = new ConcurrentHashMap<>();
    private final Map<ChunkPosition, ClaimProfile> stoneChunkMap = new ConcurrentHashMap<>();
    private final Map<UUID, TextDisplay> activeHolograms = new ConcurrentHashMap<>();

    public ClaimStoneManager(LandClaimPlugin plugin, ClaimManager claimManager, ConfigManager configManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
        this.configManager = configManager;
        this.hologramKey = new NamespacedKey(plugin, "claim_stone_profile");
    }

    public boolean isEnabled() {
        PluginConfig cfg = configManager.getPluginConfig();
        return cfg != null && cfg.claimStone != null && cfg.claimStone.enabled;
    }

    public void rebuildIndex() {
        stoneLocationMap.clear();
        stoneChunkMap.clear();
        if (!isEnabled()) return;

        for (ClaimProfile profile : claimManager.getAllProfiles()) {
            if (profile.hasClaimStone() && !profile.getOwnedChunks().isEmpty()) {
                BlockKey key = new BlockKey(
                        profile.getClaimStoneWorld(),
                        profile.getClaimStoneX(),
                        profile.getClaimStoneY(),
                        profile.getClaimStoneZ());
                stoneLocationMap.put(key, profile);
                stoneChunkMap.put(new ChunkPosition(key.world(), key.x() >> 4, key.z() >> 4), profile);

                Location loc = getStoneLocation(profile);
                if (loc != null && loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                    FoliaScheduler.runAtLocation(plugin, loc, () -> spawnOrUpdateAtLocation(profile, loc));
                }
            }
        }
    }

    public boolean isClaimStone(Block block) {
        return block != null && stoneLocationMap.containsKey(BlockKey.of(block));
    }

    public ClaimProfile getProfileByStone(Block block) {
        if (block == null) return null;
        return stoneLocationMap.get(BlockKey.of(block));
    }

    public Location getStoneLocation(ClaimProfile profile) {
        if (profile == null || !profile.hasClaimStone()) return null;
        World world = Bukkit.getWorld(profile.getClaimStoneWorld());
        if (world == null) return null;
        return new Location(world, profile.getClaimStoneX(), profile.getClaimStoneY(), profile.getClaimStoneZ());
    }

    public Material getStoneMaterial(ClaimProfile profile) {
        String matName = profile != null ? profile.getClaimStoneMaterial() : null;
        if (matName == null || matName.isEmpty()) {
            matName = configManager.getPluginConfig().claimStone.defaultMaterial;
        }
        Material mat = Material.matchMaterial(matName);
        if (mat == null || !mat.isBlock()) {
            mat = Material.matchMaterial(configManager.getPluginConfig().claimStone.defaultMaterial);
        }
        return (mat != null && mat.isBlock()) ? mat : Material.LODESTONE;
    }

    /**
     * Ensures a claim profile has a Claim Stone placed inside its territory.
     * If the profile already has one, updates its hologram instead.
     */
    public void ensureClaimStone(ClaimProfile profile, Player player, ChunkPosition claimedChunk) {
        if (!isEnabled() || profile == null || claimedChunk == null) return;

        if (profile.hasClaimStone()) {
            updateHologram(profile);
            return;
        }

        World world = Bukkit.getWorld(claimedChunk.world());
        if (world == null) return;

        Location targetLoc = findSafeStoneLocation(player, world, claimedChunk);
        if (targetLoc == null) return;

        String defaultMat = configManager.getPluginConfig().claimStone.defaultMaterial;
        Material resolved = Material.matchMaterial(defaultMat);
        if (resolved == null || !resolved.isBlock()) {
            resolved = Material.LODESTONE;
        }

        profile.setClaimStoneMaterial(resolved.name());
        profile.setClaimStoneLocation(
                targetLoc.getWorld().getName(),
                targetLoc.getBlockX(),
                targetLoc.getBlockY(),
                targetLoc.getBlockZ());

        stoneLocationMap.put(BlockKey.of(targetLoc), profile);
        stoneChunkMap.put(new ChunkPosition(targetLoc), profile);
        claimManager.saveAndSync(profile);

        final Material finalMat = resolved;
        FoliaScheduler.runAtLocation(plugin, targetLoc, () -> {
            targetLoc.getBlock().setType(finalMat, false);
            spawnOrUpdateAtLocation(profile, targetLoc);
        });

        if (player != null && player.isOnline()) {
            player.sendMessage(configManager.getMessage("claim-stone-created",
                    "<x>", String.valueOf(targetLoc.getBlockX()),
                    "<y>", String.valueOf(targetLoc.getBlockY()),
                    "<z>", String.valueOf(targetLoc.getBlockZ())));
        }
    }

    /**
     * Relocates an existing Claim Stone (or creates one if missing) to {@code newLoc}.
     */
    public void relocateClaimStone(ClaimProfile profile, Location newLoc) {
        if (!isEnabled() || profile == null || newLoc == null || newLoc.getWorld() == null) return;

        Location oldLoc = getStoneLocation(profile);
        if (oldLoc != null) {
            stoneLocationMap.remove(BlockKey.of(oldLoc));
            stoneChunkMap.remove(new ChunkPosition(oldLoc), profile);
            final UUID profileId = profile.getProfileId();
            FoliaScheduler.runAtLocation(plugin, oldLoc, () -> {
                removeHologramAt(profileId, oldLoc);
                if (oldLoc.getBlock().getType() != Material.AIR) {
                    oldLoc.getBlock().setType(Material.AIR, false);
                }
            });
        }

        Location blockLoc = newLoc.getBlock().getLocation();
        profile.setClaimStoneLocation(
                blockLoc.getWorld().getName(),
                blockLoc.getBlockX(),
                blockLoc.getBlockY(),
                blockLoc.getBlockZ());
        stoneLocationMap.put(BlockKey.of(blockLoc), profile);
        stoneChunkMap.put(new ChunkPosition(blockLoc), profile);
        claimManager.saveAndSync(profile);

        Material mat = getStoneMaterial(profile);
        FoliaScheduler.runAtLocation(plugin, blockLoc, () -> {
            blockLoc.getBlock().setType(mat, false);
            spawnOrUpdateAtLocation(profile, blockLoc);
        });
    }

    /**
     * Changes the block material of the Claim Stone and persists the profile.
     */
    public void changeMaterial(ClaimProfile profile, Material newMaterial) {
        if (profile == null || newMaterial == null || !newMaterial.isBlock()) return;

        profile.setClaimStoneMaterial(newMaterial.name());
        claimManager.saveAndSync(profile);

        Location loc = getStoneLocation(profile);
        if (loc != null && isEnabled()) {
            FoliaScheduler.runAtLocation(plugin, loc, () -> {
                loc.getBlock().setType(newMaterial, false);
                spawnOrUpdateAtLocation(profile, loc);
            });
        }
    }

    /**
     * Removes the Claim Stone block and hologram for a profile (e.g. when abandoned/deleted).
     */
    public void removeClaimStone(ClaimProfile profile) {
        if (profile == null || !profile.hasClaimStone()) return;

        Location oldLoc = getStoneLocation(profile);
        BlockKey key = new BlockKey(
                profile.getClaimStoneWorld(),
                profile.getClaimStoneX(),
                profile.getClaimStoneY(),
                profile.getClaimStoneZ());
        stoneLocationMap.remove(key);
        stoneChunkMap.remove(new ChunkPosition(key.world(), key.x() >> 4, key.z() >> 4), profile);
        profile.clearClaimStoneLocation();

        final UUID profileId = profile.getProfileId();
        if (oldLoc != null) {
            FoliaScheduler.runAtLocation(plugin, oldLoc, () -> {
                removeHologramAt(profileId, oldLoc);
                oldLoc.getBlock().setType(Material.AIR, false);
            });
        } else {
            TextDisplay display = activeHolograms.remove(profileId);
            if (display != null && !display.isDead()) {
                display.remove();
            }
        }
    }

    /**
     * Handles unclaiming of a chunk: if the Claim Stone was in that chunk, either
     * relocates it to a remaining owned chunk or removes it if none remain.
     */
    public void handleChunkUnclaimed(ClaimProfile profile, ChunkPosition unclaimedChunk) {
        if (profile == null || !profile.hasClaimStone() || unclaimedChunk == null) return;

        ChunkPosition stoneChunk = new ChunkPosition(
                profile.getClaimStoneWorld(),
                profile.getClaimStoneX() >> 4,
                profile.getClaimStoneZ() >> 4);

        if (!stoneChunk.equals(unclaimedChunk)) {
            updateHologram(profile);
            return;
        }

        if (profile.getOwnedChunks().isEmpty()) {
            removeClaimStone(profile);
            claimManager.saveAndSync(profile);
            return;
        }

        ChunkPosition nextChunk = profile.getOwnedChunks().iterator().next();
        World world = Bukkit.getWorld(nextChunk.world());
        if (world == null) {
            removeClaimStone(profile);
            claimManager.saveAndSync(profile);
            return;
        }

        Location fallbackLoc = findChunkCenterLocation(world, nextChunk);
        relocateClaimStone(profile, fallbackLoc);
    }

    /**
     * Updates the hologram text above the profile's Claim Stone, if loaded.
     */
    public void updateHologram(ClaimProfile profile) {
        if (!isEnabled() || profile == null || !profile.hasClaimStone()) return;

        Location loc = getStoneLocation(profile);
        if (loc == null) return;
        if (!loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;

        FoliaScheduler.runAtLocation(plugin, loc, () -> spawnOrUpdateAtLocation(profile, loc));
    }

    /**
     * Called when a chunk loads to ensure any Claim Stone inside it has its block and hologram.
     */
    public void onChunkLoad(Chunk chunk) {
        if (!isEnabled() || chunk == null) return;

        ChunkPosition chunkPos = new ChunkPosition(chunk);
        ClaimProfile profile = stoneChunkMap.get(chunkPos);
        if (profile == null) {
            // Fallback O(1) lookup via spatial claim index in case index wasn't built yet
            ClaimProfile atChunk = claimManager.getProfileAt(chunkPos);
            if (atChunk != null && atChunk.hasClaimStone()
                    && chunkPos.world().equals(atChunk.getClaimStoneWorld())
                    && (atChunk.getClaimStoneX() >> 4) == chunkPos.x()
                    && (atChunk.getClaimStoneZ() >> 4) == chunkPos.z()) {
                profile = atChunk;
                stoneChunkMap.put(chunkPos, profile);
            } else {
                return;
            }
        }

        if (!profile.hasClaimStone()) return;
        Location loc = new Location(chunk.getWorld(),
                profile.getClaimStoneX(), profile.getClaimStoneY(), profile.getClaimStoneZ());
        Material mat = getStoneMaterial(profile);
        if (loc.getBlock().getType() != mat) {
            loc.getBlock().setType(mat, false);
        }
        spawnOrUpdateAtLocation(profile, loc);
    }

    public void cleanupAllDisplays() {
        for (TextDisplay display : activeHolograms.values()) {
            try {
                if (display != null && !display.isDead()) {
                    display.remove();
                }
            } catch (Exception ignored) {
                // Best-effort during shutdown (holograms are non-persistent)
            }
        }
        activeHolograms.clear();
    }

    // --- Internal helpers ---

    private void spawnOrUpdateAtLocation(ClaimProfile profile, Location blockLoc) {
        if (blockLoc.getWorld() == null) return;

        double height = configManager.getPluginConfig().claimStone.hologramHeight;
        Location holoLoc = blockLoc.clone().add(0.5, height, 0.5);
        Component text = buildHologramText(profile);

        TextDisplay existing = activeHolograms.get(profile.getProfileId());
        if (existing != null && existing.isValid() && !existing.isDead()) {
            existing.text(text);
            if (!existing.getLocation().getWorld().equals(holoLoc.getWorld())
                    || existing.getLocation().distanceSquared(holoLoc) > 0.01) {
                existing.teleportAsync(holoLoc);
            }
            return;
        }

        // Remove any orphaned TextDisplay entities with our PDC tag near this stone
        removeOrphanedDisplays(profile.getProfileId(), holoLoc);

        TextDisplay spawned = blockLoc.getWorld().spawn(holoLoc, TextDisplay.class, display -> {
            display.text(text);
            display.setBillboard(Display.Billboard.CENTER);
            display.setShadowed(true);
            display.setSeeThrough(false);
            display.setDefaultBackground(false);
            display.setPersistent(false);
            display.getPersistentDataContainer().set(
                    hologramKey,
                    PersistentDataType.STRING,
                    profile.getProfileId().toString());
        });
        activeHolograms.put(profile.getProfileId(), spawned);
    }

    private void removeHologramAt(UUID profileId, Location blockLoc) {
        TextDisplay tracked = activeHolograms.remove(profileId);
        if (tracked != null && !tracked.isDead()) {
            tracked.remove();
        }
        if (blockLoc != null && blockLoc.getWorld() != null) {
            double height = configManager.getPluginConfig().claimStone.hologramHeight;
            removeOrphanedDisplays(profileId, blockLoc.clone().add(0.5, height, 0.5));
        }
    }

    private void removeOrphanedDisplays(UUID profileId, Location holoLoc) {
        if (holoLoc.getWorld() == null) return;
        String expectedId = profileId.toString();
        Collection<Entity> nearby = holoLoc.getWorld().getNearbyEntities(holoLoc, 2.0, 3.0, 2.0);
        for (Entity entity : nearby) {
            if (entity instanceof TextDisplay td) {
                String tag = td.getPersistentDataContainer().get(hologramKey, PersistentDataType.STRING);
                if (expectedId.equals(tag)) {
                    td.remove();
                }
            }
        }
    }

    private Component buildHologramText(ClaimProfile profile) {
        List<String> lines = configManager.getPluginConfig().claimStone.hologramLines;
        String claimName = profile.getColoredName() != null ? profile.getColoredName() : profile.getName();
        String ownerName = profile.getDisplayOwnerName() != null ? profile.getDisplayOwnerName() : "Unknown";
        int chunks = profile.getOwnedChunks().size();
        int maxChunks = claimManager.getClaimLimit(profile.getOwnerId());
        String maxChunksStr = maxChunks == Integer.MAX_VALUE ? "∞" : String.valueOf(maxChunks);
        int members = profile.getMemberRoles().size();
        String pvpStatus = profile.isPvpEnabled() ? "<red>Enabled" : "<green>Disabled";

        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) joined.append("\n");
            String line = lines.get(i)
                    .replace("<claim_name>", claimName)
                    .replace("<owner>", ownerName)
                    .replace("<chunks>", String.valueOf(chunks))
                    .replace("<max_chunks>", maxChunksStr)
                    .replace("<members>", String.valueOf(members))
                    .replace("<pvp_status>", pvpStatus);
            joined.append(line);
        }
        return MM.deserialize(joined.toString());
    }

    private Location findSafeStoneLocation(Player player, World world, ChunkPosition chunk) {
        if (player != null && player.isOnline() && player.getWorld().equals(world)) {
            Location pLoc = player.getLocation();
            if (new ChunkPosition(pLoc).equals(chunk)) {
                // 1. Try 2 blocks in front of the player, then 1 block in front
                Vector dir = pLoc.getDirection().setY(0);
                if (dir.lengthSquared() > 0.001) {
                    dir.normalize();
                    for (int dist : new int[]{2, 1}) {
                        Location candidate = pLoc.clone().add(dir.clone().multiply(dist));
                        if (new ChunkPosition(candidate).equals(chunk)) {
                            Location safe = findVerticalSafeSpot(candidate);
                            if (safe != null) return safe;
                        }
                    }
                }

                // 2. Try 3x3 around the player inside the same chunk
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dz == 0) continue;
                        Location candidate = pLoc.clone().add(dx, 0, dz);
                        if (new ChunkPosition(candidate).equals(chunk)) {
                            Location safe = findVerticalSafeSpot(candidate);
                            if (safe != null) return safe;
                        }
                    }
                }

                // 3. Fallback to player's current block if replaceable
                Block playerBlock = pLoc.getBlock();
                if (playerBlock.isReplaceable() || playerBlock.getType().isAir()) {
                    return playerBlock.getLocation();
                }
            }
        }
        return findChunkCenterLocation(world, chunk);
    }

    private Location findVerticalSafeSpot(Location base) {
        World world = base.getWorld();
        if (world == null) return null;
        int bx = base.getBlockX();
        int by = base.getBlockY();
        int bz = base.getBlockZ();

        for (int dy : new int[]{0, 1, -1}) {
            int y = by + dy;
            if (y <= world.getMinHeight() || y >= world.getMaxHeight() - 2) continue;
            Block target = world.getBlockAt(bx, y, bz);
            Block below = world.getBlockAt(bx, y - 1, bz);
            Block above = world.getBlockAt(bx, y + 1, bz);
            if ((target.isReplaceable() || target.getType().isAir())
                    && below.getType().isSolid()
                    && (above.isReplaceable() || above.getType().isAir())) {
                return target.getLocation();
            }
        }
        return null;
    }

    private Location findChunkCenterLocation(World world, ChunkPosition chunk) {
        int cx = chunk.x() * 16 + 8;
        int cz = chunk.z() * 16 + 8;
        int y = world.getHighestBlockYAt(cx, cz) + 1;
        y = Math.max(world.getMinHeight() + 1, Math.min(world.getMaxHeight() - 2, y));
        return new Location(world, cx, y, cz);
    }
}
