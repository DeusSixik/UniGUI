package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.display.CanvasWidget;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Нажатие закрепляет мышь за виджетом до отпускания, даже если виджет сам её не захватывал. */
class ImplicitPointerCaptureTest {
    private final DefaultUIContext context = new DefaultUIContext();
    private final HBox root = new HBox();
    private final CanvasWidget left = new CanvasWidget();
    private final CanvasWidget right = new CanvasWidget();
    private final List<String> events = new ArrayList<>();
    private InputHandle input;

    @BeforeEach
    void setUp() {
        for (CanvasWidget widget : List.of(left, right)) {
            String name = widget == left ? "left" : "right";
            widget.layout(style -> style.size(100.0f, 100.0f));
            widget.on(PointerPressedEvent.TYPE, event -> events.add(name + " press " + event.button()));
            widget.on(PointerMovedEvent.TYPE, event -> events.add(name + " move"));
            widget.on(PointerReleasedEvent.TYPE, event -> events.add(name + " release " + event.button()));
            root.addChild(widget);
        }
        root.applyQueuedMutations();
        root.setUiContextInternal(context);
        root.measure(new LayoutContext(200.0f, 100.0f));
        root.arrange(new MutableRect(0.0f, 0.0f, 200.0f, 100.0f));
        input = new InputHandle(root, context);
    }

    @Test
    void aDragEndsWhereItStarted() {
        input.pointerPressed(50.0f, 50.0f, 0, PointerButton.PRIMARY);
        assertSame(left, context.capturedPointer(0));
        assertTrue(context.implicitPointerCapture(0));
        events.clear();
        input.pointerMoved(150.0f, 50.0f, 0);
        input.pointerReleased(150.0f, 50.0f, 0, PointerButton.PRIMARY);
        assertEquals(List.of("left move", "left move", "left release PRIMARY"), events);
        assertNull(context.capturedPointer(0));

        events.clear();
        input.pointerMoved(150.0f, 50.0f, 0);
        assertEquals(List.of("right move"), events, "after the release the pointer is free");
    }

    @Test
    void aLostReleaseIsSentLater() {
        input.pointerPressed(50.0f, 50.0f, 0, PointerButton.PRIMARY);
        input.pointerMoved(150.0f, 50.0f, 0);
        assertTrue(input.anyButtonHeld());
        events.clear();
        assertFalse(input.releaseHeldButtons(button -> true), "the button is still down");
        assertEquals(List.of(), events);
        input.releaseHeldButtons(button -> false);
        assertEquals(List.of("left move", "left release PRIMARY"), events, "the window lost focus");
        assertFalse(input.anyButtonHeld());
        assertNull(context.capturedPointer(0));
    }

    @Test
    void closingTheScreenEndsTheDrag() {
        input.pointerPressed(50.0f, 50.0f, 0, PointerButton.SECONDARY);
        events.clear();
        input.clear();
        assertTrue(events.contains("left release SECONDARY"), events.toString());
        assertFalse(input.anyButtonHeld());
    }

    @Test
    void everyButtonHoldsItsOwnPress() {
        input.pointerPressed(50.0f, 50.0f, 0, PointerButton.SECONDARY);
        input.pointerReleased(150.0f, 50.0f, 0, PointerButton.MIDDLE);
        assertSame(left, context.capturedPointer(0), "another button does not end the drag");
        input.pointerReleased(150.0f, 50.0f, 0, PointerButton.SECONDARY);
        assertNull(context.capturedPointer(0));
    }

    @Test
    void anExplicitCaptureWins() {
        left.on(PointerPressedEvent.TYPE, event -> context.capturePointer(0, right));
        input.pointerPressed(50.0f, 50.0f, 0, PointerButton.PRIMARY);
        assertSame(right, context.capturedPointer(0));
        assertFalse(context.implicitPointerCapture(0));
    }

    @Test
    void aWidgetRemovedByItsPressLetsGo() {
        left.on(PointerPressedEvent.TYPE, event -> root.removeChild(left));
        input.pointerPressed(50.0f, 50.0f, 0, PointerButton.PRIMARY);
        root.applyQueuedMutations();
        assertNull(context.capturedPointer(0));
    }
}
