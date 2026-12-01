package org.ayosynk.landClaimPlugin.gui;

import net.kyori.adventure.text.Component;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.config.menus.FarmerConfig;
import org.ayosynk.landClaimPlugin.gui.framework.CustomGui;
import org.ayosynk.landClaimPlugin.gui.framework.SlotDefinition;
import org.ayosynk.landClaimPlugin.hooks.economy.EconomyHook;
import org.ayosynk.landClaimPlugin.managers.FarmerManager;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Purchase / unlock GUI displayed when a claim does not yet own a Farmer.
 */
public class FarmerPurchaseGUI {

    public static void open(Player player, ClaimProfile profile, LandClaimPlugin plugin) {
        FarmerManager fm = plugin.getFarmerManager();
        if (fm == null || !fm.isEnabled()) {
            player.sendMessage(plugin.getConfigManager().getMessage("farmer-disabled-server"));
            return;
        }
        if (fm.hasFarmer(profile.getProfileId())) {
            FarmerGUI.open(player, profile, plugin);
            return;
        }

        FoliaScheduler.runAsync(plugin, () -> {
            String ownerName = profile.getProfileId() != null ? profile.getColoredOwnerName() : "Unknown";
            if (ownerName == null) ownerName = "Unknown";
            String claimName = profile.getColoredName() != null ? profile.getColoredName() : "Unnamed Claim";

            FarmerConfig config = plugin.getConfigManager().getFarmerConfig();
            EconomyHook eco = plugin.getHookManager().getEconomyHook();
            double cost = fm.getPurchaseCost();
            double balance = (eco != null && eco.isAvailable()) ? eco.getBalance(player) : 0.0;
            String costStr = eco != null ? eco.format(cost) : String.valueOf(cost);
            String balStr = eco != null ? eco.format(balance) : String.valueOf(balance);
            String limitStr = String.valueOf(fm.getStorageLimit(1));
            String maxLevelStr = String.valueOf(fm.getMaxLevel());

            String[] structure = {
                    "1 1 2 2 I 2 2 1 1",
                    "1 2 2 2 P 2 2 2 1",
                    "1 2 2 2 2 2 2 2 1",
                    "1 1 2 2 B 2 2 1 1"
            };

            List<String> infoLore = new ArrayList<>();
            for (String line : config.purchaseInfo.lore) {
                infoLore.add(line
                        .replace("<cost>", costStr)
                        .replace("<limit>", limitStr)
                        .replace("<max_level>", maxLevelStr));
            }

            List<String> purchaseLore = new ArrayList<>();
            for (String line : config.purchaseButton.lore) {
                purchaseLore.add(line
                        .replace("<cost>", costStr)
                        .replace("<balance>", balStr));
            }

            Map<Character, SlotDefinition> ingredients = new HashMap<>();
            ingredients.put('1', GuiHelper.buildSlot(config.filler1.material, config.filler1.name,
                    config.filler1.lore, profile, player, ownerName, claimName));
            ingredients.put('2', GuiHelper.buildSlot(config.filler2.material, config.filler2.name,
                    config.filler2.lore, profile, player, ownerName, claimName));

            ingredients.put('I', GuiHelper.buildSlot(config.purchaseInfo.material, config.purchaseInfo.name,
                    infoLore, profile, player, ownerName, claimName));

            ingredients.put('P', GuiHelper.buildSlot(config.purchaseButton.material, config.purchaseButton.name,
                    purchaseLore, profile, player, ownerName, claimName, (p, e) -> {
                        p.closeInventory();
                        FoliaScheduler.runForPlayer(plugin, p, () -> {
                            if (fm.purchaseFarmer(p, profile, p.getLocation())) {
                                FarmerGUI.open(p, profile, plugin);
                            }
                        });
                    }));

            ingredients.put('B', GuiHelper.buildSlot(config.back.material, config.back.name,
                    config.back.lore, profile, player, ownerName, claimName, (p, e) -> {
                        p.closeInventory();
                        MainMenuGUI.open(p, profile, plugin);
                    }));

            String windowTitle = config.purchaseTitle.replace("{claim_name}", claimName);
            Component title = GuiHelper.MM.deserialize(windowTitle);

            CustomGui gui = new CustomGui(title, 4);
            gui.fillFromStructure(structure, ingredients);
            gui.open(player);
        });
    }
}
