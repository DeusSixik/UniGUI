package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.shader.ShaderGraphEdits;
import dev.sixik.unigui.xaml.shader.ShaderTargets;
import dev.sixik.unigui.xaml.shader.UiBackgroundTarget;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Редактор графа шейдера: своя вкладка, полотно, настройки, предпросмотр и журнал. */
final class ShaderGraphEditorTest {
    private static final String PATH = "shaders/glow.shadergraph";

    private Project project;
    private DocumentEditor shell;
    private ContentBrowser files;

    @BeforeEach
    void setUp() {
        project = Project.create(new PackManifest("ui", "1", "UI", ""));
        project.createScreen("main");
        project.createShaderGraphIn("shaders/", "glow", ShaderTargets.find(UiBackgroundTarget.ID).orElseThrow());
        shell = UiEditor.project(project, null, null);
        files = (ContentBrowser) shell.panel(UiEditor.CONTENT).orElseThrow();
        EditorPanes.pane(shell, UiEditor.CONTENT).content();
        files.open(PATH);
    }

    private <T> T panel(String id, Class<T> type) {
        applyAll(EditorPanes.pane(shell, id).content());
        return type.cast(shell.panel(id).orElseThrow());
    }

    private ShaderGraphPanel graph() {
        return panel(UiEditor.SHADER_GRAPH, ShaderGraphPanel.class);
    }

    private EditorSession session() {
        return project.session(PATH);
    }

