package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.shaders.ShaderUniform;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.bind.XamlMutableObservableValue;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.LoadedScreen;
import dev.sixik.unigui.xaml.preview.ComponentPreview;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Параметры шейдера фона, записанные на виджете: {@code Shader.<имя>}.
 */
class ShaderParametersTest {
    @Test
    void snapshotsUseSubmittedValuesAndPreserveSamplerTypes() {
        Box box = Xaml.load("<Box backgroundShader='demo:glow' Shader.Noise='demo:noise' Shader.On='true'/>", Box.class);
        float[] offset = {1, 2};
        MutableColor tint = MutableColor.rgba(1, 0, 0, 1);
        box.shaderParameter("Offset", offset).shaderParameter("Tint", tint).shaderParameter("Speed", 3);
        offset[0] = 99;
        tint.set(0, 1, 0, 1);
        ((float[]) box.shaderParameters().get("Offset"))[1] = 77;
        assertArrayEquals(new float[]{1, 2}, (float[]) box.shaderParameter("Offset"));
        assertEquals(1, ((ColorView) box.shaderParameter("Tint")).r());
        String xml = Xaml.save(box);
        assertTrue(xml.contains("Shader.Offset"), xml);
        assertTrue(new DocumentValidator(Schema.builtIns()).validate(xml).valid(), xml);
        for (var copy : java.util.List.of(Xaml.load(xml), Xaml.load(Xaml.saveBaml(box)))) {
            Box restored = (Box) copy;
            assertArrayEquals(new float[]{1, 2}, floats(restored, "Offset"));
            assertArrayEquals(new float[]{1, 0, 0, 1}, floats(restored, "Tint"));
            assertArrayEquals(new float[]{3}, floats(restored, "Speed"));
            assertEquals(true, restored.shaderParameter("On"));
            assertEquals("demo:noise", ((TextureHandle) restored.shaderParameter("Noise")).id());
        }
    }

    @Test
    void failedReplacementDoesNotEraseUniformOrSampler() {
        Box box = Xaml.load("<Box Shader.Noise='demo:noise' Shader.Gain='0.5'/>", Box.class);
        assertThrows(IllegalArgumentException.class, () -> box.shaderParameter("Gain", new float[5]));
        assertThrows(IllegalArgumentException.class, () -> box.shaderParameter("Noise", new Object()));
        assertArrayEquals(new float[]{0.5f}, floats(box, "Gain"));
        assertTrue(box.shaderParameter("Noise") instanceof TextureHandle);
        box.shaderParameter("Noise", 2);
        assertEquals(2f, box.shaderParameter("Noise"));
        box.shaderUniforms(null);
        assertTrue(box.shaderParameters().isEmpty());
        assertFalse(Xaml.save(box).contains("Shader.Gain"));
    }

    private static float[] floats(SurfaceWidget<?> widget, String name) {
        ShaderUniform uniform = widget.shaderUniforms().values().get(name);
        return uniform == null ? null : uniform.floats();
    }

    @Test
    void valuesBecomeUniformsOfTheirKind() {
        Box box = Xaml.load("""
                <Box backgroundShader="mypack:glow" Shader.Speed="2.5" Shader.Tint="#FF000080"
                     Shader.Offset="1, 2" Shader.Enabled="true" Shader.Noise="mypack:textures/noise.png"/>
                """, Box.class);
        assertArrayEquals(new float[]{2.5f}, floats(box, "Speed"));
        assertArrayEquals(new float[]{1.0f, 0.0f, 0.0f, 128 / 255.0f}, floats(box, "Tint"), 0.001f);
        assertArrayEquals(new float[]{1.0f, 2.0f}, floats(box, "Offset"));
        assertArrayEquals(new float[]{1.0f}, floats(box, "Enabled"));
        assertTrue(box.shaderParameter("Noise") instanceof TextureHandle);
        assertNull(box.shaderUniforms().values().get("Noise"), "текстура идёт в sampler, а не в число");

        box.shaderParameter("Speed", null);
        assertNull(floats(box, "Speed"), "снятый параметр берёт значение из шейдера");
        assertFalse(box.shaderParameters().containsKey("Speed"));
    }

