package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.animation.TransitionSpec;
import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.event.PointerEnteredEvent;
import dev.sixik.unigui.api.event.PointerExitedEvent;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.style.MutableStyle;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.TrackWidget;
import dev.sixik.unigui.widgets.containers.Border;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.*;
import dev.sixik.unigui.widgets.feedback.*;
import dev.sixik.unigui.widgets.interaction.ScrollBar;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.render.DrawCommandType.*;
import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.HOVERED;
import static org.junit.jupiter.api.Assertions.*;

class TrackAndPrimitiveTest {
    private final MutableColor red = MutableColor.rgba(1, 0, 0, 1);
    private final MutableColor blue = MutableColor.rgba(0, 0, 1, 1);
    private final DrawList list = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(list);
    private final LayoutContext layout = new LayoutContext(400, 300);
    private final FrameContext frame = new FrameContext(1, 0.25f, 0, FramePhase.ANIMATION);

    private void draw(Widget widget, float w, float h) {
        list.clear();
        widget.measure(layout);
        widget.arrange(new MutableRect(0, 0, w, h));
        widget.render(context);
        assertEquals(1f, context.opacityMultiplier());
    }

    private DrawCommand command(int index) {
        return list.commands().get(index);
    }

    private List<Widget> copies(Widget widget) {
        return List.of(Xaml.load(Xaml.save(widget)), Xaml.load(Xaml.saveBaml(widget)));
    }

    @Test
    void noOuterSurfaceInJavaOrMarkup() {
        var schema = Schema.builtIns();
        for (var name : List.of("Slider", "ScrollBar", "ProgressBar", "LoadingIndicator", "Spinner")) {
            var type = schema.type(name).orElseThrow();
            assertFalse(SurfaceWidget.class.isAssignableFrom(type.javaType()), name);
            assertTrue(TrackWidget.class.isAssignableFrom(type.javaType()), name);
            for (String key : List.of("background", "border", "boxVisualEnabled", "backgroundShader", "Shader.Speed")) {
                assertTrue(type.property(key).isEmpty(), name + "." + key);
            }
            assertTrue(type.property("themeEnabled").isPresent());
            assertEquals(LoadingIndicator.class.isAssignableFrom(type.javaType()), type.property("radius").isPresent());
        }
        assertInstanceOf(Box.class, Xaml.load("<Border><Label/></Border>"));
    }

    @Test
    void partColorsUseTheCascadeWithoutWritingBackIntoTheWidget() {
        var theme = new MutableStyle().put(TRACK_COLOR, red).put(ACCENT_COLOR, red);
        var parent = new Box();
        parent.setUiContextInternal(new DefaultUIContext().theme(type -> theme));
        var progress = new ProgressBar().value(0.5f);
        parent.addChild(progress);
        parent.applyQueuedMutations();
        var local = progress.trackColor();
        draw(progress, 100, 20);
        assertEquals(1, command(0).paint().color().r());
        assertEquals(0.16f, local.r());
        parent.localStyle("ProgressBar", new MutableStyle().put(TRACK_COLOR, blue));
        draw(progress, 100, 20);
        assertEquals(1, command(0).paint().color().b());
        local.set(0, 1, 0, 1);
        progress.style(s -> s.put(TRACK_COLOR, HOVERED, red));
        progress.handle(new PointerEnteredEvent(progress, 1, 1, 1, 1, 1));
        draw(progress, 100, 20);
        assertEquals(1, command(0).paint().color().r());
        progress.styleClear();
        progress.themeEnabled(false);
        draw(progress, 100, 20);
        assertSame(local, progress.trackColor());
        assertEquals(1, command(0).paint().color().g());
        assertEquals(0.25f, command(1).paint().color().r());
    }

    @Test
    void verticalSliderSeparatesTrackFillAndThumb() {
        var slider = new Slider().orientation(Orientation.VERTICAL).value(0.26f).step(0.25f);
        slider.style(s -> s.put(TRACK_THICKNESS, 4f).put(THUMB_THICKNESS, 10f)
                .put(THUMB_RADIUS, 0f).put(BACKGROUND_VISIBLE, true).put(BORDER_VISIBLE, true));
        draw(slider, 18, 100);
        assertEquals(3, list.size());
        assertEquals(7, command(0).bounds().x());
        assertEquals(4, command(0).bounds().width());
        assertEquals(25, command(1).bounds().height());
        assertEquals(75, command(1).bounds().y());
        assertEquals(70, command(2).bounds().y());
        assertEquals(10, command(2).bounds().height());
        assertEquals(0, command(2).radius());
        draw(slider.value(0), 18, 100);
        assertEquals(2, list.size());
    }

