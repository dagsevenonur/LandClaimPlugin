package org.ayosynk.landClaimPlugin.commands;

import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.incendo.cloud.paper.util.sender.PlayerSource;
import org.incendo.cloud.suggestion.Suggestion;
import org.incendo.cloud.suggestion.SuggestionProvider;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Shared Cloud SuggestionProvider utilities that avoid synchronous
 * {@link Bukkit#getOfflinePlayers()} disk scans during tab completion.
 */
public final class OfflinePlayerSuggestions {

    private static final List<String> COMMON_AMOUNTS = List.of("1", "5", "10", "20", "50", "100");
    private static final List<String> SELECTORS = List.of("@p", "@s", "@r", "@a");
    private static final List<String> BOOLEAN_STATES = List.of("true", "false");
    private static final int MAX_RECENT_PLAYERS = 500;
    private static final int MAX_SUGGESTIONS = 100;

    // Lightweight bounded LRU of recently seen player names (pure in-memory, never scans playerdata/)
    private static final Map<UUID, String> RECENT_PLAYERS = Collections.synchronizedMap(
            new LinkedHashMap<>(128, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, String> eldest) {
                    return size() > MAX_RECENT_PLAYERS;
                }
            });

    private OfflinePlayerSuggestions() {}

    /**
     * Records a player's UUID and username in the bounded in-memory suggestion cache.
     */
    public static void recordKnownPlayer(UUID uuid, String name) {
        if (uuid != null && name != null && !name.isEmpty()) {
            RECENT_PLAYERS.put(uuid, name);
        }
    }

    /**
     * Suggests online players + recently seen players + selectors (for admin commands).
     */
    public static <C> SuggestionProvider<C> all() {
        return withSelectors();
    }

    /**
     * Suggests online players only (for player-facing invite / ban / trust commands).
     */
    public static <C> SuggestionProvider<C> playersOnly() {
        return SuggestionProvider.blocking((ctx, input) -> {
            String filter = lastTokenLower(input.remainingInput());
            List<Suggestion> suggestions = new ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                String name = online.getName();
                if (matchesFilter(name, filter)) {
                    suggestions.add(Suggestion.suggestion(name));
                    if (suggestions.size() >= MAX_SUGGESTIONS) break;
                }
            }
            return suggestions;
        });
    }

    /**
     * Suggests players currently banned from the sender's active claim profile.
     */
    public static <C> SuggestionProvider<C> profileBanned(ClaimManager claimManager) {
        return profileScopedUuids(claimManager, ClaimProfile::getBannedPlayers);
    }

    /**
     * Suggests members of the sender's active claim profile.
     */
    public static <C> SuggestionProvider<C> profileMembers(ClaimManager claimManager) {
        return profileScopedUuids(claimManager, p -> p.getMemberRoles().keySet());
    }

    /**
     * Suggests trusted players of the sender's active claim profile.
     */
    public static <C> SuggestionProvider<C> profileTrusted(ClaimManager claimManager) {
        return profileScopedUuids(claimManager, p -> p.getTrustedPlayerFlags().keySet());
    }

    private static <C> SuggestionProvider<C> profileScopedUuids(
            ClaimManager claimManager, Function<ClaimProfile, Collection<UUID>> extractor) {
        return SuggestionProvider.blocking((ctx, input) -> {
            List<Suggestion> suggestions = new ArrayList<>();
            Object sender = ctx.sender();
            if (!(sender instanceof PlayerSource playerSource)) {
                return suggestions;
            }
            Player player = playerSource.source();
            ClaimProfile profile = claimManager.getActiveProfile(player);
            if (profile == null) {
                return suggestions;
            }
            String filter = lastTokenLower(input.remainingInput());
            for (UUID targetId : extractor.apply(profile)) {
                String name = resolveCachedName(targetId);
                if (name != null && matchesFilter(name, filter)) {
                    suggestions.add(Suggestion.suggestion(name));
                    if (suggestions.size() >= MAX_SUGGESTIONS) break;
                }
            }
            return suggestions;
        });
    }

    public static <C> SuggestionProvider<C> withSelectors() {
        return SuggestionProvider.blocking((ctx, input) -> {
            String filter = lastTokenLower(input.remainingInput());
            List<Suggestion> suggestions = new ArrayList<>();
            for (String selector : SELECTORS) {
                if (matchesFilter(selector, filter)) {
                    suggestions.add(Suggestion.suggestion(selector));
                }
            }
            addOnlineAndRecentPlayers(suggestions, "", filter);
            return suggestions;
        });
    }

    public static <C> SuggestionProvider<C> adminChunk() {
        return SuggestionProvider.blocking((ctx, input) -> {
            String remaining = input.remainingInput();
            List<Suggestion> suggestions = new ArrayList<>();

            int lastSpace = remaining.lastIndexOf(' ');
            if (lastSpace == -1) {
                String filter = remaining.toLowerCase(Locale.ROOT);
                for (String selector : SELECTORS) {
                    if (matchesFilter(selector, filter)) {
                        suggestions.add(Suggestion.suggestion(selector));
                    }
                }
                for (String amount : COMMON_AMOUNTS) {
                    if (matchesFilter(amount, filter)) {
                        suggestions.add(Suggestion.suggestion(amount));
                    }
                }
                addOnlineAndRecentPlayers(suggestions, "", filter);
                return suggestions;
            }

            String prefix = remaining.substring(0, lastSpace + 1);
            String firstToken = remaining.substring(0, lastSpace).trim();
            String tokenFilter = remaining.substring(lastSpace + 1).toLowerCase(Locale.ROOT);

            if (isPositiveInt(firstToken)) {
                for (String selector : SELECTORS) {
                    if (matchesFilter(selector, tokenFilter)) {
                        suggestions.add(Suggestion.suggestion(prefix + selector));
                    }
                }
                addOnlineAndRecentPlayers(suggestions, prefix, tokenFilter);
            } else {
                for (String amount : COMMON_AMOUNTS) {
                    if (matchesFilter(amount, tokenFilter)) {
                        suggestions.add(Suggestion.suggestion(prefix + amount));
                    }
                }
            }

            return suggestions;
        });
    }

    public static <C> SuggestionProvider<C> decayExempt() {
        return SuggestionProvider.blocking((ctx, input) -> {
            String remaining = input.remainingInput();
            List<Suggestion> suggestions = new ArrayList<>();

            int lastSpace = remaining.lastIndexOf(' ');
            if (lastSpace == -1) {
                String filter = remaining.toLowerCase(Locale.ROOT);
                for (String selector : SELECTORS) {
                    if (matchesFilter(selector, filter)) {
                        suggestions.add(Suggestion.suggestion(selector));
                    }
                }
                addOnlineAndRecentPlayers(suggestions, "", filter);
                return suggestions;
            }

            String prefix = remaining.substring(0, lastSpace + 1);
            String tokenFilter = remaining.substring(lastSpace + 1).toLowerCase(Locale.ROOT);
            for (String state : BOOLEAN_STATES) {
                if (matchesFilter(state, tokenFilter)) {
                    suggestions.add(Suggestion.suggestion(prefix + state));
                }
            }

            return suggestions;
        });
    }

    private static void addOnlineAndRecentPlayers(List<Suggestion> out, String prefix, String filterLower) {
        Set<String> seen = new LinkedHashSet<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            String name = online.getName();
            if (name != null && !name.isEmpty() && matchesFilter(name, filterLower) && seen.add(name.toLowerCase(Locale.ROOT))) {
                out.add(Suggestion.suggestion(prefix + name));
                if (out.size() >= MAX_SUGGESTIONS) return;
            }
        }
        List<String> recentSnapshot;
        synchronized (RECENT_PLAYERS) {
            recentSnapshot = new ArrayList<>(RECENT_PLAYERS.values());
        }
        for (String name : recentSnapshot) {
            if (name != null && !name.isEmpty() && matchesFilter(name, filterLower) && seen.add(name.toLowerCase(Locale.ROOT))) {
                out.add(Suggestion.suggestion(prefix + name));
                if (out.size() >= MAX_SUGGESTIONS) return;
            }
        }
    }

    private static String resolveCachedName(UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            return online.getName();
        }
        String cached = RECENT_PLAYERS.get(uuid);
        if (cached != null) {
            return cached;
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
        String name = offline.getName();
        if (name != null && !name.isEmpty()) {
            RECENT_PLAYERS.put(uuid, name);
        }
        return name;
    }

    private static String lastTokenLower(String input) {
        if (input == null || input.isEmpty()) return "";
        int lastSpace = input.lastIndexOf(' ');
        String token = lastSpace >= 0 ? input.substring(lastSpace + 1) : input;
        return token.toLowerCase(Locale.ROOT);
    }

    private static boolean matchesFilter(String candidate, String filterLower) {
        if (filterLower == null || filterLower.isEmpty()) return true;
        return candidate.toLowerCase(Locale.ROOT).startsWith(filterLower);
    }

    private static boolean isPositiveInt(String s) {
        if (s == null || s.isEmpty()) return false;
        try {
            return Integer.parseInt(s) > 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
