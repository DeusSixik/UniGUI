package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.animation.TransformOrigin;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.*;
import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.impl.layout.SlotLayout;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.api.widget.render.WidgetRenderRegistry;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.*;
import dev.sixik.unigui.widgets.data.VirtualTableView;
import dev.sixik.unigui.widgets.interaction.*;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.TypeInfo;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class WidgetStyleContractTest {
    private final LayoutContext layout = new LayoutContext(1000, 400);
    private final MutableRect bounds = new MutableRect(0, 0, 160, 40);
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(commands);

    @Test
    void clearingInlineRestoresInstanceThenInheritedValue() {
        var panel = new PanelWidget();
        var box = new Box().radius(3);
        panel.localStyle("*", new MutableStyle().put(RADIUS, 5f).put(BORDER_WIDTH, 7f));
        panel.localStyle("Box", new MutableStyle().put(RADIUS, 8f));
        panel.addChild(box);
        panel.applyQueuedMutations();
        box.arrange(bounds);
        box.style(s -> s.put(RADIUS, 11f));
        box.render(context);
        assertEquals(11f, box.radius());
        box.styleClear();
        box.render(context);
        assertEquals(3f, box.radius());
        assertEquals(7f, box.borderWidth());
        box.styleScope(true);
        box.render(context);
        assertEquals(1f, box.borderWidth());
    }

    @Test
    void explicitFalseWinsOverDefaultsAndInlineStillWinsOverExplicit() {
        var button = new Button("Hi").backgroundVisible(false).borderVisible(false);
        button.arrange(bounds);
        button.render(context);
        assertFalse(button.backgroundVisible());
        assertFalse(button.borderVisible());
        button.style(s -> s.put(BORDER_VISIBLE, true));
        button.render(context);
        assertTrue(button.borderVisible());
        button.styleClear();
        button.render(context);
        assertFalse(button.borderVisible());
    }

    @Test
    void normalOfHigherLayerShadowsLowerHoverEvenWhenCopied() {
        Style resolved = ResolvedStyle.of(List.of(
                new MutableStyle().put(RADIUS, HOVERED, 10f).put(BORDER_WIDTH, HOVERED, 3f),
                new MutableStyle().put(RADIUS, 2f)));
        Style copy = new MutableStyle().putAll(resolved);
        assertEquals(2f, resolved.get(RADIUS, HOVERED, 0f));
        assertEquals(2f, copy.get(RADIUS, HOVERED, 0f));
        assertEquals(3f, copy.get(BORDER_WIDTH, HOVERED, 0f));
        var pack = new StylePack("copy").putStyle("Box", resolved);
        var restored = StylePackXml.parse(StylePackXml.toXmlString(pack.copy()));
        assertEquals(2f, restored.styleFor("Box").get(RADIUS, HOVERED, 0f));
    }

    @Test
    void nullIsRejectedBeforeChangingTheStyle() {
        var style = new MutableStyle().put(RADIUS, 4f);
        assertThrows(NullPointerException.class, () -> style.put(RADIUS, null));
        assertEquals(4f, style.get(RADIUS, NORMAL, 0f));
        assertFalse(style.values().isEmpty());
    }

    @Test
    void pickerColorsSurviveXml() {
        for (var key : List.of(COLOR_PICKER_SELECTION_COLOR, COLOR_PICKER_PLANE_BORDER_COLOR,
                COLOR_PICKER_SWATCH_BORDER_COLOR)) {
            var style = new MutableStyle().put(key, MutableColor.rgba(1, 0, 0, 1));
            var pack = new StylePack("picker").putStyle("ColorPicker", style);
            var restored = StylePackXml.parse(StylePackXml.toXmlString(pack));
            var color = restored.styleFor("ColorPicker").get(key, NORMAL, null);
            assertNotNull(color, key.id());
            assertEquals(1f, color.r());
        }
    }

    @Test
    void sameVersionReplacementInvalidatesRendererAndChildReplay() {
        var host = new PanelWidget();
        var box = new Box();
        host.addChild(box);
        host.applyQueuedMutations();
        box.arrange(bounds);
        int[] calls = new int[2];
        for (int i = 0; i < 2; i++) {
            int index = i;
            host.localStyle("Box", new MutableStyle().renderer((WidgetRender) (d, w) -> calls[index]++));
            box.renderCached(context);
            box.renderCached(context);
        }
        assertArrayEquals(new int[]{1, 1}, calls);
    }

    @Test
    void registryChangeInvalidatesCachedCommands() {
        var registry = WidgetRenderRegistry.global();
        String id = "test:widget-style-contract";
        var box = new Box().style(s -> s.rendererId(id));
        box.arrange(bounds);
        int[] calls = new int[2];
        try {
            registry.register(id, (d, w) -> calls[0]++);
            box.renderCached(context);
            registry.register(id, (d, w) -> calls[1]++);
            box.renderCached(context);
            assertArrayEquals(new int[]{1, 1}, calls);
        } finally {
            registry.unregister(id);
        }
    }

    @Test
    void cachedMeasurementTracksTypographyButNotColor() {
        var button = new Button("Alpha");
        button.measureCached(layout);
        var initial = button.desiredSize();
        button.clearInvalidation(InvalidationFlags.ALL);
        button.style(s -> s.put(TEXT_COLOR, MutableColor.rgba(1, 0, 0, 1)));
        button.measureCached(layout);
        assertEquals(1, button.measureCacheHits());
        button.style(s -> s.put(TEXT_SIZE, 25f));
        button.measureCached(layout);
        var cached = button.desiredSize();
        assertTrue(cached.width() > initial.width());
        button.measure(layout);
        assertEquals(cached, button.desiredSize());
        button.styleClear();
        button.measureCached(layout);
        assertEquals(initial, button.desiredSize());
    }

    private static <T extends Widget> void applyOuterSize(TypeInfo<T> type, RadioButton radio) {
        type.property("outerSize").orElseThrow().apply(type.javaType().cast(radio), "30", LoadContext.DEFAULT);
    }

    @Test
    void radioJavaAndXamlSizesAffectLayoutAndCommands() {
        var type = Schema.builtIns().type("RadioButton").orElseThrow();
        var radio = new RadioButton("Alpha");
        radio.measure(layout);
        float width = radio.desiredSize().width();
        applyOuterSize(type, radio);
        radio.textGap(16).innerSize(11);
        radio.measure(layout);
        assertEquals(30f, radio.desiredSize().height());
        assertEquals(width + 30, radio.desiredSize().width(), 0.01);
        radio.selectionAnimation(0).checked(true);
        radio.arrange(bounds);
        radio.render(context);
        assertTrue(commands.commands().stream().anyMatch(c -> c.bounds().width() == 11f));
        radio.style(s -> s.put(TEXT_SIZE, 25f));
        radio.measure(layout);
        assertTrue(radio.desiredSize().width() > width + 30);
    }

    @Test
    void scrollbarThicknessStatesAreIndependent() {
        class Bar extends ScrollBar {
            float thickness(WidgetState state) {
                return styleValue(THUMB_THICKNESS, state, state == NORMAL ? idleThickness() : hoverThickness());
            }
        }
        var bar = new Bar();
        bar.idleThickness(11);
        assertEquals(11f, bar.thickness(NORMAL));
        assertEquals(6f, bar.thickness(HOVERED));
        bar.hoverThickness(17);
        assertEquals(17f, bar.thickness(HOVERED));
    }

    @Test
    void pivotFollowsResizeForLayoutHosts() {
        for (var host : List.of(new FlexBox(), new VBox(), new GridBox(), new StackPanel())) {
            host.transformOrigin(TransformOrigin.CENTER);
            host.arrange(bounds);
            assertEquals(80, host.transform().pivot().x());
            host.arrange(new MutableRect(10, 20, 40, 64));
            assertEquals(32, host.transform().pivot().y());
        }
    }

    @Test
    void secondPointerCannotTakeOrReleaseHeaderDrag() {
        var table = new VirtualTableView().addColumn("A", 70).addColumn("B", 70).sortingEnabled(true);
        table.measure(layout);
        table.arrange(bounds);
        table.handle(new PointerPressedEvent(table, 10, 5, 10, 5, 1, PointerButton.PRIMARY));
        table.handle(new PointerPressedEvent(table, 90, 5, 90, 5, 2, PointerButton.PRIMARY));
        table.handle(new PointerMovedEvent(table, 120, 5, 120, 5, 2));
        table.handle(new PointerReleasedEvent(table, 120, 5, 120, 5, 2, PointerButton.PRIMARY));
        assertEquals(-1, table.sortColumnIndex());
        table.handle(new PointerReleasedEvent(table, 10, 5, 10, 5, 1, PointerButton.PRIMARY));
        assertEquals(0, table.sortColumnIndex());
    }

    @Test
    void explicitStyleIdWinsAgainstLaterSelectorsAndTokensCanBeCopied() {
        var pack = new StylePack("test").tokens(ThemeTokens.defaults())
                .putStyle("chosen", new MutableStyle().put(RADIUS, 3f))
                .put(StyleDefinition.of("later", new MutableStyle().put(RADIUS, 8f)).target("Box"));
        var resolved = pack.styleFor("Box", "chosen", List.of());
        var copy = new MutableStyle().putAll(resolved);
        assertEquals(3f, resolved.get(RADIUS, NORMAL, 0f));
        assertEquals(3f, copy.get(RADIUS, HOVERED, 0f));
        assertNotNull(copy.get(BACKGROUND_COLOR, HOVERED, null));
        assertEquals(resolved.get(BACKGROUND_COLOR, HOVERED, null), copy.get(BACKGROUND_COLOR, HOVERED, null));
        assertThrows(IllegalArgumentException.class, () -> copy.put(RENDERER, HOVERED, "custom"));
    }

    @Test
    void equalColorIsStillAnExplicitDeclarationAndBorderDimensionsAreIndependent() {
        var box = new Box();
        var white = MutableColor.rgba(1, 1, 1, 1);
        box.borderColor(white);
        box.localStyle("Box", new MutableStyle().put(BORDER_COLOR, MutableColor.rgba(0, 0, 0, 1))
                .put(BORDER_WIDTH, 7f));
        box.render(context);
        assertEquals(1f, box.borderColor().r());
        assertEquals(7f, box.borderWidth());
        box.style(s -> s.put(RADIUS, 6f));
        box.render(context);
        box.styleClear().style(s -> s.put(RADIUS, 12f));
        box.render(context);
        assertEquals(12f, box.radius());
    }

    @Test
    void stateDependentTextMetricsAreMeasuredAgainOnFocus() {
        var button = new Button("Focus");
        button.style(s -> s.put(TEXT_SIZE, FOCUSED, 26f));
        button.measureCached(layout);
        float before = button.desiredSize().width();
        button.clearInvalidation(InvalidationFlags.ALL);
        button.handle(new FocusGainedEvent(button, null));
        button.measureCached(layout);
        assertTrue(button.desiredSize().width() > before);
    }

    @Test
    void currentLayoutStyleReplacesEarlierPixelsOnBothAxes() {
        var button = new Button("X");
        button.measure(layout);
        var content = button.desiredSize();
        button.layoutStyle().size(9, 10).minWidth(9).maxHeight(10);
        button.measureCached(layout);
        button.layoutStyle().sizePercent(20, 50).minWidthPercent(30).maxHeightPercent(25);
        button.measureCached(layout);
        assertEquals(new LayoutSize(300, 100), button.desiredSize());
        assertEquals(300, SlotLayout.placeChild(button, 0, 0, 1000, 400).width());
        assertTrue(LayoutConstraints.isAuto(button.layoutStyle().toLegacyConstraints(LayoutConstraints.DEFAULT).preferredWidth()));
        button.measureCached(new LayoutContext(200, 100));
        assertEquals(new LayoutSize(60, 25), button.desiredSize());
        button.measureCached(new LayoutContext(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY));
        assertEquals(content, button.desiredSize());
        button.layoutStyle().minWidth(0).maxHeight(SizeValue.auto()).size(SizeValue.auto(), SizeValue.content());
        button.measureCached(layout);
        assertEquals(content, button.desiredSize());
        button.layoutStyle().size(SizeValue.maxContent(), SizeValue.minContent());
        button.measureCached(layout);
        assertEquals(content, button.desiredSize());
        assertEquals(content.width(), SlotLayout.placeChild(button, 0, 0, 1000, 400).width());
        button.layoutStyle().width(SizeValue.fitContent(7));
        button.measureCached(layout);
        assertEquals(7, button.desiredSize().width());
    }

    @Test
    void linearBoxReadsActiveAxisAndDoesNotResetWrapping() {
        var box = new VBox();
        box.layoutStyle().flexDirection(FlexDirection.ROW_REVERSE).columnGap(7).flexWrap(FlexWrap.WRAP);
        assertEquals(Orientation.HORIZONTAL, box.orientation());
        assertEquals(7, box.spacing());
        box.spacing(8);
        assertEquals(8, box.layoutStyle().columnGap());
        assertEquals(FlexDirection.ROW_REVERSE, box.layoutStyle().flexDirection());
        box.orientation(Orientation.VERTICAL);
        assertEquals(8, box.layoutStyle().rowGap());
        assertEquals(FlexWrap.WRAP, box.layoutStyle().flexWrap());
    }

    @Test
    void transitionTicksNeverBecomeLocalDeclarations() {
        var box = new Box().radius(3);
        var original = box.boxStyle();
        box.arrange(bounds);
        box.render(context);
        box.style(s -> s.put(RADIUS, 13f).put(TRANSITION_DURATION, 0.1f));
        box.render(context);
        box.tick(new FrameContext(1, 0.025f, 0, FramePhase.ANIMATION));
        assertTrue(box.radius() > 3 && box.radius() < 13);
        assertSame(original, box.boxStyle());
        box.styleClear();
        box.render(context);
        assertEquals(3, box.radius());
        assertSame(original, box.boxStyle());
    }

    @Test
    void stateMetricsInvalidateMeasuredParentButColorsDoNot() {
        var parent = new VBox();
        var box = new Checkbox("Mixed");
        parent.addChild(box);
        parent.applyQueuedMutations();
        var style = new MutableStyle().put(TEXT_COLOR, CHECKED, MutableColor.rgba(1, 0, 0, 1));
        parent.localStyle("Checkbox", style);
        parent.measureCached(layout);
        float before = box.desiredSize().width();
        box.clearInvalidation(InvalidationFlags.ALL);
        parent.clearInvalidation(InvalidationFlags.ALL);
        box.checked(true);
        assertFalse(InvalidationFlags.has(parent.subtreeInvalidationFlags(), InvalidationFlags.LAYOUT));
        style.put(TEXT_SIZE, INDETERMINATE, 28f);
        box.indeterminate(true);
        assertTrue(InvalidationFlags.has(parent.subtreeInvalidationFlags(), InvalidationFlags.LAYOUT));
        parent.measureCached(layout);
        assertTrue(box.desiredSize().width() > before);
        style.remove(TEXT_SIZE, INDETERMINATE);
        assertFalse(style.hasStatefulLayout());
    }

    @Test
    void xmlExportUsesRegistryAndRejectsSilentLoss() {
        var key = StyleKey.of("app.size", Float.class);
        var pack = new StylePack("test").putStyle("Button", new MutableStyle().rendererId("app.button")
                .put(key, INDETERMINATE, 6f));
        var error = assertThrows(IllegalArgumentException.class, () -> StylePackXml.toXmlString(pack));
        assertTrue(error.getMessage().contains("app.size"));
        var registry = StyleKeyRegistry.builtIns().register(new StylePropertyDescriptor<>(
                key, "Size", "Application", 0f, StyleValueCodec.floatingPoint(), ""));
        var restored = StylePackXml.parse(StylePackXml.toXmlString(pack, registry), registry);
        assertEquals(6f, restored.styleFor("Button").get(key, INDETERMINATE, 0f));
        assertEquals("app.button", restored.rendererIdFor("Button", "", List.of()));
    }

    @Test
    void buttonLabelReturnsToDeclaredColorAfterClearingInlineStyle() {
        var button = new Button("A").textColor(1, 0, 0, 1);
        button.localStyle("Button", new MutableStyle().put(TEXT_COLOR, MutableColor.rgba(0, 1, 0, 1)));
        button.style(s -> s.put(TEXT_COLOR, MutableColor.rgba(0, 0, 1, 1)));
        button.render(context);
        assertEquals(1f, button.textColor().b());
        button.styleClear();
        button.render(context);
        assertEquals(1f, button.textColor().r());
        assertEquals(0f, button.textColor().g());
        button.clearCustomTextColor();
        button.render(context);
        assertEquals(1f, button.textColor().g());
        assertFalse(button.hasCustomTextColor());
    }
}
