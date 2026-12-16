package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.pack.PackShaders;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.shader.ShaderGraphCatalog;
import dev.sixik.unigui.xaml.shader.ShaderGraphCompiler;
import dev.sixik.unigui.xaml.shader.ShaderGraphEdits;
import dev.sixik.unigui.xaml.shader.ShaderParameter;
import dev.sixik.unigui.xaml.shader.ShaderTargets;
import dev.sixik.unigui.xaml.shader.UiBackgroundTarget;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Редактор графа шейдера со стороны ядра: разбор по нодам, правки, проект и пак. */
class ShaderGraphEditsTest {
    private static final String PATH = "shaders/glow.shadergraph";

    private static UiNode root(String graph) {
        return XamlFormat.INSTANCE.read("<ShaderGraph x:Name=\"Glow\" Version=\"150\" xmlns:x=\"https://unigui.dev/xaml\">"
                + "<ShaderGraph.Parameters><Parameter Name=\"Tint\" Type=\"color\" Default=\"#FF8800\"/></ShaderGraph.Parameters>"
                + "<ShaderGraph.Graph>" + graph + "</ShaderGraph.Graph></ShaderGraph>").root();
    }

    private static Project project() {
        Project project = Project.create(new PackManifest("ui", "1", "UI", ""));
        project.createShaderGraphIn("shaders/", "glow", ShaderTargets.find(UiBackgroundTarget.ID).orElseThrow());
        return project;
    }

    @Test
    void oneBrokenNodeDoesNotHideTheOthers() {
        ShaderGraphCompiler.Report report = ShaderGraphEdits.analyze("glow", root("""
                <Node Id="out" Type="Output"/>
                <Node Id="tint" Type="Parameter.Tint"/>
                <Node Id="ghost" Type="Parameter.Missing"/>
                <Node Id="what" Type="Math.Nothing"/>
                <Node Id="half" Type="Math.Multiply" b="oops"/>
                <Wire From="tint.value" To="out.Color"/>"""));
        assertNull(report.shader());
        assertTrue(report.pins().containsKey("out"));
        assertTrue(report.pins().containsKey("tint"));
        assertFalse(report.pins().containsKey("ghost"));
        assertTrue(report.problem("ghost").orElseThrow().message().contains("parameter 'Missing'"));
        assertTrue(report.problem("what").orElseThrow().message().contains("Unknown node type 'Math.Nothing'"));
        assertTrue(report.problem("half").orElseThrow().message().contains("input 'b'"));
        assertTrue(report.problem("out").isEmpty());
    }

    @Test
    void aGraphThatIsNotFinishedYetPointsAtTheNodeToFinish() {
        ShaderGraphCompiler.Report report = ShaderGraphEdits.analyze("glow", root("""
                <Node Id="out" Type="Output"/>
                <Node Id="sample" Type="Texture.Sample"/>
                <Wire From="sample.rgb" To="out.Color"/>"""));
        assertTrue(report.problems().isEmpty(), report.problems().toString());
        assertNotNull(report.failed());
        assertEquals("sample", report.failed().nodeId());
        assertNull(report.shader());
    }

    @Test
    void editsAreUndoneAndAWrongWireIsRefused() {
        Project project = project();
        EditorSession session = project.session(PATH);
        UiNode root = session.document().root();
        assertTrue(session.apply(ShaderGraphEdits.addNode(root, "uv", "Input.UV", Map.of(), 0, 0)));
        assertTrue(session.apply(ShaderGraphEdits.addNode(root, "len", "Vector.Length", Map.of(), 100, 0)));
        assertTrue(session.apply(ShaderGraphEdits.connect(session.document().root(), "uv.value", "len.in")));
        // vec2 в выход vec3 не идёт: короткий вектор сам не растёт.
        assertFalse(session.apply(ShaderGraphEdits.connect(session.document().root(), "uv.value", "Output.Color")));
        assertTrue(session.diagnostics(EditorSession.Channel.EDIT).get(0).message().contains("cannot go into"));
        assertTrue(session.apply(ShaderGraphEdits.connect(session.document().root(), "len.out", "Output.Color")));
        assertNotNull(ShaderGraphEdits.analyze("glow", session.document().root()).shader());

        assertTrue(session.undo());
        assertEquals(1, ShaderGraphEdits.read(session.document().root()).wires().size());
        assertTrue(session.redo());
        assertEquals(2, ShaderGraphEdits.read(session.document().root()).wires().size());
    }

