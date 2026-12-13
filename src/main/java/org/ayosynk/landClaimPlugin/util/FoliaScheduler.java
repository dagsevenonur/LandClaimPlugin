package org.ayosynk.landClaimPlugin.util;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Unified scheduler facade that works on both Paper and Folia.
 *
 * <p>On Paper (and Bukkit/Spigot), {@code Bukkit.getScheduler()} schedules against a single
 * main thread. On Folia, that scheduler does not exist; the world is sharded into independent
 * region threads, and code touching an entity, block, chunk, or world must run on the thread
 * that owns that region. Region-less code runs on the {@code GlobalRegionScheduler}, and
 * fully async work runs on the {@code AsyncScheduler}.</p>
 *
 * <p>Uses the compile-time Paper/Folia scheduler interfaces directly (no reflection), and
 * detects Folia via {@code io.papermc.paper.threadedregions.RegionizedServer}.</p>
 */
public final class FoliaScheduler {

    private static final boolean IS_FOLIA = detectFolia();

    private FoliaScheduler() {}

    /** True if the running server is Folia. */
    public static boolean isFolia() {
        return IS_FOLIA;
    }

    /**
     * Runs the task on the global region thread (Folia) or the main thread (Paper).
     */
    public static void runTask(Plugin plugin, Runnable runnable) {
        if (IS_FOLIA) {
            Bukkit.getGlobalRegionScheduler().run(plugin, task -> runnable.run());
        } else {
            Bukkit.getScheduler().runTask(plugin, runnable);
        }
    }

