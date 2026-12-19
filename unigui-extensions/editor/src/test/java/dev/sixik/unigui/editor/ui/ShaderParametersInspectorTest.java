package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.shader.ShaderGraphEdits;
import dev.sixik.unigui.xaml.shader.ShaderParameter;
import dev.sixik.unigui.xaml.shader.ShaderTargets;
import dev.sixik.unigui.xaml.shader.UiBackgroundTarget;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Параметры шейдера из графа в группе фона виджета. */
final class ShaderParametersInspectorTest {
    private static final String MAIN = "screens/main.xaml";
    private static final String GRAPH = "shaders/glow.shadergraph";

    private Project project;
    private DocumentEditor editor;
    private EditorSession session;

    @BeforeEach
    void setUp() {
        project = Project.create(new PackManifest("ui", "1", "UI", ""));
        project.createScreen("main");
        project.createShaderGraphIn("shaders/", "glow", ShaderTargets.find(UiBackgroundTarget.ID).orElseThrow());
        EditorSession graph = project.session(GRAPH);
        for (ShaderParameter parameter : new ShaderParameter[]{
                new ShaderParameter("Speed", "float", "1", "How fast the glow moves."),
                new ShaderParameter("Tint", "color", "#FF8800", ""),
                new ShaderParameter("Offset", "vec2", "0, 0", ""),
                new ShaderParameter("Noise", "texture", "", "")}) {
            assertTrue(graph.apply(ShaderGraphEdits.addParameter(graph.document().root(), parameter)));
        }
        project.session(MAIN).replaceText("<VBox><Box id=\"card\" backgroundShader=\"glow\" Shader.Old=\"3\"/></VBox>");
        editor = UiEditor.project(project, null, null);
        EditorPanes.pane(editor, UiEditor.CONTENT).content();
        ((ContentBrowser) editor.panel(UiEditor.CONTENT).orElseThrow()).open(MAIN);
        session = project.session(MAIN);
        session.select(card());
    }

    private UiNode card() {
        // После привязки экран становится компонентом: виджет ищется по имени.
        return byId(session.document().root());
    }

    private static UiNode byId(UiNode node) {
        if (node.attributeText("id", "").equals("card")) return node;
        for (UiNode child : node.children()) {
            UiNode found = byId(child);
            if (found != null) return found;
        }
        return null;
    }

    private InspectorPanel inspector() {
        EditorPanes.pane(editor, UiEditor.INSPECTOR).content();
        return (InspectorPanel) editor.panel(UiEditor.INSPECTOR).orElseThrow();
    }

