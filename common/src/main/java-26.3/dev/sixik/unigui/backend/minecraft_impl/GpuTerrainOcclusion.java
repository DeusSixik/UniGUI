package dev.sixik.unigui.backend.minecraft_impl;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuOutOfMemoryException;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.api.math.Mat4View;
import dev.sixik.unigui.api.scene.Material;
import dev.sixik.unigui.api.scene.Mesh3D;
import dev.sixik.unigui.api.scene.StructureNode;
import dev.sixik.unigui.impl.render.SceneMeshData;
import org.lwjgl.opengl.ARBComputeShader;
import org.lwjgl.opengl.ARBShaderImageLoadStore;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** OpenGL Hi-Z culling for the static opaque block batches of a 26.3 terrain preview. */
final class GpuTerrainOcclusion implements SceneTerrainGpu {
    /** Maximum combined bytes of the extra resident vertex and index buffers. */
    private static final long GEOMETRY_BUDGET = 256L * 1024 * 1024;
    /** Target maximum vertex plus index bytes per material batch, unless one section mesh alone is larger. */
    private static final int PAGE_BYTES = 64 * 1024 * 1024;
    /** Compute workgroup size in the X direction for section commands. */
    private static final int CULL_GROUP = 64;
    /** Compute workgroup width and height for the depth reducer. */
    private static final int REDUCE_GROUP = 8;
    /** Cached uniforms and programs for reduction and visibility. */
    private final ReduceProgram reduce;
    private final CullProgram cull;
    /** Previous GL SSBO bindings restored after dispatch. */
    private final int[] storageBindings = new int[4];
    /** Indexed storage binding offsets and lengths in bytes. */
    private final long[] storageOffsets = new long[4], storageLengths = new long[4];
    /** Pyramid width, height and start offset in cells, repeated for each level. */
    private final int[] pyramid = new int[TerrainIndirectData.MAX_LEVELS * 3];
    /** Cached terrain identity, or null before the first bake. */
    private WeakReference<StructureNode> owner;
    /** Block geometry revision used by the most recent preparation. */
    private long revision;
    /** Block cache whose material/shading mode produced the current batch. */
    private SceneBlockMeshes source;
    /** Resource generation used by the current meshes. */
    private long resourceRevision;
    /** GPU pages matched by material and spatial region across revisions. */
    private Map<TerrainPackingPlan.PageKey, GpuPage> pages = Map.of();
    /** Batches visible to the scene renderer. */
    private List<Batch> batches = List.of();
    /** Compute input buffers in the same order as batches. */
    private List<GpuBuffer> candidates = List.of();
    /** Sections that still contain geometry needing the ordinary color renderer. */
    private List<StructureNode.Section> unbatched = List.of();
    /** Sections whose opaque geometry was included in the current batches. */
    private Set<StructureNode.Section> packedOpaque = Set.of();
    /** Scratch hierarchy in reversed window-depth values. */
    private int depthBuffer;
    /** Number of floats currently allocated for the hierarchy. */
    private int depthCapacity;
    /** Whether the prior indirect commands have been initialized by the cull pass. */
    private boolean hasSeed;

    /**
     * Attempts to compile the compute programs on OpenGL, with the ordinary section path as a fallback.
     *
     * @return supported backend or null
     */
    static GpuTerrainOcclusion create() {
        if (Boolean.getBoolean("unigui.scene.disableGpuOcclusion") || !MinecraftGpuCompat.openGl()) return null;
        var caps = GL.getCapabilities();
        if (caps.glDispatchCompute == 0 || caps.glMemoryBarrier == 0
                || (!caps.OpenGL43 && (!caps.GL_ARB_compute_shader || !caps.GL_ARB_shader_storage_buffer_object))
                || !RenderSystem.getDevice().getDeviceInfo().features().multiDrawIndirect()) return null;
        String header = caps.OpenGL43 ? "#version 430 core\n" : TerrainOcclusionShaders.EXTENSION_HEADER;
        int reduce = 0, cull = 0;
        try {
            reduce = compile(header + TerrainOcclusionShaders.REDUCE);
            cull = compile(header + TerrainOcclusionShaders.CULL);
            return new GpuTerrainOcclusion(reduce, cull);
        } catch (IllegalStateException failure) {
            if (reduce != 0) GL20C.glDeleteProgram(reduce);
            if (cull != 0) GL20C.glDeleteProgram(cull);
            UniGuiRuntime.logger(GpuTerrainOcclusion.class).warn("UniGUI terrain compute unavailable: {}", failure.getMessage());
            return null;
        }
    }

