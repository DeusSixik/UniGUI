package dev.sixik.unigui.widgets.graph;

import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.graph.node.NodeBuilder;
import dev.sixik.unigui.widgets.graph.node.PortType;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.StylePart.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class NodeGraphPartsTest {
    private static final String XML = """
            <StylePack id="test">
              <Style target="NodeGraph" id="shop">
                <Part name="Grid">
                  <Setter property="background" value="#112233"/>
                  <Setter property="color" value="#334455"/>
                  <Setter property="majorColor" value="#556677"/>
                </Part>
                <Part name="Node">
                  <Setter property="background" value="#234567"/>
                  <Setter property="shadowColor" value="#654321"/>
                  <State name="SELECTED"><Setter property="borderColor" value="#1199FF"/></State>
                </Part>
                <Part name="Port">
                  <State name="HOVERED"><Setter property="color" value="#FF0066"/></State>
                </Part>
                <Part name="Wire">
                  <Setter property="width" value="4"/>
                  <State name="SELECTED+HOVERED"><Setter property="color" value="#FFAA22"/></State>
                </Part>
                <Part name="Selection">
                  <Setter property="fill" value="#227799"/>
                  <Setter property="borderColor" value="#CC2211"/>
                </Part>
              </Style>
            </StylePack>""";
    private final DrawList list = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(list);
    private final DefaultUIContext ui = new DefaultUIContext().theme(StylePack.from(
            StylePackXml.toXmlString(StylePack.from(XML))));

    private NodeGraph graph() {
        var graph = new NodeGraph();
        graph.setUiContextInternal(ui);
        graph.portTypes().register(PortType.data("vec3", 0xFFF5D547));
        graph.addItem(NodeBuilder.node("a").header("Source").output("out", "Out", "vec3").build());
        graph.addItem(NodeBuilder.node("b").at(400, 0).header("Target").input("in", "In", "vec3").build());
        graph.addConnection("wire", "a", "out", "b", "in");
        return graph;
    }

    private void paint(NodeGraph graph) {
        graph.measure(new LayoutContext(600, 220));
        graph.arrange(new MutableRect(0, 0, 600, 220));
        list.clear();
        graph.renderCached(context);
    }

    private List<DrawCommand> colored(String hex) {
        return list.commands().stream().filter(c -> c.paint() != null && c.paint().color() != null)
                .filter(c -> c.paint().color().toHexString(false).equals(hex)).toList();
    }

    @Test
    void registryAndXamlAgreeOnTheGraphParts() {
        var type = Schema.builtIns().type("NodeGraph").orElseThrow();
        assertEquals(NODE_GRAPH, type.styleParts());
        assertEquals(NODE_GRAPH, List.copyOf(StyleKeyRegistry.builtIns().parts("NodeGraph")));
        for (var part : NODE_GRAPH) {
            for (var property : part.properties()) assertTrue(type.property(property.attribute()).orElseThrow().writable());
        }
        assertFalse(StylePackXml.parseEditor(XML.replace("SELECTED+HOVERED", "PRESSED")).valid());
        assertThrows(IllegalArgumentException.class, () -> graph().previewPart(GRAPH_PORT, 0, 0, SELECTED));
    }

    @Test
    void attributesRoundTripWithoutExportingRuntimeNodesAndResetToTheCurrentTheme() {
        var graph = (NodeGraph) Xaml.load("""
                <NodeGraph canvasColor="#ABCDEF" gridColor="#004455" wireWidth="3" nodeBackground="#847711"/>""");
        graph.addItem(NodeBuilder.node("runtime").header("Runtime").build());
        for (var copy : List.of((NodeGraph) Xaml.load(Xaml.save(graph)), (NodeGraph) Xaml.load(Xaml.saveBaml(graph)))) {
            assertTrue(copy.items().isEmpty());
            assertEquals(3f, copy.partValue(GRAPH_EDGE_WIDTH));
            copy.setUiContextInternal(ui);
            paint(copy);
            assertFalse(colored("#ABCDEF").isEmpty());
            assertFalse(colored("#004455").isEmpty());
            assertFalse(colored("#556677").isEmpty());
            copy.partValue(GRAPH_GRID_BACKGROUND, null);
            paint(copy);
            assertFalse(colored("#112233").isEmpty());
        }
    }

    @Test
    void sampleAndSelectionExistOnlyDuringPreview() {
        var graph = new NodeGraph();
        graph.setUiContextInternal(ui);
        String before = Xaml.save(graph);
        graph.previewPart(GRAPH_NODE, 1, 0, SELECTED.and(HOVERED));
        paint(graph);
        assertEquals(2, colored("#234567").size());
        assertEquals(1, colored("#1199FF").size());
        assertEquals(2, colored("#654321").size());
        assertTrue(graph.items().isEmpty());
        assertTrue(graph.connections().isEmpty());
        assertFalse(graph.history().canUndo());
        assertNull(graph.hitConnection(200, 55));
        assertEquals(before, Xaml.save(graph));
        graph.previewPart(GRAPH_SELECTION, 0, 0, NORMAL);
        paint(graph);
        assertTrue(colored("#234567").isEmpty());
        assertFalse(colored("#227799").isEmpty());
        graph.clearPartPreview();
        paint(graph);
        assertTrue(colored("#227799").isEmpty());
        graph.previewPart(GRAPH_PORT, 0, 0, HOVERED);
        graph.addItem(NodeBuilder.node("real").header("New").build());
        assertFalse(graph.previewingPart());
    }

    @Test
    void typedPortsAndWireKeepIndependentStatesAndHitTests() {
        var graph = graph();
        paint(graph);
        float y = graph.item("a").port("out").anchorY();
        var wire = graph.connections().get(0);
        assertSame(wire, graph.hitConnection(260, y));
        assertNull(graph.hitConnection(260, y + 10));
        assertTrue(colored("#F5D547").stream().anyMatch(c -> c.paint().strokeWidth() == 4));
        graph.previewPart(GRAPH_PORT, 1, 0, HOVERED);
        paint(graph);
        assertFalse(colored("#FF0066").isEmpty());
        assertFalse(colored("#F5D547").isEmpty());
        assertEquals(NORMAL, graph.partState(GRAPH_PORT, 0, 0));
        graph.previewPart(GRAPH_WIRE, 0, 0, SELECTED.and(HOVERED));
        graph.partValue(GRAPH_EDGE_WIDTH, 12f);
        paint(graph);
        assertTrue(colored("#FF0066").isEmpty());
        assertTrue(colored("#FFAA22").stream().anyMatch(c -> c.paint().strokeWidth() == 12));
        assertFalse(wire.selected());
        assertSame(wire, graph.hitConnection(260, y));
        assertNull(graph.hitConnection(260, y + 10));
        graph.clearPartPreview();
        graph.selectConnection("wire");
        graph.handle(new PointerMovedEvent(graph, 260, y, 260, y, 0));
        paint(graph);
        assertFalse(colored("#FFAA22").isEmpty());
        graph.previewPart(GRAPH_PORT, 1, 0, HOVERED);
        graph.item("b").removePort("in");
        assertFalse(graph.previewingPart());
        assertEquals(0, graph.partColumns(GRAPH_PORT, 1));
        assertTrue(graph.connections().isEmpty());
    }

    @Test
    void clippedNodesSkipPaintingButCrossingWiresRemainVisible() {
        var graph = graph();
        graph.item("a").position(-400, 0);
        graph.item("b").position(800, 0);
        graph.partValue(GRAPH_EDGE_COLOR, new MutableColor().setHex("#887733"));
        paint(graph);
        assertTrue(colored("#234567").isEmpty());
        assertFalse(colored("#887733").isEmpty());
        graph.viewport(-4000, 0, 1);
        paint(graph);
        assertTrue(colored("#887733").isEmpty());
        graph.viewport(0, 0, 1);
        graph.item("a").position(0, 0);
        paint(graph);
        assertEquals(1, colored("#234567").size());
        ui.theme(StylePack.from(XML.replace("#234567", "#998877")));
        paint(graph);
        assertEquals(1, colored("#998877").size());
    }

    @Test
    void disabledOverridesHoverAndPreviewIndicesSurviveChangesInStackingOrder() {
        var graph = graph();
        graph.selectItem("a");
        graph.previewPart(GRAPH_NODE, 1, 0, HOVERED);
        assertEquals(SELECTED, graph.partState(GRAPH_NODE, 0, 0));
        assertEquals(HOVERED, graph.partState(GRAPH_NODE, 1, 0));
        assertTrue(graph.item("a").selected());
        assertFalse(graph.item("b").selected());
        graph.clearPartPreview();
        graph.enabled(false);
        assertEquals(DISABLED.and(SELECTED), graph.partState(GRAPH_NODE, 0, 0));
        assertEquals(DISABLED, graph.partState(GRAPH_PORT, 1, 0));
        assertEquals(DISABLED, graph.partState(GRAPH_WIRE, 0, 0));
        graph.previewPart(GRAPH_PORT, 1, 0, HOVERED);
        paint(graph);
        assertFalse(colored("#FF0066").isEmpty());
        graph.clearPartPreview();
        paint(graph);
        assertTrue(colored("#FF0066").isEmpty());
        graph.enabled(true);
        graph.previewPart(GRAPH_WIRE, 0, 0, SELECTED);
        graph.removeItem("a");
        assertFalse(graph.previewingPart());
    }

    @Test
    void actualSelectionAlsoStylesLegacyNodesAndTheLasso() {
        var graph = graph().selectionMode(NodeGraphSelectionMode.MULTIPLE);
        graph.addItem(new NodeGraphItem("legacy", new Label("test"), 50, 90));
        graph.selectItem("legacy");
        paint(graph);
        assertEquals(1, colored("#1199FF").size());
        graph.handle(new PointerPressedEvent(graph, 570, 190, 570, 190, 1, PointerButton.PRIMARY));
        graph.handle(new PointerMovedEvent(graph, 400, 120, 400, 120, 1));
        paint(graph);
        assertFalse(colored("#227799").isEmpty());
        assertFalse(colored("#CC2211").isEmpty());
    }
}
