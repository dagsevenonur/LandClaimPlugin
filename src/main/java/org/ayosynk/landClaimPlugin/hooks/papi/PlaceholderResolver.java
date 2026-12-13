package org.ayosynk.landClaimPlugin.hooks.papi;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimPlayer;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

public final class PlaceholderResolver {

    private PlaceholderResolver() {
    }

    public static String resolve(LandClaimPlugin plugin, OfflinePlayer offlinePlayer, String params) {
        if (offlinePlayer == null) return "";

        String key = params.toLowerCase(java.util.Locale.ROOT);
        Player p = offlinePlayer.getPlayer();
        UUID playerId = offlinePlayer.getUniqueId();

        switch (key) {
            case "owner": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? profile.getLegacyColoredOwnerName() : "None";
            }
            case "owner_plain": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? profile.getDisplayOwnerName() : "None";
            }
            case "owner_minimessage": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? profile.getColoredOwnerName() : "None";
            }
            case "owner_uuid": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? profile.getOwnerId().toString() : "None";
            }
            case "name": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? profile.getLegacyColoredName() : "None";
            }
            case "name_plain": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? profile.getName() : "None";
            }
            case "name_minimessage": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? profile.getColoredName() : "None";
            }
            case "color": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null && profile.getClaimColor() != null ? profile.getClaimColor() : "";
            }
            case "is_claimed": {
                if (p == null) return "No";
                return plugin.getClaimManager().isChunkClaimed(new ChunkPosition(p.getLocation())) ? "Yes" : "No";
            }
            case "members": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? String.valueOf(profile.getMemberRoles().size()) : "0";
            }
            case "allies": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? String.valueOf(profile.getAllyFlags().size()) : "0";
            }
            case "warps": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? String.valueOf(profile.getWarps().size()) : "0";
            }
            case "banned": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? String.valueOf(profile.getBannedPlayers().size()) : "0";
            }
            case "size": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null ? String.valueOf(profile.getOwnedChunks().size()) : "0";
            }
            case "pvp": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null && profile.isPvpEnabled() ? "Enabled" : "Disabled";
            }
            case "role": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                if (profile != null && p != null) {
                    if (profile.isOwner(p.getUniqueId())) return "Owner";
                    String role = profile.getMemberRole(p.getUniqueId());
                    return role != null ? role : "Visitor";
                }
                return "Visitor";
            }
            case "in_own_claim": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null && profile.isOwner(playerId) ? "Yes" : "No";
            }
            case "is_member": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null && (profile.isOwner(playerId) || profile.isMember(playerId)) ? "Yes" : "No";
            }
            case "is_trusted": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null && profile.isTrusted(playerId) ? "Yes" : "No";
            }
            case "is_ally": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null && isPlayerAllyOfProfile(plugin, playerId, profile) ? "Yes" : "No";
            }
            case "is_banned": {
                ClaimProfile profile = getLocationProfile(plugin, p);
                return profile != null && profile.isBanned(playerId) ? "Yes" : "No";
            }
            case "world": {
                return p != null ? p.getWorld().getName() : "None";
            }
            case "x": {
                return p != null ? String.valueOf(p.getLocation().getBlockX()) : "0";
            }
            case "z": {
                return p != null ? String.valueOf(p.getLocation().getBlockZ()) : "0";
            }
            case "profile": {
                ClaimProfile profile = getActiveProfile(plugin, p, playerId);
                return profile != null ? profile.getLegacyColoredName() : "None";
            }
            case "profile_plain": {
                ClaimProfile profile = getActiveProfile(plugin, p, playerId);
                return profile != null ? profile.getName() : "None";
            }
            case "profile_minimessage": {
                ClaimProfile profile = getActiveProfile(plugin, p, playerId);
                return profile != null ? profile.getColoredName() : "None";
            }
            case "profile_color": {
                ClaimProfile profile = getActiveProfile(plugin, p, playerId);
                return profile != null && profile.getClaimColor() != null ? profile.getClaimColor() : "";
            }
            case "profile_members": {
                ClaimProfile profile = getActiveProfile(plugin, p, playerId);
                return profile != null ? String.valueOf(profile.getMemberRoles().size()) : "0";
            }
            case "profile_roles": {
                ClaimProfile profile = getActiveProfile(plugin, p, playerId);
                return profile != null ? String.valueOf(Math.max(0, profile.getRoles().size() - 2)) : "0";
            }
            case "profile_allies": {
                ClaimProfile profile = getActiveProfile(plugin, p, playerId);
                return profile != null ? String.valueOf(profile.getAllyFlags().size()) : "0";
            }
            case "profile_warps": {
                ClaimProfile profile = getActiveProfile(plugin, p, playerId);
                return profile != null ? String.valueOf(profile.getWarps().size()) : "0";
            }
            case "profile_pvp": {
                ClaimProfile profile = getActiveProfile(plugin, p, playerId);
                return profile != null && profile.isPvpEnabled() ? "Enabled" : "Disabled";
            }
            case "chunks":
            case "chunks_used": {
                ClaimProfile profile = getActiveProfile(plugin, p, playerId);
                return profile != null ? String.valueOf(profile.getOwnedChunks().size()) : "0";
            }
            case "total_chunks": {
                return String.valueOf(plugin.getClaimManager().getTotalClaimedChunks(playerId));
            }
            case "limit":
            case "chunks_max": {
                int limit = p != null
                        ? plugin.getClaimManager().getClaimLimit(p)
                        : plugin.getClaimManager().getClaimLimit(playerId);
                return String.valueOf(limit);
            }
            case "limit_formatted": {
                int limit = p != null
                        ? plugin.getClaimManager().getClaimLimit(p)
                        : plugin.getClaimManager().getClaimLimit(playerId);
                return limit == Integer.MAX_VALUE ? "Unlimited" : String.valueOf(limit);
            }
            case "chunks_remaining":
            case "remaining_chunks": {
                int limit = p != null
                        ? plugin.getClaimManager().getClaimLimit(p)
                        : plugin.getClaimManager().getClaimLimit(playerId);
                if (limit == Integer.MAX_VALUE) return "Unlimited";
                int used = plugin.getClaimManager().getTotalClaimedChunks(playerId);
                return String.valueOf(Math.max(0, limit - used));
            }
            case "bonus_blocks": {
                ClaimPlayer cp = plugin.getCacheManager().getPlayerCache().getIfPresent(playerId);
                return cp != null ? String.valueOf(cp.getBonusClaimBlocks()) : "0";
            }
            case "profiles_count": {
                return String.valueOf(plugin.getClaimManager().getOwnedProfiles(playerId).size());
            }
            case "profiles_max": {
                boolean multi = plugin.getConfigManager().isMultiProfilesEnabled();
                return String.valueOf(multi ? plugin.getConfigManager().getPluginConfig().maxProfilesPerPlayer : 1);
            }
            case "auto_claim": {
                ClaimPlayer cp = plugin.getCacheManager().getPlayerCache().getIfPresent(playerId);
                return cp != null && cp.isAutoClaim() ? "Enabled" : "Disabled";
            }
            case "auto_unclaim": {
                ClaimPlayer cp = plugin.getCacheManager().getPlayerCache().getIfPresent(playerId);
                return cp != null && cp.isAutoUnclaim() ? "Enabled" : "Disabled";
            }
            default: {
                if (key.startsWith("message:")) {
                    String msgKey = params.substring(8);
                    return plugin.getConfigManager().getRawMessage(msgKey);
                }
                return null;
            }
        }
    }

    public static String resolveRelational(LandClaimPlugin plugin, Player one, Player two, String params) {
        if (one == null || two == null) return null;

        String key = params.toLowerCase(java.util.Locale.ROOT);
        ClaimProfile oneProfile = plugin.getClaimManager().getActiveProfile(one);
        UUID twoId = two.getUniqueId();

        switch (key) {
            case "relation": {
                if (one.getUniqueId().equals(twoId)) return "Self";
                if (oneProfile != null) {
                    if (oneProfile.isBanned(twoId)) return "Banned";
                    if (oneProfile.isOwner(twoId) || oneProfile.isMember(twoId)) return "Member";
                    if (isPlayerAllyOfProfile(plugin, twoId, oneProfile)) return "Ally";
                    if (oneProfile.isTrusted(twoId)) return "Trusted";
                }
                return "Neutral";
            }
            case "is_ally": {
                return oneProfile != null && isPlayerAllyOfProfile(plugin, twoId, oneProfile) ? "Yes" : "No";
            }
            case "is_member": {
                return oneProfile != null && (oneProfile.isOwner(twoId) || oneProfile.isMember(twoId)) ? "Yes" : "No";
            }
            case "is_trusted": {
                return oneProfile != null && oneProfile.isTrusted(twoId) ? "Yes" : "No";
            }
            case "is_banned": {
                return oneProfile != null && oneProfile.isBanned(twoId) ? "Yes" : "No";
            }
            case "same_claim": {
                ClaimProfile atOne = getLocationProfile(plugin, one);
                ClaimProfile atTwo = getLocationProfile(plugin, two);
                return atOne != null && atTwo != null && atOne.getProfileId().equals(atTwo.getProfileId()) ? "Yes" : "No";
            }
            default:
                return null;
        }
    }

    private static ClaimProfile getLocationProfile(LandClaimPlugin plugin, Player player) {
        if (player == null) return null;
        return plugin.getClaimManager().getProfileAt(new ChunkPosition(player.getLocation()));
    }

    private static ClaimProfile getActiveProfile(LandClaimPlugin plugin, Player player, UUID playerId) {
        if (player != null) {
            return plugin.getClaimManager().getActiveProfile(player);
        }
        List<ClaimProfile> owned = plugin.getClaimManager().getOwnedProfiles(playerId);
        return owned.isEmpty() ? null : owned.get(0);
    }

    private static boolean isPlayerAllyOfProfile(LandClaimPlugin plugin, UUID playerId, ClaimProfile targetProfile) {
        if (targetProfile.hasAlly(playerId)) {
            return true;
        }
        for (ClaimProfile owned : plugin.getClaimManager().getOwnedProfiles(playerId)) {
            if (targetProfile.hasAlly(owned.getProfileId())) {
                return true;
            }
        }
        return false;
    }
}