    /**
     * Takes ownership of the two linked programs.
     *
     * @param reduceProgram depth reducer program ID
     * @param cullProgram candidate culling program ID
     */
    private GpuTerrainOcclusion(int reduceProgram, int cullProgram) {
        reduce = new ReduceProgram(reduceProgram, uniform(reduceProgram, "Source"), uniform(reduceProgram, "Destination"));
        cull = new CullProgram(cullProgram, uniform(cullProgram, "Clip"), uniform(cullProgram, "ViewSize"),
                uniform(cullProgram, "TargetSize"), uniform(cullProgram, "Count"), uniform(cullProgram, "Levels"),
                uniform(cullProgram, "Pyramid[0]"));
    }

    /** {@inheritDoc} */
    @Override
    public List<Batch> prepare(StructureNode structure, SceneBlockMeshes meshes) {
        long geometryRevision = structure.blockGeometryRevision();
        long resources = meshes.resourceRevision();
        boolean sameInputs = owner != null && owner.refersTo(structure) && source == meshes && resourceRevision == resources;
        if (sameInputs && revision == geometryRevision) return batches;

        int topY = structure.topVisibleY();
        var sections = structure.sections().toArray(StructureNode.Section[]::new);
        var geometry = new ArrayList<List<SceneBlockMeshes.Surface>>(sections.length);
        long[] opaqueBytes = new long[sections.length];
        int[] bottomY = new int[sections.length];
        long bytes = 0;
        for (int i = 0; i < sections.length; i++) {
            StructureNode.Section section = sections[i];
            bottomY[i] = section.minBlockY();
            List<SceneBlockMeshes.Surface> surfaces = bottomY[i] <= topY
                    ? meshes.section(structure, section) : List.of();
            geometry.add(surfaces);
            for (SceneBlockMeshes.Surface surface : surfaces) {
                if (surface.material().alphaMode() == Material.AlphaMode.OPAQUE) {
                    Mesh3D mesh = surface.mesh();
                    opaqueBytes[i] += (long) mesh.vertexCount() * SceneMeshData.VERTEX_BYTES
                            + (long) mesh.indexCount() * Integer.BYTES;
                }
            }
            bytes += opaqueBytes[i];
        }

        boolean[] selected = TerrainPackingPlan.select(opaqueBytes, bottomY, bytes, GEOMETRY_BUDGET);
        var plan = new TerrainPackingPlan.Pages(sections.length, PAGE_BYTES);
        var remaining = new ArrayList<StructureNode.Section>();
        var resident = new HashSet<StructureNode.Section>();
        long residentBytes = 0;
        for (int i = 0; i < sections.length; i++) {
            if (bottomY[i] > topY) continue;
            StructureNode.Section section = sections[i];
            boolean ordinary = section.blockEntityCount() > 0;
            if (selected[i]) {
                resident.add(section);
                residentBytes += opaqueBytes[i];
            }
            for (SceneBlockMeshes.Surface surface : geometry.get(i)) {
                Material material = surface.material();
                if (!selected[i] || material.alphaMode() != Material.AlphaMode.OPAQUE) {
                    ordinary = true;
                    continue;
                }
                plan.add(section.minBlockX(), section.minBlockZ(), material, surface.mesh());
            }
            if (ordinary) remaining.add(section);
        }
        var plannedPages = plan.finish();
        var nextPages = new LinkedHashMap<TerrainPackingPlan.PageKey, GpuPage>();
        var nextBatches = new ArrayList<Batch>(plannedPages.size());
        var nextCandidates = new ArrayList<GpuBuffer>(plannedPages.size());
        boolean reused = false;
        try {
            for (var page : plannedPages) {
                GpuPage previous = sameInputs ? pages.get(page.key()) : null;
                if (previous == null || !page.reuses(previous.plan())) {
                    previous = packPage(page);
                } else {
                    reused = true;
                }
                nextPages.put(page.key(), previous);
                nextBatches.add(previous.batch());
                nextCandidates.add(previous.candidates());
            }
        } catch (RuntimeException | Error failure) {
            for (var entry : nextPages.entrySet()) {
                if (pages.get(entry.getKey()) != entry.getValue()) entry.getValue().close();
            }
            if (!(failure instanceof GpuOutOfMemoryException)) throw failure;
            // The ordinary path draws all current sections if the replacement cannot be allocated.
            retireBatches();
            rememberInputs(structure, meshes, geometryRevision, resources);
            UniGuiRuntime.logger(GpuTerrainOcclusion.class).warn("UniGUI terrain buffers could not be allocated");
            return batches;
        }
        retireReplacedPages(nextPages);
        pages = nextPages;
        batches = nextBatches;
        candidates = nextCandidates;
        unbatched = remaining;
        packedOpaque = resident;
        hasSeed &= reused;
        rememberInputs(structure, meshes, geometryRevision, resources);
        if (bytes > GEOMETRY_BUDGET) {
            UniGuiRuntime.logger(GpuTerrainOcclusion.class).debug(
                    "UniGUI terrain packed {} sections in {} batches, {} of {} opaque geometry bytes",
                    resident.size(), batches.size(), residentBytes, bytes);
        }
        return batches;
    }

