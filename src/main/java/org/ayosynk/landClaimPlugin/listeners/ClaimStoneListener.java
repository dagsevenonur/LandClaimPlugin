package org.ayosynk.landClaimPlugin.listeners;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.gui.GuiHelper;
import org.ayosynk.landClaimPlugin.gui.MainMenuGUI;
import org.ayosynk.landClaimPlugin.managers.ClaimStoneManager;
import org.ayosynk.landClaimPlugin.managers.ConfigManager;
import org.ayosynk.landClaimPlugin.managers.PermissionResolver;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Handles right-click interaction on Claim Stones (opening the claim menu),
 * protects Claim Stone blocks from destruction/pistons, and restores holograms on chunk load.
 */
public class ClaimStoneListener implements Listener {

    private final LandClaimPlugin plugin;
    private final ClaimStoneManager claimStoneManager;
    private final ConfigManager configManager;

    public ClaimStoneListener(LandClaimPlugin plugin, ClaimStoneManager claimStoneManager, ConfigManager configManager) {
        this.plugin = plugin;
        this.claimStoneManager = claimStoneManager;
        this.configManager = configManager;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;

        Block clicked = event.getClickedBlock();
        if (clicked == null) return;

        ClaimProfile profile = claimStoneManager.getProfileByStone(clicked);
        if (profile == null) return;

        event.setCancelled(true);
        Player player = event.getPlayer();

        if (!GuiHelper.checkPermission(player, "landclaim.menu", plugin)) {
            return;
        }

        boolean canOpen = profile.canManage(player)
                || PermissionResolver.hasPermission(profile, player.getUniqueId(), "ADMIN_MENU");

        if (!canOpen) {
            player.sendMessage(configManager.getMessage("access-denied"));
            return;
        }

        FoliaScheduler.runForPlayer(plugin, player, () -> MainMenuGUI.open(player, profile, plugin));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (claimStoneManager.isClaimStone(event.getBlock())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(configManager.getMessage("claim-stone-cannot-break"));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(claimStoneManager::isClaimStone);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(claimStoneManager::isClaimStone);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block block : event.getBlocks()) {
            if (claimStoneManager.isClaimStone(block)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block block : event.getBlocks()) {
            if (claimStoneManager.isClaimStone(block)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        claimStoneManager.onChunkLoad(event.getChunk());
    }
}
