package dev.sixik.unigui.widgets.graph;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.event.ScrollEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.graph.node.NodeBuilder;
import dev.sixik.unigui.widgets.graph.node.NodeType;
import dev.sixik.unigui.widgets.graph.node.RerouteModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Схема {@link NodeGraphControls#UNREAL}: рамка, группы вместе с регионами, правая кнопка, провода с Alt и Ctrl, зум.
 *
 * <p>Сцена: источники {@code a}, {@code b} слева, приёмники {@code c}, {@code d} справа, провод {@code a -> c}, регион
 * {@code box} вокруг {@code b}.</p>
 */
final class NodeGraphUnrealControlsTest {
    private final long[] now = {1_000L};
    private final List<String> menus = new ArrayList<>();
    private NodeGraph graph;
    private OverlayLayer layer;
    private DefaultUIContext context;

    @BeforeEach
    void setUp() {
        graph = new NodeGraph() {
            @Override
            protected boolean openPortMenu(NodeGraphPortRef ref, float rootX, float rootY) {
                menus.add("pin " + ref.itemId());
                return true;
            }

            @Override
            public boolean openNodeMenu(float rootX, float rootY) {
                menus.add("node " + selectedItemIds());
                return true;
            }

            @Override
            public boolean openNodePalette(float rootX, float rootY) {
                menus.add("palette");
                return true;
            }
        };
        graph.controls(NodeGraphControls.UNREAL);
        graph.nodeTypes()
                .register(NodeType.of("src", "Source", "Test", id -> NodeBuilder.node(id).header("Source")
                        .output("out", "Out", "int").build()))
                .register(NodeType.of("sink", "Sink", "Test", id -> NodeBuilder.node(id).header("Sink")
                        .input("in", "In", "int").build()));
        graph.spawn("src", "a", 100.0f, 100.0f);
        graph.spawn("src", "b", 100.0f, 300.0f);
        graph.spawn("sink", "c", 500.0f, 100.0f);
        graph.spawn("sink", "d", 500.0f, 300.0f);
        graph.addConnection("wire", "a", "out", "c", "in");
        graph.addRegion("box", "Box", 80.0f, 250.0f, 260.0f, 140.0f);
        graph.clock(() -> now[0]);
        layer = new OverlayLayer();
        layer.content(graph);
        layer.applyQueuedMutations();
        context = new DefaultUIContext();
        graph.setUiContextInternal(context);
        layout();
    }

    private void layout() {
        layer.measure(new LayoutContext(900.0f, 700.0f));
        layer.arrange(new MutableRect(0.0f, 0.0f, 900.0f, 700.0f));
    }

    private void press(float x, float y, PointerButton button) {
        now[0] += 1_000L; // клики тестов не складываются в двойные
        graph.handle(new PointerPressedEvent(graph, x, y, x, y, 1, button));
    }

    private void move(float x, float y) {
        graph.handle(new PointerMovedEvent(graph, x, y, x, y, 1));
    }

    private void release(float x, float y, PointerButton button) {
        graph.handle(new PointerReleasedEvent(graph, x, y, x, y, 1, button));
    }

    private void drag(float x, float y, float toX, float toY) {
        press(x, y, PointerButton.PRIMARY);
        move((x + toX) * 0.5f, (y + toY) * 0.5f);
        move(toX, toY);
        release(toX, toY, PointerButton.PRIMARY);
    }

    private void click(float x, float y) {
        press(x, y, PointerButton.PRIMARY);
        release(x, y, PointerButton.PRIMARY);
    }

    private float[] pin(String item, String port) {
        NodeGraphItem node = graph.item(item);
        NodeGraphPort found = node.port(port);
        return new float[]{node.x() + found.anchorX(), node.y() + found.anchorY()};
    }

    private List<String> selected() {
        List<String> ids = new ArrayList<>(graph.selectedItemIds());
        for (NodeGraphRegion region : graph.selectedRegions()) ids.add(region.id());
        return ids.stream().sorted().toList();
    }

    private void held(int key, Runnable action) {
        context.keyboard().press(key);
        try {
            action.run();
        } finally {
            context.keyboard().release(key);
        }
    }

    @Test
    void theMarqueeSelectsNodesAndCommentsItTouches() {
        drag(50.0f, 50.0f, 200.0f, 160.0f);
        assertEquals(List.of("a"), selected());
        held(KeyCodes.LEFT_SHIFT, () -> drag(480.0f, 60.0f, 560.0f, 420.0f));
        assertEquals(List.of("a", "c", "d"), selected());
        held(KeyCodes.LEFT_CONTROL, () -> drag(480.0f, 60.0f, 560.0f, 160.0f));
        assertEquals(List.of("a", "d"), selected(), "Ctrl flips what the box touches");
        drag(50.0f, 220.0f, 200.0f, 330.0f);
        assertEquals(List.of("b", "box"), selected());
        click(700.0f, 600.0f);
        assertEquals(List.of(), selected());
    }

    @Test
    void theWholeSelectionMovesTogetherAndUndoesInOneStep() {
        graph.selectAllItems();
        assertEquals(List.of("a", "b", "box", "c", "d"), selected());
        drag(130.0f, 112.0f, 230.0f, 162.0f);
        assertEquals(200.0f, graph.item("a").x());
        assertEquals(600.0f, graph.item("d").x());
        assertEquals(180.0f, graph.region("box").x());
        assertEquals(5, selected().size(), "dragging keeps the group");
        graph.history().undo();
        assertEquals(100.0f, graph.item("a").x());
        assertEquals(500.0f, graph.item("d").x());
        assertEquals(80.0f, graph.region("box").x());

        click(130.0f, 112.0f);
        assertEquals(List.of("a"), selected(), "a click without a drag leaves one node");
    }

    @Test
    void draggingACommentCarriesTheOtherSelectedNodes() {
        graph.selectItem("a");
        graph.selectRegion(graph.region("box"), true);
        drag(200.0f, 260.0f, 240.0f, 260.0f);
        assertEquals(140.0f, graph.item("a").x());
        assertEquals(140.0f, graph.item("b").x(), "what lies inside moves too");
        assertEquals(120.0f, graph.region("box").x());
        assertEquals(500.0f, graph.item("c").x());
    }

    @Test
    void aCommentIsResizedByAnyEdge() {
        drag(80.0f, 340.0f, 40.0f, 340.0f);
        NodeGraphRegion box = graph.region("box");
        assertEquals(40.0f, box.x());
        assertEquals(300.0f, box.width());
        graph.history().undo();
        assertEquals(80.0f, box.x());
        assertEquals(260.0f, box.width());
    }

    @Test
    void theRightButtonPansAndOnlyAStillClickOpensAMenu() {
        press(700.0f, 500.0f, PointerButton.SECONDARY);
        move(740.0f, 520.0f);
        release(740.0f, 520.0f, PointerButton.SECONDARY);
        assertEquals(40.0f, graph.viewport().x());
        assertEquals(20.0f, graph.viewport().y());
        assertEquals(List.of(), menus);
        graph.viewport(0.0f, 0.0f, 1.0f);

        press(700.0f, 500.0f, PointerButton.SECONDARY);
        assertEquals(List.of(), menus, "the menu waits for the release");
        release(702.0f, 501.0f, PointerButton.SECONDARY);
        press(130.0f, 112.0f, PointerButton.SECONDARY);
        release(130.0f, 112.0f, PointerButton.SECONDARY);
        float[] pin = pin("a", "out");
        press(pin[0], pin[1], PointerButton.SECONDARY);
        release(pin[0], pin[1], PointerButton.SECONDARY);
        assertEquals(List.of("palette", "node [a]", "pin a"), menus);
    }

    @Test
    void altClickBreaksAndControlDragMovesWires() {
        float[] from = pin("c", "in");
        float[] to = pin("d", "in");
        held(KeyCodes.LEFT_CONTROL, () -> drag(from[0], from[1], to[0], to[1]));
        assertEquals(1, graph.connections().size());
        assertEquals("d", graph.connections().get(0).toItemId());
        graph.history().undo();
        assertEquals("c", graph.connections().get(0).toItemId(), "moving wires is one step");

        held(KeyCodes.LEFT_ALT, () -> click(from[0], from[1]));
        assertEquals(0, graph.connections().size());
        graph.history().undo();
        assertEquals(1, graph.connections().size());
    }

    @Test
    void aWireCanStartFromAnInput() {
        float[] from = pin("d", "in");
        float[] to = pin("b", "out");
        drag(from[0], from[1], to[0], to[1]);
        assertTrue(graph.hasConnection(new NodeGraphPortRef("b", "out"), new NodeGraphPortRef("d", "in")));
    }

    @Test
    void theWheelWalksThroughZoomStepsAndStopsAtActualSize() {
        graph.zoomRange(0.1f, 2.0f);
        assertEquals(0.875f, NodeGraph.nextZoomLevel(1.0f, false, false));
        assertEquals(1.0f, NodeGraph.nextZoomLevel(0.875f, true, false));
        assertEquals(1.0f, NodeGraph.nextZoomLevel(1.0f, true, false));
        assertEquals(1.25f, NodeGraph.nextZoomLevel(1.0f, true, true));
        assertEquals(2.0f, NodeGraph.nextZoomLevel(2.0f, true, true));
        assertEquals(0.1f, NodeGraph.nextZoomLevel(0.1f, false, false));
        assertEquals("Zoom 1:1", graph.zoomText());
        graph.handle(new ScrollEvent(graph, 300.0f, 300.0f, 300.0f, 300.0f, 0.0f, -1.0f));
        assertEquals(0.875f, graph.viewport().zoom(), 1.0e-4f);
        assertEquals("Zoom -1", graph.zoomText());
    }

    @Test
    void draggingNearTheEdgeScrollsTheCanvas() {
        press(130.0f, 112.0f, PointerButton.PRIMARY);
        move(895.0f, 112.0f);
        float before = graph.item("a").x();
        graph.tick(new FrameContext(1, 0.05f, 0, dev.sixik.unigui.api.core.FramePhase.ANIMATION));
        assertTrue(graph.viewport().x() < 0.0f, "the view follows");
        assertTrue(graph.item("a").x() > before, "the node stays under the cursor");
        release(895.0f, 112.0f, PointerButton.PRIMARY);
    }

    @Test
    void straighteningLinesUpTheWiredPins() {
        graph.item("c").position(500.0f, 160.0f);
        graph.selectItem("a");
        graph.selectItem(graph.item("c"), true);
        assertTrue(graph.straightenSelected());
        assertEquals(pin("a", "out")[1], pin("c", "in")[1], 1.0e-3f);
        assertFalse(graph.straightenSelected(), "nothing is left to move");
    }

    @Test
    void aKnotIsMovedByItsLeftHalfAndWiredFromItsRightHalf() {
        NodeGraphItem knot = RerouteModule.createKnot("k", false);
        knot.position(300.0f, 500.0f);
        graph.addItem(knot);
        layout();
        float[] in = pin("k", "in");
        drag(in[0] - 4.0f, in[1], in[0] + 36.0f, in[1]);
        assertEquals(340.0f, knot.x());
        float[] out = pin("k", "out");
        float[] to = pin("d", "in");
        drag(out[0] + 3.0f, out[1], to[0], to[1]);
        assertNotNull(graph.port(new NodeGraphPortRef("d", "in")));
        assertTrue(graph.hasConnection(new NodeGraphPortRef("k", "out"), new NodeGraphPortRef("d", "in")));
    }

    @Test
    void theClassicSchemeIsTheDefault() {
        NodeGraph plain = new NodeGraph();
        assertEquals(NodeGraphControls.CLASSIC, plain.controls());
        assertEquals(NodeGraphSelectionMode.SINGLE, plain.selectionMode());
        assertNull(plain.selectedRegion());
    }
}
