package org.ayosynk.landClaimPlugin.config.menus;

import eu.okaeri.configs.OkaeriConfig;
import eu.okaeri.configs.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

@Header("AllyPremissions GUI Configuration")
@Header("Materials must be valid Bukkit Material enum names.")
@Header("Names and lore support MiniMessage formatting (e.g., <red>Test</red>, <gradient:blue:aqua>Gradient</gradient>)")
public class AllyPremissionsConfig extends OkaeriConfig {

        public String title = "Ally Premissions";

        @Comment("UI border framing")
        public ItemConfig frame = new ItemConfig("WHITE_STAINED_GLASS_PANE", " ", List.of());

        @Comment("Navigation background")
        public ItemConfig navFill = new ItemConfig("GRAY_STAINED_GLASS_PANE", " ", List.of());

        @Comment("Information Button")
        public ItemConfig info = new ItemConfig(
                        "NETHER_STAR",
                        "<yellow><bold>Permission Info",
                        List.of("<gray>Toggle permissions for this allied claim."));

        @Comment("Previous Page Button")
        public ItemConfig previousPage = new ItemConfig(
                        "LIGHT_BLUE_CANDLE",
                        "<aqua>Previous Page",
                        List.of("<gray>Go to the previous page."));

        @Comment("Next Page Button")
        public ItemConfig nextPage = new ItemConfig(
                        "LIME_CANDLE",
                        "<green>Next Page",
                        List.of("<gray>Go to the next page."));

        @Comment("Return to previous menu")
        public ItemConfig back = new ItemConfig(
                        "SPECTRAL_ARROW",
                        "<yellow>Back",
                        List.of("<gray>Return to Ally Control Panel"));

        @Comment("Text added to lore when a flag is enabled for this ally")
        public String enabledStatus = "<green>Enabled";

        @Comment("Text added to lore when a flag is disabled for this ally")
        public String disabledStatus = "<red>Disabled";

