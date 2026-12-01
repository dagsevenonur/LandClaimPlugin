package org.ayosynk.landClaimPlugin.gui;

import net.kyori.adventure.text.Component;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.config.menus.ClaimStoneConfig;
import org.ayosynk.landClaimPlugin.gui.framework.ClickAction;
import org.ayosynk.landClaimPlugin.gui.framework.GuiItem;
import org.ayosynk.landClaimPlugin.gui.framework.PaginatedGui;
import org.ayosynk.landClaimPlugin.gui.framework.SlotDefinition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ClaimStoneAppearanceGUI {

    public static void open(Player player, ClaimProfile profile, LandClaimPlugin plugin) {
        FoliaScheduler.runAsync(plugin, () -> {
            ClaimStoneConfig config = plugin.getConfigManager().getClaimStoneConfig();
            List<String> configuredMaterials = plugin.getConfigManager().getPluginConfig().claimStone.availableMaterials;

            List<GuiItem> contentItems = new ArrayList<>();
            String currentMat = profile.getClaimStoneMaterial();

            for (String matName : configuredMaterials) {
                Material mat = Material.matchMaterial(matName);
                if (mat == null || !mat.isBlock() || !mat.isItem()) continue;

                boolean isSelected = mat.name().equalsIgnoreCase(currentMat);
                contentItems.add(new GuiItem() {
                    @Override
                    public ItemStack render(Player viewer) {
                        List<String> lore = isSelected
                                ? List.of("<green>Şu anda seçili")
                                : List.of("<gray>Bu bloğu seçmek için tıkla");
                        String prefix = isSelected ? "<green><bold>" : "<yellow>";
                        return GuiHelper.buildItemStack(mat.name(), prefix + mat.name(), lore);
                    }

                    @Override
                    public ClickAction clickAction() {
                        return (p, e) -> {
                            p.closeInventory();
                            plugin.getClaimStoneManager().changeMaterial(profile, mat);
                            p.sendMessage(plugin.getConfigManager().getMessage(
                                    "claim-stone-appearance-updated",
                                    "<material>", mat.name()));
                            ClaimStoneGUI.open(p, profile, plugin);
                        };
                    }
                });
            }

            String[] structure = {
                    "x x x x x x x x x",
                    "x x x x x x x x x",
                    "x x x x x x x x x",
                    "P B B B < B B B N"
            };

            Map<Character, SlotDefinition> ingredients = new HashMap<>();
            ingredients.put('B', GuiHelper.buildSlot(config.navFill.material, config.navFill.name,
                    config.navFill.lore));
            ingredients.put('<', GuiHelper.buildSlot(config.back.material, config.back.name, config.back.lore,
                    (p, e) -> {
                        p.closeInventory();
                        ClaimStoneGUI.open(p, profile, plugin);
                    }));

            Component title = GuiHelper.MM.deserialize(config.appearanceTitle);
            PaginatedGui gui = new PaginatedGui(title, 4, structure, ingredients, 'x');

            gui.setPrevButton(27,
                    GuiHelper.buildItemStack(config.previousPage.material, config.previousPage.name,
                            config.previousPage.lore),
                    GuiHelper.buildItemStack(config.navFill.material, config.navFill.name,
                            config.navFill.lore));
            gui.setNextButton(35,
                    GuiHelper.buildItemStack(config.nextPage.material, config.nextPage.name,
                            config.nextPage.lore),
                    GuiHelper.buildItemStack(config.navFill.material, config.navFill.name,
                            config.navFill.lore));

            FoliaScheduler.runTask(plugin, () -> {
                gui.setContent(contentItems, player);
                gui.open(player);
            });
        });
    }
}