    @Test
    void parametersAreReadBackAndValidated() {
        Schema schema = Schema.builtIns();
        var type = schema.type(UiName.of("Box")).orElseThrow();
        @SuppressWarnings("unchecked")
        var property = (dev.sixik.unigui.xaml.schema.PropertyInfo<dev.sixik.unigui.api.widget.Widget, ?>)
                (dev.sixik.unigui.xaml.schema.PropertyInfo<?, ?>) type.property("Shader.Tint").orElseThrow();
        Box box = new Box();
        property.apply(box, "#00FF00", dev.sixik.unigui.xaml.schema.LoadContext.DEFAULT);
        assertEquals("#00FF00FF", property.readText(box));
        assertTrue(type.property("Shader.").isEmpty());
        assertTrue(schema.type(UiName.of("Label")).orElseThrow().property("Shader.Tint").isPresent());
        assertTrue(schema.type(UiName.of("CanvasWidget")).orElseThrow().property("Shader.Tint").isEmpty(),
                "у виджета без фона параметров нет");

        String ok = new DocumentValidator(schema).validate("<Box Shader.Tint=\"#FFFFFF\"/>").diagnostics().toString();
        assertEquals("[]", ok);
        String bad = new DocumentValidator(schema).validate("<Box Shader.Tint=\"#XYZ\"/>").diagnostics().toString();
        assertTrue(bad.contains("Shader.Tint"), bad);
    }

    @Test
    void parametersFollowBindings() {
        XamlBindingContext context = XamlBindingContext.empty();
        XamlMutableObservableValue<Float> speed = context.mutable("fx.speed", Float.class, 1.0f);
        LoadedScreen<Box> screen = Xaml.loadScreen("<Box Shader.Speed=\"{Binding fx.speed}\"/>", Box.class,
                LoadOptions.DEFAULT.bindingContext(context));
        assertArrayEquals(new float[]{1.0f}, floats(screen.root(), "Speed"));
        speed.set(3.0f);
        assertArrayEquals(new float[]{3.0f}, floats(screen.root(), "Speed"));
        String saved = Xaml.save(screen.root());
        assertTrue(saved.contains("{Binding fx.speed}"), saved);
        screen.close();
    }

    @Test
    void parametersAnimateSmoothly() {
        ComponentPreview preview = new ComponentPreview(Schema.builtIns(), LoadOptions.DEFAULT);
        var result = preview.show(XamlFormat.INSTANCE.read("""
                <Component Name="Pulse">
                    <Component.Contract><Event Name="Go" Direction="In"/></Component.Contract>
                    <Component.Animations>
                        <Animation Name="Beat">
                            <Track Target="card" Property="Shader.Glow">
                                <Key Time="0" Value="0"/>
                                <Key Time="1" Value="4"/>
                            </Track>
                            <Track Target="card" Property="Shader.Tint">
                                <Key Time="0" Value="#000000"/>
                                <Key Time="1" Value="#FFFFFF"/>
                            </Track>
                        </Animation>
                    </Component.Animations>
                    <Component.Graph>
                        <Node Id="go" Type="Event.Go"/>
                        <Node Id="play" Type="Animation.Play" Name="Beat"/>
                        <Wire From="go.then" To="play.exec"/>
                    </Component.Graph>
                    <Box id="card" backgroundShader="mypack:glow"/>
                </Component>
                """));
        assertTrue(result.shown(), result.message());
        Box card = (Box) Xaml.find(preview.root().orElseThrow(), "card").orElseThrow();
        preview.send("Go", null);
        preview.advance(0.5f);
        assertArrayEquals(new float[]{2.0f}, floats(card, "Glow"), 0.001f);
        assertEquals(0.5f, ((ColorView) card.shaderParameter("Tint")).r(), 0.01f);
    }

    @Test
    void aShaderFromAGraphKnowsItsDefaults() {
        var shader = new dev.sixik.unigui.xaml.shader.GeneratedShader("ui.background", 150, "void main() {}", null,
                java.util.List.of(new dev.sixik.unigui.xaml.shader.ShaderParameter("Speed", "float", "2", ""),
                        new dev.sixik.unigui.xaml.shader.ShaderParameter("Tint", "color", "#FF000080", ""),
                        new dev.sixik.unigui.xaml.shader.ShaderParameter("Glow", "vec3", "#FFFFFF", ""),
                        new dev.sixik.unigui.xaml.shader.ShaderParameter("Noise", "texture", "", ""),
                        new dev.sixik.unigui.xaml.shader.ShaderParameter("Broken", "vec2", "1, 2, 3", "")), null);
        var source = dev.sixik.unigui.xaml.pack.PackShaders.source("glow", shader);
        var defaults = source.defaults().values();
        assertArrayEquals(new float[]{2.0f}, defaults.get("Speed").floats());
        assertArrayEquals(new float[]{1.0f, 0.0f, 0.0f, 128 / 255.0f}, defaults.get("Tint").floats(), 0.001f);
        assertArrayEquals(new float[]{1.0f, 1.0f, 1.0f}, defaults.get("Glow").floats(), 0.001f);
        assertFalse(defaults.containsKey("Noise"));
        assertFalse(defaults.containsKey("Broken"), "an unreadable default is left to the shader");
        assertEquals(source.intId(), source.copy().intId(), "defaults do not change the program key");
        assertEquals(3, source.copy().defaults().values().size(), "the copy keeps the defaults");
    }

