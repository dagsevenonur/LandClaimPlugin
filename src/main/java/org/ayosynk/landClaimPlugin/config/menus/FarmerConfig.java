package org.ayosynk.landClaimPlugin.config.menus;

import eu.okaeri.configs.OkaeriConfig;
import eu.okaeri.configs.annotation.Comment;
import eu.okaeri.configs.annotation.Header;

import java.util.List;

@Header("Farmer (Çiftçi) GUI Configuration")
@Header("Materials must be valid Bukkit Material enum names.")
@Header("Names and lore support MiniMessage formatting")
public class FarmerConfig extends OkaeriConfig {

    public String title = "Çiftçi Deposu: {claim_name}";
    public String purchaseTitle = "Çiftçi Satın Al: {claim_name}";

    @Comment("Filler 1 (Primary filler)")
    public ItemConfig filler1 = new ItemConfig("WHITE_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Filler 2 (Secondary filler)")
    public ItemConfig filler2 = new ItemConfig("GRAY_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Separator row filler above the bottom control bar")
    public ItemConfig separator = new ItemConfig("BLACK_STAINED_GLASS_PANE", " ", List.of());

    @Comment("Purchase Info Icon (shown on the purchase screen)")
    public ItemConfig purchaseInfo = new ItemConfig(
            "HAY_BLOCK",
            "<gold><bold>Claim Çiftçisi</bold></gold>",
            List.of(
                    "<gray>Claim sınırları içindeki farmlardan düşen",
                    "<gray>eşyaları otomatik olarak depolar!",
                    "",
                    "<gray>Açılış Ücreti: <gold><cost>",
                    "<gray>Başlangıç Depo Limiti: <aqua><limit> <gray>(eşya başı)",
                    "<gray>Maksimum Kademe: <yellow><max_level>",
                    "",
                    "<yellow>Çiftçi, bulunduğun konuma NPC olarak yerleştirilir."));

    @Comment("Confirm Purchase Button")
    public ItemConfig purchaseButton = new ItemConfig(
            "EMERALD_BLOCK",
            "<green><bold>Çiftçiyi Satın Al</bold></green>",
            List.of(
                    "<gray>Fiyat: <gold><cost>",
                    "<gray>Bakiyen: <yellow><balance>",
                    "",
                    "<green>Satın almak için tıkla!"));

    @Comment("Previous Page Button")
    public ItemConfig previousPage = new ItemConfig(
            "ARROW",
            "<yellow>Önceki Sayfa",
            List.of("<gray>Bir önceki sayfaya git."));

    @Comment("Next Page Button")
    public ItemConfig nextPage = new ItemConfig(
            "ARROW",
            "<yellow>Sonraki Sayfa",
            List.of("<gray>Bir sonraki sayfaya git."));

    @Comment("Filter Button (Show All vs Only Stored Items)")
    public ItemConfig filterAll = new ItemConfig(
            "HOPPER",
            "<aqua>Filtre: <white>Tüm Eşyalar",
            List.of(
                    "<gray>Tüm toplanabilir eşyalar gösteriliyor.",
                    "<yellow>Sadece depodakileri görmek için tıkla."));

    public ItemConfig filterStored = new ItemConfig(
            "HOPPER",
            "<aqua>Filtre: <green>Sadece Depodakiler",
            List.of(
                    "<gray>Yalnızca depoda bulunan eşyalar gösteriliyor.",
                    "<yellow>Tüm eşyaları görmek için tıkla."));

    @Comment("Toggle Active/Disabled Button")
    public ItemConfig toggleEnabled = new ItemConfig(
            "LIME_DYE",
            "<green>Çiftçi Durumu: <bold>Aktif</bold>",
            List.of(
                    "<gray>Çiftçi şu anda farm eşyalarını topluyor.",
                    "<yellow>Devre dışı bırakmak için tıkla."));

