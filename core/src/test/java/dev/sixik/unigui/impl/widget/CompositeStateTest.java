package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.animation.AnimationEasing;
import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.data.VirtualTableView;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.*;
import dev.sixik.unigui.widgets.navigation.TreeView;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class CompositeStateTest {
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext render = new DefaultRenderContext(commands);
    private final MutableRect bounds = new MutableRect(0, 0, 160, 40);
    private final LayoutContext layout = new LayoutContext(500, 200);
    private final DefaultUIContext ui = new DefaultUIContext().theme(Theme.EMPTY);
    private final MutableColor highlight = MutableColor.rgba(0.125f, 0.75f, 0.625f, 1f);

    private void hover(Widget widget) {
        widget.handle(new PointerEnteredEvent(widget, 1, 1, 1, 1, 7));
    }

    private void press(Widget widget) {
        widget.handle(new PointerPressedEvent(widget, 1, 1, 1, 1, 7, PointerButton.PRIMARY));
    }

    private long highlightedCommands() {
        return commands.commands().stream().filter(c -> c.paint() != null && c.paint().color() != null)
                .filter(c -> Math.abs(c.paint().color().r() - highlight.r()) < 0.001f
                        && Math.abs(c.paint().color().g() - highlight.g()) < 0.001f
                        && Math.abs(c.paint().color().b() - highlight.b()) < 0.001f).count();
    }

    @Test
    void specificityAndPriorityArePerPropertyAndIndependentOfInsertionOrder() {
        var style = new MutableStyle()
                .put(RADIUS, FOCUSED.and(HOVERED), 5f)
                .put(RADIUS, CHECKED, 2f)
                .put(BORDER_WIDTH, CHECKED, 3f)
                .put(BORDER_WIDTH, HOVERED, 1f)
                .put(BORDER_WIDTH, FOCUSED, 2f)
                .put(TEXT_SIZE, 10f);
        var active = CHECKED.and(HOVERED).and(FOCUSED);
        assertEquals(5f, style.get(RADIUS, active, null));
        assertEquals(3f, style.get(BORDER_WIDTH, active, null));
        assertEquals(10f, style.get(TEXT_SIZE, active, null));
        style.put(RADIUS, CHECKED.and(HOVERED), 6f);
        assertEquals(6f, style.get(RADIUS, active, null));
        style.put(RADIUS, active, 0f);
        assertEquals(0f, style.get(RADIUS, active, null));
        style.remove(RADIUS, FOCUSED.and(CHECKED).and(HOVERED));
        assertEquals(6f, style.get(RADIUS, active, null));
        assertSame(CHECKED.and(FOCUSED), active.without(HOVERED));
        assertThrows(IllegalArgumentException.class, () -> style.put(RENDERER, active, "renderer"));
    }

    @Test
    void allCombinationsSurviveLayerFlatteningAndXml() {
        var lower = new MutableStyle().put(RADIUS, CHECKED, 10f)
                .put(RADIUS, PRESSED.and(HOVERED), 9f)
                .put(TEXT_SIZE, SELECTED.and(FOCUSED), 24f);
        var upper = new MutableStyle().put(RADIUS, FOCUSED, 2f).put(TEXT_SIZE, 12f);
        var resolved = ResolvedStyle.of(List.of(lower, upper));
        assertEquals(2f, resolved.get(RADIUS, CHECKED.and(FOCUSED), 0f));
        var copy = new MutableStyle().putAll(resolved);
        assertFalse(copy.hasStatefulLayout());
        var pack = new StylePack("combined").putStyle("Box", resolved);
        var xml = StylePackXml.toXmlString(pack.copy());
        var restored = StylePackXml.parse(xml).styleFor("Box");
        assertTrue(xml.contains("CHECKED+FOCUSED"), xml);
        for (WidgetState state : WidgetState.values()) {
            assertSame(state, WidgetState.valueOf(state.name()));
            for (var key : List.of(RADIUS, TEXT_SIZE)) {
                var expected = resolved.get(key, state, -1f);
                assertEquals(expected, copy.get(key, state, -1f), state.name());
                assertEquals(expected, restored.get(key, state, -1f), state.name());
            }
        }
    }

    @Test
    void xmlCombinesClassSelectorsAndStateRulesAndReportsBadConditions() {
        String xml = """
                <StylePack id="test">
                  <Style id="accent" target="Button" class="accent">
                    <State name="hovered + pressed"><Setter property="radius" value="9"/></State>
                  </Style>
                </StylePack>
                """;
        var pack = StylePackXml.parse(xml);
        var state = PRESSED.and(HOVERED);
        assertEquals(9f, pack.styleFor("Button", "", List.of("accent")).get(RADIUS, state, 0f));
        assertEquals(0f, pack.styleFor("Button").get(RADIUS, state, 0f));
        for (String invalid : List.of("checked+", "checked+checked", "pressed+disabled",
                "disabled+hovered", "normal+focused", "unknown")) {
            var result = StylePackXml.parseEditor(xml.replace("hovered + pressed", invalid));
            assertFalse(result.valid(), invalid);
            assertTrue(result.diagnosticMessages().get(0).contains(invalid));
        }
    }

    @Test
    void tokenFallbackIsSpecificToEachKey() {
        var tokens = ThemeTokens.defaults();
        var copy = new MutableStyle().putAll(tokens.asStyle());
        var active = FOCUSED.and(HOVERED).and(CHECKED);
        assertSame(tokens.colors().surfaceSelected(), tokens.get(BACKGROUND_COLOR, active, null));
        assertSame(tokens.colors().accentHover(), tokens.get(ACCENT_COLOR, active, null));
        assertSame(tokens.colors().surfaceHover(), tokens.get(BACKGROUND_COLOR, active.without(CHECKED), null));
        for (var state : WidgetState.values()) {
            for (var key : List.of(BACKGROUND_COLOR, BORDER_COLOR, ACCENT_COLOR, TEXT_COLOR, THUMB_COLOR)) {
                assertSame(tokens.get(key, state, null), copy.get(key, state, null));
            }
        }
    }

    @Test
    void componentAndParentAndThemeKeepTheirOwnPrecedence() {
        var state = CHECKED.and(FOCUSED);
        ui.theme(new StylePack("example").putStyle("ToggleButton", new MutableStyle().put(RADIUS, state, 12f)));
        var parent = new Box();
        parent.setUiContextInternal(ui);
        var button = new ToggleButton().checked(true);
        parent.addChild(button);
        parent.applyQueuedMutations();
        button.arrange(bounds);
        ui.focusManager().requestFocus(button);
        button.render(render);
        assertEquals(12f, button.radius());
        parent.localStyle("ToggleButton", new MutableStyle().put(RADIUS, FOCUSED, 5f));
        button.render(render);
        assertEquals(5f, button.radius());
        button.style(s -> s.put(RADIUS, 0f));
        button.render(render);
        assertEquals(0f, button.radius());
        button.styleClear();
        button.render(render);
        assertEquals(5f, button.radius());
    }

    @Test
    void disablingAControlSuppressesPointerFlagsButKeepsSelection() {
        for (ButtonBase<?> widget : List.of(new ToggleButton().checked(true), new ToolButton().checked(true),
                new Checkbox().checked(true), new ToggleSwitch().checked(true), new RadioButton().checked(true))) {
            widget.arrange(bounds);
            widget.handle(new FocusGainedEvent(widget, null));
            hover(widget);
            press(widget);
            assertSame(CHECKED.and(FOCUSED).and(PRESSED).and(HOVERED), widget.activeState(), widget.getClass().getName());
            widget.enabled(false);
            assertSame(DISABLED.and(CHECKED).and(FOCUSED), widget.activeState());
            widget.handle(new FocusLostEvent(widget, null));
            assertSame(DISABLED.and(CHECKED), widget.activeState());
            assertFalse(widget.pressed());
        }
    }

    @Test
    void focusChangeInvalidatesParentMeasurementAndCachedRenderer() {
        var box = new Box();
        var widget = new Checkbox("Text").checked(true);
        box.addChild(widget);
        box.setUiContextInternal(ui);
        widget.style(s -> s.put(TEXT_SIZE, CHECKED.and(FOCUSED), 32f));
        box.measureCached(layout);
        float width = box.desiredSize().width();
        box.arrange(bounds);
        var seen = new java.util.ArrayList<WidgetState>();
        widget.renderer((draw, owner) -> seen.add(owner.activeState()));
        widget.renderCached(render);
        widget.renderCached(render);
        ui.focusManager().requestFocus(widget);
        box.measureCached(layout);
        assertTrue(box.desiredSize().width() > width);
        widget.renderCached(render);
        ui.focusManager().clearFocus();
        box.measureCached(layout);
        assertEquals(width, box.desiredSize().width());
        widget.renderCached(render);
        assertEquals(List.of(CHECKED, CHECKED.and(FOCUSED), CHECKED), seen);
    }

    @Test
    void cachedMetricsObserveBothNewLabelsAndChangesToTheCurrentRule() {
        var button = new ToggleButton("A").checked(true);
        button.handle(new FocusGainedEvent(button, null));
        var condition = CHECKED.and(FOCUSED);
        var style = new MutableStyle().put(TEXT_SIZE, condition, 14f);
        button.localStyle("ToggleButton", style);
        button.measure(layout);
        float first = button.desiredSize().width();
        button.measure(layout);
        assertEquals(first, button.desiredSize().width());
        button.text("Longer label");
        button.measure(layout);
        float second = button.desiredSize().width();
        assertTrue(second > first);
        style.put(TEXT_SIZE, condition, 28f);
        button.measure(layout);
        assertTrue(button.desiredSize().width() > second);
        style.put(TEXT_SIZE, condition, 14f);
        button.measure(layout);
        assertEquals(second, button.desiredSize().width());
    }

    @Test
    void changingOnlyTheSecondaryFlagRetargetsAnInFlightTransition() {
        var button = new ToggleButton().checked(true);
        button.arrange(bounds);
        button.style(s -> s.put(RADIUS, CHECKED, 0f).put(RADIUS, CHECKED.and(FOCUSED), 8f)
                .put(TRANSITION_DURATION, 1f).put(TRANSITION_EASING, AnimationEasing.LINEAR));
        button.render(render);
        button.handle(new FocusGainedEvent(button, null));
        button.tick(new FrameContext(1, 0.25f, 0, FramePhase.ANIMATION));
        assertEquals(2f, button.radius(), 0.001);
        button.render(render);
        button.tick(new FrameContext(2, 0.25f, 0, FramePhase.ANIMATION));
        assertEquals(4f, button.radius(), 0.001);
        button.handle(new FocusLostEvent(button, null));
        button.tick(new FrameContext(3, 0.25f, 0, FramePhase.ANIMATION));
        assertEquals(3f, button.radius(), 0.001);
    }

    @Test
    void indicatorAndFocusRingUseCombinedSelectorsInActualDrawCommands() {
        var widget = new Checkbox().checkAnimation(0).checked(true);
        widget.focusRingVisible(true);
        widget.arrange(bounds);
        widget.style(s -> s.put(CHECKBOX_MARK_COLOR, CHECKED.and(FOCUSED), highlight)
                .put(FOCUS_RING_COLOR, CHECKED.and(FOCUSED), highlight)
                .put(CHECKBOX_MARK_COLOR, INDETERMINATE.and(FOCUSED), highlight));
        widget.handle(new FocusGainedEvent(widget, null));
        widget.render(render);
        assertEquals(2, highlightedCommands());
        commands.clear();
        widget.indeterminate(true);
        assertSame(INDETERMINATE.and(FOCUSED), widget.activeState());
        widget.render(render);
        assertEquals(1, highlightedCommands());
    }

    @Test
    void sliderReleasesTheCombinedThumbColorOnPointerUp() {
        var slider = new Slider();
        slider.arrange(bounds);
        slider.style(s -> s.put(THUMB_COLOR, PRESSED.and(HOVERED), highlight));
        hover(slider);
        press(slider);
        slider.render(render);
        assertEquals(1, highlightedCommands());
        commands.clear();
        slider.handle(new PointerReleasedEvent(slider, 1, 1, 1, 1, 7, PointerButton.PRIMARY));
        slider.render(render);
        assertEquals(0, highlightedCommands());
    }

    @Test
    void textFieldsRestoreTheirOriginalColorWhenOnlyHoverEnds() {
        for (var field : List.<WidgetBase>of(new TextInput("Label"), new TextArea("Label"))) {
            field.arrange(bounds);
            field.style(s -> s.put(TEXT_COLOR, HOVERED.and(FOCUSED), highlight));
            field.handle(new FocusGainedEvent(field, null));
            hover(field);
            commands.clear();
            field.render(render);
            assertTrue(highlightedCommands() > 0, field.getClass().getName());
            field.handle(new PointerExitedEvent(field, 1, 1, 1, 1, 7));
            assertSame(FOCUSED, field.activeState());
            commands.clear();
            field.render(render);
            assertEquals(0, highlightedCommands(), field.getClass().getName());
            field.enabled(false);
            field.handle(new FocusLostEvent(field, null));
            assertSame(DISABLED, field.activeState());
        }
    }

    @Test
    void dragAndHoldEndOnDisableHideDetachAndDispose() {
        for (WidgetBase widget : List.of(new Slider(), new ScrollBar(), new HoldButton())) {
            widget.setUiContextInternal(ui);
            widget.arrange(bounds);
            hover(widget);
            press(widget);
            assertTrue(widget.activeState().contains(PRESSED.and(HOVERED)));
            widget.handle(new PointerPressedEvent(widget, 0, 0, 0, 0, 3, PointerButton.PRIMARY));
            widget.handle(new PointerReleasedEvent(widget, 0, 0, 0, 0, 3, PointerButton.PRIMARY));
            assertSame(widget, ui.capturedPointer(7));
            assertNull(ui.capturedPointer(3));
            assertTrue(widget.activeState().contains(PRESSED));
            widget.enabled(false);
            assertNull(ui.capturedPointer(7));
            assertTrue(widget.activeState().contains(DISABLED));
            widget.enabled(true);
            assertFalse(widget.activeState().contains(PRESSED));
            press(widget);
            widget.visibility(Visibility.HIDDEN);
            assertNull(ui.capturedPointer(7));
            widget.visibility(Visibility.VISIBLE);
            press(widget);
            widget.setUiContextInternal(null);
            assertNull(ui.capturedPointer(7));
            widget.setUiContextInternal(ui);
            press(widget);
            widget.dispose();
            assertNull(ui.capturedPointer(7));
        }
    }

    @Test
    void localFieldColorsSurviveStateChangesWithoutReplacingLiveObjects() {
        var field = new TextField();
        field.themeEnabled(false);
        var caret = field.caretColor();
        var ring = field.focusRingColor();
        caret.set(0.4f, 0.2f, 0.6f, 1);
        var initial = ring.toArgbInt();
        field.style(s -> s.put(CARET_COLOR, FOCUSED.and(HOVERED), highlight)
                .put(FOCUS_RING_COLOR, FOCUSED.and(HOVERED), highlight));
        field.handle(new FocusGainedEvent(field, null));
        hover(field);
        field.render(render);
        assertSame(caret, field.caretColor());
        assertEquals(highlight.toArgbInt(), caret.toArgbInt());
        assertEquals(highlight.toArgbInt(), ring.toArgbInt());
        field.styleClear();
        field.render(render);
        assertSame(ring, field.focusRingColor());
        assertEquals(initial, ring.toArgbInt());
        assertEquals(0.4f, caret.r());
    }

    @Test
    void switchAndRadioKeepSecondaryFlagsWhenResolvingIndicatorParts() {
        var toggle = new ToggleSwitch().silentChecked(true);
        var radio = new RadioButton().selectionAnimation(0).checked(true);
        toggle.style(s -> s.put(THUMB_COLOR, CHECKED.and(HOVERED), highlight));
        radio.style(s -> s.put(ACCENT_COLOR, CHECKED.and(HOVERED), highlight));
        for (var widget : List.<ButtonBase<?>>of(toggle, radio)) {
            widget.arrange(bounds);
            hover(widget);
            commands.clear();
            widget.render(render);
            assertTrue(highlightedCommands() > 0, widget.getClass().getName());
            widget.handle(new PointerExitedEvent(widget, 1, 1, 1, 1, 7));
            commands.clear();
            widget.render(render);
            assertEquals(0, highlightedCommands());
        }
    }

    @Test
    void selectedRowsHaveTheirOwnState() {
        var list = new VirtualListView().itemCount(3).itemHeight(10).itemFactory(i -> new Label("Item"));
        list.setUiContextInternal(ui);
        list.arrange(bounds);
        list.selectIndex(0);
        ui.focusManager().requestFocus(list);
        list.style(s -> s.put(ACCENT_COLOR, SELECTED.and(FOCUSED), highlight));
        list.render(render);
        assertEquals(1, highlightedCommands());
        commands.clear();
        var table = new VirtualTableView().addColumn("A", 50).rowCount(2).rowHeight(12).headerHeight(10);
        table.arrange(bounds);
        table.selectRow(0);
        table.style(s -> s.put(TABLE_SELECTED_COLOR, SELECTED, highlight));
        table.render(render);
        assertEquals(1, highlightedCommands());
        var tree = new TreeView();
        var node = tree.addRoot("A");
        tree.measure(layout);
        tree.arrange(bounds);
        tree.select(node);
        var row = node.rowButton();
        hover(row);
        assertSame(SELECTED.and(HOVERED), row.activeState());
    }
}