    @Test
    void lowerVersionLeavesOldErrorsButDoesNotBlockEdits() {
        Project project = project();
        EditorSession session = project.session(PATH);
        assertTrue(session.apply(ShaderGraphEdits.addNode(session.document().root(), "cut", "Math.Truncate", Map.of(), 0, 0)));
        assertTrue(session.apply(ShaderGraphEdits.setSetting(session.document().root(), "Version", "120")));
        ShaderGraphCompiler.Report report = ShaderGraphEdits.analyze("glow", session.document().root());
        assertTrue(report.problem("cut").orElseThrow().message().contains("needs GLSL 130"));
        // Ошибка была до правки: двигать ноды и ставить новые можно.
        assertTrue(session.apply(ShaderGraphEdits.addNode(session.document().root(), "one", "Constant.Float", Map.of(), 0, 80)));
        // А вот новая нода не той версии не встаёт.
        assertFalse(session.apply(ShaderGraphEdits.addNode(session.document().root(), "cut2", "Math.Truncate", Map.of(), 0, 0)));
    }

    @Test
    void renamingAParameterRenamesItsNodes() {
        Project project = project();
        EditorSession session = project.session(PATH);
        assertTrue(session.apply(ShaderGraphEdits.addParameter(session.document().root(),
                new ShaderParameter("Tint", "color", "#FF8800", ""))));
        assertTrue(session.apply(ShaderGraphEdits.addNode(session.document().root(), "tint", "Parameter.Tint", Map.of(), 0, 0)));
        assertTrue(session.apply(ShaderGraphEdits.connect(session.document().root(), "tint.value", "Output.Color")));
        assertTrue(session.apply(ShaderGraphEdits.setParameter(session.document().root(), "Tint",
                new ShaderParameter("Glow", "color", "#FF8800", ""))));
        assertEquals("Parameter.Glow", ShaderGraphEdits.read(session.document().root()).nodes().stream()
                .filter(node -> node.id().equals("tint")).findFirst().orElseThrow().type());
        assertNotNull(ShaderGraphEdits.analyze("glow", session.document().root()).shader());
        assertFalse(session.apply(ShaderGraphEdits.addParameter(session.document().root(),
                new ShaderParameter("gl_Bad", "float", "", ""))));
        assertTrue(session.undo());
        assertEquals("Parameter.Tint", ShaderGraphEdits.read(session.document().root()).nodes().stream()
                .filter(node -> node.id().equals("tint")).findFirst().orElseThrow().type());
    }

    @Test
    void copiedNodesPasteWithFreshIdsAndWithoutASecondOutput() {
        UiNode root = root("""
                <Node Id="out" Type="Output" X="300" Y="0"/>
                <Node Id="a" Type="Constant.Float" Value="0.5" X="0" Y="0"/>
                <Node Id="b" Type="Math.OneMinus" X="100" Y="0"/>
                <Wire From="a.value" To="b.in"/>
                <Wire From="b.out" To="out.Color"/>""");
        String text = ShaderGraphEdits.copy(root, List.of("a", "b", "out"));
        assertTrue(text.contains("a.value"));
        assertTrue(text.contains("out.Color")); // выход выбран, поэтому провод к нему тоже в куске
        ShaderGraphEdits.Pasted pasted = ShaderGraphEdits.paste(root, text, 40, 200).orElseThrow();
        assertEquals(List.of("a_1", "b_1"), pasted.ids());
        pasted.edit().apply();
        var graph = ShaderGraphEdits.read(root);
        assertEquals(1, graph.nodes().stream().filter(node -> node.type().equals("Output")).count());
        assertEquals(1, graph.wires().stream().filter(wire -> wire.toNode().equals("out")).count());
        assertTrue(graph.wires().stream().anyMatch(wire -> wire.fromNode().equals("a_1") && wire.toNode().equals("b_1")));
        assertEquals(40.0f, graph.nodes().stream().filter(node -> node.id().equals("a_1")).findFirst().orElseThrow().x());
    }

