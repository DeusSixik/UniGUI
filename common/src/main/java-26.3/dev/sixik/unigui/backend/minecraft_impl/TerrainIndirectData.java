package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.scene.Mesh3D;

import java.nio.ByteBuffer;

/**
 * Layout shared between the terrain packer and the GL compute pass.
 */
final class TerrainIndirectData {
    /**
     * Two padded XYZ vectors and four unsigned integers per candidate.
     */
    static final int CANDIDATE_BYTES = 48;
    /**
     * OpenGL's five 32-bit fields per indexed indirect command.
     */
    static final int COMMAND_BYTES = 20;
    /**
     * Number of depth pixels covered by one cell at level zero along either axis.
     */
    static final int TILE = 8;
    /**
     * Table capacity for all supported texture dimensions.
     */
    static final int MAX_LEVELS = 16;

    /**
     * Writes an AABB and a draw range into the compute input buffer.
     *
     * @param output     buffer positioned at the next aligned candidate record
     * @param mesh       local geometry whose bounds contain every input vertex
     * @param firstIndex start of its range in shared index elements
     * @param baseVertex start of its range in shared vertex elements
     */
    static void writeCandidate(ByteBuffer output, Mesh3D mesh, int firstIndex, int baseVertex) {
        var bounds = mesh.bounds();
        output.putFloat(bounds.minX()).putFloat(bounds.minY()).putFloat(bounds.minZ()).putFloat(0);
        output.putFloat(bounds.maxX()).putFloat(bounds.maxY()).putFloat(bounds.maxZ()).putFloat(0);
        output.putInt(mesh.indexCount()).putInt(firstIndex).putInt(baseVertex).putInt(0);
    }

    /**
     * Fills the pyramid table with (width, height, offset) triples in cells. Level zero divides target
     * dimensions by TILE and rounds up. Later levels halve each dimension and round up.
     *
     * @param width      target width in pixels
     * @param height     target height in pixels
     * @param dimensions table with room for MAX_LEVELS triples
     * @return number of levels through the 1×1 level
     */
    static int layoutPyramid(int width, int height, int[] dimensions) {
        int x = (width + TILE - 1) / TILE, y = (height + TILE - 1) / TILE;
        int offset = 0;
        int level = 0;
        while (true) {
            int slot = level++ * 3;
            dimensions[slot] = x;
            dimensions[slot + 1] = y;
            dimensions[slot + 2] = offset;
            if (x == 1 && y == 1) return level;
            offset += x * y;
            x = (x + 1) / 2;
            y = (y + 1) / 2;
        }
    }
}
