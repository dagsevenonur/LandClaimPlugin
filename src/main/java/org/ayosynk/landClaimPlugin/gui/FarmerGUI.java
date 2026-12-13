package org.ayosynk.landClaimPlugin.gui;

import net.kyori.adventure.text.Component;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.config.menus.FarmerConfig;
import org.ayosynk.landClaimPlugin.gui.framework.ClickAction;
import org.ayosynk.landClaimPlugin.gui.framework.GuiItem;
import org.ayosynk.landClaimPlugin.gui.framework.PaginatedGui;
import org.ayosynk.landClaimPlugin.gui.framework.SlotDefinition;
import org.ayosynk.landClaimPlugin.hooks.economy.EconomyHook;
import org.ayosynk.landClaimPlugin.managers.FarmerManager;
import org.ayosynk.landClaimPlugin.models.ClaimFarmer;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Paginated Farmer storage & management GUI.
 * <p>
 * Supports:
 * <ul>
 *   <li>Left-click: withdraw 1 stack</li>
 *   <li>Right-click: withdraw custom amount via AnvilInputGUI (Bedrock/Geyser safe)</li>
 *   <li>Shift + Left-click: withdraw all (up to inventory space)</li>
 *   <li>Shift + Right-click: sell stored item (locked when sellEnabled is false)</li>
 *   <li>Bottom bar: filter, toggle active/disabled, 5-tier upgrade, sell all, relocate NPC, info, back</li>
 * </ul>
 */
public class FarmerGUI {

    public static void open(Player player, ClaimProfile profile, LandClaimPlugin plugin) {
        open(player, profile, plugin, false, 0);
    }