    public ItemConfig toggleDisabled = new ItemConfig(
            "GRAY_DYE",
            "<red>Çiftçi Durumu: <bold>Devre Dışı</bold>",
            List.of(
                    "<gray>Çiftçi şu anda eşya toplamıyor.",
                    "<yellow>Etkinleştirmek için tıkla."));

    @Comment("Upgrade Level Button")
    public ItemConfig upgrade = new ItemConfig(
            "EXPERIENCE_BOTTLE",
            "<gold><bold>Depoyu Yükselt</bold></gold>",
            List.of(
                    "<gray>Mevcut Kademe: <aqua><level><gray>/<aqua><max_level>",
                    "<gray>Mevcut Limit: <yellow><limit> <gray>(eşya başı)",
                    "<gray>Sonraki Limit: <green><next_limit> <gray>(eşya başı)",
                    "<gray>Yükseltme Ücreti: <gold><upgrade_cost>",
                    "",
                    "<green>Yükseltmek için tıkla!"));

    public ItemConfig upgradeMax = new ItemConfig(
            "NETHER_STAR",
            "<gold><bold>Maksimum Kademe</bold></gold>",
            List.of(
                    "<gray>Mevcut Kademe: <aqua><level><gray>/<aqua><max_level>",
                    "<gray>Depo Limiti: <yellow><limit> <gray>(eşya başı)",
                    "",
                    "<green>Çiftçin en yüksek seviyede!"));

    @Comment("Sell All Button (disabled while sellEnabled is false)")
    public ItemConfig sellAllDisabled = new ItemConfig(
            "BARRIER",
            "<red>Tümünü Sat <gray>(Kapalı)",
            List.of(
                    "<gray>Otomatik satış özelliği",
                    "<red>şu anda devre dışı."));

    public ItemConfig sellAllEnabled = new ItemConfig(
            "GOLD_INGOT",
            "<gold><bold>Tümünü Sat</bold></gold>",
            List.of(
                    "<gray>Depodaki satılabilir tüm eşyaları sat.",
                    "<gray>Tahmini Gelir: <gold><total_value>",
                    "",
                    "<yellow>Satmak için tıkla!"));

    @Comment("Relocate NPC Button")
    public ItemConfig relocate = new ItemConfig(
            "COMPASS",
            "<aqua>Çiftçiyi Buraya Taşı",
            List.of(
                    "<gray>Çiftçi NPC'sini şu an bulunduğun",
                    "<gray>konuma taşır.",
                    "<gray>Mevcut Konum: <white><location>"));

    @Comment("Farmer Info Button")
    public ItemConfig info = new ItemConfig(
            "BOOK",
            "<gold>Çiftçi Bilgisi",
            List.of(
                    "<gray>Durum: <status>",
                    "<gray>Kademe: <aqua><level><gray>/<aqua><max_level>",
                    "<gray>Eşya Başı Limit: <yellow><limit>",
                    "<gray>Toplam Depolanan: <white><total_items>",
                    "<gray>Konum: <white><location>"));

    @Comment("Back Button")
    public ItemConfig back = new ItemConfig(
            "SPECTRAL_ARROW",
            "<red>Geri",
            List.of("<gray>Claim Ana Menüsüne dön."));

    @Comment("Lore template for each item in the Farmer storage GUI")
    public List<String> itemLore = List.of(
            "<gray>Depolanan: <white><amount><gray>/<yellow><limit> <dark_gray>(<percent>%)",
            "<progress_bar>",
            "",
            "<green>Sol Tık: <gray>1 Stack (64) çek",
            "<aqua>Sağ Tık: <gray>Özel miktar çek",
            "<yellow>Shift + Sol Tık: <gray>Hepsini çek",
            "<sell_line>");

    public String sellLineDisabled = "<dark_gray>Shift + Sağ Tık: <red>Satış Kapalı";
    public String sellLineEnabled = "<gold>Shift + Sağ Tık: <gray>Sat (<gold><unit_price><gray>/adet)";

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
