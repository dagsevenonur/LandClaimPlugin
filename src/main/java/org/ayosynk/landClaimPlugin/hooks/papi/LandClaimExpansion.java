package org.ayosynk.landClaimPlugin.hooks.papi;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.clip.placeholderapi.expansion.Relational;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class LandClaimExpansion extends PlaceholderExpansion implements Relational {

    private final LandClaimPlugin plugin;

    public LandClaimExpansion(LandClaimPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "landclaim";
    }

    @Override
    public @NotNull String getAuthor() {
        return "synk";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        return PlaceholderResolver.resolve(plugin, player, params);
    }

    @Override
    public @Nullable String onPlaceholderRequest(Player one, Player two, String params) {
        return PlaceholderResolver.resolveRelational(plugin, one, two, params);
    }
}
