package org.ayosynk.landClaimPlugin.models;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EdgeMergingTest {

    @Test
    void edgeNormalizesReversedCoordinates() {
        Edge a = new Edge(0, 0, 16, 0);
        Edge b = new Edge(16, 0, 0, 0);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertTrue(a.isHorizontal());
        assertFalse(a.isVertical());

        Edge v1 = new Edge(16, 0, 16, 16);
        Edge v2 = new Edge(16, 16, 16, 0);
        assertEquals(v1, v2);
        assertEquals(v1.hashCode(), v2.hashCode());
        assertTrue(v1.isVertical());
        assertFalse(v1.isHorizontal());
    }

    @Test
    void mergedOuterEdgesCancelSharedInteriorBorders() {
        // 1 chunk => 4 outer edges
        assertEquals(4, computeOuterEdges(Set.of(new ChunkPosition("world", 0, 0))).size());

        // 2 adjacent chunks => 6 outer edges (1 shared edge cancelled)
        assertEquals(6, computeOuterEdges(Set.of(
                new ChunkPosition("world", 0, 0),
                new ChunkPosition("world", 1, 0)
        )).size());

        // 2x2 square => 8 outer edges (4 shared interior edges cancelled)
        assertEquals(8, computeOuterEdges(Set.of(
                new ChunkPosition("world", 0, 0),
                new ChunkPosition("world", 1, 0),
                new ChunkPosition("world", 0, 1),
                new ChunkPosition("world", 1, 1)
        )).size());

        // 2 disconnected chunks => 8 outer edges
        assertEquals(8, computeOuterEdges(Set.of(
                new ChunkPosition("world", 0, 0),
                new ChunkPosition("world", 5, 5)
        )).size());
    }

    private static Set<Edge> computeOuterEdges(Set<ChunkPosition> claims) {
        Map<Edge, Integer> counts = new HashMap<>();
        for (ChunkPosition c : claims) {
            int minX = c.x() << 4;
            int minZ = c.z() << 4;
            int maxX = minX + 16;
            int maxZ = minZ + 16;
            for (Edge e : new Edge[]{
                    new Edge(minX, minZ, maxX, minZ),
                    new Edge(minX, maxZ, maxX, maxZ),
                    new Edge(minX, minZ, minX, maxZ),
                    new Edge(maxX, minZ, maxX, maxZ)
            }) {
                counts.merge(e, 1, Integer::sum);
            }
        }
        Set<Edge> outer = new HashSet<>();
        for (Map.Entry<Edge, Integer> entry : counts.entrySet()) {
            if (entry.getValue() == 1) {
                outer.add(entry.getKey());
            }
        }
        return outer;
    }
}
