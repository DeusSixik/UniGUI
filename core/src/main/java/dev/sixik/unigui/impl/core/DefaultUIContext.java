package dev.sixik.unigui.impl.core;

import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.core.UIScaleProvider;
import dev.sixik.unigui.api.core.UiDispatcher;
import dev.sixik.unigui.api.debug.DebugFlags;
import dev.sixik.unigui.api.debug.DebugOverlaySettings;
import dev.sixik.unigui.api.debug.UiDebugCounters;
import dev.sixik.unigui.api.debug.UiProfiler;
import dev.sixik.unigui.api.event.EventEmitter;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.event.RoutedEventDispatcher;
import dev.sixik.unigui.api.event.WidgetEvent;
import dev.sixik.unigui.api.input.*;
import dev.sixik.unigui.api.style.Theme;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.debug.FrameDebugCounters;
import dev.sixik.unigui.impl.debug.FrameProfiler;
import dev.sixik.unigui.impl.debug.TracyProfiler;
import dev.sixik.unigui.impl.event.DefaultRoutedEventDispatcher;
import dev.sixik.unigui.impl.event.FastEventEmitter;
import dev.sixik.unigui.impl.input.DefaultFocusManager;
import dev.sixik.unigui.impl.input.DefaultHoverManager;
import dev.sixik.unigui.impl.input.SystemClipboardService;
import dev.sixik.unigui.impl.input.TransformHitTester;
import dev.sixik.unigui.impl.style.DefaultTheme;

import java.util.HashMap;
import java.util.Map;

public final class DefaultUIContext implements UIContext {
    private final UiDispatcher dispatcher;
    private final EventEmitter events;
    private final RoutedEventDispatcher routedEvents;
    private final HitTester hitTester;
    private final FocusManager focusManager;
    private final HoverManager hoverManager;
    private final KeyboardState keyboard = new KeyboardState();
    private final ClipboardService clipboard;
    private final UiProfiler profiler;
    private final UiDebugCounters debugCounters;
    private final DebugOverlaySettings debugOverlaySettings = new DebugOverlaySettings();
    private final Map<Integer, Widget> pointerCaptures = new HashMap<>();
    /**
     * Неявные захваты: виджет получил нажатие и сам мышь не захватил. Он держит её до отпускания той же кнопки, чтобы
     * перетаскивание, начатое на нём, закончилось на нём же, даже если курсор ушёл на другой виджет.
     */
    private final Map<Integer, ImplicitCapture> implicitCaptures = new HashMap<>();
    private final RoutedEventDispatcher pointerRouting = this::routeWithImplicitCapture;
    private UIScaleProvider scaleProvider;
    private Theme theme;
    private long styleVersion;
    /**
     * Optional Tracy adapter for this debug session.
     */
    private TracyProfiler tracyProfiler;
    /**
     * Relative mouse controller installed by the owning screen, if available.
     */
    private MouseCapture mouseCapture;
    private int debugFlags;

    public DefaultUIContext() {
        this(new QueuedUiDispatcher(), UIScaleProvider.IDENTITY, new FastEventEmitter(), DefaultRoutedEventDispatcher.INSTANCE, new TransformHitTester());
    }

    public DefaultUIContext(ClipboardService clipboard) {
        this(new QueuedUiDispatcher(), UIScaleProvider.IDENTITY, new FastEventEmitter(),
                DefaultRoutedEventDispatcher.INSTANCE, new TransformHitTester(),
                new DefaultFocusManager(), clipboard, DefaultTheme.INSTANCE, new FrameProfiler(), new FrameDebugCounters());
    }

    public DefaultUIContext(UiDispatcher dispatcher, UIScaleProvider scaleProvider, EventEmitter events) {
        this(dispatcher, scaleProvider, events, DefaultRoutedEventDispatcher.INSTANCE, new TransformHitTester());
    }

    public DefaultUIContext(UiDispatcher dispatcher, UIScaleProvider scaleProvider, EventEmitter events, HitTester hitTester) {
        this(dispatcher, scaleProvider, events, DefaultRoutedEventDispatcher.INSTANCE, hitTester);
    }

