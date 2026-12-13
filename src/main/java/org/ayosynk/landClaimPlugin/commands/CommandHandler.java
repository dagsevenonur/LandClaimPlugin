package org.ayosynk.landClaimPlugin.commands;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.exceptions.CombatBlockedException;
import org.ayosynk.landClaimPlugin.gui.*;
import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.managers.ConfigManager;

import org.ayosynk.landClaimPlugin.managers.VisualizationManager;
import org.ayosynk.landClaimPlugin.managers.WarpManager;
import org.bukkit.entity.Player;
import org.incendo.cloud.Command;
import org.incendo.cloud.execution.ExecutionCoordinator;
import org.incendo.cloud.paper.PaperCommandManager;
import org.incendo.cloud.paper.util.sender.PaperSimpleSenderMapper;
import org.incendo.cloud.paper.util.sender.PlayerSource;
import org.incendo.cloud.paper.util.sender.Source;
import org.incendo.cloud.exception.handling.ExceptionContext;

import java.util.List;
import java.util.UUID;

/**
 * Central command registry and coordinator.
 *
 * <p>Uses {@link ExecutionCoordinator#simpleCoordinator()} on both Paper and Folia so
 * command handlers always execute on the calling server/region thread, which is required
 * for synchronous Bukkit events, world/chunk access, and inventory APIs. Blocking database
 * and network work is offloaded explicitly to async executors inside the DAOs and managers.</p>
 *
 * Each command group is a separate {@link LandClaimCommand} implementation registered
 * modularly.
 */
public class CommandHandler {

    private final ClaimCommand claimCommand;

    public CommandHandler(LandClaimPlugin plugin, ClaimManager claimManager,
            ConfigManager configManager,
            VisualizationManager visualizationManager, WarpManager warpManager) {

        ExecutionCoordinator<Source> coordinator = ExecutionCoordinator.simpleCoordinator();

        PaperCommandManager<Source> commandManager;
        try {
            commandManager = PaperCommandManager.builder(PaperSimpleSenderMapper.simpleSenderMapper())
                    .executionCoordinator(coordinator)
                    .buildOnEnable(plugin);
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to initialize Cloud Command Manager: " + e.getMessage());
            claimCommand = null;
            throw new RuntimeException("Failed to initialize Cloud Command Manager", e);
        }

        // Combat preprocessor — shared across all commands
        commandManager.registerCommandPreProcessor(ctx -> {
            if (ctx.commandContext().sender() instanceof PlayerSource source) {
                Player player = source.source();
                if (plugin.getCombatManager().isInCombat(player)) {
                    throw new CombatBlockedException();
                }
            }
        });

        // Combat exception handler
        commandManager.exceptionController().registerHandler(CombatBlockedException.class,
                (ExceptionContext<Source, CombatBlockedException> ctx) -> {
                    if (ctx.context().sender() instanceof PlayerSource source) {
                        Player player = source.source();
                        player.sendMessage(configManager.getMessage("in-combat"));
                    }
                });

        // Root builder for /claim, /c, /landclaim supporting any Source (Player + Console)
        Command.Builder<Source> claimRoot = commandManager.commandBuilder("claim", "c", "landclaim");

        // Player-specific builder for gameplay subcommands
        Command.Builder<PlayerSource> playerClaimBuilder = claimRoot.senderType(PlayerSource.class);

        // Instantiate modular command groups
        claimCommand = new ClaimCommand(plugin, claimManager, configManager, visualizationManager);

        AdminCommand adminCommand = new AdminCommand(plugin, claimManager, configManager);
        adminCommand.register(commandManager, claimRoot, playerClaimBuilder);

        List<LandClaimCommand> playerCommands = List.of(
                claimCommand,
                new UnclaimCommand(plugin, claimManager, configManager),
                new MemberCommand(plugin, claimManager, configManager),
                new TrustCommand(plugin, claimManager, configManager),
                new AllyCommand(plugin, claimManager, configManager),
                new AbandonCommand(plugin, claimManager, configManager),
                new BanCommand(plugin, claimManager, configManager),
                new UnstuckCommand(plugin, claimManager, configManager),
                new BuyCommand(plugin, claimManager, configManager),
                new SellCommand(plugin, claimManager, configManager),
                new FarmerCommand(plugin, claimManager, configManager));

        for (LandClaimCommand cmd : playerCommands) {
            cmd.register(commandManager, playerClaimBuilder);
        }
    }

    // --- Delegates to ClaimCommand for auto-claim state ---

    public boolean isAutoClaimEnabled(UUID playerId) {
        return claimCommand.isAutoClaimEnabled(playerId);
    }

    public boolean isAutoUnclaimEnabled(UUID playerId) {
        return claimCommand.isAutoUnclaimEnabled(playerId);
    }

    public void toggleAutoClaim(Player player) {
        claimCommand.toggleAutoClaim(player);
    }

    public void toggleAutoUnclaim(Player player) {
        claimCommand.toggleAutoUnclaim(player);
    }

    public void cleanupPlayer(UUID playerId) {
        claimCommand.cleanupPlayer(playerId);
    }

    /**
     * Lifecycle hook called from LandClaimPlugin.onDisable().
     * No-op because commands run on Cloud's simpleCoordinator() without a separate worker pool.
     */
    public void shutdown() {
    }
}