    public static void open(Player player, ClaimProfile profile, LandClaimPlugin plugin,
            boolean onlyStored, int initialPage) {
        FarmerManager fm = plugin.getFarmerManager();
        if (fm == null || !fm.isEnabled()) {
            player.sendMessage(plugin.getConfigManager().getMessage("farmer-disabled-server"));
            return;
        }
        if (!fm.hasFarmer(profile.getProfileId())) {
            FarmerPurchaseGUI.open(player, profile, plugin);
            return;
        }
        if (!fm.canUseFarmer(profile, player)) {
            player.sendMessage(plugin.getConfigManager().getMessage("farmer-no-permission"));
            return;
        }

        FoliaScheduler.runAsync(plugin, () -> {
            ClaimFarmer farmer = fm.getFarmer(profile.getProfileId());
            if (farmer == null) {
                FoliaScheduler.runForPlayer(plugin, player, () -> FarmerPurchaseGUI.open(player, profile, plugin));
                return;
            }

            String ownerName = profile.getProfileId() != null ? profile.getColoredOwnerName() : "Unknown";
            if (ownerName == null) ownerName = "Unknown";
            String claimName = profile.getColoredName() != null ? profile.getColoredName() : "Unnamed Claim";

            FarmerConfig config = plugin.getConfigManager().getFarmerConfig();
            EconomyHook eco = plugin.getHookManager().getEconomyHook();

            int level = farmer.getLevel();
            int maxLevel = fm.getMaxLevel();
            int limit = fm.getStorageLimit(level);
            boolean canManage = fm.canManageFarmer(profile, player);
            boolean sellEnabled = fm.isSellEnabled();

            Map<Material, Long> snapshot = farmer.getStorageSnapshot();
            List<Material> materials = buildDisplayMaterialList(fm, snapshot, onlyStored);

            List<GuiItem> contentItems = new ArrayList<>(materials.size());
            for (Material mat : materials) {
                long stored = snapshot.getOrDefault(mat, 0L);
                double unitPrice = fm.getSellPrice(mat);
                String unitPriceStr = eco != null ? eco.format(unitPrice) : String.valueOf(unitPrice);
                int percent = limit > 0 ? (int) Math.min(100L, Math.round((stored * 100.0) / limit)) : 0;
                String progressBar = buildProgressBar(percent);

                contentItems.add(new GuiItem() {
                    @Override
                    public ItemStack render(Player viewer) {
                        List<String> lore = new ArrayList<>(config.itemLore.size());
                        String sellLine = (sellEnabled && unitPrice > 0.0)
                                ? config.sellLineEnabled.replace("<unit_price>", unitPriceStr)
                                : config.sellLineDisabled;

                        for (String line : config.itemLore) {
                            lore.add(line
                                    .replace("<amount>", String.valueOf(stored))
                                    .replace("<limit>", String.valueOf(limit))
                                    .replace("<percent>", String.valueOf(percent))
                                    .replace("<progress_bar>", progressBar)
                                    .replace("<sell_line>", sellLine));
                        }

                        String titleColor = stored > 0 ? "<gold>" : "<gray>";
                        String displayName = titleColor + FarmerManager.formatMaterialName(mat)
                                + (stored > 0 ? " <dark_gray>(<white>" + stored + "<dark_gray>)" : "");
                        return GuiHelper.buildItemStack(mat.name(), displayName, lore);
                    }

                    @Override
                    public ClickAction clickAction() {
                        return (p, e) -> {
                            ClickType click = e.getClick();
                            int currentPage = (e.getView().getTopInventory().getHolder() instanceof PaginatedGui pg)
                                    ? pg.getPage() : initialPage;

                            if (click == ClickType.SHIFT_RIGHT) {
                                FoliaScheduler.runForPlayer(plugin, p, () -> {
                                    if (fm.sellItem(p, profile, mat)) {
                                        FarmerGUI.open(p, profile, plugin, onlyStored, currentPage);
                                    }
                                });
                                return;
                            }

                            if (click == ClickType.RIGHT) {
                                if (farmer.getStoredAmount(mat) <= 0) {
                                    p.sendMessage(plugin.getConfigManager().getMessage("farmer-item-empty"));
                                    return;
                                }
                                p.closeInventory();
                                FoliaScheduler.runForPlayer(plugin, p, () -> AnvilInputGUI.open(
                                        plugin, p, config.withdrawAmountTitle,
                                        String.valueOf(Math.min(mat.getMaxStackSize(), farmer.getStoredAmount(mat))),
                                        input -> {
                                            if (input != null && !input.isBlank()) {
                                                try {
                                                    int req = Integer.parseInt(input.trim());
                                                    fm.withdrawItem(p, profile, mat, req);
                                                } catch (NumberFormatException ex) {
                                                    p.sendMessage(plugin.getConfigManager().getMessage("farmer-invalid-amount"));
                                                }
                                            }
                                            FarmerGUI.open(p, profile, plugin, onlyStored, currentPage);
                                        }));
                                return;
                            }

                            if (click == ClickType.SHIFT_LEFT) {
                                FoliaScheduler.runForPlayer(plugin, p, () -> {
                                    int withdrawn = fm.withdrawItem(p, profile, mat, Integer.MAX_VALUE);
                                    if (withdrawn > 0) {
                                        FarmerGUI.open(p, profile, plugin, onlyStored, currentPage);
                                    }
                                });
                                return;
                            }

                            if (click == ClickType.LEFT) {
                                FoliaScheduler.runForPlayer(plugin, p, () -> {
                                    int withdrawn = fm.withdrawItem(p, profile, mat, Math.max(1, mat.getMaxStackSize()));
                                    if (withdrawn > 0) {
                                        FarmerGUI.open(p, profile, plugin, onlyStored, currentPage);
                                    }
                                });
                            }
                        };
                    }
                });
            }

            String[] structure = {
                    "x x x x x x x x x",
                    "x x x x x x x x x",
                    "x x x x x x x x x",
                    "x x x x x x x x x",
                    "D D D D D D D D D",
                    "P F T U S R I B N"
            };

            String statusStr = farmer.isEnabled() ? config.statusActive : config.statusDisabled;
            String locStr = farmer.hasLocation()
                    ? farmer.getWorld() + " (" + (int) Math.floor(farmer.getX()) + ", "
                            + (int) Math.floor(farmer.getY()) + ", " + (int) Math.floor(farmer.getZ()) + ")"
                    : config.notPlacedLabel;
            long totalItems = farmer.getTotalStoredItems();

            Map<Character, SlotDefinition> ingredients = new HashMap<>();
            ingredients.put('D', GuiHelper.buildSlot(config.separator.material, config.separator.name,
                    config.separator.lore));

            // Filter button
            FarmerConfig.ItemConfig filterCfg = onlyStored ? config.filterStored : config.filterAll;
            ingredients.put('F', GuiHelper.buildSlot(filterCfg.material, filterCfg.name, filterCfg.lore,
                    (p, e) -> FarmerGUI.open(p, profile, plugin, !onlyStored, 0)));

            // Toggle Active / Disabled button
            FarmerConfig.ItemConfig toggleCfg = farmer.isEnabled() ? config.toggleEnabled : config.toggleDisabled;
            ingredients.put('T', GuiHelper.buildSlot(toggleCfg.material, toggleCfg.name, toggleCfg.lore,
                    (p, e) -> {
                        int curPage = (e.getView().getTopInventory().getHolder() instanceof PaginatedGui pg)
                                ? pg.getPage() : initialPage;
                        FoliaScheduler.runForPlayer(plugin, p, () -> {
                            if (fm.toggleFarmer(p, profile)) {
                                FarmerGUI.open(p, profile, plugin, onlyStored, curPage);
                            }
                        });
                    }));

            // Upgrade button
            if (level < maxLevel) {
                int nextLimit = fm.getStorageLimit(level + 1);
                double upgCost = fm.getNextUpgradeCost(level);
                String upgCostStr = eco != null ? eco.format(upgCost) : String.valueOf(upgCost);
                List<String> upgLore = new ArrayList<>();
                for (String line : config.upgrade.lore) {
                    upgLore.add(line
                            .replace("<level>", String.valueOf(level))
                            .replace("<max_level>", String.valueOf(maxLevel))
                            .replace("<limit>", String.valueOf(limit))
                            .replace("<next_limit>", String.valueOf(nextLimit))
                            .replace("<upgrade_cost>", upgCostStr));
                }
                ingredients.put('U', GuiHelper.buildSlot(config.upgrade.material, config.upgrade.name, upgLore,
                        (p, e) -> {
                            if (!canManage) {
                                p.sendMessage(plugin.getConfigManager().getMessage("farmer-no-manage-permission"));
                                return;
                            }
                            int curPage = (e.getView().getTopInventory().getHolder() instanceof PaginatedGui pg)
                                    ? pg.getPage() : initialPage;
                            p.closeInventory();
                            ConfirmationGUI.open(p,
                                    config.upgradeConfirmTitle
                                            .replace("<level>", String.valueOf(level + 1))
                                            .replace("<cost>", upgCostStr),
                                    () -> FoliaScheduler.runForPlayer(plugin, p, () -> {
                                        fm.upgradeFarmer(p, profile);
                                        FarmerGUI.open(p, profile, plugin, onlyStored, curPage);
                                    }),
                                    () -> FarmerGUI.open(p, profile, plugin, onlyStored, curPage));
                        }));
            } else {
                List<String> maxLore = new ArrayList<>();
                for (String line : config.upgradeMax.lore) {
                    maxLore.add(line
                            .replace("<level>", String.valueOf(level))
                            .replace("<max_level>", String.valueOf(maxLevel))
                            .replace("<limit>", String.valueOf(limit)));
                }
                ingredients.put('U', GuiHelper.buildSlot(config.upgradeMax.material, config.upgradeMax.name, maxLore,
                        (p, e) -> p.sendMessage(plugin.getConfigManager().getMessage("farmer-max-level",
                                "<level>", String.valueOf(maxLevel)))));
            }

            // Sell All button (disabled by default while sellEnabled == false)
            if (sellEnabled) {
                double totalVal = fm.calculateTotalSellValue(farmer);
                String totalValStr = eco != null ? eco.format(totalVal) : String.valueOf(totalVal);
                List<String> sellLore = new ArrayList<>();
                for (String line : config.sellAllEnabled.lore) {
                    sellLore.add(line.replace("<total_value>", totalValStr));
                }
                ingredients.put('S', GuiHelper.buildSlot(config.sellAllEnabled.material, config.sellAllEnabled.name,
                        sellLore, (p, e) -> {
                            int curPage = (e.getView().getTopInventory().getHolder() instanceof PaginatedGui pg)
                                    ? pg.getPage() : initialPage;
                            p.closeInventory();
                            ConfirmationGUI.open(p,
                                    config.sellAllConfirmTitle.replace("<total_value>", totalValStr),
                                    () -> FoliaScheduler.runForPlayer(plugin, p, () -> {
                                        fm.sellAllItems(p, profile);
                                        FarmerGUI.open(p, profile, plugin, onlyStored, curPage);
                                    }),
                                    () -> FarmerGUI.open(p, profile, plugin, onlyStored, curPage));
                        }));
            } else {
                ingredients.put('S', GuiHelper.buildSlot(config.sellAllDisabled.material, config.sellAllDisabled.name,
                        config.sellAllDisabled.lore,
                        (p, e) -> p.sendMessage(plugin.getConfigManager().getMessage("farmer-sell-disabled"))));
            }

            // Relocate NPC button
            List<String> relocateLore = new ArrayList<>();
            for (String line : config.relocate.lore) {
                relocateLore.add(line.replace("<location>", locStr));
            }
            ingredients.put('R', GuiHelper.buildSlot(config.relocate.material, config.relocate.name, relocateLore,
                    (p, e) -> {
                        int curPage = (e.getView().getTopInventory().getHolder() instanceof PaginatedGui pg)
                                ? pg.getPage() : initialPage;
                        p.closeInventory();
                        FoliaScheduler.runForPlayer(plugin, p, () -> {
                            fm.relocateFarmer(p, profile, p.getLocation());
                            FarmerGUI.open(p, profile, plugin, onlyStored, curPage);
                        });
                    }));

            // Info button
            List<String> infoLore = new ArrayList<>();
            for (String line : config.info.lore) {
                infoLore.add(line
                        .replace("<status>", statusStr)
                        .replace("<level>", String.valueOf(level))
                        .replace("<max_level>", String.valueOf(maxLevel))
                        .replace("<limit>", String.valueOf(limit))
                        .replace("<total_items>", String.valueOf(totalItems))
                        .replace("<location>", locStr));
            }
            ingredients.put('I', GuiHelper.buildSlot(config.info.material, config.info.name, infoLore));

            // Back button
            ingredients.put('B', GuiHelper.buildSlot(config.back.material, config.back.name, config.back.lore,
                    (p, e) -> {
                        p.closeInventory();
                        MainMenuGUI.open(p, profile, plugin);
                    }));

            String windowTitle = config.title.replace("{claim_name}", claimName);
            Component title = GuiHelper.MM.deserialize(windowTitle);

            PaginatedGui gui = new PaginatedGui(title, 6, structure, ingredients, 'x');
            gui.setAllowShiftClicks(true);

            gui.setPrevButton(45,
                    GuiHelper.buildItemStack(config.previousPage.material, config.previousPage.name,
                            config.previousPage.lore),
                    GuiHelper.buildItemStack(config.filler2.material, config.filler2.name,
                            config.filler2.lore));
            gui.setNextButton(53,
                    GuiHelper.buildItemStack(config.nextPage.material, config.nextPage.name,
                            config.nextPage.lore),
                    GuiHelper.buildItemStack(config.filler2.material, config.filler2.name,
                            config.filler2.lore));

            FoliaScheduler.runForPlayer(plugin, player, () -> {
                gui.setContent(contentItems, player);
                if (initialPage > 0) {
                    int clamped = Math.min(initialPage, gui.getPageCount() - 1);
                    gui.setPage(clamped, player);
                }
                gui.open(player);
            });
        });
    }

