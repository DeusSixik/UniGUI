package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.map.MapCanvas;
import dev.sixik.unigui.widgets.map.MapMarker;
import dev.sixik.unigui.xaml.format.Baml;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.XamlLoader;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.snapshot.Snapshotter;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static dev.sixik.unigui.api.style.StyleKeys.BACKGROUND_COLOR;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class MapMarkerContractTest {
    private final DefaultUIContext ui = new DefaultUIContext();
    private final MutableRect bounds = new MutableRect(0, 0, 160, 90);

    @Test
    void selectedAndHighlightedChangeCachedCommandsWithoutPointerEvents() {
        var marker = new MapMarker();
        marker.setUiContextInternal(ui);
        marker.arrange(bounds);
        marker.backgroundVisible(true);
        marker.style(s -> s.put(BACKGROUND_COLOR, MutableColor.rgba(0, 0, 0, 1))
                .put(BACKGROUND_COLOR, SELECTED, MutableColor.rgba(0.25f, 0, 0, 1))
                .put(BACKGROUND_COLOR, HOVERED, MutableColor.rgba(0.5f, 0, 0, 1))
                .put(BACKGROUND_COLOR, SELECTED.and(HOVERED), MutableColor.rgba(0.75f, 0, 0, 1)));
        var commands = new DrawList();
        var context = new DefaultRenderContext(commands);
        for (int bits : new int[]{0, 1, 3, 2, 0}) {
            marker.selected((bits & 1) != 0).highlighted((bits & 2) != 0);
            for (int pass = 0; pass < 2; pass++) {
                commands.clear();
                marker.renderCached(context);
                assertEquals(bits * 0.25f, commands.commands().get(0).paint().color().r());
                assertFalse(marker.hovered());
            }
        }
        ui.hoverManager().updateHover(marker, 1, 1, 1, 1, 0);
        marker.highlighted(true).highlighted(false);
        assertTrue(marker.activeState().contains(HOVERED));
        marker.selected(true).highlighted(true).enabled(false);
        assertEquals(DISABLED.and(SELECTED), marker.activeState());
    }

    @Test
    void priorityControlsBothPaintAndHitOrderIncludingTies() {
        var map = new MapCanvas();
        map.setUiContextInternal(ui);
        var order = new ArrayList<String>();
        var a = new Box().renderer((draw, widget) -> order.add("a"));
        var b = new Box().renderer((draw, widget) -> order.add("b"));
        a.renderCachingEnabled(false);
        b.renderCachingEnabled(false);
        var first = map.addMarkerWidget("a", 40, 40, a).screenSize(20, 20);
        map.addMarkerWidget("b", 40, 40, b).screenSize(20, 20);
        map.measure(new LayoutContext(160, 90));
        map.arrange(bounds);
        first.priority(3);
        map.render(new DefaultRenderContext(new DrawList()));
        assertEquals(List.of("b", "a"), order);
        assertSame(a, ui.hitTester().hitTest(map, 40, 40).orElseThrow().widget());
        a.layoutStyle().zIndex(0);
        assertEquals(0, first.priority());
        order.clear();
        map.render(new DefaultRenderContext(new DrawList()));
        assertEquals(List.of("a", "b"), order);
        assertSame(b, ui.hitTester().hitTest(map, 40, 40).orElseThrow().widget());
    }

    @Test
    void removingAnchorsDirectlyReleasesTheMarkerAndItsHandle() {
        var map = new MapCanvas();
        var marker = new MapMarker();
        var first = map.addMarker("a", 40, 40, marker);
        map.anchorLayer().remove(first.anchor());
        assertNull(marker.anchor());
        var next = map.addMarker("a", 20, 20, marker);
        assertSame(next, map.marker("a"));
        first.priority(5);
        assertEquals(0, next.priority());
        map.anchorLayer().clear();
        assertNull(marker.anchor());
        assertNull(map.marker("a"));
        map.addMarker("again", 20, 20, marker);
        map.dispose();
        assertNull(marker.parent());
        assertNull(marker.anchor());
    }

    @Test
    void replacingContentDetachesThePreviousChildAndRejectsCyclesAtomically() {
        var marker = new MapMarker("A");
        var old = marker.label();
        marker.setUiContextInternal(ui);
        var next = new Box();
        marker.content(next);
        assertSame(marker, next.parent());
        assertSame(ui, next.uiContext());
        assertNull(old.parent());
        assertNull(old.uiContext());
        assertNull(marker.label());
        assertThrows(IllegalArgumentException.class, () -> marker.content(marker));
        assertSame(next, marker.content());
        assertEquals(List.of(next), marker.children());
        marker.content(null);
        assertTrue(marker.children().isEmpty());
        assertNull(next.parent());
    }

    @Test
    void annotatedMarkerRoundTripsItsLabelAndStyleFlags() {
        var schema = Schema.builtIns().defineAnnotated(MapMarker.class);
        var loader = new XamlLoader(schema, LoadOptions.strict());
        var marker = new MapMarker("Camp").selected(true).highlighted(true);
        var saved = new Snapshotter(schema).snapshot(marker);
        assertTrue(saved.clean(), saved.diagnostics().toString());
        for (var copy : List.of(loader.load(XamlFormat.INSTANCE.write(saved.document())),
                loader.loadScreen(Baml.write(saved.document())).root())) {
            var restored = assertInstanceOf(MapMarker.class, copy);
            assertInstanceOf(Label.class, restored.content());
            assertEquals("Camp", restored.label().text());
            assertEquals(SELECTED.and(HOVERED), restored.activeState());
        }
    }
}
