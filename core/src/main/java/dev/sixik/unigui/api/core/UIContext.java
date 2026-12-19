package dev.sixik.unigui.api.core;

import dev.sixik.unigui.api.debug.DebugOverlaySettings;
import dev.sixik.unigui.api.debug.UiDebugCounters;
import dev.sixik.unigui.api.debug.UiProfiler;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.EventEmitter;
import dev.sixik.unigui.api.event.RoutedEventDispatcher;
import dev.sixik.unigui.api.input.*;
import dev.sixik.unigui.api.style.Theme;
import dev.sixik.unigui.api.widget.Widget;

/**
 * Runtime context of a single UI tree.
 *
 * <p>{@code UIContext} aggregates services required by widgets that should not be stored on each
 * widget directly: dispatcher, scale provider, routed events, hit testing, focus, clipboard, theme,
 * and debug/profiling infrastructure. This keeps widgets portable across the Minecraft runtime,
 * editor preview, and test environments.</p>
 *
 * <p>Most methods provide safe default implementations. A minimal backend only needs to implement
 * {@link #dispatcher()}, {@link #scaleProvider()}, and {@link #events()}. Other services can be
 * wired in incrementally as the runtime supports them.</p>
 *
 * @see Widget#uiContext()
 */
@AiDoc(
        summary = "Per-tree runtime service locator providing threading, scaling, input, styling, and debug services.",
        purpose = "Decouples widgets from host runtime details (Minecraft, editor preview, tests) via uniform service interfaces.",
        useWhen = {"Accessing UI thread dispatching, scale conversion, focus/hover/pointer capture, theme, or debug metrics from widgets or hosts."},
        criticalRules = {
                "Minimal implementations must supply `dispatcher()`, `scaleProvider()`, and `events()`; other services default to safe no-ops.",
                "Mutate UI tree state on the thread reported by `dispatcher().isUiThread()`."
        },
        related = {"UiDispatcher", "UIScaleProvider", "FrameContext", "Widget"}
)
@WikiPage(
        title = "UIContext",
        slug = "ui-context",
        category = "<key:core.runtime.category>",
        summary = "<key:ui.context.summary>",
        order = 10)
@WikiSection(title = "<key:ui.context.section.overview.title>", markdown = "<key:ui.context.section.overview.body>", order = 10)
@WikiSection(title = "<key:ui.context.section.services.title>", markdown = "<key:ui.context.section.services.body>", order = 20)
@WikiExample(title = "<key:ui.context.example.basic.title>", code = "<key:ui.context.example.basic.code>", order = 10)
@WikiLink(label = "WidgetBase", target = "page:widget-base")
@WikiLink(label = "UIScaleProvider", target = "page:ui-scale-provider")
@WikiLink(label = "FocusManager", target = "page:focus-manager")
@WikiLink(label = "DebugOverlaySettings", target = "page:debug-overlay-settings")
public interface UIContext {
    /**
     * Returns the keyboard state for this UI context.
     *
     * <p>Widgets needing game-style controls or polling of held keys read this service inside
     * {@code tick(...)} via {@link KeyboardState#isDown(int)} and the edge methods
     * {@link KeyboardState#wasPressed(int)} / {@link KeyboardState#wasReleased(int)}.</p>
     *
     * @return keyboard state, or {@link KeyboardState#NONE} if the runtime does not support keyboard input
     */
    @AiDoc(section = "Input", sectionOrder = 20, order = 10,
            summary = "Returns the per-context keyboard state for polling held keys and frame edges.")
    default KeyboardState keyboard() {
        return KeyboardState.NONE;
    }

    /**
     * Returns the UI thread dispatcher.
     *
     * @return task execution queue for the UI runtime
     */
    @AiDoc(section = "Core Services", sectionOrder = 10, order = 10,
            summary = "Returns the UI thread dispatcher used to schedule or defer UI mutations.")
    UiDispatcher dispatcher();

    /**
     * Returns the scale provider converting between logical UI pixels and backend pixels.
     *
     * @return active scale provider
     */
    @AiDoc(section = "Core Services", sectionOrder = 10, order = 20,
            summary = "Returns the active scale provider mapping logical UI coordinates to backend pixels.")
    UIScaleProvider scaleProvider();

    /**
     * Returns the global event emitter for this UI context.
     *
     * @return emitter for runtime and editor events
     */
    @AiDoc(section = "Core Services", sectionOrder = 10, order = 30,
            summary = "Returns the global event emitter for this UI context.")
    EventEmitter events();

    /**
     * Returns the routed event dispatcher.
     *
     * @return routed dispatcher, or {@link RoutedEventDispatcher#DIRECT} for direct delivery
     */
    @AiDoc(section = "Input", sectionOrder = 20, order = 20,
            summary = "Returns the routed event dispatcher for bubbling/tunneling widget events.")
    default RoutedEventDispatcher routedEvents() {
        return RoutedEventDispatcher.DIRECT;
    }

    /**
     * Returns the hit testing service.
     *
     * @return hit tester, or {@link HitTester#NONE} if the runtime does not support hit testing
     */
    @AiDoc(section = "Input", sectionOrder = 20, order = 30,
            summary = "Returns the hit testing service for resolving widgets at root coordinates.")
    default HitTester hitTester() {
        return HitTester.NONE;
    }

    /**
     * Returns the keyboard focus manager.
     *
     * @return focus manager, or {@link FocusManager#NONE}
     */
    @AiDoc(section = "Input", sectionOrder = 20, order = 40,
            summary = "Returns the keyboard focus manager.")
    default FocusManager focusManager() {
        return FocusManager.NONE;
    }

