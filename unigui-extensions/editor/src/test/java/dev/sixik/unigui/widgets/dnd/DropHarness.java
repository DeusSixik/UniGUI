package dev.sixik.unigui.widgets.dnd;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.Box;

/** Бросает данные на виджет так, как это делает перетаскивание в конце жеста: сразу зоне, которая их приняла. */
public final class DropHarness {
    private DropHarness() {
    }

    public static void drop(Widget zone, DragPayload payload) {
        Box source = new Box();
        zone.handle(new DragDropEvent(zone, new DragSession(DragController.attach(source), source, source, payload,
                DragGhost.text(), 0.0f, 0.0f)));
    }
}
