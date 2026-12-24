package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static dev.sixik.unigui.impl.widget.StyleTrace.Reason.*;
import static org.junit.jupiter.api.Assertions.*;

class StyleTraceTest {
    @Test
    void stateSpecificityIsLocalToEachLayerAndNormalRemainsARealDeclaration() {
        var slider = new Slider();
        var both = HOVERED.and(PRESSED);
        var lower = new MutableStyle().put(THUMB_RADIUS, both, 8f);
        var upper = new MutableStyle().put(THUMB_RADIUS, 1f).put(THUMB_RADIUS, PRESSED, 2f)
                .put(THUMB_RADIUS, HOVERED, 3f).put(THUMB_RADIUS, DISABLED, 4f);
        slider.localStyle("Slider", ResolvedStyle.of(List.of(lower, upper)));
        var trace = slider.traceStyle(THUMB_RADIUS, both);
        assertEquals(slider.explainStyle(THUMB_RADIUS, both), trace.sources());
        assertEquals(List.of(2f, 8f), trace.sources().stream().filter(source -> source.layer().equals("Local Slider"))
                .map(WidgetBase.StyleSource::value).toList());
        assertEquals(PRESSED, trace.sources().get(0).rule());
        assertTrue(trace.skipped().stream().anyMatch(s -> s.reason() == LESS_SPECIFIC && s.source().rule() == NORMAL));
        assertTrue(trace.skipped().stream().anyMatch(s -> s.reason() == STATE_ORDER && s.source().rule() == HOVERED));
        assertTrue(trace.skipped().stream().anyMatch(s -> s.reason() == STATE && s.source().rule() == DISABLED));
        upper.put(THUMB_RADIUS, both, 5f);
        assertEquals(5f, slider.traceStyle(THUMB_RADIUS, both).sources().get(0).value());
        assertEquals(1f, slider.traceStyle(THUMB_RADIUS, null).sources().get(0).value());
        assertEquals(2f, trace.sources().get(0).value());
    }

    @Test
    void themeSelectorsScopeAndNearestWildcardAgreeWithRendering() {
        var pack = StylePack.from("""
                <StylePack id="shop">
                  <Style id="base" target="Slider"><Part name="Thumb"><Setter property="color" value="#010203"/></Part></Style>
                  <Style id="sale" class="promo" target="Slider"><Part name="Thumb"><Setter property="color" value="#112233"/></Part></Style>
                  <Style id="dark" widgetId="custom" target="Slider"><Part name="Thumb"><Setter property="color" value="#334455"/></Part></Style>
                </StylePack>""");
        var root = new VBox();
        var group = new VBox();
        var slider = new Slider();
        root.setUiContextInternal(new DefaultUIContext().theme(pack));
        root.addChild(group);
        root.applyQueuedMutations();
        group.addChild(slider);
        group.applyQueuedMutations();
        root.localStyle("Slider", new MutableStyle().put(THUMB_COLOR, HOVERED, MutableColor.fromHex("#FF0000")));
        group.localStyle("*", new MutableStyle().put(THUMB_COLOR, MutableColor.fromHex("#00FF00")));
        group.id("section");
        group.styleScope(true);
        slider.previewStyleState(HOVERED);
        var trace = slider.traceStyle(THUMB_COLOR, HOVERED);
        assertSame(slider.renderedKnobColor(), trace.sources().get(0).value());
        assertEquals("Parent *", trace.sources().get(0).layer());
        assertTrue(trace.skipped().stream().anyMatch(s -> s.reason() == SCOPE && s.condition().equals("section")));
        assertTrue(trace.skipped().stream().anyMatch(s -> s.reason() == CLASS && s.condition().equals("promo")));
        assertTrue(trace.skipped().stream().anyMatch(s -> s.reason() == STYLE_ID && s.condition().equals("custom")));
        group.localStyle("*", null);
        assertEquals("#010203", new MutableColor().set(slider.renderedKnobColor()).toHexString(false));
        slider.addStyleClass("PROMO");
        assertEquals("#112233", new MutableColor().set(slider.renderedKnobColor()).toHexString(false));
        slider.styleId("custom");
        assertEquals("#334455", new MutableColor().set(slider.renderedKnobColor()).toHexString(false));
        slider.styleId("sale");
        assertEquals("Theme sale", slider.traceStyle(THUMB_COLOR, HOVERED).sources().get(0).layer());
        group.styleScope(false);
        assertEquals("#FF0000", new MutableColor().set(slider.renderedKnobColor()).toHexString(false));
    }

