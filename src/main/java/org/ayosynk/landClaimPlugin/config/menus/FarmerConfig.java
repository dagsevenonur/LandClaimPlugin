package org.ayosynk.landClaimPlugin.config.menus;

import eu.okaeri.configs.OkaeriConfig;
import eu.okaeri.configs.annotation.Comment;
import eu.okaeri.configs.annotation.Header;

import java.util.List;

@Header("Farmer GUI Configuration")
@Header("Materials must be valid Bukkit Material enum names.")
@Header("Names and lore support MiniMessage formatting")
public class FarmerConfig extends OkaeriConfig {

    public String title = "Farmer Storage: {claim_name}";
    public String purchaseTitle = "Purchase Farmer: {claim_name}";
    public String withdrawAmountTitle = "Withdraw Amount";
    public String statusActive = "<green>Active";
    public String statusDisabled = "<red>Disabled";
    public String notPlacedLabel = "Not Placed";
    public String upgradeConfirmTitle = "<gold>Upgrade to Tier <level> (<yellow><cost></yellow>)?";
    public String sellAllConfirmTitle = "<gold>Sell all stored items (<yellow><total_value></yellow>)?";

    @Comment("Filler 1 (Primary filler)")
    public ItemConfig filler1 = new ItemConfig("WHITE_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Filler 2 (Secondary filler)")
    public ItemConfig filler2 = new ItemConfig("GRAY_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Separator row filler above the bottom control bar")
    public ItemConfig separator = new ItemConfig("BLACK_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Purchase Info Icon (shown on the purchase screen)")
    public ItemConfig purchaseInfo = new ItemConfig(
            "HAY_BLOCK",
            "<gold><bold>Claim Farmer</bold></gold>",
            List.of(
                    "<gray>Automatically collects and stores",
                    "<gray>farm drops inside your claim boundaries!",
                    "",
                    "<gray>Unlock Cost: <gold><cost>",
                    "<gray>Initial Storage Limit: <aqua><limit> <gray>(per item)",
                    "<gray>Maximum Tier: <yellow><max_level>",
                    "",
                    "<yellow>The Farmer NPC will be placed at your location."));

    @Comment("Confirm Purchase Button")
    public ItemConfig purchaseButton = new ItemConfig(
            "EMERALD_BLOCK",
            "<green><bold>Purchase Farmer</bold></green>",
            List.of(
                    "<gray>Price: <gold><cost>",
                    "<gray>Your Balance: <yellow><balance>",
                    "",
                    "<green>Click to purchase!"));

    @Comment("Previous Page Button")
    public ItemConfig previousPage = new ItemConfig(
            "ARROW",
            "<yellow>Previous Page",
            List.of("<gray>Go to the previous page."));

    @Comment("Next Page Button")
    public ItemConfig nextPage = new ItemConfig(
            "ARROW",
            "<yellow>Next Page",
            List.of("<gray>Go to the next page."));

    @Comment("Filter Button (Show All vs Only Stored Items)")
    public ItemConfig filterAll = new ItemConfig(
            "HOPPER",
            "<aqua>Filter: <white>All Items",
            List.of(
                    "<gray>Showing all collectable items.",
                    "<yellow>Click to show stored items only."));

    public ItemConfig filterStored = new ItemConfig(
            "HOPPER",
            "<aqua>Filter: <green>Stored Only",
            List.of(
                    "<gray>Showing only items currently in storage.",
                    "<yellow>Click to show all items."));

    @Comment("Toggle Active/Disabled Button")
    public ItemConfig toggleEnabled = new ItemConfig(
            "LIME_DYE",
            "<green>Farmer Status: <bold>Active</bold>",
            List.of(
                    "<gray>The Farmer is actively collecting farm drops.",
                    "<yellow>Click to disable."));

    public ItemConfig toggleDisabled = new ItemConfig(
            "GRAY_DYE",
            "<red>Farmer Status: <bold>Disabled</bold>",
            List.of(
                    "<gray>The Farmer is not collecting items right now.",
                    "<yellow>Click to enable."));

    @Comment("Upgrade Level Button")
    public ItemConfig upgrade = new ItemConfig(
            "EXPERIENCE_BOTTLE",
            "<gold><bold>Upgrade Storage</bold></gold>",
            List.of(
                    "<gray>Current Tier: <aqua><level><gray>/<aqua><max_level>",
                    "<gray>Current Limit: <yellow><limit> <gray>(per item)",
                    "<gray>Next Limit: <green><next_limit> <gray>(per item)",
                    "<gray>Upgrade Cost: <gold><upgrade_cost>",
                    "",
                    "<green>Click to upgrade!"));

    public ItemConfig upgradeMax = new ItemConfig(
            "NETHER_STAR",
            "<gold><bold>Maximum Tier</bold></gold>",
            List.of(
                    "<gray>Current Tier: <aqua><level><gray>/<aqua><max_level>",
                    "<gray>Storage Limit: <yellow><limit> <gray>(per item)",
                    "",
                    "<green>Your Farmer is at the highest tier!"));

    @Comment("Sell All Button (disabled while sellEnabled is false)")
    public ItemConfig sellAllDisabled = new ItemConfig(
            "BARRIER",
            "<red>Sell All <gray>(Disabled)",
            List.of(
                    "<gray>Selling stored items is",
                    "<red>currently disabled."));

    public ItemConfig sellAllEnabled = new ItemConfig(
            "GOLD_INGOT",
            "<gold><bold>Sell All</bold></gold>",
            List.of(
                    "<gray>Sell all sellable items in storage.",
                    "<gray>Estimated Value: <gold><total_value>",
                    "",
                    "<yellow>Click to sell!"));

    @Comment("Relocate NPC Button")
    public ItemConfig relocate = new ItemConfig(
            "COMPASS",
            "<aqua>Relocate Farmer Here",
            List.of(
                    "<gray>Moves the Farmer NPC to your",
                    "<gray>current position.",
                    "<gray>Current Location: <white><location>"));

    @Comment("Farmer Info Button")
    public ItemConfig info = new ItemConfig(
            "BOOK",
            "<gold>Farmer Info",
            List.of(
                    "<gray>Status: <status>",
                    "<gray>Tier: <aqua><level><gray>/<aqua><max_level>",
                    "<gray>Per-Item Limit: <yellow><limit>",
                    "<gray>Total Stored: <white><total_items>",
                    "<gray>Location: <white><location>"));

    @Comment("Back Button")
    public ItemConfig back = new ItemConfig(
            "SPECTRAL_ARROW",
            "<red>Back",
            List.of("<gray>Return to the Claim Main Menu."));

    @Comment("Lore template for each item in the Farmer storage GUI")
    public List<String> itemLore = List.of(
            "<gray>Stored: <white><amount><gray>/<yellow><limit> <dark_gray>(<percent>%)",
            "<progress_bar>",
            "",
            "<green>Left-Click: <gray>Withdraw 1 Stack (64)",
            "<aqua>Right-Click: <gray>Withdraw custom amount",
            "<yellow>Shift + Left-Click: <gray>Withdraw all",
            "<sell_line>");

    public String sellLineDisabled = "<dark_gray>Shift + Right-Click: <red>Selling Disabled";
    public String sellLineEnabled = "<gold>Shift + Right-Click: <gray>Sell (<gold><unit_price><gray>/each)";

    public static class ItemConfig extends OkaeriConfig {
        public String material;
        public String name;
        public List<String> lore;

        public ItemConfig() {
        }

        public ItemConfig(String material, String name, List<String> lore) {
            this.material = material;
            this.name = name;
            this.lore = lore;
        }
    }
}
