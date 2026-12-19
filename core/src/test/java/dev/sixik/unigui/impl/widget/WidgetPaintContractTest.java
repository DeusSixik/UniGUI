package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.event.FocusGainedEvent;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.style.BoxStyle;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.PanelWidget;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.display.CanvasWidget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.display.Sparkline;
import dev.sixik.unigui.widgets.display.TextureWidget;
import dev.sixik.unigui.widgets.graph.GraphView;
import dev.sixik.unigui.widgets.interaction.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.NORMAL;
import static org.junit.jupiter.api.Assertions.*;

class WidgetPaintContractTest {
    private final DrawList list = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(list);
    private final MutableRect bounds = new MutableRect(0, 0, 180, 50);
    private final LayoutContext layout = new LayoutContext(1000, 400);

    @Test
    void boxStyleCopiesValuesAndDistinguishesAbsenceFromZeroAndFalse() {
        var red = MutableColor.rgba(1, 0, 0, 1);
        var base = BoxStyle.EMPTY.copyWith(BACKGROUND_COLOR, red)
                .copyWith(BORDER_VISIBLE, true).copyWith(BORDER_WIDTH, 3f);
        var patch = BoxStyle.EMPTY.copyWith(BORDER_VISIBLE, false).copyWith(BORDER_WIDTH, 0f);
        var merged = base.merge(patch);
        red.set(0, 0, 0, 0);
        assertEquals(1f, merged.get(BACKGROUND_COLOR, NORMAL, null).r());
        assertEquals(3f, base.get(BORDER_WIDTH, NORMAL, -1f));
        assertEquals(0f, merged.get(BORDER_WIDTH, NORMAL, -1f));
        assertFalse(merged.get(BORDER_VISIBLE, NORMAL, true));
        assertEquals(5f, merged.without(BORDER_WIDTH).get(BORDER_WIDTH, NORMAL, 5f));
        assertThrows(IllegalArgumentException.class, () -> base.copyWith(TEXT_SIZE, 10f));
        var box = new Box().boxStyle(merged);
        box.render(context);
        assertEquals(0f, box.borderWidth());
        assertFalse(box.borderVisible());
        box.boxStyle(base);
        box.render(context);
        assertEquals(3f, box.borderWidth());
        assertTrue(box.borderVisible());
    }

    @Test
    void boxTextureLayersDoNotShareMutableStateWithCallers() {
        var layer = new TextureLayer(null).inset(3);
        var style = BoxStyle.EMPTY.copyWith(BACKGROUND_TEXTURE_GROUP, TextureGroup.create(layer));
        layer.inset(8);
        var first = style.get(BACKGROUND_TEXTURE_GROUP, NORMAL, null);
        assertEquals(3f, first.layers().get(0).insetLeft());
        first.layers().get(0).inset(2);
        assertEquals(3f, style.get(BACKGROUND_TEXTURE_GROUP, NORMAL, null).layers().get(0).insetLeft());
    }

    @Test
    void paintOwnsChildTraversalAndRestoresOpacityEvenOnFailure() {
        var log = new ArrayList<String>();
        var panel = new Box() {
            @Override protected void paintSurface(DrawScope draw) { log.add("surface"); }
            @Override protected void paintContent(DrawScope draw) { log.add("content"); }
            @Override protected void paintForeground(DrawScope draw, boolean custom) { log.add("foreground"); }
        };
        var child = new CanvasWidget().onDraw(c -> log.add("child"));
        child.renderCachingEnabled(false);
        panel.addChild(child);
        panel.opacity(0.5f);
        panel.arrange(bounds);
        panel.render(context);
        assertEquals(List.of("surface", "content", "child", "foreground"), log);
        log.clear();
        panel.renderer((draw, widget) -> log.add("custom"));
        panel.render(context);
        assertEquals(List.of("custom", "child", "foreground"), log);
        panel.renderer((draw, widget) -> { throw new IllegalArgumentException(); });
        assertThrows(IllegalArgumentException.class, () -> panel.render(context));
        assertEquals(1f, context.opacityMultiplier());
    }

