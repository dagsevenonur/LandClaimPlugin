package org.ayosynk.landClaimPlugin.config.menus;

import eu.okaeri.configs.OkaeriConfig;
import eu.okaeri.configs.annotation.Comment;
import eu.okaeri.configs.annotation.Header;

import java.util.List;

@Header("Claim Stone GUI Configuration")
@Header("Materials must be valid Bukkit Material enum names.")
@Header("Names and lore support MiniMessage formatting")
public class ClaimStoneConfig extends OkaeriConfig {

    public String title = "Claim Taşı: {claim_name}";
    public String appearanceTitle = "Claim Taşı Görünüşü Seç";

    @Comment("Filler 1 (Primary filler)")
    public ItemConfig filler1 = new ItemConfig("WHITE_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Filler 2 (Secondary filler)")
    public ItemConfig filler2 = new ItemConfig("GRAY_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Claim Stone Info Item")
    public ItemConfig info = new ItemConfig(
            "LODESTONE",
            "<gold>Claim Taşı Bilgisi",
            List.of(
                    "<gray>Blok Türü: <aqua><material>",
                    "<gray>Konum: <white><location>"));

    @Comment("Change Appearance Button")
    public ItemConfig changeAppearance = new ItemConfig(
            "AMETHYST_CLUSTER",
            "<light_purple>Görünüşü Değiştir",
            List.of(
                    "<gray>Claim Taşın için farklı",
                    "<gray>bir blok görünüşü seç."));

    @Comment("Relocate Button")
    public ItemConfig relocate = new ItemConfig(
            "COMPASS",
            "<green>Buraya Taşı",
            List.of(
                    "<gray>Claim Taşını şu an bulunduğun",
                    "<gray>konuma taşır."));

    @Comment("Back Button")
    public ItemConfig back = new ItemConfig(
            "SPECTRAL_ARROW",
            "<red>Geri",
            List.of(
                    "<gray>Claim Ayarlarına dön."));

    @Comment("Navigation Bar Filler (Appearance Menu)")
    public ItemConfig navFill = new ItemConfig("GRAY_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Previous Page Button (Appearance Menu)")
    public ItemConfig previousPage = new ItemConfig("ARROW", "<yellow>Önceki Sayfa", List.of());

    @Comment("Next Page Button (Appearance Menu)")
    public ItemConfig nextPage = new ItemConfig("ARROW", "<yellow>Sonraki Sayfa", List.of());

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
