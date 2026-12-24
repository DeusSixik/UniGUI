package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.MutableStyle;
import dev.sixik.unigui.api.style.Style;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.api.style.StylePackXml;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.input.TransformHitTester;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.widgets.interaction.ToggleButton;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.load.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ButtonTemplateTest {
    private static final String BUTTON = """
            <ControlTemplate Target="Button">
              <StackPanel>
                <Box Part="Background" background="{TemplateBinding background}" border="{TemplateBinding borderColor}"/>
                <Label Part="Label" text="{TemplateBinding text}" enabled="{TemplateBinding enabled}"
                       color="{TemplateBinding textColor}" horizontalAlignment="center" verticalAlignment="center"/>
              </StackPanel>
            </ControlTemplate>""";
    private static final String SLIDER = """
            <ControlTemplate Target="Slider">
              <StackPanel>
                <Box Part="Track" background="{TemplateBinding trackColor}"/>
                <Box Part="Fill" background="{TemplateBinding fillColor}"/>
                <Box Part="Thumb" background="{TemplateBinding knobColor}"><Button text="{TemplateBinding value}"/></Box>
              </StackPanel>
            </ControlTemplate>""";
    private static final String LOCAL = "<Button text='Buy'><Button.Template>" + BUTTON + "</Button.Template></Button>";
    private final DrawList list = new DrawList();
    private final DefaultRenderContext draw = new DefaultRenderContext(list);

    private static StylePack pack(String xml) {
        return StylePack.from("<StylePack id='shop'>" + xml + "</StylePack>");
    }

    private static Widget part(Widget widget, int index) {
        return widget.children().get(0).children().get(index);
    }

    private void paint(Widget widget) {
        list.clear();
        widget.renderCached(draw);
    }

    private long count(String hex) {
        return list.commands().stream().filter(c -> c.paint() != null && c.paint().color() != null
                && hex.equals(c.paint().color().toHexString(false))).count();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void localTemplateKeepsClickFocusAndLiveBindings(boolean binary) {
        assertTrue(new DocumentValidator(Xaml.defaultSchema()).validate(LOCAL).valid());
        var original = Xaml.load(LOCAL, Button.class);
        var button = (Button) (binary ? Xaml.load(Xaml.saveBaml(original)) : Xaml.load(Xaml.save(original)));
        var ui = new DefaultUIContext().theme(pack(BUTTON.replace("{TemplateBinding text}", "Theme")));
        button.setUiContextInternal(ui);
        button.background().set(1, 0, 0, 1);
        button.borderColor().set(0, 1, 0, 1);
        button.textColor().set(0, 0, 1, 1);
        button.hoverBackground().set(0, 1, 1, 1);
        button.pressedBackground().set(1, 0, 1, 1);
        button.measure(new LayoutContext(180, 40));
        button.arrange(new MutableRect(0, 0, 180, 40));
        paint(button);
        assertEquals(1, count("#FF0000"));
        assertEquals(1, count("#00FF00"));
        assertEquals(1, count("#0000FF"));
        var label = (Label) part(button, 1);
        assertEquals("Buy", label.text());
        button.text("Confirm");
        assertEquals("Confirm", label.text());
        button.previewStyleState(WidgetState.HOVERED);
        paint(button);
        assertEquals(1, count("#00FFFF"));
        button.previewStyleState(null);
        assertSame(button, new TransformHitTester().hitTest(button, 90, 20).orElseThrow().widget());
        var clicks = new AtomicInteger();
        button.onClick(event -> clicks.incrementAndGet());
        button.handle(new PointerPressedEvent(button, 90, 20, 90, 20, 1, PointerButton.PRIMARY));
        paint(button);
        assertEquals(1, count("#FF00FF"));
        button.handle(new PointerReleasedEvent(button, 90, 20, 90, 20, 1, PointerButton.PRIMARY));
        assertEquals(1, clicks.get());
        assertNull(ui.capturedPointer(1));
        ui.focusManager().requestFocus(button);
        button.handle(new KeyPressedEvent(button, KeyCodes.SPACE, 0, 0));
        assertEquals(2, clicks.get());
        assertTrue(ui.focusManager().isFocused(button));
        button.enabled(false);
        assertFalse(label.enabled());
        button.handle(new KeyPressedEvent(button, KeyCodes.SPACE, 0, 0));
        assertEquals(2, clicks.get());
        button.template(null);
        assertEquals("Theme", ((Label) part(button, 1)).text());
        assertFalse(Xaml.save(button).contains("StackPanel"));
        button.dispose();
        assertTrue(button.children().isEmpty());
    }

    @Test
    void bothTemplatesRoundTripAndTheInnerButtonStaysDecorative() {
        var pack = StylePack.from(StylePackXml.toXmlString(pack(BUTTON + SLIDER).copy()));
        var ui = new DefaultUIContext().theme(pack);
        var slider = new Slider().range(0, 100).value(20);
        slider.setUiContextInternal(ui);
        slider.arrange(new MutableRect(0, 0, 200, 40));
        slider.trackColor().set(1, 0, 0, 1);
        slider.fillColor().set(0, 1, 0, 1);
        slider.knobColor().set(0, 0, 1, 1);
        paint(slider);
        assertNull(slider.templateProblem());
        for (int i = 0; i < 3; i++) {
            assertEquals(List.of("#FF0000", "#00FF00", "#0000FF").get(i),
                    ((Box) part(slider, i)).background().toHexString(false));
        }
        var thumb = (Button) part(slider, 2).children().get(0);
        assertFalse(thumb.focusable());
        assertEquals("20", ((Label) part(thumb, 1)).text());
        slider.value(40);
        assertEquals("40", ((Label) part(thumb, 1)).text());
        assertSame(slider, new TransformHitTester().hitTest(slider, 80, 20).orElseThrow().widget());
        var toggle = new ToggleButton();
        toggle.setUiContextInternal(ui);
        assertTrue(toggle.children().isEmpty());
    }

    @Test
    void nestedLocalButtonUsesItsOwnPartNamesAndReadsTheInnerOwner() {
        String nested = SLIDER.replace("<Button text=\"{TemplateBinding value}\"/>",
                LOCAL.replace("text='Buy'", "text='{TemplateBinding value}'"));
        var slider = new Slider().range(0, 100).value(10);
        slider.setUiContextInternal(new DefaultUIContext().theme(pack(nested)));
        assertNull(slider.templateProblem());
        var thumb = (Button) part(slider, 2).children().get(0);
        var label = (Label) part(thumb, 1);
        assertEquals("10", label.text());
        slider.value(30);
        assertEquals("30", label.text());
    }

    @Test
    void templateOnlyPackStillResolvesFallbackAfterChanges() {
        var pack = pack(BUTTON);
        var ui = new DefaultUIContext().theme(pack);
        var button = new Button("Buy");
        button.setUiContextInternal(ui);
        button.arrange(new MutableRect(0, 0, 180, 40));
        paint(button);
        assertSame(Style.EMPTY, pack.styleFor("Button"));
        pack.fallback(new MutableStyle().put(
                StyleKeys.BACKGROUND_COLOR, new MutableColor(1, 0, 0, 1)));
        paint(button);
        assertEquals("#FF0000", ((Box) part(button, 0)).background().toHexString(false));
        pack.fallback(Style.EMPTY);
        assertSame(Style.EMPTY, pack.styleFor("Button"));
    }

    @Test
    void rendererTakesPriorityAndClosingScreenDetachesTheThemeTree() {
        var screen = Xaml.loadScreen("<Button text='Buy'/>", LoadOptions.DEFAULT);
        var button = (Button) screen.root();
        var ui = new DefaultUIContext();
        button.setUiContextInternal(ui);
        button.arrange(new MutableRect(0, 0, 180, 40));
        paint(button);
        ui.theme(pack(BUTTON));
        paint(button);
        assertNull(button.templateProblem());
        var root = button.children().get(0);
        button.renderer((scope, owner) -> {});
        paint(button);
        assertEquals(0, list.size());
        screen.close();
        assertTrue(button.children().isEmpty());
        assertNull(root.parent());
    }

    @Test
    void invalidTypesPartsAndCyclesAreRejectedBeforeInstallation() {
        for (String invalid : List.of(BUTTON.replace("TemplateBinding text}", "TemplateBinding background}"),
                BUTTON.replace("TemplateBinding background", "TemplateBinding enabled"),
                BUTTON.replace("TemplateBinding text}", "TemplateBinding value}"),
                BUTTON.replace("Part=\"Label\"", "Part=\"Background\""),
                BUTTON.replace("</StackPanel>", "<Box><Button/></Box></StackPanel>"),
                BUTTON.replace("</StackPanel>", "<Slider/></StackPanel>"))) {
            assertThrows(XamlLoadException.class, () -> ButtonTemplate.parse(invalid));
            assertFalse(new DocumentValidator(Xaml.defaultSchema()).validate(LOCAL.replace(BUTTON, invalid)).valid());
            assertThrows(XamlLoadException.class, () -> Xaml.load(LOCAL.replace(BUTTON, invalid)));
        }
        assertFalse(StylePackXml.parseEditor("<StylePack id='shop'>" + BUTTON + BUTTON + "</StylePack>").diagnostics().isEmpty());
    }
}
