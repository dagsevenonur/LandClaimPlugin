package org.ayosynk.landClaimPlugin.gui;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.util.FoliaScheduler;
import org.ayosynk.landClaimPlugin.util.GeyserFormHelper;
import org.ayosynk.landClaimPlugin.util.GeyserHelper;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public class AnvilInputGUI implements Listener {

    private static final long CHAT_PROMPT_TIMEOUT_TICKS = 60L * 20L; // 60 seconds
    private static final Map<UUID, Listener> ACTIVE_CHAT_PROMPTS = new ConcurrentHashMap<>();

    private final LandClaimPlugin plugin;
    private final Player player;
    private final Consumer<String> callback;
    private final AnvilView view;
    private boolean isClosed = false;

    public AnvilInputGUI(LandClaimPlugin plugin, Player player, String title, String initialText, Consumer<String> callback) {
        this.plugin = plugin;
        this.player = player;
        this.callback = callback;

        this.view = MenuType.ANVIL.builder()
                .title(Component.text(title))
                .build(player);

        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(initialText));
            item.setItemMeta(meta);
        }
        this.view.getTopInventory().setItem(0, item);

        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        player.openInventory(this.view);
    }

    @EventHandler
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        if (!event.getView().equals(this.view)) return;

        ItemStack resultItem = new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        ItemMeta meta = resultItem.getItemMeta();
        if (meta != null) {
            meta.displayName(GuiHelper.MM.deserialize("<i:false><color:#30FF60>✔ Save</color>"));
            resultItem.setItemMeta(meta);
        }
        event.setResult(resultItem);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!event.getView().equals(this.view)) return;

        event.setCancelled(true);

        if (event.getRawSlot() == 2) { // Output slot
            String text = this.view.getRenameText();

            if (text != null && !text.isEmpty()) {
                closeAndCallback(text);
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!event.getView().equals(this.view)) return;
        event.getInventory().clear();
        closeAndCallback(null);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (!event.getPlayer().getUniqueId().equals(this.player.getUniqueId())) return;
        if (!isClosed) {
            isClosed = true;
            HandlerList.unregisterAll(this);
            view.getTopInventory().clear();
        }
    }

    private void closeAndCallback(String result) {
        if (isClosed) return;
        isClosed = true;
        HandlerList.unregisterAll(this);

        // Clear items to prevent dropping/returning to player
        view.getTopInventory().clear();

        // Route through the player's region thread on Folia, main thread on Paper.
        FoliaScheduler.runForPlayer(plugin, player, () -> {
            if (player.isOnline() && player.getOpenInventory().getTopInventory().equals(view.getTopInventory())) {
                player.closeInventory();
            }
            callback.accept(result);
        });
    }

    public static void open(LandClaimPlugin plugin, Player player, String title, String initialText, Consumer<String> callback) {
        // Bedrock player path: prefer a native Geyser CustomForm text input if enabled and available.
        if (GeyserHelper.isBedrockPlayer(player)) {
            if (GeyserFormHelper.shouldUseForms(player)) {
                player.closeInventory();
                player.sendMessage(plugin.getConfigManager().getMessage("geyser-form-sent", "<title>", title));

                GeyserFormHelper.sendCustomFormTextInput(
                        player, title, "", title, initialText, result -> {
                            FoliaScheduler.runForPlayer(plugin, player, () -> {
                                if (!player.isOnline()) return;
                                if (result == null) {
                                    player.sendMessage(plugin.getConfigManager().getMessage("geyser-form-cancelled"));
                                    callback.accept(null);
                                } else {
                                    callback.accept(result);
                                }
                            });
                        });
                return;
            }

            // Thread-safe, leak-free chat-prompt fallback (auto-expires on quit or after 60s)
            openChatPromptFallback(plugin, player, title, callback);
        } else {
            new AnvilInputGUI(plugin, player, title, initialText, callback);
        }
    }

    private static void openChatPromptFallback(LandClaimPlugin plugin, Player player, String title, Consumer<String> callback) {
        UUID playerId = player.getUniqueId();

        // Cancel any previously dangling chat prompt for this player
        Listener previous = ACTIVE_CHAT_PROMPTS.remove(playerId);
        if (previous != null) {
            HandlerList.unregisterAll(previous);
        }

        player.closeInventory();
        player.sendMessage(plugin.getConfigManager().getMessage("geyser-chat-prompt", "<title>", title));

        AtomicBoolean handled = new AtomicBoolean(false);
        Listener listener = new Listener() {
            private void finish(Player p, String rawResult, boolean sendCancelMsg) {
                if (!handled.compareAndSet(false, true)) return;
                ACTIVE_CHAT_PROMPTS.remove(playerId, this);
                HandlerList.unregisterAll(this);

                if (p == null || !p.isOnline()) {
                    return;
                }
                FoliaScheduler.runForPlayer(plugin, p, () -> {
                    if (!p.isOnline()) return;
                    if (sendCancelMsg) {
                        p.sendMessage(plugin.getConfigManager().getMessage("geyser-chat-cancelled"));
                    }
                    callback.accept(rawResult);
                });
            }

            @EventHandler(priority = EventPriority.LOWEST)
            public void onModernChat(AsyncChatEvent event) {
                if (!event.getPlayer().getUniqueId().equals(playerId)) return;
                event.setCancelled(true);
                String plainText = PlainTextComponentSerializer.plainText().serialize(event.originalMessage());
                if ("cancel".equalsIgnoreCase(plainText.trim())) {
                    finish(event.getPlayer(), null, true);
                } else {
                    finish(event.getPlayer(), plainText, false);
                }
            }

            @EventHandler
            public void onQuit(PlayerQuitEvent event) {
                if (!event.getPlayer().getUniqueId().equals(playerId)) return;
                if (handled.compareAndSet(false, true)) {
                    ACTIVE_CHAT_PROMPTS.remove(playerId, this);
                    HandlerList.unregisterAll(this);
                }
            }
        };

        ACTIVE_CHAT_PROMPTS.put(playerId, listener);
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        // Auto-expire prompt after 60 seconds so listeners never leak
        FoliaScheduler.runForPlayerLater(plugin, player, () -> {
            if (handled.compareAndSet(false, true)) {
                ACTIVE_CHAT_PROMPTS.remove(playerId, listener);
                HandlerList.unregisterAll(listener);
                if (player.isOnline()) {
                    player.sendMessage(plugin.getConfigManager().getMessage("geyser-chat-cancelled"));
                    callback.accept(null);
                }
            }
        }, CHAT_PROMPT_TIMEOUT_TICKS);
    }
}