    /**
     * Records the source of the currently published draw lists.
     *
     * @param structure terrain owning the geometry
     * @param meshes source mesh cache
     * @param geometryRevision current block geometry revision
     * @param resources current model resource generation
     */
    private void rememberInputs(StructureNode structure, SceneBlockMeshes meshes, long geometryRevision, long resources) {
        if (owner == null || !owner.refersTo(structure)) owner = new WeakReference<>(structure);
        revision = geometryRevision;
        source = meshes;
        resourceRevision = resources;
    }

    /** {@inheritDoc} */
    @Override
    public List<StructureNode.Section> unbatchedSections() {
        return unbatched;
    }

    /** {@inheritDoc} */
    @Override
    public boolean packsOpaque(StructureNode.Section section) {
        return packedOpaque.contains(section);
    }

    /**
     * Uploads one material page and initializes its independent indirect draw ranges.
     *
     * @param page geometry and buffer sizes selected for a region
     * @return uploaded page with an empty seed command buffer
     */
    private static GpuPage packPage(TerrainPackingPlan.Page page) {
        List<Mesh3D> group = page.meshes();
        int commandBytes = group.size() * TerrainIndirectData.COMMAND_BYTES;
        int candidateBytes = group.size() * TerrainIndirectData.CANDIDATE_BYTES;
        ByteBuffer staging = MemoryUtil.memAlloc(Math.max(Math.max(page.vertexBytes(), page.indexBytes()), candidateBytes));
        GpuBuffer vertices = null, indices = null, bounds = null, seed = null, late = null;
        try {
            var device = RenderSystem.getDevice();
            for (Mesh3D mesh : group) SceneMeshData.writeVertices(mesh, staging);
            staging.flip();
            vertices = device.createBuffer(() -> "UniGUI terrain vertices", GpuBuffer.USAGE_VERTEX, staging);
            staging.clear();
            for (Mesh3D mesh : group) SceneMeshData.writeIndices(mesh, staging);
            staging.flip();
            indices = device.createBuffer(() -> "UniGUI terrain indices", GpuBuffer.USAGE_INDEX, staging);
            staging.clear();
            int first = 0, base = 0;
            for (Mesh3D mesh : group) {
                TerrainIndirectData.writeCandidate(staging, mesh, first, base);
                first += mesh.indexCount();
                base += mesh.vertexCount();
            }
            staging.flip();
            bounds = device.createBuffer(() -> "UniGUI terrain candidates", GpuBuffer.USAGE_COPY_DST, staging);
            staging.clear();
            for (int offset = 0; offset < commandBytes; offset += Integer.BYTES) staging.putInt(0);
            staging.flip();
            seed = device.createBuffer(() -> "UniGUI terrain seed draws", GpuBuffer.USAGE_INDIRECT_PARAMETERS, staging);
            late = device.createBuffer(() -> "UniGUI terrain late draws", GpuBuffer.USAGE_INDIRECT_PARAMETERS, commandBytes);
            return new GpuPage(page, new Batch(page.key().region().material(), vertices.slice(), indices, seed, late, group.size()), bounds);
        } catch (RuntimeException | Error failure) {
            if (vertices != null) vertices.close();
            if (indices != null) indices.close();
            if (bounds != null) bounds.close();
            if (seed != null) seed.close();
            if (late != null) late.close();
            throw failure;
        } finally {
            MemoryUtil.memFree(staging);
        }
    }

