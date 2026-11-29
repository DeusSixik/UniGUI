package dev.sixik.unigui.backend.minecraft_impl;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.sixik.unigui.api.backend.UniGuiLogger;
import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.api.debug.ProfileScope;
import dev.sixik.unigui.api.debug.UiProfiler;
import dev.sixik.unigui.api.math.*;
import dev.sixik.unigui.api.render.RenderTarget;
import dev.sixik.unigui.api.render.RenderTargetOptions;
import dev.sixik.unigui.api.render.Scene3DRenderer;
import dev.sixik.unigui.api.scene.*;
import dev.sixik.unigui.impl.debug.TracyProfiler;
import dev.sixik.unigui.impl.render.SceneMeshData;
import dev.sixik.unigui.impl.render.SceneShadowProjection;
import it.unimi.dsi.fastutil.objects.ObjectArrays;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dev.sixik.unigui.backend.minecraft_impl.SceneTracyMetrics.PreparationMetric.*;

/**
 * Рендер индексированных мешей в цвет и глубину offscreen-цели Minecraft.
 */
final class MinecraftScene3DRenderer implements Scene3DRenderer, AutoCloseable {
    /**
     * Журнал рендер-бэкенда.
     */
    private static final UniGuiLogger LOGGER = UniGuiRuntime.logger(MinecraftScene3DRenderer.class);
    /**
     * Имя прохода, передаваемое GPU API.
     */
    private static final Supplier<String> PASS_NAME = () -> "UniGUI 3D scene";
    /**
     * GPU debug label of the directional light depth pass.
     */
    private static final Supplier<String> SHADOW_PASS_NAME = () -> "UniGUI scene shadow map";
    /**
     * Offscreen attachments for the directional map. Only depth is sampled.
     */
    private static final RenderTargetOptions SHADOW_TARGET = new RenderTargetOptions(true, false, "scene_shadow");
    /**
     * Unused color attachment starts transparent.
     */
    private static final Vector4f SHADOW_CLEAR = new Vector4f();
    /**
     * Слои идут в порядке solid, cutout, translucent. Прозрачные меши идут от дальних к ближним.
     */
    private static final Comparator<Draw> DRAW_ORDER = Comparator
            .comparingInt((Draw draw) -> draw.material.alphaMode().ordinal())
            .thenComparingDouble(draw -> draw.depth)
            .thenComparingInt(draw -> draw.order);
    /**
     * Camera-space layering step of depth-tested wireframe edges: perspective scales camera space by
     * {@code 1 - step / 4096}, orthographic moves it {@code step / 512} toward the eye, so edges win the depth
     * test against their own surface on both OpenGL and Vulkan without a rasterizer depth bias.
     */
    private static final int WIRE_DEPTH_STEP = 4;
    /**
     * Переиспользует существующий кэш разрешения текстур бэкенда.
     */
    private final UiTextureBinding.Cache textures;
    /**
     * Local lights and their GPU resources, allocated only on a supporting backend.
     */
    private final SceneLocalLights localLights;
    /**
     * Optional atmospheric pass, with GPU storage allocated when a volume is visible.
     */
    private final SceneFogPass fog;
    /**
     * Буферы неизменяемых мешей, ключом служит идентичность экземпляра Mesh3D.
     */
    private final LinkedHashMap<Mesh3D, GpuMesh> meshes = new LinkedHashMap<>(32, 0.75f, true);
    /**
     * Shared vertex and index storage for direct terrain draws.
     */
    private final SceneTerrainBufferPool terrainBuffers = new SceneTerrainBufferPool();
    /**
     * Local native model poses shared between the light and color passes of one frame.
     */
    private final IdentityHashMap<SceneNode, List<SceneBlockMeshes.Surface>> nativeSurfaces = new IdentityHashMap<>();
    /**
     * Кэш ванильных моделей и запечённых секций.
     */
    private final SceneBlockMeshes blockMeshes = new SceneBlockMeshes();
    /**
     * Reused projection builder and world-to-light clip matrix.
     */
    private final SceneShadowProjection shadowProjection = new SceneShadowProjection();
    /**
     * Matrix used for light-space culling and receiver depth.
     */
    private final MutableMat4 shadowClip = new MutableMat4();
    /**
     * Color-pass geometry uniforms leased through the last draw of the scene.
     */
    private final SceneUniformStream uniformStream = new SceneUniformStream();
    /**
     * Объём видимости в мировых координатах.
     */
    private final Frustum3D frustum = new Frustum3D();
    /**
     * Perspective color-pass visibility cache for large structures that opt in.
     */
    private final SceneTerrainOcclusion terrainOcclusion = new SceneTerrainOcclusion();
    /**
     * Local-to-clip transform shared by the visible terrain batches.
     */
    private final MutableMat4 terrainClip = new MutableMat4();
    /**
     * Матрица вида, используемая для сортировки прозрачных мешей.
     */
    private final MutableMat4 view = new MutableMat4();
    /**
     * Матрица из мира в clip space.
     */
    private final MutableMat4 viewProjection = new MutableMat4();
    /**
     * Color view-projection matrices for the positive and negative native layering steps.
     */
    private final MutableMat4[] layeredProjection = {new MutableMat4(), new MutableMat4()};
    /**
     * Temporary camera-space transform used to reproduce vanilla layer depth offsets.
     */
    private final Matrix4f vanillaLayerTransform = new Matrix4f();
    /**
     * Views the native column-first indexed matrix in UniGUI's row-first accessor convention.
     */
    private final Mat4View layerTransform = (row, column) -> vanillaLayerTransform.get(column, row);
    /**
     * World-to-clip projection of depth-tested edges, layered toward the eye by {@link #WIRE_DEPTH_STEP}.
     */
    private final MutableMat4 wireProjection = new MutableMat4();
    /**
     * Flat unlit edge materials by ARGB color, reused between frames.
     */
    private final HashMap<Integer, Material> wireMaterials = new HashMap<>();
    /**
     * Рабочая матрица clip-преобразования текущего меша.
     */
    private final MutableMat4 clip = new MutableMat4();
    /**
     * Мировая матрица, общая для поверхностей текущего узла.
     */
    private final MutableMat4 nodeWorld = new MutableMat4();
    /**
     * Положение перспективной камеры для выбора дальних моделей.
     */
    private final MutableVec3 eye = new MutableVec3();
    /**
     * Цвет очистки с premultiplied alpha.
     */
    private final Vector4f clear = new Vector4f();
    /**
     * Варианты пайплайна по текстуре, прозрачности и инстансированию.
     */
    private final RenderPipeline[] pipelines = new RenderPipeline[6];
    /**
     * Native staging memory reused across mesh uploads.
     */
    private ByteBuffer meshUploadBytes;
    /**
     * Alternate bake cache with neutral cardinal shading, created on demand.
     */
    private SceneBlockMeshes relitBlocks;
    /**
     * Block cache selected for both passes of the current scene.
     */
    private SceneBlockMeshes activeBlocks;
    /**
     * Cached GPU attachments owned by this renderer.
     */
    private MinecraftRenderTarget shadowTarget;
    /**
     * Identity and revisions of the terrain currently stored in the directional target.
     */
    private TerrainShadowKey terrainShadow;
    /**
     * Reusable staging buffer for sorted fluid indices, with size measured in bytes.
     */
    private ByteBuffer fluidIndexBytes;
    /**
     * Shadow map settings for the current scene, or null without a populated map.
     */
    private DirectionalShadows frameShadows;
    /**
     * Whether collection and drawing are for the light's depth pass.
     */
    private boolean drawingShadows;
    /**
     * Backend GPU terrain renderer, or null if its capabilities are unavailable.
     */
    private SceneTerrainGpu terrainGpu;
    /**
     * GPU timers and counters allocated on demand for the first Tracy connection.
     */
    private SceneTracyMetrics tracyMetrics;
    /**
     * Whether the backend has checked GPU terrain support.
     */
    private boolean checkedTerrainGpu;
    /**
     * Number of packed opaque draws at the start of the current color pass.
     */
    private int terrainDrawCount;
    /**
     * Mask of layered projections computed for the active render.
     */
    private int preparedLayers;
    /**
     * Wireframe settings of the active render, or null when the scene draws plain surfaces.
     */
    private SceneWireframe wire;
    /**
     * Whether {@link #wireProjection} matches the active camera.
     */
    private boolean wireProjectionReady;
    /**
     * Рабочие элементы текущего прохода. Массив растёт только при увеличении числа видимых мешей.
     */
    private Draw[] draws = new Draw[16];
    /**
     * Число заполненных элементов.
     */
    private int drawCount;
    /**
     * Число групп после объединения соседних одинаковых мешей.
     */
    private int drawCalls;
    /**
     * Нужна ли сортировка слоёв или прозрачных мешей.
     */
    private boolean needsSort;
    /**
     * Буфер подготовки всех блоков мешей перед открытием прохода.
     */
    private ByteBuffer uniformBytes;
    /**
     * Суммарный размер загруженных вершин и индексов в байтах.
     */
    private long meshBytes;
    /**
     * Retires replaced native geometry through the same fence as ordinary mesh evictions.
     */
    private final Consumer<Mesh3D> retireNativeMesh = this::retireMesh;
    /**
     * Возрастающий номер прохода для отметки активных мешей.
     */
    private long passSequence;
    /**
     * Число загрузок новых мешей для диагностики захвата кадра.
     */
    private long uploads;
    /**
     * Выводилось ли сообщение о первом успешном проходе.
     */
    private boolean announced;
    /**
     * Ванильный проход, создаётся при отрисовке первой модели сущности, предмета или block entity.
     */
    private SceneVanillaFeatures vanilla;
    /**
     * Камера текущего прохода для инициализации ванильной стадии.
     */
    private Camera3D activeCamera;
    /**
     * Доля тика текущего прохода.
     */
    private float activePartialTick;
    /**
     * Успела ли ванильная стадия получить камеру текущего прохода.
     */
    private boolean vanillaBegun;
    /**
     * Whether the scene asks for its own lights on Minecraft content this frame. Items and entities then go through
     * the lit surface pipeline even without local lights, so a scene with only a dim ambient also darkens them
     * instead of keeping vanilla lighting.
     */
    private boolean relightNative;
    /**
     * Обходчик, выделяемый один раз на бэкенд.
     */
    private final Consumer<SceneNode> collect = this::collectNode;

