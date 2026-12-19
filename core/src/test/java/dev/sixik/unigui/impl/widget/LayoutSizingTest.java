package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.animation.TransformOrigin;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.layout.*;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.impl.layout.AbsoluteLayoutEngine;
import dev.sixik.unigui.impl.layout.SlotLayout;
import dev.sixik.unigui.impl.layout.engine.DefaultLayoutEngine;
import dev.sixik.unigui.impl.layout.engine.LayoutTreeBuilder;
import dev.sixik.unigui.widgets.containers.*;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class LayoutSizingTest {
    private final LayoutContext context = new LayoutContext(200, 80, 1.5f);
    private final MutableRect bounds = new MutableRect(0, 0, 200, 80);

    static Stream<String> widgetNames() {
        return Schema.builtIns().types().stream().map(type -> type.name().local());
    }

    @ParameterizedTest
    @MethodSource("widgetNames")
    void pivotTracksActualBoundsAcrossSchema(String name) {
        var widget = assertInstanceOf(WidgetBase.class, Schema.builtIns().type(name).orElseThrow().create());
        widget.transformOrigin(TransformOrigin.CENTER);
        for (var slot : List.of(bounds, new MutableRect(2, 4, 113, 51), new MutableRect())) {
            widget.measure(new LayoutContext(slot.width(), slot.height()));
            widget.arrange(slot);
            assertEquals(widget.layoutBounds().width() / 2, widget.transform().pivot().x());
            assertEquals(widget.layoutBounds().height() / 2, widget.transform().pivot().y());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"min-content", "max-content", "fit-content(1)", "fit-content(30)", "50%", "auto"})
    void markupAndJavaRecoverTheSameGeometryAfterFixedWidth(String value) {
        var loaded = Xaml.load("<Label text='aaa bbb' width='" + value + "'/>", Label.class);
        var label = new Label("aaa bbb");
        label.layoutStyle().width(93);
        label.measureCached(context);
        label.layoutStyle().width(switch (value) {
            case "min-content" -> SizeValue.minContent();
            case "max-content" -> SizeValue.maxContent();
            case "fit-content(1)" -> SizeValue.fitContent(1);
            case "fit-content(30)" -> SizeValue.fitContent(30);
            case "50%" -> SizeValue.percent(50);
            default -> SizeValue.auto();
        });
        for (var candidate : List.of(loaded, Xaml.load(Xaml.save(loaded)), Xaml.load(Xaml.saveBaml(loaded)))) {
            for (var request : List.of(context, new LayoutContext(Float.POSITIVE_INFINITY, 50), context)) {
                label.measureCached(request);
                candidate.measureCached(request);
                assertEquals(label.desiredSize(), candidate.desiredSize());
                assertEquals(SlotLayout.placeChild(label, 0, 0, 200, 80).width(),
                        SlotLayout.placeChild(candidate, 0, 0, 200, 80).width());
            }
        }
    }

    @Test
    void firstZeroBoundsStartTransitionsEvenInSpecializedContainers() {
        for (var host : List.of(new FlexBox(), new GridBox(), new StackPanel(), new VBox(), new WrapPanel())) {
            host.transformOrigin(TransformOrigin.CENTER).layoutTransition(1);
            host.arrange(new MutableRect());
            host.arrange(new MutableRect(12, 16, 180, 42));
            assertEquals(90, host.transform().pivot().x());
            assertEquals(21, host.transform().pivot().y());
            assertNotNull(host.layoutTransitionAnimation(), host.getClass().getSimpleName());
            assertEquals(-12, host.layoutTransitionAnimation().offsetX());
        }
    }

    @Test
    void intrinsicWidthsAgreeAcrossMeasurementSlotsFlexGridAndAbsolute() {
        var label = new Label("aaa bbb");
        float min = label.minContentSize().width();
        float max = label.maxContentSize().width();
        assertTrue(max > min && min > 0);
        for (var width : List.of(SizeValue.minContent(), SizeValue.maxContent(),
                SizeValue.fitContent(1), SizeValue.fitContent(max - 2), SizeValue.fitContent(300))) {
            float expected = width.isMinContent() ? min : width.isMaxContent() ? max
                    : Math.max(min, Math.min(width.value(), max));
            label.layoutStyle().width(97).width(width).flexShrink(0);
            assertWidth(label, expected);
            for (var host : List.of(new HBox(), new VBox(), new GridBox(), new StackPanel())) {
                var child = new Label("aaa bbb");
                child.layoutStyle().width(width).flexShrink(0);
                host.addChild(child);
                host.applyQueuedMutations();
                host.measure(context);
                host.arrange(bounds);
                assertEquals(expected, child.layoutBounds().width(), host.getClass().getSimpleName() + " " + width);
            }
        }
    }

    @Test
    void intrinsicLimitsConstrainFixedAndStretchedSizes() {
        var label = new Label("aaa bbb");
        float min = label.minContentSize().width();
        float max = label.maxContentSize().width();
        label.layoutStyle().width(1).minWidth(SizeValue.minContent());
        assertWidth(label, min);
        label.layoutStyle().width(100).minWidth(0).maxWidth(SizeValue.maxContent());
        assertWidth(label, max);
        label.layoutStyle().width(SizeValue.auto()).maxWidth(SizeValue.minContent());
        assertWidth(label, min);
    }

    private void assertWidth(Label label, float expected) {
        label.measureCached(context);
        assertEquals(expected, label.desiredSize().width(), "measure");
        assertEquals(expected, SlotLayout.placeChild(label, 0, 0, 200, 80).width(), "slot");
        assertEquals(expected, SlotLayout.preferredWidth(label, 200), "dock");
        assertEquals(expected, AbsoluteLayoutEngine.resolveRect(label, bounds).width(), "absolute");
        var tree = new LayoutTreeBuilder().build(label);
        assertEquals(expected, DefaultLayoutEngine.INSTANCE.compute(tree, LayoutInput.of(200, 80)).rootResult().width(), "snapshot");
        label.measureCached(context);
        assertEquals(expected, label.desiredSize().width(), "repeat");
    }

    @Test
    void wrappedHeightUsesTheResolvedWidthAndDirectMeasureInvalidatesCachedValues() {
        var label = new Label("aaa bbb");
        label.wrap(true);
        label.layoutStyle().width(SizeValue.minContent());
        label.measure(context);
        float wrappedHeight = label.desiredSize().height();
        label.layoutStyle().width(SizeValue.maxContent());
        label.measure(context);
        assertTrue(wrappedHeight > label.desiredSize().height());
        label.layoutStyle().width(SizeValue.percent(50));
        label.clearInvalidation(InvalidationFlags.LAYOUT);
        label.measureCached(context);
        assertEquals(100, label.desiredSize().width());
        label.measure(new LayoutContext(50, 80));
        assertEquals(25, label.desiredSize().width());
        label.measureCached(context);
        assertEquals(100, label.desiredSize().width());
    }

    @Test
    void declaredMinimumWinsOverASmallerMeasureRequest() {
        var label = new Label("text");
        label.layoutStyle().minWidth(40);
        label.measure(new LayoutContext(20, 80));
        assertEquals(40, label.desiredSize().width());
    }

    @Test
    void indefinitePercentagesKeepNaturalSizeAndFiniteCoordinates() {
        var label = new Label("text");
        var free = new LayoutContext(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);
        label.measure(free);
        var natural = label.desiredSize();
        label.layoutStyle().size(120, 18).sizePercent(50, 25);
        label.measureCached(free);
        assertEquals(natural, label.desiredSize());
        assertEquals(natural.width(), SlotLayout.placeChild(label, 0, 0, Float.POSITIVE_INFINITY, 40).width());
        label.measureCached(context);
        assertEquals(100, label.desiredSize().width());
        assertEquals(20, label.desiredSize().height());
        label.layoutStyle().size(SizeValue.auto(), SizeValue.auto());
        label.measureCached(free);
        assertEquals(natural, label.desiredSize());
    }
}
