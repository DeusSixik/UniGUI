package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.node.BlueprintNodes;
import dev.sixik.unigui.xaml.logic.node.GraphNode;
import dev.sixik.unigui.xaml.logic.node.InputPort;
import dev.sixik.unigui.xaml.logic.node.NodeRegistry;
import dev.sixik.unigui.xaml.logic.node.NodeType;
import dev.sixik.unigui.xaml.logic.node.OutputPort;
import dev.sixik.unigui.xaml.logic.node.PureNode;
import dev.sixik.unigui.xaml.shader.GeneratedShader;
import dev.sixik.unigui.xaml.shader.ShaderCode;
import dev.sixik.unigui.xaml.shader.ShaderGraphCompiler;
import dev.sixik.unigui.xaml.shader.ShaderGraphDocument;
import dev.sixik.unigui.xaml.shader.ShaderGraphNodes;
import dev.sixik.unigui.xaml.shader.ShaderNode;
import dev.sixik.unigui.xaml.shader.ShaderNodeInfo;
import dev.sixik.unigui.xaml.shader.ShaderParameter;
import dev.sixik.unigui.xaml.shader.ShaderTarget;
import dev.sixik.unigui.xaml.shader.ShaderTargets;
import dev.sixik.unigui.xaml.shader.ShaderTypes;
import dev.sixik.unigui.xaml.shader.ShaderValue;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ShaderGraphTest {
    /** Фон-«свечение»: скруглённая рамка виджета, залитая цветом параметра, с переливающимся шумом. */
    private static final String GLOW = """
            <Node Id="out" Type="Output"/>
            <Node Id="tint" Type="Parameter.Tint"/>
            <Node Id="speed" Type="Parameter.Speed"/>
            <Node Id="time" Type="Input.Time"/>
            <Node Id="scroll" Type="Math.Multiply"/>
            <Node Id="tile" Type="UV.TilingOffset" tiling="4"/>
            <Node Id="noise" Type="Procedural.Noise" Kind="gradient" scale="3"/>
            <Node Id="tinted" Type="Math.Multiply"/>
            <Node Id="box" Type="SDF.RoundedRectangle" radius="6"/>
            <Node Id="fill" Type="SDF.Fill"/>
            <Node Id="alpha" Type="Math.Multiply"/>
            <Node Id="paint" Type="Color.SetAlpha"/>
            <Wire From="time.value" To="scroll.a"/>
            <Wire From="speed.value" To="scroll.b"/>
            <Wire From="scroll.result" To="tile.offset"/>
            <Wire From="tile.out" To="noise.uv"/>
            <Wire From="tint.value" To="tinted.a"/>
            <Wire From="noise.out" To="tinted.b"/>
            <Wire From="tinted.result" To="paint.rgb"/>
            <Wire From="box.distance" To="fill.distance"/>
            <Wire From="fill.mask" To="alpha.a"/>
            <Wire From="noise.out" To="alpha.b"/>
            <Wire From="alpha.result" To="paint.alpha"/>
            <Wire From="paint.out" To="out.Color"/>""";

    private static ShaderGraphDocument document(String version, String parameters, String graph) {
        return ShaderGraphDocument.parse("test.shadergraph", "<ShaderGraph x:Name=\"Glow\" Version=\"" + version
                + "\" Fallback=\"#203040FF\" xmlns:x=\"https://unigui.dev/xaml\">\n"
                + "<ShaderGraph.Parameters>" + parameters + "</ShaderGraph.Parameters>\n"
                + "<ShaderGraph.Graph>" + graph + "</ShaderGraph.Graph>\n</ShaderGraph>");
    }

    private static ShaderGraphDocument document(String graph) {
        return document("150", "<Parameter Name=\"Tint\" Type=\"color\" Default=\"#66CCFFFF\"/>"
                + "<Parameter Name=\"Speed\" Type=\"float\" Default=\"1\"/>"
                + "<Parameter Name=\"Image\" Type=\"texture\"/>", graph);
    }

    private static GeneratedShader compile(String graph) {
        return ShaderGraphCompiler.compile(document(graph));
    }

    private static String failure(String graph) {
        return assertThrows(XamlLoadException.class, () -> compile(graph)).getMessage();
    }

    private static int count(String text, String part) {
        int found = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + 1)) found++;
        return found;
    }

    @Test
    void aGraphBecomesAWidgetBackgroundShader() {
        ShaderGraphDocument document = document(GLOW);
        assertEquals("Glow", document.name());
        assertEquals(0xFF203040, (int) document.fallback());
        assertEquals(List.of("Tint", "Speed", "Image"), document.parameters().stream().map(ShaderParameter::name).toList());

        GeneratedShader shader = ShaderGraphCompiler.compile(document);
        String fragment = shader.fragment();
        assertTrue(fragment.startsWith("#version 150\n"), fragment);
        assertTrue(fragment.contains("in vec2 uv;") && fragment.contains("in vec2 boxSize;"), fragment);
        assertTrue(fragment.contains("uniform float Time;"), fragment);
        assertTrue(fragment.contains("uniform vec4 Tint;") && fragment.contains("uniform float Speed;"), fragment);
        assertFalse(fragment.contains("Image"), "an unused parameter is not declared");
        assertFalse(fragment.contains("ScreenSize"), "unused inputs of the target are not declared");
        assertTrue(fragment.contains("out vec4 fragColor;"), fragment);
        assertTrue(fragment.contains("float sg_gradientNoise(vec2 p)") && fragment.contains("float sg_roundedBox("), fragment);
        // Шум нужен и цвету, и альфе, но считается один раз.
        assertEquals(1, count(fragment, "sg_gradientNoise(n_tile_0"), fragment);
        assertTrue(fragment.contains("n_box_0 = sg_roundedBox((uv * boxSize), boxSize, 6.0);"), fragment);
        // Tint — color, вход rgb у Set Alpha — vec3: длинный вектор обрезается. Альфа приходит только с цветом.
        assertTrue(fragment.contains("vec4(n_tinted_0.xyz, n_alpha_0)"), fragment);
        assertTrue(fragment.contains("fragColor = n_paint_0;"), fragment);
        assertNull(shader.vertex(), "150 uses the pack's default box vertex shader");
        assertEquals(document.fallback(), shader.fallback());
    }

    @Test
    void oneGraphGivesCodeForEveryVersion() {
        String graph = """
                <Node Id="out" Type="Output"/>
                <Node Id="image" Type="Parameter.Image"/>
                <Node Id="sample" Type="Texture.Sample"/>
                <Node Id="round" Type="Math.Round"/>
                <Node Id="paint" Type="Color.SetAlpha"/>
                <Wire From="image.value" To="sample.texture"/>
                <Wire From="sample.rgb" To="round.in"/>
                <Wire From="round.out" To="paint.rgb"/>
                <Wire From="sample.a" To="paint.alpha"/>
                <Wire From="paint.out" To="out.Color"/>""";
        String parameters = "<Parameter Name=\"Image\" Type=\"texture\"/>";

        GeneratedShader legacy = ShaderGraphCompiler.compile(document("120", parameters, graph));
        assertTrue(legacy.fragment().startsWith("#version 120\n"));
        assertTrue(legacy.fragment().contains("varying vec2 uv;"), legacy.fragment());
        assertTrue(legacy.fragment().contains("texture2D(Image, uv)"), legacy.fragment());
        assertTrue(legacy.fragment().contains("floor(n_sample_0.rgb + 0.5)"), "round is written with floor in 120");
        assertTrue(legacy.fragment().contains("gl_FragColor = "), legacy.fragment());
        assertTrue(legacy.vertex().contains("attribute vec3 Position;") && legacy.vertex().contains("varying vec2 uv;"));

        GeneratedShader modern = ShaderGraphCompiler.compile(document("150", parameters, graph));
        assertTrue(modern.fragment().contains("uniform sampler2D Image;"), modern.fragment());
        assertTrue(modern.fragment().contains("texture(Image, uv)") && modern.fragment().contains("round(n_sample_0.rgb)"));
        assertNull(modern.vertex());

        GeneratedShader newest = ShaderGraphCompiler.compile(document("330", parameters, graph));
        assertTrue(newest.fragment().startsWith("#version 330\n"));
        assertTrue(newest.vertex().startsWith("#version 330\n") && newest.vertex().contains("in vec3 Position;"));
    }

    @Test
    void aNodeAboveTheVersionIsAnError() {
        String graph = """
                <Node Id="out" Type="Output"/>
                <Node Id="cut" Type="Math.Truncate" in="1.5"/>
                <Wire From="cut.out" To="out.Color"/>""";
        String message = assertThrows(XamlLoadException.class,
                () -> ShaderGraphCompiler.compile(document("120", "", graph))).getMessage();
        assertTrue(message.contains("Node 'cut' (Math.Truncate) needs GLSL 130; this shader is 120."), message);
        assertTrue(ShaderGraphCompiler.compile(document("150", "", graph)).fragment().contains("trunc(1.5)"));
    }

    @Test
    void typesFollowTheWires() {
        String graph = """
                <Node Id="out" Type="Output"/>
                <Node Id="uv" Type="Input.UV"/>
                <Node Id="add" Type="Math.Add" b="0.25"/>
                <Node Id="split" Type="Vector.Split"/>
                <Wire From="uv.value" To="add.a"/>
                <Wire From="add.result" To="split.in"/>
                <Wire From="split.y" To="out.Color"/>""";
        Map<String, List<NodeType.Pin>> pins = ShaderGraphCompiler.pins(document(graph));
        assertEquals("vec2", type(pins, "add", "result"));
        assertEquals("vec2", type(pins, "add", "b"), "an unwired generic input takes the type of the others");
        assertEquals(List.of("x", "y"), pins.get("split").stream().filter(pin -> !pin.input()).map(NodeType.Pin::id).toList());
        String fragment = compile(graph).fragment();
        assertTrue(fragment.contains("vec2 n_add_0 = uv + vec2(0.25);"), fragment);
        assertTrue(fragment.contains("fragColor = vec4(n_add_0.y);"), fragment);

        // Число растягивается, длинный вектор обрезается, а короткий сам не растёт.
        String grow = failure("""
                <Node Id="out" Type="Output"/>
                <Node Id="uv" Type="Input.UV"/>
                <Wire From="uv.value" To="out.Color"/>""");
        assertTrue(grow.contains("Wire uv.value -> out.Color: vec2 cannot go into color"), grow);
        // RGB в выход цвета идёт непрозрачным.
        assertTrue(compile("""
                <Node Id="out" Type="Output"/>
                <Node Id="c" Type="Constant.Vector3" Value="1, 0, 0"/>
                <Wire From="c.value" To="out.Color"/>""").fragment().contains("vec4(vec3(1.0, 0.0, 0.0), 1.0)"));
        assertTrue(grow.contains("use Combine"), grow);
    }

    private static String type(Map<String, List<NodeType.Pin>> pins, String node, String pin) {
        return pins.get(node).stream().filter(found -> found.id().equals(pin)).findFirst().orElseThrow().type();
    }

    @Test
    void deadNodesAreLeftOut() {
        String fragment = compile("""
                <Node Id="out" Type="Output" Color="1, 1, 1, 0.5"/>
                <Node Id="unused" Type="Procedural.Voronoi"/>""").fragment();
        assertFalse(fragment.contains("voronoi"), fragment);
        assertTrue(fragment.contains("fragColor = vec4(1.0, 1.0, 1.0, 0.5);"), fragment);
    }

    @Test
    void mistakesPointAtTheNode() {
        assertTrue(failure("<Node Id=\"out\" Type=\"Output\"/><Node Id=\"x\" Type=\"Math.Nope\"/>")
                .contains("Unknown node type 'Math.Nope' on node 'x'."));
        assertTrue(failure("<Node Id=\"a\" Type=\"Math.Add\"/>").contains("needs exactly one Output node, found 0"));
        assertTrue(failure("""
                <Node Id="out" Type="Output"/>
                <Node Id="a" Type="Math.Add"/>
                <Node Id="b" Type="Math.Add"/>
                <Wire From="a.result" To="b.a"/>
                <Wire From="b.result" To="a.a"/>""").contains("Wires make a loop through node"));
        assertTrue(failure("""
                <Node Id="out" Type="Output"/>
                <Node Id="sample" Type="Texture.Sample"/>
                <Wire From="sample.a" To="out.Color"/>""").contains("Node 'sample' (Texture.Sample) needs a wire into 'texture'."));
        assertTrue(failure("<Node Id=\"out\" Type=\"Output\"/><Node Id=\"p\" Type=\"Parameter.Glow\"/>")
                .contains("Node 'p' refers to parameter 'Glow' which the shader does not declare. Declared: [Tint, Speed, Image]."));
        assertTrue(failure("<Node Id=\"out\" Type=\"Output\"/><Node Id=\"i\" Type=\"Input.WorldNormal\"/>")
                .contains("target ui.background has no input 'WorldNormal'"));
        assertTrue(failure("<Node Id=\"out\" Type=\"Output\" Glow=\"1\"/>")
                .contains("Unknown attribute 'Glow' on node 'out' (Output)."));
        assertTrue(failure("<Node Id=\"out\" Type=\"Output\" Color=\"half\"/>").contains("Node 'out', input 'Color': "));
        assertTrue(failure("""
                <Node Id="out" Type="Output"/>
                <Node Id="a" Type="Constant.Float"/>
                <Wire From="a.value" To="out.Alpha"/>""").contains("Node 'out' has no input 'Alpha'. Inputs: [Color]."),
                "alpha goes into Color now");
        assertTrue(failure("<Node Id=\"out\" Type=\"Output\"/><Node Id=\"c\" Type=\"Constant.Vector3\" Value=\"1, 2\"/>")
                .contains("'1, 2' is not a vec3: expected 3 numbers or one for all."));
        assertTrue(failure("""
                <Node Id="out" Type="Output"/>
                <Node Id="a" Type="Constant.Float"/>
                <Wire From="a.value" To="out.Color"/>
                <Wire From="a.value" To="out.Color"/>""").contains("Input 'out.Color' has more than one wire."));
        String target = assertThrows(XamlLoadException.class, () -> ShaderGraphCompiler.compile(ShaderGraphDocument.parse(
                "t", "<ShaderGraph x:Name=\"T\" Target=\"ui.nothing\" xmlns:x=\"https://unigui.dev/xaml\"/>"))).getMessage();
        assertTrue(target.contains("Unknown shader target 'ui.nothing'. Targets: [ui.background"), target);
        String version = assertThrows(XamlLoadException.class, () -> ShaderGraphDocument.parse("t",
                "<ShaderGraph x:Name=\"T\" Version=\"450\" xmlns:x=\"https://unigui.dev/xaml\"/>")).getMessage();
        assertTrue(version.contains("Version must be one of [120, 150, 330], got '450'."), version);
        String reserved = assertThrows(XamlLoadException.class, () -> ShaderGraphCompiler.compile(document("150",
                "<Parameter Name=\"Time\" Type=\"float\"/>", "<Node Id=\"out\" Type=\"Output\"/>"))).getMessage();
        assertTrue(reserved.contains("parameter name 'Time' is used by the widget background itself."), reserved);
    }

    @Test
    void literalsAndColors() {
        assertEquals("0.25", ShaderTypes.literal("float", "0.25"));
        assertEquals("vec3(1.0)", ShaderTypes.literal("vec3", "1"));
        assertEquals("vec2(1.0, 0.5)", ShaderTypes.literal("vec2", "1, 0.5"));
        assertEquals("vec4(1.0, 0.0, 0.0, 1.0)", ShaderTypes.literal("color", "#FF0000"));
        assertEquals("vec4(0.2, 0.4, 0.6, 1.0)", ShaderTypes.literal("color", "0.2 0.4 0.6"));
        assertEquals("v.xyz", ShaderTypes.convert("v", "color", "vec3"));
        assertEquals("vec3(t)", ShaderTypes.convert("t", "float", "vec3"));
        assertEquals("(a + b).xy", ShaderTypes.convert("a + b", "vec3", "vec2"));
        assertEquals(0xFF336699, ShaderGraphDocument.color("#336699"));
        assertEquals(0x80336699, ShaderGraphDocument.color("#33669980"));
    }

    @Test
    void gradientPinsFollowCount() {
        String graph = """
                <Node Id="out" Type="Output"/>
                <Node Id="uv" Type="Input.UV"/>
                <Node Id="split" Type="Vector.Split"/>
                <Node Id="ramp" Type="Color.Gradient" Count="3" color1="#FF0000"/>
                <Wire From="uv.value" To="split.in"/>
                <Wire From="split.x" To="ramp.t"/>
                <Wire From="ramp.out" To="out.Color"/>""";
        List<String> inputs = ShaderGraphCompiler.pins(document(graph)).get("ramp").stream().filter(NodeType.Pin::input)
                .map(NodeType.Pin::id).toList();
        assertEquals(List.of("t", "color0", "position0", "color1", "position1", "color2", "position2"), inputs);
        String fragment = compile(graph).fragment();
        assertEquals(2, count(fragment, "vec4 n_ramp_"), fragment);
        assertTrue(fragment.contains("vec4(1.0, 0.0, 0.0, 1.0)"), fragment);
    }

    // ------------------------------------------------------------------ свои ноды и цели

    /** Нода мода: работает только в своей цели. */
    @GraphNode(id = "Test.Fresnel", title = "Fresnel", category = "Test", providers = ShaderGraphNodes.class)
    @ShaderNodeInfo(targets = "test.surface")
    public static final class Fresnel extends ShaderNode {
        @InputPort(type = "float", initial = "2")
        public ShaderValue power;
        @OutputPort(id = "out", type = "float")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value("float", "pow(1.0 - abs(%s.z), %s)", code.builtin("Normal"), power);
        }
    }

    /** Заготовка 3D-цели: свои входы и выходы, своя обёртка. */
    static final class SurfaceTarget implements ShaderTarget {
        @Override
        public String id() {
            return "test.surface";
        }

        @Override
        public String title() {
            return "Test surface";
        }

        @Override
        public List<Builtin> inputs() {
            return List.of(new Builtin("Normal", "Normal", "vec3", "worldNormal", ""));
        }

        @Override
        public List<Output> outputs() {
            return List.of(new Output("Color", "vec3", "1"), new Output("Emission", "vec3", "0"));
        }

        @Override
        public int minVersion() {
            return 150;
        }

        @Override
        public GeneratedShader assemble(ShaderCode code, List<ShaderParameter> parameters, Integer fallback) {
            StringBuilder out = new StringBuilder("vec4 surface(vec3 worldNormal, out vec3 emission) {\n");
            for (String line : code.body()) out.append("    ").append(line).append('\n');
            out.append("    emission = ").append(code.results().get("Emission")).append(";\n");
            out.append("    return vec4(").append(code.results().get("Color")).append(", 1.0);\n}\n");
            return new GeneratedShader(id(), code.version(), out.toString(), null, parameters, fallback);
        }
    }

    /** Нода графа компонента с тем же именем, что и нода шейдера: у каждого редактора свой набор. */
    @GraphNode(id = "Test.Fresnel", title = "Fresnel", category = "Test")
    public static final class BlueprintFresnel extends PureNode {
        @OutputPort
        public double value;

        @Override
        protected void compute() {
            value = 1;
        }
    }

    @Test
    void modsAddTargetsAndNodes() {
        NodeRegistry.register(Fresnel.class, BlueprintFresnel.class);
        ShaderTargets.register(new SurfaceTarget());
        try {
            assertEquals(Fresnel.class, NodeRegistry.find(ShaderGraphNodes.class, "Test.Fresnel").orElseThrow().nodeClass());
            assertEquals(BlueprintFresnel.class, NodeRegistry.find(BlueprintNodes.class, "Test.Fresnel").orElseThrow().nodeClass());
            String picky = assertThrows(IllegalArgumentException.class, () -> NodeRegistry.register(NotShader.class)).getMessage();
            assertTrue(picky.contains("does not fit Shader Graph: a shader node must extend ShaderNode"), picky);

            String graph = """
                    <Node Id="out" Type="Output"/>
                    <Node Id="rim" Type="Test.Fresnel" power="3"/>
                    <Wire From="rim.out" To="out.Emission"/>""";
            GeneratedShader surface = ShaderGraphCompiler.compile(ShaderGraphDocument.parse("s",
                    "<ShaderGraph x:Name=\"Rim\" Target=\"test.surface\" xmlns:x=\"https://unigui.dev/xaml\">"
                            + "<ShaderGraph.Graph>" + graph + "</ShaderGraph.Graph></ShaderGraph>"));
            assertTrue(surface.fragment().contains("float n_rim_0 = pow(1.0 - abs(worldNormal.z), 3.0);"), surface.fragment());
            assertTrue(surface.fragment().contains("emission = vec3(n_rim_0);"), surface.fragment());
            assertTrue(surface.fragment().contains("return vec4(vec3(1.0), 1.0);"), surface.fragment());

            String elsewhere = failure("<Node Id=\"out\" Type=\"Output\"/><Node Id=\"rim\" Type=\"Test.Fresnel\"/>");
            assertTrue(elsewhere.contains("Node 'rim' (Test.Fresnel) does not work in target ui.background. It works in [test.surface]."),
                    elsewhere);
            String old = assertThrows(XamlLoadException.class, () -> ShaderGraphCompiler.compile(ShaderGraphDocument.parse("s",
                    "<ShaderGraph x:Name=\"Rim\" Target=\"test.surface\" Version=\"120\" xmlns:x=\"https://unigui.dev/xaml\"/>")))
                    .getMessage();
            assertTrue(old.contains("Target test.surface needs GLSL 150 or newer; Version is 120."), old);
        } finally {
            NodeRegistry.unregister("Test.Fresnel");
            ShaderTargets.unregister("test.surface");
        }
    }

    @GraphNode(id = "Test.NotShader", title = "Not a shader", category = "Test", providers = ShaderGraphNodes.class)
    public static final class NotShader extends PureNode {
        @Override
        protected void compute() {
        }
    }

    @Test
    void breakAndMakeNodesTakeVectorsColorsAndMatricesApart() {
        GeneratedShader shader = compile("""
                <Node Id="out" Type="Output"/>
                <Node Id="uv" Type="Input.UV"/>
                <Node Id="split" Type="Vector.Break2"/>
                <Node Id="make" Type="Vector.Make3"/>
                <Node Id="tint" Type="Parameter.Tint"/>
                <Node Id="channels" Type="Color.Break"/>
                <Node Id="matrix" Type="Matrix.Make3"/>
                <Node Id="columns" Type="Matrix.Break3"/>
                <Node Id="moved" Type="Matrix.Transform3"/>
                <Wire From="uv.value" To="split.in"/>
                <Wire From="split.x" To="make.x"/>
                <Wire From="tint.value" To="channels.in"/>
                <Wire From="channels.g" To="make.y"/>
                <Wire From="split.y" To="make.z"/>
                <Wire From="matrix.out" To="columns.in"/>
                <Wire From="matrix.out" To="moved.matrix"/>
                <Wire From="make.out" To="moved.vector"/>
                <Wire From="moved.out" To="out.Color"/>""");
        String code = shader.fragment();
        assertTrue(code.contains("vec3(uv.x, Tint.g, uv.y)"), code);
        assertTrue(code.contains("mat3(vec3(1.0, 0.0, 0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 0.0, 1.0))"), code);
        assertTrue(code.contains(" * "), code);

        Map<String, List<NodeType.Pin>> pins = ShaderGraphCompiler.pins(document("""
                <Node Id="out" Type="Output"/>
                <Node Id="m" Type="Matrix.Break4"/>"""));
        assertEquals(List.of("column0", "column1", "column2", "column3"),
                pins.get("m").stream().filter(pin -> !pin.input()).map(NodeType.Pin::id).toList());
        assertTrue(pins.get("m").stream().filter(pin -> !pin.input()).allMatch(pin -> pin.type().equals("vec4")));
        assertTrue(assertThrows(XamlLoadException.class, () -> ShaderGraphCompiler.compile(document("120", "",
                "<Node Id=\"out\" Type=\"Output\"/><Node Id=\"i\" Type=\"Matrix.Inverse3\"/>"))).getMessage()
                .contains("150"));
    }

    @Test
    void aDroppedWireIsOfferedTheNodesThatFitIt() {
        dev.sixik.unigui.xaml.UiNode root = dev.sixik.unigui.xaml.format.XamlFormat.INSTANCE.read(
                dev.sixik.unigui.xaml.shader.ShaderGraphEdits.template("Glow",
                        ShaderTargets.find(dev.sixik.unigui.xaml.shader.UiBackgroundTarget.ID).orElseThrow())).root();
        List<dev.sixik.unigui.xaml.shader.ShaderGraphCatalog.Entry> entries = dev.sixik.unigui.xaml.shader.ShaderGraphCatalog
                .entries(ShaderTargets.find(dev.sixik.unigui.xaml.shader.UiBackgroundTarget.ID).orElseThrow(), 150,
                        List.of(), true);
        List<List<NodeType.Pin>> pins = dev.sixik.unigui.xaml.shader.ShaderGraphCatalog.pins(root, entries);
        java.util.Set<String> takingVec2 = new java.util.LinkedHashSet<>();
        java.util.Set<String> givingVec3 = new java.util.LinkedHashSet<>();
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            if (dev.sixik.unigui.xaml.shader.ShaderGraphCatalog.inputFor(entry, pins.get(i), "vec2") != null) takingVec2.add(entry.type());
            if (dev.sixik.unigui.xaml.shader.ShaderGraphCatalog.outputFor(entry, pins.get(i), "vec3") != null) givingVec3.add(entry.type());
        }
        assertTrue(takingVec2.containsAll(List.of("Vector.Break2", "Vector.Length", "Math.Add", "Vector.Split")), takingVec2.toString());
        assertFalse(takingVec2.contains("Vector.Break3"), "a vec2 does not fill a vec3");
        assertFalse(takingVec2.contains("Matrix.Break3"));
        assertFalse(takingVec2.contains("Input.Time"), "a node without inputs takes nothing");
        assertFalse(takingVec2.contains("Color.Make"), "a vec2 is not offered to cut down to a float");
        assertTrue(givingVec3.containsAll(List.of("Vector.Make3", "Vector.Make4", "Color.Make", "Math.Add")), givingVec3.toString());
        assertFalse(givingVec3.contains("Vector.Make2"));
        assertFalse(givingVec3.contains("Vector.Length"), "a float is not offered to spread over a vec3");
        assertFalse(givingVec3.contains("Matrix.Make3"));
    }
}
