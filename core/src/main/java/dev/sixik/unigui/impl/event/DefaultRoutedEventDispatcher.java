package dev.sixik.unigui.impl.event;

import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.PointerInputRoot;
import dev.sixik.unigui.api.math.TransformGeometry;
import dev.sixik.unigui.api.widget.Widget;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collections;
import java.util.List;

public final class DefaultRoutedEventDispatcher implements RoutedEventDispatcher {
    public static final DefaultRoutedEventDispatcher INSTANCE = new DefaultRoutedEventDispatcher();

    private DefaultRoutedEventDispatcher() {
    }

    private static void dispatchBranch(RoutableWidgetEvent source, WidgetEvent original, List<Widget> route, int start) {
        int index = start;
        while (index < route.size() - 1) {
            Widget parent = route.get(index++);
            dispatchTo(source, original, parent, EventPhase.CAPTURE);
            if (original.isCancelled()) return;
            if (parent instanceof PointerInputRoot && (source instanceof PointerEvent || source instanceof ScrollEvent)) {
                // Снаружи рамки, в том числе при всплытии, остаются координаты окна.
                dispatchBranch(inFrame(source, parent), original, route, index);
                bubble(source, original, route, start, index);
                return;
            }
        }
        dispatchTo(source, original, original.target(), EventPhase.TARGET);
        bubble(source, original, route, start, index);
    }

    private static void bubble(RoutableWidgetEvent source, WidgetEvent original, List<Widget> route, int start, int end) {
        for (int i = end - 1; i >= start && !original.isCancelled(); i--) {
            dispatchTo(source, original, route.get(i), EventPhase.BUBBLE);
        }
    }

    private static RoutableWidgetEvent inFrame(RoutableWidgetEvent event, Widget frame) {
        if (event instanceof ScrollEvent scroll) {
            var at = TransformGeometry.inverseTransformPoint(scroll.rootX(), scroll.rootY(), frame.layoutBounds(), frame.transform());
            return new ScrollEvent(scroll.target(), at.x(), at.y(), scroll.localX(), scroll.localY(),
                    scroll.deltaX(), scroll.deltaY(), scroll.modifiers());
        }
        var pointer = (PointerEvent) event;
        var at = TransformGeometry.inverseTransformPoint(pointer.rootX(), pointer.rootY(), frame.layoutBounds(), frame.transform());
        var target = pointer.target();
        float x = pointer.localX(), y = pointer.localY();
        int id = pointer.pointerId();
        if (pointer instanceof PointerPressedEvent) return new PointerPressedEvent(target, at.x(), at.y(), x, y, id, pointer.button());
        if (pointer instanceof PointerReleasedEvent) return new PointerReleasedEvent(target, at.x(), at.y(), x, y, id, pointer.button());
        if (pointer instanceof PointerMovedEvent) return new PointerMovedEvent(target, at.x(), at.y(), x, y, id);
        if (pointer instanceof PointerEnteredEvent) return new PointerEnteredEvent(target, at.x(), at.y(), x, y, id);
        if (pointer instanceof PointerExitedEvent) return new PointerExitedEvent(target, at.x(), at.y(), x, y, id);
        return event;
    }

    private static void dispatchTo(RoutableWidgetEvent source, WidgetEvent rootEvent, Widget currentTarget, EventPhase phase) {
        if (rootEvent.isCancelled()) {
            return;
        }

        WidgetEvent routed = source.routeTo(currentTarget, phase);
        if (rootEvent.isCancelled()) {
            routed.cancel();
        }

        currentTarget.handle(routed);
        if (routed.isCancelled()) {
            rootEvent.cancel();
        }
    }

    private static List<Widget> routeToRoot(Widget target) {
        List<Widget> route = new ObjectArrayList<>();
        Widget current = target;
        while (current != null) {
            route.add(current);
            current = current.parent();
        }
        Collections.reverse(route);
        return route;
    }

    @Override
    public boolean dispatch(WidgetEvent event) {
        if (event == null || event.target() == null) {
            return false;
        }

        if (!(event instanceof RoutableWidgetEvent routable)) {
            event.target().handle(event);
            return event.isCancelled();
        }

        List<Widget> route = routeToRoot(event.target());
        if (route.isEmpty()) {
            return false;
        }

        dispatchBranch(routable, event, route, 0);
        return event.isCancelled();
    }
}
