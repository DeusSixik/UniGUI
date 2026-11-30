package dev.sixik.unigui.demo.ui.terrain;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;
import dev.sixik.unigui.api.editor.CommandManager;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.scene.AmbientLight;
import dev.sixik.unigui.api.scene.DirectionalLight;
import dev.sixik.unigui.api.scene.Material;
import dev.sixik.unigui.api.scene.SceneNode;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.editorkit.EditorInspector;
import dev.sixik.unigui.editorkit.EditorLayout;
import dev.sixik.unigui.editorkit.EditorSelection;
import dev.sixik.unigui.editorkit.EditorShell;
import dev.sixik.unigui.editorkit.EditorTheme;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.graph.NodeGraph;
import dev.sixik.unigui.widgets.graph.NodeGraphItem;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.rendering.Scene3D;

import java.util.List;
import java.util.Objects;

/** An Editor Kit demo that turns a typed node graph into a live procedural terrain preview. */
@WikiPage(title = "Terrain Editor Demo", slug = "terrain-editor-demo", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.terrain-editor.summary>", order = 100)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.terrain-editor.overview>", order = 10)
@WikiLink(label = "EditorShell", target = "page:editor-shell")
@WikiLink(label = "EditorInspector", target = "page:editor-inspector")
@WikiLink(label = "NodeGraph", target = "page:node-graph")
@AiDoc(summary = "A portable example of an Editor Kit shell hosting a NodeGraph, Inspector and generated Scene3D mesh.",
        useWhen = {"Building a graph-driven preview tool on top of Editor Kit."},
        criticalRules = {"The preview reads the chain connected to Terrain Output and coalesces changes until its next tick.",
                "NodeGraph owns the editable values and structural history. Inspector inputs use the same port values."},
        related = {"EditorShell", "EditorInspector", "NodeGraph", "Scene3D"})
public final class TerrainEditorScreen {
    /** Prevents construction of this screen factory. */
    private TerrainEditorScreen() {}

    /** Opens a fresh terrain editor using the installed screen backend. */
    public static void open() {
        createScreen().openGui();
    }

    /**
     * Assembles the editor with a connected example and independent workspace state.
     *
     * @return screen ready to mount or open
     */
    public static UniScreen createScreen() {
        NodeGraph graph = TerrainGraph.create();
        graph.backgroundColor().setArgb(0xFF292929);
        graph.gridColor().setArgb(0xFF303030);
        graph.majorGridColor().setArgb(0xFF3D3D3D);
        graph.selectedItemBorderColor().setArgb(0xFF3B78D8);
        Preview preview = new Preview(graph);
        VBox inspector = inspector(graph);
        CommandManager commands = new CommandManager();
        commands.register("undo", "Undo", graph::undo).enabledWhen(graph.history()::canUndo);
        commands.register("redo", "Redo", graph::redo).enabledWhen(graph.history()::canRedo);
        commands.bind("undo", KeyCodes.Z, KeyModifiers.CONTROL)
                .bind("redo", KeyCodes.Y, KeyModifiers.CONTROL)
                .bind("redo", KeyCodes.Z, KeyModifiers.CONTROL | KeyModifiers.SHIFT);
        commands.register("frame", "Frame Graph", graph::frameAll);
        commands.register("restore", "Restore Output", () -> graph.transact("Restore Output",
                () -> graph.addItem(TerrainGraph.output()))).enabledWhen(() -> graph.item(TerrainGraph.OUTPUT) == null);
        commands.register("camera", "Reset Camera", preview::resetCamera);
        Button close = EditorTheme.unity().toolbarButton("Close Demo");
        EditorShell shell = EditorShell.builder().title("Terrain Editor").commands(commands)
                .menu("Edit", "undo", "redo")
                .menu("Graph", "frame", "restore")
                .panel(new EditorShell.Panel("preview", "Terrain Preview", EditorWorkspace.Slot.CENTER, overlay -> preview))
                .panel(new EditorShell.Panel("graph", "Terrain Graph", EditorWorkspace.Slot.BOTTOM, overlay -> graph))
                .panel(new EditorShell.Panel("inspector", "Inspector", EditorWorkspace.Slot.RIGHT, overlay -> inspector))
                .layout("Default", () -> new EditorLayout().center("preview").bottom(0.44f, "graph")
                        .right(0.26f, "inspector").build())
                .menuBarTrailing(owner -> close)
                .toolbar(EditorShell.Toolbar.LEFT, owner -> commandButton(owner, "frame", "Frame Graph"))
                .toolbar(EditorShell.Toolbar.LEFT, owner -> commandButton(owner, "camera", "Reset Camera"))
                .build();
        UniScreen screen = new UniScreen("UniGUI Terrain Editor", shell.root(), new DefaultUIContext());
        close.onClick(event -> screen.closeGui());
        return screen;
    }