        @Comment("List of configurable ally flags (matching real protection listener flag IDs).")
        public Map<String, ItemConfig> flags = new LinkedHashMap<>() {
                {
                        // Block Flags
                        put("BLOCK_BREAK", new ItemConfig("IRON_PICKAXE", "<gold>Block Break",
                                        List.of("<gray>Allow allies to break blocks.")));
                        put("BLOCK_PLACE", new ItemConfig("BRICK", "<gold>Block Place",
                                        List.of("<gray>Allow allies to place blocks.")));
                        put("BLOCK_IGNITE", new ItemConfig("FLINT_AND_STEEL", "<gold>Block Ignite",
                                        List.of("<gray>Allow allies to ignite blocks.")));
                        put("USE_BUCKETS", new ItemConfig("WATER_BUCKET", "<gold>Use Buckets",
                                        List.of("<gray>Allow allies to use buckets.")));
                        put("USE_FERTILIZER", new ItemConfig("BONE_MEAL", "<gold>Use Fertilizer",
                                        List.of("<gray>Allow allies to use bone meal.")));
                        put("MODIFY_SIGNS", new ItemConfig("OAK_SIGN", "<gold>Modify Signs",
                                        List.of("<gray>Allow allies to edit signs.")));
                        put("TRAMPLE_CROPS", new ItemConfig("WHEAT", "<gold>Trample Crops",
                                        List.of("<gray>Allow allies to trample crops.")));

                        // Interaction Flags
                        put("USE_DOORS", new ItemConfig("OAK_DOOR", "<gold>Use Doors",
                                        List.of("<gray>Allow allies to open doors.")));
                        put("USE_TRAPDOORS", new ItemConfig("OAK_TRAPDOOR", "<gold>Use Trapdoors",
                                        List.of("<gray>Allow allies to open trapdoors.")));
                        put("USE_FENCE_GATES", new ItemConfig("OAK_FENCE_GATE", "<gold>Use Fence Gates",
                                        List.of("<gray>Allow allies to open fence gates.")));
                        put("USE_CONTAINERS", new ItemConfig("CHEST", "<gold>Use Containers",
                                        List.of("<gray>Allow allies to open chests, barrels, etc.")));
                        put("USE_WORKSTATIONS", new ItemConfig("CRAFTING_TABLE", "<gold>Use Workstations",
                                        List.of("<gray>Allow allies to use crafting tables, anvils, etc.")));
                        put("USE_BEDS", new ItemConfig("RED_BED", "<gold>Use Beds",
                                        List.of("<gray>Allow allies to sleep in beds.")));
                        put("USE_REDSTONE", new ItemConfig("LEVER", "<gold>Use Redstone",
                                        List.of("<gray>Allow allies to use levers, buttons, etc.")));
                        put("USE_LECTERNS", new ItemConfig("LECTERN", "<gold>Use Lecterns",
                                        List.of("<gray>Allow allies to read lecterns.")));
                        put("USE_BELLS", new ItemConfig("BELL", "<gold>Use Bells",
                                        List.of("<gray>Allow allies to ring bells.")));

                        // Entity Flags
                        put("DAMAGE_ANIMALS", new ItemConfig("PORKCHOP", "<gold>Damage Animals",
                                        List.of("<gray>Allow allies to hurt animals.")));
                        put("DAMAGE_MONSTERS", new ItemConfig("ZOMBIE_HEAD", "<gold>Damage Monsters",
                                        List.of("<gray>Allow allies to hurt monsters.")));
                        put("BREED_ANIMALS", new ItemConfig("WHEAT", "<gold>Breed Animals",
                                        List.of("<gray>Allow allies to breed animals.")));
                        put("SHEAR_ENTITIES", new ItemConfig("SHEARS", "<gold>Shear Entities",
                                        List.of("<gray>Allow allies to shear entities.")));
                        put("TRADE_VILLAGERS", new ItemConfig("EMERALD", "<gold>Trade with Villagers",
                                        List.of("<gray>Allow allies to trade with villagers.")));
                        put("FEED_ANIMALS", new ItemConfig("GOLDEN_CARROT", "<gold>Feed Animals",
                                        List.of("<gray>Allow allies to feed animals.")));
                        put("LEASH_ENTITIES", new ItemConfig("LEAD", "<gold>Leash Entities",
                                        List.of("<gray>Allow allies to leash entities.")));
                        put("MODIFY_ARMOR_STANDS", new ItemConfig("ARMOR_STAND", "<gold>Modify Armor Stands",
                                        List.of("<gray>Allow allies to interact with armor stands.")));
                        put("MODIFY_ITEM_FRAMES", new ItemConfig("ITEM_FRAME", "<gold>Modify Item Frames",
                                        List.of("<gray>Allow allies to interact with item frames.")));

                        // Vehicle & Item Flags
                        put("RIDE_VEHICLES", new ItemConfig("MINECART", "<gold>Ride Vehicles",
                                        List.of("<gray>Allow allies to ride boats and minecarts.")));
                        put("MOUNT_ANIMALS", new ItemConfig("SADDLE", "<gold>Mount Animals",
                                        List.of("<gray>Allow allies to mount horses, pigs, etc.")));
                        put("PLACE_VEHICLES", new ItemConfig("OAK_BOAT", "<gold>Place Vehicles",
                                        List.of("<gray>Allow allies to place boats and minecarts.")));
                        put("DESTROY_VEHICLES", new ItemConfig("GOLDEN_SWORD", "<gold>Destroy Vehicles",
                                        List.of("<gray>Allow allies to break boats and minecarts.")));
                        put("USE_ENDER_PEARLS", new ItemConfig("ENDER_PEARL", "<gold>Use Ender Pearls",
                                        List.of("<gray>Allow allies to throw ender pearls.")));
                        put("USE_CHORUS_FRUIT", new ItemConfig("CHORUS_FRUIT", "<gold>Use Chorus Fruit",
                                        List.of("<gray>Allow allies to eat chorus fruit.")));
                        put("PICKUP_ITEMS", new ItemConfig("DIAMOND", "<gold>Pickup Items",
                                        List.of("<gray>Allow allies to pick up dropped items.")));
                        put("DROP_ITEMS", new ItemConfig("ROTTEN_FLESH", "<gold>Drop Items",
                                        List.of("<gray>Allow allies to drop items.")));
                        put("USE_FARMER", new ItemConfig("HAY_BLOCK", "<gold>Use Farmer",
                                        List.of("<gray>Allow allies to open the Farmer storage.")));
                }
        };

        public static class ItemConfig extends OkaeriConfig {
                public String material;
                public String name;
                public List<String> lore;

                public ItemConfig() {
                } // For Okaeri to instantiate

                public ItemConfig(String material, String name, List<String> lore) {
                        this.material = material;
                        this.name = name;
                        this.lore = lore;
                }
        }
}
