package org.ayosynk.landClaimPlugin.models;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A single global claim profile per player.
 * All claimed land, permissions, roles, trusted players, and visitor flags
 * are attached to this profile. A player may own at most one ClaimProfile.
 */
public class ClaimProfile {
    // Use UUID based on namespace to guarantee no collision with real player UUIDs
    public static final UUID ADMIN_PROFILE_ID = UUID.nameUUIDFromBytes("landclaim.admin.profile".getBytes(java.nio.charset.StandardCharsets.UTF_8));

    private final UUID profileId; // The unique ID of the profile (maps to owner_id in DB for backwards compatibility)
    private UUID realOwnerId; // The actual player UUID who owns the profile
    private String name;
    private String ownerAlias;

    private final Set<ChunkPosition> ownedChunks = ConcurrentHashMap.newKeySet();
    private final Set<String> visitorFlags = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Set<String>> trustedPlayerFlags = new ConcurrentHashMap<>();
    private final Map<String, Role> roles = new ConcurrentHashMap<>();
    private final Map<UUID, String> memberRoles = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> allyFlags = new ConcurrentHashMap<>();
    private final Set<UUID> bannedPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> bannedAtTimestamps = new ConcurrentHashMap<>();
    private final Map<String, Warp> warps = new ConcurrentHashMap<>();
    private String claimColor; // Hex color string, e.g. "#00FF00", nullable (falls back to default)
    private String visualizationMode = "DISPLAY_ENTITY"; // "DISPLAY_ENTITY" or "PARTICLE"

    // Title settings
    private boolean enterTitleEnabled = false;
    private String enterTitle = "<gold>Entering <owner>'s Claim";
    private String enterTitleMode = "TITLE"; // "TITLE" or "SUBTITLE"
    private String leaveTitle = "<yellow>Leaving <owner>'s Claim";
    private String leaveTitleMode = "SUBTITLE"; // "TITLE" or "SUBTITLE"

    // PvP settings
    private boolean pvpEnabled = false;
    private long pvpTimerEnd = 0L;

    // Bonus slots from purchasing
    private int bonusRoleSlots = 0;
    private int bonusMemberSlots = 0;
    private int bonusWarpSlots = 0;

    // Claim Stone settings
    private String claimStoneWorld;
    private int claimStoneX;
    private int claimStoneY;
    private int claimStoneZ;
    private String claimStoneMaterial = "LODESTONE";

    public ClaimProfile(UUID profileId, UUID realOwnerId, String name) {
        this.profileId = profileId;
        this.realOwnerId = realOwnerId;
        this.name = name;
        setupDefaultVisitorFlags();
        setupDefaultRoles();
    }

    public ClaimProfile(UUID ownerId, String name) {
        this.profileId = ownerId;
        this.realOwnerId = ownerId;
        this.name = name;
        setupDefaultVisitorFlags();
        setupDefaultRoles();
    }

    private void setupDefaultVisitorFlags() {
        org.ayosynk.landClaimPlugin.LandClaimPlugin plugin = org.ayosynk.landClaimPlugin.LandClaimPlugin.getInstance();
        if (plugin != null && plugin.getConfigManager() != null) {
            this.visitorFlags.addAll(plugin.getConfigManager().getDefaultVisitorFlags());
        } else {
            this.visitorFlags.add("DAMAGE_MONSTERS");
        }
    }

