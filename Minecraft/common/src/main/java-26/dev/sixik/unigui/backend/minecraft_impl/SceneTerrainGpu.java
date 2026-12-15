package dev.sixik.unigui.backend.minecraft_impl;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import dev.sixik.unigui.api.math.Mat4View;
import dev.sixik.unigui.api.scene.Material;
import dev.sixik.unigui.api.scene.StructureNode;

import java.util.List;

/**
 * Optional backend path for opaque terrain stored in shared vertex and index buffers.
 */
interface SceneTerrainGpu extends AutoCloseable {
    /**
     * Resolves persistent GPU batches after a terrain or block model change.
     *
     * @param structure terrain structure in the color pass
     * @param meshes    Minecraft block mesh cache of the active lighting mode
     * @return resident batches, empty if this scene should use ordinary draws
     */
    List<Batch> prepare(StructureNode structure, SceneBlockMeshes meshes);

    /**
     * @return sections that still need ordinary color draws or block entities
     */
    List<StructureNode.Section> unbatchedSections();

    /**
     * Checks whether a section's opaque geometry is resident.
     *
     * @param section section from the most recent preparation
     * @return true when its opaque surfaces are already covered by the GPU batches
     */
    boolean packsOpaque(StructureNode.Section section);

    /**
     * Builds the depth hierarchy from the current seed pass and generates the remaining indirect draws.
     *
     * @param target scene render target with the current camera's opaque depth
     * @param clip   canonical scene clip transform for the terrain
     * @param width  active viewport width in physical pixels
     * @param height active viewport height in physical pixels
     */
    void cull(UiGpu.Target target, Mat4View clip, float width, float height);

    /**
     * Releases the GPU resources.
     */
    @Override
    void close();

    /**
     * Draws one material batch.
     *
     * @param pass  open terrain pass
     * @param batch resident geometry group
     * @param seed  true for the draws selected in the preceding frame, false for newly visible draws
     */
    void draw(RenderPass pass, Batch batch, boolean seed);

    /**
     * @param material shared opaque block material
     * @param vertices buffer containing all vertices for this material
     * @param indices  buffer containing all section-local 32-bit indices
     * @param previous commands for the seed pass
     * @param late     commands for the newly visible color pass
     * @param count    number of candidate surfaces / indirect records
     */
    record Batch(Material material, GpuBufferSlice vertices, GpuBuffer indices,
                 GpuBuffer previous, GpuBuffer late, int count) {
    }
}