    public DefaultUIContext(UiDispatcher dispatcher, UIScaleProvider scaleProvider, EventEmitter events, RoutedEventDispatcher routedEvents, HitTester hitTester) {
        this(dispatcher, scaleProvider, events, routedEvents, hitTester, new DefaultFocusManager(), new SystemClipboardService(), DefaultTheme.INSTANCE, new FrameProfiler(), new FrameDebugCounters());
    }

    public DefaultUIContext(UiDispatcher dispatcher, UIScaleProvider scaleProvider, EventEmitter events,
                            RoutedEventDispatcher routedEvents, HitTester hitTester, FocusManager focusManager,
                            ClipboardService clipboard, UiProfiler profiler, UiDebugCounters debugCounters) {
        this(dispatcher, scaleProvider, events, routedEvents, hitTester, focusManager, clipboard, DefaultTheme.INSTANCE, profiler, debugCounters);
    }

    public DefaultUIContext(UiDispatcher dispatcher, UIScaleProvider scaleProvider, EventEmitter events,
                            RoutedEventDispatcher routedEvents, HitTester hitTester, FocusManager focusManager,
                            ClipboardService clipboard, Theme theme, UiProfiler profiler, UiDebugCounters debugCounters) {
        this.dispatcher = dispatcher;
        this.scaleProvider = scaleProvider == null ? UIScaleProvider.IDENTITY : scaleProvider;
        this.events = events;
        this.routedEvents = routedEvents == null ? RoutedEventDispatcher.DIRECT : routedEvents;
        this.hitTester = hitTester == null ? HitTester.NONE : hitTester;
        this.focusManager = focusManager == null ? FocusManager.NONE : focusManager;
        this.hoverManager = new DefaultHoverManager();
        this.clipboard = clipboard == null ? ClipboardService.EMPTY : clipboard;
        this.theme = theme == null ? Theme.EMPTY : theme;
        this.profiler = profiler == null ? UiProfiler.NOOP : profiler;
        this.debugCounters = debugCounters == null ? UiDebugCounters.NOOP : debugCounters;
    }

    @Override
    public KeyboardState keyboard() {
        return keyboard;
    }

    @Override
    public UiDispatcher dispatcher() {
        return dispatcher;
    }

    @Override
    public UIScaleProvider scaleProvider() {
        return scaleProvider;
    }

    public DefaultUIContext scaleProvider(UIScaleProvider scaleProvider) {
        this.scaleProvider = scaleProvider == null ? UIScaleProvider.IDENTITY : scaleProvider;
        return this;
    }

    @Override
    public EventEmitter events() {
        return events;
    }

    @Override
    public RoutedEventDispatcher routedEvents() {
        return pointerRouting;
    }

    @Override
    public HitTester hitTester() {
        return hitTester;
    }

    @Override
    public FocusManager focusManager() {
        return focusManager;
    }

    @Override
    public HoverManager hoverManager() {
        return hoverManager;
    }

    @Override
    public Widget capturedPointer(int pointerId) {
        Widget captured = pointerCaptures.get(pointerId);
        ImplicitCapture implicit = implicitCaptures.get(pointerId);
        // Нажатие могло убрать сам виджет (закрыть окно, пересобрать список): за ним мышь больше не держится.
        if (captured != null && implicit != null && implicit.widget() == captured && captured.uiContext() != this) {
            pointerCaptures.remove(pointerId);
            implicitCaptures.remove(pointerId);
            return null;
        }
        return captured;
    }

    /** @return держит ли мышь виджет только потому, что на нём нажали (сам он захват не просил) */
    public boolean implicitPointerCapture(int pointerId) {
        ImplicitCapture implicit = implicitCaptures.get(pointerId);
        return implicit != null && pointerCaptures.get(pointerId) == implicit.widget();
    }

