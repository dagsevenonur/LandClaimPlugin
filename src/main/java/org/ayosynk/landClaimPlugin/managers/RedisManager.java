package org.ayosynk.landClaimPlugin.managers;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.config.PluginConfig;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;
import redis.clients.jedis.JedisPubSub;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class RedisManager {

    private final LandClaimPlugin plugin;
    private final String serverId = UUID.randomUUID().toString();
    private JedisPool jedisPool;
    private JedisPubSub pubSub;
    private static final int MAX_RECONNECT_ATTEMPTS = 5;
    private int reconnectAttempts = 0;
    private volatile boolean shuttingDown = false;

    public RedisManager(LandClaimPlugin plugin) {
        this.plugin = plugin;
    }

    public void init() {
        PluginConfig.RedisConfig config = plugin.getConfigManager().getPluginConfig().redis;
        if (!config.enabled) {
            return;
        }

        JedisPoolConfig poolConfig = new JedisPoolConfig();
        poolConfig.setMaxTotal(10);

        if (config.password != null && !config.password.trim().isEmpty()) {
            this.jedisPool = new JedisPool(poolConfig, config.host, config.port, 2000, config.password);
        } else {
            this.jedisPool = new JedisPool(poolConfig, config.host, config.port, 2000);
        }

        plugin.getLogger().info("Connecting to Redis...");
        try (Jedis jedis = jedisPool.getResource()) {
            jedis.ping();
            plugin.getLogger().info("Successfully connected to Redis.");
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to connect to Redis: " + e.getMessage());
            e.printStackTrace();
            return;
        }

        startSubscriber();
    }

    private void startSubscriber() {
        PluginConfig.RedisConfig config = plugin.getConfigManager().getPluginConfig().redis;

        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            plugin.getLogger().severe("Redis reconnection attempts exceeded (" + MAX_RECONNECT_ATTEMPTS + "). Giving up. Redis cross-server sync disabled.");
            return;
        }

        this.pubSub = new JedisPubSub() {
            @Override
            public void onMessage(String channel, String message) {
                if (channel.equals(config.channel)) {
                    handleMessage(message);
                }
            }
        };

        CompletableFuture.runAsync(() -> {
            try (Jedis jedis = jedisPool.getResource()) {
                reconnectAttempts = 0; // Reset on successful connection
                jedis.subscribe(pubSub, config.channel);
            } catch (Exception e) {
                if (!shuttingDown && jedisPool != null && !jedisPool.isClosed()) {
                    reconnectAttempts++;
                    plugin.getLogger().warning("Redis subscriber disconnected (attempt " + reconnectAttempts + "/" + MAX_RECONNECT_ATTEMPTS + "). Attempting to restart...");
                    try {
                        Thread.sleep(5000);
                        if (!shuttingDown && jedisPool != null && !jedisPool.isClosed()) {
                            startSubscriber();
                        }
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        });
    }

    private void handleMessage(String message) {
        if (message == null || message.isEmpty() || shuttingDown) {
            return;
        }

        String payload = message;
        int sepIdx = message.indexOf('|');
        if (sepIdx > 0) {
            String originServerId = message.substring(0, sepIdx);
            if (serverId.equals(originServerId)) {
                return; // Ignore self-echo published by this server
            }
            payload = message.substring(sepIdx + 1);
        }

        String[] parts = payload.split(":", 2);
        if (parts.length != 2)
            return;

        String action = parts[0];
        String targetIdStr = parts[1];

        try {
            UUID targetId = UUID.fromString(targetIdStr);
            CacheManager cache = plugin.getCacheManager();

            switch (action) {
                case "INVALIDATE_PLAYER":
                    cache.getPlayerCache().invalidate(targetId);
                    if (org.bukkit.Bukkit.getPlayer(targetId) != null && plugin.getDatabaseManager() != null) {
                        plugin.getDatabaseManager().getPlayerDao().getPlayer(targetId)
                                .thenAccept(cp -> {
                                    if (cp != null) {
                                        cache.getPlayerCache().put(targetId, cp);
                                    }
                                });
                    }
                    break;
                case "INVALIDATE_PROFILE":
                    ClaimManager claimManager = plugin.getClaimManager();
                    if (claimManager != null) {
                        // Reload from database so spatial index and cache reflect the remote update
                        claimManager.reloadProfileFromDatabase(targetId);
                    } else {
                        cache.getProfileCache().invalidate(targetId);
                    }
                    break;
            }
        } catch (IllegalArgumentException e) {
            // Ignore invalid UUIDs
        }
    }

    public void publishUpdate(String action, UUID targetId) {
        if (shuttingDown || jedisPool == null || jedisPool.isClosed() || targetId == null)
            return;

        CompletableFuture.runAsync(() -> {
            if (shuttingDown || jedisPool == null || jedisPool.isClosed()) {
                return;
            }
            try (Jedis jedis = jedisPool.getResource()) {
                String channel = plugin.getConfigManager().getPluginConfig().redis.channel;
                jedis.publish(channel, serverId + "|" + action + ":" + targetId.toString());
            } catch (Exception e) {
                if (!shuttingDown) {
                    plugin.getLogger().warning("Failed to publish Redis update: " + e.getMessage());
                }
            }
        });
    }

    public void shutdown() {
        shuttingDown = true;
        if (pubSub != null) {
            try {
                if (pubSub.isSubscribed()) {
                    pubSub.unsubscribe();
                }
            } catch (Exception ignored) {
            }
        }
        if (jedisPool != null && !jedisPool.isClosed()) {
            jedisPool.close();
            plugin.getLogger().info("Redis connection closed.");
        }
    }
}