    /**
     * Builds parameter sections and adapts NodeGraph selection to the Inspector model.
     *
     * @param graph source of node selection and editable values
     * @return inspector panel containing the current node's settings
     */
    private static VBox inspector(NodeGraph graph) {
        EditorInspector<NodeGraphItem> noise = EditorInspector.<NodeGraphItem>builder()
                .section("Noise", section -> {
                    property(section, "seed", "Seed", -1000000, 1000000, 1);
                    property(section, "frequency", "Frequency", 0.025, 0.3, 0.005);
                    property(section, "amplitude", "Amplitude", 0, 12, 0.25);
                })
                .build();
        EditorInspector<NodeGraphItem> scale = EditorInspector.<NodeGraphItem>builder()
                .section("Height Scale", section -> property(section, "multiplier", "Multiplier", 0, 3, 0.05))
                .build();

        VBox panel = new VBox();
        panel.layout(style -> style.widthPercent(100).padding(10));
        Label hint = new Label("Select a Noise or Height Scale node.");
        hint.wrap(true);
        panel.addChild(noise.content());
        panel.addChild(scale.content());
        panel.addChild(hint);

        EditorSelection<NodeGraphItem> selection = new EditorSelection<>();
        selection.subscribe(state -> {
            NodeGraphItem active = state.active();
            boolean showNoise = active != null && TerrainGraph.NOISE.equals(active.typeId());
            boolean showScale = active != null && TerrainGraph.SCALE.equals(active.typeId());
            EditorSelection.State<NodeGraphItem> empty = new EditorSelection.State<>(List.of(), null);
            noise.setTargets(showNoise ? state : empty);
            scale.setTargets(showScale ? state : empty);
            noise.content().visibility(showNoise ? Visibility.VISIBLE : Visibility.COLLAPSED);
            scale.content().visibility(showScale ? Visibility.VISIBLE : Visibility.COLLAPSED);
            hint.visibility(showNoise || showScale ? Visibility.COLLAPSED : Visibility.VISIBLE);
            hint.text(active != null && active.id().equals(TerrainGraph.OUTPUT)
                    ? "The preview samples the height field connected to this input."
                    : "Select a Noise or Height Scale node.");
        });
        Runnable readSelection = () -> {
            List<NodeGraphItem> selected = graph.selectedItemIds().stream().map(graph::item)
                    .filter(Objects::nonNull).toList();
            selection.set(selected, null);
        };
        graph.onSelectionChanged(event -> readSelection.run());
        graph.onItemRemoved(event -> readSelection.run());
        graph.onValueChanged(event -> {
            noise.refresh();
            scale.refresh();
        });
        readSelection.run();
        return panel;
    }

    /**
     * Adds a numeric inspector field bound to the corresponding inline node editor.
     *
     * @param section destination section
     * @param id port parameter ID
     * @param label field caption
     * @param min minimum input value
     * @param max maximum input value
     * @param step keyboard and drag step in parameter units
     */
    private static void property(EditorInspector.SectionBuilder<NodeGraphItem> section, String id,
                                 String label, double min, double max, double step) {
        section.number(label, node -> TerrainGraph.number(node, id), (node, value) -> node.value(id, value), field -> {
            field.range(min, max).step(step);
            field.layout(style -> style.widthPercent(57));
        });
    }

