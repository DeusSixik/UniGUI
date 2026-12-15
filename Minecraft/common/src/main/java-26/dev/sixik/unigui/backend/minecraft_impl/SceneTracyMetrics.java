package dev.sixik.unigui.backend.minecraft_impl;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.shadow.tracy.Tracy;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Publishes scene counters and asynchronous GPU durations to the connected Tracy session.
 */
final class SceneTracyMetrics implements AutoCloseable {
    /**
     * Maximum number of unresolved GPU samples kept per scene renderer.
     */
    private static final int MAX_PENDING = 8;
    /**
     * Registered Tracy plot IDs, shared by all 26.x scene renderers.
     */
    private static final int GPU_MS = Tracy.registerPlot("UniGUI Scene3D GPU (ms)");
    private static final int DRAW_CALLS = Tracy.registerPlot("UniGUI Scene3D draw calls");
    private static final int MESH_UPLOADS = Tracy.registerPlot("UniGUI Scene3D mesh uploads");
    /**
     * Vertex and index bytes held by the direct mesh cache after trimming.
     */
    private static final int MESH_CACHE_BYTES = Tracy.registerPlot("UniGUI Scene3D mesh cache bytes");
    /**
     * Mesh entries retired during one scene render.
     */
    private static final int MESH_EVICTIONS = Tracy.registerPlot("UniGUI Scene3D mesh evictions");
    /**
     * Pending queries in submission order. Polling uses the render backend's nonblocking query API.
     */
    private final ArrayDeque<Sample> pending = new ArrayDeque<>(MAX_PENDING);
    /**
     * Reused counters for the color pass preparation.
     */
    private final Preparation preparation = new Preparation();
    /**
     * Whether timestamp queries failed on the active renderer.
     */
    private boolean timerUnavailable;

    /**
     * Releases a timer only after its queued commands have completed.
     *
     * @param query unfinished backend timer
     */
    private static void retire(Object query) {
        RenderSystem.queueFencedTask(() -> MinecraftGpuCompat.closeTimer(query));
    }

    /**
     * Collects ready timestamps and opens a new GPU measurement when there is capacity.
     *
     * @param session current Tracy connection, or zero when profiling is inactive
     * @return measurement handle, or null if no timestamp was recorded
     */
    Object begin(int session) {
        try {
            while (!pending.isEmpty()) {
                Sample sample = pending.peek();
                var elapsed = MinecraftGpuCompat.timerNanos(sample.query);
                if (elapsed.isEmpty()) break;
                pending.remove();
                MinecraftGpuCompat.closeTimer(sample.query);
                if (sample.session == session) Tracy.plot(GPU_MS, elapsed.getAsLong() / 1_000_000.0, session);
            }
            return session == 0 || timerUnavailable || pending.size() >= MAX_PENDING
                    ? null : MinecraftGpuCompat.beginTimer();
        } catch (RuntimeException failure) {
            disableTimers(failure);
            return null;
        }
    }

    /**
     * Ends a GPU measurement and queues it for collection by a later scene render.
     *
     * @param query   timer started by begin, or null
     * @param session connection generation active when the measurement began
     */
    void end(Object query, int session) {
        if (query == null) return;
        try {
            MinecraftGpuCompat.endTimer(query);
            pending.add(new Sample(query, session));
        } catch (RuntimeException failure) {
            retire(query);
            disableTimers(failure);
        }
    }

    /**
     * Publishes CPU draw submissions and newly uploaded meshes for this scene render.
     *
     * @param session connection generation that owns the plots
     * @param draws   recorded draw commands
     * @param uploads new mesh uploads
     */
    void counters(int session, int draws, long uploads) {
        Tracy.plot(DRAW_CALLS, draws, session);
        Tracy.plot(MESH_UPLOADS, uploads, session);
    }

