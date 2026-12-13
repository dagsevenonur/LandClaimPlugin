package org.ayosynk.landClaimPlugin.gui;

import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import net.kyori.adventure.text.Component;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.config.menus.AllyControlPanelConfig;
import org.ayosynk.landClaimPlugin.gui.framework.ClickAction;
import org.ayosynk.landClaimPlugin.gui.framework.CustomGui;
import org.ayosynk.landClaimPlugin.gui.framework.GuiItem;
import org.ayosynk.landClaimPlugin.gui.framework.PaginatedGui;
import org.ayosynk.landClaimPlugin.gui.framework.SlotDefinition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.models.Warp;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AllyControlPanelGUI {

        public static void open(Player player, ClaimProfile profile, LandClaimPlugin plugin,
                        ClaimProfile targetAllyProfile) {
                FoliaScheduler.runAsync(plugin, () -> {
                        AllyControlPanelConfig config = plugin.getConfigManager().getAllyControlPanelConfig();

                        String[] structure = {
                                        "F F F F F F F F F",
                                        "F F P F W F R F F",
                                        "F F F F F F F F F",
                                        "S S S S < S S S S"
                        };

                        Map<Character, SlotDefinition> ingredients = new HashMap<>();
                        ingredients.put('F', GuiHelper.buildSlot(config.frame.material, config.frame.name,
                                        config.frame.lore));
                        ingredients.put('S', GuiHelper.buildSlot(config.spacer.material, config.spacer.name,
                                        config.spacer.lore));
                        ingredients.put('P',
                                        GuiHelper.buildSlot(config.allyPermissions.material,
                                                        config.allyPermissions.name.replace("<name>",
                                                                        targetAllyProfile.getName()),
                                                        config.allyPermissions.lore, (p, e) -> {
                                                                p.closeInventory();
                                                                AllyPremissionsGUI.open(p, profile, plugin,
                                                                                targetAllyProfile);
                                                        }));
                        ingredients.put('W', GuiHelper.buildSlot(config.allyWarps.material, config.allyWarps.name,
                                        config.allyWarps.lore, (p, e) -> {
                                                p.closeInventory();
                                                openAllyWarps(p, profile, plugin, targetAllyProfile);
                                        }));
                        ingredients.put('R', GuiHelper.buildSlot(config.removeAlly.material,
                                        config.removeAlly.name.replace("<name>", targetAllyProfile.getName()),
                                        config.removeAlly.lore, (p, e) -> {
                                                p.closeInventory();
                                                ConfirmationGUI.open(p, "<red>Remove Alliance?", () -> {
                                                        // Confirm
                                                        profile.removeAlly(targetAllyProfile.getProfileId());
                                                        targetAllyProfile.removeAlly(profile.getProfileId());
                                                        plugin.getClaimManager().saveAndSync(profile);
                                                        plugin.getClaimManager().saveAndSync(targetAllyProfile);
                                                        p.sendMessage(plugin.getConfigManager().getMessage(
                                                                        "ally-removed", "<name>",
                                                                        targetAllyProfile.getName()));
                                                        AllyManagementGUI.open(p, profile, plugin);
                                                }, () -> {
                                                        // Cancel
                                                        AllyControlPanelGUI.open(p, profile, plugin, targetAllyProfile);
                                                });
                                        }));
                        ingredients.put('<',
                                        GuiHelper.buildSlot(config.back.material, config.back.name, config.back.lore,
                                                        (p, e) -> {
                                                                p.closeInventory();
                                                                AllyManagementGUI.open(p, profile, plugin);
                                                        }));

                        Component title = GuiHelper.MM
                                        .deserialize(config.title.replace("<name>", targetAllyProfile.getName()));
                        CustomGui gui = new CustomGui(title, 4);
                        gui.fillFromStructure(structure, ingredients);
                        gui.open(player);
                });
        }

        private static void openAllyWarps(Player player, ClaimProfile profile, LandClaimPlugin plugin,
                        ClaimProfile targetAllyProfile) {
                FoliaScheduler.runAsync(plugin, () -> {
                        Map<String, Warp> warps = plugin.getWarpManager().getWarps(targetAllyProfile.getProfileId());
                        boolean mutualAlly = targetAllyProfile.hasAlly(profile.getProfileId());

                        List<GuiItem> content = new ArrayList<>();
                        for (Warp warp : warps.values()) {
                                if (!mutualAlly && !warp.isPublic()) {
                                        continue;
                                }
                                final Warp targetWarp = warp;
                                content.add(new GuiItem() {
                                        @Override
                                        public ItemStack render(Player viewer) {
                                                Location loc = targetWarp.getLocation();
                                                String coords = (loc != null && loc.getWorld() != null)
                                                                ? loc.getWorld().getName() + " (" + loc.getBlockX() + ", "
                                                                                + loc.getBlockY() + ", " + loc.getBlockZ() + ")"
                                                                : "Unknown";
                                                String mat = targetWarp.getIcon() != null ? targetWarp.getIcon().name() : "ENDER_PEARL";
                                                return GuiHelper.buildItemStack(
                                                                mat,
                                                                "<aqua>" + targetWarp.getName(),
                                                                List.of(
                                                                                "<gray>Location: <white>" + coords,
                                                                                "<yellow>Click to teleport"));
                                        }

                                        @Override
                                        public ClickAction clickAction() {
                                                return (p, e) -> {
                                                        p.closeInventory();
                                                        if (plugin.getCombatManager() != null
                                                                        && plugin.getCombatManager().isInCombat(p)
                                                                        && !p.hasPermission("landclaim.admin")) {
                                                                p.sendMessage(plugin.getConfigManager().getMessage("in-combat"));
                                                                return;
                                                        }
                                                        if (targetAllyProfile.isBanned(p.getUniqueId())
                                                                        && !p.hasPermission("landclaim.admin")) {
                                                                p.sendMessage(plugin.getConfigManager().getMessage("banned-from-claim",
                                                                                "<owner>", targetAllyProfile.getDisplayOwnerName()));
                                                                return;
                                                        }
                                                        Location loc = targetWarp.getLocation();
                                                        if (loc == null || loc.getWorld() == null) {
                                                                p.sendMessage(plugin.getConfigManager().getMessage("warp-not-found",
                                                                                "<name>", targetWarp.getName()));
                                                                return;
                                                        }
                                                        p.teleportAsync(loc).thenAccept(ok -> {
                                                                if (ok) {
                                                                        p.sendMessage(plugin.getConfigManager().getMessage("warp-teleport",
                                                                                        "<name>", targetWarp.getName()));
                                                                }
                                                        });
                                                };
                                        }
                                });
                        }

                        if (content.isEmpty()) {
                                FoliaScheduler.runForPlayer(plugin, player, () -> {
                                        player.sendMessage(plugin.getConfigManager().getMessage("publicwarps-no-warps"));
                                        AllyControlPanelGUI.open(player, profile, plugin, targetAllyProfile);
                                });
                                return;
                        }

                        AllyControlPanelConfig config = plugin.getConfigManager().getAllyControlPanelConfig();
                        String[] structure = {
                                        "x x x x x x x x x",
                                        "x x x x x x x x x",
                                        "x x x x x x x x x",
                                        "P S S S < S S S N"
                        };
                        Map<Character, SlotDefinition> ingredients = new HashMap<>();
                        ingredients.put('S', GuiHelper.buildSlot(config.spacer.material, config.spacer.name, config.spacer.lore));
                        ingredients.put('<', GuiHelper.buildSlot(config.back.material, config.back.name, config.back.lore,
                                        (p, e) -> {
                                                p.closeInventory();
                                                AllyControlPanelGUI.open(p, profile, plugin, targetAllyProfile);
                                        }));

                        Component title = GuiHelper.MM.deserialize("<gold>Ally Warps: <white>" + targetAllyProfile.getName());
                        PaginatedGui gui = new PaginatedGui(title, 4, structure, ingredients, 'x');
                        gui.setPrevButton(27, GuiHelper.buildItemStack("ARROW", "<yellow>Previous Page", List.of()),
                                        GuiHelper.buildItemStack(config.spacer.material, config.spacer.name, config.spacer.lore));
                        gui.setNextButton(35, GuiHelper.buildItemStack("ARROW", "<yellow>Next Page", List.of()),
                                        GuiHelper.buildItemStack(config.spacer.material, config.spacer.name, config.spacer.lore));

                        FoliaScheduler.runForPlayer(plugin, player, () -> {
                                gui.setContent(content, player);
                                gui.open(player);
                        });
                });
        }
}
