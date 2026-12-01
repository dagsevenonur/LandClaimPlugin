package org.ayosynk.landClaimPlugin.commands;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.gui.FarmerGUI;
import org.ayosynk.landClaimPlugin.gui.FarmerPurchaseGUI;
import org.ayosynk.landClaimPlugin.gui.GuiHelper;
import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.managers.ConfigManager;
import org.ayosynk.landClaimPlugin.managers.FarmerManager;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.entity.Player;
import org.incendo.cloud.Command;
import org.incendo.cloud.paper.PaperCommandManager;
import org.incendo.cloud.paper.util.sender.PlayerSource;
import org.incendo.cloud.paper.util.sender.Source;

import java.util.List;

/**
 * Handles {@code /claim farmer} (alias {@code /claim ciftci}) and top-level
 * {@code /ciftci} / {@code /farmer} commands.
 */
public class FarmerCommand implements LandClaimCommand {

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final ConfigManager configManager;

    public FarmerCommand(LandClaimPlugin plugin, ClaimManager claimManager, ConfigManager configManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
        this.configManager = configManager;
    }

    @Override
    public void register(PaperCommandManager<Source> manager, Command.Builder<PlayerSource> claimBuilder) {
        registerSubtree(manager, claimBuilder.literal("farmer", "ciftci"));

        Command.Builder<PlayerSource> standalone = manager.commandBuilder("ciftci", "farmer")
                .senderType(PlayerSource.class);
        registerSubtree(manager, standalone);
    }

    private void registerSubtree(PaperCommandManager<Source> manager, Command.Builder<PlayerSource> root) {
        // /claim farmer | /ciftci -> Open Farmer GUI (or Purchase GUI if not unlocked)
        manager.command(root.handler(ctx -> {
            Player player = ctx.sender().source();
            FoliaScheduler.runForPlayer(plugin, player, () -> handleOpen(player));
        }));

        // /claim farmer buy | /ciftci buy
        manager.command(root.literal("buy", "al", "satinal").handler(ctx -> {
            Player player = ctx.sender().source();
            FoliaScheduler.runForPlayer(plugin, player, () -> handleBuy(player));
        }));

        // /claim farmer move | /ciftci move
        manager.command(root.literal("move", "tasi", "relocate").handler(ctx -> {
            Player player = ctx.sender().source();
            FoliaScheduler.runForPlayer(plugin, player, () -> handleMove(player));
        }));

        // /claim farmer toggle | /ciftci toggle
        manager.command(root.literal("toggle", "durum", "ackapat").handler(ctx -> {
            Player player = ctx.sender().source();
            FoliaScheduler.runForPlayer(plugin, player, () -> handleToggle(player));
        }));

        // /claim farmer upgrade | /ciftci upgrade
        manager.command(root.literal("upgrade", "yukselt").handler(ctx -> {
            Player player = ctx.sender().source();
            FoliaScheduler.runForPlayer(plugin, player, () -> handleUpgrade(player));
        }));
    }

    private boolean checkBaseAccess(Player player) {
        FarmerManager fm = plugin.getFarmerManager();
        if (fm == null || !fm.isEnabled()) {
            player.sendMessage(configManager.getMessage("farmer-disabled-server"));
            return false;
        }
        return GuiHelper.checkPermission(player, "landclaim.farmer", plugin);
    }

    /**
     * Resolves the target claim profile: prefers the claim the player is currently standing in
     * (if they have access), otherwise falls back to their active owned or member profile.
     */
    private ClaimProfile resolveTargetProfile(Player player) {
        FarmerManager fm = plugin.getFarmerManager();
        ClaimProfile standing = claimManager.getProfileAt(new ChunkPosition(player.getLocation()));
        if (standing != null && fm.canUseFarmer(standing, player)) {
            return standing;
        }

        ClaimProfile active = claimManager.getActiveProfile(player);
        if (active != null) {
            return active;
        }

        List<ClaimProfile> memberProfiles = claimManager.getMemberProfiles(player.getUniqueId());
        for (ClaimProfile mp : memberProfiles) {
            if (fm.canUseFarmer(mp, player)) {
                return mp;
            }
        }
        return null;
    }

    private void handleOpen(Player player) {
        if (!checkBaseAccess(player)) return;
        ClaimProfile profile = resolveTargetProfile(player);
        if (profile == null) {
            player.sendMessage(configManager.getMessage("no-profile"));
            return;
        }
        FarmerManager fm = plugin.getFarmerManager();
        if (!fm.hasFarmer(profile.getProfileId())) {
            FarmerPurchaseGUI.open(player, profile, plugin);
        } else {
            FarmerGUI.open(player, profile, plugin);
        }
    }

    private void handleBuy(Player player) {
        if (!checkBaseAccess(player)) return;
        ClaimProfile profile = resolveTargetProfile(player);
        if (profile == null) {
            player.sendMessage(configManager.getMessage("no-profile"));
            return;
        }
        plugin.getFarmerManager().purchaseFarmer(player, profile, player.getLocation());
    }

    private void handleMove(Player player) {
        if (!checkBaseAccess(player)) return;
        ClaimProfile profile = resolveTargetProfile(player);
        if (profile == null) {
            player.sendMessage(configManager.getMessage("no-profile"));
            return;
        }
        plugin.getFarmerManager().relocateFarmer(player, profile, player.getLocation());
    }

    private void handleToggle(Player player) {
        if (!checkBaseAccess(player)) return;
        ClaimProfile profile = resolveTargetProfile(player);
        if (profile == null) {
            player.sendMessage(configManager.getMessage("no-profile"));
            return;
        }
        plugin.getFarmerManager().toggleFarmer(player, profile);
    }

    private void handleUpgrade(Player player) {
        if (!checkBaseAccess(player)) return;
        ClaimProfile profile = resolveTargetProfile(player);
        if (profile == null) {
            player.sendMessage(configManager.getMessage("no-profile"));
            return;
        }
        plugin.getFarmerManager().upgradeFarmer(player, profile);
    }
}
