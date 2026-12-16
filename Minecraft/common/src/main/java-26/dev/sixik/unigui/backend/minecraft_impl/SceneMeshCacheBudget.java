package dev.sixik.unigui.backend.minecraft_impl;

/**
 * Soft LRU limits for direct GPU mesh allocations in a scene renderer.
 */
enum SceneMeshCacheBudget {
    DEFAULT(64, 1024),
    TERRAIN(192, 4096),
    PACKED_TERRAIN(448, 12_288);

    /**
     * Recent scene render count during which the packed terrain cache can hold extra meshes.
     */
    private static final int TERRAIN_RETENTION_PASSES = 600;
    /**
     * Budget in bytes of vertex and index data, excluding unused space in GPU pages.
     */
    private final long bytes;
    /**
     * Mesh entry limit.
     */
    private final int entries;

    /**
     * @param mebibytes soft byte limit in MiB
     * @param entries   soft mesh count limit
     */
    SceneMeshCacheBudget(int mebibytes, int entries) {
        this.bytes = mebibytes * 1024L * 1024;
        this.entries = entries;
    }

    /**
     * Checks whether the cache can terminate trimming before inspecting its oldest entry.
     *
     * @param usedBytes currently cached geometry bytes
     * @param size      number of cached meshes
     * @return true if eviction is possible, depending on the oldest mesh's age
     */
    boolean needsTrimming(long usedBytes, int size) {
        SceneMeshCacheBudget floor = this == PACKED_TERRAIN ? TERRAIN : this;
        return floor.exceedsLimit(usedBytes, size);
    }

    /**
     * Decides whether to evict the oldest entry. Meshes used by either the color or shadow
     * pass of the current scene render stay cached. Extra Hi-Z capacity favors recently seen
     * geometry and shrinks toward the ordinary terrain budget as old entries expire.
     *
     * @param usedBytes currently cached geometry bytes
     * @param size      number of cached meshes
     * @param age       scene renders since the oldest mesh was last used, zero in the current render
     * @return true if the oldest entry should be evicted
     */
    boolean evictsOldest(long usedBytes, int size, long age) {
        if (age == 0) return false;
        if (this == PACKED_TERRAIN && age >= TERRAIN_RETENTION_PASSES) {
            return TERRAIN.exceedsLimit(usedBytes, size);
        }
        return exceedsLimit(usedBytes, size);
    }

    /**
     * @param usedBytes currently cached geometry bytes
     * @param size      number of cached meshes
     * @return whether either soft limit was exceeded
     */
    private boolean exceedsLimit(long usedBytes, int size) {
        return usedBytes > bytes || size > entries;
    }
}
