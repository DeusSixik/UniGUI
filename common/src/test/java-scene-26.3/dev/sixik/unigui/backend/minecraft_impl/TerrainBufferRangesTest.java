package dev.sixik.unigui.backend.minecraft_impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Validates allocation and coalescing within a shared terrain page. */
final class TerrainBufferRangesTest {
    /** A range released between two free spans joins both neighbors. */
    @Test
    void release_betweenFreeRanges_coalescesBothNeighbors() {
        var ranges = new TerrainBufferRanges(100);
        assertEquals(0, ranges.take(25));
        assertEquals(25, ranges.take(50));
        assertEquals(75, ranges.take(25));
        ranges.release(0, 25);
        ranges.release(75, 25);
        assertEquals(-1, ranges.take(50));

        ranges.release(25, 50);
        assertTrue(ranges.empty());
        assertEquals(0, ranges.take(100));
    }

    /** A page fragmented beyond the initial table capacity can recover its full span. */
    @Test
    void release_manyDisjointRanges_preservesAndCoalescesAllRanges() {
        var ranges = new TerrainBufferRanges(64);
        for (int i = 0; i < 64; i++) assertEquals(i, ranges.take(1));
        for (int i = 0; i < 64; i += 2) ranges.release(i, 1);
        assertEquals(-1, ranges.take(2));
        for (int i = 1; i < 64; i += 2) ranges.release(i, 1);
        assertTrue(ranges.empty());
    }

    /** An overlapping release is rejected before it changes the list of free spans. */
    @Test
    void release_overlapsExistingFreeSpan_rejectsInvalidRange() {
        var ranges = new TerrainBufferRanges(64);
        assertEquals(0, ranges.take(64));
        ranges.release(16, 16);
        assertThrows(IllegalArgumentException.class, () -> ranges.release(16, 16));
        assertThrows(IllegalArgumentException.class, () -> ranges.release(8, 16));
        assertEquals(16, ranges.take(16));
        assertEquals(-1, ranges.take(1));
    }
}
