package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.scene.Mesh3D;
import it.unimi.dsi.fastutil.ints.IntArrays;
import it.unimi.dsi.fastutil.ints.IntComparator;

import java.nio.ByteBuffer;

/**
 * Sorts the indices of a terrain fluid mesh while leaving its vertex buffer untouched.
 */
final class SceneQuadOrder {
    /**
     * Quad centroids in mesh-local block coordinates, one value per array and quad.
     */
    private final float[] centersX, centersY, centersZ;
    /**
     * Reusable view-space depth keys, in scene units.
     */
    private final double[] depths;
    /**
     * Quad indices in emission order until the first update, then in their latest back-to-front order.
     */
    private final int[] order;
    /**
     * Orders equal depths by their original quad index.
     */
    private final IntComparator byDepth = this::compareDepth;
    /**
     * Local-to-view Z coefficients used for the current order, or NaN before the first sort.
     */
    private double lastX = Double.NaN, lastY, lastZ;

    /**
     * Reads the centroid of every consecutive group of four vertices.
     * Each component is {@code (v0 + v1 + v2 + v3) / 4}, where {@code vi} is the component of vertex i.
     *
     * @param mesh fluid geometry emitted as consecutive quads with indices in emission order
     */
    SceneQuadOrder(Mesh3D mesh) {
        int count = mesh.vertexCount() / 4;
        centersX = new float[count];
        centersY = new float[count];
        centersZ = new float[count];
        depths = new double[count];
        order = new int[count];
        for (int quad = 0; quad < count; quad++) {
            int vertex = quad * 4;
            centersX[quad] = center(mesh, vertex, 0);
            centersY[quad] = center(mesh, vertex, 1);
            centersZ[quad] = center(mesh, vertex, 2);
            order[quad] = quad;
        }
    }

    /**
     * Computes one component of the quad centroid.
     *
     * @param mesh   quad geometry
     * @param vertex index of the first of four consecutive vertices
     * @param axis   component index from 0 (X) through 2 (Z)
     * @return centroid component in local block coordinates
     */
    private static float center(Mesh3D mesh, int vertex, int axis) {
        return (mesh.position(vertex, axis) + mesh.position(vertex + 1, axis)
                + mesh.position(vertex + 2, axis) + mesh.position(vertex + 3, axis)) * 0.25f;
    }

    /**
     * Sorts by {@code depth = x * cx + y * cy + z * cz} for centroid {@code (cx, cy, cz)}.
     * The translation in the view matrix shifts all depths equally. Negative Z points away from the camera.
     *
     * @param x X coefficient of the local-to-view Z row
     * @param y Y coefficient of the local-to-view Z row
     * @param z Z coefficient of the local-to-view Z row
     * @return true if the quad order changed and the indices need uploading
     */
    boolean update(double x, double y, double z) {
        if (order.length < 2 || (x == lastX && y == lastY && z == lastZ)) return false;
        for (int i = 0; i < order.length; i++) {
            depths[i] = x * centersX[i] + y * centersY[i] + z * centersZ[i];
        }
        boolean changed = reorder();
        lastX = x;
        lastY = y;
        lastZ = z;
        return changed;
    }

    /**
     * Repairs the previous order using insertion sort. For a small change in view direction, most
     * quads stay in order. Large rotations can invert many pairs, so limit the number of shifts
     * to twice the quad count and finish with quicksort if that budget is exhausted.
     *
     * @return true if any quad moved
     */
    private boolean reorder() {
        int shiftBudget = 2 * order.length;
        int shiftsRemaining = shiftBudget;
        for (int i = 1; i < order.length; i++) {
            int quad = order[i];
            int previous = order[i - 1];
            if (compareDepth(previous, quad) <= 0) continue;
            int position = i;
            do {
                order[position--] = previous;
                if (--shiftsRemaining == 0) {
                    order[position] = quad;
                    IntArrays.quickSort(order, byDepth);
                    return true;
                }
                if (position == 0) break;
                previous = order[position - 1];
            } while (compareDepth(previous, quad) > 0);
            order[position] = quad;
        }
        return shiftsRemaining != shiftBudget;
    }

    /**
     * Compares two quads by view depth and then their emission order.
     *
     * @param first  index of the first quad
     * @param second index of the second quad
     * @return negative, zero or positive as the first quad sorts before, with, or after the second
     */
    private int compareDepth(int first, int second) {
        int depth = Double.compare(depths[first], depths[second]);
        return depth != 0 ? depth : Integer.compare(first, second);
    }

    /**
     * Writes the six 32-bit triangle indices of each quad in sorted order, preserving winding.
     *
     * @param output native-order buffer positioned at the first index to write
     */
    void writeIndices(ByteBuffer output) {
        for (int quad : order) {
            int v = quad * 4;
            output.putInt(v).putInt(v + 1).putInt(v + 2).putInt(v).putInt(v + 2).putInt(v + 3);
        }
    }
}
