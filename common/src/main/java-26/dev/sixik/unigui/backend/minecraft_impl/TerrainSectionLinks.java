package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.scene.StructureNode;

/**
 * Stores which section faces each connected group of non-opaque cells can reach.
 */
final class TerrainSectionLinks {
    /**
     * Six faces in opposite pairs: -X/+X, -Y/+Y, -Z/+Z.
     */
    static final int FACE_COUNT = 6;
    /**
     * Bitmask of all six faces.
     */
    private static final int ALL_FACES = (1 << FACE_COUNT) - 1;
    /**
     * Shared connectivity of an entirely open section, including absent sections.
     */
    static final TerrainSectionLinks OPEN = new TerrainSectionLinks(null, (1L << 36) - 1, (byte) ALL_FACES);
    /**
     * Cell marker for opaque geometry.
     */
    private static final byte OPAQUE = -1;
    /**
     * Cell marker for open space still awaiting a connected component.
     */
    private static final byte UNVISITED = -2;
    /**
     * Work marker for a voxel already queued in the current component.
     */
    private static final byte QUEUED = -3;
    /**
     * Index delta between neighboring voxels in section-local Y/Z/X order.
     */
    private static final int[] NEIGHBOR = {-1, 1, -256, 256, -16, 16};
    /**
     * Boundary face mask for each of the 4096 voxel indices.
     */
    private static final byte[] BOUNDARY = makeBoundaries();
    /**
     * Shared connectivity of a fully opaque section.
     */
    private static final TerrainSectionLinks CLOSED = new TerrainSectionLinks(null, 0, OPAQUE);
    /**
     * Face mask or OPAQUE per voxel in a mixed section, null for the uniform cases.
     */
    private final byte[] cells;
    /**
     * Six rows of six bits, indexed by the incoming face.
     */
    private final long connections;
    /**
     * Cell mask or OPAQUE used for a uniform section.
     */
    private final byte uniformCell;

    /**
     * Stores a completed section flood fill.
     *
     * @param cells       voxel masks in Y/Z/X order, null for a uniform section
     * @param connections packed face-to-face rows, from negative X through positive Z
     * @param uniformCell voxel value when the section is uniform
     */
    private TerrainSectionLinks(byte[] cells, long connections, byte uniformCell) {
        this.cells = cells;
        this.connections = connections;
        this.uniformCell = uniformCell;
    }

    /**
     * Precomputes the boundary faces for each voxel, so a flood never wraps at a section row or layer.
     *
     * @return one six-bit mask per section cell
     */
    private static byte[] makeBoundaries() {
        byte[] masks = new byte[StructureNode.Section.VOLUME];
        for (int cell = 0; cell < masks.length; cell++) {
            int x = StructureNode.Section.localX(cell);
            int y = StructureNode.Section.localY(cell);
            int z = StructureNode.Section.localZ(cell);
            int mask = 0;
            if (x == 0) mask |= 1;
            if (x == 15) mask |= 1 << 1;
            if (y == 0) mask |= 1 << 2;
            if (y == 15) mask |= 1 << 3;
            if (z == 0) mask |= 1 << 4;
            if (z == 15) mask |= 1 << 5;
            masks[cell] = (byte) mask;
        }
        return masks;
    }

    /**
     * Reads the exit mask of a specific open voxel for a camera inside this section.
     *
     * @param cell index in section-local Y/Z/X order
     * @return mask of the faces reachable from this cell, or zero for opaque cells
     */
    int fromCell(int cell) {
        return Math.max(0, cells == null ? uniformCell : cells[cell]);
    }

    /**
     * Extracts the six-bit row at offset {@code face * FACE_COUNT}.
     *
     * @param face incoming face index from zero through five
     * @return mask of faces reachable by any component that touches the incoming face
     */
    int fromFace(int face) {
        return (int) (connections >>> (face * FACE_COUNT)) & ALL_FACES;
    }

    /**
     * Reuses a work array and queue across section bakes on the render thread.
     */
    static final class Builder {
        /**
         * Mutable voxel classifications and completed face masks.
         */
        private final byte[] work = new byte[StructureNode.Section.VOLUME];
        /**
         * Cell indices of the current connected component, in flood-fill order.
         */
        private final int[] queue = new int[StructureNode.Section.VOLUME];

        /**
         * Floods each non-opaque component and gives its face mask to every voxel in the component.
         * A component touching several faces adds links from each one to all the others.
         *
         * @param section   occupied section with native block states
         * @param lastLayer last local Y included in the current visible slice, from zero through fifteen
         * @return immutable connectivity data for this section revision
         */
        TerrainSectionLinks build(StructureNode.Section section, int lastLayer) {
            int opaque = 0;
            int visibleCells = (lastLayer + 1) << 8;
            for (int cell = 0; cell < work.length; cell++) {
                boolean solid = cell < visibleCells && SceneTerrainOcclusion.isOpaque(section.state(cell));
                work[cell] = solid ? OPAQUE : UNVISITED;
                if (solid) opaque++;
            }
            if (opaque == 0) return OPEN;
            if (opaque == work.length) return CLOSED;
            long connections = 0;
            for (int cell = 0; cell < work.length; cell++) {
                if (work[cell] != UNVISITED) continue;
                int faces = flood(cell);
                for (int sides = faces; sides != 0; sides &= sides - 1) {
                    int face = Integer.numberOfTrailingZeros(sides);
                    connections |= (long) faces << (face * FACE_COUNT);
                }
            }
            return new TerrainSectionLinks(work.clone(), connections, (byte) 0);
        }

        /**
         * Finds one six-neighbor component and writes its exit mask into each of its visited cells.
         *
         * @param start first open voxel in the component
         * @return mask of section faces reached by the component
         */
        private int flood(int start) {
            queue[0] = start;
            work[start] = QUEUED;
            int tail = 1;
            int faces = 0;
            for (int head = 0; head < tail; head++) {
                int cell = queue[head];
                int boundary = BOUNDARY[cell];
                faces |= boundary;
                for (int sides = ALL_FACES ^ boundary; sides != 0; sides &= sides - 1) {
                    int next = cell + NEIGHBOR[Integer.numberOfTrailingZeros(sides)];
                    if (work[next] == UNVISITED) {
                        work[next] = QUEUED;
                        queue[tail++] = next;
                    }
                }
            }
            for (int i = 0; i < tail; i++) work[queue[i]] = (byte) faces;
            return faces;
        }
    }
}
