package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.*;
import dev.sixik.unigui.api.debug.*;
import dev.sixik.unigui.api.event.EventEmitter;
import dev.sixik.unigui.api.event.RoutedEventDispatcher;
import dev.sixik.unigui.api.input.*;
import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.Box;

/** Подменяет тему только внутри кадра Canvas. Ввод, фокус и захват указателя остаются общими с редактором. */
final class PreviewFrame extends Box implements PointerInputRoot {
    private StylePack pack;
    private UIContext host;

    void showPack(StylePack next) {
        if (pack == next) return;
        pack = next;
        setUiContextInternal(host);
        invalidate(InvalidationFlags.ALL);
    }

    @Override
    public void setUiContextInternal(UIContext context) {
        host = context;
        super.setUiContextInternal(context == null || pack == null ? context : new PreviewContext(context, pack));
    }

    private record PreviewContext(UIContext host, StylePack theme) implements UIContext {
        @Override public KeyboardState keyboard() { return host.keyboard(); }
        @Override public UiDispatcher dispatcher() { return host.dispatcher(); }
        @Override public UIScaleProvider scaleProvider() { return host.scaleProvider(); }
        @Override public EventEmitter events() { return host.events(); }
        @Override public RoutedEventDispatcher routedEvents() { return host.routedEvents(); }
        @Override public HitTester hitTester() { return host.hitTester(); }
        @Override public FocusManager focusManager() { return host.focusManager(); }
        @Override public HoverManager hoverManager() { return host.hoverManager(); }
        @Override public Widget capturedPointer(int pointerId) { return host.capturedPointer(pointerId); }
        @Override public void capturePointer(int pointerId, Widget widget) { host.capturePointer(pointerId, widget); }
        @Override public void releasePointer(int pointerId, Widget widget) { host.releasePointer(pointerId, widget); }
        @Override public void clearPointerCapture(int pointerId) { host.clearPointerCapture(pointerId); }
        @Override public MouseCapture mouseCapture() { return host.mouseCapture(); }
        @Override public ClipboardService clipboard() { return host.clipboard(); }
        @Override public UiProfiler profiler() { return host.profiler(); }
        @Override public UiDebugCounters debugCounters() { return host.debugCounters(); }
        @Override public DebugOverlaySettings debugOverlaySettings() { return host.debugOverlaySettings(); }
        @Override public int debugFlags() { return host.debugFlags(); }
    }
}
