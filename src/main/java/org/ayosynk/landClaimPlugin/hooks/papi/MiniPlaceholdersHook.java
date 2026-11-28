package org.ayosynk.landClaimPlugin.hooks.papi;

import io.github.miniplaceholders.api.Expansion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.Tag;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.bukkit.entity.Player;

import java.util.List;

public class MiniPlaceholdersHook {

    private static final List<String> AUDIENCE_KEYS = List.of(
            "owner", "owner_plain", "owner_minimessage", "owner_uuid",
            "name", "name_plain", "name_minimessage", "color",
            "is_claimed", "members", "allies", "warps", "banned",
            "size", "pvp", "role",
            "in_own_claim", "is_member", "is_trusted", "is_ally", "is_banned",
            "world", "x", "z",
            "profile", "profile_plain", "profile_minimessage", "profile_color",
            "profile_members", "profile_roles", "profile_allies", "profile_warps", "profile_pvp",
            "chunks", "chunks_used", "total_chunks",
            "limit", "chunks_max", "limit_formatted",
            "chunks_remaining", "remaining_chunks",
            "bonus_blocks", "profiles_count", "profiles_max",
            "auto_claim", "auto_unclaim"
    );

    private static final List<String> RELATIONAL_KEYS = List.of(
            "relation", "is_ally", "is_member", "is_trusted", "is_banned", "same_claim"
    );

    private final Expansion expansion;

    public MiniPlaceholdersHook(LandClaimPlugin plugin) {
        Expansion.Builder builder = Expansion.builder("landclaim")
                .filter(Player.class);

        for (String key : AUDIENCE_KEYS) {
            boolean miniMessageTag = key.endsWith("_minimessage");
            builder.audiencePlaceholder(key, (audience, queue, ctx) -> {
                if (!(audience instanceof Player player)) {
                    return null;
                }
                String value = PlaceholderResolver.resolve(plugin, player, key);
                if (value == null) {
                    return null;
                }
                return miniMessageTag
                        ? Tag.preProcessParsed(value)
                        : Tag.selfClosingInserting(Component.text(value));
            });
        }

        builder.audiencePlaceholder("message", (audience, queue, ctx) -> {
            if (!(audience instanceof Player player) || !queue.hasNext()) {
                return null;
            }
            String msgKey = queue.pop().value();
            String value = PlaceholderResolver.resolve(plugin, player, "message:" + msgKey);
            return value != null ? Tag.preProcessParsed(value) : null;
        });

        for (String key : RELATIONAL_KEYS) {
            builder.relationalPlaceholder(key, (viewer, target, queue, ctx) -> {
                if (!(viewer instanceof Player p1) || !(target instanceof Player p2)) {
                    return null;
                }
                String value = PlaceholderResolver.resolveRelational(plugin, p1, p2, key);
                return value != null ? Tag.selfClosingInserting(Component.text(value)) : null;
            });
        }

        this.expansion = builder.build();
        this.expansion.register();
    }

    public void unregister() {
        if (expansion != null && expansion.registered()) {
            expansion.unregister();
        }
    }
}
