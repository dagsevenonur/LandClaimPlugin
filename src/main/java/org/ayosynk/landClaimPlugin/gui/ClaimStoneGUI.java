package org.ayosynk.landClaimPlugin.gui;

import net.kyori.adventure.text.Component;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.config.menus.ClaimStoneConfig;
import org.ayosynk.landClaimPlugin.gui.framework.CustomGui;
import org.ayosynk.landClaimPlugin.gui.framework.SlotDefinition;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ClaimStoneGUI {

    public static void open(Player player, ClaimProfile profile, LandClaimPlugin plugin) {
        if (!GuiHelper.checkMenuPermission(player, "settings", plugin)) {
            return;
        }
        if (!plugin.getClaimStoneManager().isEnabled()) {
            player.sendMessage(plugin.getConfigManager().getMessage("claim-stone-disabled"));
            return;
        }

        FoliaScheduler.runAsync(plugin, () -> {
            String ownerName = profile.getProfileId() != null ? profile.getColoredOwnerName() : "Unknown";
            if (ownerName == null) ownerName = "Unknown";
            String claimName = profile.getColoredName() != null ? profile.getColoredName() : "Unnamed Claim";

            ClaimStoneConfig config = plugin.getConfigManager().getClaimStoneConfig();

            String[] structure = {
                    "1 1 2 2 I 2 2 1 1",
                    "1 2 2 A 2 L 2 2 1",
                    "1 2 2 2 2 2 2 2 1",
                    "1 1 2 2 B 2 2 1 1"
            };

            String stoneMaterial = profile.getClaimStoneMaterial();
            String stoneLocationStr = profile.hasClaimStone()
                    ? profile.getClaimStoneWorld() + " (" + profile.getClaimStoneX() + ", "
                            + profile.getClaimStoneY() + ", " + profile.getClaimStoneZ() + ")"
                    : config.notPlacedLabel;

            List<String> infoLore = new ArrayList<>();
            for (String line : config.info.lore) {
                infoLore.add(line
                        .replace("<material>", stoneMaterial)
                        .replace("<location>", stoneLocationStr));
            }

            Map<Character, SlotDefinition> ingredients = new HashMap<>();
            ingredients.put('1', GuiHelper.buildSlot(config.filler1.material, config.filler1.name,
                    config.filler1.lore, profile, player, ownerName, claimName));
            ingredients.put('2', GuiHelper.buildSlot(config.filler2.material, config.filler2.name,
                    config.filler2.lore, profile, player, ownerName, claimName));

            ingredients.put('I', GuiHelper.buildSlot(stoneMaterial, config.info.name,
                    infoLore, profile, player, ownerName, claimName));

            ingredients.put('A', GuiHelper.buildSlot(config.changeAppearance.material, config.changeAppearance.name,
                    config.changeAppearance.lore, profile, player, ownerName, claimName, (p, e) -> {
                        p.closeInventory();
                        ClaimStoneAppearanceGUI.open(p, profile, plugin);
                    }));

            ingredients.put('L', GuiHelper.buildSlot(config.relocate.material, config.relocate.name,
                    config.relocate.lore, profile, player, ownerName, claimName, (p, e) -> {
                        p.closeInventory();
                        FoliaScheduler.runForPlayer(plugin, p, () -> {
                            Location pLoc = p.getLocation();
                            ChunkPosition pos = new ChunkPosition(pLoc);
                            if (!profile.ownsChunk(pos)) {
                                p.sendMessage(plugin.getConfigManager().getMessage("claim-stone-must-be-in-claim"));
                                return;
                            }

                            Block targetBlock = pLoc.getBlock();
                            if (!targetBlock.getType().isAir() && !targetBlock.isReplaceable()) {
                                p.sendMessage(plugin.getConfigManager().getMessage("claim-stone-invalid-location"));
                                return;
                            }

                            Location stoneLoc = targetBlock.getLocation();
                            plugin.getClaimStoneManager().relocateClaimStone(profile, stoneLoc);

                            // Nudge player 1 block up so they stand on top of the newly placed stone
                            if (pLoc.getBlockX() == stoneLoc.getBlockX()
                                    && pLoc.getBlockY() == stoneLoc.getBlockY()
                                    && pLoc.getBlockZ() == stoneLoc.getBlockZ()) {
                                p.teleportAsync(pLoc.clone().add(0, 1.05, 0));
                            }

                            p.sendMessage(plugin.getConfigManager().getMessage("claim-stone-moved",
                                    "<x>", String.valueOf(stoneLoc.getBlockX()),
                                    "<y>", String.valueOf(stoneLoc.getBlockY()),
                                    "<z>", String.valueOf(stoneLoc.getBlockZ())));
                            ClaimStoneGUI.open(p, profile, plugin);
                        });
                    }));

            ingredients.put('B', GuiHelper.buildSlot(config.back.material, config.back.name,
                    config.back.lore, profile, player, ownerName, claimName, (p, e) -> {
                        p.closeInventory();
                        ClaimSettingsGUI.open(p, profile, plugin);
                    }));

            String windowTitle = config.title.replace("{claim_name}", claimName);
            Component title = GuiHelper.MM.deserialize(windowTitle);

            CustomGui gui = new CustomGui(title, 4);
            gui.fillFromStructure(structure, ingredients);
            gui.open(player);
        });
    }
}
