package org.ayosynk.landClaimPlugin.managers;

import eu.okaeri.configs.yaml.bukkit.YamlBukkitConfigurer;
import eu.okaeri.configs.yaml.bukkit.serdes.SerdesBukkit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.config.MessagesConfig;
import org.ayosynk.landClaimPlugin.config.PluginConfig;
import org.ayosynk.landClaimPlugin.config.menus.MainMenuConfig;
import org.ayosynk.landClaimPlugin.config.menus.ClaimSettingsConfig;
import org.ayosynk.landClaimPlugin.config.menus.VisitorSettingsConfig;
import org.ayosynk.landClaimPlugin.config.menus.TrustManagementConfig;
import org.ayosynk.landClaimPlugin.config.menus.PlayerTrustPermissionConfig;
import org.ayosynk.landClaimPlugin.config.menus.MemberManagementConfig;
import org.ayosynk.landClaimPlugin.config.menus.PlayerControlPanelConfig;
import org.ayosynk.landClaimPlugin.config.menus.RoleSelectionConfig;
import org.ayosynk.landClaimPlugin.config.menus.WarpManagementConfig;
import org.ayosynk.landClaimPlugin.config.menus.WarpControlPanelConfig;
import org.ayosynk.landClaimPlugin.config.menus.WarpChangeIconConfig;
import org.ayosynk.landClaimPlugin.config.menus.PublicWarpsConfig;
import org.ayosynk.landClaimPlugin.config.menus.AllyManagementConfig;
import org.ayosynk.landClaimPlugin.config.menus.AllyControlPanelConfig;
import org.ayosynk.landClaimPlugin.config.menus.AllyPremissionsConfig;
import org.ayosynk.landClaimPlugin.config.menus.RoleManagementConfig;
import org.ayosynk.landClaimPlugin.config.menus.RoleSetupConfig;
import org.ayosynk.landClaimPlugin.config.menus.RoleEditConfig;
import org.ayosynk.landClaimPlugin.config.menus.TitleSettingsConfig;
import org.ayosynk.landClaimPlugin.config.menus.OnlinePlayerSelectorConfig;
import org.ayosynk.landClaimPlugin.config.menus.ProfileSelectorConfig;
import org.ayosynk.landClaimPlugin.config.menus.RenameClaimConfig;
import org.ayosynk.landClaimPlugin.config.menus.ChangeClaimColorConfig;
import org.ayosynk.landClaimPlugin.config.menus.ClaimStoneConfig;
import org.ayosynk.landClaimPlugin.config.menus.FarmerConfig;
import java.io.File;
import java.util.List;

public class ConfigManager {
    private final LandClaimPlugin plugin;

    private PluginConfig pluginConfig;
    private MessagesConfig messagesConfig;
    private MainMenuConfig mainMenuConfig;
    private ClaimSettingsConfig claimSettingsConfig;
    private VisitorSettingsConfig visitorSettingsConfig;
    private TrustManagementConfig trustManagementConfig;
    private PlayerTrustPermissionConfig playerTrustPermissionConfig;
    private MemberManagementConfig memberManagementConfig;
    private PlayerControlPanelConfig playerControlPanelConfig;
    private RoleSelectionConfig roleSelectionConfig;
    private WarpManagementConfig warpManagementConfig;
    private WarpControlPanelConfig warpControlPanelConfig;
    private WarpChangeIconConfig warpChangeIconConfig;
    private PublicWarpsConfig publicWarpsConfig;
    private AllyManagementConfig allyManagementConfig;
    private AllyControlPanelConfig allyControlPanelConfig;
    private AllyPremissionsConfig allyPremissionsConfig;
    private RoleManagementConfig roleManagementConfig;
    private RoleSetupConfig roleSetupConfig;
    private TitleSettingsConfig titleSettingsConfig;
    private RenameClaimConfig renameClaimConfig;
    private ChangeClaimColorConfig changeClaimColorConfig;
    private RoleEditConfig roleEditConfig;
    private OnlinePlayerSelectorConfig onlinePlayerSelectorConfig;
    private ProfileSelectorConfig profileSelectorConfig;
    private ClaimStoneConfig claimStoneConfig;
    private FarmerConfig farmerConfig;