    @Test
    void emptyContentStillAllowsCustomDrawingAndHonorsVisibility() {
        for (WidgetBase widget : List.of(new Label(), new TextureWidget(), new PanelWidget(),
                new CanvasWidget(), new Sparkline(), new GraphView(), new ScrollView())) {
            widget.arrange(bounds);
            int[] calls = {0};
            widget.opacity(0.25f).renderer((draw, owner) -> {
                assertEquals(0.25f, draw.context().opacityMultiplier());
                calls[0]++;
            });
            widget.render(context);
            widget.visibility(Visibility.HIDDEN);
            widget.render(context);
            widget.renderCached(context);
            assertEquals(1, calls[0], widget.getClass().getSimpleName());
        }
    }

    @Test
    void tightButtonKeepsVerticalGlyphBleed() {
        var button = new Button("=");
        button.arrange(new MutableRect(10, 20, 18, 18));
        button.render(context);
        var clip = list.commands().stream().filter(c -> c.type() == DrawCommandType.PUSH_CLIP).findFirst().orElseThrow();
        var text = list.commands().stream().filter(c -> c.type() == DrawCommandType.TEXT).findFirst().orElseThrow();
        assertTrue(list.commands().indexOf(clip) < list.commands().indexOf(text));
        assertTrue(clip.bounds().y() < 20);
        assertTrue(clip.bounds().y() + clip.bounds().height() > 38);
    }

    @Test
    void indicatorPaddingAndFocusHaveVisibleEffects() {
        for (ButtonBase<?> button : List.of(new Checkbox("Alpha"), new RadioButton("Alpha"), new ToggleSwitch("Alpha"))) {
            button.measure(layout);
            var initial = button.desiredSize();
            button.layoutStyle().padding(1, 2, 3, 4);
            button.textPadding(5, 6);
            button.measure(layout);
            assertEquals(initial.width() + 14, button.desiredSize().width(), 0.01);
            assertEquals(initial.height() + 18, button.desiredSize().height(), 0.01);
            button.arrange(bounds);
            button.handle(new FocusGainedEvent(button, null));
            button.focusRingVisible(true).renderer((d, w) -> {});
            list.clear();
            button.render(context);
            assertEquals(1, list.size());
            assertTrue(list.commands().get(0).paint().isStroke());
        }
    }

    @Test
    void toggleKeepsDeclaredColorsAcrossInlineOverrides() {
        var button = new ToggleButton("State");
        button.arrange(bounds);
        button.checkedBackground().set(1, 0, 0, 1);
        button.uncheckedBackground().set(0, 1, 0, 1);
        button.checked(true);
        button.render(context);
        assertEquals(1f, button.background().r());
        button.style(s -> s.put(BACKGROUND_COLOR, MutableColor.rgba(0, 0, 1, 1)));
        button.render(context);
        assertEquals(1f, button.background().b());
        button.styleClear();
        button.render(context);
        assertEquals(1f, button.background().r());
        button.checked(false);
        button.render(context);
        assertEquals(1f, button.background().g());
    }

    @Test
    void nestedDrawingRestoresParentTransformAndReleasesScopesOnFailure() {
        var parent = new Box() {
            @Override protected void paintForeground(DrawScope draw, boolean custom) {
                assertSame(transform(), draw.transform());
            }
        };
        var child = new Button("Child");
        child.renderCachingEnabled(false);
        parent.addChild(child);
        parent.arrange(bounds);
        child.renderer((draw, widget) -> {
            assertSame(child.transform(), draw.transform());
            throw new IllegalStateException("child");
        });
        assertThrows(IllegalStateException.class, () -> parent.render(context));
        assertThrows(IllegalStateException.class, () -> context.drawScopes().pop());
        child.renderer((draw, widget) -> assertSame(child.transform(), draw.transform()));
        parent.render(context);
        assertThrows(IllegalStateException.class, () -> context.drawScopes().pop());
        assertEquals(1f, context.opacityMultiplier());
    }
}
