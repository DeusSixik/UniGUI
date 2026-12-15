package dev.sixik.unigui.backend.minecraft_impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks when direct terrain meshes stay cached between camera visits.
 */
final class SceneMeshCacheBudgetTest {
    /**
     * Number of bytes in one MiB.
     */
    private static final long MIB = 1024L * 1024;

    /**
     * Retains recently used direct geometry when GPU batches coexist with ordinary draws.
     */
    @Test
    void evictsOldest_recentTerrainMesh_usesExpandedBudget() {
        assertTrue(SceneMeshCacheBudget.TERRAIN.evictsOldest(200 * MIB, 4097, 290));
        assertFalse(SceneMeshCacheBudget.PACKED_TERRAIN.evictsOldest(448 * MIB, 12_288, 290));
        assertTrue(SceneMeshCacheBudget.PACKED_TERRAIN.evictsOldest(448 * MIB + 1, 12_288, 290));
        assertTrue(SceneMeshCacheBudget.PACKED_TERRAIN.evictsOldest(448 * MIB, 12_289, 290));
    }

    /**
     * Ages unused data out of the extra terrain capacity while protecting the current frame.
     */
    @Test
    void evictsOldest_idleTerrainGeometry_returnsToBaseBudget() {
        var budget = SceneMeshCacheBudget.PACKED_TERRAIN;
        assertFalse(budget.needsTrimming(192 * MIB, 4096));
        assertTrue(budget.needsTrimming(192 * MIB + 1, 4096));
        assertFalse(budget.evictsOldest(500 * MIB, 15_000, 0));
        assertFalse(budget.evictsOldest(320 * MIB, 6000, 599));
        assertTrue(budget.evictsOldest(320 * MIB, 6000, 600));
        assertFalse(budget.evictsOldest(192 * MIB, 4096, 1000));
    }
}
