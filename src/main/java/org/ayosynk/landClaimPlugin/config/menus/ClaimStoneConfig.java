package org.ayosynk.landClaimPlugin.config.menus;

import eu.okaeri.configs.OkaeriConfig;
import eu.okaeri.configs.annotation.Comment;
import eu.okaeri.configs.annotation.Header;

import java.util.List;

@Header("Claim Stone GUI Configuration")
@Header("Materials must be valid Bukkit Material enum names.")
@Header("Names and lore support MiniMessage formatting")
public class ClaimStoneConfig extends OkaeriConfig {

    public String title = "Claim Stone: {claim_name}";
    public String appearanceTitle = "Select Claim Stone Appearance";
    public String notPlacedLabel = "Not Placed";
    public String currentlySelectedLore = "<green>Currently selected";
    public String clickToSelectLore = "<gray>Click to select this block";

    @Comment("Filler 1 (Primary filler)")
    public ItemConfig filler1 = new ItemConfig("WHITE_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Filler 2 (Secondary filler)")
    public ItemConfig filler2 = new ItemConfig("GRAY_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Claim Stone Info Item")
    public ItemConfig info = new ItemConfig(
            "LODESTONE",
            "<gold>Claim Stone Info",
            List.of(
                    "<gray>Block Type: <aqua><material>",
                    "<gray>Location: <white><location>"));

    @Comment("Change Appearance Button")
    public ItemConfig changeAppearance = new ItemConfig(
            "AMETHYST_CLUSTER",
            "<light_purple>Change Appearance",
            List.of(
                    "<gray>Choose a different block material",
                    "<gray>for your Claim Stone."));

    @Comment("Relocate Button")
    public ItemConfig relocate = new ItemConfig(
            "COMPASS",
            "<green>Relocate Here",
            List.of(
                    "<gray>Move the Claim Stone to your",
                    "<gray>current position."));

    @Comment("Back Button")
    public ItemConfig back = new ItemConfig(
            "SPECTRAL_ARROW",
            "<red>Back",
            List.of(
                    "<gray>Return to Claim Settings."));

    @Comment("Navigation Bar Filler (Appearance Menu)")
    public ItemConfig navFill = new ItemConfig("GRAY_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Previous Page Button (Appearance Menu)")
    public ItemConfig previousPage = new ItemConfig("ARROW", "<yellow>Previous Page", List.of());

    @Comment("Next Page Button (Appearance Menu)")
    public ItemConfig nextPage = new ItemConfig("ARROW", "<yellow>Next Page", List.of());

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