    /**
     * Создаёт рендерер без GPU-аллокаций. Буферы выделяются по мере использования.
     *
     * @param textures кэш разрешённых текстур владельца.
     */
    MinecraftScene3DRenderer(UiTextureBinding.Cache textures) {
        this.textures = textures;
        localLights = UiMesh3DPipeline.SUPPORTS_SURFACE_EFFECTS ? new SceneLocalLights(textures) : null;
        fog = UiMesh3DPipeline.createFogPass();
    }

    /**
     * Checks for a terrain-only scene whose directional depth can be reused as the camera moves.
     * The terrain setting opts into static shadow textures. Effects and custom geometry may animate independently.
     *
     * @param scene scene rendered by the current viewport
     * @return true if the scene consists of one terrain structure without dynamic shadow geometry
     */
    static boolean hasStaticTerrainCaster(Scene scene) {
        return scene.roots().size() == 1 && scene.roots().getFirst() instanceof StructureNode structure
                && structure.terrainRendering() && structure.mesh() == null && structure.materialEffect() == null
                && structure.children().isEmpty();
    }

    /**
     * Decides whether native item or entity geometry must be converted to scene meshes for this pass.
     *
     * <p>Native conversion is required for a custom material effect and for both passes of a directional
     * shadow render. The latter keeps a model on the scene surface pipeline after its effect ends or when
     * the node uses its ordinary material, so its color pass can sample the scene shadow map.</p>
     *
     * @param surfaceEffects whether this Minecraft backend supports native surface conversion
     * @param hasEffect      whether the node has a custom material effect
     * @param shadowPass     whether the current collection writes the directional shadow map
     * @param shadowsActive  whether the node participates in directional shadows in the color pass
     * @return true when native layers must be captured as indexed scene geometry
     */
    static boolean shouldCaptureNative(boolean surfaceEffects, boolean hasEffect,
                                       boolean shadowPass, boolean shadowsActive) {
        return surfaceEffects && (hasEffect || shadowPass || shadowsActive);
    }

    /**
     * Устанавливает отсечение для неполной области цели.
     *
     * @param pass   текущий проход.
     * @param output цель сцены.
     * @param width  ширина области в пикселях.
     * @param height высота области в пикселях.
     */
    private static void clipToViewport(RenderPass pass, UiGpu.Target output, int width, int height) {
        if (width != output.width() || height != output.height()) {
            pass.enableScissor(0, output.height() - height, width, height);
        }
    }

    /**
     * Округляет смещение вверх до кратного выравниванию.
     *
     * @param offset    исходное смещение в байтах.
     * @param alignment выравнивание в байтах, больше нуля.
     * @return выровненное смещение в байтах.
     */
    private static int align(int offset, int alignment) {
        return Math.addExact(offset, alignment - 1) / alignment * alignment;
    }

