package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.*;

/**
 * Rebuild and render frequency policy for retained UI.
 *
 * <p>The policy allows the runtime to skip redrawing static screens every frame, or conversely
 * maintain continuous rendering for animations, shader effects, and editor previews.</p>
 */
@AiDoc(
        summary = "Frame-rate and invalidation policy controlling how frequently retained UI trees are rebuilt and rendered.",
        purpose = "Minimizes unnecessary CPU and GPU rendering overhead by switching between continuous rendering, on-dirty invalidation, fixed FPS, or display VSYNC.",
        useWhen = {
                "Configuring render refresh behavior on Window, Screen, or root UI container.",
                "Optimizing static HUDs or dialogs to only render when invalidated (onDirty).",
                "Locking animations or editor viewports to VSYNC or a specific target FPS."
        },
        criticalRules = {
                "In ON_DIRTY mode, the UI will not redraw unless an explicit dirty/invalidation call occurs.",
                "fixedFps requires a positive finite float; non-positive values throw IllegalArgumentException."
        },
        related = {"RenderContext", "DrawScope", "DrawList"}
)
@WikiPage(
        title = "<key:ui.render.policy.title>",
        slug = "ui-render-policy",
        category = "<key:ui.render.policy.category>",
        summary = "<key:ui.render.policy.summary>",
        order = 15)
@WikiSection(
        title = "<key:ui.render.policy.section.overview.title>",
        markdown = "<key:ui.render.policy.section.overview.body>",
        order = 10)
@WikiSection(
        title = "<key:ui.render.policy.section.modes.title>",
        markdown = "<key:ui.render.policy.section.modes.body>",
        order = 20)
@WikiSection(
        title = "<key:ui.render.policy.section.power.title>",
        markdown = "<key:ui.render.policy.section.power.body>",
        order = 30)
@WikiExample(
        title = "<key:ui.render.policy.example.dirty.title>",
        code = "<key:ui.render.policy.example.dirty.code>",
        order = 10)
@WikiExample(
        title = "<key:ui.render.policy.example.vsync.title>",
        code = "<key:ui.render.policy.example.vsync.code>",
        order = 20)
public final class UiRenderPolicy {
    private static final UiRenderPolicy CONTINUOUS = new UiRenderPolicy(Mode.CONTINUOUS, 0.0f);
    private static final UiRenderPolicy ON_DIRTY = new UiRenderPolicy(Mode.ON_DIRTY, 0.0f);
    private static final UiRenderPolicy VSYNC = new UiRenderPolicy(Mode.VSYNC, 0.0f);
    private final Mode mode;
    private final float fps;

    private UiRenderPolicy(Mode mode, float fps) {
        this.mode = mode;
        this.fps = fps;
    }

    /**
     * @return continuous render policy
     */
    @WikiMethod(
            title = "<key:ui.render.policy.method.continuous.title>",
            summary = "<key:ui.render.policy.method.continuous.summary>",
            order = 10)
    @WikiReturn("<key:ui.render.policy.method.continuous.return>")
    public static UiRenderPolicy continuous() {
        return CONTINUOUS;
    }

    /**
     * @return policy that renders only on dirty/invalidation signal
     */
    @WikiMethod(
            title = "<key:ui.render.policy.method.on_dirty.title>",
            summary = "<key:ui.render.policy.method.on_dirty.summary>",
            order = 20)
    @WikiReturn("<key:ui.render.policy.method.on_dirty.return>")
    public static UiRenderPolicy onDirty() {
        return ON_DIRTY;
    }

    /**
     * Creates a fixed-rate render policy.
     *
     * @param fps UI frame rate
     * @return policy with fixed fps
     */
    @WikiMethod(
            title = "<key:ui.render.policy.method.fixed_fps.title>",
            summary = "<key:ui.render.policy.method.fixed_fps.summary>",
            order = 30)
    @WikiReturn("<key:ui.render.policy.method.fixed_fps.return>")
    public static UiRenderPolicy fixedFps(
            @WikiParameter(name = "fps", description = "<key:ui.render.policy.method.fixed_fps.fps>")
            float fps) {
        if (!Float.isFinite(fps) || fps <= 0.0f) {
            throw new IllegalArgumentException("fps must be finite and greater than zero");
        }
        return new UiRenderPolicy(Mode.FIXED_FPS, fps);
    }

    /**
     * Uses the current Minecraft/window refresh rate as the UI render interval.
     *
     * @return vsync-synchronized policy
     */
    @WikiMethod(
            title = "<key:ui.render.policy.method.vsync.title>",
            summary = "<key:ui.render.policy.method.vsync.summary>",
            order = 40)
    @WikiReturn("<key:ui.render.policy.method.vsync.return>")
    public static UiRenderPolicy vsync() {
        return VSYNC;
    }

    /**
     * @return policy mode
     */
    @WikiMethod(
            title = "<key:ui.render.policy.method.mode.title>",
            summary = "<key:ui.render.policy.method.mode.summary>",
            order = 15)
    @WikiReturn("<key:ui.render.policy.method.mode.return>")
    public Mode mode() {
        return mode;
    }

    /**
     * @return fps for {@link Mode#FIXED_FPS}, or {@code 0.0f}
     */
    @WikiMethod(
            title = "<key:ui.render.policy.method.fps.title>",
            summary = "<key:ui.render.policy.method.fps.summary>",
            order = 60)
    @WikiReturn("<key:ui.render.policy.method.fps.return>")
    public float fps() {
        return fps;
    }

    /**
     * Returns the fixed-fps policy interval in nanoseconds.
     *
     * @return interval, or {@code 0} if the mode is not {@link Mode#FIXED_FPS}
     */
    @WikiMethod(
            title = "<key:ui.render.policy.method.interval_nanos.title>",
            summary = "<key:ui.render.policy.method.interval_nanos.summary>",
            order = 70)
    @WikiReturn("<key:ui.render.policy.method.interval_nanos.return>")
    public long intervalNanos() {
        return mode == Mode.FIXED_FPS
                ? Math.max(1L, Math.round(1_000_000_000.0 / fps))
                : 0L;
    }

    /**
     * Render policy operating mode.
     */
    @AiDoc(
            summary = "Operational modes for UiRenderPolicy.",
            purpose = "Enumerates redraw triggers: continuous per-frame, on-dirty signal, fixed FPS interval, or display VSYNC.",
            useWhen = {"Inspecting the active mode of a UiRenderPolicy instance."},
            related = {"UiRenderPolicy"}
    )
    public enum Mode {
        /**
         * UI is rebuilt and rendered every frame.
         */
        CONTINUOUS,
        /**
         * UI is rendered only after an invalidation/dirty signal.
         */
        ON_DIRTY,
        /**
         * UI is rendered at a fixed frequency.
         */
        FIXED_FPS,
        /**
         * UI follows the window/backend refresh rate.
         */
        VSYNC
    }
}