    /**
     * Нажатие без захвата закрепляет мышь за виджетом под курсором; отпускание той же кнопки снимает такой захват.
     * Явный захват ({@link #capturePointer}) важнее и неявный не трогается.
     */
    private boolean routeWithImplicitCapture(WidgetEvent event) {
        boolean consumed = routedEvents.dispatch(event);
        if (event instanceof PointerPressedEvent pressed && pressed.target() != null) {
            int pointerId = pressed.pointerId();
            // Нажатие включило захват мыши камерой: отпускание придёт ему, а не виджету.
            boolean nativeCapture = mouseCapture() != null && mouseCapture().active();
            if (!nativeCapture && capturedPointer(pointerId) == null && pressed.target().uiContext() == this) {
                pointerCaptures.put(pointerId, pressed.target());
                implicitCaptures.put(pointerId, new ImplicitCapture(pressed.target(), pressed.button()));
            }
        } else if (event instanceof PointerReleasedEvent released) {
            int pointerId = released.pointerId();
            ImplicitCapture implicit = implicitCaptures.get(pointerId);
            if (implicit != null && implicit.button() == released.button()) {
                implicitCaptures.remove(pointerId);
                if (pointerCaptures.get(pointerId) == implicit.widget()) pointerCaptures.remove(pointerId);
            }
        }
        return consumed;
    }

    private record ImplicitCapture(Widget widget, PointerButton button) {
    }

    @Override
    public void capturePointer(int pointerId, Widget widget) {
        implicitCaptures.remove(pointerId);
        if (widget == null) {
            pointerCaptures.remove(pointerId);
        } else {
            pointerCaptures.put(pointerId, widget);
        }
    }

    @Override
    public void releasePointer(int pointerId, Widget widget) {
        if (widget == null || pointerCaptures.get(pointerId) == widget) {
            pointerCaptures.remove(pointerId);
            implicitCaptures.remove(pointerId);
        }
    }

    @Override
    public void clearPointerCapture(int pointerId) {
        pointerCaptures.remove(pointerId);
        implicitCaptures.remove(pointerId);
    }

    @Override
    public ClipboardService clipboard() {
        return clipboard;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MouseCapture mouseCapture() {
        return mouseCapture;
    }

    /**
     * Installs the screen cursor controller and releases the previous controller if it was active.
     *
     * @param capture screen controller, or null to detach it
     */
    public void mouseCapture(MouseCapture capture) {
        if (mouseCapture == capture) return;
        if (mouseCapture != null) mouseCapture.cancel();
        mouseCapture = capture;
    }

    @Override
    public Theme theme() {
        return theme;
    }

    @Override
    public long styleVersion() {
        return styleVersion + theme.version();
    }

    public DefaultUIContext theme(Theme theme) {
        Theme normalized = theme == null ? Theme.EMPTY : theme;
        if (this.theme == normalized) return this;
        this.theme = normalized;
        styleVersion++;
        return this;
    }

    public DefaultUIContext theme(Theme theme, Widget root) {
        theme(theme);
        invalidateStyles(root);
        return this;
    }

    @Override
    public UiProfiler profiler() {
        if (DebugFlags.has(debugFlags, DebugFlags.TRACY_PROFILER)) {
            if (tracyProfiler == null) tracyProfiler = new TracyProfiler();
            return tracyProfiler;
        }
        return profiler;
    }

    @Override
    public UiDebugCounters debugCounters() {
        return debugCounters;
    }

    @Override
    public DebugOverlaySettings debugOverlaySettings() {
        return debugOverlaySettings;
    }

    @Override
    public int debugFlags() {
        return debugFlags;
    }

    public DefaultUIContext debugFlags(int debugFlags) {
        this.debugFlags = debugFlags;
        if (!DebugFlags.has(debugFlags, DebugFlags.TRACY_PROFILER)) tracyProfiler = null;
        return this;
    }

    public DefaultUIContext enableDebugFlags(int flags) {
        return debugFlags(debugFlags | flags);
    }

    public DefaultUIContext disableDebugFlags(int flags) {
        return debugFlags(debugFlags & ~flags);
    }
}
