package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.scene.Material;
import dev.sixik.unigui.api.scene.Mesh3D;
import dev.sixik.unigui.impl.render.SceneMeshData;
import it.unimi.dsi.fastutil.ints.IntArrays;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Chooses which section meshes can stay resident in the terrain GPU batches.
 */
final class TerrainPackingPlan {
    private TerrainPackingPlan() {
    }

    /**
     * Selects whole opaque sections in descending height order when the geometry exceeds the budget.
     * A section consuming {@code bytes[i]} fits when {@code bytes[i] <= remaining}. Its cost is then
     * subtracted from the remaining budget. Equal heights keep the input order.
     *
     * @param bytes   vertex and index bytes needed by each section, zero for sections without opaque geometry
     * @param bottomY local block height of the bottom face of each section
     * @param total   sum of the section geometry sizes in bytes
     * @param budget  maximum combined vertex and index bytes
     * @return an array indexed in the original section order, true for sections whose opaque geometry is packed
     */
    static boolean[] select(long[] bytes, int[] bottomY, long total, long budget) {
        boolean[] packed = new boolean[bytes.length];
        if (total <= budget) {
            for (int i = 0; i < bytes.length; i++) packed[i] = bytes[i] != 0;
            return packed;
        }
        int[] priority = new int[bytes.length];
        for (int i = 0; i < priority.length; i++) priority[i] = i;
        IntArrays.mergeSort(priority, (first, second) -> Integer.compare(bottomY[second], bottomY[first]));
        long remaining = budget;
        for (int section : priority) {
            long size = bytes[section];
            if (size == 0 || size > remaining) continue;
            packed[section] = true;
            remaining -= size;
        }
        return packed;
    }

    /**
     * Groups opaque meshes by horizontal region and render material before splitting them into GPU pages.
     */
    static final class Pages {
        /**
         * Base two logarithm of a region's side in local block units.
         */
        private final int regionShift;
        /**
         * Target cap for combined vertex and index bytes in a page.
         */
        private final int pageBytes;
        /**
         * Section geometry in structure order within each region and material.
         */
        private final LinkedHashMap<Region, ArrayList<Mesh3D>> groups = new LinkedHashMap<>();

        /**
         * Uses 4×4 chunks for typical previews and coarser regions for larger terrain to limit draw overhead.
         *
         * @param sections  number of sections in the structure
         * @param pageBytes byte cap for splitting large groups, except for indivisible meshes
         */
        Pages(int sections, int pageBytes) {
            regionShift = sections > 8192 ? 8 : sections > 2048 ? 7 : 6;
            this.pageBytes = pageBytes;
        }

        /**
         * Assigns a section mesh to its signed grid region, computed as {@code floor(block / 2^regionShift)}.
         *
         * @param x        first block X in the section
         * @param z        first block Z in the section
         * @param material opaque surface material
         * @param mesh     section mesh in structure-local coordinates
         */
        void add(int x, int z, Material material, Mesh3D mesh) {
            var region = new Region(material, x >> regionShift, z >> regionShift);
            groups.computeIfAbsent(region, ignored -> new ArrayList<>()).add(mesh);
        }

        /**
         * Splits each region independently so an insertion or deletion cannot move meshes between regions.
         *
         * @return ordered page plans with vertex and index buffers sized in bytes
         */
        List<Page> finish() {
            var pages = new ArrayList<Page>();
            for (var entry : groups.entrySet()) {
                Region region = entry.getKey();
                List<Mesh3D> meshes = entry.getValue();
                int start = 0, number = 0, vertexBytes = 0, indexBytes = 0;
                for (int i = 0; i < meshes.size(); i++) {
                    Mesh3D mesh = meshes.get(i);
                    int vertices = Math.multiplyExact(mesh.vertexCount(), SceneMeshData.VERTEX_BYTES);
                    int indices = Math.multiplyExact(mesh.indexCount(), Integer.BYTES);
                    if (i > start && (long) vertexBytes + indexBytes + vertices + indices > pageBytes) {
                        pages.add(new Page(new PageKey(region, number++), meshes.subList(start, i), vertexBytes, indexBytes));
                        start = i;
                        vertexBytes = indexBytes = 0;
                    }
                    vertexBytes += vertices;
                    indexBytes += indices;
                }
                pages.add(new Page(new PageKey(region, number), meshes.subList(start, meshes.size()), vertexBytes, indexBytes));
            }
            return pages;
        }
    }

    /**
     * @param material shared surface material
     * @param x        signed region index along X
     * @param z        signed region index along Z
     */
    record Region(Material material, int x, int z) {
    }

    /**
     * @param region spatial material group
     * @param number zero-based ordinal among its byte-limited pages
     */
    record PageKey(Region region, int number) {
    }

    /**
     * @param key         page identity within the current terrain
     * @param meshes      baked mesh identities in indirect command order
     * @param vertexBytes packed vertex buffer size in bytes
     * @param indexBytes  packed index buffer size in bytes
     */
    record Page(PageKey key, List<Mesh3D> meshes, int vertexBytes, int indexBytes) {
        /**
         * Keeps a compact snapshot of this page's own mesh identities.
         */
        Page {
            meshes = List.copyOf(meshes);
        }

        /**
         * Checks whether the page still uses the same baked meshes in the same order.
         *
         * @param previous cached page with the same key, or null
         * @return true if the previous buffers and indirect layout can be reused
         */
        boolean reuses(Page previous) {
            return previous != null && key.equals(previous.key) && meshes.equals(previous.meshes);
        }
    }
}