    @Test
    void scrollThumbUsesLocalStateSizesWithoutResizingHitArea() {
        var bar = new ScrollBar().range(0, 80).pageSize(20).value(40)
                .idleThickness(2).hoverThickness(7).hoverAnimation(TransitionSpec.INSTANT);
        bar.thumbHoverColor().set(blue);
        bar.style(s -> s.put(TRACK_THICKNESS, 4f).put(THUMB_RADIUS, 0f));
        draw(bar, 10, 100);
        assertEquals(2, list.size());
        assertEquals(4, command(0).bounds().width());
        assertEquals(2, command(0).radius());
        assertEquals(2, command(1).bounds().width());
        assertEquals(40, command(1).bounds().y());
        assertEquals(20, command(1).bounds().height());
        bar.handle(new PointerEnteredEvent(bar, 1, 1, 1, 1, 1));
        draw(bar, 10, 100);
        assertEquals(7, command(1).bounds().width());
        assertEquals(3, command(1).bounds().x());
        assertEquals(0, command(1).radius());
        assertEquals(1, command(1).paint().color().b());
        assertEquals(10, bar.layoutBounds().width());
        bar.handle(new PointerExitedEvent(bar, 1, 1, 1, 1, 1));
        draw(bar, 10, 5);
        assertEquals(2, command(1).bounds().width());
        assertEquals(5, command(1).bounds().height());
    }

    @Test
    void scrollBarAndOutlineSurviveBothFormats() {
        var scroll = Xaml.load("<ScrollBar max='80' pageSize='20' value='40' thumbColor='#FF0000' idleThickness='5'/>");
        for (var copy : copies(scroll)) {
            var bar = assertInstanceOf(ScrollBar.class, copy);
            assertEquals(40, bar.value());
            draw(bar, 10, 100);
            assertEquals(5, command(1).bounds().width());
            assertEquals(1, command(1).paint().color().r());
        }
        var outline = Xaml.load("<Outline thickness='3' color='#0000FF' radius='7'/>");
        for (var copy : copies(outline)) {
            assertInstanceOf(Border.class, copy);
            draw(copy, 100, 20);
            assertEquals(1, list.size());
            assertEquals(3, command(0).paint().strokeWidth());
            assertEquals(7, command(0).radius());
            assertEquals(1, command(0).paint().color().b());
        }
    }

    @Test
    void progressClipsOnlyTheMovingSegmentToTheActualTrack() {
        var bar = new ProgressBar().orientation(Orientation.VERTICAL).value(0.4f);
        bar.style(s -> s.put(TRACK_THICKNESS, 6f));
        draw(bar, 20, 100);
        assertEquals(2, list.size());
        assertEquals(7, command(0).bounds().x());
        assertEquals(60, command(1).bounds().y(), 0.001f);
        bar.indeterminate(true).tick(frame);
        draw(bar, 20, 100);
        assertEquals(List.of(RECT, PUSH_CLIP, RECT, POP_CLIP), list.commands().stream().map(DrawCommand::type).toList());
        assertEquals(6, command(1).bounds().width());
        assertEquals(7, command(1).bounds().x());
        assertEquals(32, command(2).bounds().height(), 0.001f);
    }

    @Test
    void spinnerRadiusSpeedAndDotCountHaveVisibleEffects() {
        var spinner = new LoadingIndicator().segments(4).phase(0.125f).radius(5);
        draw(spinner, 40, 40);
        var first = command(0).bounds();
        assertEquals(25, first.x() + first.width() / 2, 0.001f);
        assertEquals(4, list.size());
        spinner.tick(frame);
        spinner.speed(2).tick(frame);
        assertEquals(0.875f, spinner.phase());
        spinner.speed(0).tick(frame);
        assertEquals(0.875f, spinner.phase());
        draw(spinner.mode(LoadingIndicator.Mode.DOTS), 70, 20);
        assertEquals(3, list.size());
        draw(spinner.dots(6), 70, 20);
        assertEquals(6, list.size());
        assertTrue(command(0).paint().color().a() != command(1).paint().color().a());
    }

    @Test
    void spinnerStyleDoesNotOverwriteAnExplicitModeDuringLoad() {
        var indicator = Xaml.load("<LoadingIndicator mode='bar' spinnerStyle='ring-arc' accentColor='#0000FF' trackColor='#FF0000'/>");
        for (var copy : copies(indicator)) {
            var bar = assertInstanceOf(LoadingIndicator.class, copy);
            assertEquals(LoadingIndicator.Mode.BAR, bar.mode());
            assertEquals(Spinner.Style.RING_ARC, bar.spinnerStyle());
            draw(bar, 100, 8);
            assertEquals(2, list.size());
            assertEquals(1, command(0).paint().color().r());
            assertEquals(1, command(1).paint().color().b());
        }
    }

