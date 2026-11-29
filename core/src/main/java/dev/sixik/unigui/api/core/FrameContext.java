package dev.sixik.unigui.api.core;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.widget.Widget;

/**
 * Immutable snapshot of parameters for the current UI frame.
 *
 * <p>The context is passed to {@code tick(...)} and system frame steps so that widgets and services
 * can interpret time consistently. It holds no reference to the render backend and does not manage
 * queues: it contains frame data only.</p>
 *
 * @see FramePhase
 * @see Widget#tick(FrameContext)
 */
@AiDoc(
        summary = "Immutable per-frame timing and phase snapshot passed to UI updates.",
        purpose = "Provides consistent frame index, delta time, partial tick, and current frame phase to widgets and services.",
        useWhen = {"Reading timing or phase inside Widget.tick(FrameContext) or frame pipeline hooks."},
        related = {"FramePhase", "UIContext", "Widget"}
)
@WikiPage(
        title = "FrameContext",
        slug = "frame-context",
        category = "<key:core.runtime.category>",
        summary = "<key:frame.context.summary>",
        order = 40)
@WikiSection(title = "<key:frame.context.section.overview.title>", markdown = "<key:frame.context.section.overview.body>", order = 10)
@WikiExample(title = "<key:frame.context.example.tick.title>", code = "<key:frame.context.example.tick.code>", order = 10)
@WikiLink(label = "UIContext", target = "page:ui-context")
@WikiLink(label = "Widget", target = "page:widget")
public record FrameContext(long frameIndex, float deltaSeconds, float partialTick, FramePhase phase) {
    /**
     * Creates a frame context.
     *
     * @param frameIndex   monotonic UI frame index
     * @param deltaSeconds elapsed time since the previous frame in seconds
     * @param partialTick  fractional part of the Minecraft/backend tick, if available
     * @param phase        current frame phase
     */
    public FrameContext {
    }

    /**
     * @return monotonic UI frame index
     */
    @Override
    @AiDoc(section = "Frame Data", sectionOrder = 10, order = 10,
            summary = "Returns the monotonic UI frame index.")
    public long frameIndex() {
        return frameIndex;
    }

    /**
     * @return elapsed time since the previous frame in seconds
     */
    @Override
    @AiDoc(section = "Frame Data", sectionOrder = 10, order = 20,
            summary = "Returns the elapsed time since the previous frame in seconds.")
    public float deltaSeconds() {
        return deltaSeconds;
    }

    /**
     * @return fractional part of the backend tick for smooth interpolation
     */
    @Override
    @AiDoc(section = "Frame Data", sectionOrder = 10, order = 30,
            summary = "Returns the fractional backend tick for interpolation.")
    public float partialTick() {
        return partialTick;
    }

    /**
     * @return UI pipeline phase in which this context was created
     */
    @Override
    @AiDoc(section = "Frame Data", sectionOrder = 10, order = 40,
            summary = "Returns the UI pipeline phase associated with this snapshot.")
    public FramePhase phase() {
        return phase;
    }
}