    /**
     * Returns the hover state manager.
     *
     * @return hover manager, or {@link HoverManager#NONE}
     */
    @AiDoc(section = "Input", sectionOrder = 20, order = 50,
            summary = "Returns the pointer hover state manager.")
    default HoverManager hoverManager() {
        return HoverManager.NONE;
    }

    /**
     * Returns the widget currently capturing the given pointer.
     *
     * <p>Pointer capture is used for drag, resize, and slider interactions: after press, move events
     * continue routing to the capturing widget even when the cursor leaves its bounds.</p>
     *
     * <p>{@code DefaultUIContext} also captures implicitly: when a pressed widget does not capture the pointer
     * itself, the pointer stays with it until the same button is released, so a drag that starts on a widget always
     * ends on it. An explicit {@link #capturePointer} replaces the implicit capture.</p>
     *
     * @param pointerId pointer or mouse identifier
     * @return capturing widget, or {@code null}
     */
    @AiDoc(section = "Pointer Capture", sectionOrder = 30, order = 10,
            summary = "Returns the widget that currently holds capture for the given pointer ID, or null.")
    default Widget capturedPointer(int pointerId) {
        return null;
    }

    /**
     * Captures a pointer for the specified widget.
     *
     * @param pointerId pointer or mouse identifier
     * @param widget    widget that should receive subsequent events for this pointer
     */
    @AiDoc(section = "Pointer Capture", sectionOrder = 30, order = 20,
            summary = "Assigns pointer capture to the specified widget.")
    default void capturePointer(int pointerId, Widget widget) {
    }

    /**
     * Releases pointer capture if it is still held by the specified widget.
     *
     * @param pointerId pointer or mouse identifier
     * @param widget    widget releasing capture
     */
    @AiDoc(section = "Pointer Capture", sectionOrder = 30, order = 30,
            summary = "Releases pointer capture only if it is still owned by the given widget.")
    default void releasePointer(int pointerId, Widget widget) {
    }

    /**
     * Forcibly clears pointer capture.
     *
     * @param pointerId pointer or mouse identifier
     */
    @AiDoc(section = "Pointer Capture", sectionOrder = 30, order = 40,
            summary = "Unconditionally clears capture for the given pointer ID.")
    default void clearPointerCapture(int pointerId) {
    }

    /**
     * @return the screen's native mouse capture controller, or null if unavailable
     */
    @AiDoc(section = "Pointer Capture", sectionOrder = 30, order = 50,
            summary = "Returns the screen's native relative mouse capture controller, or null if unsupported.")
    default MouseCapture mouseCapture() {
        return null;
    }

    /**
     * Returns the clipboard service.
     *
     * @return runtime clipboard, or {@link ClipboardService#EMPTY}
     */
    @AiDoc(section = "Core Services", sectionOrder = 10, order = 40,
            summary = "Returns the clipboard service for copy/paste operations.")
    default ClipboardService clipboard() {
        return ClipboardService.EMPTY;
    }

    /**
     * Returns the active UI theme.
     *
     * @return theme, or {@link Theme#EMPTY} if the style system is not attached
     */
    @AiDoc(section = "Styling", sectionOrder = 40, order = 10,
            summary = "Returns the active UI theme.")
    default Theme theme() {
        return Theme.EMPTY;
    }

    /**
     * Returns the version of the style/theme data.
     *
     * <p>Widgets can cache resolved styles and compare versions to avoid resolving styles every frame.
     * Changing the {@link Theme} should increment this version.</p>
     *
     * @return monotonic version of the style state
     */
    @AiDoc(section = "Styling", sectionOrder = 40, order = 20,
            summary = "Returns a monotonic version number for style caching and invalidation.")
    default long styleVersion() {
        return theme().version();
    }

    /**
     * Invalidates layout and visual state across an entire subtree after style changes.
     *
     * @param root subtree root that should re-read style/theme data
     */
    @AiDoc(section = "Styling", sectionOrder = 40, order = 30,
            summary = "Invalidates layout and visuals in a widget subtree after a theme change.")
    default void invalidateStyles(Widget root) {
        if (root == null) return;
        root.invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        for (Widget child : root.children()) {
            invalidateStyles(child);
        }
    }

    /**
     * Returns the UI pipeline profiler.
     *
     * @return profiler, or {@link UiProfiler#NOOP}
     */
    @AiDoc(section = "Debug & Profiling", sectionOrder = 50, order = 10,
            summary = "Returns the frame profiler sink.")
    default UiProfiler profiler() {
        return UiProfiler.NOOP;
    }

    /**
     * Returns the debug counters for the current UI runtime.
     *
     * @return counters, or {@link UiDebugCounters#NOOP}
     */
    @AiDoc(section = "Debug & Profiling", sectionOrder = 50, order = 20,
            summary = "Returns the per-frame debug metrics sink.")
    default UiDebugCounters debugCounters() {
        return UiDebugCounters.NOOP;
    }

    /**
     * Returns the debug overlay settings.
     *
     * @return mutable or snapshot debug overlay settings
     */
    default DebugOverlaySettings debugOverlaySettings() {
        return new DebugOverlaySettings();
    }

    /**
     * Returns backend-specific debug flags.
     *
     * @return bitmask of debug flags; {@code 0} when debug mode is disabled
     */
    default int debugFlags() {
        return 0;
    }
}
