package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.impl.event.DefaultRoutedEventDispatcher;
import dev.sixik.unigui.widgets.containers.Box;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PointerInputRootTest {
    private static final class Frame extends Box implements PointerInputRoot {}

    @Test
    void nestedFramesMapEachPointOnceAndRestoreOuterCoordinatesWhileBubbling() {
        var outer = new Frame();
        var inner = new Frame();
        var target = new Box();
        outer.addChild(inner);
        inner.addChild(target);
        outer.applyQueuedMutations();
        inner.applyQueuedMutations();
        outer.arrange(new MutableRect(0, 0, 400, 400));
        outer.transform().scale().set(2, 2);
        inner.transform().position().set(20, 10);
        List<Float> seen = new ArrayList<>();
        for (var widget : List.of(outer, inner, target)) {
            widget.on(ScrollEvent.TYPE, event -> {
                assertSame(target, event.target());
                assertSame(widget, event.currentTarget());
                assertEquals(7, event.localX());
                assertEquals(8, event.localY());
                assertEquals(1, event.deltaX());
                assertEquals(-2, event.deltaY());
                assertEquals(KeyModifiers.SHIFT, event.modifiers());
                seen.add(event.rootX());
                seen.add(event.rootY());
            });
        }
        var scroll = new ScrollEvent(target, 120, 80, 7, 8, 1, -2, KeyModifiers.SHIFT);
        assertFalse(DefaultRoutedEventDispatcher.INSTANCE.dispatch(scroll));
        assertEquals(List.of(120f, 80f, 60f, 40f, 40f, 30f, 60f, 40f, 120f, 80f), seen);
    }

    @Test
    void cancellationInsideFrameStopsOuterBubbleAndReachesTheOriginalEvent() {
        var frame = new Frame();
        var target = new Box();
        frame.addChild(target);
        frame.applyQueuedMutations();
        frame.transform().position().set(25, 10);
        var phases = new ArrayList<EventPhase>();
        frame.on(PointerPressedEvent.TYPE, event -> phases.add(event.phase()));
        target.on(PointerPressedEvent.TYPE, event -> {
            phases.add(event.phase());
            assertEquals(5, event.rootX());
            assertEquals(6, event.rootY());
            assertEquals(3, event.pointerId());
            assertSame(PointerButton.SECONDARY, event.button());
            event.cancel();
        });
        var down = new PointerPressedEvent(target, 30, 16, 5, 6, 3, PointerButton.SECONDARY);
        assertTrue(DefaultRoutedEventDispatcher.INSTANCE.dispatch(down));
        assertTrue(down.isCancelled());
        assertEquals(List.of(EventPhase.CAPTURE, EventPhase.TARGET), phases);
    }
}
