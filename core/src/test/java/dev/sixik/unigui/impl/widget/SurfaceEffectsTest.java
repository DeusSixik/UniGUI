package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.style.SurfaceEffects.*;
import dev.sixik.unigui.api.widget.visual.BackgroundKind;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.input.TransformHitTester;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.render.DrawCommandType.*;
import static dev.sixik.unigui.api.style.StyleKeys.*;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceEffectsTest {
    private static final String XML = """
            <Box width="80" height="20" radius="6" shadow="2 3 4 #00000080"
                 glow="6 #00FF0080" backgroundGradient="horizontal #FF0000 #0000FF"/>
            """;
    private static final String THEME = """
            <StylePack id="fx">
              <Style target="Button" id="button">
                <Setter property="surface.shadow" value="1 3 4 #00000080"/>
                <Setter property="background.gradient" value="vertical #123456 #ABCDEF"/>
                <State name="HOVERED"><Setter property="surface.glow" value="5 #ABCDEF 1.5"/></State>
              </Style>
            </StylePack>""";
    private final DrawList list = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(list).pixelScale(1.5f);
    private final MutableRect bounds = new MutableRect(10, 10, 80, 20);

    private void paint(WidgetBase widget) {
        list.clear();
        widget.renderCached(context);
    }

    private DrawCommand gradient() {
        return list.commands().stream().filter(c -> c.type() == MESH).findFirst().orElseThrow();
    }

    @Test
    void xamlAndBamlPreserveRoundedGradientShadowAndGlowWithoutChangingLayout() {
        var original = Xaml.load(XML, Box.class);
        for (Box box : List.of(original, Xaml.load(Xaml.save(original), Box.class), (Box) Xaml.load(Xaml.saveBaml(original)))) {
            assertEquals(Shadow.parse("2 3 4 #00000080"), box.shadow());
            assertEquals(Glow.parse("6 #00FF0080"), box.glow());
            assertEquals(Gradient.parse("horizontal #FF0000 #0000FF"), box.backgroundGradient());
            box.arrange(bounds);
            paint(box);
            assertEquals(16, list.size());
            assertEquals(ROUNDED_RECT, list.commands().get(0).type());
            assertEquals(0f, list.commands().get(0).paint().color().g());
            assertEquals(1f, list.commands().get(6).paint().color().g());
            assertEquals(MESH, list.commands().get(15).type());
            var vertices = gradient().mesh().vertices();
            assertEquals(10f, vertices.get(0).x());
            assertEquals(16f, vertices.get(0).y());
            assertEquals(1f, vertices.get(0).color().r());
            assertEquals(90f, vertices.get(vertices.size() - 1).x());
            assertEquals(1f, vertices.get(vertices.size() - 1).color().b());
            assertEquals(80f, box.layoutBounds().width());
            assertTrue(new TransformHitTester().hitTest(box, 8, 19).isEmpty());
            assertSame(box, new TransformHitTester().hitTest(box, 12, 19).orElseThrow().widget());
        }
    }

    @Test
    void stylePackAndLocalNoneFollowTheSameCascadeAndReset() {
        var pack = StylePack.from(StylePackXml.toXmlString(StylePack.from(THEME)));
        var button = new Button();
        button.setUiContextInternal(new DefaultUIContext().theme(pack));
        button.arrange(bounds);
        paint(button);
        int idle = list.size();
        var vertices = gradient().mesh().vertices();
        assertEquals(10f, vertices.get(0).y());
        assertEquals(30f, vertices.get(vertices.size() - 1).y());
        button.previewStyleState(WidgetState.HOVERED);
        paint(button);
        assertTrue(list.size() > idle);
        assertEquals(Glow.parse("5 #ABCDEF 1.5"), button.explainStyle(GLOW, WidgetState.HOVERED).get(0).value());
        button.glow(Glow.NONE).shadow(Shadow.NONE).backgroundGradient(Gradient.NONE);
        paint(button);
        assertTrue(list.commands().stream().noneMatch(c -> c.type() == MESH));
        assertEquals(Glow.NONE, Xaml.load(Xaml.save(button), Button.class).glow());
        button.boxStyle(button.boxStyle().without(GLOW).without(SHADOW).without(BACKGROUND_GRADIENT));
        paint(button);
        assertTrue(list.size() > idle);
        button.backgroundVisible(false);
        paint(button);
        assertTrue(list.commands().stream().noneMatch(c -> c.type() == MESH || c.bounds().x() < bounds.x()));
    }

    @Test
    void paintOrderAndOpacitySurviveReplayWithoutMutatingTheMesh() {
        var box = Xaml.load(XML, Box.class);
        box.backgroundTexture(new SimpleTextureHandle("test:base", 8, 8));
        box.overlayTexture(new SimpleTextureHandle("test:overlay", 8, 8));
        box.borderVisible(true);
        box.transform().position().set(4, 3);
        box.opacity(0.5f);
        box.arrange(bounds);
        paint(box);
        DrawMesh original = gradient().mesh();
        assertEquals(0.5f, original.vertices().get(0).color().a());
        assertEquals(4f, gradient().transform().position().x());
        assertEquals(List.of("test:base", "test:overlay"), list.commands().stream().filter(c -> c.type() == TEXTURE)
                .map(c -> c.texture().id()).toList());
        int mesh = list.commands().indexOf(gradient());
        assertEquals(TEXTURE, list.commands().get(mesh + 1).type());
        assertTrue(list.commands().get(list.size() - 1).paint().isStroke());
        context.pushOpacity(0.5f);
        paint(box);
        assertEquals(0.25f, gradient().mesh().vertices().get(0).color().a());
        context.popOpacity();
        paint(box);
        assertSame(original, gradient().mesh());
        assertEquals(0.5f, original.vertices().get(0).color().a());
        box.backgroundShader(ShaderHandle.resource("test:shader"));
        paint(box);
        assertTrue(list.commands().stream().anyMatch(c -> c.type() == SHADER));
        assertEquals(PUSH_CLIP, list.commands().get(list.commands().indexOf(gradient()) + 1).type());
    }

    @Test
    void cullingKeepsTheVisibleShadowAndTickButNeverExtendsPointerInput() {
        var parent = new Box();
        var box = Xaml.load(XML.replace("#00FF0080", "#00FF0080 1"), Box.class);
        parent.addChild(box);
        parent.arrange(new MutableRect(0, 0, 200, 100));
        box.arrange(bounds);
        var clip = new MutableRect(93, 10, 5, 5);
        var previous = PanelChildren.pushRenderCullBounds(clip);
        var tick = PanelChildren.pushTickCullBounds(clip);
        try {
            paint(parent);
            assertNotNull(gradient());
            box.clearInvalidation(InvalidationFlags.ALL);
            parent.tick(new FrameContext(1, 0.25f, 0, FramePhase.ANIMATION));
            assertTrue(InvalidationFlags.has(box.invalidationFlags(), InvalidationFlags.VISUAL));
            box.glow(null).shadow(null);
            paint(parent);
            assertEquals(0, list.size());
            parent.localStyle("Box", new MutableStyle().put(SHADOW, Shadow.parse("8 0 2 #445566")));
            paint(parent);
            assertNotNull(gradient());
        } finally {
            PanelChildren.restoreRenderCullBounds(previous);
            PanelChildren.restoreTickCullBounds(tick);
        }
    }

    @Test
    void initiallyCulledChildPicksUpParentShadowWithoutAnInitialPaint() {
        var parent = new Box();
        var box = new Box();
        parent.addChild(box);
        parent.setUiContextInternal(new DefaultUIContext().theme(StylePack.create("empty")));
        parent.arrange(new MutableRect(0, 0, 200, 100));
        box.arrange(bounds);
        var previous = PanelChildren.pushRenderCullBounds(new MutableRect(94, 10, 5, 5));
        try {
            paint(parent);
            paint(parent);
            assertEquals(0, box.renderCacheRebuilds());
            parent.localStyle("Box", new MutableStyle().put(SHADOW, Shadow.parse("8 0 2 #445566")));
            paint(parent);
            assertEquals(1, box.renderCacheRebuilds());
            assertTrue(list.commands().stream().anyMatch(c -> c.bounds().x() > bounds.x()));
        } finally {
            PanelChildren.restoreRenderCullBounds(previous);
        }
    }

    @Test
    void pulseInvalidatesOnlyVisualsAndReturnsToCachedReplayWhenStopped() {
        var box = new Box().glow(Glow.parse("6 #00FF0080 1"));
        box.arrange(bounds);
        var frame = new FrameContext(1, 0.25f, 0, FramePhase.ANIMATION);
        paint(box);
        float peak = list.commands().get(0).paint().color().a();
        box.clearInvalidation(InvalidationFlags.ALL);
        box.tick(frame);
        assertEquals(InvalidationFlags.VISUAL, box.invalidationFlags());
        paint(box);
        assertTrue(list.commands().get(0).paint().color().a() < peak);
        box.glow(Glow.parse("6 #00FF0080"));
        paint(box);
        box.clearInvalidation(InvalidationFlags.ALL);
        box.resetRenderCacheStats();
        box.tick(frame);
        assertEquals(InvalidationFlags.NONE, box.invalidationFlags());
        paint(box);
        assertEquals(1, box.renderCacheHits());
    }

    @Test
    void examplePacksKeepGradientsAlignedWithTheSliderFill() {
        var ui = new DefaultUIContext();
        var slider = Xaml.load("<Slider min='0' max='100' value='25'/>", Slider.class);
        slider.setUiContextInternal(ui);
        for (String name : List.of("aurora", "sunset")) {
            var pack = StylePack.from(Xaml.readResource("templates/" + name + ".xml"));
            ui.theme(StylePack.from(StylePackXml.toXmlString(pack)));
            slider.orientation(Orientation.HORIZONTAL).value(25);
            slider.arrange(bounds);
            paint(slider);
            assertEquals(20f, gradient().bounds().width());
            slider.value(75);
            paint(slider);
            assertEquals(60f, gradient().bounds().width());
            slider.orientation(Orientation.VERTICAL);
            slider.arrange(new MutableRect(10, 10, 20, 80));
            paint(slider);
            assertEquals(60f, gradient().bounds().height());
            assertEquals(30f, gradient().bounds().y());
        }
    }

    @Test
    void transparentGradientReplacesTheFillAndNoneSuppressesAllEffects() {
        var box = Xaml.load("<Box background='#FF0000' backgroundGradient='horizontal #00000000 #00000000'/>", Box.class);
        box.arrange(bounds);
        paint(box);
        assertTrue(list.commands().stream().allMatch(c -> c.paint().color().a() == 0));
        box.glow(Glow.parse("6 #FF0000 1")).shadow(Shadow.parse("1 1 3 #00000080"));
        box.backgroundKind(BackgroundKind.NONE);
        paint(box);
        assertEquals(0, list.size());
        box.clearInvalidation(InvalidationFlags.ALL);
        box.tick(new FrameContext(1, 0.25f, 0, FramePhase.ANIMATION));
        assertEquals(InvalidationFlags.NONE, box.invalidationFlags());
    }

    @Test
    void invalidValuesReportErrorsAndZeroSizedFillHasNoHalo() {
        for (String bad : List.of("-1 #FF0000", "NaN #FF0000", "12 #000000 -1", "1 bad", "1 #-10000")) {
            assertThrows(XamlLoadException.class, () -> Xaml.load("<Box glow='" + bad + "'/>"));
            assertFalse(StylePackXml.parseEditor(THEME.replace("5 #ABCDEF 1.5", bad)).valid());
        }
        var transparent = Gradient.parse("horizontal #00000000 #00000000");
        assertNotEquals(Gradient.NONE, transparent);
        assertEquals(transparent, Gradient.parse(transparent.format()));
        assertThrows(IllegalArgumentException.class, () -> Gradient.parse("diagonal #000000 #FFFFFF"));
        assertThrows(IllegalArgumentException.class, () -> Shadow.parse("0 Infinity 1 #FFFFFF"));
        var box = Xaml.load(XML, Box.class);
        box.arrange(new MutableRect(0, 0, 0, 8));
        paint(box);
        assertTrue(list.commands().stream().noneMatch(c -> c.bounds().width() > 0 || c.type() == MESH));
    }
}
