package org.ayosynk.landClaimPlugin.managers;

import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.models.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PermissionResolverTest {

    private final Locale originalLocale = Locale.getDefault();

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(originalLocale);
    }

    @Test
    void permissionPriorityHierarchyEnforcesOwnerBanRoleTrustVisitor() {
        UUID ownerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID trustedId = UUID.randomUUID();
        UUID visitorId = UUID.randomUUID();

        ClaimProfile profile = new ClaimProfile(UUID.randomUUID(), ownerId, "HierarchyClaim");
        profile.getVisitorFlags().clear();
        profile.addVisitorFlag("USE_DOORS");

        profile.setMemberRole(memberId, "Member");
        profile.setTrustedFlags(trustedId, Set.of("BLOCK_PLACE"));

        // Owner always has every permission
        assertTrue(PermissionResolver.hasPermission(profile, ownerId, "BLOCK_BREAK"));
        assertTrue(PermissionResolver.hasPermission(profile, ownerId, "ANY_CUSTOM_FLAG"));
        assertEquals("owner", PermissionResolver.getPlayerStatus(profile, ownerId));

        // Member gets basic interact role permissions (not build/manage by default)
        assertTrue(PermissionResolver.hasPermission(profile, memberId, "USE_CONTAINERS"));
        assertTrue(PermissionResolver.hasPermission(profile, memberId, "PICKUP_ITEMS"));
        assertFalse(PermissionResolver.hasPermission(profile, memberId, "BLOCK_BREAK"));
        assertFalse(PermissionResolver.hasPermission(profile, memberId, "MANAGE_SETTINGS"));
        assertEquals("member", PermissionResolver.getPlayerStatus(profile, memberId));

        // CoOwner gets build + management permissions
        UUID coOwnerId = UUID.randomUUID();
        profile.setMemberRole(coOwnerId, "CoOwner");
        assertTrue(PermissionResolver.hasPermission(profile, coOwnerId, "BLOCK_BREAK"));
        assertTrue(PermissionResolver.hasPermission(profile, coOwnerId, "MANAGE_SETTINGS"));

        // Trusted player gets trusted flags + visitor fallback
        assertTrue(PermissionResolver.hasPermission(profile, trustedId, "BLOCK_PLACE"));
        assertFalse(PermissionResolver.hasPermission(profile, trustedId, "BLOCK_BREAK"));
        assertTrue(PermissionResolver.hasPermission(profile, trustedId, "USE_DOORS"));
        assertEquals("trusted", PermissionResolver.getPlayerStatus(profile, trustedId));

        // Visitor only gets visitor flags
        assertTrue(PermissionResolver.hasPermission(profile, visitorId, "USE_DOORS"));
        assertFalse(PermissionResolver.hasPermission(profile, visitorId, "BLOCK_PLACE"));
        assertEquals("visitor", PermissionResolver.getPlayerStatus(profile, visitorId));

        // Ban overrides member & visitor permissions completely
        profile.addBannedPlayer(memberId);
        assertFalse(PermissionResolver.hasPermission(profile, memberId, "USE_CONTAINERS"));
        assertFalse(PermissionResolver.hasPermission(profile, memberId, "USE_DOORS"));
        assertEquals("banned", PermissionResolver.getPlayerStatus(profile, memberId));
    }

    @Test
    void permissionResolverWorksUnderTurkishJvmLocale() {
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));

        UUID ownerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        ClaimProfile profile = new ClaimProfile(UUID.randomUUID(), ownerId, "LocaleClaim");

        Role role = new Role(UUID.randomUUID(), profile.getProfileId(), "Builder", 25);
        role.addFlag("BLOCK_IGNITE");
        role.addFlag("PICKUP_ITEMS");
        profile.addRole(role);
        profile.setMemberRole(memberId, "Builder");

        assertTrue(PermissionResolver.hasPermission(profile, memberId, "block_ignite"));
        assertTrue(PermissionResolver.hasPermission(profile, memberId, "pickup_items"));
        assertFalse(PermissionResolver.hasPermission(profile, memberId, "modify_signs"));
    }
}
