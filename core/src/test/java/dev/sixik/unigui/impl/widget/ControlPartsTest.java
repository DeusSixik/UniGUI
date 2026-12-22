package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.feedback.ProgressBar;
import dev.sixik.unigui.widgets.interaction.*;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class ControlPartsTest {
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(commands);

    private void paint(WidgetBase widget) {
        commands.clear();
        widget.measure(new LayoutContext(100, 20));
        widget.arrange(new MutableRect(0, 0, 100, 20));
        widget.render(context);
    }

    private long colored(String hex) {
        var color = MutableColor.fromHex(hex);
        return commands.commands().stream().filter(c -> c.paint() != null && c.paint().color() != null)
                .map(c -> c.paint().color())
                .filter(c -> c.r() == color.r() && c.g() == color.g() && c.b() == color.b()).count();
    }

    @Test
    void schemaRegistryAndPreviewAgreeForEveryStateAndAttribute() {
        var registry = StyleKeyRegistry.builtIns();
        var schema = Schema.builtIns();
        for (String name : List.of("ScrollBar", "ProgressBar", "Button", "ToggleButton", "Checkbox")) {
            var type = schema.type(name).orElseThrow();
            assertFalse(type.styleParts().isEmpty());
            assertEquals(type.styleParts(), List.copyOf(registry.parts(name)));
            var widget = (WidgetBase) Xaml.load("<" + name + "/>");
            var preview = (StylePart.Preview) widget;
            for (var part : type.styleParts()) {
                for (var property : part.properties()) {
                    for (String attribute : property.attributes()) {
                        assertTrue(type.property(attribute).orElseThrow().writable(), attribute);
                    }
                }
                for (var state : WidgetState.values()) {
                    if (part.states().contains(state)) {
                        preview.previewStyleState(state);
                        assertSame(state, widget.activeState());
                    } else {
                        assertThrows(IllegalArgumentException.class, () -> preview.previewStyleState(state));
                    }
                }
                preview.previewStyleState(null);
                assertSame(NORMAL, widget.activeState());
            }
        }
    }

    @Test
    void packRejectsImpossibleStatesAndPartsOfAnotherControl() {
        String xml = """
                <StylePack id="shop">
                  <Style id="stock" target="Checkbox">
                    <Part name="Indicator">
                      <State name="CHECKED+FOCUSED"><Setter property="shape" value="CHECK"/></State>
                    </Part>
                  </Style>
                </StylePack>""";
        assertTrue(StylePackXml.parseEditor(xml).valid());
        assertFalse(StylePackXml.parseEditor(xml.replace("FOCUSED", "INDETERMINATE")).valid());
        assertFalse(StylePackXml.parseEditor(xml.replace("Checkbox", "Button")).valid());
        assertFalse(StylePackXml.parseEditor(xml.replace("Checkbox", "ProgressBar")
                .replace("Indicator", "Fill").replace("CHECKED+FOCUSED", "PRESSED")
                .replace("shape", "color").replace("CHECK", "#FF0000")).valid());
    }

    @Test
    void scrollThumbPreviewUsesBothLocalVariantsAndLeavesLiveTransitionAlone() {
        var bar = (ScrollBar) Xaml.load("""
                <ScrollBar orientation="horizontal" thumbRadius="2" trackThickness="4" idleThickness="5"
                           hoverThickness="9" thumbColor="#0000FF" thumbHoverColor="#FF0000"/>""");
        paint(bar);
        assertEquals(5, bar.visualThickness());
        assertEquals(1, colored("#0000FF"));
        for (var state : List.of(HOVERED, PRESSED, PRESSED.and(FOCUSED))) {
            bar.previewStyleState(state);
            paint(bar);
            assertEquals(4, commands.commands().get(0).bounds().height());
            assertEquals(9, commands.commands().get(1).bounds().height());
            assertEquals(2, commands.commands().get(1).radius());
            assertEquals(1, colored("#FF0000"));
            assertFalse(bar.dragging());
        }
        bar.previewStyleState(null);
        paint(bar);
        assertEquals(5, bar.visualThickness());
        assertEquals(1, colored("#0000FF"));
        assertEquals(20, bar.layoutBounds().height());
    }

    @Test
    void progressPreviewDoesNotChangeIndeterminateAnimationOrValue() {
        var bar = new ProgressBar().trackThickness(6f).value(0.4f);
        bar.style(s -> s.putPart(StylePart.PROGRESS_BAR_FILL, "color", INDETERMINATE,
                MutableColor.fromHex("#00FF00")));
        bar.previewStyleState(INDETERMINATE);
        paint(bar);
        assertEquals(1, colored("#00FF00"));
        assertFalse(bar.indeterminate());
        assertEquals(0, bar.indeterminateOffset());
        bar.previewStyleState(null);
        paint(bar);
        assertEquals(40, commands.commands().get(1).bounds().width());
        assertEquals(6, commands.commands().get(1).bounds().height());
        bar.indeterminate(true).orientation(Orientation.VERTICAL);
        assertSame(INDETERMINATE, bar.activeState());
        bar.previewStyleState(NORMAL);
        paint(bar);
        assertEquals(6, commands.commands().get(1).bounds().width());
        assertEquals(8, commands.commands().get(1).bounds().height());
        assertTrue(bar.indeterminate());
        assertEquals(0.4f, bar.value());
    }

    @Test
    void checkedAndFocusedPartsSurvivePackExportAndPaintWithoutInteraction() {
        String xml = """
                <StylePack id="shop">
                  <Style target="ToggleButton" id="option">
                    <Part name="Background">
                      <Setter property="visible" value="true"/>
                      <State name="CHECKED+FOCUSED"><Setter property="color" value="#00FF00"/></State>
                    </Part>
                    <Part name="Label"><Setter property="color" value="#FF0000"/></Part>
                    <Part name="FocusRing"><Setter property="color" value="#0000FF"/></Part>
                  </Style>
                </StylePack>""";
        var button = new ToggleButton("Test");
        button.focusRingVisible(true);
        var theme = StylePack.from(StylePackXml.toXmlString(StylePack.from(xml)));
        button.setUiContextInternal(new DefaultUIContext().theme(theme));
        int[] events = {0};
        button.onCheckedChanged(event -> events[0]++);
        button.previewStyleState(CHECKED.and(FOCUSED));
        paint(button);
        assertEquals(1, colored("#00FF00"));
        assertEquals(1, colored("#0000FF"));
        assertEquals(1f, button.textColor().r());
        assertEquals(0f, button.textColor().g());
        assertFalse(button.checked());
        assertFalse(button.focused());
        button.previewStyleState(null);
        paint(button);
        assertEquals(0, colored("#0000FF"));
        assertEquals(0, colored("#00FF00"));
        assertEquals(0, events[0]);
    }

    @Test
    void buttonPreviewRespectsExplicitPressedLayerAndLocalRingColor() {
        var button = (Button) Xaml.load("""
                <Button backgroundVisible="true" focusRingVisible="true" focusRingColor="#FF0000"/>""");
        button.pressedBackground(MutableColor.fromHex("#00FF00"));
        button.style(s -> s.put(StyleKeys.FOCUS_RING_COLOR, NORMAL, MutableColor.fromHex("#0000FF")));
        button.previewStyleState(PRESSED.and(FOCUSED));
        paint(button);
        assertEquals(1, colored("#00FF00"));
        assertEquals(1, colored("#0000FF"));
        button.style(s -> s.remove(StyleKeys.FOCUS_RING_COLOR, NORMAL));
        paint(button);
        assertEquals(1, colored("#FF0000"));
        assertFalse(button.pressed());
        assertFalse(button.focused());
    }

    @Test
    void focusRingExportRetainsOnlyTheDeclarationAcrossPreviewAndThemeChanges() {
        var button = new Button().focusRingVisible(true);
        button.localStyle("Button", new MutableStyle().put(StyleKeys.FOCUS_RING_COLOR, FOCUSED,
                MutableColor.fromHex("#00FF00")));
        button.previewStyleState(FOCUSED);
        paint(button);
        assertEquals(1, colored("#00FF00"));
        assertFalse(Xaml.save(button).contains("focusRingColor="));
        button.focusRingColor(MutableColor.fromHex("#0000FF"));
        paint(button);
        assertEquals(1, colored("#0000FF"));
        var restored = (Button) Xaml.load(Xaml.saveBaml(button));
        assertEquals(1f, restored.declaredFocusRingColor().b());
        button.focusRingColor(null);
        paint(button);
        assertEquals(1, colored("#00FF00"));
        assertFalse(Xaml.save(button).contains("focusRingColor="));
    }

    @Test
    void checkboxPreviewDrawsTheMarkAndDashWithoutCheckingOrStartingATransition() {
        var box = (Checkbox) Xaml.load("<Checkbox markShape='check' checkedBackground='#FF0000'/>");
        int[] events = {0};
        box.onCheckedChanged(event -> events[0]++);
        box.previewStyleState(CHECKED.and(FOCUSED));
        paint(box);
        assertEquals(2, colored("#FF0000"));
        box.previewStyleState(INDETERMINATE);
        paint(box);
        assertEquals(1, colored("#FF0000"));
        box.previewStyleState(null);
        paint(box);
        assertEquals(0, colored("#FF0000"));
        assertFalse(box.indeterminate());
        assertFalse(box.checked());
        assertEquals(0, box.checkProgress());
        assertEquals(0, events[0]);
        box.checked(true);
        box.previewStyleState(NORMAL);
        assertSame(NORMAL, box.activeState());
        box.previewStyleState(null);
        assertSame(CHECKED, box.activeState());
        assertEquals(1, events[0]);
    }
}
