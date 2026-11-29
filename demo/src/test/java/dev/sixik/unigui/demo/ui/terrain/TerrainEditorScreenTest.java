package dev.sixik.unigui.demo.ui.terrain;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.scene.Mesh3D;
import dev.sixik.unigui.api.scene.SceneNode;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.graph.NodeGraph;
import dev.sixik.unigui.widgets.interaction.NumberField;
import dev.sixik.unigui.widgets.rendering.Scene3D;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies the demo through its docked graph, inspector and terrain viewport. */
class TerrainEditorScreenTest {
    /** Float tolerance for smooth mesh normals and interpolated vertex positions. */
    private static final float EPSILON = 1.0e-5f;
    /** UI tick used to apply graph changes to the preview mesh. */
    private static final FrameContext FRAME = new FrameContext(1, 1 / 60f, 0, FramePhase.ANIMATION);

    /** Editing a selected node's property swaps the mesh but keeps the scene and camera alive. */
    @Test
    void inspectorEdit_updatesConnectedMeshOnNextTick() {
        var screen = TerrainEditorScreen.createScreen();
        Widget root = screen.root();
        ((WidgetBase) root).setUiContextInternal(screen.context());
        root.measure(new LayoutContext(1100, 700));
        root.arrange(new MutableRect(0, 0, 1100, 700));
        DockingRoot dock = find(root, DockingRoot.class).findFirst().orElseThrow();
        NodeGraph graph = (NodeGraph) dock.findPane("graph").content();
        assertTrue(graph.layoutBounds().width() > 0);
        Scene3D viewport = find(dock.findPane("preview").content(), Scene3D.class).findFirst().orElseThrow();
        assertTrue(viewport.layoutBounds().height() > 0);
        SceneNode terrain = viewport.scene().roots().get(0);
        Mesh3D start = terrain.mesh();
        assertTrue(start.bounds().maxY() > start.bounds().minY());
        var camera = viewport.camera();
        Widget inspector = dock.findPane("inspector").content();
        NumberField multiplier = find(inspector, NumberField.class).filter(NumberField::enabled)
                .findFirst().orElseThrow();
        assertEquals(1.25, multiplier.value(), EPSILON);

        multiplier.value(0);
        assertEquals(0, TerrainGraph.number(graph.item(TerrainGraph.SCALE), "multiplier"), EPSILON);
        assertSame(start, terrain.mesh());
        root.tick(FRAME);

        Mesh3D flat = terrain.mesh();
        assertNotSame(start, flat);
        assertEquals(0, flat.bounds().maxY(), EPSILON);
        assertEquals(0, flat.bounds().minY(), EPSILON);
        assertSame(terrain, viewport.scene().roots().get(0));
        assertSame(camera, viewport.camera());
        root.tick(FRAME);
        assertSame(flat, terrain.mesh());

        graph.item(TerrainGraph.SCALE).value("multiplier", 2.0);
        assertEquals(2, multiplier.value(), EPSILON);
        root.tick(FRAME);
        Mesh3D raised = terrain.mesh();
        assertTrue(raised.bounds().maxY() > start.bounds().maxY());

        graph.transact("Disconnect Output", () -> graph.removeConnection("scale-to-output"));
        root.tick(FRAME);
        assertEquals(0, terrain.mesh().bounds().maxY(), EPSILON);
        assertTrue(graph.undo());
        root.tick(FRAME);
        assertEquals(raised.bounds().maxY(), terrain.mesh().bounds().maxY(), EPSILON);
        assertTrue(graph.redo());
        root.tick(FRAME);
        assertEquals(0, terrain.mesh().bounds().maxY(), EPSILON);

        var noise = graph.item(TerrainGraph.NOISE);
        var bounds = graph.layoutBounds();
        float x = bounds.x() + noise.x() + 30, y = bounds.y() + noise.y() + 12;
        InputHandle input = new InputHandle(root, screen.context());
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
        assertEquals(List.of(TerrainGraph.NOISE), graph.selectedItemIds());
        assertFalse(multiplier.enabled());
        root.measure(new LayoutContext(1100, 700));
        root.arrange(new MutableRect(0, 0, 1100, 700));
        assertEquals(3, find(inspector, NumberField.class).filter(NumberField::enabled).count());
    }

    /** The output reads a rerouted height wire and graph validation rejects a feedback edge. */
    @Test
    void graphConnections_replaceInputsAndRejectCycles() {
        NodeGraph graph = TerrainGraph.create();
        var initial = TerrainGraph.read(graph);
        assertNotNull(graph.insertReroute("scale-to-output", 360, 100));
        assertEquals(initial, TerrainGraph.read(graph));

        var other = graph.spawn(TerrainGraph.SCALE, 240, 160);
        graph.addConnection("forward", TerrainGraph.SCALE, "out", other.id(), "in");
        assertThrows(IllegalArgumentException.class,
                () -> graph.addConnection("feedback", other.id(), "out", TerrainGraph.SCALE, "in"));
        assertEquals(initial, TerrainGraph.read(graph));

        graph.addConnection("direct", TerrainGraph.NOISE, "out", TerrainGraph.OUTPUT, "in");
        assertEquals(List.of(), TerrainGraph.read(graph).multipliers());
        graph.removeItem(TerrainGraph.OUTPUT);
        assertSame(TerrainMesh.HeightField.FLAT, TerrainGraph.read(graph));
    }

    /** Checks geometry, reproducibility and non-flat lighting normals at the demo grid size. */
    @Test
    void sample_seededMeshIsDeterministicAndFacesUp() {
        var field = new TerrainMesh.HeightField(-17, 0.085, 8, List.of(1.25));
        var other = new TerrainMesh.HeightField(-16, 0.085, 8, List.of(1.25));
        Mesh3D mesh = TerrainMesh.build(field);
        Mesh3D repeated = TerrainMesh.build(field);
        int stride = TerrainMesh.SIDE + 1;
        assertEquals(stride * stride, mesh.vertexCount());
        assertEquals(6 * TerrainMesh.SIDE * TerrainMesh.SIDE, mesh.indexCount());
        assertEquals(-20, mesh.position(0, 0), EPSILON);
        assertEquals(field.sample(-20, -20), mesh.position(0, 1), EPSILON);
        assertEquals(mesh.position(0, 1), repeated.position(0, 1), EPSILON);
        assertNotEquals(field.sample(-20, -20), other.sample(-20, -20), EPSILON);
        assertEquals(0, mesh.index(0));
        assertEquals(stride, mesh.index(1));
        assertEquals(1, mesh.index(2));
        float nx = mesh.normal(0, 0), ny = mesh.normal(0, 1), nz = mesh.normal(0, 2);
        assertTrue(ny > 0);
        assertEquals(1, nx * nx + ny * ny + nz * nz, EPSILON);
        assertEquals(0, TerrainMesh.HeightField.FLAT.sample(-20, -20), EPSILON);
    }

    /**
     * Searches a laid-out subtree for a component type.
     *
     * @param root subtree to visit
     * @param type widget type to match
     * @param <T> widget type
     * @return matches in tree order
     */
    private static <T extends Widget> Stream<T> find(Widget root, Class<T> type) {
        return Stream.concat(type.isInstance(root) ? Stream.of(type.cast(root)) : Stream.empty(),
                root.children().stream().flatMap(child -> find(child, type)));
    }
}
