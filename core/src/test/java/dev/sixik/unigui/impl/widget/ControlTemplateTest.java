package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.style.MutableStyle;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.api.style.StylePackXml;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.input.TransformHitTester;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.load.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ControlTemplateTest {
    private static final String VISUAL = """
            <ControlTemplate Target="Slider">
              <StackPanel>
                <Box Part="Track" height="6" background="#223344"/>
                <Box Part="Fill" height="4" background="#00CC88"/>
                <Box Part="Thumb" width="32" height="20" background="#ED8800">
                  <Label id="amount" text="{TemplateBinding value}"/>
                </Box>
              </StackPanel>
            </ControlTemplate>""";
    private static final String LOCAL = "<Slider min='0' max='100' value='25' step='5'><Slider.Template>"
            + VISUAL + "</Slider.Template></Slider>";
    private final DrawList list = new DrawList();
    private final DefaultRenderContext draw = new DefaultRenderContext(list);

    private static StylePack pack(String visual) {
        return StylePack.from("<StylePack id='store'>" + visual + "</StylePack>");
    }

    private static Widget part(Slider slider, int index) {
        return slider.children().get(0).children().get(index);
    }

    private static Label label(Slider slider) {
        return (Label) part(slider, 2).children().get(0);
    }

    private void paint(Slider slider) {
        list.clear();
        slider.renderCached(draw);
    }

    private long count(String hex) {
        return list.commands().stream().filter(c -> c.paint() != null && c.paint().color() != null
                && hex.equals(c.paint().color().toHexString(false))).count();
    }

    private static void layout(Slider slider) {
        slider.measure(new LayoutContext(200, 32));
        slider.arrange(new MutableRect(10, 20, 200, 32));
    }

    @Test
    void localTemplateRoundTripsWithPrivateNamesAndKeepsInputOnTheOwner() {
        var validation = new DocumentValidator(Xaml.defaultSchema()).validate("<VBox>" + LOCAL + LOCAL + "</VBox>");
        assertTrue(validation.valid(), validation.diagnostics().toString());
        var original = Xaml.load(LOCAL, Slider.class);
        for (var slider : List.of(original, (Slider) Xaml.load(Xaml.save(original)),
                (Slider) Xaml.load(Xaml.saveBaml(original)))) {
            var ui = new DefaultUIContext();
            slider.setUiContextInternal(ui);
            layout(slider);
            paint(slider);
            assertEquals(1, count("#ED8800"));
            assertEquals(1, count("#223344"));
            assertEquals(1, count("#00CC88"));
            assertEquals(6f, part(slider, 0).layoutBounds().height());
            assertEquals(50f, part(slider, 1).layoutBounds().width());
            assertEquals(44f, part(slider, 2).layoutBounds().x());
            assertEquals("25", label(slider).text());
            assertSame(slider, new TransformHitTester().hitTest(slider, 60, 36).orElseThrow().widget());
            var changes = new AtomicInteger();
            slider.onValueChanged(event -> changes.incrementAndGet());
            slider.handle(new PointerPressedEvent(slider, 60, 36, 50, 16, 1, PointerButton.PRIMARY));
            slider.handle(new PointerMovedEvent(slider, 110, 36, 100, 16, 1));
            assertEquals("50", label(slider).text());
            slider.handle(new PointerReleasedEvent(slider, 110, 36, 100, 16, 1, PointerButton.PRIMARY));
            assertEquals(1, changes.get());
            assertTrue(ui.focusManager().isFocused(slider));
            slider.handle(new KeyPressedEvent(slider, KeyCodes.RIGHT, 0, 0));
            assertEquals(55f, slider.value());
            assertEquals(2, changes.get());
            paint(slider);
            assertEquals(104f, part(slider, 2).layoutBounds().x());
            assertTrue(Xaml.save(slider).contains("{TemplateBinding value}"));
        }
    }

    @Test
    void theTwoExamplePacksKeepTheSameTwoWaySliderAndKeyboardStep() {
        var data = XamlBindingContext.empty();
        var number = data.mutable("quantity", Float.class, 65f);
        try (var screen = Xaml.loadScreen("<Slider max='100' step='5' value='{Binding Path=quantity, Mode=TwoWay}'/>",
                LoadOptions.DEFAULT.bindingContext(data))) {
            var slider = (Slider) screen.root();
            var ui = new DefaultUIContext();
            slider.setUiContextInternal(ui);
            ui.focusManager().requestFocus(slider);
            var events = new AtomicInteger();
            slider.onValueChanged(event -> events.incrementAndGet());
            layout(slider);
            paint(slider);
            ui.theme(StylePack.from(Xaml.readResource("templates/mint.xml")));
            paint(slider);
            assertEquals(1, count("#DCFFF8"));
            assertEquals("65", label(slider).text());
            slider.handle(new KeyPressedEvent(slider, KeyCodes.RIGHT, 0, 0));
            assertEquals("70", label(slider).text());
            assertEquals(70f, number.get());
            ui.theme(StylePack.from(Xaml.readResource("templates/ember.xml")));
            paint(slider);
            assertEquals(1, count("#FFE6B1"));
            assertEquals(0, count("#DCFFF8"));
            assertEquals(70f, slider.value());
            for (int i = 0; i < 10; i++) {
                String name = (i & 1) == 0 ? "mint" : "ember";
                ui.theme(StylePack.from(Xaml.readResource("templates/" + name + ".xml")));
                paint(slider);
                assertTrue(ui.focusManager().isFocused(slider));
            }
            assertEquals(1, events.get());
            slider.handle(new KeyPressedEvent(slider, KeyCodes.LEFT, 0, 0));
            assertEquals(65f, number.get());
            assertEquals(2, events.get());
        }
    }

    @Test
    void stylePackRoundTripSwitchesTreesWithoutChangingTheModel() {
        var first = StylePack.from(StylePackXml.toXmlString(pack(VISUAL).copy()));
        var second = pack(VISUAL.replace("#ED8800", "#0055BB"));
        var ui = new DefaultUIContext().theme(first);
        var slider = new Slider().range(0, 100).value(25);
        var sibling = new Slider().range(0, 100).value(70);
        slider.setUiContextInternal(ui);
        sibling.setUiContextInternal(ui);
        layout(slider);
        paint(slider);
        assertNull(slider.templateProblem());
        assertEquals(1, count("#ED8800"));
        assertNotSame(label(slider), label(sibling));
        assertEquals("70", label(sibling).text());
        var old = slider.children().get(0);
        assertFalse(Xaml.save(slider).contains("StackPanel"));
        var changes = new AtomicInteger();
        slider.onValueChanged(event -> changes.incrementAndGet());
        slider.handle(new PointerPressedEvent(slider, 60, 36, 50, 16, 7, PointerButton.PRIMARY));
        assertTrue(slider.dragging());
        ui.theme(second);
        paint(slider);
        assertFalse(slider.dragging());
        assertNull(ui.capturedPointer(7));
        assertTrue(ui.focusManager().isFocused(slider));
        assertNull(old.parent());
        assertEquals(25f, slider.value());
        assertEquals(0, changes.get());
        assertEquals(1, count("#0055BB"));
        slider.renderer((scope, owner) -> {});
        paint(slider);
        assertEquals(0, list.size());
        slider.renderer(null);
        ui.theme(null);
        paint(slider);
        assertTrue(slider.children().isEmpty());
        assertEquals(3, list.size());
    }

    @Test
    void verticalFillAndThumbShareThePointerAxisAndReachBothEnds() {
        var slider = Xaml.load(LOCAL, Slider.class).orientation(Orientation.VERTICAL);
        slider.arrange(new MutableRect(0, 10, 40, 200));
        for (float value : new float[]{0, 40, 100}) {
            slider.value(value);
            paint(slider);
            assertEquals(200 - 2 * value, part(slider, 2).layoutBounds().y());
            assertEquals(2 * value, part(slider, 1).layoutBounds().height());
            assertEquals(210 - 2 * value, part(slider, 1).layoutBounds().y());
        }
    }

    @Test
    void ownerBindingAndDataBindingHaveSeparateLifetimes() {
        var data = XamlBindingContext.empty();
        var number = data.mutable("quantity", Float.class, 15f);
        var title = data.mutable("title", String.class, "before");
        var xml = LOCAL.replace("value='25'", "value='{Binding Path=quantity, Mode=TwoWay}'")
                .replace("</StackPanel>", "<Label text='{Binding title}'/></StackPanel>");
        var screen = Xaml.loadScreen(xml, LoadOptions.DEFAULT.bindingContext(data));
        var slider = (Slider) screen.root();
        var amount = label(slider);
        var caption = (Label) part(slider, 3);
        assertEquals("15", amount.text());
        slider.value(20);
        assertEquals(20f, number.get());
        number.set(35f);
        assertEquals("35", amount.text());
        title.set("current");
        assertEquals("current", caption.text());
        screen.close();
        assertTrue(slider.children().isEmpty());
        title.set("after");
        assertEquals("current", caption.text());
        assertEquals(35f, slider.value());
        slider.dispose();
    }

    @Test
    void localTemplatePrecedesThePackAndItsLayersInheritClipOpacityAndTransformExactlyOnce() {
        var foreground = new AtomicInteger();
        var slider = new Slider() {
            @Override protected boolean clipsPaint() { return true; }
            @Override protected void paintForeground(DrawScope scope, boolean custom) {
                foreground.incrementAndGet();
            }
        };
        slider.template(new XamlLoader(Xaml.defaultSchema(), null).sliderTemplate(SliderTemplate.parse(VISUAL)));
        slider.setUiContextInternal(new DefaultUIContext().theme(pack(VISUAL.replace("#ED8800", "#0055BB"))));
        slider.opacity(0.5f);
        slider.transform().position().set(7, 8);
        layout(slider);
        paint(slider);
        assertEquals(1, foreground.get());
        assertEquals(1, count("#ED8800"));
        assertEquals(0, count("#0055BB"));
        assertEquals(DrawCommandType.PUSH_CLIP, list.commands().get(0).type());
        assertEquals(DrawCommandType.POP_CLIP, list.commands().get(list.size() - 1).type());
        var thumb = list.commands().stream().filter(c -> c.paint() != null && c.paint().color() != null
                && c.paint().color().toHexString(false).equals("#ED8800")).findFirst().orElseThrow();
        assertEquals(0.5f, thumb.paint().color().a(), 0.005f);
        assertEquals(1, thumb.transformStack().stream().filter(layer -> layer.transform().position().x() == 7).count());
        assertEquals(1f, draw.opacityMultiplier());
        slider.template(null);
        paint(slider);
        assertEquals(1, count("#0055BB"));
        assertEquals(2, foreground.get());
    }

    @Test
    void swappingThemesUnsubscribesTheOldVisualAndResolvesHostBindingsInTheNewOne() {
        var data = XamlBindingContext.empty();
        var title = data.mutable("title", String.class, "before");
        var screen = Xaml.loadScreen("<Slider/>", LoadOptions.DEFAULT.bindingContext(data));
        var slider = (Slider) screen.root();
        var pack = pack(VISUAL.replace("TemplateBinding value", "Binding title"));
        var ui = new DefaultUIContext().theme(pack);
        slider.setUiContextInternal(ui);
        var first = label(slider);
        assertEquals("before", first.text());
        pack.sliderTemplate(SliderTemplate.parse(VISUAL.replace("TemplateBinding value", "Binding title")));
        layout(slider);
        title.set("after");
        assertEquals("before", first.text());
        assertEquals("after", label(slider).text());
        screen.close();
    }

    @Test
    void itemAndOwnerResolveIndependentlyInsideVirtualRows() {
        var data = XamlBindingContext.empty().list("rows", List.of("Apple", "Orange"));
        var view = Xaml.load("""
                <VirtualListView items="{Binding rows}" itemHeight="24" overscan="0">
                  <VirtualListView.ItemTemplate>
                    <Slider min="0" max="100" value="25"/>
                  </VirtualListView.ItemTemplate>
                </VirtualListView>""", VirtualListView.class, LoadOptions.DEFAULT.bindingContext(data));
        var theme = pack(VISUAL.replace("</StackPanel>", "<Label text='{Item}'/></StackPanel>"));
        view.setUiContextInternal(new DefaultUIContext().theme(theme));
        view.arrange(new MutableRect(0, 0, 200, 60));
        var sliders = view.children().stream().filter(TemplateItem.class::isInstance)
                .map(row -> (Slider) row.children().get(0)).toList();
        assertEquals(2, sliders.size());
        assertEquals(List.of("Apple", "Orange"), sliders.stream().map(row -> ((Label) part(row, 3)).text()).sorted().toList());
        sliders.get(0).value(42);
        assertEquals("42", label(sliders.get(0)).text());
        assertEquals("25", label(sliders.get(1)).text());
        view.dispose();
    }

    @Test
    void automaticSizesFollowOwnerStateAndLocalResetsWithoutResizingTheSlider() {
        var xml = LOCAL.replace("height=\"6\"", "").replace("width=\"32\"", "");
        var slider = Xaml.load(xml, Slider.class);
        var pack = pack(VISUAL);
        slider.setUiContextInternal(new DefaultUIContext().theme(pack));
        var metrics = new MutableStyle();
        var hovered = WidgetState.HOVERED;
        metrics.put(StyleKeys.THUMB_THICKNESS, hovered, 23f);
        slider.localStyle("Slider", metrics);
        layout(slider);
        slider.previewStyleState(hovered);
        paint(slider);
        assertEquals(23f, part(slider, 2).layoutBounds().width());
        slider.thumbThickness(15f).trackThickness(7f);
        paint(slider);
        assertEquals(15f, part(slider, 2).layoutBounds().width());
        assertEquals(7f, part(slider, 0).layoutBounds().height());
        slider.thumbThickness(null).trackThickness(null);
        metrics.put(StyleKeys.THUMB_THICKNESS, hovered, 19f);
        paint(slider);
        assertEquals(19f, part(slider, 2).layoutBounds().width());
        assertEquals(200f, slider.layoutBounds().width());
    }

    @Test
    void optionalFillAndDifferentBindingTargetsAreSupported() {
        var template = VISUAL.replace("Part=\"Fill\"", "").replace("TemplateBinding value", "TemplateBinding min")
                .replace("</StackPanel>", "<Label text='{TemplateBinding max}'/><Label text='{TemplateBinding enabled}'/></StackPanel>");
        var slider = Xaml.load(LOCAL.replace(VISUAL, template), Slider.class);
        slider.range(10, 80);
        slider.enabled(false);
        assertEquals("10", label(slider).text());
        assertEquals("80", ((Label) part(slider, 3)).text());
        assertEquals("false", ((Label) part(slider, 4)).text());
        assertThrows(XamlLoadException.class, () -> Xaml.load("<Label text='{TemplateBinding value}'/>"));
    }

    @Test
    void invalidDefinitionsReportTheCauseAndFailedMaterializationKeepsTheLastTree() {
        for (String xml : List.of(VISUAL.replace("Target=\"Slider\"", "Target=\"Button\""),
                VISUAL.replace("Part=\"Thumb\"", ""), VISUAL.replace("Fill", "Track"),
                VISUAL.replace("Part=\"Fill\"", "Part=\"Missing\""),
                VISUAL.replace("TemplateBinding value", "TemplateBinding typo"),
                VISUAL.replace("</StackPanel>", "<Slider/></StackPanel>"),
                VISUAL.replace("height=\"6\"", "height=\"bad\""))) {
            assertFalse(StylePackXml.parseEditor("<StylePack>" + xml + "</StylePack>").valid(), xml);
            assertFalse(new DocumentValidator(Xaml.defaultSchema()).validate(LOCAL.replace(VISUAL, xml)).valid());
            assertThrows(XamlLoadException.class, () -> Xaml.load(LOCAL.replace(VISUAL, xml)));
        }
        var slider = new Slider();
        var ui = new DefaultUIContext().theme(pack(VISUAL));
        slider.setUiContextInternal(ui);
        layout(slider);
        var old = slider.children().get(0);
        ui.theme(pack(VISUAL.replace("TemplateBinding value", "Binding missing")));
        paint(slider);
        assertSame(old, slider.children().get(0));
        assertNotNull(slider.templateProblem());
        assertEquals(1, count("#ED8800"));
        ui.theme(pack(VISUAL));
        paint(slider);
        assertNull(slider.templateProblem());
        assertNotSame(old, slider.children().get(0));
    }
}
