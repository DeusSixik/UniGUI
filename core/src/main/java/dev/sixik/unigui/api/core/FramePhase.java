package dev.sixik.unigui.api.core;

/**
 * Phases of a single UI frame.
 *
 * <p>The phases describe the order in which the runtime normally applies deferred mutations,
 * input, layout, animation, and rendering. They are useful for the profiler, debug overlay,
 * and systems that need to know at which point in the frame code is executing.</p>
 *
 * @see FrameContext#phase()
 */
public enum FramePhase {
    /**
     * Start of the frame; prepares counters and temporary snapshots.
     */
    BEGIN_FRAME,

    /**
     * Applies deferred mutations to the UI tree or state.
     */
    APPLY_MUTATIONS,

    /**
     * Processes mouse, keyboard, and gamepad events.
     */
    INPUT,

    /**
     * Measures and arranges widgets.
     */
    LAYOUT,

    /**
     * Updates transitions, tweens, and style animations.
     */
    ANIMATION,

    /**
     * Collects draw commands from the widget tree.
     */
    BUILD_DRAW_LIST,

    /**
     * Groups draw commands for the backend renderer.
     */
    BATCH,

    /**
     * Submits prepared commands to the render backend.
     */
    RENDER,

    /**
     * Completes the frame and resets transient state.
     */
    END_FRAME
}