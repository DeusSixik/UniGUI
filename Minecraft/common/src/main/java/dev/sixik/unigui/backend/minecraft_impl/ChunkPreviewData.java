package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.scene.StructureNode;

import java.util.List;

/**
 * Snapshot of a generated block region (e.g. a 3x3 chunk grid of 48xHx48 blocks) ready
 * to be applied with {@link StructureNode#replaceSections} on the UI thread.
 *
 * @param chunkX       center chunk X coordinate
 * @param chunkZ       center chunk Z coordinate
 * @param sizeX        region width along X in blocks (multiple of 16)
 * @param sizeZ        region depth along Z in blocks (multiple of 16)
 * @param seed         world seed used for generation
 * @param minY         lowest block Y (inclusive)
 * @param height       vertical span in blocks
 * @param surfaceY     highest non-air Y near the center chunk
 * @param nonAirCount  number of non-air blocks stored in the sections
 * @param generationMs elapsed generation time in milliseconds
 * @param sections     nonempty sections in preview-local coordinates, with cell arrays handed off by the generator
 */
public record ChunkPreviewData(
        int chunkX,
        int chunkZ,
        int sizeX,
        int sizeZ,
        long seed,
        int minY,
        int height,
        int surfaceY,
        int nonAirCount,
        long generationMs,
        List<StructureNode.SectionUpdate> sections
) {
    /**
     * Copies the list of sections before the snapshot is handed to the client thread.
     */
    public ChunkPreviewData {
        sections = List.copyOf(sections);
    }
}
