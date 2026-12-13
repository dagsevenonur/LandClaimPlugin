package org.ayosynk.landClaimPlugin.map;

import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.managers.ClaimManager;
import org.ayosynk.landClaimPlugin.models.ChunkPosition;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapCursor;
import org.bukkit.map.MapCursorCollection;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.map.MinecraftFont;

import java.awt.Color;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TerritoryMapRenderer extends MapRenderer {

    public enum ZoomLevel {
        OVERVIEW(16, 8),
        DETAIL(8, 16);

        public final int chunksPerAxis;
        public final int pixelsPerChunk;

        ZoomLevel(int chunksPerAxis, int pixelsPerChunk) {
            this.chunksPerAxis = chunksPerAxis;
            this.pixelsPerChunk = pixelsPerChunk;
        }

        public ZoomLevel next() {
            return this == OVERVIEW ? DETAIL : OVERVIEW;
        }
    }

    private record RenderState(
            String worldName,
            int pixelOffsetX,
            int pixelOffsetZ,
            ZoomLevel zoom,
            byte cursorYaw,
            long lastFullRenderMs) {
    }

    private static final long FULL_REFRESH_INTERVAL_MS = 1000L;

    private final LandClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final ConcurrentHashMap<UUID, ZoomLevel> playerZoomMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, RenderState> lastRenderStateMap = new ConcurrentHashMap<>();
    private final Map<String, Color> hexColorCache = new ConcurrentHashMap<>();

    private static final Color COLOR_WILDERNESS = new Color(40, 44, 52);
    private static final Color COLOR_GRID = new Color(25, 27, 32);
    private static final Color COLOR_OWN = new Color(46, 204, 113);
    private static final Color COLOR_ALLY = new Color(155, 89, 182);
    private static final Color COLOR_MEMBER = new Color(52, 152, 219);
    private static final Color COLOR_OTHER = new Color(231, 76, 60);

    public TerritoryMapRenderer(LandClaimPlugin plugin) {
        super(true);
        this.plugin = plugin;
        this.claimManager = plugin.getClaimManager();
    }

    public ZoomLevel getZoom(UUID playerId) {
        return playerZoomMap.getOrDefault(playerId, ZoomLevel.OVERVIEW);
    }

    public ZoomLevel toggleZoom(UUID playerId) {
        ZoomLevel next = getZoom(playerId).next();
        playerZoomMap.put(playerId, next);
        lastRenderStateMap.remove(playerId); // Force immediate redraw on zoom toggle
        return next;
    }

    public void cleanupPlayer(UUID playerId) {
        if (playerId == null) return;
        playerZoomMap.remove(playerId);
        lastRenderStateMap.remove(playerId);
    }

    @Override
    public void render(MapView view, MapCanvas canvas, Player player) {
        Location loc = player.getLocation();
        if (loc.getWorld() == null) return;

        UUID playerId = player.getUniqueId();
        String worldName = loc.getWorld().getName();
        ZoomLevel zoom = getZoom(playerId);
        int pxPerChunk = zoom.pixelsPerChunk;
        double pixelScale = (double) pxPerChunk / 16.0;

        int pixelOffsetX = (int) Math.floor(loc.getX() * pixelScale);
        int pixelOffsetZ = (int) Math.floor(loc.getZ() * pixelScale);
        byte cursorYaw = (byte) Math.round((loc.getYaw() * 16.0f) / 360.0f);
        if (cursorYaw < 0) cursorYaw += 16;
        if (cursorYaw > 15) cursorYaw = 0;

        long now = System.currentTimeMillis();
        RenderState prev = lastRenderStateMap.get(playerId);
        boolean needsFullRedraw = prev == null
                || prev.zoom() != zoom
                || !prev.worldName().equals(worldName)
                || prev.pixelOffsetX() != pixelOffsetX
                || prev.pixelOffsetZ() != pixelOffsetZ
                || (now - prev.lastFullRenderMs()) >= FULL_REFRESH_INTERVAL_MS;

        if (!needsFullRedraw) {
            // Only update player cursor if heading changed
            if (prev.cursorYaw() != cursorYaw) {
                updateCursor(canvas, cursorYaw);
                lastRenderStateMap.put(playerId, new RenderState(
                        worldName, pixelOffsetX, pixelOffsetZ, zoom, cursorYaw, prev.lastFullRenderMs()));
            }
            return;
        }

        int centerChunkX = loc.getBlockX() >> 4;
        int centerChunkZ = loc.getBlockZ() >> 4;
        int chunkRadius = (zoom.chunksPerAxis / 2) + 1;

        ClaimProfile playerProfile = claimManager.getActiveProfile(player);

        for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
            for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
                int chunkX = centerChunkX + dx;
                int chunkZ = centerChunkZ + dz;

                int startX = 64 + (int) Math.floor(((chunkX << 4) - loc.getX()) * pixelScale);
                int startZ = 64 + (int) Math.floor(((chunkZ << 4) - loc.getZ()) * pixelScale);

                if (startX + pxPerChunk <= 0 || startX >= 128 ||
                    startZ + pxPerChunk <= 0 || startZ >= 128) {
                    continue;
                }

                ChunkPosition pos = new ChunkPosition(worldName, chunkX, chunkZ);
                ClaimProfile chunkProfile = claimManager.getProfileAt(pos);
                Color fillColor = getFillColor(chunkProfile, playerId, playerProfile);

                for (int x = 0; x < pxPerChunk; x++) {
                    int canvasX = startX + x;
                    if (canvasX < 0 || canvasX >= 128) continue;

                    for (int z = 0; z < pxPerChunk; z++) {
                        int canvasZ = startZ + z;
                        if (canvasZ < 0 || canvasZ >= 128) continue;

                        if (x == 0 || z == 0 || x == pxPerChunk - 1 || z == pxPerChunk - 1) {
                            canvas.setPixelColor(canvasX, canvasZ, COLOR_GRID);
                        } else {
                            canvas.setPixelColor(canvasX, canvasZ, fillColor);
                        }
                    }
                }
            }
        }

        updateCursor(canvas, cursorYaw);

        ClaimProfile currentProfile = claimManager.getProfileAt(new ChunkPosition(worldName, centerChunkX, centerChunkZ));
        String rawLabel = currentProfile != null && currentProfile.getName() != null
                ? currentProfile.getName()
                : "Wilderness";
        String safeLabel = sanitizeForMapFont(rawLabel, 14);
        canvas.drawText(4, 4, MinecraftFont.Font, safeLabel);

        lastRenderStateMap.put(playerId, new RenderState(
                worldName, pixelOffsetX, pixelOffsetZ, zoom, cursorYaw, now));
    }

    private static void updateCursor(MapCanvas canvas, byte cursorYaw) {
        MapCursorCollection cursors = canvas.getCursors();
        while (cursors.size() > 0) {
            cursors.removeCursor(cursors.getCursor(0));
        }
        cursors.addCursor(new MapCursor((byte) 0, (byte) 0, cursorYaw, MapCursor.Type.PLAYER, true));
    }

    private Color getFillColor(ClaimProfile profile, UUID viewerId, ClaimProfile viewerProfile) {
        if (profile == null) {
            return COLOR_WILDERNESS;
        }

        String claimHex = profile.getClaimColor();
        if (claimHex != null && !claimHex.isEmpty()) {
            Color cached = decodeHexCached(claimHex);
            if (cached != null) {
                return cached;
            }
        }

        if (profile.isOwner(viewerId)) {
            return COLOR_OWN;
        }

        if (profile.isMember(viewerId) || profile.isTrusted(viewerId)) {
            return COLOR_MEMBER;
        }

        if (viewerProfile != null && viewerProfile.hasAlly(profile.getProfileId())) {
            return COLOR_ALLY;
        }

        return COLOR_OTHER;
    }

    private Color decodeHexCached(String hex) {
        String key = hex.toUpperCase(Locale.ROOT);
        Color cached = hexColorCache.get(key);
        if (cached != null) {
            return cached;
        }
        try {
            Color parsed = Color.decode(key);
            if (hexColorCache.size() < 256) {
                hexColorCache.put(key, parsed);
            }
            return parsed;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /**
     * Transliterates Turkish / accented Unicode characters to ASCII and strips any
     * characters unsupported by {@link MinecraftFont#Font} so {@code drawText} never throws.
     */
    private static String sanitizeForMapFont(String input, int maxLen) {
        if (input == null || input.isEmpty()) {
            return "Claim";
        }
        // Handle Turkish dotless/dotted I explicitly before NFD decomposition
        String pre = input
                .replace('\u0130', 'I') // İ
                .replace('\u0131', 'i') // ı
                .replace('\u015E', 'S') // Ş
                .replace('\u015F', 's') // ş
                .replace('\u011E', 'G') // Ğ
                .replace('\u011F', 'g'); // ğ

        String normalized = Normalizer.normalize(pre, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(Math.min(normalized.length(), maxLen));
        for (int i = 0; i < normalized.length() && sb.length() < maxLen; i++) {
            char c = normalized.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) {
                continue;
            }
            if (c == ' ' || MinecraftFont.Font.getChar(c) != null) {
                sb.append(c);
            }
        }
        String result = sb.toString().trim();
        return result.isEmpty() ? "Claim" : result;
    }
}
