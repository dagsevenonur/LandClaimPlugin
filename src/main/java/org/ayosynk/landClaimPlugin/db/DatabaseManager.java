package org.ayosynk.landClaimPlugin.db;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Central database coordinator.
 * <p>
 * Routes to the appropriate {@link Database} implementation (SQLite or MySQL)
 * based on the plugin configuration. Initializes all DAO instances and manages
 * the connection lifecycle and tracked async database executor.
 */
public class DatabaseManager {
    private final LandClaimPlugin plugin;
    private Database database;
    private ExecutorService dbExecutor;
    private PlayerDao playerDao;
    private WarpDao warpDao;
    private ProfileDao profileDao;
    private FarmerDao farmerDao;

    public DatabaseManager(LandClaimPlugin plugin) {
        this.plugin = plugin;
    }

    public void init() {
        String type = plugin.getConfigManager().getPluginConfig().database.type;
        boolean mysql = type.equalsIgnoreCase("MYSQL") || type.equalsIgnoreCase("MARIADB");
        if (mysql) {
            // Validate MySQL credentials
            var dbConfig = plugin.getConfigManager().getPluginConfig().database;
            if (dbConfig.username.isEmpty() || dbConfig.password.isEmpty()) {
                plugin.getLogger().warning("MySQL/MariaDB is configured but username or password is empty. "
                        + "This may cause authentication failures. Please update your config.yml.");
            }
            database = new MySQLDatabase(plugin);
        } else {
            database = new SQLiteDatabase(plugin);
        }

        int threads = mysql ? 4 : 1;
        AtomicInteger threadId = new AtomicInteger(1);
        this.dbExecutor = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "LandClaim-DB-" + threadId.getAndIncrement());
            t.setDaemon(true);
            return t;
        });

        try {
            database.connect();
            plugin.getLogger().info("Successfully connected to the " + type + " database.");
            database.createTables();

            this.playerDao = new SQLPlayerDao(plugin, this);
            this.warpDao = new SQLWarpDao(plugin, this);
            this.profileDao = new SQLProfileDao(plugin, this);
            this.farmerDao = new SQLFarmerDao(plugin, this);

            this.playerDao.createTables();
            this.warpDao.createTables();
            this.profileDao.createTables();
            this.farmerDao.createTables();
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to connect to the database! Disabling plugin.");
            e.printStackTrace();
            plugin.getServer().getPluginManager().disablePlugin(plugin);
        }
    }

    /**
     * Runs a database task on the tracked async executor so in-flight writes
     * are cleanly awaited before HikariCP shuts down.
     */
    public CompletableFuture<Void> runAsync(Runnable task) {
        ExecutorService exec = this.dbExecutor;
        if (exec != null && !exec.isShutdown()) {
            return CompletableFuture.runAsync(task, exec);
        }
        try {
            task.run();
            return CompletableFuture.completedFuture(null);
        } catch (Throwable t) {
            return CompletableFuture.failedFuture(t);
        }
    }

    /**
     * Runs a database query on the tracked async executor.
     */
    public <T> CompletableFuture<T> supplyAsync(Supplier<T> supplier) {
        ExecutorService exec = this.dbExecutor;
        if (exec != null && !exec.isShutdown()) {
            return CompletableFuture.supplyAsync(supplier, exec);
        }
        try {
            return CompletableFuture.completedFuture(supplier.get());
        } catch (Throwable t) {
            return CompletableFuture.failedFuture(t);
        }
    }

    public void shutdown() {
        if (dbExecutor != null && !dbExecutor.isShutdown()) {
            dbExecutor.shutdown();
            try {
                if (!dbExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                    plugin.getLogger().warning("Timed out waiting for pending database writes; forcing shutdown.");
                    dbExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                dbExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        if (database != null) {
            database.disconnect();
            plugin.getLogger().info("Database connection closed.");
        }
    }

    public Database getDatabase() {
        return database;
    }

    // ClaimDao removed as deprecated (V1 legacy). Use ProfileDao for V2 system.

    public PlayerDao getPlayerDao() {
        return playerDao;
    }

    public WarpDao getWarpDao() {
        return warpDao;
    }

    public ProfileDao getProfileDao() {
        return profileDao;
    }

    public FarmerDao getFarmerDao() {
        return farmerDao;
    }

    public Connection getConnection() throws SQLException {
        return database.getConnection();
    }

    public boolean isMySQL() {
        String type = plugin.getConfigManager().getPluginConfig().database.type;
        return type.equalsIgnoreCase("MYSQL") || type.equalsIgnoreCase("MARIADB");
    }
}