    @Test
    void standalonePrimitivesKeepDeclaredZeroAndFalseAgainstTheTheme() {
        var theme = new MutableStyle().put(BORDER_WIDTH, 6f).put(SHAPE_STROKE, true)
                .put(RADIUS, 8f).put(SHAPE_COLOR, blue).put(PATH_STROKE, true);
        var ui = new DefaultUIContext().theme(type -> theme);
        var shape = new Shape().type(Shape.Type.ROUNDED_RECT).stroke(false).color(red).radius(0);
        shape.setUiContextInternal(ui);
        draw(shape, 60, 20);
        assertFalse(command(0).paint().isStroke());
        assertEquals(0, command(0).radius());
        assertEquals(1, command(0).paint().color().r());
        draw(shape.type(Shape.Type.LINE).strokeWidth(3), 60, 20);
        assertTrue(command(0).paint().isStroke());
        assertEquals(3, command(0).paint().strokeWidth());
        var outline = new Border().thickness(0);
        outline.setUiContextInternal(ui);
        draw(outline, 60, 20);
        assertEquals(0, list.size());
        var texture = new TextureWidget(new SimpleTextureHandle("test", 8, 8)).radius(0);
        texture.setUiContextInternal(ui);
        draw(texture, 60, 20);
        assertEquals(0, command(0).radius());
    }

    @Test
    void pathSnapshotPreservesAllVerbsAndColor() {
        var original = Xaml.load("<Path color='#FF0000' data='M 0 1 L 2 3 Q 4 5 6 7 C 8 9 10 11 12 13 Z'/>");
        for (Widget copy : copies(original)) {
            var path = assertInstanceOf(Path.class, copy);
            assertEquals(5, path.path().size());
            assertEquals(13, path.path().elements().get(3).y3());
            assertEquals(VectorPath.Verb.CLOSE, path.path().elements().get(4).verb());
            draw(path, 50, 20);
            assertEquals(0, command(0).paint().color().b());
            draw(path.strokeWidth(0), 50, 20);
            assertEquals(0, list.size());
        }
    }

    @Test
    void separatorMeasuresItsCrossAxisAndClampsPaint() {
        var separator = new Separator().thickness(4);
        separator.color().set(red);
        for (Widget copy : copies(separator)) {
            draw(copy, 100, 3);
            assertEquals(4, copy.desiredSize().height());
            assertEquals(3, command(0).bounds().height());
            assertEquals(0, command(0).paint().color().b());
        }
        draw(separator.orientation(Orientation.VERTICAL), 10, 50);
        assertEquals(4, separator.desiredSize().width());
        draw(separator.thickness(Float.NaN), 10, 50);
        assertEquals(0, list.size());
    }

    @Test
    void chartSnapshotsKeepLineAndBarLabelSettings() {
        var chart = Xaml.load("<Chart fillVisible='false' pointLabelsVisible='true' pointLabelPlacement='below' "
                + "barValuesVisible='false' barValuePlacement='center'/>");
        for (Widget copy : copies(chart)) {
            var restored = assertInstanceOf(Chart.class, copy);
            assertFalse(restored.fillVisible());
            assertTrue(restored.pointLabelsVisible());
            assertEquals(Sparkline.PointLabelPlacement.BELOW, restored.pointLabelPlacement());
            assertFalse(restored.barValuesVisible());
            assertEquals(Chart.BarValuePlacement.CENTER, restored.barValuePlacement());
        }
    }

    @Test
    void allSpinnerStylesRecordFiniteGeometryAndKeepTheSourceColor() {
        for (var style : Spinner.Style.values()) {
            var spinner = new Spinner(style).dots(5).phase(0.25f);
            var before = spinner.accentColor().copy();
            draw(spinner, 100, 40);
            assertTrue(list.size() > 0, style.name());
            for (var command : list.commands()) {
                assertTrue(Float.isFinite(command.bounds().x()) && Float.isFinite(command.bounds().y()), style.name());
            }
            assertEquals(before.a(), spinner.accentColor().a());
        }
    }

    @Test
    void plotsPaintOneSurface() {
        for (Sparkline plot : List.of(new Sparkline(), new Chart())) {
            plot.style(s -> s.put(BACKGROUND_VISIBLE, true).put(BACKGROUND_COLOR, blue)
                    .put(BORDER_VISIBLE, true).put(BORDER_COLOR, red).put(RADIUS, 4f));
            draw(plot, 160, 60);
            assertEquals(2, list.commands().stream().filter(c -> c.type() == ROUNDED_RECT).count());
            assertFalse(command(0).paint().isStroke());
            assertTrue(command(1).paint().isStroke());
        }
    }

    @Test
    void emptyWidgetsStillDispatchOneRendererInsideOpacity() {
        for (WidgetBase widget : List.of(new Slider(), new ScrollBar(), new LoadingIndicator(),
                new ProgressBar(), new Path(), new Border(), new TextureWidget(), new Shape(),
                new Separator(), new Sparkline(), new Chart())) {
            int[] calls = {0};
            widget.opacity(0.25f);
            widget.renderer((draw, owner) -> {
                calls[0]++;
                assertEquals(0.25f, draw.context().opacityMultiplier());
            });
            draw(widget, 100, 20);
            assertEquals(0, list.size());
            widget.visibility(Visibility.HIDDEN);
            draw(widget, 100, 20);
            assertEquals(1, calls[0], widget.getClass().getName());
        }
    }
}
