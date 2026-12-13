package org.ayosynk.landClaimPlugin.models;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClaimProfileAndRoleTest {

    private final Locale originalLocale = Locale.getDefault();

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(originalLocale);
    }

    @Test
    void defaultRolesContainRealListenerFlagsAndNoDeadFlags() {
        UUID ownerId = UUID.randomUUID();
        ClaimProfile profile = new ClaimProfile(UUID.randomUUID(), ownerId, "TestClaim");

        Role member = profile.getRoleByName("Member");
        Role coOwner = profile.getRoleByName("CoOwner");

        assertNotNull(member);
        assertNotNull(coOwner);

        // Real flags that listeners check must be present
        assertTrue(member.hasFlag("PICKUP_ITEMS"));
        assertTrue(member.hasFlag("DROP_ITEMS"));
        assertTrue(member.hasFlag("DAMAGE_MONSTERS"));
        assertTrue(member.hasFlag("USE_CONTAINERS"));
        assertTrue(member.hasFlag("USE_FARMER"));

        assertTrue(coOwner.hasFlag("PICKUP_ITEMS"));
        assertTrue(coOwner.hasFlag("MANAGE_MEMBERS"));
        assertTrue(coOwner.hasFlag("MANAGE_SETTINGS"));
        assertTrue(coOwner.hasFlag("MANAGE_FARMER"));
        assertTrue(coOwner.hasFlag("WARP_MANAGE"));

        // Removed dead legacy flags must not be present
        assertFalse(coOwner.hasFlag("INTERACT_ENTITIES"));
        assertFalse(coOwner.hasFlag("HARM_ENTITIES"));
        assertFalse(coOwner.hasFlag("MANAGE_VEHICLES"));
        assertFalse(coOwner.hasFlag("USE_LEASHES"));
        assertFalse(coOwner.hasFlag("INTERACT_VILLAGERS"));
    }

    @Test
    void turkishLocaleDoesNotBreakFlagOrRoleNormalization() {
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));

        UUID ownerId = UUID.randomUUID();
        ClaimProfile profile = new ClaimProfile(UUID.randomUUID(), ownerId, "TurkishTest");

        profile.addVisitorFlag("block_ignite");
        assertTrue(profile.hasVisitorFlag("BLOCK_IGNITE"));
        assertTrue(profile.hasVisitorFlag("block_ignite"));

        Role custom = new Role(UUID.randomUUID(), profile.getProfileId(), "Mimar", 20);
        custom.addFlag("pickup_items");
        custom.addFlag("modify_signs");
        custom.addFlag("admin_menu");
        profile.addRole(custom);

        assertNotNull(profile.getRoleByName("MIMAR"));
        assertNotNull(profile.getRoleByName("mimar"));
        assertTrue(custom.hasFlag("PICKUP_ITEMS"));
        assertTrue(custom.hasFlag("MODIFY_SIGNS"));
        assertTrue(custom.hasFlag("ADMIN_MENU"));
    }

    @Test
    void renameRoleUpdatesMapKeyAndAssignedMembers() {
        UUID ownerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        ClaimProfile profile = new ClaimProfile(UUID.randomUUID(), ownerId, "RenameRoleTest");

        Role builder = new Role(UUID.randomUUID(), profile.getProfileId(), "Builder", 30);
        builder.addFlag("BLOCK_PLACE");
        profile.addRole(builder);
        profile.setMemberRole(memberId, "Builder");

        profile.renameRole(builder, "Architect");
        assertNull(profile.getRoleByName("Builder"));
        assertSame(builder, profile.getRoleByName("Architect"));
        assertEquals("Architect", builder.getName());
        assertEquals("Architect", profile.getMemberRole(memberId));
    }

    @Test
    void bannedAtTimestampIsPreservedAcrossReads() {
        UUID ownerId = UUID.randomUUID();
        UUID bannedId = UUID.randomUUID();
        ClaimProfile profile = new ClaimProfile(UUID.randomUUID(), ownerId, "BanTest");

        long fixedTimestamp = 1_700_000_000_000L;
        profile.addBannedPlayer(bannedId, fixedTimestamp);
        assertTrue(profile.isBanned(bannedId));
        assertEquals(fixedTimestamp, profile.getBannedAt(bannedId));

        // Re-adding without timestamp must preserve original bannedAt
        profile.addBannedPlayer(bannedId);
        assertEquals(fixedTimestamp, profile.getBannedAt(bannedId));

        profile.removeBannedPlayer(bannedId);
        assertFalse(profile.isBanned(bannedId));
    }

    @Test
    void chunkPositionAdjacencyWorksOrthogonallyAndDiagonally() {
        ChunkPosition center = new ChunkPosition("world", 10, 20);
        ChunkPosition north = new ChunkPosition("world", 10, 19);
        ChunkPosition diagonal = new ChunkPosition("world", 11, 21);
        ChunkPosition otherWorld = new ChunkPosition("world_nether", 10, 19);

        assertTrue(center.isAdjacentTo(north, false));
        assertTrue(center.isAdjacentTo(north, true));
        assertFalse(center.isAdjacentTo(diagonal, false));
        assertTrue(center.isAdjacentTo(diagonal, true));
        assertFalse(center.isAdjacentTo(otherWorld, true));
        assertEquals(4, center.getNeighbors(false).size());
        assertEquals(8, center.getNeighbors(true).size());
    }
}