    /**
     * Creates a toolbar button that invokes a registered editor command.
     *
     * @param shell owner of the theme and command registry
     * @param id registered command ID
     * @param caption button label
     * @return toolbar button
     */
    private static Button commandButton(EditorShell shell, String id, String caption) {
        Button button = shell.theme().toolbarButton(caption);
        button.onClick(event -> shell.commands().execute(id));
        return button;
    }

    /** Owns the cached terrain mesh and swaps it when the output field changes. */
    private static final class Preview extends LinearBox {
        /** Source graph whose changes invalidate the generated terrain. */
        private final NodeGraph graph;
        /** Interactive orbit view of the retained terrain node. */
        private final Scene3D viewport = new Scene3D().highlightObjects(false).highlightBlocks(false);
        /** One node that receives replacement meshes across generator edits. */
        private final SceneNode terrain = new SceneNode().setMaterial(new Material(0xFFFFFFFF, null,
                Material.Shading.LIT, Material.AlphaMode.OPAQUE, 0, Material.Culling.BACK));
        /** Feedback explaining whether a generator reaches the output. */
        private final Label status = new Label("");
        /** Last settings that produced the displayed mesh. */
        private TerrainMesh.HeightField displayed;
        /** Whether the next tick needs to read the graph. */
        private boolean dirty = true;

        /**
         * Creates the preview and subscribes to graph changes.
         *
         * @param graph graph to evaluate on the UI thread
         */
        Preview(NodeGraph graph) {
            super(Orientation.VERTICAL);
            this.graph = graph;
            viewport.clearColor().set(0.065f, 0.105f, 0.145f, 1);
            viewport.camera().setPerspective((float) Math.toRadians(42), 0.1f, 160);
            viewport.layout(style -> style.widthPercent(100).flexGrow(1).flexShrink(1));
            viewport.scene().addRoot(terrain);
            viewport.scene().setAmbientLight(new AmbientLight(0xDAEBFF, 0.52f));
            viewport.scene().setDirectionalLight(new DirectionalLight(-1, -2, -0.6f, 0xFFF1CD, 0.8f));
            status.layout(style -> style.padding(8, 4));
            addChild(status);
            addChild(viewport);
            resetCamera();
            graph.onValueChanged(event -> dirty = true);
            graph.onConnectionCreated(event -> dirty = true);
            graph.onConnectionRemoved(event -> dirty = true);
            graph.onItemAdded(event -> dirty = true);
            graph.onItemRemoved(event -> dirty = true);
            refreshTerrain();
        }

        /** Restores the initial orbit around the center of the terrain. */
        private void resetCamera() {
            viewport.orbit().setOrbit(new MutableVec3(), 81, 0.62, 0.65);
        }

        /** Rebuilds once after a batch of graph changes and reuses unchanged output. */
        private void refreshTerrain() {
            if (!dirty) return;
            dirty = false;
            TerrainMesh.HeightField field = TerrainGraph.read(graph);
            if (!field.equals(displayed)) {
                terrain.setMesh(TerrainMesh.build(field));
                displayed = field;
            }
            if (graph.item(TerrainGraph.OUTPUT) == null) {
                status.text("Use Graph → Restore Output to add the preview input.");
            } else if (field == TerrainMesh.HeightField.FLAT) {
                status.text("Connect a height source to Terrain Output.");
            } else {
                status.text(TerrainMesh.SIDE + " × " + TerrainMesh.SIDE + " cells · Seed " + field.seed());
            }
        }

        /** {@inheritDoc} */
        @Override
        public void tick(FrameContext frame) {
            refreshTerrain();
            super.tick(frame);
        }
    }
}