    private Widget row(String id) {
        inspector();
        return find(EditorPanes.pane(editor, UiEditor.INSPECTOR).content(), id);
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
    void everyParameterGetsTheFieldOfItsType() {
        assertNotNull(row("inspector.number.Shader.Speed"));
        assertNotNull(row("inspector.color.Shader.Tint"));
        assertNotNull(row("inspector.text.Shader.Offset"));
        assertNotNull(row("inspector.resource.Shader.Noise"), "a texture parameter takes a picture");
        assertEquals("1", ((TextField) row("inspector.number.Shader.Speed")).placeholder(),
                "an empty field shows the value of the shader");
        assertTrue(inspector().problemOf("Shader.Old").contains("not a parameter"), inspector().problemOf("Shader.Old"));
    }

    @Test
    void typedValuesGoToTheWidgetAndAreChecked() {
        ((TextField) row("inspector.number.Shader.Speed")).text("2.5");
        assertEquals("2.5", card().attributeText("Shader.Speed", ""));
        assertTrue(card().property("Shader.Speed").orElseThrow().owner() != null, "written as Shader.Speed");

        ((TextField) row("inspector.text.Shader.Offset")).text("1");
        assertTrue(inspector().problemOf("Shader.Offset").contains("needs 2 numbers"), inspector().problemOf("Shader.Offset"));
        ((TextField) row("inspector.text.Shader.Offset")).text("1, 2");
        assertEquals("", inspector().problemOf("Shader.Offset"));

        assertTrue(session.undo(), "typing one field is one undo step");
        assertEquals("", card().attributeText("Shader.Offset", ""));
        assertEquals("2.5", card().attributeText("Shader.Speed", ""));
    }

    @Test
    void aNewParameterOfTheGraphShowsUpWithoutSaving() {
        assertNull(row("inspector.number.Shader.Glow"));
        EditorSession graph = project.session(GRAPH);
        graph.apply(ShaderGraphEdits.addParameter(graph.document().root(), new ShaderParameter("Glow", "float", "0", "")));
        session.select(session.document().root());
        session.select(card());
        assertNotNull(row("inspector.number.Shader.Glow"));
    }

    @Test
    void aParameterBecomesAValueOfTheContract() {
        assertNotNull(row("inspector.number.Shader.Speed"));
        assertTrue(inspector().promote("Shader.Speed", dev.sixik.unigui.xaml.component.Promotions.Kind.PARAM),
                "promote: " + session.text());
        String bound = dev.sixik.unigui.xaml.component.Promotions.binding(card(), "Shader.Speed").orElseThrow();
        assertTrue(card().property("Shader.Speed").orElseThrow().owner() != null);
        String text = session.text();
        assertTrue(text.contains("Type=\"float\"") && text.contains("Default=\"1\""),
                "the value takes its type and default from the graph: " + text);
        assertTrue(text.contains("Shader.Speed=\"{Param " + bound + "}\""), text);

        assertTrue(session.undo());
        assertTrue(dev.sixik.unigui.xaml.component.Promotions.binding(card(), "Shader.Speed").isEmpty(),
                "promoting is one undo step");
    }

    @Test
    void theWireOfAWidgetOffersItsShaderParameters() {
        project.createComponent("Card");
        EditorSession card = project.session("components/card.xaml");
        card.replaceText("""
                <Component xmlns:x="https://unigui.dev/xaml" x:Name="Card">
                    <Component.Graph>
                        <Node Id="start" Type="Event.Construct" X="0" Y="0"/>
                        <Node Id="ref" Type="Widget.Reference" Target="glowing" X="0" Y="120"/>
                    </Component.Graph>
                    <VBox><Box id="glowing" backgroundShader="glow"/><Box id="plain"/></VBox>
                </Component>
                """);
        ((ContentBrowser) editor.panel(UiEditor.CONTENT).orElseThrow()).open("components/card.xaml");
        EditorPanes.pane(editor, UiEditor.GRAPH).content();
        GraphPanel graph = (GraphPanel) editor.panel(UiEditor.GRAPH).orElseThrow();
        var from = new dev.sixik.unigui.widgets.graph.NodeGraphPortRef("ref", "value");
        var titles = graph.matches(from).stream().map(match -> match.entry().title()).toList();
        assertTrue(titles.containsAll(java.util.List.of("Set Shader Speed", "Set Shader Tint", "Set Shader Offset",
                "Set Shader Noise")), titles.toString());

        var speed = graph.matches(from).stream().filter(match -> match.entry().title().equals("Set Shader Speed"))
                .findFirst().orElseThrow();
        String id = graph.addFromWire(speed, from, 200, 120).orElseThrow();
        assertTrue(card.text().contains("Type=\"Widget.SetShaderParameter\"") && card.text().contains("Parameter=\"Speed\"")
                && card.text().contains("ShaderType=\"float\""), card.text());
        assertEquals("float", graph.view().port(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef(id, "value")).type());
        var offset = graph.matches(from).stream().filter(match -> match.entry().title().equals("Set Shader Offset"))
                .findFirst().orElseThrow();
        String vector = graph.addFromWire(offset, from, 200, 240).orElseThrow();
        assertEquals("string", graph.view().port(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef(vector, "value")).type(),
                "a vector is written as text: 1, 0.5");

        // У виджета без шейдера из графа таких нод нет.
        assertTrue(card.apply(dev.sixik.unigui.xaml.logic.GraphEdits.addNode(card.document().root(), "other",
                "Widget.Reference", java.util.Map.of("Target", "plain"), 0, 300)));
        assertTrue(graph.matches(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef("other", "value")).stream()
                .noneMatch(match -> match.entry().title().startsWith("Set Shader")));
    }
}