    @Test
    void thePaletteFollowsTargetVersionAndParameters() {
        var target = ShaderTargets.find(UiBackgroundTarget.ID).orElseThrow();
        List<ShaderGraphCatalog.Entry> entries = ShaderGraphCatalog.entries(target, 120,
                List.of(new ShaderParameter("Tint", "color", "", "")), true);
        assertTrue(entries.stream().anyMatch(entry -> entry.type().equals("Input.UV")));
        assertTrue(entries.stream().anyMatch(entry -> entry.type().equals("Parameter.Tint")));
        assertFalse(entries.stream().anyMatch(entry -> entry.type().equals("Output") || entry.type().endsWith(".*")));
        ShaderGraphCatalog.Entry truncate = entries.stream().filter(entry -> entry.type().equals("Math.Truncate"))
                .findFirst().orElseThrow();
        assertFalse(truncate.available());
        assertTrue(truncate.reason().contains("GLSL 130"));
        assertTrue(ShaderGraphCatalog.entries(target, 150, List.of(), false).stream()
                .anyMatch(entry -> entry.type().equals("Output")));
        assertTrue(ShaderGraphCatalog.entries(target, 150, List.of(), true).stream()
                .filter(entry -> entry.type().equals("Math.Truncate")).findFirst().orElseThrow().available());
    }

    @Test
    void aShaderGraphIsADocumentOfTheProject() {
        Project project = project();
        Project.Entry entry = project.entries().stream().filter(found -> found.path().equals(PATH)).findFirst().orElseThrow();
        assertTrue(entry.document());
        assertEquals(Project.Kind.SHADER, entry.kind());
        EditorSession session = project.session(PATH);
        assertTrue(ShaderGraphEdits.isShaderGraph(session.document().root()));
        // Новый граф уже собирается: в нём одна нода выхода с цветом.
        assertNotNull(ShaderGraphEdits.analyze("glow", session.document().root()).shader());
        assertTrue(session.diagnostics(EditorSession.Channel.VALIDATION).isEmpty(), session.diagnostics(EditorSession.Channel.VALIDATION).toString());

        session.apply(ShaderGraphEdits.addNode(session.document().root(), "s", "Texture.Sample", Map.of(), 0, 0));
        session.apply(ShaderGraphEdits.connect(session.document().root(), "s.rgb", "Output.Color"));
        assertFalse(session.diagnostics(EditorSession.Channel.VALIDATION).isEmpty());
        assertTrue(project.check().stream().anyMatch(problem -> problem.path().equals(PATH)
                && problem.message().contains("needs a wire into 'texture'")), project.check().toString());

        assertEquals("", project.rename(PATH, "aura"));
        assertTrue(project.has("shaders/aura.shadergraph"));
    }

    @Test
    void aPackBuildsTheShaderFromTheGraphOnce() {
        Map<String, byte[]> files = new HashMap<>();
        Project project = project();
        files.put(PATH, project.text(PATH).orElseThrow().getBytes(StandardCharsets.UTF_8));
        int[] reads = {0};
        PackShaders shaders = new PackShaders(path -> {
            reads[0]++;
            return files.get(path);
        });
        ShaderSource first = shaders.loadOrNull(ShaderHandle.resource("glow"));
        assertNotNull(first);
        assertTrue(first.fragmentSource().contains("fragColor = vec4("));
        assertSame(first, shaders.loadOrNull(ShaderHandle.resource("glow.shadergraph")));
        assertSame(first, shaders.loadOrNull(ShaderHandle.resource("glow")));

        // Сломанный граф рисует свой Fallback.
        files.put(PATH, project.text(PATH).orElseThrow().replace("Version=\"150\"", "Version=\"150\" Fallback=\"#FF000080\"")
                .replace("Color=\"#7FB2FF\"", "Color=\"oops\"").getBytes(StandardCharsets.UTF_8));
        ShaderSource fallback = shaders.loadOrNull(ShaderHandle.resource("glow"));
        assertNotNull(fallback);
        assertTrue(fallback.fragmentSource().contains("vec4(1.0, 0.0, 0.0, 0.5"), fallback.fragmentSource());
        assertNull(shaders.loadOrNull(ShaderHandle.resource("missing")));
    }
}
