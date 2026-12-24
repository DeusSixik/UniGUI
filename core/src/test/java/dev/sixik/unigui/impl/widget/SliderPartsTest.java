package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.event.PointerEnteredEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class SliderPartsTest {
    private static final String PACK = """
            <StylePack id="shop">
              <Style id="range" target="Slider">
                <Part name="Track"><Setter property="thickness" value="6"/></Part>
                <Part name="Fill"><Setter property="color" value="#00FF00"/></Part>
                <Part name="Thumb">
                  <Setter property="color" value="#FF0000"/>
                  <Setter property="thickness" value="14"/>
                  <State name="HOVERED"><Setter property="radius" value="3"/></State>
                  <State name="HOVERED+PRESSED"><Setter property="radius" value="5"/></State>
                </Part>
              </Style>
            </StylePack>""";

    @Test
    void schemaAndStylePackShareTheSamePartKeys() {
        var type = Schema.builtIns().type("Slider").orElseThrow();
        var registry = StyleKeyRegistry.builtIns();
        assertEquals(StylePart.SLIDER, type.styleParts());
        assertEquals(type.styleParts(), List.copyOf(registry.parts("Slider")));
        for (var part : type.styleParts()) {
            for (var property : part.properties()) {
                assertTrue(type.property(property.attribute()).orElseThrow().writable());
                assertTrue(registry.descriptor(property.key()).isPresent());
            }
        }
    }

    @Test
    void nestedRulesRoundTripAndPaintTheThreePartsWithoutChangingTheValue() {
        var xml = StylePackXml.toXmlString(StylePack.from(PACK).copy());
        assertTrue(xml.contains("<Part name=\"Thumb\">"), xml);
        var slider = new Slider().value(0.5f);
        slider.setUiContextInternal(new DefaultUIContext().theme(StylePack.from(xml)));
        slider.measure(new LayoutContext(100, 18));
        slider.arrange(new MutableRect(0, 0, 100, 18));
        var list = new DrawList();
        var context = new DefaultRenderContext(list);
        for (var state : List.of(NORMAL, HOVERED, PRESSED.and(HOVERED), DISABLED)) {
            slider.previewStyleState(state);
            list.clear();
            slider.render(context);
            assertEquals(3, list.size());
            assertEquals(6, list.commands().get(0).bounds().height());
            assertEquals(1f, list.commands().get(1).paint().color().g());
            var thumb = list.commands().get(2);
            assertEquals(14, thumb.bounds().width());
            assertEquals(0f, thumb.paint().color().b());
            assertEquals(state == NORMAL || state == DISABLED ? 2 : state == HOVERED ? 3 : 5, thumb.radius());
            assertEquals(0.5f, slider.value());
            assertTrue(slider.enabled());
            assertFalse(slider.dragging());
        }
        assertThrows(IllegalArgumentException.class, () -> slider.previewStyleState(CHECKED));
        slider.previewStyleState(null);
        assertSame(NORMAL, slider.activeState());
    }

    @Test
    void traceFollowsScopeAndOnlyTheChosenSliderChanges() {
        var parent = new VBox();
        var first = new Slider();
        var second = new Slider();
        parent.setUiContextInternal(new DefaultUIContext().theme(StylePack.from(PACK)));
        parent.addChild(first);
        parent.addChild(second);
        parent.applyQueuedMutations();
        var green = MutableColor.fromHex("#00FF00");
        var blue = MutableColor.fromHex("#0000FF");
        parent.localStyle("*", new MutableStyle().put(THUMB_COLOR, green));
        parent.localStyle("Slider", new MutableStyle().put(THUMB_COLOR, blue));
        assertSame(blue, first.renderedKnobColor());
        first.styleScope(true);
        assertEquals(1f, first.renderedKnobColor().r());
        assertEquals("Theme range", first.explainStyle(THUMB_COLOR, NORMAL).get(0).layer());
        first.styleScope(false);
        first.knobColor().set(green);
        first.style(style -> style.put(THUMB_COLOR, HOVERED, blue));
        first.previewStyleState(HOVERED);
        var chain = first.explainStyle(THUMB_COLOR, HOVERED);
        assertEquals(List.of("Inline", "Instance", "Parent Slider", "Parent *", "Theme range"),
                chain.stream().map(WidgetBase.StyleSource::layer).toList());
        assertSame(first.renderedKnobColor(), chain.get(0).value());
        assertSame(HOVERED, chain.get(0).rule());
        first.style(style -> style.remove(THUMB_COLOR, HOVERED));
        assertEquals(1f, first.renderedKnobColor().g());
        assertSame(blue, second.renderedKnobColor());
    }

    @Test
    void xamlAndBamlRetainLocalMetricsAndColors() {
        var original = Xaml.load("<Slider trackThickness='3' thumbRadius='4' thumbThickness='16' knobColor='#0000FF'/>");
        for (var widget : List.of(original, Xaml.load(Xaml.save(original)), Xaml.load(Xaml.saveBaml(original)))) {
            Slider slider = (Slider) widget;
            slider.setUiContextInternal(new DefaultUIContext().theme(StylePack.from(PACK)));
            assertEquals(3f, slider.trackThickness());
            assertEquals(4f, slider.thumbRadius());
            assertEquals(16f, slider.thumbThickness());
            assertEquals(1f, slider.renderedKnobColor().b());
            assertEquals(4f, slider.explainStyle(THUMB_RADIUS, HOVERED).get(0).value());
            slider.thumbRadius(null);
            assertEquals(3f, slider.explainStyle(THUMB_RADIUS, HOVERED).get(0).value());
        }
    }

    @Test
    void replacingThePackAndClearingALocalValueKeepsTheControlAndEvents() {
        var slider = new Slider().value(0.4f);
        var ui = new DefaultUIContext().theme(StylePack.from(PACK));
        slider.setUiContextInternal(ui);
        int[] changes = {0};
        slider.onValueChanged(event -> changes[0]++);
        slider.thumbRadius(7f);
        slider.previewStyleState(HOVERED);
        var replacement = StylePackXml.parse(StylePackXml.toXmlString(
                StylePack.from(PACK.replace("value=\"3\"", "value=\"6\""))));
        ui.theme(replacement, slider);
        assertEquals(7f, slider.explainStyle(THUMB_RADIUS, slider.activeState()).get(0).value());
        slider.thumbRadius(null);
        assertEquals(6f, slider.explainStyle(THUMB_RADIUS, slider.activeState()).get(0).value());
        slider.previewStyleState(null);
        assertEquals(0.4f, slider.value());
        assertEquals(0, changes[0]);
    }

    @Test
    void flatAndPartSettersUseOneKeyAndLastDeclarationWins() {
        var style = StylePackXml.parseStyle("""
                <Style target="Slider">
                  <Setter property="thumb.radius" value="9"/>
                  <Part name="Thumb"><Setter property="radius" value="4"/></Part>
                </Style>""");
        assertEquals(4f, style.get(THUMB_RADIUS, NORMAL, -1f));
        assertEquals(1, style.values(NORMAL).size());
        var javaStyle = new MutableStyle().putPart(StylePart.SLIDER_THUMB, "radius", NORMAL, 4f);
        assertEquals(style.values(), javaStyle.values());
        assertThrows(IllegalArgumentException.class, () ->
                javaStyle.putPart(StylePart.SLIDER_THUMB, "radius", NORMAL, "wrong"));
        assertThrows(IllegalArgumentException.class, () ->
                javaStyle.putPart(StylePart.SLIDER_FILL, "color", CHECKED, MutableColor.fromHex("#000000")));
    }

    @Test
    void capturedPointerAndPreviewSelectTheSameRule() {
        var slider = new Slider();
        var ui = new DefaultUIContext().theme(StylePack.from(PACK));
        slider.setUiContextInternal(ui);
        slider.arrange(new MutableRect(0, 0, 100, 18));
        slider.handle(new PointerEnteredEvent(slider, 20, 9, 20, 9, 7));
        slider.handle(new PointerPressedEvent(slider, 20, 9, 20, 9, 7, PointerButton.PRIMARY));
        var state = slider.activeState();
        assertTrue(slider.dragging());
        assertTrue(state.contains(PRESSED.and(HOVERED)));
        var rule = slider.explainStyle(THUMB_RADIUS, state).get(0);
        assertEquals(5f, rule.value());
        assertEquals(PRESSED.and(HOVERED), rule.rule());
        slider.handle(new PointerReleasedEvent(slider, 130, 9, 130, 9, 7, PointerButton.PRIMARY));
        assertFalse(slider.dragging());
        slider.previewStyleState(state);
        assertEquals(rule, slider.explainStyle(THUMB_RADIUS, slider.activeState()).get(0));
        assertFalse(slider.dragging());
        assertEquals(1f, slider.value());
        slider.previewStyleState(null);
        assertFalse(slider.activeState().contains(PRESSED));
    }

    @Test
    void externalTypesCanRegisterPartsWithoutChangingTheBuiltInSchema() {
        var custom = new StylePart("Meter", "Gauge", List.of(NORMAL),
                List.of(new StylePart.Property("size", THUMB_THICKNESS, "width")));
        var registry = StyleKeyRegistry.builtIns().registerParts(List.of(custom));
        var pack = StylePackXml.parse("""
                <StylePack><Style target="Meter" id="m">
                  <Part name="Gauge"><Setter property="size" value="12"/></Part>
                </Style></StylePack>""", registry);
        assertEquals(12f, pack.styleFor("Meter").get(THUMB_THICKNESS, NORMAL, 0f));
        assertTrue(StylePackXml.toXmlString(pack, registry).contains("name=\"Gauge\""));
        assertTrue(StyleKeyRegistry.builtIns().parts("Meter").isEmpty());
    }

    @Test
    void invalidPartNamesKeysAndStatesGiveLocatedErrors() {
        for (String xml : List.of(PACK.replace("Thumb", "Handle"), PACK.replace("radius", "speed"),
                PACK.replace("HOVERED", "CHECKED"), PACK.replace("target=\"Slider\"", ""))) {
            var error = StylePackXml.parseEditor(xml, StyleKeyRegistry.builtIns(), "shop.xml").firstDiagnostic().orElseThrow();
            assertTrue(error.hasLocation());
            assertTrue(error.message().startsWith("shop.xml: "));
            assertTrue(error.message().contains("Slider") || error.message().contains("target"), error.message());
        }
    }
}
