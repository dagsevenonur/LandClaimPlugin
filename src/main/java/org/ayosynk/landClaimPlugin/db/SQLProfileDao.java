package org.ayosynk.landClaimPlugin.db;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.ayosynk.landClaimPlugin.models.Role;
import org.ayosynk.landClaimPlugin.models.Warp;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

public class SQLProfileDao implements ProfileDao {

    private final LandClaimPlugin plugin;
    private final DatabaseManager dbManager;

    // Per-profile serialized FIFO write queues (prevents MySQL deadlocks & out-of-order overwrites)
    private final ConcurrentHashMap<UUID, ProfileWriteQueue> writeQueues = new ConcurrentHashMap<>();
    // Last committed child-table state per profileId for differential writes
    private final ConcurrentHashMap<UUID, CommittedChildState> lastCommittedState = new ConcurrentHashMap<>();

    public SQLProfileDao(LandClaimPlugin plugin, DatabaseManager dbManager) {
        this.plugin = plugin;
        this.dbManager = dbManager;
    }

    private String prefix() {
        return plugin.getConfigManager().getPluginConfig().database.tablePrefix;
    }

    private boolean isSqlite() {
        return plugin.getConfigManager().getPluginConfig().database.type.equalsIgnoreCase("SQLITE");
    }

    @Override
    public void createTables() {
        String p = prefix();

        String[] sqls = {
                "CREATE TABLE IF NOT EXISTS " + p + "claim_profiles ("
                        + "owner_id VARCHAR(36) PRIMARY KEY,"
                        + "name VARCHAR(64) NOT NULL)",

                "CREATE TABLE IF NOT EXISTS " + p + "claimed_chunks ("
                        + "chunk_id VARCHAR(128) PRIMARY KEY,"
                        + "owner_id VARCHAR(36) NOT NULL)",

                "CREATE TABLE IF NOT EXISTS " + p + "profile_roles ("
                        + "id VARCHAR(36) PRIMARY KEY,"
                        + "owner_id VARCHAR(36) NOT NULL,"
                        + "name VARCHAR(64) NOT NULL,"
                        + "priority INT NOT NULL,"
                        + "flags TEXT NOT NULL)",

                "CREATE TABLE IF NOT EXISTS " + p + "profile_trusted_players ("
                        + "owner_id VARCHAR(36) NOT NULL,"
                        + "player_id VARCHAR(36) NOT NULL,"
                        + "flags TEXT NOT NULL,"
                        + "PRIMARY KEY (owner_id, player_id))",

                "CREATE TABLE IF NOT EXISTS " + p + "profile_visitor_flags ("
                        + "owner_id VARCHAR(36) NOT NULL,"
                        + "flag VARCHAR(64) NOT NULL,"
                        + "PRIMARY KEY (owner_id, flag))",

                "CREATE TABLE IF NOT EXISTS " + p + "profile_member_roles ("
                        + "owner_id VARCHAR(36) NOT NULL,"
                        + "player_id VARCHAR(36) NOT NULL,"
                        + "role_name VARCHAR(64) NOT NULL,"
                        + "PRIMARY KEY (owner_id, player_id))",

                "CREATE TABLE IF NOT EXISTS " + p + "profile_ally_flags ("
                        + "owner_id VARCHAR(36) NOT NULL,"
                        + "ally_id VARCHAR(36) NOT NULL,"
                        + "flags TEXT NOT NULL,"
                        + "PRIMARY KEY (owner_id, ally_id))",

                "CREATE TABLE IF NOT EXISTS " + p + "profile_banned_players ("
                        + "owner_id VARCHAR(36) NOT NULL,"
                        + "player_id VARCHAR(36) NOT NULL,"
                        + "banned_at BIGINT NOT NULL DEFAULT 0,"
                        + "PRIMARY KEY (owner_id, player_id))"
        };

        try (Connection conn = dbManager.getDatabase().getConnection()) {
            for (String sql : sqls) {
                try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                    stmt.executeUpdate();
                }
            }

            // Migration: add columns if missing
            String[] alters = {
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN claim_color VARCHAR(16)",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN vis_mode VARCHAR(32) DEFAULT 'DISPLAY_ENTITY'",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN title_enabled BOOLEAN DEFAULT FALSE",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN enter_title VARCHAR(255)",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN leave_title VARCHAR(255)",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN enter_title_mode VARCHAR(16) DEFAULT 'TITLE'",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN leave_title_mode VARCHAR(16) DEFAULT 'SUBTITLE'",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN owner_alias VARCHAR(64)",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN pvp_enabled BOOLEAN DEFAULT FALSE",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN pvp_timer_end BIGINT DEFAULT 0",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN real_owner_id VARCHAR(36) NULL",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN bonus_role_slots INT DEFAULT 0",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN bonus_member_slots INT DEFAULT 0",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN bonus_warp_slots INT DEFAULT 0",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN stone_world VARCHAR(64)",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN stone_x INT DEFAULT 0",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN stone_y INT DEFAULT 0",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN stone_z INT DEFAULT 0",
                    "ALTER TABLE " + p + "claim_profiles ADD COLUMN stone_material VARCHAR(64) DEFAULT 'LODESTONE'"
            };
            for (String alter : alters) {
                try (PreparedStatement stmt = conn.prepareStatement(alter)) {
                    stmt.executeUpdate();
                } catch (SQLException ignored) {
                    // Column already exists
                }
            }

            // Indexes for foreign-key / lookup columns (safe on both SQLite and MySQL/MariaDB)
            String[] indexes = {
                    "CREATE INDEX idx_" + p + "claimed_chunks_owner ON " + p + "claimed_chunks (owner_id)",
                    "CREATE INDEX idx_" + p + "profile_roles_owner ON " + p + "profile_roles (owner_id)",
                    "CREATE INDEX idx_" + p + "profile_member_roles_player ON " + p + "profile_member_roles (player_id)",
                    "CREATE INDEX idx_" + p + "profile_trusted_players_player ON " + p + "profile_trusted_players (player_id)",
                    "CREATE INDEX idx_" + p + "profile_banned_players_player ON " + p + "profile_banned_players (player_id)",
                    "CREATE INDEX idx_" + p + "claim_profiles_real_owner ON " + p + "claim_profiles (real_owner_id)"
            };
            for (String idx : indexes) {
                try (PreparedStatement stmt = conn.prepareStatement(idx)) {
                    stmt.executeUpdate();
                } catch (SQLException ignored) {
                    // Index already exists
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to create profile tables.");
            e.printStackTrace();
        }
    }

    @Override
    public CompletableFuture<Void> saveProfile(ClaimProfile profile) {
        ProfileSnapshot snapshot = ProfileSnapshot.from(profile);
        return enqueueWrite(snapshot.profileId(), new WriteOp(WriteOp.Type.SAVE, snapshot, snapshot.profileId()));
    }

    @Override
    public CompletableFuture<Void> deleteProfile(UUID ownerId) {
        return enqueueWrite(ownerId, new WriteOp(WriteOp.Type.DELETE, null, ownerId));
    }

    private CompletableFuture<Void> enqueueWrite(UUID profileId, WriteOp op) {
        ProfileWriteQueue queue = writeQueues.computeIfAbsent(profileId, k -> new ProfileWriteQueue());
        queue.ops.add(op);
        if (queue.draining.compareAndSet(false, true)) {
            dbManager.runAsync(() -> drainQueue(profileId, queue));
        }
        return op.future;
    }

    private void drainQueue(UUID profileId, ProfileWriteQueue queue) {
        try {
            while (true) {
                WriteOp current = queue.ops.poll();
                if (current == null) {
                    queue.draining.set(false);
                    if (queue.ops.isEmpty()) {
                        writeQueues.remove(profileId, queue);
                        return;
                    }
                    if (!queue.draining.compareAndSet(false, true)) {
                        return;
                    }
                    continue;
                }

                if (current.type == WriteOp.Type.SAVE) {
                    // Coalesce consecutive pending SAVE operations for the same profile into the latest snapshot
                    List<CompletableFuture<Void>> coalesced = new ArrayList<>();
                    coalesced.add(current.future);
                    ProfileSnapshot latestSnapshot = current.snapshot;
                    while (true) {
                        WriteOp next = queue.ops.peek();
                        if (next != null && next.type == WriteOp.Type.SAVE) {
                            WriteOp polled = queue.ops.poll();
                            if (polled != null) {
                                latestSnapshot = polled.snapshot;
                                coalesced.add(polled.future);
                            }
                        } else {
                            break;
                        }
                    }

                    try {
                        executeSave(latestSnapshot);
                        for (CompletableFuture<Void> f : coalesced) {
                            f.complete(null);
                        }
                    } catch (Throwable t) {
                        for (CompletableFuture<Void> f : coalesced) {
                            f.completeExceptionally(t);
                        }
                    }
                } else {
                    try {
                        executeDelete(current.profileId);
                        current.future.complete(null);
                    } catch (Throwable t) {
                        current.future.completeExceptionally(t);
                    }
                }
            }
        } catch (Throwable fatal) {
            queue.draining.set(false);
            plugin.getLogger().severe("Unexpected error draining write queue for profile " + profileId + ": " + fatal.getMessage());
            fatal.printStackTrace();
        }
    }

    private void executeSave(ProfileSnapshot snap) {
        String p = prefix();
        boolean sqlite = isSqlite();

        String upsertProfile = sqlite
                ? "INSERT OR REPLACE INTO " + p
                        + "claim_profiles (owner_id, name, claim_color, vis_mode, title_enabled, enter_title, leave_title, enter_title_mode, leave_title_mode, owner_alias, pvp_enabled, pvp_timer_end, real_owner_id, bonus_role_slots, bonus_member_slots, bonus_warp_slots, stone_world, stone_x, stone_y, stone_z, stone_material) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
                : "INSERT INTO " + p
                        + "claim_profiles (owner_id, name, claim_color, vis_mode, title_enabled, enter_title, leave_title, enter_title_mode, leave_title_mode, owner_alias, pvp_enabled, pvp_timer_end, real_owner_id, bonus_role_slots, bonus_member_slots, bonus_warp_slots, stone_world, stone_x, stone_y, stone_z, stone_material) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE name=VALUES(name), claim_color=VALUES(claim_color), vis_mode=VALUES(vis_mode), title_enabled=VALUES(title_enabled), enter_title=VALUES(enter_title), leave_title=VALUES(leave_title), enter_title_mode=VALUES(enter_title_mode), leave_title_mode=VALUES(leave_title_mode), owner_alias=VALUES(owner_alias), pvp_enabled=VALUES(pvp_enabled), pvp_timer_end=VALUES(pvp_timer_end), real_owner_id=VALUES(real_owner_id), bonus_role_slots=VALUES(bonus_role_slots), bonus_member_slots=VALUES(bonus_member_slots), bonus_warp_slots=VALUES(bonus_warp_slots), stone_world=VALUES(stone_world), stone_x=VALUES(stone_x), stone_y=VALUES(stone_y), stone_z=VALUES(stone_z), stone_material=VALUES(stone_material)";

        CommittedChildState prev = lastCommittedState.get(snap.profileId());
        String oid = snap.profileId().toString();

        Connection conn = null;
        try {
            conn = dbManager.getDatabase().getConnection();
            conn.setAutoCommit(false);

            // 1. Upsert profile metadata row
            try (PreparedStatement stmt = conn.prepareStatement(upsertProfile)) {
                stmt.setString(1, oid);
                stmt.setString(2, snap.name());
                stmt.setString(3, snap.claimColor());
                stmt.setString(4, snap.visualizationMode());
                stmt.setBoolean(5, snap.enterTitleEnabled());
                stmt.setString(6, snap.enterTitle());
                stmt.setString(7, snap.leaveTitle());
                stmt.setString(8, snap.enterTitleMode());
                stmt.setString(9, snap.leaveTitleMode());
                stmt.setString(10, snap.ownerAlias());
                stmt.setBoolean(11, snap.pvpEnabled());
                stmt.setLong(12, snap.pvpTimerEnd());
                stmt.setString(13, snap.ownerId() != null ? snap.ownerId().toString() : oid);
                stmt.setInt(14, snap.bonusRoleSlots());
                stmt.setInt(15, snap.bonusMemberSlots());
                stmt.setInt(16, snap.bonusWarpSlots());
                stmt.setString(17, snap.stoneWorld());
                stmt.setInt(18, snap.stoneX());
                stmt.setInt(19, snap.stoneY());
                stmt.setInt(20, snap.stoneZ());
                stmt.setString(21, snap.stoneMaterial());
                stmt.executeUpdate();
            }

            // 2. Sync chunks (differential delta when previous state is known)
            if (prev == null) {
                clearTable(conn, p + "claimed_chunks", "owner_id", oid);
                insertChunks(conn, p, sqlite, oid, snap.ownedChunks());
            } else if (!prev.ownedChunks().equals(snap.ownedChunks())) {
                Set<ChunkPosition> toRemove = new HashSet<>(prev.ownedChunks());
                toRemove.removeAll(snap.ownedChunks());
                Set<ChunkPosition> toAdd = new HashSet<>(snap.ownedChunks());
                toAdd.removeAll(prev.ownedChunks());

                if (!toRemove.isEmpty()) {
                    try (PreparedStatement stmt = conn.prepareStatement(
                            "DELETE FROM " + p + "claimed_chunks WHERE chunk_id = ? AND owner_id = ?")) {
                        for (ChunkPosition pos : toRemove) {
                            stmt.setString(1, pos.world() + ":" + pos.x() + ":" + pos.z());
                            stmt.setString(2, oid);
                            stmt.addBatch();
                        }
                        stmt.executeBatch();
                    }
                }
                insertChunks(conn, p, sqlite, oid, toAdd);
            }

            // 3. Sync visitor flags (only if changed)
            if (prev == null || !prev.visitorFlags().equals(snap.visitorFlags())) {
                clearTable(conn, p + "profile_visitor_flags", "owner_id", oid);
                if (!snap.visitorFlags().isEmpty()) {
                    String insertFlag = sqlite
                            ? "INSERT OR REPLACE INTO " + p + "profile_visitor_flags (owner_id, flag) VALUES (?, ?)"
                            : "INSERT INTO " + p
                                    + "profile_visitor_flags (owner_id, flag) VALUES (?, ?) ON DUPLICATE KEY UPDATE flag=VALUES(flag)";
                    try (PreparedStatement stmt = conn.prepareStatement(insertFlag)) {
                        for (String flag : snap.visitorFlags()) {
                            stmt.setString(1, oid);
                            stmt.setString(2, flag);
                            stmt.addBatch();
                        }
                        stmt.executeBatch();
                    }
                }
            }

            // 4. Sync trusted players (only if changed)
            if (prev == null || !prev.trustedPlayers().equals(snap.trustedPlayers())) {
                clearTable(conn, p + "profile_trusted_players", "owner_id", oid);
                if (!snap.trustedPlayers().isEmpty()) {
                    String insertTrusted = sqlite
                            ? "INSERT OR REPLACE INTO " + p
                                    + "profile_trusted_players (owner_id, player_id, flags) VALUES (?, ?, ?)"
                            : "INSERT INTO " + p
                                    + "profile_trusted_players (owner_id, player_id, flags) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE flags=VALUES(flags)";
                    try (PreparedStatement stmt = conn.prepareStatement(insertTrusted)) {
                        for (Map.Entry<UUID, Set<String>> entry : snap.trustedPlayers().entrySet()) {
                            stmt.setString(1, oid);
                            stmt.setString(2, entry.getKey().toString());
                            stmt.setString(3, String.join(",", entry.getValue()));
                            stmt.addBatch();
                        }
                        stmt.executeBatch();
                    }
                }
            }

            // 5. Sync roles (only if changed)
            if (prev == null || !Objects.equals(prev.roles(), snap.roles())) {
                clearTable(conn, p + "profile_roles", "owner_id", oid);
                if (!snap.roles().isEmpty()) {
                    String insertRole = sqlite
                            ? "INSERT OR REPLACE INTO " + p
                                    + "profile_roles (id, owner_id, name, priority, flags) VALUES (?, ?, ?, ?, ?)"
                            : "INSERT INTO " + p
                                    + "profile_roles (id, owner_id, name, priority, flags) VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE name=VALUES(name), priority=VALUES(priority), flags=VALUES(flags)";
                    try (PreparedStatement stmt = conn.prepareStatement(insertRole)) {
                        for (RoleSnapshot role : snap.roles()) {
                            stmt.setString(1, role.id().toString());
                            stmt.setString(2, oid);
                            stmt.setString(3, role.name());
                            stmt.setInt(4, role.priority());
                            stmt.setString(5, String.join(",", role.flags()));
                            stmt.addBatch();
                        }
                        stmt.executeBatch();
                    }
                }
            }

            // 6. Sync member roles (only if changed)
            if (prev == null || !prev.memberRoles().equals(snap.memberRoles())) {
                clearTable(conn, p + "profile_member_roles", "owner_id", oid);
                if (!snap.memberRoles().isEmpty()) {
                    String insertMember = sqlite
                            ? "INSERT OR REPLACE INTO " + p
                                    + "profile_member_roles (owner_id, player_id, role_name) VALUES (?, ?, ?)"
                            : "INSERT INTO " + p
                                    + "profile_member_roles (owner_id, player_id, role_name) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE role_name=VALUES(role_name)";
                    try (PreparedStatement stmt = conn.prepareStatement(insertMember)) {
                        for (Map.Entry<UUID, String> entry : snap.memberRoles().entrySet()) {
                            stmt.setString(1, oid);
                            stmt.setString(2, entry.getKey().toString());
                            stmt.setString(3, entry.getValue());
                            stmt.addBatch();
                        }
                        stmt.executeBatch();
                    }
                }
            }

            // 7. Sync allied claims (only if changed)
            if (prev == null || !prev.allyFlags().equals(snap.allyFlags())) {
                clearTable(conn, p + "profile_ally_flags", "owner_id", oid);
                if (!snap.allyFlags().isEmpty()) {
                    String insertAlly = sqlite
                            ? "INSERT OR REPLACE INTO " + p
                                    + "profile_ally_flags (owner_id, ally_id, flags) VALUES (?, ?, ?)"
                            : "INSERT INTO " + p
                                    + "profile_ally_flags (owner_id, ally_id, flags) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE flags=VALUES(flags)";
                    try (PreparedStatement stmt = conn.prepareStatement(insertAlly)) {
                        for (Map.Entry<UUID, Set<String>> entry : snap.allyFlags().entrySet()) {
                            stmt.setString(1, oid);
                            stmt.setString(2, entry.getKey().toString());
                            stmt.setString(3, String.join(",", entry.getValue()));
                            stmt.addBatch();
                        }
                        stmt.executeBatch();
                    }
                }
            }

            // 8. Sync banned players preserving original banned_at timestamps (only if changed)
            if (prev == null || !prev.bannedPlayers().equals(snap.bannedPlayers())) {
                clearTable(conn, p + "profile_banned_players", "owner_id", oid);
                if (!snap.bannedPlayers().isEmpty()) {
                    String insertBanned = sqlite
                            ? "INSERT OR REPLACE INTO " + p
                                    + "profile_banned_players (owner_id, player_id, banned_at) VALUES (?, ?, ?)"
                            : "INSERT INTO " + p
                                    + "profile_banned_players (owner_id, player_id, banned_at) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE banned_at=VALUES(banned_at)";
                    try (PreparedStatement stmt = conn.prepareStatement(insertBanned)) {
                        for (Map.Entry<UUID, Long> entry : snap.bannedPlayers().entrySet()) {
                            stmt.setString(1, oid);
                            stmt.setString(2, entry.getKey().toString());
                            stmt.setLong(3, entry.getValue());
                            stmt.addBatch();
                        }
                        stmt.executeBatch();
                    }
                }
            }

            conn.commit();
            conn.setAutoCommit(true);

            lastCommittedState.put(snap.profileId(), snap.toCommittedState());
        } catch (SQLException e) {
            lastCommittedState.remove(snap.profileId());
            plugin.getLogger().severe("Failed to save profile for " + snap.profileId() + ". Rolling back transaction.");
            try {
                if (conn != null) {
                    conn.rollback();
                    conn.setAutoCommit(true);
                }
            } catch (SQLException rollbackEx) {
                plugin.getLogger().severe("Failed to rollback transaction: " + rollbackEx.getMessage());
            }
            e.printStackTrace();
            throw new RuntimeException("Failed to save profile " + snap.profileId(), e);
        } finally {
            if (conn != null) {
                try {
                    conn.close();
                } catch (SQLException ignored) {}
            }
        }
    }

    private void insertChunks(Connection conn, String p, boolean sqlite, String oid, Set<ChunkPosition> chunks) throws SQLException {
        if (chunks.isEmpty()) return;
        String insertChunk = sqlite
                ? "INSERT OR REPLACE INTO " + p + "claimed_chunks (chunk_id, owner_id) VALUES (?, ?)"
                : "INSERT INTO " + p
                        + "claimed_chunks (chunk_id, owner_id) VALUES (?, ?) ON DUPLICATE KEY UPDATE owner_id=VALUES(owner_id)";
        try (PreparedStatement stmt = conn.prepareStatement(insertChunk)) {
            for (ChunkPosition pos : chunks) {
                stmt.setString(1, pos.world() + ":" + pos.x() + ":" + pos.z());
                stmt.setString(2, oid);
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }

    private void executeDelete(UUID ownerId) {
        String p = prefix();
        String oid = ownerId.toString();

        try (Connection conn = dbManager.getDatabase().getConnection()) {
            conn.setAutoCommit(false);

            try {
                clearTable(conn, p + "profile_ally_flags", "owner_id", oid);
                clearTable(conn, p + "profile_banned_players", "owner_id", oid);
                clearTable(conn, p + "profile_member_roles", "owner_id", oid);
                clearTable(conn, p + "profile_roles", "owner_id", oid);
                clearTable(conn, p + "profile_trusted_players", "owner_id", oid);
                clearTable(conn, p + "profile_visitor_flags", "owner_id", oid);
                clearTable(conn, p + "claimed_chunks", "owner_id", oid);

                try (PreparedStatement stmt = conn
                        .prepareStatement("DELETE FROM " + p + "claim_profiles WHERE owner_id = ?")) {
                    stmt.setString(1, oid);
                    stmt.executeUpdate();
                }

                conn.commit();
                conn.setAutoCommit(true);
                lastCommittedState.remove(ownerId);
            } catch (SQLException e) {
                conn.rollback();
                conn.setAutoCommit(true);
                throw e;
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to delete profile for " + ownerId);
            e.printStackTrace();
            throw new RuntimeException("Failed to delete profile " + ownerId, e);
        }
    }

    @Override
    public CompletableFuture<ClaimProfile> getProfile(UUID ownerId) {
        return dbManager.supplyAsync(() -> {
            String p = prefix();
            try (Connection conn = dbManager.getDatabase().getConnection()) {
                ClaimProfile profile;
                try (PreparedStatement stmt = conn.prepareStatement(
                        "SELECT name, claim_color, vis_mode, title_enabled, enter_title, leave_title, enter_title_mode, leave_title_mode, owner_alias, pvp_enabled, pvp_timer_end, real_owner_id, bonus_role_slots, bonus_member_slots, bonus_warp_slots, stone_world, stone_x, stone_y, stone_z, stone_material FROM "
                                + p + "claim_profiles WHERE owner_id = ?")) {
                    stmt.setString(1, ownerId.toString());
                    try (ResultSet rs = stmt.executeQuery()) {
                        if (!rs.next()) {
                            lastCommittedState.remove(ownerId);
                            return null;
                        }
                        profile = mapProfileRow(ownerId, rs);
                    }
                }

                loadChunks(conn, p, profile);
                loadVisitorFlags(conn, p, profile);
                loadTrustedPlayers(conn, p, profile);
                boolean hadDbRoles = loadRoles(conn, p, profile);
                loadMemberRoles(conn, p, profile);
                loadAllyFlags(conn, p, profile);
                loadBannedPlayers(conn, p, profile);

                Map<String, Warp> warps = plugin.getWarpManager().getWarps(ownerId);
                if (!warps.isEmpty()) {
                    for (Warp warp : warps.values()) {
                        profile.addWarp(warp);
                    }
                }

                // Refresh committed child state for future differential saves (only if no write is queued)
                if (!writeQueues.containsKey(ownerId)) {
                    lastCommittedState.put(ownerId, CommittedChildState.fromLoaded(profile, hadDbRoles));
                }

                return profile;
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load profile for " + ownerId);
                e.printStackTrace();
                throw new RuntimeException("Failed to load profile " + ownerId, e);
            }
        });
    }

    /**
     * Bulk-loads all profiles and all 7 child tables using exactly 8 SQL queries
     * instead of 7N + 1 per-profile queries.
     */
    @Override
    public CompletableFuture<List<ClaimProfile>> getAllProfiles() {
        return dbManager.supplyAsync(() -> {
            Map<UUID, ClaimProfile> profileMap = new LinkedHashMap<>();
            String p = prefix();

            try (Connection conn = dbManager.getDatabase().getConnection()) {
                // 1. Load all claim_profiles rows
                try (PreparedStatement stmt = conn.prepareStatement("SELECT * FROM " + p + "claim_profiles");
                        ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        UUID profileId = parseUuidSafe(rs.getString("owner_id"));
                        if (profileId == null) continue;
                        ClaimProfile profile = mapProfileRow(profileId, rs);
                        // Clear default visitor flags before loading DB state (matches loadVisitorFlags semantics)
                        profile.getVisitorFlags().clear();
                        profileMap.put(profileId, profile);
                    }
                }

                if (profileMap.isEmpty()) {
                    return new ArrayList<>();
                }

                // 2. Bulk-load claimed_chunks
                try (PreparedStatement stmt = conn.prepareStatement("SELECT owner_id, chunk_id FROM " + p + "claimed_chunks");
                        ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        UUID pid = parseUuidSafe(rs.getString("owner_id"));
                        ClaimProfile profile = pid != null ? profileMap.get(pid) : null;
                        if (profile == null) continue;
                        ChunkPosition chunk = parseChunkId(rs.getString("chunk_id"));
                        if (chunk != null) {
                            profile.addChunk(chunk);
                        }
                    }
                }

                // 3. Bulk-load profile_visitor_flags
                try (PreparedStatement stmt = conn.prepareStatement("SELECT owner_id, flag FROM " + p + "profile_visitor_flags");
                        ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        UUID pid = parseUuidSafe(rs.getString("owner_id"));
                        ClaimProfile profile = pid != null ? profileMap.get(pid) : null;
                        if (profile == null) continue;
                        String flag = rs.getString("flag");
                        if (flag != null && !flag.isEmpty()) {
                            profile.addVisitorFlag(flag);
                        }
                    }
                }

                // 4. Bulk-load profile_trusted_players
                try (PreparedStatement stmt = conn.prepareStatement("SELECT owner_id, player_id, flags FROM " + p + "profile_trusted_players");
                        ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        UUID pid = parseUuidSafe(rs.getString("owner_id"));
                        ClaimProfile profile = pid != null ? profileMap.get(pid) : null;
                        if (profile == null) continue;
                        UUID playerId = parseUuidSafe(rs.getString("player_id"));
                        if (playerId == null) continue;
                        profile.setTrustedFlags(playerId, parseFlagSet(rs.getString("flags")));
                    }
                }

                // 5. Bulk-load profile_roles
                Map<UUID, List<Role>> rolesByProfile = new HashMap<>();
                try (PreparedStatement stmt = conn.prepareStatement("SELECT id, owner_id, name, priority, flags FROM " + p + "profile_roles");
                        ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        UUID pid = parseUuidSafe(rs.getString("owner_id"));
                        if (pid == null || !profileMap.containsKey(pid)) continue;
                        UUID roleId = parseUuidSafe(rs.getString("id"));
                        if (roleId == null) continue;
                        Role role = new Role(roleId, pid, rs.getString("name"), rs.getInt("priority"));
                        for (String flag : parseFlagSet(rs.getString("flags"))) {
                            role.addFlag(flag);
                        }
                        rolesByProfile.computeIfAbsent(pid, k -> new ArrayList<>()).add(role);
                    }
                }
                for (Map.Entry<UUID, List<Role>> entry : rolesByProfile.entrySet()) {
                    ClaimProfile profile = profileMap.get(entry.getKey());
                    if (profile != null && !entry.getValue().isEmpty()) {
                        profile.getRoles().clear();
                        for (Role role : entry.getValue()) {
                            profile.addRole(role);
                        }
                    }
                }

                // 6. Bulk-load profile_member_roles
                try (PreparedStatement stmt = conn.prepareStatement("SELECT owner_id, player_id, role_name FROM " + p + "profile_member_roles");
                        ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        UUID pid = parseUuidSafe(rs.getString("owner_id"));
                        ClaimProfile profile = pid != null ? profileMap.get(pid) : null;
                        if (profile == null) continue;
                        UUID playerId = parseUuidSafe(rs.getString("player_id"));
                        String roleName = rs.getString("role_name");
                        if (playerId != null && roleName != null) {
                            profile.setMemberRole(playerId, roleName);
                        }
                    }
                }

                // 7. Bulk-load profile_ally_flags
                try (PreparedStatement stmt = conn.prepareStatement("SELECT owner_id, ally_id, flags FROM " + p + "profile_ally_flags");
                        ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        UUID pid = parseUuidSafe(rs.getString("owner_id"));
                        ClaimProfile profile = pid != null ? profileMap.get(pid) : null;
                        if (profile == null) continue;
                        UUID allyId = parseUuidSafe(rs.getString("ally_id"));
                        if (allyId == null) continue;
                        profile.setAllyFlags(allyId, parseFlagSet(rs.getString("flags")));
                    }
                }

                // 8. Bulk-load profile_banned_players
                try (PreparedStatement stmt = conn.prepareStatement("SELECT owner_id, player_id, banned_at FROM " + p + "profile_banned_players");
                        ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        UUID pid = parseUuidSafe(rs.getString("owner_id"));
                        ClaimProfile profile = pid != null ? profileMap.get(pid) : null;
                        if (profile == null) continue;
                        UUID playerId = parseUuidSafe(rs.getString("player_id"));
                        if (playerId == null) continue;
                        profile.addBannedPlayer(playerId, rs.getLong("banned_at"));
                    }
                }

