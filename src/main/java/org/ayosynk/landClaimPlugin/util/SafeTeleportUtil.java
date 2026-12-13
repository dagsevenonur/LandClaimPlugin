package org.ayosynk.landClaimPlugin.util;

import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * Finds safe standing locations inside a target chunk while preventing
 * Nether bedrock-roof teleports (Y >= 126), lava/fire/cactus drops, and void spawns.
 */
public final class SafeTeleportUtil {

    private static final int[][] SAMPLE_OFFSETS = {
            {8, 8}, {4, 4}, {12, 12}, {4, 12}, {12, 4},
            {8, 2}, {8, 14}, {2, 8}, {14, 8}
    };

    private SafeTeleportUtil() {}

    /**
     * Searches the given chunk for a safe teleport destination.
     * Must be invoked on the owning region/main thread.
     *
     * @return a centered {@link Location} safe to stand on, or {@code null} if none exists
     */
    public static Location findSafeLocationInChunk(World world, ChunkPosition chunk) {
        if (world == null || chunk == null) return null;

        int baseX = chunk.x() << 4;
        int baseZ = chunk.z() << 4;
        boolean isNether = world.getEnvironment() == World.Environment.NETHER;

        for (int[] offset : SAMPLE_OFFSETS) {
            int x = baseX + offset[0];
            int z = baseZ + offset[1];
            Location found = isNether
                    ? scanNetherColumn(world, x, z)
                    : scanNormalColumn(world, x, z);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Location scanNormalColumn(World world, int x, int z) {
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 2;
        int highestY = world.getHighestBlockYAt(x, z);

        if (highestY >= minY && highestY < maxY) {
            Location atTop = validateSpot(world, x, highestY, z);
            if (atTop != null) {
                return atTop;
            }
        }

        // Fallback downward scan (e.g. roofed/cave areas or lava surface)
        int startY = Math.min(maxY - 1, Math.max(highestY - 1, minY + 1));
        for (int y = startY; y >= minY; y--) {
            Location spot = validateSpot(world, x, y, z);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    private static Location scanNetherColumn(World world, int x, int z) {
        // Stay strictly below the Nether bedrock ceiling (Y=127)
        int maxScanY = Math.min(124, world.getMaxHeight() - 3);
        int minScanY = Math.max(world.getMinHeight() + 1, 5);

        for (int y = maxScanY; y >= minScanY; y--) {
            Location spot = validateSpot(world, x, y, z);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    private static Location validateSpot(World world, int x, int groundY, int z) {
        Block ground = world.getBlockAt(x, groundY, z);
        if (!isSafeGround(ground.getType())) {
            return null;
        }
        Block feet = world.getBlockAt(x, groundY + 1, z);
        Block head = world.getBlockAt(x, groundY + 2, z);
        if (!isSafeAirSpace(feet) || !isSafeAirSpace(head)) {
            return null;
        }
        return new Location(world, x + 0.5, groundY + 1.0, z + 0.5);
    }

    private static boolean isSafeGround(Material type) {
        if (type == null || !type.isSolid()) {
            return false;
        }
        return switch (type) {
            case LAVA, MAGMA_BLOCK, FIRE, SOUL_FIRE, CACTUS,
                 SWEET_BERRY_BUSH, POWDER_SNOW, CAMPFIRE, SOUL_CAMPFIRE,
                 WITHER_ROSE, POINTED_DRIPSTONE -> false;
            default -> true;
        };
    }

    private static boolean isSafeAirSpace(Block block) {
        Material type = block.getType();
        if (type.isAir()) return true;
        if (type == Material.LAVA || type == Material.FIRE || type == Material.SOUL_FIRE
                || type == Material.SWEET_BERRY_BUSH || type == Material.WITHER_ROSE
                || type == Material.POWDER_SNOW || type == Material.COBWEB) {
            return false;
        }
        return block.isPassable() && !type.isSolid();
    }
}