    @Test
    void attachedNamesAreWrittenWithTheirOwner() {
        var root = XamlFormat.INSTANCE.read("<Box/>").root();
        var edit = dev.sixik.unigui.xaml.edit.Edits.setProperty(root, "Shader.Tint", "#FFFFFF");
        edit.apply();
        assertEquals("Shader", root.property("Shader.Tint").orElseThrow().owner().local());
        assertEquals("#FFFFFF", root.attributeText("Shader.Tint", ""));
        assertEquals(-1, UiNode.ownerDot("shader.tint"));
        assertEquals(-1, UiNode.ownerDot("Grid.Row.Span"));
        dev.sixik.unigui.xaml.edit.Edits.removeProperty(root, "Shader.Tint").apply();
        assertTrue(root.property("Shader.Tint").isEmpty());
    }

    @Test
    void theProjectCheckComparesValuesWithTheGraph() {
        var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
        project.createScreen("main");
        project.createShaderGraphIn("shaders/", "glow",
                dev.sixik.unigui.xaml.shader.ShaderTargets.find("ui.background").orElseThrow());
        var graph = project.session("shaders/glow.shadergraph");
        graph.apply(dev.sixik.unigui.xaml.shader.ShaderGraphEdits.addParameter(graph.document().root(),
                new dev.sixik.unigui.xaml.shader.ShaderParameter("Offset", "vec2", "0, 0", "")));
        project.session("screens/main.xaml").replaceText(
                "<VBox><Box id=\"card\" backgroundShader=\"glow\" Shader.Offset=\"1\" Shader.Gone=\"2\"/></VBox>");
        String problems = project.check().toString();
        assertTrue(problems.contains("'card' Shader.Offset: A vec2 needs 2 numbers."), problems);
        assertTrue(problems.contains("'Gone' is not a parameter of shader 'glow'"), problems);

        project.session("screens/main.xaml").replaceText(
                "<VBox><Box id=\"card\" backgroundShader=\"glow\" Shader.Offset=\"1, 2\"/></VBox>");
        assertEquals("[]", project.check().toString());

        // Нода графа виджета, сделанная под параметр, который в графе шейдера убрали или поменяли.
        project.createComponent("Card");
        project.session("components/card.xaml").replaceText("""
                <Component xmlns:x="https://unigui.dev/xaml" x:Name="Card">
                    <Component.Graph>
                        <Node Id="start" Type="Event.Construct"/>
                        <Node Id="ref" Type="Widget.Reference" Target="card"/>
                        <Node Id="ok" Type="Widget.SetShaderParameter" Parameter="Offset" ShaderType="vec2" value="1, 2"/>
                        <Node Id="old" Type="Widget.SetShaderParameter" Parameter="Offset" ShaderType="float" value="1"/>
                        <Node Id="gone" Type="Widget.SetShaderParameter" Target="card" Parameter="Speed" ShaderType="float" value="1"/>
                        <Wire From="ref.value" To="ok.target"/><Wire From="ref.value" To="old.target"/>
                        <Wire From="start.then" To="ok.exec"/><Wire From="ok.then" To="old.exec"/>
                        <Wire From="old.then" To="gone.exec"/>
                    </Component.Graph>
                    <VBox><Box id="card" backgroundShader="glow"/></VBox>
                </Component>
                """);
        problems = project.check().toString();
        assertFalse(problems.contains("Node 'ok'"), problems);
        assertTrue(problems.contains("Node 'old' Set Shader Offset: the shader has it as vec2 now, not float"), problems);
        assertTrue(problems.contains("Node 'gone' Set Shader Speed: 'Speed' is not a parameter of shader 'glow'."), problems);
    }
}