    /**
     * Publishes the current mesh working set and entries removed during the render.
     *
     * @param session   connection generation that owns the plots
     * @param bytes     cached vertex and index bytes, excluding free page space
     * @param evictions entries retired since the preceding render
     */
    void cacheCounters(int session, long bytes, long evictions) {
        Tracy.plot(MESH_CACHE_BYTES, bytes, session);
        Tracy.plot(MESH_EVICTIONS, evictions, session);
    }

    /**
     * Clears the color pass counters for a new sample.
     *
     * @return reusable measurements for the current scene render
     */
    Preparation startPreparation() {
        preparation.reset();
        return preparation;
    }

    /**
     * Drops timestamp profiling while keeping CPU scopes and plots available.
     *
     * @param failure backend error from a timestamp operation
     */
    private void disableTimers(RuntimeException failure) {
        timerUnavailable = true;
        close();
        UniGuiRuntime.logger(SceneTracyMetrics.class).warn("UniGUI scene GPU timestamps unavailable: {}", failure.getMessage());
    }

    /**
     * Retires any queries still outstanding when the viewport closes.
     */
    @Override
    public void close() {
        while (!pending.isEmpty()) retire(pending.remove().query);
    }

    /**
     * Per-frame measurements published once for the entire color pass.
     */
    enum PreparationMetric {
        TOTAL("prepare CPU (ms)", 1e-6),
        DRAW_RESOURCES("draw texture and pipeline CPU (ms)", 1e-6),
        MESH_RESOLVE("mesh resolve CPU (ms)", 1e-6),
        MESH_UPLOAD("mesh upload CPU (ms)", 1e-6),
        BUFFER_CREATE("mesh buffer creation CPU (ms)", 1e-6),
        MESH_BYTES("mesh upload bytes", 1),
        FLUID_SORT("fluid sort CPU (ms)", 1e-6),
        FLUID_PACK("fluid index packing CPU (ms)", 1e-6),
        FLUID_UPLOAD("fluid index upload CPU (ms)", 1e-6),
        FLUID_WRITES("fluid index writes", 1),
        FLUID_BYTES("fluid index upload bytes", 1),
        UNIFORM_PACK("uniform packing CPU (ms)", 1e-6),
        UNIFORM_UPLOAD("uniform upload CPU (ms)", 1e-6);

        /**
         * Stable plot ID for the lifetime of the profiler.
         */
        private final int plotId;
        /**
         * Multiplier from the native measurement unit to the display unit.
         */
        private final double plotScale;

        /**
         * Registers a scene plot.
         *
         * @param name      name suffix including the displayed unit, if applicable
         * @param plotScale display units per recorded unit
         */
        PreparationMetric(String name, double plotScale) {
            this.plotId = Tracy.registerPlot("UniGUI Scene3D " + name);
            this.plotScale = plotScale;
        }
    }

    /**
     * Accumulates render-thread measurements in nanoseconds, bytes, or counts.
     */
    static final class Preparation {
        /**
         * Stable iteration order without a per-frame enum array copy.
         */
        private static final PreparationMetric[] METRICS = PreparationMetric.values();
        /**
         * Current sample indexed by metric ordinal.
         */
        private final long[] values = new long[METRICS.length];

        /**
         * Clears the totals before the next color pass.
         */
        void reset() {
            Arrays.fill(values, 0);
        }

        /**
         * Adds work to a sampled frame.
         *
         * @param metric measurement to increment
         * @param value  nanoseconds, bytes, or operations according to the metric
         */
        void add(PreparationMetric metric, long value) {
            values[metric.ordinal()] += value;
        }

        /**
         * Publishes the per-frame totals to the current connection.
         *
         * @param session connection generation that owns the measurements
         */
        void publish(int session) {
            for (PreparationMetric metric : METRICS) {
                Tracy.plot(metric.plotId, values[metric.ordinal()] * metric.plotScale, session);
            }
        }
    }

    /**
     * @param query   backend GPU timer handle
     * @param session ID of the Tracy connection that owns this sample
     */
    private record Sample(Object query, int session) {
    }
}