                // Attach warps from WarpManager and record initial committed state for differential saves
                for (Map.Entry<UUID, ClaimProfile> entry : profileMap.entrySet()) {
                    UUID pid = entry.getKey();
                    ClaimProfile profile = entry.getValue();
                    Map<String, Warp> warps = plugin.getWarpManager().getWarps(pid);
                    if (!warps.isEmpty()) {
                        for (Warp warp : warps.values()) {
                            profile.addWarp(warp);
                        }
                    }
                    boolean hadDbRoles = rolesByProfile.containsKey(pid) && !rolesByProfile.get(pid).isEmpty();
                    lastCommittedState.put(pid, CommittedChildState.fromLoaded(profile, hadDbRoles));
                }
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load all profiles.");
                e.printStackTrace();
            }

            return new ArrayList<>(profileMap.values());
        });
    }

    @Override
    public CompletableFuture<UUID> getProfileOwnerByMember(UUID playerId) {
        return dbManager.supplyAsync(() -> {
            String p = prefix();
            try (Connection conn = dbManager.getDatabase().getConnection();
                    PreparedStatement stmt = conn.prepareStatement(
                            "SELECT owner_id FROM " + p + "profile_member_roles WHERE player_id = ?")) {
                stmt.setString(1, playerId.toString());
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next())
                        return UUID.fromString(rs.getString("owner_id"));
                }
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to lookup member profile for " + playerId);
                e.printStackTrace();
            }
            return null;
        });
    }

    @Override
    public CompletableFuture<UUID> getProfileOwnerByTrusted(UUID playerId) {
        return dbManager.supplyAsync(() -> {
            String p = prefix();
            try (Connection conn = dbManager.getDatabase().getConnection();
                    PreparedStatement stmt = conn.prepareStatement(
                            "SELECT owner_id FROM " + p + "profile_trusted_players WHERE player_id = ?")) {
                stmt.setString(1, playerId.toString());
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next())
                        return UUID.fromString(rs.getString("owner_id"));
                }
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to lookup trusted profile for " + playerId);
                e.printStackTrace();
            }
            return null;
        });
    }

    // --- Row & value mappers ---

    private ClaimProfile mapProfileRow(UUID profileId, ResultSet rs) throws SQLException {
        String realOwnerIdStr = rs.getString("real_owner_id");
        UUID realOwnerId = (realOwnerIdStr != null && !realOwnerIdStr.isEmpty())
                ? parseUuidSafe(realOwnerIdStr)
                : profileId;
        if (realOwnerId == null) {
            realOwnerId = profileId;
        }
        String name = rs.getString("name");
        String claimColor = rs.getString("claim_color");
        String visMode = rs.getString("vis_mode");
        boolean titleEnabled = rs.getBoolean("title_enabled");
        String enterTitle = rs.getString("enter_title");
        String leaveTitle = rs.getString("leave_title");
        String enterTitleMode = rs.getString("enter_title_mode");
        String leaveTitleMode = rs.getString("leave_title_mode");
        String ownerAlias = rs.getString("owner_alias");
        boolean pvpEnabled = rs.getBoolean("pvp_enabled");
        long pvpTimerEnd = rs.getLong("pvp_timer_end");

        ClaimProfile profile = new ClaimProfile(profileId, realOwnerId, name);
        profile.setClaimColor(claimColor);
        profile.setVisualizationMode(visMode != null ? visMode : "DISPLAY_ENTITY");
        profile.setEnterTitleEnabled(titleEnabled);
        if (enterTitle != null)
            profile.setEnterTitle(enterTitle);
        if (leaveTitle != null)
            profile.setLeaveTitle(leaveTitle);
        if (enterTitleMode != null)
            profile.setEnterTitleMode(enterTitleMode);
        if (leaveTitleMode != null)
            profile.setLeaveTitleMode(leaveTitleMode);
        if (ownerAlias != null)
            profile.setOwnerAlias(ownerAlias);
        profile.setPvpEnabled(pvpEnabled);
        profile.setPvpTimerEnd(pvpTimerEnd);
        profile.setBonusRoleSlots(rs.getInt("bonus_role_slots"));
        profile.setBonusMemberSlots(rs.getInt("bonus_member_slots"));
        profile.setBonusWarpSlots(rs.getInt("bonus_warp_slots"));

        String stoneWorld = rs.getString("stone_world");
        if (stoneWorld != null && !stoneWorld.isEmpty()) {
            profile.setClaimStoneLocation(
                    stoneWorld,
                    rs.getInt("stone_x"),
                    rs.getInt("stone_y"),
                    rs.getInt("stone_z"));
        }
        String stoneMaterial = rs.getString("stone_material");
        if (stoneMaterial != null && !stoneMaterial.isEmpty()) {
            profile.setClaimStoneMaterial(stoneMaterial);
        }
        return profile;
    }

    private static UUID parseUuidSafe(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ChunkPosition parseChunkId(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        String[] parts = raw.split(":");
        if (parts.length != 3) return null;
        try {
            return new ChunkPosition(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Set<String> parseFlagSet(String flagsStr) {
        Set<String> flags = new HashSet<>();
        if (flagsStr != null && !flagsStr.isEmpty()) {
            for (String flag : flagsStr.split(",")) {
                String trimmed = flag.trim();
                if (!trimmed.isEmpty()) {
                    flags.add(trimmed.toUpperCase(Locale.ROOT));
                }
            }
        }
        return flags;
    }

    // --- Single-profile loaders (used by getProfile) ---

    private void loadChunks(Connection conn, String p, ClaimProfile profile) throws SQLException {
        try (PreparedStatement stmt = conn
                .prepareStatement("SELECT chunk_id FROM " + p + "claimed_chunks WHERE owner_id = ?")) {
            stmt.setString(1, profile.getProfileId().toString());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    ChunkPosition chunk = parseChunkId(rs.getString("chunk_id"));
                    if (chunk != null) {
                        profile.addChunk(chunk);
                    }
                }
            }
        }
    }

    private void loadVisitorFlags(Connection conn, String p, ClaimProfile profile) throws SQLException {
        profile.getVisitorFlags().clear();
        try (PreparedStatement stmt = conn
                .prepareStatement("SELECT flag FROM " + p + "profile_visitor_flags WHERE owner_id = ?")) {
            stmt.setString(1, profile.getProfileId().toString());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    profile.addVisitorFlag(rs.getString("flag"));
                }
            }
        }
    }

    private void loadTrustedPlayers(Connection conn, String p, ClaimProfile profile) throws SQLException {
        try (PreparedStatement stmt = conn
                .prepareStatement("SELECT player_id, flags FROM " + p + "profile_trusted_players WHERE owner_id = ?")) {
            stmt.setString(1, profile.getProfileId().toString());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    UUID playerId = parseUuidSafe(rs.getString("player_id"));
                    if (playerId != null) {
                        profile.setTrustedFlags(playerId, parseFlagSet(rs.getString("flags")));
                    }
                }
            }
        }
    }

    private boolean loadRoles(Connection conn, String p, ClaimProfile profile) throws SQLException {
        List<Role> loadedRoles = new ArrayList<>();
        try (PreparedStatement stmt = conn
                .prepareStatement("SELECT id, name, priority, flags FROM " + p + "profile_roles WHERE owner_id = ?")) {
            stmt.setString(1, profile.getProfileId().toString());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    UUID roleId = parseUuidSafe(rs.getString("id"));
                    if (roleId == null) continue;
                    Role role = new Role(roleId, profile.getProfileId(), rs.getString("name"), rs.getInt("priority"));
                    for (String flag : parseFlagSet(rs.getString("flags"))) {
                        role.addFlag(flag);
                    }
                    loadedRoles.add(role);
                }
            }
        }
        if (!loadedRoles.isEmpty()) {
            profile.getRoles().clear();
            for (Role role : loadedRoles) {
                profile.addRole(role);
            }
            return true;
        }
        return false;
    }

    private void loadMemberRoles(Connection conn, String p, ClaimProfile profile) throws SQLException {
        try (PreparedStatement stmt = conn
                .prepareStatement(
                        "SELECT player_id, role_name FROM " + p + "profile_member_roles WHERE owner_id = ?")) {
            stmt.setString(1, profile.getProfileId().toString());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    UUID playerId = parseUuidSafe(rs.getString("player_id"));
                    String roleName = rs.getString("role_name");
                    if (playerId != null && roleName != null) {
                        profile.setMemberRole(playerId, roleName);
                    }
                }
            }
        }
    }

    private void loadAllyFlags(Connection conn, String p, ClaimProfile profile) throws SQLException {
        try (PreparedStatement stmt = conn
                .prepareStatement("SELECT ally_id, flags FROM " + p + "profile_ally_flags WHERE owner_id = ?")) {
            stmt.setString(1, profile.getProfileId().toString());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    UUID allyId = parseUuidSafe(rs.getString("ally_id"));
                    if (allyId != null) {
                        profile.setAllyFlags(allyId, parseFlagSet(rs.getString("flags")));
                    }
                }
            }
        }
    }

    private void loadBannedPlayers(Connection conn, String p, ClaimProfile profile) throws SQLException {
        try (PreparedStatement stmt = conn
                .prepareStatement("SELECT player_id, banned_at FROM " + p + "profile_banned_players WHERE owner_id = ?")) {
            stmt.setString(1, profile.getProfileId().toString());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    UUID playerId = parseUuidSafe(rs.getString("player_id"));
                    if (playerId != null) {
                        profile.addBannedPlayer(playerId, rs.getLong("banned_at"));
                    }
                }
            }
        }
    }

    private void clearTable(Connection conn, String table, String column, String value) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM " + table + " WHERE " + column + " = ?")) {
            stmt.setString(1, value);
            stmt.executeUpdate();
        }
    }

    // --- Serialized write queue & snapshot value types ---

    private static final class ProfileWriteQueue {
        final ConcurrentLinkedQueue<WriteOp> ops = new ConcurrentLinkedQueue<>();
        final AtomicBoolean draining = new AtomicBoolean(false);
    }

    private static final class WriteOp {
        enum Type { SAVE, DELETE }

        final Type type;
        final ProfileSnapshot snapshot;
        final UUID profileId;
        final CompletableFuture<Void> future = new CompletableFuture<>();

        WriteOp(Type type, ProfileSnapshot snapshot, UUID profileId) {
            this.type = type;
            this.snapshot = snapshot;
            this.profileId = profileId;
        }
    }

    private record RoleSnapshot(UUID id, String name, int priority, Set<String> flags) {
        static RoleSnapshot from(Role role) {
            return new RoleSnapshot(role.getId(), role.getName(), role.getPriority(), Set.copyOf(role.getFlags()));
        }
    }

    private record CommittedChildState(
            Set<ChunkPosition> ownedChunks,
            Set<String> visitorFlags,
            Map<UUID, Set<String>> trustedPlayers,
            Set<RoleSnapshot> roles,
            Map<UUID, String> memberRoles,
            Map<UUID, Set<String>> allyFlags,
            Map<UUID, Long> bannedPlayers) {

        static CommittedChildState fromLoaded(ClaimProfile profile, boolean hadDbRoles) {
            Set<RoleSnapshot> roleSnaps = null;
            if (hadDbRoles) {
                Set<RoleSnapshot> tmp = new HashSet<>();
                for (Role r : profile.getRoles().values()) {
                    tmp.add(RoleSnapshot.from(r));
                }
                roleSnaps = Collections.unmodifiableSet(tmp);
            }
            return new CommittedChildState(
                    Set.copyOf(profile.getOwnedChunks()),
                    Set.copyOf(profile.getVisitorFlags()),
                    copyFlagMap(profile.getTrustedPlayerFlags()),
                    roleSnaps,
                    Map.copyOf(profile.getMemberRoles()),
                    copyFlagMap(profile.getAllyFlags()),
                    copyBannedMap(profile));
        }
    }

    private record ProfileSnapshot(
            UUID profileId,
            UUID ownerId,
            String name,
            String claimColor,
            String visualizationMode,
            boolean enterTitleEnabled,
            String enterTitle,
            String leaveTitle,
            String enterTitleMode,
            String leaveTitleMode,
            String ownerAlias,
            boolean pvpEnabled,
            long pvpTimerEnd,
            int bonusRoleSlots,
            int bonusMemberSlots,
            int bonusWarpSlots,
            String stoneWorld,
            int stoneX,
            int stoneY,
            int stoneZ,
            String stoneMaterial,
            Set<ChunkPosition> ownedChunks,
            Set<String> visitorFlags,
            Map<UUID, Set<String>> trustedPlayers,
            Set<RoleSnapshot> roles,
            Map<UUID, String> memberRoles,
            Map<UUID, Set<String>> allyFlags,
            Map<UUID, Long> bannedPlayers) {

        static ProfileSnapshot from(ClaimProfile profile) {
            Set<RoleSnapshot> roleSnaps = new HashSet<>();
            for (Role r : profile.getRoles().values()) {
                roleSnaps.add(RoleSnapshot.from(r));
            }
            return new ProfileSnapshot(
                    profile.getProfileId(),
                    profile.getOwnerId(),
                    profile.getName(),
                    profile.getClaimColor(),
                    profile.getVisualizationMode(),
                    profile.isEnterTitleEnabled(),
                    profile.getEnterTitle(),
                    profile.getLeaveTitle(),
                    profile.getEnterTitleMode(),
                    profile.getLeaveTitleMode(),
                    profile.getOwnerAlias(),
                    profile.isPvpEnabled(),
                    profile.getPvpTimerEnd(),
                    profile.getBonusRoleSlots(),
                    profile.getBonusMemberSlots(),
                    profile.getBonusWarpSlots(),
                    profile.getClaimStoneWorld(),
                    profile.getClaimStoneX(),
                    profile.getClaimStoneY(),
                    profile.getClaimStoneZ(),
                    profile.getClaimStoneMaterial(),
                    Set.copyOf(profile.getOwnedChunks()),
                    Set.copyOf(profile.getVisitorFlags()),
                    copyFlagMap(profile.getTrustedPlayerFlags()),
                    Collections.unmodifiableSet(roleSnaps),
                    Map.copyOf(profile.getMemberRoles()),
                    copyFlagMap(profile.getAllyFlags()),
                    copyBannedMap(profile));
        }

        CommittedChildState toCommittedState() {
            return new CommittedChildState(
                    ownedChunks, visitorFlags, trustedPlayers, roles, memberRoles, allyFlags, bannedPlayers);
        }
    }

    private static Map<UUID, Set<String>> copyFlagMap(Map<UUID, Set<String>> source) {
        Map<UUID, Set<String>> copy = new HashMap<>();
        for (Map.Entry<UUID, Set<String>> entry : source.entrySet()) {
            copy.put(entry.getKey(), Set.copyOf(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }

    private static Map<UUID, Long> copyBannedMap(ClaimProfile profile) {
        Map<UUID, Long> copy = new HashMap<>();
        for (UUID bannedId : profile.getBannedPlayers()) {
            copy.put(bannedId, profile.getBannedAt(bannedId));
        }
        return Collections.unmodifiableMap(copy);
    }
}