    private List<String> blockedCommands = List.of();
    private List<String> blockedWorlds = List.of();
    private final java.util.Set<String> bannedClaimNames = new java.util.concurrent.ConcurrentHashMap<String, Boolean>().keySet(Boolean.TRUE);
    private final java.util.Set<String> defaultVisitorFlags = new java.util.concurrent.ConcurrentHashMap<String, Boolean>().keySet(Boolean.TRUE);

    public ConfigManager(LandClaimPlugin plugin) {
        this.plugin = plugin;
        loadConfigs();
    }

    @SuppressWarnings("deprecation")
    private void loadConfigs() {
        this.pluginConfig = eu.okaeri.configs.ConfigManager.create(PluginConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "config.yml"));
            it.saveDefaults();
            it.load(true);
        });
        
        // Validate configuration
        java.util.List<String> configErrors = pluginConfig.validateConfig();
        if (!configErrors.isEmpty()) {
            plugin.getLogger().warning("Configuration validation found " + configErrors.size() + " issue(s):");
            for (String error : configErrors) {
                plugin.getLogger().warning("  - " + error);
            }
            plugin.getLogger().warning("Please fix the configuration errors in config.yml.");
        }

        loadMessagesConfig();

        this.mainMenuConfig = eu.okaeri.configs.ConfigManager.create(MainMenuConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/mainmenu.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.profileSelectorConfig = eu.okaeri.configs.ConfigManager.create(ProfileSelectorConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/profile-selector.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.claimSettingsConfig = eu.okaeri.configs.ConfigManager.create(ClaimSettingsConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/ClaimSettings.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.visitorSettingsConfig = eu.okaeri.configs.ConfigManager.create(VisitorSettingsConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/VisitorSettings.yml"));
            it.saveDefaults();
            it.load(true);
        });

        // Ensure new flags exist to fix backward compatibility for servers updating from older versions
        boolean changed = false;
        if (!visitorSettingsConfig.flags.containsKey("CLAIM_LAND")) {
            visitorSettingsConfig.flags.put("CLAIM_LAND", new VisitorSettingsConfig.ItemConfig("GOLDEN_SHOVEL", "<yellow>Claim Land", java.util.List.of("<gray>Allow claiming land on behalf of owner.")));
            changed = true;
        }
        if (!visitorSettingsConfig.flags.containsKey("ADMIN_MENU")) {
            visitorSettingsConfig.flags.put("ADMIN_MENU", new VisitorSettingsConfig.ItemConfig("COMMAND_BLOCK", "<gold>Admin Menu Access", java.util.List.of("<gray>Allow members to open the /claim menu.", "<gray>Does not allow abandoning the claim.")));
            changed = true;
        }
        if (!visitorSettingsConfig.flags.containsKey("MANAGE_SETTINGS")) {
            visitorSettingsConfig.flags.put("MANAGE_SETTINGS", new VisitorSettingsConfig.ItemConfig("COMPARATOR", "<yellow>Manage Settings", java.util.List.of("<gray>Allow changing claim settings (PvP, Color, Toggles).")));
            changed = true;
        }
        if (!visitorSettingsConfig.flags.containsKey("MANAGE_MEMBERS")) {
            visitorSettingsConfig.flags.put("MANAGE_MEMBERS", new VisitorSettingsConfig.ItemConfig("PLAYER_HEAD", "<yellow>Manage Members", java.util.List.of("<gray>Allow adding/removing members and trusted players.")));
            changed = true;
        }
        if (!visitorSettingsConfig.flags.containsKey("MANAGE_ROLES")) {
            visitorSettingsConfig.flags.put("MANAGE_ROLES", new VisitorSettingsConfig.ItemConfig("WRITABLE_BOOK", "<yellow>Manage Roles", java.util.List.of("<gray>Allow creating, editing, and deleting roles.")));
            changed = true;
        }
        if (!visitorSettingsConfig.flags.containsKey("USE_FARMER")) {
            visitorSettingsConfig.flags.put("USE_FARMER", new VisitorSettingsConfig.ItemConfig("HAY_BLOCK", "<gold>Use Farmer", java.util.List.of("<gray>Allow opening the Farmer storage and withdrawing items.")));
            changed = true;
        }
        if (!visitorSettingsConfig.flags.containsKey("MANAGE_FARMER")) {
            visitorSettingsConfig.flags.put("MANAGE_FARMER", new VisitorSettingsConfig.ItemConfig("GOLDEN_HOE", "<gold>Manage Farmer", java.util.List.of("<gray>Allow toggling, moving, purchasing, and upgrading the Farmer.")));
            changed = true;
        }

        if (changed) {
            visitorSettingsConfig.save();
        }

        this.trustManagementConfig = eu.okaeri.configs.ConfigManager.create(TrustManagementConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/TrustManagement.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.playerTrustPermissionConfig = eu.okaeri.configs.ConfigManager.create(PlayerTrustPermissionConfig.class,
                (it) -> {
                    it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
                    it.withBindFile(new File(plugin.getDataFolder(), "menus/PlayerTrustPermission.yml"));
                    it.saveDefaults();
                    it.load(true);
                });

        this.memberManagementConfig = eu.okaeri.configs.ConfigManager.create(MemberManagementConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/MemberManagement.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.playerControlPanelConfig = eu.okaeri.configs.ConfigManager.create(PlayerControlPanelConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/PlayerControlPanel.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.roleSelectionConfig = eu.okaeri.configs.ConfigManager.create(RoleSelectionConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/RoleSelection.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.warpManagementConfig = eu.okaeri.configs.ConfigManager.create(WarpManagementConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/WarpManagement.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.warpControlPanelConfig = eu.okaeri.configs.ConfigManager.create(WarpControlPanelConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/WarpControlPanel.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.warpChangeIconConfig = eu.okaeri.configs.ConfigManager.create(WarpChangeIconConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/WarpChangeIcon.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.publicWarpsConfig = eu.okaeri.configs.ConfigManager.create(PublicWarpsConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/PublicWarps.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.allyManagementConfig = eu.okaeri.configs.ConfigManager.create(AllyManagementConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/AllyManagement.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.allyControlPanelConfig = eu.okaeri.configs.ConfigManager.create(AllyControlPanelConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/AllyControlPanel.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.allyPremissionsConfig = eu.okaeri.configs.ConfigManager.create(AllyPremissionsConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/AllyPremissions.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.roleManagementConfig = eu.okaeri.configs.ConfigManager.create(RoleManagementConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/RoleManagement.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.roleSetupConfig = eu.okaeri.configs.ConfigManager.create(RoleSetupConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/RoleSetup.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.titleSettingsConfig = eu.okaeri.configs.ConfigManager.create(TitleSettingsConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/TitleSettings.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.renameClaimConfig = eu.okaeri.configs.ConfigManager.create(RenameClaimConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/RenameClaim.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.changeClaimColorConfig = eu.okaeri.configs.ConfigManager.create(ChangeClaimColorConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/ChangeClaimColor.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.roleEditConfig = eu.okaeri.configs.ConfigManager.create(RoleEditConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/RoleEdit.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.onlinePlayerSelectorConfig = eu.okaeri.configs.ConfigManager.create(OnlinePlayerSelectorConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/OnlinePlayerSelector.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.claimStoneConfig = eu.okaeri.configs.ConfigManager.create(ClaimStoneConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/ClaimStone.yml"));
            it.saveDefaults();
            it.load(true);
        });

        this.farmerConfig = eu.okaeri.configs.ConfigManager.create(FarmerConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(new File(plugin.getDataFolder(), "menus/Farmer.yml"));
            it.saveDefaults();
            it.load(true);
        });

        blockedCommands = pluginConfig.blockCmd.stream().map(s -> s.toLowerCase(java.util.Locale.ROOT)).toList();
        blockedWorlds = pluginConfig.blockWorld.stream().map(s -> s.toLowerCase(java.util.Locale.ROOT)).toList();
        loadBannedWords();
        loadDefaultVisitorFlags();
    }

    private void loadMessagesConfig() {
        String lang = (pluginConfig.language == null || pluginConfig.language.isBlank())
                ? "en-US"
                : pluginConfig.language.replaceAll("[^a-zA-Z0-9_-]", "");
        if (lang.isEmpty()) {
            lang = "en-US";
        }
        String resourcePath = "locales/messages_" + lang + ".yml";
        File localeFile = new File(plugin.getDataFolder(), resourcePath);
        if (!localeFile.exists() && plugin.getResource(resourcePath) != null) {
            plugin.saveResource(resourcePath, false);
        }
        this.messagesConfig = eu.okaeri.configs.ConfigManager.create(MessagesConfig.class, (it) -> {
            it.withConfigurer(new YamlBukkitConfigurer(), new SerdesBukkit());
            it.withBindFile(localeFile);
            it.saveDefaults();
            it.load(true);
        });
    }

    public void reloadMainConfig() {
        pluginConfig.load();
        loadMessagesConfig();
        mainMenuConfig.load();
        profileSelectorConfig.load();
        claimSettingsConfig.load();
        visitorSettingsConfig.load();
        trustManagementConfig.load();
        playerTrustPermissionConfig.load();
        memberManagementConfig.load();
        playerControlPanelConfig.load();
        roleSelectionConfig.load();
        warpManagementConfig.load();
        warpControlPanelConfig.load();
        warpChangeIconConfig.load();
        publicWarpsConfig.load();
        allyManagementConfig.load();
        allyControlPanelConfig.load();
        allyPremissionsConfig.load();
        roleManagementConfig.load();
        roleSetupConfig.load();
        titleSettingsConfig.load();
        renameClaimConfig.load();
        changeClaimColorConfig.load();
        roleEditConfig.load();
        onlinePlayerSelectorConfig.load();
        claimStoneConfig.load();
        farmerConfig.load();

        blockedCommands = pluginConfig.blockCmd.stream().map(s -> s.toLowerCase(java.util.Locale.ROOT)).toList();
        blockedWorlds = pluginConfig.blockWorld.stream().map(s -> s.toLowerCase(java.util.Locale.ROOT)).toList();
        loadBannedWords();
        loadDefaultVisitorFlags();
    }

    public PluginConfig getPluginConfig() {
        return pluginConfig;
    }

    public MessagesConfig getMessagesConfig() {
        return messagesConfig;
    }

    public MainMenuConfig getMainMenuConfig() {
        return mainMenuConfig;
    }

    public ClaimSettingsConfig getClaimSettingsConfig() {
        return claimSettingsConfig;
    }

    public ClaimStoneConfig getClaimStoneConfig() {
        return claimStoneConfig;
    }

    public FarmerConfig getFarmerConfig() {
        return farmerConfig;
    }

    public VisitorSettingsConfig getVisitorSettingsConfig() {
        return visitorSettingsConfig;
    }

    public TrustManagementConfig getTrustManagementConfig() {
        return trustManagementConfig;
    }

    public PlayerTrustPermissionConfig getPlayerTrustPermissionConfig() {
        return playerTrustPermissionConfig;
    }

    public MemberManagementConfig getMemberManagementConfig() {
        return memberManagementConfig;
    }

    public PlayerControlPanelConfig getPlayerControlPanelConfig() {
        return playerControlPanelConfig;
    }

    public RoleSelectionConfig getRoleSelectionConfig() {
        return roleSelectionConfig;
    }

    public WarpManagementConfig getWarpManagementConfig() {
        return warpManagementConfig;
    }

    public WarpControlPanelConfig getWarpControlPanelConfig() {
        return warpControlPanelConfig;
    }

    public WarpChangeIconConfig getWarpChangeIconConfig() {
        return warpChangeIconConfig;
    }

    public PublicWarpsConfig getPublicWarpsConfig() {
        return publicWarpsConfig;
    }

    public AllyManagementConfig getAllyManagementConfig() {
        return allyManagementConfig;
    }

    public AllyControlPanelConfig getAllyControlPanelConfig() {
        return allyControlPanelConfig;
    }

    public AllyPremissionsConfig getAllyPremissionsConfig() {
        return allyPremissionsConfig;
    }

    public RoleManagementConfig getRoleManagementConfig() {
        return roleManagementConfig;
    }

    public RoleSetupConfig getRoleSetupConfig() {
        return roleSetupConfig;
    }

    public TitleSettingsConfig getTitleSettingsConfig() {
        return titleSettingsConfig;
    }

    public RenameClaimConfig getRenameClaimConfig() {
        return renameClaimConfig;
    }

    public int getMaxMemberships() {
        return pluginConfig.maxMemberships;
    }

    public ChangeClaimColorConfig getChangeClaimColorConfig() {
        return changeClaimColorConfig;
    }

    public ProfileSelectorConfig getProfileSelectorConfig() {
        return profileSelectorConfig;
    }

    public RoleEditConfig getRoleEditConfig() {
        return roleEditConfig;
    }

    public OnlinePlayerSelectorConfig getOnlinePlayerSelectorConfig() {
        return onlinePlayerSelectorConfig;
    }

    // --- Legacy wrapper methods to bridge until other classes are transformed ---

    public boolean requireConnectedClaims() {
        return pluginConfig.requireConnectedClaims;
    }

    public boolean allowDiagonalConnections() {
        return pluginConfig.allowDiagonalConnections;
    }

    public boolean isWorldBlocked(String worldName) {
        return worldName != null && blockedWorlds.contains(worldName.toLowerCase(java.util.Locale.ROOT));
    }

    public List<String> getBlockedCommands() {
        return blockedCommands;
    }

    public List<String> getBlockedWorlds() {
        return blockedWorlds;
    }

    public boolean isMultiProfilesEnabled() {
        return pluginConfig.multiProfilesEnabled;
    }

    public int getMaxProfilesPerPlayer() {
        return pluginConfig.maxProfilesPerPlayer;
    }

    public int getUnstuckCooldown() {
        return pluginConfig.cooldownUnstuck;
    }

    public int getWorldGuardGap() {
        return pluginConfig.worldguardGap;
    }

    public int getMinClaimGap() {
        return pluginConfig.minClaimGap;
    }

    public boolean useSeparatePremission() {
        return pluginConfig.useSeparatePremission;
    }

    public String getDefaultVisualizationMode() {
        return "OFF";
    }

    public boolean isActionBarEnabled() {
        return pluginConfig.actionbarEnabled;
    }

    public int getActionBarUpdateInterval() {
        return pluginConfig.actionbarUpdateInterval;
    }

    public boolean isClaimChatNotificationsEnabled() {
        return pluginConfig.claimChatNotifications;
    }

    public boolean isVisitorSettingsLocked() {
        return pluginConfig.visitorSettings != null && pluginConfig.visitorSettings.locked;
    }

    public boolean hasDefaultVisitorFlag(String flag) {
        if (flag == null) return false;
        return defaultVisitorFlags.contains(flag.toUpperCase(java.util.Locale.ROOT));
    }

    public java.util.Set<String> getDefaultVisitorFlags() {
        return java.util.Collections.unmodifiableSet(defaultVisitorFlags);
    }

    private void loadDefaultVisitorFlags() {
        defaultVisitorFlags.clear();
        if (pluginConfig.visitorSettings != null && pluginConfig.visitorSettings.defaultFlags != null) {
            for (String flag : pluginConfig.visitorSettings.defaultFlags) {
                if (flag != null && !flag.isBlank()) {
                    defaultVisitorFlags.add(flag.trim().toUpperCase(java.util.Locale.ROOT));
                }
            }
        }
    }

    // --- MiniMessage formatting ---

    public String getMessage(String key, String... replacements) {
        String template = getRawMessageString(key);
        for (int i = 0; i < replacements.length; i += 2) {
            String placeholder = replacements[i];
            String value = replacements[i + 1];
            template = template.replace(placeholder, value);
            
            // Support alternate bracket style if placeholder starts with < or {
            if (placeholder.startsWith("<") && placeholder.endsWith(">")) {
                String alt = "{" + placeholder.substring(1, placeholder.length() - 1) + "}";
                template = template.replace(alt, value);
            } else if (placeholder.startsWith("{") && placeholder.endsWith("}")) {
                String alt = "<" + placeholder.substring(1, placeholder.length() - 1) + ">";
                template = template.replace(alt, value);
            }
        }
        Component comp = MiniMessage.miniMessage().deserialize(pluginConfig.prefix + template);
        return LegacyComponentSerializer.legacySection().serialize(comp);
    }

    public String getRawMessage(String key, String... replacements) {
        String template = getRawMessageString(key);
        for (int i = 0; i < replacements.length; i += 2) {
            String placeholder = replacements[i];
            String value = replacements[i + 1];
            template = template.replace(placeholder, value);

            // Support alternate bracket style
            if (placeholder.startsWith("<") && placeholder.endsWith(">")) {
                String alt = "{" + placeholder.substring(1, placeholder.length() - 1) + "}";
                template = template.replace(alt, value);
            } else if (placeholder.startsWith("{") && placeholder.endsWith("}")) {
                String alt = "<" + placeholder.substring(1, placeholder.length() - 1) + ">";
                template = template.replace(alt, value);
            }
        }
        Component comp = MiniMessage.miniMessage().deserialize(template);
        return LegacyComponentSerializer.legacySection().serialize(comp);
    }

    public String getActionBarMessage(String key) {
        return getRawMessageString(key);
    }

    private final java.util.Map<String, java.lang.reflect.Field> messageFieldCache = new java.util.concurrent.ConcurrentHashMap<>();

    private String getRawMessageString(String key) {
        if (key == null || messagesConfig == null) {
            return "<red>Message not found: " + key;
        }
        try {
            java.lang.reflect.Field field = messageFieldCache.computeIfAbsent(key, k -> {
                String camelCaseKey = k;
                if (k.contains("-")) {
                    StringBuilder sb = new StringBuilder(k.length());
                    boolean nextUpper = false;
                    for (int i = 0; i < k.length(); i++) {
                        char c = k.charAt(i);
                        if (c == '-') {
                            nextUpper = true;
                        } else if (nextUpper) {
                            sb.append(Character.toUpperCase(c));
                            nextUpper = false;
                        } else {
                            sb.append(c);
                        }
                    }
                    camelCaseKey = sb.toString();
                }
                try {
                    return messagesConfig.getClass().getField(camelCaseKey);
                } catch (NoSuchFieldException e) {
                    return null;
                }
            });
            if (field == null) {
                return "<red>Message not found: " + key;
            }
            Object val = field.get(messagesConfig);
            return val != null ? (String) val : "<red>Message not found: " + key;
        } catch (Exception e) {
            return "<red>Message not found: " + key;
        }
    }

    public void loadBannedWords() {
        bannedClaimNames.clear();
        String fileName = pluginConfig.bannedClaimNamesFile;
        if (fileName == null || fileName.isEmpty()) {
            fileName = "banned-claim-name.txt";
        }
        File file = new File(plugin.getDataFolder(), fileName);
        if (!file.exists()) {
            try {
                if (!file.getParentFile().exists()) {
                    file.getParentFile().mkdirs();
                }
                java.nio.file.Files.write(file.toPath(), java.util.List.of(
                    "# LandClaimPlugin - Banned Claim Names",
                    "# Add words or phrases (one per line) that cannot be used in claim profile names.",
                    "# Any claim name containing these words (case-insensitive) will be rejected.",
                    "# Empty lines and lines starting with '#' are ignored.",
                    "",
                    "slur1",
                    "slur2",
                    "offensiveword1",
                    "offensiveword2",
                    "badword"
                ));
            } catch (java.io.IOException e) {
                plugin.getLogger().severe("Failed to create default " + fileName + ": " + e.getMessage());
            }
        }

        if (file.exists()) {
            try {
                java.util.List<String> lines = java.nio.file.Files.readAllLines(file.toPath());
                for (String line : lines) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    bannedClaimNames.add(line.toLowerCase(java.util.Locale.ROOT));
                }
                plugin.getLogger().info("Loaded " + bannedClaimNames.size() + " banned claim name words from " + fileName);
            } catch (java.io.IOException e) {
                plugin.getLogger().severe("Failed to read " + fileName + ": " + e.getMessage());
            }
        }
    }

    public boolean isBannedClaimName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        for (String banned : bannedClaimNames) {
            if (lower.contains(banned)) {
                return true;
            }
        }
        return false;
    }
}