    private void setupDefaultRoles() {
        // Default Member Role (Basic Interact)
        Role memberRole = new Role(UUID.randomUUID(), this.profileId, "Member", 100);
        memberRole.addFlag("USE_DOORS");
        memberRole.addFlag("USE_TRAPDOORS");
        memberRole.addFlag("USE_FENCE_GATES");
        memberRole.addFlag("USE_CONTAINERS");
        memberRole.addFlag("USE_WORKSTATIONS");
        memberRole.addFlag("USE_BEDS");
        memberRole.addFlag("USE_REDSTONE");
        memberRole.addFlag("USE_LECTERNS");
        memberRole.addFlag("USE_BELLS");
        memberRole.addFlag("DAMAGE_MONSTERS");
        memberRole.addFlag("DAMAGE_ANIMALS");
        memberRole.addFlag("TRADE_VILLAGERS");
        memberRole.addFlag("RIDE_VEHICLES");
        memberRole.addFlag("MOUNT_ANIMALS");
        memberRole.addFlag("USE_ENDER_PEARLS");
        memberRole.addFlag("USE_CHORUS_FRUIT");
        memberRole.addFlag("PICKUP_ITEMS");
        memberRole.addFlag("DROP_ITEMS");
        memberRole.addFlag("USE_FARMER");
        this.roles.put(memberRole.getName().toLowerCase(Locale.ROOT), memberRole);

        // Default CoOwner Role (All Permissions)
        Role coOwnerRole = new Role(UUID.randomUUID(), this.profileId, "CoOwner", 10);
        coOwnerRole.addFlag("BLOCK_BREAK");
        coOwnerRole.addFlag("BLOCK_PLACE");
        coOwnerRole.addFlag("BLOCK_IGNITE");
        coOwnerRole.addFlag("USE_BUCKETS");
        coOwnerRole.addFlag("USE_FERTILIZER");
        coOwnerRole.addFlag("MODIFY_SIGNS");
        coOwnerRole.addFlag("TRAMPLE_CROPS");
        coOwnerRole.addFlag("USE_DOORS");
        coOwnerRole.addFlag("USE_TRAPDOORS");
        coOwnerRole.addFlag("USE_FENCE_GATES");
        coOwnerRole.addFlag("USE_CONTAINERS");
        coOwnerRole.addFlag("USE_WORKSTATIONS");
        coOwnerRole.addFlag("USE_BEDS");
        coOwnerRole.addFlag("USE_REDSTONE");
        coOwnerRole.addFlag("USE_LECTERNS");
        coOwnerRole.addFlag("USE_BELLS");
        coOwnerRole.addFlag("DAMAGE_ANIMALS");
        coOwnerRole.addFlag("DAMAGE_MONSTERS");
        coOwnerRole.addFlag("BREED_ANIMALS");
        coOwnerRole.addFlag("SHEAR_ENTITIES");
        coOwnerRole.addFlag("TRADE_VILLAGERS");
        coOwnerRole.addFlag("FEED_ANIMALS");
        coOwnerRole.addFlag("LEASH_ENTITIES");
        coOwnerRole.addFlag("MODIFY_ARMOR_STANDS");
        coOwnerRole.addFlag("MODIFY_ITEM_FRAMES");
        coOwnerRole.addFlag("RIDE_VEHICLES");
        coOwnerRole.addFlag("MOUNT_ANIMALS");
        coOwnerRole.addFlag("PLACE_VEHICLES");
        coOwnerRole.addFlag("DESTROY_VEHICLES");
        coOwnerRole.addFlag("USE_ENDER_PEARLS");
        coOwnerRole.addFlag("USE_CHORUS_FRUIT");
        coOwnerRole.addFlag("PICKUP_ITEMS");
        coOwnerRole.addFlag("DROP_ITEMS");
        coOwnerRole.addFlag("CLAIM_LAND");
        coOwnerRole.addFlag("MANAGE_MEMBERS");
        coOwnerRole.addFlag("MANAGE_ROLES");
        coOwnerRole.addFlag("MANAGE_SETTINGS");
        coOwnerRole.addFlag("ADMIN_MENU");
        coOwnerRole.addFlag("WARP_MANAGE");
        coOwnerRole.addFlag("USE_FARMER");
        coOwnerRole.addFlag("MANAGE_FARMER");
        this.roles.put(coOwnerRole.getName().toLowerCase(Locale.ROOT), coOwnerRole);
    }

    // --- Owner ---
    
    public boolean canManage(org.bukkit.entity.Player player) {
        if (player.hasPermission("landclaim.admin")) return true;
        return isOwner(player.getUniqueId());
    }

    public UUID getProfileId() {
        return profileId;
    }

    public UUID getOwnerId() {
        return realOwnerId;
    }

    public void setOwnerId(UUID ownerId) {
        this.realOwnerId = ownerId;
    }