    /**
     * Runs the task on the global region thread after {@code delay} ticks.
     */
    public static void runTaskLater(Plugin plugin, Runnable runnable, long delay) {
        if (IS_FOLIA) {
            if (delay <= 0L) {
                Bukkit.getGlobalRegionScheduler().run(plugin, task -> runnable.run());
            } else {
                Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> runnable.run(), delay);
            }
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, runnable, Math.max(0L, delay));
        }
    }

    /**
     * Runs the task asynchronously (no Bukkit world/entity mutation allowed).
     */
    public static void runAsync(Plugin plugin, Runnable runnable) {
        if (IS_FOLIA) {
            Bukkit.getAsyncScheduler().runNow(plugin, task -> runnable.run());
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, runnable);
        }
    }

    /**
     * Runs the task asynchronously after {@code delay} ticks.
     */
    public static void runAsyncLater(Plugin plugin, Runnable runnable, long delay) {
        if (IS_FOLIA) {
            if (delay <= 0L) {
                Bukkit.getAsyncScheduler().runNow(plugin, task -> runnable.run());
            } else {
                Bukkit.getAsyncScheduler().runDelayed(plugin, task -> runnable.run(), delay * 50L, TimeUnit.MILLISECONDS);
            }
        } else {
            Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, runnable, Math.max(0L, delay));
        }
    }

    /**
     * Schedules a repeating task on the global region thread (Folia) or main thread (Paper).
     */
    public static ScheduledHandle runTaskTimer(Plugin plugin, Runnable runnable, long delay, long period) {
        long safePeriod = Math.max(1L, period);
        if (IS_FOLIA) {
            // Folia's runAtFixedRate requires initial delay >= 1 tick.
            long safeDelay = Math.max(1L, delay);
            ScheduledTask task = Bukkit.getGlobalRegionScheduler().runAtFixedRate(
                    plugin, t -> runnable.run(), safeDelay, safePeriod);
            return new ScheduledHandle(task, ScheduledHandle.Type.FOLIA_TASK);
        } else {
            int id = Bukkit.getScheduler().runTaskTimer(plugin, runnable, Math.max(0L, delay), safePeriod).getTaskId();
            return new ScheduledHandle(id, ScheduledHandle.Type.BUKKIT_ID);
        }
    }

    /**
     * Schedules a global tick that iterates all online players and dispatches
     * per-player work to each player's region thread (Folia) or runs inline (Paper).
     */
    public static ScheduledHandle runPlayerTaskTimer(Plugin plugin, Consumer<Player> perPlayer, long delay, long period) {
        long safePeriod = Math.max(1L, period);
        if (IS_FOLIA) {
            long safeDelay = Math.max(1L, delay);
            ScheduledTask task = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, t -> {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.getScheduler().run(plugin, inner -> perPlayer.accept(p), null);
                }
            }, safeDelay, safePeriod);
            return new ScheduledHandle(task, ScheduledHandle.Type.FOLIA_TASK);
        } else {
            int id = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    perPlayer.accept(p);
                }
            }, Math.max(0L, delay), safePeriod).getTaskId();
            return new ScheduledHandle(id, ScheduledHandle.Type.BUKKIT_ID);
        }
    }

    /**
     * Schedules a per-player repeating task in ticks. On Folia this runs on the player's
     * region thread via {@code EntityScheduler#runAtFixedRate}; on Paper it runs on the main thread.
     */
    public static ScheduledHandle runPerPlayerTimer(Plugin plugin, Player target, Runnable runnable, long delay, long period) {
        long safePeriod = Math.max(1L, period);
        if (IS_FOLIA) {
            long safeDelay = Math.max(1L, delay);
            ScheduledTask task = target.getScheduler().runAtFixedRate(
                    plugin, t -> runnable.run(), null, safeDelay, safePeriod);
            return new ScheduledHandle(task, ScheduledHandle.Type.FOLIA_TASK);
        } else {
            int id = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (target.isOnline()) {
                    runnable.run();
                }
            }, Math.max(0L, delay), safePeriod).getTaskId();
            return new ScheduledHandle(id, ScheduledHandle.Type.BUKKIT_ID);
        }
    }

    /**
     * Schedules a task on the region's thread that owns the given location.
     */
    public static void runAtLocation(Plugin plugin, Location location, Runnable runnable) {
        if (IS_FOLIA) {
            Bukkit.getRegionScheduler().execute(plugin, location, runnable);
        } else {
            Bukkit.getScheduler().runTask(plugin, runnable);
        }
    }

    /**
     * Schedules a delayed task on the region's thread that owns the given location.
     */
    public static void runAtLocationLater(Plugin plugin, Location location, Runnable runnable, long delay) {
        if (IS_FOLIA) {
            if (delay <= 0L) {
                Bukkit.getRegionScheduler().execute(plugin, location, runnable);
            } else {
                Bukkit.getRegionScheduler().runDelayed(plugin, location, t -> runnable.run(), delay);
            }
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, runnable, Math.max(0L, delay));
        }
    }

    /**
     * Schedules a task on the thread that owns the given entity.
     */
    public static void runForEntity(Plugin plugin, Entity entity, Runnable runnable) {
        if (IS_FOLIA) {
            entity.getScheduler().run(plugin, t -> runnable.run(), null);
        } else {
            Bukkit.getScheduler().runTask(plugin, runnable);
        }
    }

    /**
     * Ensures the runnable runs on the player's region thread (Folia) or the main thread (Paper).
     * If {@code player} is null, falls back to the global region / main thread.
     */
    public static void runForPlayer(Plugin plugin, Player player, Runnable runnable) {
        if (player == null) {
            runTask(plugin, runnable);
            return;
        }
        if (IS_FOLIA) {
            player.getScheduler().run(plugin, t -> runnable.run(), null);
        } else {
            Bukkit.getScheduler().runTask(plugin, runnable);
        }
    }

    /**
     * Schedules a delayed task (in ticks) on the player's region thread (Folia) or main thread (Paper).
     */
    public static void runForPlayerLater(Plugin plugin, Player player, Runnable runnable, long delay) {
        if (player == null) {
            runTaskLater(plugin, runnable, delay);
            return;
        }
        if (IS_FOLIA) {
            if (delay <= 0L) {
                player.getScheduler().run(plugin, t -> runnable.run(), null);
            } else {
                player.getScheduler().runDelayed(plugin, t -> runnable.run(), null, delay);
            }
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, runnable, Math.max(0L, delay));
        }
    }

    /**
     * Schedules an open-inventory call for a player.
     */
    public static void openInventory(Plugin plugin, Player player, org.bukkit.inventory.Inventory inventory) {
        runForPlayer(plugin, player, () -> player.openInventory(inventory));
    }

    private static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * Handle to a scheduled task. Use {@link #cancel()} to stop it.
     */
    public static final class ScheduledHandle {
        enum Type { BUKKIT_ID, FOLIA_TASK }

        private final Object handle;
        private final Type type;
        private boolean cancelled = false;

        ScheduledHandle(Object handle, Type type) {
            this.handle = handle;
            this.type = type;
        }

        public void cancel() {
            if (cancelled || handle == null) return;
            cancelled = true;
            switch (type) {
                case BUKKIT_ID -> Bukkit.getScheduler().cancelTask((int) handle);
                case FOLIA_TASK -> ((ScheduledTask) handle).cancel();
            }
        }
    }
}