    private static void applyAll(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) applyAll(child);
    }

    private Widget find(String pane, String id) {
        Widget found = find(EditorPanes.pane(shell, pane).content(), id);
        assertNotNull(found, "no widget " + id);
        return found;
    }

    private static Widget find(Widget widget, String id) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    @Test
    void aShaderGraphOpensInItsOwnMode() {
        DocumentModes modes = shell.context().service(DocumentModes.class).orElseThrow();
        assertEquals(DocumentModes.Mode.SHADER, modes.current());
        assertEquals(java.util.List.of(DocumentModes.Mode.SHADER, DocumentModes.Mode.XAML),
                DocumentModes.available(UiEditor.sessionOf(shell.context())));
        assertEquals(UiEditor.SHADER_LAYOUT, shell.shell().currentLayout());
        assertNotNull(graph().view().item("Output"));
        // Палитра: встроенные значения цели, но без второго выхода.
        assertTrue(graph().paletteEntries().stream().anyMatch(entry -> entry.type().equals("Input.Time")));
        assertTrue(graph().paletteEntries().stream().noneMatch(entry -> entry.type().equals("Output")));
    }

    @Test
    void onlyAnimatedShaderPreviewsRequestAnotherFrame() {
        ShaderGraphPanel graph = graph();
        Widget root = EditorPanes.pane(shell, UiEditor.SHADER_PREVIEW).content();
        Widget canvas = find(UiEditor.SHADER_PREVIEW, "shader.preview.view");
        var frame = new FrameContext(1, 0.016f, 0, FramePhase.ANIMATION);
        canvas.clearInvalidation(InvalidationFlags.ALL);
        root.tick(frame);
        assertEquals(InvalidationFlags.NONE, canvas.invalidationFlags());

        String time = graph.spawn("Input.Time", 0, 0).orElseThrow();
        assertTrue(graph.connect(time + ".value", "Output.Color"));
        canvas.clearInvalidation(InvalidationFlags.ALL);
        root.tick(frame);
        assertTrue(InvalidationFlags.has(canvas.invalidationFlags(), InvalidationFlags.VISUAL));
    }

    @Test
    void nodesAndWiresBecomeTheShaderInThePreview() {
        ShaderGraphPanel graph = graph();
        ShaderPreviewPanel preview = panel(UiEditor.SHADER_PREVIEW, ShaderPreviewPanel.class);
        assertTrue(preview.statusText().startsWith("Compiled"), preview.statusText());

        String uv = graph.spawn("Input.UV", 0, 0).orElseThrow();
        String length = graph.spawn("Vector.Length", 120, 0).orElseThrow();
        assertTrue(graph.connect(uv + ".value", length + ".in"));
        assertFalse(graph.connect(uv + ".value", "Output.Color"), "vec2 cannot go into vec3");
        assertTrue(graph.problemText().contains("cannot go into"), graph.problemText());
        assertTrue(graph.connect(length + ".out", "Output.Color"));
        assertNotNull(graph.view().connection("w0"));
        assertTrue(preview.codeText().contains("length(uv)"), preview.codeText());
        assertNotNull(preview.shader());

        assertTrue(session().undo());
        assertFalse(preview.codeText().contains("length(uv)"));
        assertEquals(1, ShaderGraphEdits.read(session().document().root()).wires().size());
    }

    @Test
    void aNodeFromANewerVersionWaitsForTheVersionToBeRaised() {
        ShaderGraphPanel graph = graph();
        ComboBox version = (ComboBox) find(UiEditor.SHADER_SETTINGS, "shader.version");
        version.selectedIndex(version.items().indexOf("120"));
        assertEquals("120", session().document().root().attributeText("Version", ""));
        assertTrue(graph.paletteEntries().stream().anyMatch(entry -> entry.type().equals("Math.Truncate") && !entry.available()));
        assertTrue(graph.spawn("Math.Truncate", 0, 0).isEmpty());
        assertTrue(graph.problemText().contains("GLSL 130"), graph.problemText());

        ShaderPreviewPanel preview = panel(UiEditor.SHADER_PREVIEW, ShaderPreviewPanel.class);
        assertTrue(preview.codeText().startsWith("#version 120"), preview.codeText());
        assertTrue(preview.codeText().contains("vertex shader"));
    }

    @Test
    void parametersAppearInThePaletteAndErrorsInTheLog() {
        ShaderGraphPanel graph = graph();
        ((dev.sixik.unigui.widgets.interaction.Button) find(UiEditor.SHADER_SETTINGS, "shader.parameter.add")).click();
        assertEquals("Value", ShaderGraphEdits.parameters(session().document().root()).get(0).name());
        TextField name = (TextField) find(UiEditor.SHADER_SETTINGS, "shader.parameter.Value.name");
        name.text("Speed");
        assertEquals("Speed", ShaderGraphEdits.parameters(session().document().root()).get(0).name());
        assertTrue(graph.paletteEntries().stream().anyMatch(entry -> entry.type().equals("Parameter.Speed")));

        String sample = graph.spawn("Texture.Sample", 0, 0).orElseThrow();
        assertTrue(graph.connect(sample + ".rgb", "Output.Color"));
        ComponentView view = shell.context().service(DocumentModes.class).orElseThrow().componentView();
        assertTrue(view.log().lines().stream().anyMatch(line -> line.kind() == OutputLog.Kind.ERROR
                && line.node().equals(sample) && line.text().contains("needs a wire into 'texture'")), view.log().lines().toString());
        assertTrue(graph.view().item(sample).issueLevel() > 0);
        ShaderPreviewPanel preview = panel(UiEditor.SHADER_PREVIEW, ShaderPreviewPanel.class);
        assertTrue(preview.statusText().contains("needs a wire"), preview.statusText());
    }

    @Test
    void copyAndPasteKeepWiresInside() {
        ShaderGraphPanel graph = graph();
        String a = graph.spawn("Constant.Float", 0, 0).orElseThrow();
        String b = graph.spawn("Math.OneMinus", 120, 0).orElseThrow();
        assertTrue(graph.connect(a + ".value", b + ".in"));
        graph.view().selectItem(graph.view().item(a), false);
        graph.view().selectItem(graph.view().item(b), true);
        String text = graph.selectionText();
        graph.paste(text, 0, 200);
        var nodes = ShaderGraphEdits.read(session().document().root()).nodes();
        assertEquals(5, nodes.size());
        assertEquals(2, ShaderGraphEdits.read(session().document().root()).wires().size());
        assertEquals(2, graph.view().selectedItemIds().size());
    }

    @Test
    void aCommentWrapsTheNodesAsTheyAreDrawn() {
        ShaderGraphPanel graph = graph();
        String a = graph.spawn("Constant.Float", 0, 0).orElseThrow();
        String b = graph.spawn("Math.OneMinus", 300, 120).orElseThrow();
        var view = graph.view();
        for (int i = 0; i < 3; i++) {
            applyAll(view);
            view.measure(new dev.sixik.unigui.api.layout.LayoutContext(1200.0f, 800.0f));
            view.arrange(new dev.sixik.unigui.api.math.MutableRect(0.0f, 0.0f, 1200.0f, 800.0f));
        }
        view.selectItem(view.item(a), false);
        view.selectItem(view.item(b), true);
        // Комментарий пересобирает граф: размеры нод запоминаются до него.
        java.util.Map<String, float[]> drawn = new java.util.HashMap<>();
        for (String id : List.of(a, b)) {
            var node = view.item(id);
            assertTrue(node.arrangedWidth() > 0.0f, "the node is laid out");
            drawn.put(id, new float[]{node.x(), node.y(), node.arrangedWidth(), node.arrangedHeight()});
        }
        graph.addComment();
        var comments = dev.sixik.unigui.xaml.shader.ShaderGraphEdits.read(session().document().root()).comments();
        assertEquals(1, comments.size());
        var comment = comments.get(0);
        for (String id : List.of(a, b)) {
            float[] box = drawn.get(id);
            assertTrue(comment.x() < box[0] && comment.y() < box[1], id + " starts inside " + comment);
            assertTrue(comment.x() + comment.width() > box[0] + box[2]
                    && comment.y() + comment.height() > box[1] + box[3], id + " ends inside " + comment);
        }
        float[] last = drawn.get(b);
        assertTrue(comment.x() + comment.width() - (last[0] + last[2]) <= 20.0f,
                "the comment hugs the nodes instead of guessing their size: " + comment);
        assertEquals(1, view.selectedRegions().size(), "the new comment is selected for its title");
    }

    @Test
    void newShaderGraphFromTheContentBrowser() {
        files.createShaderGraph(ShaderTargets.find(UiBackgroundTarget.ID).orElseThrow());
        assertTrue(project.has("shaders/Shader1.shadergraph"));
        assertEquals("Shader1.shadergraph", shell.context().document().orElseThrow().title());
        assertTrue(files.newMenu().stream().anyMatch(entry -> "Shader Graph".equals(entry.title())));
        // Граф — ещё и шейдер, который можно бросить на виджет.
        assertEquals("Shader1.shadergraph", Assets.ofFile("shaders/Shader1.shadergraph").orElseThrow().id());
    }

    private static dev.sixik.unigui.widgets.graph.NodePalette openPalette(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (widget instanceof dev.sixik.unigui.widgets.graph.NodePalette palette && palette.opened()) return palette;
        for (Widget child : widget.children()) {
            var found = openPalette(child);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean pick(dev.sixik.unigui.widgets.graph.NodePalette palette, String title) {
        var entries = palette.model().entries();
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i) instanceof dev.sixik.unigui.widgets.graph.NodePaletteModel.NodeEntry node
                    && node.type().title().equals(title)) {
                palette.model().select(i);
                return palette.pickSelected();
            }
        }
        return false;
    }

    @Test
    void aWireDroppedOnEmptySpaceOffersTheNodesThatTakeIt() {
        ShaderGraphPanel graph = graph();
        String uv = graph.spawn("Input.UV", 0, 0).orElseThrow();
        var view = graph.view();
        assertTrue(view.openNodePaletteFromPort(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef(uv, "value"), 300, 200));
        Widget top = shell.context().require(dev.sixik.unigui.widgets.feedback.OverlayLayer.class);
        var palette = openPalette(top);
        assertNotNull(palette);
        java.util.List<String> offered = palette.model().results().stream().map(type -> type.title()).toList();
        assertTrue(offered.containsAll(java.util.List.of("Break Vector2", "Length", "Split")), offered.toString());
        assertFalse(offered.contains("Break Vector3"), offered.toString());
        assertFalse(offered.contains("Time"), offered.toString());

        assertTrue(pick(palette, "Break Vector2"));
        var wires = ShaderGraphEdits.read(session().document().root()).wires();
        assertTrue(wires.stream().anyMatch(wire -> wire.fromNode().equals(uv) && wire.toPort().equals("in")
                && wire.toNode().startsWith("Vector_Break2")), wires.toString());
        assertTrue(session().undo(), "one undo step removes the node with its wire");
        assertTrue(ShaderGraphEdits.read(session().document().root()).nodes().stream()
                .noneMatch(node -> node.type().equals("Vector.Break2")));

        // Из входа: ноды, чей выход подходит к vec3 цвета.
        assertTrue(view.openNodePaletteToPort(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef("Output", "Color"), 300, 200));
        offered = openPalette(top).model().results().stream().map(type -> type.title()).toList();
        assertTrue(offered.containsAll(java.util.List.of("Make Vector3", "Make Color")), offered.toString());
        assertFalse(offered.contains("Make Vector2"), offered.toString());
    }
}
