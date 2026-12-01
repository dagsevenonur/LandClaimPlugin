package org.ayosynk.landClaimPlugin.db;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.models.ClaimFarmer;
import org.bukkit.Material;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class SQLFarmerDao implements FarmerDao {

    private final LandClaimPlugin plugin;
    private final DatabaseManager dbManager;

    public SQLFarmerDao(LandClaimPlugin plugin, DatabaseManager dbManager) {
        this.plugin = plugin;
        this.dbManager = dbManager;
    }

    private String prefix() {
        return plugin.getConfigManager().getPluginConfig().database.tablePrefix;
    }

    private boolean isMySQL() {
        return dbManager.isMySQL();
    }

    @Override
    public void createTables() {
        String p = prefix();

        String farmersTable = "CREATE TABLE IF NOT EXISTS " + p + "farmers (" +
                "profile_id VARCHAR(36) PRIMARY KEY," +
                "enabled BOOLEAN NOT NULL DEFAULT TRUE," +
                "level INT NOT NULL DEFAULT 1," +
                "world VARCHAR(64)," +
                "x DOUBLE NOT NULL DEFAULT 0," +
                "y DOUBLE NOT NULL DEFAULT 0," +
                "z DOUBLE NOT NULL DEFAULT 0," +
                "yaw FLOAT NOT NULL DEFAULT 0," +
                "pitch FLOAT NOT NULL DEFAULT 0)";

        String itemsTable = "CREATE TABLE IF NOT EXISTS " + p + "farmer_items (" +
                "profile_id VARCHAR(36) NOT NULL," +
                "material VARCHAR(64) NOT NULL," +
                "amount BIGINT NOT NULL DEFAULT 0," +
                "PRIMARY KEY (profile_id, material))";

        try (Connection conn = dbManager.getConnection()) {
            try (PreparedStatement stmt = conn.prepareStatement(farmersTable)) {
                stmt.execute();
            }
            try (PreparedStatement stmt = conn.prepareStatement(itemsTable)) {
                stmt.execute();
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to create farmer tables: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Override
    public CompletableFuture<Map<UUID, ClaimFarmer>> loadAllFarmers() {
        return CompletableFuture.supplyAsync(() -> {
            Map<UUID, ClaimFarmer> result = new HashMap<>();
            String p = prefix();

            String selectFarmers = "SELECT profile_id, enabled, level, world, x, y, z, yaw, pitch FROM " + p + "farmers";
            String selectItems = "SELECT profile_id, material, amount FROM " + p + "farmer_items";

            try (Connection conn = dbManager.getConnection()) {
                try (PreparedStatement stmt = conn.prepareStatement(selectFarmers);
                        ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        try {
                            UUID profileId = UUID.fromString(rs.getString("profile_id"));
                            boolean enabled = rs.getBoolean("enabled");
                            int level = rs.getInt("level");
                            String world = rs.getString("world");
                            double x = rs.getDouble("x");
                            double y = rs.getDouble("y");
                            double z = rs.getDouble("z");
                            float yaw = rs.getFloat("yaw");
                            float pitch = rs.getFloat("pitch");

                            ClaimFarmer farmer = new ClaimFarmer(profileId, enabled, level, world, x, y, z, yaw, pitch);
                            result.put(profileId, farmer);
                        } catch (Exception ex) {
                            plugin.getLogger().warning("Skipping malformed farmer row: " + ex.getMessage());
                        }
                    }
                }

                try (PreparedStatement stmt = conn.prepareStatement(selectItems);
                        ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        try {
                            UUID profileId = UUID.fromString(rs.getString("profile_id"));
                            ClaimFarmer farmer = result.get(profileId);
                            if (farmer == null) continue;

                            String matName = rs.getString("material");
                            long amount = rs.getLong("amount");
                            if (amount <= 0 || matName == null) continue;

                            Material mat = Material.matchMaterial(matName);
                            if (mat != null) {
                                farmer.setStoredAmount(mat, amount);
                            }
                        } catch (Exception ex) {
                            plugin.getLogger().warning("Skipping malformed farmer_items row: " + ex.getMessage());
                        }
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load farmers from database: " + e.getMessage());
                e.printStackTrace();
            }

            return result;
        });
    }

    @Override
    public CompletableFuture<Void> saveFarmer(ClaimFarmer farmer) {
        return CompletableFuture.runAsync(() -> saveFarmerSync(farmer));
    }

    @Override
    public void saveFarmerSync(ClaimFarmer farmer) {
        if (farmer == null) return;
        String p = prefix();
        boolean mysql = isMySQL();
        String pid = farmer.getProfileId().toString();

        String upsertFarmer = mysql
                ? "INSERT INTO " + p + "farmers (profile_id, enabled, level, world, x, y, z, yaw, pitch) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE enabled=VALUES(enabled), level=VALUES(level), world=VALUES(world), "
                        + "x=VALUES(x), y=VALUES(y), z=VALUES(z), yaw=VALUES(yaw), pitch=VALUES(pitch)"
                : "INSERT OR REPLACE INTO " + p + "farmers (profile_id, enabled, level, world, x, y, z, yaw, pitch) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

        String deleteItems = "DELETE FROM " + p + "farmer_items WHERE profile_id = ?";
        String insertItem = mysql
                ? "INSERT INTO " + p + "farmer_items (profile_id, material, amount) VALUES (?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE amount=VALUES(amount)"
                : "INSERT OR REPLACE INTO " + p + "farmer_items (profile_id, material, amount) VALUES (?, ?, ?)";

        Map<Material, Long> snapshot = farmer.getStorageSnapshot();

        Connection conn = null;
        try {
            conn = dbManager.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement stmt = conn.prepareStatement(upsertFarmer)) {
                stmt.setString(1, pid);
                stmt.setBoolean(2, farmer.isEnabled());
                stmt.setInt(3, farmer.getLevel());
                stmt.setString(4, farmer.getWorld());
                stmt.setDouble(5, farmer.getX());
                stmt.setDouble(6, farmer.getY());
                stmt.setDouble(7, farmer.getZ());
                stmt.setFloat(8, farmer.getYaw());
                stmt.setFloat(9, farmer.getPitch());
                stmt.executeUpdate();
            }

            try (PreparedStatement del = conn.prepareStatement(deleteItems)) {
                del.setString(1, pid);
                del.executeUpdate();
            }

            if (!snapshot.isEmpty()) {
                try (PreparedStatement ins = conn.prepareStatement(insertItem)) {
                    for (Map.Entry<Material, Long> entry : snapshot.entrySet()) {
                        long amt = entry.getValue() != null ? entry.getValue() : 0L;
                        if (amt <= 0L) continue;
                        ins.setString(1, pid);
                        ins.setString(2, entry.getKey().name());
                        ins.setLong(3, amt);
                        ins.addBatch();
                    }
                    ins.executeBatch();
                }
            }

            conn.commit();
            conn.setAutoCommit(true);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to save farmer for profile " + pid + ": " + e.getMessage());
            try {
                if (conn != null) {
                    conn.rollback();
                    conn.setAutoCommit(true);
                }
            } catch (SQLException ignored) {
            }
            e.printStackTrace();
        } finally {
            if (conn != null) {
                try {
                    conn.close();
                } catch (SQLException ignored) {
                }
            }
        }
    }

    @Override
    public CompletableFuture<Void> deleteFarmer(UUID profileId) {
        return CompletableFuture.runAsync(() -> {
            String p = prefix();
            String pid = profileId.toString();

            Connection conn = null;
            try {
                conn = dbManager.getConnection();
                conn.setAutoCommit(false);

                try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM " + p + "farmer_items WHERE profile_id = ?")) {
                    stmt.setString(1, pid);
                    stmt.executeUpdate();
                }
                try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM " + p + "farmers WHERE profile_id = ?")) {
                    stmt.setString(1, pid);
                    stmt.executeUpdate();
                }

                conn.commit();
                conn.setAutoCommit(true);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to delete farmer for profile " + pid + ": " + e.getMessage());
                try {
                    if (conn != null) {
                        conn.rollback();
                        conn.setAutoCommit(true);
                    }
                } catch (SQLException ignored) {
                }
                e.printStackTrace();
            } finally {
                if (conn != null) {
                    try {
                        conn.close();
                    } catch (SQLException ignored) {
                    }
                }
            }
        });
    }
}
