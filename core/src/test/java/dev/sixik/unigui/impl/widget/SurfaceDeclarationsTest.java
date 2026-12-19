package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.render.shaders.ShaderInputs;
import dev.sixik.unigui.api.render.shaders.ShaderUniforms;
import dev.sixik.unigui.api.style.BoxStyle;
import dev.sixik.unigui.api.style.StyleKeyRegistry;
import dev.sixik.unigui.api.style.StylePackXml;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.visual.BackgroundKind;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.xaml.Xaml;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceDeclarationsTest {
    private final DrawList list = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(list);
    private final SimpleTextureHandle first = new SimpleTextureHandle("demo:first", 32, 32);
    private final SimpleTextureHandle second = new SimpleTextureHandle("demo:second", 16, 16);

    private Box box() {
        var box = new Box();
        box.setUiContextInternal(new DefaultUIContext());
        box.arrange(new MutableRect(0, 0, 120, 60));
        return box;
    }

    private List<String> textures(Box box) {
        list.clear();
        box.renderCached(context);
        return list.commands().stream().filter(c -> c.type() == DrawCommandType.TEXTURE)
                .map(c -> c.texture().id()).toList();
    }

    @Test
    void copyingDeclarationsPreservesSourceAndReplacesTheOverlayStack() {
        var source = box().backgroundTexture(first).backgroundTextureSource(0.25f, 0, 0.5f, 1);
        var layer = source.overlayTexture(second).inset(3);
        var saved = source.boxStyle();
        source.backgroundTextureSource().set(0, 0, 1, 1);
        layer.visible(false);
        var target = box();
        target.overlayTexture(first);
        target.boxStyle(target.boxStyle().merge(saved));
        assertEquals(List.of(first.id(), second.id()), textures(target));
        assertEquals(0.25f, target.backgroundTextureSource().x());
        assertEquals(3, target.overlayTextures().get(0).insetLeft());
        target.boxStyle(BoxStyle.EMPTY);
        assertTrue(textures(target).isEmpty());
        assertEquals(1, target.backgroundTextureSource().width());
        assertTrue(target.overlayTextures().isEmpty());
    }

    @Test
    void changingOrRemovingAnOverlayInvalidatesCachedDraws() {
        var box = box().backgroundTexture(first);
        var layer = box.overlayTexture(second);
        assertEquals(List.of(first.id(), second.id()), textures(box));
        layer.visible(false);
        assertEquals(List.of(first.id()), textures(box));
        layer.visible(true).inset(4);
        assertEquals(List.of(first.id(), second.id()), textures(box));
        assertEquals(4, list.commands().stream().filter(c -> c.type() == DrawCommandType.TEXTURE
                && c.texture() == second).findFirst().orElseThrow().bounds().x());
        layer.texture(first);
        assertEquals(List.of(first.id(), first.id()), textures(box));
        assertTrue(box.removeOverlayTexture(layer));
        assertFalse(box.removeOverlayTexture(layer));
        assertEquals(List.of(first.id()), textures(box));
        layer.visible(false);
        assertTrue(box.overlayTextures().isEmpty());
    }

    @Test
    void noneSuppressesOverlayCommandsAsWellAsTheBase() {
        var box = box().backgroundTexture(first);
        box.overlayTexture(second);
        box.backgroundKind(BackgroundKind.NONE);
        assertTrue(textures(box).isEmpty());
    }

    @Test
    void sourceAndOverlaysResolveAcrossThemeParentLocalAndInline() {
        var registry = StyleKeyRegistry.builtIns();
        var theme = StylePackXml.parse("""
                <StylePack id="surface">
                    <Style id="box" target="Box">
                        <Setter property="background.texture.source" value="0.125 0 0.5 1"/>
                        <Setter property="background.overlays" value="demo:theme,16,16,STRETCH,0,0,1,1,0,0,0,0,#FFFFFFFF,0,0,0,0"/>
                    </Style>
                </StylePack>
                """, registry);
        var parent = box();
        parent.setUiContextInternal(new DefaultUIContext().theme(theme));
        var child = new Box().backgroundTexture(first);
        parent.addChild(child);
        parent.applyQueuedMutations();
        child.arrange(new MutableRect(0, 0, 120, 60));
        assertEquals(List.of(first.id(), "demo:theme"), textures(child));
        assertEquals(0.125f, child.backgroundTextureSource().x());
        var inherited = BoxStyle.EMPTY.copyWith(BACKGROUND_TEXTURE_SOURCE, new MutableRect(0.25f, 0, 0.5f, 1))
                .copyWith(OVERLAY_TEXTURES, TextureGroup.create(new TextureLayer(second)));
        parent.localStyle("*", inherited);
        assertEquals(List.of(first.id(), second.id()), textures(child));
        assertEquals(0.25f, child.backgroundTextureSource().x());
        child.backgroundTextureSource(0.25f, 0, 0.5f, 1).clearOverlayTextures();
        parent.localStyle("*", BoxStyle.EMPTY);
        assertEquals(List.of(first.id()), textures(child));
        assertEquals(0.25f, child.backgroundTextureSource().x());
        child.style(s -> s.put(BACKGROUND_TEXTURE_SOURCE, new MutableRect(0.5f, 0, 0.5f, 1)));
        textures(child);
        assertEquals(0.5f, child.backgroundTextureSource().x());
        child.styleClear();
        child.boxStyle(child.boxStyle().without(OVERLAY_TEXTURES).without(BACKGROUND_TEXTURE_SOURCE));
        assertEquals(List.of(first.id(), "demo:theme"), textures(child));
        assertEquals(0.125f, child.backgroundTextureSource().x());
    }

    @Test
    void stylePackRoundTripsShaderAndLayerState() {
        var registry = StyleKeyRegistry.builtIns();
        var pack = StylePackXml.parse("""
                <StylePack id="surface">
                    <Style id="box" target="Box">
                        <Setter property="background.shader.options" value="false true 0.5"/>
                        <Setter property="background.shader.inputs" value="Mode int 7, Speed number 2, Tint color 1 0.5 0 1, Noise texture demo:noise 32 16, On boolean false, Point vector 1 2"/>
                        <Setter property="background.overlays" value="demo:layer,16,16,STRETCH,0,0,1,1,1,2,3,4,#FFFFFFFF,0,0,0,0,false"/>
                        <State name="HOVERED">
                            <Setter property="background.overlays" value="none"/>
                            <Setter property="background.shader.inputs" value="none"/>
                        </State>
                    </Style>
                </StylePack>
                """, registry);
        var copy = StylePackXml.parse(StylePackXml.toXmlString(pack.copy()), registry);
        var style = copy.styleFor("Box");
        var inputs = style.get(SHADER_INPUTS, WidgetState.NORMAL, null);
        assertEquals(7, inputs.uniforms().values().get("Mode").integer());
        assertEquals(2f, inputs.parameter("Speed"));
        assertEquals(false, inputs.parameter("On"));
        assertEquals(32, inputs.textures().get("Noise").width());
        assertArrayEquals(new float[]{1, 2}, (float[]) inputs.parameter("Point"));
        assertArrayEquals(new float[]{1, 0.5f, 0, 1}, inputs.uniforms().values().get("Tint").floats());
        assertFalse(style.get(SHADER_OPTIONS, WidgetState.NORMAL, null).builtinUniforms());
        assertFalse(style.get(OVERLAY_TEXTURES, WidgetState.NORMAL, null).layers().get(0).visible());
        assertTrue(style.get(OVERLAY_TEXTURES, WidgetState.HOVERED, null).layers().isEmpty());
        assertTrue(style.get(SHADER_INPUTS, WidgetState.HOVERED, null).parameters().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> registry.descriptor(SHADER_INPUTS).orElseThrow()
                .codec().parse("Mode int 7, Mode number 2"));
    }

    @Test
    void shaderDataAndLayerCopiesCannotChangeTheDeclaration() {
        var source = box().shaderOptions(ShaderDrawOptions.defaults().blend(false)).shaderParameter("Gain", 3);
        source.overlayTexture(first);
        var saved = source.boxStyle();
        var values = saved.values().get(WidgetState.NORMAL);
        ((TextureGroup) values.get(OVERLAY_TEXTURES)).layers().get(0).visible(false);
        ((ShaderDrawOptions) values.get(SHADER_OPTIONS)).blend(true);
        saved.get(SHADER_INPUTS, WidgetState.NORMAL, null).uniforms().setFloat("Gain", 9);
        assertTrue(saved.get(OVERLAY_TEXTURES, WidgetState.NORMAL, null).layers().get(0).visible());
        assertFalse(saved.get(SHADER_OPTIONS, WidgetState.NORMAL, null).blend());
        assertEquals(3f, saved.get(SHADER_INPUTS, WidgetState.NORMAL, null).parameter("Gain"));
    }

    @Test
    void sharedLayerNotifiesOnlyOwnersThatStillHoldIt() {
        var a = box().backgroundTexture(first);
        var b = box().backgroundTexture(first);
        var layer = a.overlayTexture(second);
        b.overlayTexture(layer);
        assertFalse(b.removeOverlayTexture(new TextureLayer(second)));
        assertEquals(List.of(first.id(), second.id()), textures(b));
        a.clearOverlayTextures();
        layer.visible(false);
        assertEquals(List.of(first.id()), textures(b));
        assertTrue(a.overlayTextures().isEmpty());
        layer.visible(true);
        assertEquals(List.of(first.id(), second.id()), textures(b));
    }

    @Test
    void formattedLayersWorkInAnInlineDeclarationAlongsideAnotherKey() {
        var group = TextureGroup.create(new TextureLayer(second), new TextureLayer(first));
        String text = StyleKeyRegistry.builtIns().descriptor(OVERLAY_TEXTURES).orElseThrow().format(group);
        var box = box().backgroundTexture(first);
        box.style("background.overlays: " + text + "; radius: 5");
        assertTrue(box.styleDiagnostics().isEmpty());
        assertEquals(List.of(first.id(), second.id(), first.id()), textures(box));
        assertEquals(5, box.radius());
    }

    @Test
    void shaderBlockReplacesInheritedInputsAndClearingRestoresThem() {
        var parent = box();
        parent.localStyle("*", BoxStyle.EMPTY.copyWith(SHADER_INPUTS,
                ShaderInputs.EMPTY.withParameter("Inherited", 2).withParameter("Noise", second)));
        var child = new Box().backgroundShader("demo:effect");
        parent.addChild(child);
        parent.applyQueuedMutations();
        child.arrange(new MutableRect(0, 0, 120, 60));
        assertTrue(shader(child).shaderTextures().containsKey("Noise"));
        assertTrue(child.shaderParameters().isEmpty());
        child.shaderParameter("Noise", 7);
        var draw = shader(child);
        assertFalse(draw.shaderTextures().containsKey("Noise"));
        assertFalse(draw.shaderUniforms().values().containsKey("Inherited"));
        assertArrayEquals(new float[]{7}, draw.shaderUniforms().values().get("Noise").floats());
        child.shaderParameter("Noise", null);
        assertSame(second, shader(child).shaderTextures().get("Noise"));
        child.shaderUniforms(ShaderUniforms.create());
        assertTrue(shader(child).shaderTextures().isEmpty());
        child.shaderUniforms(null);
        assertSame(second, shader(child).shaderTextures().get("Noise"));
    }

    private DrawCommand shader(Box box) {
        list.clear();
        box.renderCached(context);
        return list.commands().stream().filter(c -> c.type() == DrawCommandType.SHADER).findFirst().orElseThrow();
    }

    @Test
    void markupKeepsRawAndNamedInputsAndOverlaysBeforeFirstPaint() {
        var source = Xaml.load("""
                <Box Shader.Speed="5" backgroundShaderUniforms="Mode int 3, Speed float 9" backgroundShaderOptions="true false 2"
                     backgroundShader="demo:effect" backgroundTextureSource="0.25 0 0.5 1" />
                """, Box.class);
        source.overlayTexture(second).inset(4).visible(false);
        source.overlayTexture(first);
        var copy = new Box().boxStyle(source.boxStyle());
        String xml = Xaml.save(copy);
        assertTrue(xml.contains("Shader.Speed"), xml);
        assertFalse(xml.contains("Speed float"), xml);
        for (var target : List.of(Xaml.load(xml, Box.class), (Box) Xaml.load(Xaml.saveBaml(copy)))) {
            assertEquals("demo:effect", target.backgroundShader().id(), xml);
            assertEquals(5f, target.shaderParameter("Speed"), xml);
            assertEquals(3, target.shaderUniforms().values().get("Mode").integer(), xml);
            assertFalse(target.shaderOptions().blend(), xml);
            assertEquals(0.25f, target.backgroundTextureSource().x(), xml);
            assertEquals(2, target.overlayTextures().size(), xml);
            assertFalse(target.overlayTextures().get(0).visible());
            assertEquals(4, target.overlayTextures().get(0).insetLeft());
            assertEquals(first.id(), target.overlayTextures().get(1).texture().id());
        }
    }

    @Test
    void copiedShaderUsesTheSubmittedUniformsSamplersAndOptions() {
        var uniforms = ShaderUniforms.create().setInt("Mode", 3);
        var options = ShaderDrawOptions.defaults().blend(false).squareVertexOffset(2);
        var source = box().backgroundShader("demo:effect").shaderOptions(options).shaderUniforms(uniforms)
                .shaderParameter("Speed", 5).shaderParameter("Noise", second).shaderParameter("On", true);
        var saved = source.boxStyle();
        uniforms.setInt("Mode", 6);
        options.blend(true);
        source.shaderUniforms().setInt("Mode", 9);
        source.shaderOptions().blend(true);
        assertEquals(3, source.shaderUniforms().values().get("Mode").integer());
        assertFalse(source.shaderOptions().blend());
        source.shaderParameter("Speed", 7).shaderParameter("Noise", null);
        var target = box().boxStyle(saved);
        target.renderCached(context);
        var draw = list.commands().stream().filter(c -> c.type() == DrawCommandType.SHADER).findFirst().orElseThrow();
        assertEquals(3, draw.shaderUniforms().values().get("Mode").integer());
        assertArrayEquals(new float[]{5}, draw.shaderUniforms().values().get("Speed").floats());
        assertSame(second, draw.shaderTextures().get("Noise"));
        assertFalse(draw.shaderOptions().blend());
        assertEquals(2, draw.shaderOptions().squareVertexOffset());
        assertEquals(true, ((Box) Xaml.load(Xaml.saveBaml(target))).shaderParameter("On"));
        target.boxStyle(BoxStyle.EMPTY);
        assertTrue(target.shaderParameters().isEmpty());
        textures(target);
        assertNull(target.shaderUniforms());
        assertNull(target.shaderOptions());
    }
}