    /**
     * Ограничивает компоненту диапазоном цвета framebuffer.
     *
     * @param value входная компонента цвета.
     * @return конечное значение от 0 до 1.
     */
    private static float clampColor(float value) {
        return value > 0 ? Math.min(value, 1) : 0;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void render(RenderTarget target, Scene scene, Camera3D camera, float viewportWidth, float viewportHeight,
                       ColorView clearColor, float partialTick) {
        render(target, scene, camera, viewportWidth, viewportHeight, clearColor, partialTick, null);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void render(RenderTarget target, Scene scene, Camera3D camera, float viewportWidth, float viewportHeight,
                       ColorView clearColor, float partialTick, Highlight highlight) {
        render(target, scene, camera, viewportWidth, viewportHeight, clearColor, partialTick, highlight, UiProfiler.NOOP);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void render(RenderTarget target, Scene scene, Camera3D camera, float viewportWidth, float viewportHeight,
                       ColorView clearColor, float partialTick, Highlight highlight, UiProfiler profiler) {
        if (!(target instanceof MinecraftRenderTarget destination) || !destination.options().useDepth()
                || destination.options().clearBeforeRender()) {
            throw new IllegalArgumentException("UniGUI scene requires a Minecraft depth target with no 2D auto-clear");
        }
        UiGpu.Target output = destination.gpuTarget();
        if (output.depth() == null) throw new IllegalStateException("UniGUI scene target is missing its depth texture");

        passSequence++;
        preparedLayers = 0;
        wire = scene.wireframe();
        wireProjectionReady = false;
        activeCamera = camera;
        activePartialTick = partialTick;
        activeBlocks = blockMeshes;
        relightNative = UiMesh3DPipeline.SUPPORTS_SURFACE_EFFECTS && scene.minecraftBlockLighting();
        if (relightNative) {
            if (relitBlocks == null) relitBlocks = new SceneBlockMeshes(true);
            activeBlocks = relitBlocks;
        }
        camera.position(eye);
        camera.view(view);
        float alpha = clampColor(clearColor.a());
        clear.set(clampColor(clearColor.r()) * alpha, clampColor(clearColor.g()) * alpha,
                clampColor(clearColor.b()) * alpha, alpha);
        int tracySession = profiler instanceof TracyProfiler tracy ? tracy.connectedSession() : 0;
        if (tracySession != 0 && tracyMetrics == null) tracyMetrics = new SceneTracyMetrics();
        Object gpuTimer = tracyMetrics == null ? null : tracyMetrics.begin(tracySession);
        long previousUploads = uploads;
        int previousMeshCount = meshes.size();
        boolean packedTerrain;
        try {
            if (localLights != null) {
                try (ProfileScope ignored = profiler.scope("Scene3D.shadows")) {
                    localLights.begin(scene, output);
                    renderDirectionalShadows(scene);
                    for (int i = 0; i < localLights.count(); i++) {
                        var settings = localLights.shadowSettings(i);
                        if (settings != null && renderShadowMap(scene, localLights.shadowClip(i), settings.resolution(), true)) {
                            localLights.markShadowRendered(i);
                        }
                    }
                    localLights.upload();
                }
            }
            try (ProfileScope ignored = profiler.scope("Scene3D.collectGeometry")) {
                frustum.set(camera.viewProjection(viewProjection));
                scene.visitVisible(frustum, collect);
                if (highlight != null)
                    collectMesh(highlight.mesh(), highlight.material(), nodeWorld.set(highlight.world()), null);
            }
            if (needsSort) {
                try (ProfileScope ignored = profiler.scope("Scene3D.sortDraws")) {
                    ObjectArrays.quickSort(draws, 0, drawCount, DRAW_ORDER);
                }
            }
            int wireStart = drawCount;
            if (wire != null) {
                try (ProfileScope ignored = profiler.scope("Scene3D.prepareWireframe")) {
                    wireStart = appendWireDraws();
                }
            }
            int alignment = Math.max(16, MinecraftGpuCompat.uniformAlignment());
            GpuBufferSlice uniforms = null;
            if (drawCount != 0) {
                try (ProfileScope ignored = profiler.scope("Scene3D.prepareBuffers")) {
                    SceneTracyMetrics.Preparation profile = tracySession == 0 ? null : tracyMetrics.startPreparation();
                    long start = profile == null ? 0 : System.nanoTime();
                    uniforms = prepare(scene, output, viewportWidth / output.width(), viewportHeight / output.height(),
                            alignment, profile, profiler);
                    if (profile != null) {
                        profile.add(TOTAL, System.nanoTime() - start);
                        profile.publish(tracySession);
                    }
                }
            }
            try (ProfileScope ignored = profiler.scope("Scene3D.submit")) {
                submitScene(scene, camera, output, uniforms, viewportWidth, viewportHeight, wireStart, profiler);
            }
            packedTerrain = terrainDrawCount != 0;
            if (!announced && drawCount > 0) {
                LOGGER.info("UniGUI scene mesh RenderPipeline drew {} meshes", drawCount);
                announced = true;
            }
            UiDebugCapture.onSceneRendered(drawCount, drawCalls, uploads, meshes.size());
            if (tracySession != 0) tracyMetrics.counters(tracySession, drawCalls, uploads - previousUploads);
        } finally {
            try (ProfileScope ignored = profiler.scope("Scene3D.finishPass")) {
                uniformStream.finishPass();
                if (tracyMetrics != null) tracyMetrics.end(gpuTimer, tracySession);
                clearDraws();
                nativeSurfaces.clear();
                drawCalls = 0;
                terrainDrawCount = 0;
                if (vanillaBegun) vanilla.reset();
                vanillaBegun = false;
                activeCamera = null;
                activeBlocks = null;
                wire = null;
                frameShadows = null;
                if (localLights != null) localLights.reset();
                if (fog != null) fog.reset();
                Arrays.fill(pipelines, null);
                if (UiMesh3DPipeline.SUPPORTS_SURFACE_EFFECTS) UiMesh3DPipeline.trimSurfaces();
            }
        }
        try (ProfileScope ignored = profiler.scope("Scene3D.meshCacheMaintenance")) {
            SceneMeshCacheBudget cacheBudget = packedTerrain ? SceneMeshCacheBudget.PACKED_TERRAIN
                    : hasStaticTerrainCaster(scene) ? SceneMeshCacheBudget.TERRAIN : SceneMeshCacheBudget.DEFAULT;
            trimMeshes(cacheBudget);
            terrainBuffers.finishFrame();
        }
        if (tracySession != 0) {
            long evictions = previousMeshCount + (uploads - previousUploads) - meshes.size();
            tracyMetrics.cacheCounters(tracySession, meshBytes, evictions);
        }
    }

    /**
     * Submits the prepared scene passes in depth and transparency order.
     *
     * @param scene          current scene with its material clock
     * @param camera         camera used to render and resolve depth effects
     * @param output         scene color and depth attachments
     * @param uniforms       prepared GPU uniform ranges, or null if there are no indexed draws
     * @param viewportWidth  active viewport width in pixels
     * @param viewportHeight active viewport height in pixels
     * @param wireStart      index where wireframe overlays begin
     * @param profiler       active viewport CPU profiler
     */
    private void submitScene(Scene scene, Camera3D camera, UiGpu.Target output, GpuBufferSlice uniforms,
                             float viewportWidth, float viewportHeight, int wireStart, UiProfiler profiler) {
        int pixelsWide = Math.clamp((int) Math.ceil(viewportWidth), 1, output.width());
        int pixelsHigh = Math.clamp((int) Math.ceil(viewportHeight), 1, output.height());
        boolean nativeModels = vanillaBegun && vanilla.hasSubmissions();
        int opaqueEnd = wireStart;
        if (nativeModels) {
            while (opaqueEnd > 0 && draws[opaqueEnd - 1].translucent) opaqueEnd--;
        }
        if (terrainDrawCount != 0) {
            try (ProfileScope ignored = profiler.scope("Scene3D.submitTerrainSeed");
                 RenderPass pass = MinecraftGpuCompat.openScenePass(PASS_NAME, output, clear)) {
                clipToViewport(pass, output, pixelsWide, pixelsHigh);
                draw(pass, uniforms, 0, terrainDrawCount, true);
            }
            try (ProfileScope ignored = profiler.scope("Scene3D.terrainHiZ")) {
                terrainGpu.cull(output, terrainClip, viewportWidth, viewportHeight);
            }
        }
        try (ProfileScope ignored = profiler.scope("Scene3D.submitMeshes");
             RenderPass pass = terrainDrawCount == 0 ? MinecraftGpuCompat.openScenePass(PASS_NAME, output, clear)
                     : MinecraftGpuCompat.openPass(PASS_NAME, output.color(), output.depth())) {
            clipToViewport(pass, output, pixelsWide, pixelsHigh);
            if (opaqueEnd > 0) draw(pass, uniforms, 0, opaqueEnd);
        }
        if (nativeModels) {
            try (ProfileScope ignored = profiler.scope("Scene3D.submitVanillaModels")) {
                vanilla.render(output, viewportWidth, viewportHeight, camera.orthographic());
            }
            if (opaqueEnd < wireStart) {
                try (ProfileScope ignored = profiler.scope("Scene3D.submitTranslucent");
                     RenderPass pass = MinecraftGpuCompat.openPass(PASS_NAME, output.color(), output.depth())) {
                    clipToViewport(pass, output, pixelsWide, pixelsHigh);
                    draw(pass, uniforms, opaqueEnd, wireStart);
                }
            }
        }
        if (MinecraftClientCompat.NATIVE_SCENE_PARTICLES && vanillaBegun) {
            try (ProfileScope ignored = profiler.scope("Scene3D.submitParticles")) {
                vanilla.renderSoftParticles(output, camera, viewportWidth, viewportHeight);
            }
        }
        if (fog != null && !edgesOnly()) {
            try (ProfileScope ignored = profiler.scope("Scene3D.submitFog")) {
                fog.render(output, viewProjection, camera, scene.materialTime(), localLights, viewportWidth, viewportHeight);
            }
        }
        if (wireStart < drawCount) {
            try (ProfileScope ignored = profiler.scope("Scene3D.submitWireframe");
                 RenderPass pass = MinecraftGpuCompat.openPass(PASS_NAME, output.color(), output.depth())) {
                clipToViewport(pass, output, pixelsWide, pixelsHigh);
                draw(pass, uniforms, wireStart, drawCount);
            }
        }
    }

    /**
     * Produces the directional map when a scene has an enabled directional light and shadow volume.
     *
     * @param scene scene owning the directional light and candidate geometry
     */
    private void renderDirectionalShadows(Scene scene) {
        DirectionalShadows settings = scene.directionalShadows();
        var light = scene.directionalLight();
        if (settings == null || settings.strength() == 0 || light == null || light.intensity() == 0) return;
        StructureNode terrain = hasStaticTerrainCaster(scene) ? (StructureNode) scene.roots().getFirst() : null;
        long resources = terrain == null ? 0 : activeBlocks.resourceRevision();
        if (terrain != null && terrainShadow != null
                && terrainShadow.matches(terrain, activeBlocks, resources, light, settings, nodeWorld)) {
            frameShadows = settings;
            return;
        }
        terrainShadow = null;
        shadowProjection.update(light, settings, shadowClip);
        if (renderShadowMap(scene, shadowClip, settings.resolution(), false)) {
            frameShadows = settings;
            if (terrain != null)
                terrainShadow = TerrainShadowKey.capture(terrain, activeBlocks, resources, light, settings);
        }
    }

    /**
     * Collects opaque and cutout casters in a light volume, including casters outside the view camera.
     *
     * @param scene      scene containing the candidate casters
     * @param lightClip  world-to-light clip transform in canonical depth
     * @param resolution side of the square map in texels
     * @param spot       true for the next spotlight slot, false for the directional map
     * @return whether a map was populated
     */
    private boolean renderShadowMap(Scene scene, MutableMat4 lightClip, int resolution, boolean spot) {
        frustum.set(lightClip);
        viewProjection.set(lightClip);
        drawingShadows = true;
        try {
            scene.visitVisible(frustum, collect);
            if (drawCount == 0) return false;
            UiGpu.Target target = (spot ? localLights.shadowTarget(resolution) : directionalTarget(resolution)).gpuTarget();
            int alignment = Math.max(16, MinecraftGpuCompat.uniformAlignment());
            GpuBufferSlice uniforms = prepare(scene, target, 1, 1, alignment, null, UiProfiler.NOOP);
            try (RenderPass pass = MinecraftGpuCompat.openScenePass(SHADOW_PASS_NAME, target, SHADOW_CLEAR)) {
                draw(pass, uniforms, 0, drawCount);
            }
            return true;
        } finally {
            drawingShadows = false;
            clearDraws();
        }
    }

    /**
     * Resolves the persistent directional shadow target.
     *
     * @param resolution side of the square map in texels
     * @return target with a depth attachment
     */
    private MinecraftRenderTarget directionalTarget(int resolution) {
        if (shadowTarget == null || shadowTarget.width() != resolution) {
            var previous = shadowTarget;
            shadowTarget = new MinecraftRenderTarget(resolution, resolution, SHADOW_TARGET);
            if (previous != null) RenderSystem.queueFencedTask(previous::close);
        }
        return shadowTarget;
    }

    /**
     * Releases references held by reusable draw commands between the depth and color passes.
     */
    private void clearDraws() {
        for (int i = 0; i < drawCount; i++) draws[i].releaseReferences();
        drawCount = 0;
        needsSort = false;
    }

    /**
     * Добавляет меш видимого узла в рабочий список.
     *
     * @param node узел с мировым преобразованием и материалом.
     */
    private void collectNode(SceneNode node) {
        if (fog != null && !drawingShadows && !edgesOnly() && node instanceof FogVolume volume) {
            fog.collect(volume, frustum);
        }
        if (MinecraftClientCompat.NATIVE_SCENE_PARTICLES && !drawingShadows && !edgesOnly()
                && node instanceof MinecraftParticleEmitter emitter) vanilla().submit(emitter, view);
        if (drawingShadows && !node.castsShadow()) return;
        int first = drawCount;
        boolean needBounds = UiMesh3DPipeline.SUPPORTS_SURFACE_EFFECTS && node.materialEffect() != null;
        Aabb bounds = collectNodeGeometry(node, needBounds);
        if (bounds != null) {
            for (int i = first; i < drawCount; i++) draws[i].effectBounds = bounds;
        }
    }

    /**
     * Collects a node's geometry and computes effect bounds independently of per-pass frustum and alpha tests.
     *
     * @param node       visible scene node
     * @param needBounds whether the shader will read node-local bounds
     * @return local effect bounds, or null when no effect or geometry supplies bounds
     */
    private Aabb collectNodeGeometry(SceneNode node, boolean needBounds) {
        Mesh3D mesh = node.mesh();
        Aabb bounds = needBounds && mesh != null ? mesh.bounds() : null;
        if (mesh != null) collectMesh(mesh, node.material(), node.worldMatrix(nodeWorld), node);
        if (node instanceof BlockNode block) {
            BlockState state = MinecraftScene.state(block);
            if (state == null) return bounds;
            block.worldMatrix(nodeWorld);
            var surfaces = activeBlocks.single(state);
            collectSurfaces(surfaces, nodeWorld, node);
            if (!drawingShadows) {
                BlockEntity blockEntity = MinecraftScene.blockEntity(block);
                if (blockEntity != null) vanilla().submit(blockEntity, BlockPos.ZERO, nodeWorld);
            }
            return needBounds ? SceneBlockMeshes.surfaceBounds(surfaces, bounds) : null;
        } else if (node instanceof StructureNode structure && structure.platform() == MinecraftScene.PLATFORM) {
            bounds = needBounds ? structure.bounds() : null;
            structure.worldMatrix(nodeWorld);
            StructureNode.DistantMesh distant = drawingShadows ? null
                    : structure.distantMesh(activeCamera.orthographic() ? null : eye, nodeWorld);
            if (distant != null) {
                collectMesh(distant.mesh(), distant.material(), nodeWorld, node);
                return bounds;
            }
            int topY = structure.topVisibleY();
            boolean terrain = structure.terrainRendering();
            boolean occlusionEnabled = terrain && structure.occlusionCulling() && !drawingShadows
                    && !activeCamera.orthographic() && wire == null && !needBounds;
            boolean packed = occlusionEnabled && collectGpuTerrain(structure);
            var occlusion = occlusionEnabled ? terrainOcclusion.visible(structure, nodeWorld, viewProjection, eye) : null;
            for (StructureNode.Section section : packed ? terrainGpu.unbatchedSections() : structure.sections()) {
                int bottom = section.minBlockY();
                if (bottom > topY) continue;
                if (terrain && section.blockEntityCount() == 0
                        && (occlusion != null && !occlusion.keeps(section)
                        || !frustum.intersects(section.terrainBounds(), nodeWorld))) continue;
                collectSurfaces(activeBlocks.section(structure, section), nodeWorld, node,
                        packed && terrainGpu.packsOpaque(section));
                if (drawingShadows || section.blockEntityCount() == 0) continue;
                for (int index = 0; index < StructureNode.Section.VOLUME; index++) {
                    if (section.blockEntity(index) instanceof BlockEntity blockEntity
                            && bottom + StructureNode.Section.localY(index) <= topY) {
                        vanilla().submit(blockEntity, blockEntity.getBlockPos(), nodeWorld);
                    }
                }
            }
        } else if (node instanceof EntityNode || node instanceof ItemNode) {
            return collectNative(node, bounds, needBounds);
        }
        return bounds;
    }

    /**
     * Collects the persistent opaque batches of a single-terrain viewport.
     * A single root shares the same world transform and color-pass inputs across all batches.
     *
     * @param structure terrain node whose world transform is in nodeWorld
     * @return true if opaque draws were moved to the GPU path
     */
    private boolean collectGpuTerrain(StructureNode structure) {
        if (!hasStaticTerrainCaster(structure.scene())) return false;
        if (!checkedTerrainGpu) {
            terrainGpu = MinecraftGpuCompat.terrainOcclusion();
            checkedTerrainGpu = true;
        }
        if (terrainGpu == null) return false;
        var batches = terrainGpu.prepare(structure, activeBlocks);
        if (batches.isEmpty()) return false;
        terrainClip.setProduct(viewProjection, nodeWorld);
        for (int i = 0; i < batches.size(); i++) {
            var batch = batches.get(i);
            collectMesh(null, batch.material(), nodeWorld, structure);
            Draw draw = draws[drawCount - 1];
            draw.terrainBatch = batch;
            draw.effectBounds = structure.bounds();
        }
        terrainDrawCount = batches.size();
        return true;
    }

    /**
     * Routes a native model with material effects or local lighting through the scene mesh pipeline.
     * Unsupported render submissions use the complete vanilla model in the color pass.
     *
     * @param node       item or entity to render
     * @param bounds     optional bounds of a custom mesh attached to the node
     * @param needBounds whether the shader will read the model's local bounds
     * @return bound of all captured layers and custom geometry, or the custom mesh bound alone
     */
    private Aabb collectNative(SceneNode node, Aabb bounds, boolean needBounds) {
        boolean usesShadows = frameShadows != null && (node.castsShadow() || node.receivesShadow());
        boolean usesLocalLight = localLights != null && localLights.count() > 0;
        if (shouldCaptureNative(UiMesh3DPipeline.SUPPORTS_SURFACE_EFFECTS, needBounds, drawingShadows,
                usesShadows || usesLocalLight || relightNative || wire != null)) {
            List<SceneBlockMeshes.Surface> surfaces = nativeSurfaces.get(node);
            if (surfaces == null) {
                surfaces = vanilla().bake(node, retireNativeMesh);
                nativeSurfaces.put(node, surfaces);
            }
            if (!surfaces.isEmpty()) {
                collectSurfaces(surfaces, node.worldMatrix(nodeWorld), node);
                return needBounds ? SceneBlockMeshes.surfaceBounds(surfaces, bounds) : bounds;
            }
        }
        // Edges-only mode hides a model whose layers could be captured; one without edges stays visible.
        if (drawingShadows || edgesOnly() && UiMesh3DPipeline.SUPPORTS_SURFACE_EFFECTS) return bounds;
        node.worldMatrix(nodeWorld);
        if (node instanceof EntityNode entity) vanilla().submit(entity, nodeWorld);
        else vanilla().submit((ItemNode) node, nodeWorld);
        return bounds;
    }

    /**
     * Drops the GPU entry for a replaced native mesh after its last submitted pass finishes.
     *
     * @param mesh replaced geometry, which may have been evicted already
     */
    private void retireMesh(Mesh3D mesh) {
        GpuMesh gpu = meshes.remove(mesh);
        if (gpu == null) return;
        meshBytes -= gpu.bytes;
        retireGpuMesh(gpu);
    }

    /**
     * Создаёт ванильный проход только для сцен с соответствующими узлами.
     *
     * @return ванильный проход с камерой текущего кадра.
     */
    private SceneVanillaFeatures vanilla() {
        if (vanilla == null) vanilla = new SceneVanillaFeatures();
        if (!vanillaBegun) {
            vanilla.begin(activeCamera, view, activePartialTick);
            vanillaBegun = true;
        }
        return vanilla;
    }

    /**
     * Отбирает запечённые поверхности по собственным границам.
     *
     * @param surfaces слои ванильной геометрии.
     * @param world    мировое преобразование их узла.
     * @param node     owner of the block surfaces and their scene effect settings
     */
    private void collectSurfaces(List<SceneBlockMeshes.Surface> surfaces, MutableMat4 world, SceneNode node) {
        collectSurfaces(surfaces, world, node, false);
    }

    /**
     * Collects visible surfaces not handled by the packed opaque pass.
     *
     * @param surfaces   baked surfaces in node-local units
     * @param world      local-to-world transform
     * @param node       owner of surface effects and lights
     * @param skipOpaque whether opaque surfaces are already in GPU batches
     */
    private void collectSurfaces(List<SceneBlockMeshes.Surface> surfaces, MutableMat4 world, SceneNode node,
                                 boolean skipOpaque) {
        boolean terrain = node instanceof StructureNode structure && structure.terrainRendering();
        for (int i = 0; i < surfaces.size(); i++) {
            SceneBlockMeshes.Surface surface = surfaces.get(i);
            if (skipOpaque && surface.material().alphaMode() == Material.AlphaMode.OPAQUE) continue;
            SceneNativeLayer layer = surface.nativeLayer();
            if ((!drawingShadows || (surface.material().alphaMode() != Material.AlphaMode.TRANSLUCENT
                    && (layer == null || !layer.style().depthEqual)))
                    && frustum.intersects(surface.mesh().bounds(), world)) {
                collectMesh(surface.mesh(), surface.material(), world, node);
                Draw draw = draws[drawCount - 1];
                draw.nativeLayer = layer;
                draw.sortQuads = surface.sortQuads();
                draw.sharedTerrainMesh = terrain && !draw.sortQuads;
                if (layer != null && !layer.style().lit) draw.shadowReceiver = false;
            }
        }
    }

    /**
     * Записывает параметры видимого меша для отрисовки.
     *
     * @param mesh     local geometry, or null when the draw delegates to an opaque terrain batch
     * @param material поверхность меша.
     * @param world    мировое преобразование меша.
     * @param node     source of surface settings, or null for the editor highlight
     */
    private void collectMesh(Mesh3D mesh, Material material, MutableMat4 world, SceneNode node) {
        boolean translucent = material.alphaMode() == Material.AlphaMode.TRANSLUCENT;
        if (drawingShadows && translucent) return;
        Draw draw = nextDraw();
        draw.node = node;
        draw.wire = false;
        draw.mesh = mesh;
        draw.material = material;
        draw.world.set(world);
        draw.translucent = translucent;
        draw.effect = UiMesh3DPipeline.SUPPORTS_SURFACE_EFFECTS && node != null ? node.materialEffect() : null;
        draw.effectNode = draw.effect == null ? null : node;
        draw.receiveSpotShadows = !drawingShadows && node != null && node.receivesShadow();
        draw.shadowReceiver = frameShadows != null && draw.receiveSpotShadows;
        draw.localLighting = !drawingShadows && localLights != null && localLights.count() > 0
                && material.shading() == Material.Shading.LIT;
        draw.depth = draw.translucent ? viewDepth(mesh.bounds(), draw.world) : 0;
        needsSort |= material.alphaMode() != Material.AlphaMode.OPAQUE;
    }

    /**
     * Reserves the next reusable draw command and numbers it in tree order.
     *
     * @return command to fill
     */
    private Draw nextDraw() {
        if (drawCount == draws.length) draws = Arrays.copyOf(draws, draws.length * 2);
        Draw draw = draws[drawCount];
        if (draw == null) draws[drawCount] = draw = new Draw();
        draw.order = drawCount++;
        return draw;
    }

    /**
     * @return whether the active wireframe replaces surfaces with edges alone
     */
    private boolean edgesOnly() {
        return wire != null && !wire.shaded();
    }

    /**
     * Appends one edge draw per collected node surface after the sorted surfaces. Glint overlays and depth-equal
     * native layers repeat a base surface, so they add no edges. In edges-only mode the node surfaces are then
     * dropped and only the editor highlight keeps its filled surface.
     *
     * @return index of the first edge draw
     */
    private int appendWireDraws() {
        int surfaces = drawCount;
        for (int i = 0; i < surfaces; i++) {
            Draw source = draws[i];
            SceneNativeLayer layer = source.nativeLayer;
            if (source.node == null || layer != null && (layer.style().depthEqual || layer.style().glintOverlay())) {
                continue;
            }
            Draw edge = nextDraw();
            source = draws[i];
            edge.node = source.node;
            edge.wire = true;
            edge.mesh = source.mesh;
            edge.sortQuads = source.sortQuads;
            edge.sharedTerrainMesh = source.sharedTerrainMesh;
            edge.world.set(source.world);
            edge.material = wireMaterials.computeIfAbsent(wire.colorFor(source.node), argb -> new Material(argb,
                    null, Material.Shading.UNLIT, Material.AlphaMode.OPAQUE, 0, Material.Culling.NONE));
            edge.translucent = false;
            edge.effect = null;
            edge.effectNode = null;
            edge.effectBounds = null;
            edge.receiveSpotShadows = false;
            edge.shadowReceiver = false;
            edge.localLighting = false;
            edge.nativeLayer = null;
            edge.depth = 0;
        }
        if (wireMaterials.size() > 64) wireMaterials.clear();
        if (wire.shaded()) return surfaces;
        int kept = 0;
        int highlights = 0;
        for (int i = 0; i < drawCount; i++) {
            Draw draw = draws[i];
            if (draw.node != null && !draw.wire) continue;
            if (!draw.wire) highlights++;
            draws[i] = draws[kept];
            draws[kept++] = draw;
        }
        for (int i = kept; i < drawCount; i++) draws[i].releaseReferences();
        drawCount = kept;
        return highlights;
    }

    /**
     * Pulls depth-tested edges toward the eye with Minecraft's camera-space layering, see {@link #WIRE_DEPTH_STEP}.
     *
     * @return world-to-clip projection of the edge pass
     */
    private MutableMat4 wireProjection() {
        if (!wireProjectionReady) {
            ProjectionType kind = activeCamera.orthographic() ? ProjectionType.ORTHOGRAPHIC : ProjectionType.PERSPECTIVE;
            kind.applyLayeringTransform(vanillaLayerTransform.identity(), WIRE_DEPTH_STEP);
            activeCamera.projection(wireProjection);
            wireProjection.setProduct(wireProjection, layerTransform).setProduct(wireProjection, view);
            wireProjectionReady = true;
        }
        return wireProjection;
    }

    /**
     * Считает глубину центра локального AABB в системе камеры. Более отрицательное значение дальше.
     *
     * @param bounds локальные границы меша.
     * @param world  преобразование меша.
     * @return координата Z центра в системе камеры.
     */
    private double viewDepth(Aabb bounds, MutableMat4 world) {
        double x = ((double) bounds.minX() + bounds.maxX()) * 0.5;
        double y = ((double) bounds.minY() + bounds.maxY()) * 0.5;
        double z = ((double) bounds.minZ() + bounds.maxZ()) * 0.5;
        return view.transformComponent(2, world.transformComponent(0, x, y, z, 1),
                world.transformComponent(1, x, y, z, 1), world.transformComponent(2, x, y, z, 1), 1);
    }

    /**
     * Разрешает буферы, текстуры и пайплайны. Загружает все uniform-блоки одной записью
     * перед открытием прохода, сохраняя выравнивание каждого среза.
     *
     * @param scene     источник света.
     * @param output    цель, которую в этом проходе нельзя семплировать.
     * @param viewportX доля ширины, занимаемая viewport.
     * @param viewportY доля высоты, занимаемая viewport.
     * @param alignment требуемое выравнивание uniform-срезов в байтах.
     * @param profile   optional color-pass timing accumulator
     * @param profiler  CPU scopes for the color pass
     * @return срез со всеми uniform-блоками сцены.
     */
    private GpuBufferSlice prepare(Scene scene, UiGpu.Target output, float viewportX, float viewportY, int alignment,
                                   SceneTracyMetrics.Preparation profile, UiProfiler profiler) {
        try (ProfileScope ignored = profiler.scope("Scene3D.uniformLayout")) {
            int size = layoutUniforms(alignment);
            if (uniformBytes == null || uniformBytes.capacity() < size) {
                int capacity = uniformBytes == null ? 4096 : uniformBytes.capacity();
                int next = (int) Math.min(Integer.MAX_VALUE, Math.max(size, 2L * capacity));
                uniformBytes = uniformBytes == null ? MemoryUtil.memAlloc(next) : MemoryUtil.memRealloc(uniformBytes, next);
            }
            uniformBytes.clear();
            uniformBytes.limit(size);
        }
        try (ProfileScope ignored = profiler.scope("Scene3D.prepareDraws")) {
            prepareDraws(scene, output, viewportX, viewportY, profile);
        }
        uniformBytes.position(0);
        try (ProfileScope ignored = profiler.scope("Scene3D.uniformUpload")) {
            long start = profile == null ? 0 : System.nanoTime();
            GpuBufferSlice uniforms = drawingShadows ? UiGpu.uploadUniform(uniformBytes) : uniformStream.upload(uniformBytes);
            if (profile != null) profile.add(UNIFORM_UPLOAD, System.nanoTime() - start);
            return uniforms;
        }
    }

    /**
     * Resolves draw resources, updates sorted fluid indices and writes uniform data in submission order.
     *
     * @param scene     source of light and material settings
     * @param output    render target whose color attachment cannot be sampled
     * @param viewportX viewport width divided by target width
     * @param viewportY viewport height divided by target height
     * @param profile   optional frame accumulator for work repeated per draw
     */
    private void prepareDraws(Scene scene, UiGpu.Target output, float viewportX, float viewportY,
                              SceneTracyMetrics.Preparation profile) {
        boolean zeroToOne = MinecraftGpuCompat.zZeroToOne();
        for (int i = 0; i < drawCount; i += draws[i].instances) {
            Draw draw = draws[i];
            long start = profile == null ? 0 : System.nanoTime();
            draw.texture = draw.nativeLayer == null ? textures.resolve(draw.material.texture()) : draw.nativeLayer.texture();
            if (draw.texture != null && draw.texture.view().texture() == output.color().texture()) draw.texture = null;
            boolean instanced = draw.instances > 1;
            draw.pipeline = preparePipeline(draw);
            if (profile != null) {
                long resolved = System.nanoTime();
                profile.add(DRAW_RESOURCES, resolved - start);
                start = resolved;
            }
            if (draw.terrainBatch == null) {
                draw.gpu = mesh(draw, profile);
                if (profile != null) profile.add(MESH_RESOLVE, System.nanoTime() - start);
            }
            if (draw.sortQuads && !draw.wire) updateFluidIndices(draw, profile);

            if (profile != null) start = System.nanoTime();
            clip.setProduct(projectionFor(draw), draw.world);
            uniformBytes.position(draw.uniformOffset);
            SceneMeshData.writeUniform(uniformBytes, clip, draw.world, draw.material, scene.ambientLight(),
                    scene.directionalLight(), viewportX, viewportY, zeroToOne,
                    draw.texture != null && draw.texture.flipY(), draw.texture != null && draw.texture.premultipliedAlpha());
            if (draw.surfacePipeline) {
                float seconds = scene.materialTime();
                if (draw.effectNode != null) seconds = draw.effectNode.materialEffectTime(seconds);
                writeSurfaceUniform(draw, seconds);
            }
            if (instanced) {
                uniformBytes.position(draw.instanceOffset);
                for (int index = i; index < i + draw.instances; index++) {
                    MutableMat4 world = draws[index].world;
                    SceneMeshData.writeClipMatrix(uniformBytes, clip.setProduct(viewProjection, world));
                }
            }
            if (profile != null) profile.add(UNIFORM_PACK, System.nanoTime() - start);
        }
    }

    /**
     * Uploads a terrain fluid batch's sorted index order when its camera-space depth coefficients change.
     *
     * @param draw    fluid batch with GPU buffers resolved before the color pass opens
     * @param profile optional color-pass timing accumulator
     */
    private void updateFluidIndices(Draw draw, SceneTracyMetrics.Preparation profile) {
        long start = profile == null ? 0 : System.nanoTime();
        GpuMesh gpu = draw.gpu;
        clip.setProduct(view, draw.world);
        gpu.fluidIndicesDirty |= gpu.quadOrder.update(clip.get(2, 0), clip.get(2, 1), clip.get(2, 2));
        if (profile != null) profile.add(FLUID_SORT, System.nanoTime() - start);
        if (!gpu.fluidIndicesDirty) return;
        if (profile != null) start = System.nanoTime();
        int size = Math.multiplyExact(Integer.BYTES, draw.mesh.indexCount());
        if (fluidIndexBytes == null) fluidIndexBytes = MemoryUtil.memAlloc(size);
        else if (fluidIndexBytes.capacity() < size) fluidIndexBytes = MemoryUtil.memRealloc(fluidIndexBytes, size);
        fluidIndexBytes.clear();
        gpu.quadOrder.writeIndices(fluidIndexBytes);
        fluidIndexBytes.flip();
        if (profile != null) {
            long packed = System.nanoTime();
            profile.add(FLUID_PACK, packed - start);
            start = packed;
        }
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(gpu.indices.slice(), fluidIndexBytes);
        if (profile != null) {
            profile.add(FLUID_UPLOAD, System.nanoTime() - start);
            profile.add(FLUID_WRITES, 1);
            profile.add(FLUID_BYTES, size);
        }
        gpu.fluidIndicesDirty = false;
    }

    /**
     * Reproduces Minecraft's view layering in the color pass using {@code P * L * V}, with projection P,
     * world-to-view V and camera-space transform L. Orthographic layering translates L along Z by
     * step / 512 scene units. Perspective layering scales XYZ uniformly by 1 - step / 4096.
     *
     * @param draw command with a native layering step, if any
     * @return world-to-clip projection for this layer
     */
    private MutableMat4 projectionFor(Draw draw) {
        if (draw.wire) return wire.shaded() ? wireProjection() : viewProjection;
        if (drawingShadows || draw.nativeLayer == null) return viewProjection;
        int step = draw.nativeLayer.style().depthLayer;
        if (step == 0) return viewProjection;
        int index = step > 0 ? 0 : 1;
        int mask = 1 << index;
        MutableMat4 projection = layeredProjection[index];
        if ((preparedLayers & mask) == 0) {
            ProjectionType kind = activeCamera.orthographic() ? ProjectionType.ORTHOGRAPHIC : ProjectionType.PERSPECTIVE;
            kind.applyLayeringTransform(vanillaLayerTransform.identity(), step);
            activeCamera.projection(projection);
            projection.setProduct(projection, layerTransform).setProduct(projection, view);
            preparedLayers |= mask;
        }
        return projection;
    }

    /**
     * Selects a shader. A compilation failure in user GLSL falls back to the corresponding built-in surface.
     *
     * @param draw command with resolved base texture and uniform layout
     * @return compiled pipeline descriptor
     */
    private RenderPipeline preparePipeline(Draw draw) {
        boolean textured = draw.texture != null;
        draw.surfacePipeline = false;
        if (draw.wire) return UiMesh3DPipeline.getWire(wire.shaded());
        if (draw.surfaceOffset >= 0) {
            String source = draw.effect == null ? null : draw.effect.shader().fragmentSource();
            SceneNativeLayer.Style style = draw.nativeLayer == null ? null : draw.nativeLayer.style();
            int masks = draw.localLighting ? localLights.maskCount() : 0;
            int spotMaps = draw.localLighting ? localLights.shadowCount() : 0;
            RenderPipeline surface = UiMesh3DPipeline.getSurface(textured, draw.translucent, drawingShadows,
                    draw.shadowReceiver, style, draw.localLighting, masks, spotMaps, source);
            if (surface == null && source != null) {
                surface = UiMesh3DPipeline.getSurface(textured, draw.translucent, drawingShadows,
                        draw.shadowReceiver, style, draw.localLighting, masks, spotMaps, null);
            }
            if (surface != null) {
                draw.surfacePipeline = true;
                return surface;
            }
        }
        boolean instanced = draw.instances > 1;
        int variant = (textured ? 1 : 0) + (instanced ? 4 : draw.translucent ? 2 : 0);
        if (pipelines[variant] == null)
            pipelines[variant] = UiMesh3DPipeline.get(textured, draw.translucent, instanced);
        return pipelines[variant];
    }

    /**
     * Writes the world and light-clip transforms, normalized comparison settings, time and user data.
     * The local-to-light transform is {@code lightClip * world}, using the light and node transforms of this draw.
     *
     * @param draw    command owning the allocated std140 slice
     * @param seconds timeline time in seconds
     */
    private void writeSurfaceUniform(Draw draw, float seconds) {
        uniformBytes.position(draw.surfaceOffset);
        SceneMeshData.writeClipMatrix(uniformBytes, draw.world);
        SceneMeshData.writeClipMatrix(uniformBytes,
                draw.shadowReceiver ? clip.setProduct(shadowClip, draw.world) : draw.world);
        SceneNativeLayer.Glint glint = drawingShadows || draw.nativeLayer == null
                ? SceneNativeLayer.Glint.NONE : draw.nativeLayer.style().glint;
        uniformBytes.putFloat(draw.shadowReceiver ? frameShadows.bias() : 0)
                .putFloat(draw.shadowReceiver ? frameShadows.strength() : 0).putFloat(seconds)
                .putFloat(glint == SceneNativeLayer.Glint.NONE ? 0 : UiMesh3DPipeline.glintStrength());
        SceneMaterialEffect effect = draw.effect;
        if (effect == null) {
            uniformBytes.putFloat(0).putFloat(0).putFloat(0).putFloat(0);
        } else {
            uniformBytes.putFloat(effect.x()).putFloat(effect.y()).putFloat(effect.z()).putFloat(effect.w());
        }
        UiMesh3DPipeline.writeGlintUv(uniformBytes, glint);
        SceneMeshData.writeEffectUniform(uniformBytes,
                draw.effectBounds == null ? draw.mesh.bounds() : draw.effectBounds, effect, seconds, draw.receiveSpotShadows);
    }

    /**
     * Объединяет соседние команды одного меша и материала без динамического освещения и с записью глубины. Сохраняет порядок
     * равных глубин и порядок прозрачных слоёв. Неиспользованные элементы uniform-массива могут
     * перекрывать следующий блок в общем буфере. Шейдер читает только отправленные экземпляры.
     *
     * @param alignment требуемое выравнивание начала uniform-блока в байтах.
     * @return размер буфера, включающий хвост последнего uniform-массива.
     */
    private int layoutUniforms(int alignment) {
        int end = 0;
        int size = 0;
        for (int i = 0; i < drawCount; ) {
            Draw draw = draws[i];
            // Native color layers still need the surface pipeline for glint and depth-equal overlays.
            boolean surface = draw.localLighting || draw.shadowReceiver || draw.effect != null
                    || (!drawingShadows && draw.nativeLayer != null);
            int instances = 1;
            if (!surface && draw.terrainBatch == null && !draw.wire && !draw.translucent
                    && draw.material.shading() == Material.Shading.UNLIT) {
                int limit = Math.min(drawCount - i, UiMesh3DShaders.MAX_INSTANCES);
                while (instances < limit) {
                    Draw next = draws[i + instances];
                    if (next.terrainBatch != null || next.mesh != draw.mesh || next.material != draw.material || next.wire
                            || next.effect != null || next.shadowReceiver || next.localLighting
                            || (!drawingShadows && next.nativeLayer != null)) break;
                    instances++;
                }
            }
            draw.instances = instances;
            draw.uniformOffset = align(end, alignment);
            end = Math.addExact(draw.uniformOffset, SceneMeshData.UNIFORM_BYTES);
            draw.surfaceOffset = -1;
            if (surface) {
                draw.surfaceOffset = align(end, alignment);
                end = Math.addExact(draw.surfaceOffset, UiMesh3DShaders.SURFACE_BYTES);
            }
            size = Math.max(end, size);
            if (instances > 1) {
                draw.instanceOffset = align(end, alignment);
                end = Math.addExact(draw.instanceOffset, instances * SceneMeshData.CLIP_BYTES);
                size = Math.max(size, Math.addExact(draw.instanceOffset, UiMesh3DShaders.INSTANCE_BYTES));
            }
            drawCalls++;
            i += instances;
        }
        return size;
    }

    /**
     * Выполняет подготовленные команды без записи данных в середине GPU-прохода.
     *
     * @param pass     текущий проход.
     * @param uniforms срез со всеми uniform-блоками.
     * @param start    индекс первой команды слоя.
     * @param end      индекс за последней командой слоя.
     */
    private void draw(RenderPass pass, GpuBufferSlice uniforms, int start, int end) {
        draw(pass, uniforms, start, end, false);
    }

    /**
     * Binds the shared draw uniforms and issues direct and indirect commands.
     *
     * @param pass     active GPU pass
     * @param uniforms packed uniform storage
     * @param start    first draw index, inclusive
     * @param end      last draw index, exclusive
     * @param seed     whether the batched draws use the prior visibility list
     */
    private void draw(RenderPass pass, GpuBufferSlice uniforms, int start, int end, boolean seed) {
        RenderPipeline pipeline = null;
        UiTextureBinding texture = null;
        UiTextureBinding foilTexture = null;
        for (int i = start; i < end; i += draws[i].instances) {
            Draw draw = draws[i];
            if (pipeline != draw.pipeline) {
                pipeline = draw.pipeline;
                MinecraftGpuCompat.setPipeline(pass, pipeline);
                texture = null;
                foilTexture = null;
                if (draw.surfacePipeline && draw.shadowReceiver) {
                    MinecraftGpuCompat.bindTexture(pass, "SceneShadowMap", shadowTarget.nativeTarget().getDepthTextureView(),
                            RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                }
                if (draw.surfacePipeline && draw.localLighting) localLights.bind(pass);
            }
            if (texture != draw.texture) {
                texture = draw.texture;
                if (texture != null)
                    MinecraftGpuCompat.bindTexture(pass, "Sampler0", texture.view(), texture.sampler());
            }
            if (draw.surfacePipeline && !drawingShadows && draw.nativeLayer != null
                    && draw.nativeLayer.foil() != null && foilTexture != draw.nativeLayer.foil() && texture != null) {
                foilTexture = draw.nativeLayer.foil();
                MinecraftGpuCompat.bindTexture(pass, "GlintSampler", foilTexture.view(), foilTexture.sampler());
            }
            pass.setUniform("SceneMesh", uniforms.buffer().slice(uniforms.offset() + draw.uniformOffset,
                    SceneMeshData.UNIFORM_BYTES));
            if (draw.surfacePipeline) {
                pass.setUniform("SceneSurface", uniforms.buffer().slice(uniforms.offset() + draw.surfaceOffset,
                        UiMesh3DShaders.SURFACE_BYTES));
            }
            if (draw.instances > 1) {
                pass.setUniform("SceneInstances", uniforms.buffer().slice(uniforms.offset() + draw.instanceOffset,
                        UiMesh3DShaders.INSTANCE_BYTES));
            }
            if (draw.terrainBatch != null) {
                terrainGpu.draw(pass, draw.terrainBatch, seed);
            } else {
                MinecraftGpuCompat.drawSceneMesh(pass, draw.gpu.vertexSlice, draw.gpu.indices, draw.gpu.firstIndex,
                        draw.mesh.indexCount(), draw.instances);
            }
        }
    }

    /**
     * Получает буферы по идентичности неизменяемого меша или загружает его.
     *
     * @param draw    geometry and its upload requirements
     * @param profile optional color-pass timing accumulator
     * @return живая пара GPU-буферов.
     */
    private GpuMesh mesh(Draw draw, SceneTracyMetrics.Preparation profile) {
        Mesh3D mesh = draw.mesh;
        GpuMesh gpu = meshes.get(mesh);
        if (gpu == null) {
            long start = profile == null ? 0 : System.nanoTime();
            gpu = upload(mesh, draw.sharedTerrainMesh, draw.sortQuads, profile);
            if (profile != null) {
                profile.add(MESH_UPLOAD, System.nanoTime() - start);
                profile.add(MESH_BYTES, gpu.bytes);
            }
            meshes.put(mesh, gpu);
            meshBytes += gpu.bytes;
            uploads++;
        }
        gpu.lastUse = passSequence;
        return gpu;
    }

    /**
     * Uploads the mesh and makes its index buffer writable for batched fluids.
     *
     * @param mesh              исходные вершины и индексы.
     * @param sharedTerrainMesh whether geometry can occupy a range in a shared terrain page
     * @param sortQuads         whether the index buffer will be updated in camera-depth order
     * @param profile           optional color-pass timing accumulator
     * @return буферы, освобождаемые вместе с кэшем.
     */
    private GpuMesh upload(Mesh3D mesh, boolean sharedTerrainMesh, boolean sortQuads,
                           SceneTracyMetrics.Preparation profile) {
        if (DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL.getVertexSize() != SceneMeshData.VERTEX_BYTES) {
            throw new IllegalStateException("Minecraft scene vertex format does not match UniGUI packing");
        }
        int vertexSize = Math.multiplyExact(SceneMeshData.VERTEX_BYTES, mesh.vertexCount());
        int indexSize = Math.multiplyExact(Integer.BYTES, mesh.indexCount());
        long bytes = (long) vertexSize + indexSize;
        if (sharedTerrainMesh && bytes <= Integer.MAX_VALUE) {
            SceneTerrainBufferPool.Allocation allocation = terrainBuffers.allocate((int) bytes, profile);
            if (allocation != null) return uploadTerrain(mesh, allocation, vertexSize, (int) bytes);
        }
        ByteBuffer staging = meshStaging(Math.max(vertexSize, indexSize));
        GpuBuffer vertices = null;
        GpuBuffer indices = null;
        try {
            SceneMeshData.writeVertices(mesh, staging);
            staging.flip();
            long start = profile == null ? 0 : System.nanoTime();
            vertices = RenderSystem.getDevice().createBuffer(() -> "UniGUI scene vertices", GpuBuffer.USAGE_VERTEX, staging);
            if (profile != null) profile.add(BUFFER_CREATE, System.nanoTime() - start);
            staging.clear();
            SceneMeshData.writeIndices(mesh, staging);
            staging.flip();
            int indexUsage = sortQuads ? GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST : GpuBuffer.USAGE_INDEX;
            if (profile != null) start = System.nanoTime();
            indices = RenderSystem.getDevice().createBuffer(() -> "UniGUI scene indices", indexUsage, staging);
            if (profile != null) profile.add(BUFFER_CREATE, System.nanoTime() - start);
            return new GpuMesh(vertices, indices, bytes, sortQuads ? new SceneQuadOrder(mesh) : null);
        } catch (RuntimeException | Error failure) {
            if (vertices != null) vertices.close();
            if (indices != null) indices.close();
            throw failure;
        }
    }

    /**
     * Packs vertices followed by indices in one write into an unused page range.
     *
     * @param mesh       geometry to upload
     * @param allocation reserved range aligned to the vertex stride
     * @param vertexSize length of the vertex array in bytes
     * @param bytes      combined vertex and index lengths in bytes
     * @return drawable GPU ranges backed by the shared page
     */
    private GpuMesh uploadTerrain(Mesh3D mesh, SceneTerrainBufferPool.Allocation allocation, int vertexSize, int bytes) {
        try {
            ByteBuffer staging = meshStaging(bytes);
            SceneMeshData.writeVertices(mesh, staging);
            SceneMeshData.writeIndices(mesh, staging);
            staging.flip();
            GpuBuffer buffer = allocation.buffer();
            int offset = allocation.offset();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(offset, bytes), staging);
            int firstIndex = (offset + vertexSize) / Integer.BYTES;
            return new GpuMesh(buffer.slice(offset, vertexSize), buffer, firstIndex, bytes, null, allocation);
        } catch (RuntimeException | Error failure) {
            terrainBuffers.retire(allocation);
            terrainBuffers.finishFrame();
            throw failure;
        }
    }

    /**
     * Clears the reusable CPU buffer, growing it geometrically when a mesh needs more space.
     *
     * @param required minimum capacity in bytes
     * @return native-order staging buffer positioned at its beginning
     */
    private ByteBuffer meshStaging(int required) {
        if (meshUploadBytes == null) meshUploadBytes = MemoryUtil.memAlloc(Math.max(4096, required));
        else if (meshUploadBytes.capacity() < required) {
            int capacity = (int) Math.min(Integer.MAX_VALUE, Math.max(required, 2L * meshUploadBytes.capacity()));
            meshUploadBytes = MemoryUtil.memRealloc(meshUploadBytes, capacity);
        }
        return meshUploadBytes.clear();
    }

    /**
     * Retires either owned buffers or a shared allocation after its last draw.
     *
     * @param gpu evicted mesh
     */
    private void retireGpuMesh(GpuMesh gpu) {
        if (gpu.allocation == null) RenderSystem.queueFencedTask(gpu::close);
        else terrainBuffers.retire(gpu.allocation);
    }

    /**
     * Retires least recently used buffers according to the scene's current budget.
     *
     * @param budget cache limits for the completed scene render
     */
    private void trimMeshes(SceneMeshCacheBudget budget) {
        if (!budget.needsTrimming(meshBytes, meshes.size())) return;
        var entries = meshes.values().iterator();
        while (entries.hasNext()) {
            GpuMesh oldest = entries.next();
            if (!budget.evictsOldest(meshBytes, meshes.size(), passSequence - oldest.lastUse)) break;
            entries.remove();
            meshBytes -= oldest.bytes;
            retireGpuMesh(oldest);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void close() {
        uniformStream.close();
        if (tracyMetrics != null) tracyMetrics.close();
        if (terrainGpu != null) terrainGpu.close();
        if (fluidIndexBytes != null) {
            MemoryUtil.memFree(fluidIndexBytes);
            fluidIndexBytes = null;
        }
        if (fog != null) fog.close();
        if (localLights != null) localLights.close();
        if (shadowTarget != null) {
            shadowTarget.close();
            shadowTarget = null;
        }
        if (vanilla != null) {
            vanilla.close();
            vanilla = null;
        }
        for (GpuMesh mesh : meshes.values()) {
            if (mesh.allocation == null) mesh.close();
        }
        terrainBuffers.close();
        meshes.clear();
        meshBytes = 0;
        if (meshUploadBytes != null) {
            MemoryUtil.memFree(meshUploadBytes);
            meshUploadBytes = null;
        }
        if (uniformBytes != null) {
            MemoryUtil.memFree(uniformBytes);
            uniformBytes = null;
        }
    }

    /**
     * Identifies the contents of the persistent directional depth target for a static terrain caster.
     *
     * @param caster    weak identity of the terrain that populated the target
     * @param geometry  revision of the caster's block geometry
     * @param transform caster's local-to-world transform when depth was written
     * @param bounds    caster bounds used for shadow-pass frustum culling, or null
     * @param source    active block mesh cache, including its lighting mode
     * @param resources revision of the current block and fluid model sets
     * @param light     direction used to project the depth map
     * @param settings  shadow map volume and resolution
     */
    record TerrainShadowKey(WeakReference<StructureNode> caster, long geometry, MutableMat4 transform,
                            Aabb bounds, SceneBlockMeshes source, long resources, DirectionalLight light,
                            DirectionalShadows settings) {
        /**
         * Captures a key after the renderer writes the depth map.
         *
         * @param terrain   current terrain caster
         * @param source    current block mesh cache
         * @param resources generation of the scene's model resources
         * @param light     enabled directional light
         * @param settings  enabled shadow volume
         * @return key for the populated depth map
         */
        static TerrainShadowKey capture(StructureNode terrain, SceneBlockMeshes source, long resources,
                                        DirectionalLight light, DirectionalShadows settings) {
            return new TerrainShadowKey(new WeakReference<>(terrain), terrain.blockGeometryRevision(),
                    terrain.worldMatrix(new MutableMat4()), terrain.bounds(), source, resources, light, settings);
        }

        /**
         * Checks actual depth-map inputs. Bias, strength and light color are applied when shading receivers.
         *
         * @param terrain   current terrain caster
         * @param source    current block mesh cache
         * @param resources generation of the scene's model resources
         * @param light     current enabled directional light
         * @param settings  current enabled shadow volume
         * @param scratch   reusable matrix for the current caster transform
         * @return true if the directional depth map still applies
         */
        boolean matches(StructureNode terrain, SceneBlockMeshes source, long resources, DirectionalLight light,
                        DirectionalShadows settings, MutableMat4 scratch) {
            if (!caster.refersTo(terrain) || !terrain.visible() || !terrain.castsShadow()
                    || geometry != terrain.blockGeometryRevision() || this.source != source || this.resources != resources
                    || Float.compare(this.light.x(), light.x()) != 0 || Float.compare(this.light.y(), light.y()) != 0
                    || Float.compare(this.light.z(), light.z()) != 0 || this.settings.resolution() != settings.resolution()
                    || this.settings.centerX() != settings.centerX() || this.settings.centerY() != settings.centerY()
                    || this.settings.centerZ() != settings.centerZ() || this.settings.size() != settings.size()
                    || !Objects.equals(bounds, terrain.bounds())) return false;
            terrain.worldMatrix(scratch);
            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 4; column++) {
                    if (Double.compare(transform.get(row, column), scratch.get(row, column)) != 0) return false;
                }
            }
            return true;
        }
    }

    /**
     * Переиспользуемая команда рисования одного видимого меша.
     */
    private static final class Draw {
        /**
         * Мировое преобразование узла.
         */
        private final MutableMat4 world = new MutableMat4();
        /**
         * Геометрия текущего узла.
         */
        private Mesh3D mesh;
        /**
         * Packed opaque terrain geometry, or null for a direct draw.
         */
        private SceneTerrainGpu.Batch terrainBatch;
        /**
         * Whether this draw uses a fluid batch with per-quad transparency ordering.
         */
        private boolean sortQuads;
        /**
         * Whether this section mesh can occupy a range in a shared terrain buffer.
         */
        private boolean sharedTerrainMesh;
        /**
         * Материал текущего узла.
         */
        private Material material;
        /**
         * Custom shader function and parameters for this draw, or null.
         */
        private SceneMaterialEffect effect;
        /**
         * Owner of the active effect, or null to use scene time.
         */
        private SceneNode effectNode;
        /**
         * Local AABB shared by all of this node's effect draws, or null for default mesh bounds.
         */
        private Aabb effectBounds;
        /**
         * Whether the color shader should sample the directional shadow map.
         */
        private boolean shadowReceiver;
        /**
         * Whether this material is lit by the scene's shared point and spot lights.
         */
        private boolean localLighting;
        /**
         * Whether perspective shadow maps affect this node in the color pass.
         */
        private boolean receiveSpotShadows;
        /**
         * Whether the selected program binds the advanced surface uniform block.
         */
        private boolean surfacePipeline;
        /**
         * Читает глубину без записи и смешивает цвет с фоном.
         */
        private boolean translucent;
        /**
         * Z центра меша в камере для сортировки.
         */
        private double depth;
        /**
         * Номер команды в порядке дерева.
         */
        private int order;
        /**
         * Число экземпляров подряд, начиная с этой команды.
         */
        private int instances;
        /**
         * Смещение общего блока материала в байтах.
         */
        private int uniformOffset;
        /**
         * Surface uniform offset in bytes, or -1 when the draw uses standard uniforms alone.
         */
        private int surfaceOffset;
        /**
         * Смещение блока экземпляров в байтах, используется только при instances > 1.
         */
        private int instanceOffset;
        /**
         * Подготовленный вариант пайплайна.
         */
        private RenderPipeline pipeline;
        /**
         * Разрешённая текстура или null.
         */
        private UiTextureBinding texture;
        /**
         * Texture binding of a transient native mesh, or null for cached scene geometry.
         */
        private SceneNativeLayer nativeLayer;
        /**
         * Привязанные статические буферы.
         */
        private GpuMesh gpu;
        /**
         * Scene node that produced this draw, or null for the editor highlight.
         */
        private SceneNode node;
        /**
         * Whether this command draws wireframe edges of an earlier surface draw.
         */
        private boolean wire;

        /**
         * Освобождает ссылки на текущую сцену перед следующим проходом.
         */
        private void releaseReferences() {
            mesh = null;
            terrainBatch = null;
            sortQuads = false;
            sharedTerrainMesh = false;
            material = null;
            effect = null;
            effectNode = null;
            effectBounds = null;
            pipeline = null;
            texture = null;
            nativeLayer = null;
            gpu = null;
            node = null;
        }
    }

    /**
     * Owns a mesh's vertices and indices. The indices of fluid batches can be reordered.
     */
    private static final class GpuMesh {
        /**
         * Срез с полным набором вершин.
         */
        private final GpuBufferSlice vertexSlice;
        /**
         * Буфер индексов.
         */
        private final GpuBuffer indices;
        /**
         * Offset of the index range, measured in 32-bit index elements.
         */
        private final int firstIndex;
        /**
         * Shared terrain range, or null when the mesh owns both buffers.
         */
        private final SceneTerrainBufferPool.Allocation allocation;
        /**
         * Cached index ordering for batched fluids, or null for static indices.
         */
        private final SceneQuadOrder quadOrder;
        /**
         * Суммарный размер данных в байтах.
         */
        private final long bytes;
        /**
         * Whether the latest fluid order still needs to be copied to the GPU.
         */
        private boolean fluidIndicesDirty;
        /**
         * Номер последнего прохода, использовавшего эти буферы.
         */
        private long lastUse;

        /**
         * Принимает во владение буферы.
         *
         * @param vertices  буфер вершин.
         * @param indices   буфер индексов.
         * @param bytes     суммарный размер в байтах.
         * @param quadOrder fluid sort state or null for a static mesh
         */
        private GpuMesh(GpuBuffer vertices, GpuBuffer indices, long bytes, SceneQuadOrder quadOrder) {
            this(vertices.slice(), indices, 0, bytes, quadOrder, null);
        }

        /**
         * Describes the vertex and index ranges to bind for this mesh.
         *
         * @param vertexSlice vertex bytes needed for the draw
         * @param indices     buffer holding the index range
         * @param firstIndex  offset of the first index in 32-bit elements
         * @param bytes       total geometry bytes used by the mesh
         * @param quadOrder   fluid ordering state, or null for static indices
         * @param allocation  shared range that owns both slices, or null for dedicated buffers
         */
        private GpuMesh(GpuBufferSlice vertexSlice, GpuBuffer indices, int firstIndex, long bytes,
                        SceneQuadOrder quadOrder, SceneTerrainBufferPool.Allocation allocation) {
            this.vertexSlice = vertexSlice;
            this.indices = indices;
            this.firstIndex = firstIndex;
            this.allocation = allocation;
            this.bytes = bytes;
            this.quadOrder = quadOrder;
        }

        /**
         * Освобождает выделенные GPU-ресурсы.
         */
        private void close() {
            vertexSlice.buffer().close();
            indices.close();
        }
    }
}
