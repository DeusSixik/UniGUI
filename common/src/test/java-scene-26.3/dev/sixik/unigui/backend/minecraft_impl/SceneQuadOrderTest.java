package dev.sixik.unigui.backend.minecraft_impl;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Comparator;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies depth ordering, stable ties, and the triangle winding of batched fluid quads. */
final class SceneQuadOrderTest {
    /** Rotating the camera reverses near and far quads without changing their two triangles. */
    @Test
    void update_reversedDepth_reordersQuadsAndPreservesTies() {
        SceneQuadOrder order = planesAtDepths(-2, -8, -8);
        ByteBuffer bytes = ByteBuffer.allocate(18 * Integer.BYTES);

        assertTrue(order.update(0, 0, 1));
        assertFalse(order.update(0, 0, 1));
        order.writeIndices(bytes);
        bytes.flip();
        int[] written = new int[18];
        bytes.asIntBuffer().get(written);
        assertArrayEquals(new int[]{4, 5, 6, 4, 6, 7, 8, 9, 10, 8, 10, 11, 0, 1, 2, 0, 2, 3}, written);

        assertTrue(order.update(0, 0, -1));
        bytes.clear();
        order.writeIndices(bytes);
        bytes.flip();
        bytes.asIntBuffer().get(written);
        assertArrayEquals(new int[]{0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7, 8, 9, 10, 8, 10, 11}, written);
    }

    /** Keeps the original or already uploaded indices when new coefficients preserve the order. */
    @Test
    void update_sameOrder_skipsUploadEvenWithNewCoefficients() {
        SceneQuadOrder order = planesAtDepths(-8, -8, -2);

        assertFalse(order.update(0, 0, 1));
        assertFalse(order.update(0.1, -0.1, 1));
        assertTrue(order.update(0, 0, -1));
        assertFalse(order.update(0.1, -0.1, -1));
    }

    /** Checks small rotations and near-reversals against a fresh stable sort, including the shift-budget fallback. */
    @Test
    void update_rotationsAndJumps_matchFreshDepthSort() {
        int side = 16;
        var builder = new SceneBlockMeshes.MeshBuilder(0, 0, 0);
        Integer[] expected = new Integer[side * side];
        for (int i = 0; i < expected.length; i++) {
            int x = i % side;
            int z = i / side;
            builder.addVertex(x, 0, z);
            builder.addVertex(x, 0, z + 1);
            builder.addVertex(x + 1, 0, z + 1);
            builder.addVertex(x + 1, 0, z);
            expected[i] = i;
        }
        SceneQuadOrder order = new SceneQuadOrder(builder.build());
        ByteBuffer bytes = ByteBuffer.allocate(expected.length * 6 * Integer.BYTES);
        int[] expectedQuads = new int[expected.length];
        int[] written = new int[expected.length];
        for (double angle : new double[]{0, 0.001, 0.002, Math.PI, Math.PI + 0.002, 1.5 * Math.PI, 0}) {
            double x = Math.sin(angle);
            double z = Math.cos(angle);
            Arrays.sort(expected, Comparator.<Integer>comparingDouble(i ->
                    x * (i % side + 0.5) + z * (i / side + 0.5)).thenComparingInt(Integer::intValue));
            order.update(x, 0, z);
            bytes.clear();
            order.writeIndices(bytes);
            for (int i = 0; i < expected.length; i++) {
                expectedQuads[i] = expected[i];
                written[i] = bytes.getInt(i * 6 * Integer.BYTES) / 4;
            }
            assertArrayEquals(expectedQuads, written, "angle " + angle);
        }
    }

    /**
     * Creates parallel unit quads with identical X and Y centers.
     *
     * @param depths local Z coordinates in mesh emission order
     * @return sort state initialized to the emission order
     */
    private static SceneQuadOrder planesAtDepths(int... depths) {
        var builder = new SceneBlockMeshes.MeshBuilder(0, 0, 0);
        for (int depth : depths) {
            builder.addVertex(0, 0, depth);
            builder.addVertex(1, 0, depth);
            builder.addVertex(1, 1, depth);
            builder.addVertex(0, 1, depth);
        }
        return new SceneQuadOrder(builder.build());
    }
}