    public boolean isOwner(UUID playerId) {
        return realOwnerId.equals(playerId);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getOwnerAlias() {
        return ownerAlias;
    }

    public void setOwnerAlias(String ownerAlias) {
        this.ownerAlias = ownerAlias;
    }

    public String getDisplayOwnerName() {
        if (realOwnerId.equals(ADMIN_PROFILE_ID)) {
            return "Admin";
        }
        if (ownerAlias != null && !ownerAlias.isEmpty()) {
            return ownerAlias;
        }
        org.bukkit.OfflinePlayer op = org.bukkit.Bukkit.getOfflinePlayer(realOwnerId);
        return op.getName() != null ? op.getName() : realOwnerId.toString();
    }

    // --- PvP Settings ---

    public boolean isPvpEnabled() {
        return pvpEnabled;
    }

    public void setPvpEnabled(boolean pvpEnabled) {
        this.pvpEnabled = pvpEnabled;
    }

    public long getPvpTimerEnd() {
        return pvpTimerEnd;
    }

    public void setPvpTimerEnd(long pvpTimerEnd) {
        this.pvpTimerEnd = pvpTimerEnd;
    }

    // --- Chunks ---

    public Set<ChunkPosition> getOwnedChunks() {
        return ownedChunks;
    }

    public void addChunk(ChunkPosition pos) {
        ownedChunks.add(pos);
    }

    public void removeChunk(ChunkPosition pos) {
        ownedChunks.remove(pos);
    }

    public boolean ownsChunk(ChunkPosition pos) {
        return ownedChunks.contains(pos);
    }

    // --- Visitor Flags (base permission layer) ---

    public Set<String> getVisitorFlags() {
        return visitorFlags;
    }

    public boolean hasVisitorFlag(String flag) {
        return flag != null && visitorFlags.contains(flag.toUpperCase(Locale.ROOT));
    }

    public void addVisitorFlag(String flag) {
        if (flag != null && !flag.isBlank()) {
            visitorFlags.add(flag.toUpperCase(Locale.ROOT));
        }
    }

    public void removeVisitorFlag(String flag) {
        if (flag != null) {
            visitorFlags.remove(flag.toUpperCase(Locale.ROOT));
        }
    }

    // --- Trusted Players (per-player permission overrides) ---

    public Map<UUID, Set<String>> getTrustedPlayerFlags() {
        return trustedPlayerFlags;
    }

    public boolean isTrusted(UUID playerId) {
        return trustedPlayerFlags.containsKey(playerId);
    }

    public Set<String> getTrustedFlags(UUID playerId) {
        return trustedPlayerFlags.get(playerId);
    }

    public void setTrustedFlags(UUID playerId, Set<String> flags) {
        Set<String> safeFlags = ConcurrentHashMap.newKeySet();
        if (flags != null) {
            for (String f : flags) {
                if (f != null && !f.isBlank()) {
                    safeFlags.add(f.toUpperCase(Locale.ROOT));
                }
            }
        }
        trustedPlayerFlags.put(playerId, safeFlags);
    }

    public void addTrustedPlayer(UUID playerId) {
        trustedPlayerFlags.putIfAbsent(playerId, ConcurrentHashMap.newKeySet());
    }

    public void removeTrustedPlayer(UUID playerId) {
        trustedPlayerFlags.remove(playerId);
    }

    // --- Roles (per-profile role definitions) ---

    public Map<String, Role> getRoles() {
        return roles;
    }

    public Role getRoleByName(String name) {
        if (name == null) return null;
        return roles.get(name.toLowerCase(Locale.ROOT));
    }

    public void addRole(Role role) {
        if (role == null || role.getName() == null) return;
        roles.put(role.getName().toLowerCase(Locale.ROOT), role);
    }

    public void removeRole(String name) {
        if (name == null) return;
        roles.remove(name.toLowerCase(Locale.ROOT));
    }

    /**
     * Atomically renames an existing role in this profile, re-keying the role map
     * and updating every member assigned to the old role name.
     */
    public void renameRole(Role role, String newName) {
        if (role == null || newName == null || newName.isBlank()) return;
        String oldName = role.getName();
        String oldKey = oldName != null ? oldName.toLowerCase(Locale.ROOT) : null;
        String newKey = newName.toLowerCase(Locale.ROOT);

        if (oldKey != null && roles.get(oldKey) == role) {
            roles.remove(oldKey);
        }
        role.setName(newName);
        roles.put(newKey, role);

        if (oldName != null) {
            for (Map.Entry<UUID, String> entry : memberRoles.entrySet()) {
                if (oldName.equalsIgnoreCase(entry.getValue())) {
                    entry.setValue(newName);
                }
            }
        }
    }

    // --- Member Roles (player → role assignment) ---

    public Map<UUID, String> getMemberRoles() {
        return memberRoles;
    }

    public boolean isMember(UUID playerId) {
        return memberRoles.containsKey(playerId);
    }

    public String getMemberRole(UUID playerId) {
        return memberRoles.get(playerId);
    }

    public void setMemberRole(UUID playerId, String roleName) {
        if (roleName == null) {
            memberRoles.remove(playerId);
        } else {
            memberRoles.put(playerId, roleName);
        }
    }

    public void removeMember(UUID playerId) {
        memberRoles.remove(playerId);
    }

    // --- Allies (inter-claim permissions) ---

    public Map<UUID, Set<String>> getAllyFlags() {
        return allyFlags;
    }

    public boolean hasAlly(UUID allyOwnerId) {
        return allyFlags.containsKey(allyOwnerId);
    }

    public Set<String> getAllyFlags(UUID allyOwnerId) {
        return allyFlags.get(allyOwnerId);
    }

    public void setAllyFlags(UUID allyOwnerId, Set<String> flags) {
        Set<String> safeFlags = ConcurrentHashMap.newKeySet();
        if (flags != null) {
            for (String f : flags) {
                if (f != null && !f.isBlank()) {
                    safeFlags.add(f.toUpperCase(Locale.ROOT));
                }
            }
        }
        allyFlags.put(allyOwnerId, safeFlags);
    }

    public void addAlly(UUID allyOwnerId) {
        allyFlags.putIfAbsent(allyOwnerId, ConcurrentHashMap.newKeySet());
    }

    public void removeAlly(UUID allyOwnerId) {
        allyFlags.remove(allyOwnerId);
    }

    // --- Banned Players (hard entry denial) ---

    /**
     * Banned players are denied every flag and physically prevented from entering any
     * chunk owned by this profile. Unlike removing trust or membership, a ban persists
     * until the owner explicitly unbans the player — even if the player re-invites
     * themselves through a different path.
     */
    public Set<UUID> getBannedPlayers() {
        return bannedPlayers;
    }

    public boolean isBanned(UUID playerId) {
        return playerId != null && bannedPlayers.contains(playerId);
    }

    public void addBannedPlayer(UUID playerId) {
        if (playerId == null) return;
        bannedPlayers.add(playerId);
        bannedAtTimestamps.putIfAbsent(playerId, System.currentTimeMillis());
    }

    public void addBannedPlayer(UUID playerId, long bannedAt) {
        if (playerId == null) return;
        bannedPlayers.add(playerId);
        bannedAtTimestamps.put(playerId, bannedAt);
    }

    public long getBannedAt(UUID playerId) {
        if (playerId == null) return 0L;
        return bannedAtTimestamps.computeIfAbsent(playerId, k -> System.currentTimeMillis());
    }

    public void removeBannedPlayer(UUID playerId) {
        if (playerId == null) return;
        bannedPlayers.remove(playerId);
        bannedAtTimestamps.remove(playerId);
    }

    // --- Warps ---

    public Map<String, Warp> getWarps() {
        return warps;
    }

    public Warp getWarp(String name) {
        if (name == null) return null;
        return warps.get(name.toLowerCase(Locale.ROOT));
    }

    public void addWarp(Warp warp) {
        if (warp == null || warp.getName() == null) return;
        warps.put(warp.getName().toLowerCase(Locale.ROOT), warp);
    }

    public void removeWarp(String name) {
        if (name == null) return;
        warps.remove(name.toLowerCase(Locale.ROOT));
    }

    // --- Claim Color ---

    public String getColoredName() {
        if (claimColor == null || claimColor.isEmpty()) {
            return name;
        }
        return "<" + claimColor + ">" + name + "</" + claimColor + ">";
    }

    public String getColoredOwnerName() {
        String ownerName = getDisplayOwnerName();
        if (claimColor == null || claimColor.isEmpty()) {
            return ownerName;
        }
        return "<" + claimColor + ">" + ownerName + "</" + claimColor + ">";
    }

    public String getLegacyColoredName() {
        if (claimColor == null || claimColor.isEmpty()) {
            return name;
        }
        return "&" + claimColor + name;
    }

    public String getLegacyColoredOwnerName() {
        String ownerName = getDisplayOwnerName();
        if (claimColor == null || claimColor.isEmpty()) {
            return ownerName;
        }
        return "&" + claimColor + ownerName;
    }

    public String getClaimColor() {
        return claimColor;
    }

    public void setClaimColor(String claimColor) {
        this.claimColor = claimColor;
    }

    // --- Visualization Mode ---

    public String getVisualizationMode() {
        return visualizationMode;
    }

    public void setVisualizationMode(String visualizationMode) {
        this.visualizationMode = visualizationMode;
    }

    // --- Title Settings ---

    public boolean isEnterTitleEnabled() {
        return enterTitleEnabled;
    }

    public void setEnterTitleEnabled(boolean enterTitleEnabled) {
        this.enterTitleEnabled = enterTitleEnabled;
    }

    public String getEnterTitle() {
        return enterTitle;
    }

    public void setEnterTitle(String enterTitle) {
        this.enterTitle = enterTitle;
    }

    public String getLeaveTitle() {
        return leaveTitle;
    }

    public void setLeaveTitle(String leaveTitle) {
        this.leaveTitle = leaveTitle;
    }

    public String getEnterTitleMode() {
        return enterTitleMode;
    }

    public void setEnterTitleMode(String enterTitleMode) {
        this.enterTitleMode = enterTitleMode;
    }

    public String getLeaveTitleMode() {
        return leaveTitleMode;
    }

    public void setLeaveTitleMode(String leaveTitleMode) {
        this.leaveTitleMode = leaveTitleMode;
    }

    // Getters and setters for bonus slots
    public int getBonusRoleSlots() {
        return bonusRoleSlots;
    }

    public void setBonusRoleSlots(int bonusRoleSlots) {
        this.bonusRoleSlots = bonusRoleSlots;
    }

    public int getBonusMemberSlots() {
        return bonusMemberSlots;
    }

    public void setBonusMemberSlots(int bonusMemberSlots) {
        this.bonusMemberSlots = bonusMemberSlots;
    }

    public int getBonusWarpSlots() {
        return bonusWarpSlots;
    }

    public void setBonusWarpSlots(int bonusWarpSlots) {
        this.bonusWarpSlots = bonusWarpSlots;
    }

    // --- Claim Stone ---

    public boolean hasClaimStone() {
        return claimStoneWorld != null && !claimStoneWorld.isEmpty();
    }

    public String getClaimStoneWorld() {
        return claimStoneWorld;
    }

    public void setClaimStoneWorld(String claimStoneWorld) {
        this.claimStoneWorld = claimStoneWorld;
    }

    public int getClaimStoneX() {
        return claimStoneX;
    }

    public void setClaimStoneX(int claimStoneX) {
        this.claimStoneX = claimStoneX;
    }

    public int getClaimStoneY() {
        return claimStoneY;
    }

    public void setClaimStoneY(int claimStoneY) {
        this.claimStoneY = claimStoneY;
    }

    public int getClaimStoneZ() {
        return claimStoneZ;
    }

    public void setClaimStoneZ(int claimStoneZ) {
        this.claimStoneZ = claimStoneZ;
    }

    public void setClaimStoneLocation(String world, int x, int y, int z) {
        this.claimStoneWorld = world;
        this.claimStoneX = x;
        this.claimStoneY = y;
        this.claimStoneZ = z;
    }

    public void clearClaimStoneLocation() {
        this.claimStoneWorld = null;
        this.claimStoneX = 0;
        this.claimStoneY = 0;
        this.claimStoneZ = 0;
    }

    public String getClaimStoneMaterial() {
        return claimStoneMaterial != null && !claimStoneMaterial.isEmpty() ? claimStoneMaterial : "LODESTONE";
    }

    public void setClaimStoneMaterial(String claimStoneMaterial) {
        this.claimStoneMaterial = claimStoneMaterial;
    }
}
