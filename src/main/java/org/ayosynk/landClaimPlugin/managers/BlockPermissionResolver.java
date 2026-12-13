package org.ayosynk.landClaimPlugin.managers;

import org.ayosynk.landClaimPlugin.models.BlockPermission;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.inventory.InventoryHolder;

/**
 * Resolves a Minecraft Block into a specific BlockPermission for claim
 * protection.
 */
public class BlockPermissionResolver {

    /**
     * Resolves a block interaction into its required permission node.
     * 
     * @return the required BlockPermission, or null if freely interactable.
     */
    public static BlockPermission resolve(Block block) {
        if (block == null)
            return null;
        Material type = block.getType();

        // 1. Specific explicit overrides
        if (type == Material.LECTERN)
            return BlockPermission.LECTERNS;
        if (type == Material.BELL)
            return BlockPermission.BELLS;

        // 2. Fast Material & Tag checks BEFORE touching block.getState()
        if (Tag.DOORS.isTagged(type))
            return BlockPermission.DOORS;
        if (Tag.TRAPDOORS.isTagged(type))
            return BlockPermission.TRAPDOORS;
        if (Tag.FENCE_GATES.isTagged(type))
            return BlockPermission.FENCE_GATES;
        if (Tag.BEDS.isTagged(type) || type == Material.RESPAWN_ANCHOR)
            return BlockPermission.BEDS;

        if (Tag.BUTTONS.isTagged(type)
                || Tag.PRESSURE_PLATES.isTagged(type)
                || type == Material.LEVER
                || type == Material.TRIPWIRE_HOOK
                || type == Material.DAYLIGHT_DETECTOR
                || type == Material.REPEATER
                || type == Material.COMPARATOR
                || type == Material.NOTE_BLOCK) {
            return BlockPermission.REDSTONE;
        }

        // Interactive storage / display blocks
        if (type == Material.JUKEBOX
                || type == Material.CHISELED_BOOKSHELF
                || type == Material.DECORATED_POT
                || type == Material.FLOWER_POT
                || Tag.FLOWER_POTS.isTagged(type)
                || type == Material.BEEHIVE
                || type == Material.BEE_NEST
                || type == Material.CAMPFIRE
                || type == Material.SOUL_CAMPFIRE) {
            return BlockPermission.CONTAINERS;
        }

        // 3. Workstations
        switch (type) {
            case ANVIL:
            case CHIPPED_ANVIL:
            case DAMAGED_ANVIL:
            case GRINDSTONE:
            case SMITHING_TABLE:
            case LOOM:
            case CARTOGRAPHY_TABLE:
            case FLETCHING_TABLE:
            case STONECUTTER:
            case COMPOSTER:
            case CRAFTING_TABLE:
            case ENCHANTING_TABLE:
            case DRAGON_EGG:
            case BEACON:
                return BlockPermission.WORKSTATIONS;
            default:
                break;
        }

        // 4. Containers (Chests, Barrels, Crafters, Hoppers, Shulker Boxes, Furnaces, etc.)
        // Use getState(false) to avoid full NBT snapshot allocation on Paper.
        if (block.getState(false) instanceof InventoryHolder) {
            return BlockPermission.CONTAINERS;
        }

        return null;
    }
}
