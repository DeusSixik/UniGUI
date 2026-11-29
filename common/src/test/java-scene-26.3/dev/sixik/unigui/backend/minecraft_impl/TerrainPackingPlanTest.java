package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.scene.Material;
import dev.sixik.unigui.api.scene.Mesh3D;
import dev.sixik.unigui.impl.render.SceneMeshData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Covers residency decisions before any GPU buffers are allocated. */
final class TerrainPackingPlanTest {
    /** An exact fit includes every opaque section and elides empty entries. */
    @Test
    void select_exactFit_keepsEveryOpaqueSection() {
        boolean[] packed = TerrainPackingPlan.select(
                new long[]{5, 0, 8}, new int[]{16, 32, -16}, 13, 13);

        assertArrayEquals(new boolean[]{true, false, true}, packed);
    }

    /** A budget-limited pack chooses higher sections first and preserves original order for equal heights. */
    @Test
    void select_overBudget_prioritizesHigherSectionsWithStableTies() {
        boolean[] packed = TerrainPackingPlan.select(
                new long[]{5, 5, 5, 5}, new int[]{-32, 16, 16, 32}, 20, 10);

        assertArrayEquals(new boolean[]{false, true, false, true}, packed);
    }

    /** A large or empty section cannot prevent later sections from using the remaining bytes. */
    @Test
    void select_oversizedSection_usesOtherEligibleGeometry() {
        boolean[] packed = TerrainPackingPlan.select(
                new long[]{9, 3, 0, 1}, new int[]{32, 16, 0, -16}, 13, 4);

        assertArrayEquals(new boolean[]{false, true, false, true}, packed);
    }

    /** An edit or deletion in a negative region leaves the other region's buffers reusable. */
    @Test
    void pages_afterLocalReplacement_preservesUnchangedRegion() {
        Mesh3D left = triangle(1), right = triangle(2);
        var original = new TerrainPackingPlan.Pages(72, 4096);
        original.add(-16, 0, Material.DEFAULT, left);
        original.add(0, 0, Material.DEFAULT, right);
        var cached = original.finish();

        var next = new TerrainPackingPlan.Pages(72, 4096);
        next.add(0, 0, Material.DEFAULT, right);
        next.add(-16, 0, Material.DEFAULT, triangle(1));
        var updated = next.finish();
        assertTrue(updated.getFirst().reuses(cached.get(1)));
        assertFalse(updated.getLast().reuses(cached.getFirst()));
        assertEquals(-1, updated.getLast().key().region().x());

        var removed = new TerrainPackingPlan.Pages(71, 4096);
        removed.add(0, 0, Material.DEFAULT, right);
        assertEquals(1, removed.finish().size());
        assertTrue(removed.finish().getFirst().reuses(cached.get(1)));
    }

    /** Checks that splits preserve indirect command order and account for both geometry buffers. */
    @Test
    void pages_atByteLimit_splitsWithinGroupWithoutSplittingMeshes() {
        Mesh3D first = triangle(1), second = triangle(2), third = triangle(3);
        int vertexBytes = 3 * SceneMeshData.VERTEX_BYTES;
        int indexBytes = 3 * Integer.BYTES;
        var plan = new TerrainPackingPlan.Pages(72, 2 * (vertexBytes + indexBytes));
        plan.add(0, 0, Material.DEFAULT, first);
        plan.add(16, 0, Material.DEFAULT, second);
        plan.add(32, 0, Material.DEFAULT, third);

        var pages = plan.finish();
        assertEquals(2, pages.size());
        assertEquals(List.of(first, second), pages.getFirst().meshes());
        assertEquals(List.of(third), pages.getLast().meshes());
        assertEquals(2 * vertexBytes, pages.getFirst().vertexBytes());
        assertEquals(indexBytes, pages.getLast().indexBytes());
        assertEquals(1, pages.getLast().key().number());
    }

    /**
     * Creates a new baked mesh identity with three local vertices.
     *
     * @param height Y coordinate of the top vertex in block units
     * @return a single-triangle mesh
     */
    private static Mesh3D triangle(float height) {
        return new Mesh3D(new float[]{0, 0, 0, 1, 0, 0, 0, height, 0}, null, null, null, new int[]{0, 1, 2});
    }
}