    /** {@inheritDoc} */
    @Override
    public void cull(UiGpu.Target target, Mat4View clip, float width, float height) {
        int program = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
        int storage = GL11C.glGetInteger(GL43C.GL_SHADER_STORAGE_BUFFER_BINDING);
        for (int i = 0; i < storageBindings.length; i++) {
            storageBindings[i] = GL30C.glGetIntegeri(GL43C.GL_SHADER_STORAGE_BUFFER_BINDING, i);
            if (storageBindings[i] != 0) {
                storageOffsets[i] = GL32C.glGetInteger64i(GL43C.GL_SHADER_STORAGE_BUFFER_START, i);
                storageLengths[i] = GL32C.glGetInteger64i(GL43C.GL_SHADER_STORAGE_BUFFER_SIZE, i);
            }
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int levels = hasSeed ? reduceDepth(target) : 0;
            GlStateManager._glUseProgram(cull.id);
            FloatBuffer matrix = stack.mallocFloat(16);
            for (int col = 0; col < 4; col++) for (int row = 0; row < 4; row++) matrix.put((float) clip.get(row, col));
            GL20C.glUniformMatrix4fv(cull.clip, false, matrix.flip());
            GL20C.glUniform2f(cull.viewSize, width, height);
            GL20C.glUniform2i(cull.targetSize, target.width(), target.height());
            GL20C.glUniform1i(cull.levels, levels);
            if (levels > 0) GL20C.glUniform3iv(cull.pyramid, stack.ints(pyramid).limit(levels * 3));
            if (depthBuffer == 0) allocateDepth(1);
            GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 0, depthBuffer);
            for (int i = 0; i < batches.size(); i++) {
                Batch batch = batches.get(i);
                bindStorage(1, candidates.get(i));
                bindStorage(2, batch.previous());
                bindStorage(3, batch.late());
                GL20C.glUniform1i(cull.count, batch.count());
                ARBComputeShader.glDispatchCompute((batch.count() + CULL_GROUP - 1) / CULL_GROUP, 1, 1);
            }
            ARBShaderImageLoadStore.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT | GL43C.GL_COMMAND_BARRIER_BIT);
            hasSeed = true;
        } finally {
            for (int i = 0; i < storageBindings.length; i++) {
                if (storageBindings[i] != 0 && storageLengths[i] > 0) {
                    GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, i, storageBindings[i],
                            storageOffsets[i], storageLengths[i]);
                } else {
                    GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, i, storageBindings[i]);
                }
            }
            GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, storage);
            GlStateManager._glUseProgram(program);
        }
    }

    /**
     * Builds the hierarchy from the depth rendered for the current camera, ending at 1×1.
     *
     * @param target scene color and depth attachments after the seed pass
     * @return number of occupied levels in the hierarchy
     */
    private int reduceDepth(UiGpu.Target target) {
        int levels = TerrainIndirectData.layoutPyramid(target.width(), target.height(), pyramid);
        int cells = pyramid[(levels - 1) * 3 + 2] + 1;
        if (depthCapacity < cells) allocateDepth(cells);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 0, depthBuffer);
        GlStateManager._glUseProgram(reduce.id);
        int active = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
        int texture = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
        int sampler = GL11C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
        try {
            UiGl.bindTexture(0, target.depth(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            GL20C.glUniform3i(reduce.source, target.width(), target.height(), -1);
            for (int level = 0; level < levels; level++) {
                int slot = level * 3;
                int x = pyramid[slot], y = pyramid[slot + 1], offset = pyramid[slot + 2];
                GL20C.glUniform3i(reduce.destination, x, y, offset);
                ARBComputeShader.glDispatchCompute((x + REDUCE_GROUP - 1) / REDUCE_GROUP,
                        (y + REDUCE_GROUP - 1) / REDUCE_GROUP, 1);
                ARBShaderImageLoadStore.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
                GL20C.glUniform3i(reduce.source, x, y, offset);
            }
        } finally {
            GlStateManager._bindTexture(texture);
            GL33C.glBindSampler(0, sampler);
            GlStateManager._activeTexture(active);
        }
        return levels;
    }

    /**
     * Resizes the depth scratch buffer.
     *
     * @param cells required 32-bit depth entries
     */
    private void allocateDepth(int cells) {
        if (depthBuffer == 0) depthBuffer = GL15C.glGenBuffers();
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, depthBuffer);
        GL15C.glBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, (long) cells * Float.BYTES, GL15C.GL_DYNAMIC_DRAW);
        depthCapacity = cells;
    }

    /**
     * Binds a RenderPearl buffer to a compute binding point.
     *
     * @param binding shader binding index
     * @param buffer RenderPearl OpenGL buffer
     */
    private static void bindStorage(int binding, GpuBuffer buffer) {
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, binding, ((GlBuffer) buffer).handle());
    }

    /** {@inheritDoc} */
    @Override
    public void draw(RenderPass pass, Batch batch, boolean seed) {
        if (seed && !hasSeed) return;
        pass.setVertexBuffer(0, batch.vertices());
        pass.setIndexBuffer(batch.indices(), IndexType.INT);
        pass.drawIndexedIndirect((seed ? batch.previous() : batch.late()).slice(), batch.count());
    }

    /** Retires the old geometry after the graphics queue finishes using its commands. */
    private void retireBatches() {
        retireReplacedPages(Map.of());
        pages = Map.of();
        batches = List.of();
        candidates = List.of();
        unbatched = List.of();
        packedOpaque = Set.of();
        hasSeed = false;
    }

    /**
     * Defers closing the superseded buffers until their submitted GPU work completes.
     *
     * @param retained pages published by the replacement plan, keyed by region, material and ordinal
     */
    private void retireReplacedPages(Map<TerrainPackingPlan.PageKey, GpuPage> retained) {
        for (var entry : pages.entrySet()) {
            GpuPage page = entry.getValue();
            if (retained.get(entry.getKey()) != page) RenderSystem.queueFencedTask(page::close);
        }
    }

    /** {@inheritDoc} */
    @Override
    public void close() {
        retireBatches();
        if (depthBuffer != 0) GL15C.glDeleteBuffers(depthBuffer);
        GL20C.glDeleteProgram(reduce.id);
        GL20C.glDeleteProgram(cull.id);
    }

    /**
     * Builds a compute-only GLSL program.
     *
     * @param source compute shader source
     * @return linked GL program
     * @throws IllegalStateException if the driver rejects compilation or linking
     */
    private static int compile(String source) {
        int shader = GL20C.glCreateShader(GL43C.GL_COMPUTE_SHADER);
        int program = 0;
        try {
            GL20C.glShaderSource(shader, source);
            GL20C.glCompileShader(shader);
            if (GL20C.glGetShaderi(shader, GL20C.GL_COMPILE_STATUS) == GL11C.GL_FALSE) {
                throw new IllegalStateException(GL20C.glGetShaderInfoLog(shader));
            }
            program = GL20C.glCreateProgram();
            GL20C.glAttachShader(program, shader);
            GL20C.glLinkProgram(program);
            if (GL20C.glGetProgrami(program, GL20C.GL_LINK_STATUS) == GL11C.GL_FALSE) {
                throw new IllegalStateException(GL20C.glGetProgramInfoLog(program));
            }
            return program;
        } catch (RuntimeException | Error failure) {
            if (program != 0) GL20C.glDeleteProgram(program);
            throw failure;
        } finally {
            GL20C.glDeleteShader(shader);
        }
    }

    /**
     * @param program linked GL compute program
     * @param name GLSL uniform name
     * @return uniform location in the active program
     */
    private static int uniform(int program, String name) {
        return GL20C.glGetUniformLocation(program, name);
    }

    /** @param id GL program ID
     *  @param source source level uniform location
     *  @param destination destination level uniform location */
    private record ReduceProgram(int id, int source, int destination) {}

    /** @param id GL program ID
     *  @param clip canonical local-to-clip matrix uniform location
     *  @param viewSize scene viewport dimensions uniform location
     *  @param targetSize attachment dimensions uniform location
     *  @param count candidate count uniform location
     *  @param levels level count uniform location
     *  @param pyramid level layout uniform location */
    private record CullProgram(int id, int clip, int viewSize, int targetSize, int count, int levels, int pyramid) {}

    /**
     * Owns the buffers for one retained page of packed geometry.
     *
     * @param plan mesh identities for reuse checks
     * @param batch vertex, index and indirect draw buffers
     * @param candidates bounds and index ranges read by the culling shader
     */
    private record GpuPage(TerrainPackingPlan.Page plan, Batch batch, GpuBuffer candidates) {
        /** Releases the page after its last GPU use. */
        private void close() {
            batch.vertices().buffer().close();
            batch.indices().close();
            batch.previous().close();
            batch.late().close();
            candidates.close();
        }
    }
}