    @Test
    void bothClassAttributesSelectThemePartsAfterRoundTrip() {
        var pack = StylePack.from("""
                <StylePack id="shop">
                  <Style id="sale" class="promo" target="Slider"><Part name="Thumb"><Setter property="color" value="#112233"/></Part></Style>
                </StylePack>""");
        for (String attribute : List.of("class", "styleClass")) {
            var original = (Slider) Xaml.load("<Slider " + attribute + "='large promo'/>");
            for (var slider : List.of(original, (Slider) Xaml.load(Xaml.save(original)),
                    (Slider) Xaml.load(Xaml.saveBaml(original)))) {
                slider.setUiContextInternal(new DefaultUIContext().theme(pack));
                assertEquals(List.of("large", "promo"), slider.styleClasses(), attribute);
                assertEquals("Theme sale", slider.traceStyle(THUMB_COLOR, NORMAL).sources().get(0).layer());
                assertEquals("#112233", new MutableColor().set(slider.renderedKnobColor()).toHexString(false));
            }
        }
    }

    @Test
    void allBuiltInPartsAcceptTypedBindingsIncludingActiveVariants() {
        int count = 0;
        for (var type : Schema.builtIns().types()) {
            if (type.styleParts().isEmpty()) continue;
            count++;
            for (var part : type.styleParts()) {
                for (var property : part.properties()) {
                    for (String attribute : property.attributes()) {
                        var info = type.property(attribute).orElseThrow();
                        assertEquals(info.valueType(), info.bindingType(), type.name() + "." + attribute);
                        boolean metrics = part.name().equals("Label") && (attribute.equals("font") || attribute.equals("fontSize"));
                        assertEquals(metrics, StyleKeys.affectsLayout(property.key()), property.key().id());
                    }
                }
            }
        }
        assertEquals(13, count);
    }

    @Test
    void withoutRemovesOnlyTheLocalDeclarationAndNeverInheritsParentSurfaceOrInlineStyle() {
        var parent = new VBox();
        var button = new Button();
        parent.addChild(button);
        parent.applyQueuedMutations();
        parent.boxStyle(BoxStyle.EMPTY.copyWith(BACKGROUND_VISIBLE, false));
        parent.style(s -> s.put(BACKGROUND_VISIBLE, false));
        parent.localStyle("Button", new MutableStyle().put(BACKGROUND_VISIBLE, true));
        var local = BoxStyle.EMPTY.copyWith(BACKGROUND_VISIBLE, false).copyWith(BORDER_WIDTH, 0f);
        button.boxStyle(local);
        assertEquals(false, button.traceStyle(BACKGROUND_VISIBLE, HOVERED).sources().get(0).value());
        button.boxStyle(button.boxStyle().without(BACKGROUND_VISIBLE));
        var trace = button.traceStyle(BACKGROUND_VISIBLE, HOVERED);
        assertEquals("Parent Button", trace.sources().get(0).layer());
        assertEquals(true, trace.sources().get(0).value());
        assertEquals(0f, button.traceStyle(BORDER_WIDTH, HOVERED).sources().get(0).value());
        assertEquals(false, local.get(BACKGROUND_VISIBLE, NORMAL, true));
        parent.localStyle("Button", null);
        assertTrue(button.traceStyle(BACKGROUND_VISIBLE, NORMAL).sources().stream().noneMatch(s -> s.owner() == parent));
    }
}
