package dev.sixik.unigui.api.debug;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.render.DrawCommandType;

@AiDoc(
        summary = "Optional sink used by render and cache code to collect debug metrics.",
        purpose = "Lets custom backends report comparable frame, batching, geometry, shader, and texture-cache metrics to the built-in debug tooling.",
        useWhen = "Integrate a custom render backend or cache implementation with `UIContext.debugCounters()`.",
        criticalRules = {
                "Call `beginFrame` once before recording metrics for a new frame.",
                "Record non-negative counts for work actually submitted; snapshots sanitize invalid values but cannot repair double-counting.",
                "Use `NOOP` when collection is disabled instead of adding null checks to hot paths."
        },
        related = {"UiDebugSnapshot", "UiRenderSnapshot", "DrawCommandType"})
public interface UiDebugCounters {
    UiDebugCounters NOOP = new UiDebugCounters() {
    };

    default void beginFrame(long frameIndex) {
    }

    default void recordDrawCommands(int count) {
    }

    default void recordBatches(int count) {
    }

    /**
     * Records a single command for draw-list distribution analysis.
     */
    default void recordDrawCommand(DrawCommandType type) {
    }

    /**
     * Records a batch and the estimated work the backend will perform for it.
     */
    default void recordBatch(DrawCommandType type, int commandCount, boolean barrier,
                             int estimatedDrawCalls, int estimatedVertices, int estimatedIndices) {
    }

    /**
     * Records additional command properties useful for future optimizations.
     */
    default void recordRenderFeatures(int textGlyphs, int textCommands, int textureCommands,
                                      int textureSwitches, int meshVertices, int pathElements,
                                      int transformCommands, int clipCommands) {
    }

    /**
     * Records the volume of data passed to the backend by shader commands.
     */
    default void recordShaderFeatures(int uniformCount, int textureCount) {
    }

    /**
     * Records actual SDF renderer work for a completed backend frame.
     */
    default void recordSdfRuntime(long passes, long commands, long drawCalls,
                                  long uniformUploads, long flushes, long nanos) {
    }

    default void recordFrameCpuMillis(float millis) {
    }

    default void recordFrameTotalMillis(float millis) {
    }

    default void recordFrameGpuMillis(float millis) {
    }

    default void recordTextureCacheHit() {
    }

    default void recordTextureCacheMiss(String reason) {
    }

    default void recordTextureRender() {
    }

    @AiDoc(section = "Snapshots", sectionOrder = 20, order = 10,
            summary = "Returns frame-level timing, command, batch, and texture-cache metrics.")
    default UiDebugSnapshot snapshot() {
        return UiDebugSnapshot.EMPTY;
    }

    @AiDoc(section = "Snapshots", sectionOrder = 20, order = 20,
            summary = "Returns detailed draw-list and backend-work metrics for the latest frame.")
    default UiRenderSnapshot renderSnapshot() {
        return UiRenderSnapshot.EMPTY;
    }
}
