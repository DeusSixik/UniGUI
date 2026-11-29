package dev.sixik.unigui.api.render;

/**
 * Callback for backend-specific draw code inside a draw list.
 *
 * <p>This is an escape hatch for cases where standard {@link DrawCommand}s are insufficient. Because such
 * callbacks are harder to inspect and serialize, regular widgets should prefer declarative commands,
 * RenderPlan, or {@link DrawScope}.</p>
 */
@FunctionalInterface
public interface CustomDraw {
    /**
     * Executes custom drawing via the active backend.
     *
     * @param backend render backend for the current frame
     */
    void draw(RenderBackend backend);
}