    private static List<Material> buildDisplayMaterialList(FarmerManager fm, Map<Material, Long> snapshot, boolean onlyStored) {
        List<Material> list = new ArrayList<>();
        List<Material> configured = fm.getOrderedCollectableMaterials();

        if (onlyStored) {
            for (Map.Entry<Material, Long> entry : snapshot.entrySet()) {
                if (entry.getValue() != null && entry.getValue() > 0L) {
                    list.add(entry.getKey());
                }
            }
        } else {
            list.addAll(configured);
            // Also include any previously stored material even if later removed from config
            for (Map.Entry<Material, Long> entry : snapshot.entrySet()) {
                if (entry.getValue() != null && entry.getValue() > 0L && !list.contains(entry.getKey())) {
                    list.add(entry.getKey());
                }
            }
        }

        // Put items with stored count > 0 first (highest count first), keeping config order for 0-count items
        list.sort(Comparator.<Material, Long>comparing(m -> snapshot.getOrDefault(m, 0L)).reversed());
        return list;
    }

    private static String buildProgressBar(int percent) {
        int filled = Math.max(0, Math.min(10, (int) Math.round(percent / 10.0)));
        String fillColor = percent >= 100 ? "<red>" : (percent >= 80 ? "<gold>" : "<green>");
        StringBuilder sb = new StringBuilder();
        sb.append("<dark_gray>[");
        if (filled > 0) {
            sb.append(fillColor);
            for (int i = 0; i < filled; i++) sb.append("■");
        }
        if (filled < 10) {
            sb.append("<dark_gray>");
            for (int i = filled; i < 10; i++) sb.append("■");
        }
        sb.append("<dark_gray>]");
        return sb.toString();
    }
}
