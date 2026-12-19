package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.interop.ExternRenderContext;
import dev.sixik.unigui.api.interop.WidgetExtern;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.posteffect.UiLayerBounds;
import dev.sixik.unigui.api.posteffect.UiPostEffectBackend;
import dev.sixik.unigui.api.posteffect.UiPostEffectChain;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.interop.WidgetExternAdapter;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.render.SimpleRenderTarget;
import dev.sixik.unigui.widgets.caching.CachedSubtreeWidget;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.data.VirtualTableView;
import dev.sixik.unigui.widgets.effects.PostProcessingLayer;
import dev.sixik.unigui.widgets.feedback.Popup;
import dev.sixik.unigui.widgets.graph.NodeGraph;
import dev.sixik.unigui.widgets.interaction.Checkbox;
import dev.sixik.unigui.widgets.interaction.RadioButton;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.widgets.rendering.RenderToTexture;
import dev.sixik.unigui.widgets.world.WorldCanvas;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import static dev.sixik.unigui.api.input.PointerButton.PRIMARY;
import static dev.sixik.unigui.api.render.DrawCommandType.*;

import static org.junit.jupiter.api.Assertions.*;

class SpecializedPaintTest {
    private final DefaultUIContext ui = new DefaultUIContext();
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(commands);
    private final List<String> order = new ArrayList<>();

    @Test
    void renderEntryPointsCannotBypassThePaintContract() throws NoSuchMethodException {
        for (String name : List.of("render", "renderCached")) {
            assertTrue(Modifier.isFinal(WidgetBase.class.getMethod(name, RenderContext.class).getModifiers()), name);
        }
    }

    @Test
    void nestedContextKeepsParentStateWhenTheParentReusesItsTransformLayer() {
        var backend = new Backend();
        var box = new Box();
        box.transform().position().set(7, 8);
        context.backend(backend).pixelScale(1.5f);
        context.pushOpacity(0.5f);
        context.pushTextPixelSnap(false);
        context.pushTransform(new MutableRect(1, 2, 30, 40), box.transform());
        var target = new DrawList();
        var nested = DefaultRenderContext.nested(target, context);
        context.popTransform();
        context.popTextPixelSnap();
        context.popOpacity();
        context.pushTransform(new MutableRect(), null);
        assertSame(backend, nested.backend());
        assertSame(target, nested.drawList());
        assertEquals(1.5f, nested.pixelScale());
        assertFalse(nested.textPixelSnapEnabled());
        assertEquals(1, nested.transformStack().size());
        assertEquals(30, nested.transformStack().get(0).bounds().width());
        assertEquals(7, nested.transformStack().get(0).transform().position().x());
        nested.pushOpacity(0.5f);
        assertEquals(0.25f, nested.opacityMultiplier());
        nested.popOpacity();
        assertEquals(0.5f, nested.opacityMultiplier());
        context.popTransform();
        assertBalanced();
    }

    @Test
    void changingLabelSideKeepsBothIndicatorsAndTextVerticallyCentered() {
        for (boolean left : new boolean[]{false, true}) {
            for (WidgetBase control : List.of(new Checkbox("Check").labelLeft(left), new RadioButton("Radio").labelLeft(left))) {
                commands.clear();
                layout(control, 120, 21);
                control.render(context);
                var label = commands.commands().stream().filter(c -> c.type() == TEXT).findFirst().orElseThrow().bounds();
                var type = control instanceof Checkbox ? ROUNDED_RECT : CIRCLE;
                var mark = commands.commands().stream().filter(c -> c.type() == type).findFirst().orElseThrow().bounds();
                assertEquals(mark.y() + mark.height() / 2, label.y() + label.height() / 2, 0.001f);
                assertEquals(left, label.x() < mark.x());
            }
        }
    }

    private void layout(WidgetBase root, float width, float height) {
        root.setUiContextInternal(ui);
        root.measure(new LayoutContext(width, height));
        root.arrange(new MutableRect(0, 0, width, height));
    }

    private Widget hit(Widget root, float x, float y) {
        return ui.hitTester().hitTest(root, x, y).orElseThrow().widget();
    }

    private static PointerPressedEvent press(Widget widget, int id, float x, PointerButton button) {
        return new PointerPressedEvent(widget, x, 5, x, 5, id, button);
    }

    private static PointerReleasedEvent release(Widget widget, int id, float x, PointerButton button) {
        return new PointerReleasedEvent(widget, x, 5, x, 5, id, button);
    }

    private void assertBalanced() {
        assertEquals(1, context.opacityMultiplier());
        assertTrue(context.textPixelSnapEnabled());
        assertTrue(context.transformStack().isEmpty());
        int depth = 0;
        for (var cmd : commands.commands()) {
            if (cmd.type() == PUSH_CLIP) depth++;
            if (cmd.type() == POP_CLIP) depth--;
            assertTrue(depth >= 0);
        }
        assertEquals(0, depth);
    }

    @Test
    void listSeparatesOwnerAndClippedLayersWithoutRepeatingTheOwner() {
        var list = new VirtualListView().itemHeight(20).itemCount(1)
                .itemFactory(i -> new Box().renderer((draw, row) -> order.add("row")));
        list.renderer((draw, widget) -> order.add("owner"));
        list.backgroundRenderer((draw, widget) -> order.add("below"));
        list.foregroundRenderer((draw, widget) -> order.add("above"));
        layout(list, 100, 60);
        list.render(context);
        assertEquals(List.of("owner", "below", "row", "above"), order);
        assertBalanced();
    }

    @Test
    void listFailureRestoresClipOpacityAndSnapBeforeRetry() {
        var list = new VirtualListView().itemHeight(20).itemCount(10);
        list.opacity(0.3f);
        list.foregroundRenderer((draw, widget) -> { throw new IllegalStateException(); });
        layout(list, 100, 60);
        assertThrows(IllegalStateException.class, () -> list.render(context));
        assertBalanced();
        list.foregroundRenderer(null).render(context);
        assertBalanced();
    }

    @Test
    void gridRecomputesColumnsFromTheCurrentBoundsAndExcludesTheLastGap() {
        var list = new VirtualListView().grid(true).itemCount(4).gridCellWidth(50).gridCellHeight(20);
        list.layoutStyle().rowGap(4);
        layout(list, 100, 44);
        assertEquals(2, list.gridColumns());
        assertEquals(0, list.maxScrollY());
        assertFalse(list.children().contains(list.verticalScrollBar()));
        list.arrange(new MutableRect(0, 0, 100, 43));
        assertEquals(1, list.gridColumns());
        list.scrollTo(1000);
        assertEquals(49, list.scrollY());
        assertEquals(list.maxScrollY(), list.scrollY());
        list.arrange(new MutableRect(0, 0, 100, 44));
        assertEquals(2, list.gridColumns());
        assertEquals(0, list.scrollY());
    }

    @Test
    void recycledRowsReturnToTheirOwnIndexAndReleaseOldContext() {
        var list = new VirtualListView().itemCount(200).itemHeight(10).overscan(0)
                .offscreenCacheSize(8).itemFactory(i -> new Box());
        layout(list, 100, 20);
        var first = (WidgetBase) list.children().get(0);
        list.scrollTo(500).arrange(new MutableRect(0, 0, 100, 20));
        assertNull(first.parent());
        assertNull(first.uiContext());
        assertNotSame(first, list.children().get(0));
        list.scrollTo(0).arrange(new MutableRect(0, 0, 100, 20));
        assertSame(first, list.children().get(0));
        assertSame(ui, first.uiContext());
        list.itemCount(0);
        assertTrue(list.children().isEmpty());
        assertNull(first.parent());
    }

    @Test
    void listDoesNotReclaimOrDisposeRowsAdoptedByAnotherContainer() {
        var disposed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Widget, Boolean>());
        var list = new VirtualListView().itemCount(200).itemHeight(10).overscan(0)
                .offscreenCacheSize(8).itemFactory(i -> new Box() {
                    @Override public void dispose() { disposed.add(this); super.dispose(); }
                });
        layout(list, 100, 20);
        var first = list.children().get(0);
        var second = list.children().get(1);
        list.scrollTo(500).arrange(new MutableRect(0, 0, 100, 20));
        var owner = new Box();
        owner.addChild(first);
        owner.addChild(second);
        owner.applyQueuedMutations();
        list.arrange(new MutableRect(0, 0, 100, 10));
        list.scrollTo(0).arrange(new MutableRect(0, 0, 100, 10));
        assertSame(owner, first.parent());
        assertNotSame(first, list.children().get(0));
        list.offscreenCacheSize(0);
        assertSame(owner, second.parent());
        assertFalse(disposed.contains(first));
        assertFalse(disposed.contains(second));
    }

    @Test
    void overscanCannotReceivePointerInputThroughPadding() {
        var list = new VirtualListView().itemHeight(10).itemCount(100).overscan(2).itemFactory(i -> new Box());
        list.layoutStyle().padding(EdgeInsets.all(6));
        layout(list, 100, 52);
        list.scrollTo(40).arrange(new MutableRect(0, 0, 100, 52));
        assertSame(list, hit(list, 10, 3));
        assertInstanceOf(Box.class, hit(list, 10, 8));
        assertSame(list, hit(list, 10, 49));
        assertSame(list, hit(list, 84, 25));
        assertSame(list.verticalScrollBar(), hit(list, 91, 25));
    }

    @Test
    void failedFactoryCannotStealASlotOrLeaveStaleRowsInTheSnapshot() {
        var owned = new Box();
        var popup = new Popup().content(owned);
        var list = new VirtualListView().itemCount(50).overscan(0).itemHeight(10)
                .itemFactory(i -> i == 10 ? owned : new Box());
        layout(list, 120, 30);
        var old = list.children().get(0);
        list.scrollTo(100);
        assertThrows(IllegalArgumentException.class, () -> list.arrange(new MutableRect(0, 0, 120, 30)));
        assertSame(popup, owned.parent());
        assertNull(old.parent());
        assertFalse(list.children().contains(old));
    }

    @Test
    void selectionResolvesCombinedDisabledStateAndStyleClear() {
        var list = new VirtualListView().itemCount(5).itemHeight(10).selectIndex(1);
        list.style(s -> s.put(StyleKeys.ACCENT_COLOR, WidgetState.DISABLED.and(WidgetState.SELECTED),
                MutableColor.rgba(0.123f, 0, 0, 1)));
        list.enabled(false);
        layout(list, 120, 60);
        list.render(context);
        assertEquals(1, commands.commands().stream().filter(c -> c.type() == RECT
                && c.paint().color().r() == 0.123f && c.bounds().y() == 10).count());
        commands.clear();
        list.styleClear().render(context);
        assertFalse(commands.commands().stream().anyMatch(c -> c.type() == RECT && c.paint().color().r() == 0.123f));
    }

    private VirtualTableView table() {
        return new VirtualTableView().addColumn("Name", 60).addColumn("Value", 50)
                .rowCount(100).rowHeight(10).headerHeight(10).overscan(0);
    }

    @Test
    void tableSettlesBothScrollBarsBeforeFirstRealizationAndAfterResize() {
        var table = table();
        layout(table, 120, 41);
        assertEquals(List.of(table.verticalScrollBar(), table.horizontalScrollBar()), table.children());
        assertEquals(4, table.maxScrollX());
        assertEquals(977, table.maxScrollY());
        assertEquals(4, table.realizedRowCount());
        table.scrollTo(2000);
        assertEquals(table.maxScrollY(), table.scrollY());
        table.arrange(new MutableRect(0, 0, 124, 41));
        assertEquals(List.of(table.verticalScrollBar()), table.children());
        assertEquals(969, table.scrollY());
        table.scrollTo(0);
        assertEquals(5, table.realizedRowCount());
    }

    @Test
    void tableHeaderAndBodyAreIndependentAndTheOwnerReplacesBoth() {
        var table = table().headerRenderer((draw, widget) -> order.add("header"))
                .rowsRenderer((draw, widget) -> {
                    assertFalse(draw.context().textPixelSnapEnabled());
                    order.add("rows");
                });
        table.verticalScrollBar().renderCachingEnabled(false).renderer((draw, widget) -> order.add("bar"));
        layout(table, 160, 70);
        table.render(context);
        assertEquals(List.of("header", "rows", "bar"), order);
        order.clear();
        table.renderer((draw, widget) -> order.add("owner"));
        table.render(context);
        assertEquals(List.of("owner", "bar"), order);
        assertBalanced();
    }

    @Test
    void exceptionFromBodyRendererRestoresClipAndTextSnap() {
        var table = table().rowsRenderer((draw, widget) -> { throw new IllegalStateException(); });
        layout(table, 160, 70);
        assertThrows(IllegalStateException.class, () -> table.render(context));
        assertBalanced();
    }

    @Test
    void columnResizeAndHeaderDragReleaseOnlyTheirOwner() {
        var table = table();
        layout(table, 160, 80);
        table.handle(press(table, 3, 60, PRIMARY));
        assertTrue(table.resizingColumn());
        table.handle(new PointerMovedEvent(table, 85, 5, 85, 5, 4));
        table.handle(release(table, 4, 85, PRIMARY));
        assertEquals(60, table.columnWidth(0));
        assertSame(table, ui.capturedPointer(3));
        table.handle(release(table, 3, 72, PRIMARY));
        assertEquals(72, table.columnWidth(0));
        assertNull(ui.capturedPointer(3));
        table.handle(press(table, 5, 12, PRIMARY));
        assertSame(table, ui.capturedPointer(5));
        table.visibility(Visibility.HIDDEN);
        assertNull(ui.capturedPointer(5));
        table.visibility(Visibility.VISIBLE);
        table.handle(press(table, 6, 72, PRIMARY));
        table.setUiContextInternal(null);
        assertFalse(table.resizingColumn());
        assertNull(ui.capturedPointer(6));
    }

    @Test
    void graphUsesOneOwnerPassAndPreservesChildrenAndZoomDuringReplay() {
        var graph = new NodeGraph().viewport(0, 0, 2);
        var child = new Box().renderer((draw, widget) -> {
            order.add("child");
            draw.rectFilled(10, 10, 5, 5, MutableColor.rgba(1, 0, 0, 1));
        });
        var node = graph.addItem("a", child, 5, 5).size(40, 30);
        graph.renderer((draw, widget) -> order.add("owner"));
        graph.foregroundRenderer((draw, widget) -> order.add("overlay"));
        layout(graph, 200, 120);
        graph.render(context);
        assertEquals(List.of("owner", "child", "overlay"), order);
        assertEquals(2, commands.commands().get(1).transform().scale().x());
        commands.clear();
        graph.render(context);
        assertEquals(2, commands.commands().get(1).transform().scale().x());
        assertSame(child, hit(graph, 35, 35));
        node.visible(false);
        assertSame(graph, hit(graph, 35, 35));
        assertBalanced();
    }

    @Test
    void worldHitTestFollowsLiveAnchorOrderAndZoomVisibility() {
        var world = new WorldCanvas();
        var front = new Box().renderer((draw, widget) -> order.add("front"));
        var back = new Box().renderer((draw, widget) -> order.add("back"));
        front.renderCachingEnabled(false);
        back.renderCachingEnabled(false);
        front.layoutStyle().zIndex(1);
        var marker = world.anchorLayer().add("front", 40, 40, front).screenSize(20, 20).pivot(0, 0);
        world.anchorLayer().add("back", 40, 40, back).screenSize(20, 20).pivot(0, 0);
        layout(world, 120, 100);
        world.render(context);
        assertEquals(List.of("back", "front"), order);
        assertSame(front, hit(world, 45, 45));
        front.layoutStyle().zIndex(-1);
        order.clear();
        world.render(context);
        assertEquals(List.of("front", "back"), order);
        assertSame(back, hit(world, 45, 45));
        marker.visibleZoomRange(2, 3);
        world.arrange(new MutableRect(0, 0, 120, 100));
        assertEquals(List.of(back), world.hitTestChildren(45, 45));
    }

    @Test
    void worldVisualAndAnchorHaveSeparateLifetimes() {
        var world = new WorldCanvas();
        world.addWorldLayer((canvas, draw) -> order.add("layer"));
        var anchor = new Box().renderer((draw, widget) -> order.add("anchor"));
        world.anchorLayer().add("a", 40, 40, anchor).screenSize(20, 20);
        layout(world, 120, 100);
        world.render(context);
        assertEquals(List.of("layer", "anchor"), order);
        anchor.renderCachingEnabled(false);
        order.clear();
        world.renderer((draw, widget) -> order.add("owner"));
        world.render(context);
        assertEquals(List.of("owner", "anchor"), order);
        assertThrows(IllegalArgumentException.class, () -> world.anchorLayer().add("dup", 0, 0, anchor));
        assertEquals(1, world.anchorLayer().size());
        assertBalanced();
    }

    @Test
    void graphAndWorldPreserveClipAndReleaseCaptureOnDetach() {
        for (WidgetBase root : List.of(new NodeGraph(), new WorldCanvas())) {
            layout(root, 100, 60);
            root.renderer((draw, widget) -> { throw new IllegalStateException(); });
            assertThrows(IllegalStateException.class, () -> root.render(context));
            assertBalanced();
            var button = root instanceof NodeGraph ? PointerButton.MIDDLE : PRIMARY;
            root.handle(press(root, 3, 5, button));
            root.handle(press(root, 4, 5, button));
            assertSame(root, ui.capturedPointer(3));
            assertNull(ui.capturedPointer(4));
            root.setUiContextInternal(null);
            assertNull(ui.capturedPointer(3));
        }
    }

    @Test
    void directTexturePaintHonorsOwnerChildAndDisplayFlag() {
        var body = new Box().renderer((draw, widget) -> order.add("child"));
        body.renderCachingEnabled(false);
        var texture = new RenderToTexture(body).painter((ctx, w, h) -> {
            assertEquals(2, ctx.transformStack().size());
            assertEquals(0.5f, ctx.opacityMultiplier());
            order.add("painter");
        });
        texture.opacity(0.5f);
        layout(texture, 100, 80);
        texture.render(context);
        assertEquals(List.of("painter", "child"), order);
        order.clear();
        texture.renderer((draw, widget) -> order.add("renderer"));
        texture.render(context);
        assertEquals(List.of("renderer", "child"), order);
        order.clear();
        texture.displayed(false).render(context);
        assertTrue(order.isEmpty());
        assertBalanced();
    }

    @Test
    void textureSlotRejectsCyclesAndOccupiedWidgetsBeforeDetach() {
        var content = new Box();
        var root = new Box();
        var texture = new RenderToTexture(content);
        root.addChild(texture);
        layout(root, 100, 80);
        var other = new Popup().content(new Box());
        assertThrows(IllegalArgumentException.class, () -> texture.content(root));
        assertThrows(IllegalArgumentException.class, () -> texture.content(other.content()));
        assertSame(texture, content.parent());
        assertSame(content, texture.content());
        texture.content(null);
        assertNull(content.parent());
        assertNull(content.uiContext());
    }

    @Test
    void hiddenCacheDoesNotRunAndUndisplayedCacheStillRefreshes() {
        var backend = new Backend();
        context.backend(backend);
        var cached = new CachedSubtreeWidget(new Box().backgroundVisible(true));
        layout(cached, 100, 80);
        cached.visible(false);
        cached.render(context);
        assertEquals(0, cached.cacheStats().renderCalls());
        cached.visible(true);
        cached.displayed(false);
        cached.render(context);
        assertNotNull(cached.cachedTexture());
        assertEquals(0, commands.size());
        cached.displayed(true);
        cached.render(context);
        assertEquals(1, cached.cacheStats().cacheHits());
        assertEquals(1, cached.cacheStats().textureRenders());
        assertEquals(TEXTURE, commands.commands().get(0).type());
        assertBalanced();
    }

    @Test
    void customTextureRendererSeesTheCompletedTargetExactlyOnce() {
        var backend = new Backend();
        context.backend(backend);
        var texture = new RenderToTexture(new Box().renderer((draw, widget) -> order.add("child")));
        texture.painter((ctx, w, h) -> order.add("painter"));
        texture.renderer((draw, widget) -> {
            assertNotNull(texture.texture());
            assertEquals(1, backend.calls);
            order.add("owner");
        });
        layout(texture, 100, 80);
        texture.render(context);
        assertEquals(List.of("painter", "child", "owner"), order);
        assertEquals(0, commands.size());
        assertBalanced();
    }

    @Test
    void failedDirectPainterCannotLeakItsTransformOrOpacity() {
        var texture = new RenderToTexture().painter((ctx, w, h) -> { throw new IllegalStateException(); });
        texture.opacity(0.25f);
        layout(texture, 80, 60);
        assertThrows(IllegalStateException.class, () -> texture.render(context));
        assertBalanced();
    }

    @Test
    void cachedLeafNeverReplaysPartialCommandsAfterAScaleFailure() {
        var runs = new AtomicInteger();
        var leaf = new Box().renderer((draw, widget) -> {
            runs.incrementAndGet();
            draw.rectFilled(0, 0, 10, 10, MutableColor.rgba(1, 1, 1, 1));
            if (draw.context().pixelScale() == 2) throw new IllegalStateException();
            draw.rectFilled(10, 0, 10, 10, MutableColor.rgba(0, 0, 0, 1));
        });
        layout(leaf, 20, 10);
        leaf.renderCached(context);
        commands.clear();
        context.pixelScale(2);
        assertThrows(IllegalStateException.class, () -> leaf.renderCached(context));
        context.pixelScale(1);
        leaf.renderCached(context);
        assertEquals(2, commands.size());
        assertEquals(3, runs.get());
        assertBalanced();
    }

    @Test
    void postProcessingUsesOneOwnerAndPreservesDirectFallback() {
        var layer = new PostProcessingLayer().effect("test");
        layer.renderer((draw, widget) -> order.add("owner"));
        layer.addChild(new Box().renderer((draw, widget) -> order.add("child")));
        layout(layer, 80, 60);
        layer.render(context);
        assertEquals(List.of("owner", "child"), order);
        assertBalanced();
    }

    @Test
    void postEffectAndFallbackUseTheSameRecordedChildInDifferentCoordinates() {
        var backend = new Backend();
        context.backend(backend).pixelScale(2);
        var layer = new PostProcessingLayer().effect("test").effectScale(0.5f);
        layer.opacity(0.5f);
        var child = new Box().renderer((draw, widget) -> {
            assertEquals(2, draw.context().pixelScale());
            assertFalse(draw.context().textPixelSnapEnabled());
            draw.rectFilled(20, 30, 12, 14, MutableColor.rgba(1, 0, 0, 1));
        });
        child.renderCachingEnabled(false);
        layer.addChild(child);
        layer.arrange(new MutableRect(20, 30, 80, 60));
        context.pushTextPixelSnap(false);
        try {
            layer.render(context);
        } finally {
            context.popTextPixelSnap();
        }
        assertEquals(1, commands.size());
        var pass = commands.commands().get(0).customDraw();
        pass.draw(backend);
        assertEquals(20, backend.last.commands().get(0).bounds().x());
        assertEquals(0.5f, backend.last.commands().get(0).paint().color().a());
        backend.effects = true;
        pass.draw(backend);
        assertEquals(0, backend.last.commands().get(0).bounds().x());
        assertEquals(0, backend.last.commands().get(0).bounds().y());
        assertEquals(0.5f, backend.bounds.scale());
        assertBalanced();
    }

    @Test
    void editorUsesTheVisibleColumnIntersectionAndDetachesOnCommit() {
        var table = table().editable(true);
        layout(table, 94, 70);
        table.scrollXTo(30).beginEdit(0, 1);
        var editor = assertInstanceOf(TextField.class, table.children().get(0));
        assertSame(table, editor.parent());
        assertSame(ui, editor.uiContext());
        assertEquals(30, editor.layoutBounds().x());
        assertEquals(50, editor.layoutBounds().width());
        assertSame(table, hit(table, 35, 15));
        table.scrollTo(100);
        assertEquals(0, editor.layoutBounds().height());
        table.commitEdit();
        assertFalse(table.children().contains(editor));
        assertNull(editor.parent());
        assertNull(editor.uiContext());
    }

    @Test
    void externCommandsReceiveTransformAndOpacityOnceOnReplay() {
        var runs = new AtomicInteger();
        var widget = new WidgetExternAdapter(new WidgetExtern() {
            @Override
            public void render(ExternRenderContext target) {
                runs.incrementAndGet();
                target.render().rectFilled(0, 0, 12, 12, MutableColor.rgba(1, 0, 0, 1));
            }
        });
        widget.opacity(0.5f);
        widget.transform().position().set(5, 10);
        layout(widget, 80, 60);
        widget.renderCached(context);
        widget.renderCached(context);
        assertEquals(1, runs.get());
        assertEquals(2, commands.size());
        for (var cmd : commands.commands()) {
            assertEquals(1, cmd.transformStackSize());
            assertEquals(5, cmd.transformStack().get(0).transform().position().x());
            assertEquals(0.5f, cmd.paint().color().a());
        }
        widget.visible(false);
        widget.render(context);
        assertEquals(1, runs.get());
        assertBalanced();
    }

    @Test
    void failingExternRestoresStateAndDetachesExactlyOnce() {
        var widget = new WidgetExternAdapter(new WidgetExtern() {
            @Override public void render(ExternRenderContext target) { throw new IllegalStateException(); }
            @Override public void dispose() { throw new IllegalStateException(); }
            @Override public void onDetach() { order.add("detach"); }
        });
        layout(widget, 80, 60);
        assertThrows(IllegalStateException.class, () -> widget.render(context));
        assertBalanced();
        widget.renderer((draw, owner) -> draw.rectFilled(0, 0, 1, 1, MutableColor.rgba(1, 0, 0, 1)));
        widget.renderCached(context);
        assertEquals(1, widget.renderCacheCommandCount());
        assertThrows(IllegalStateException.class, widget::dispose);
        widget.dispose();
        assertEquals(List.of("detach"), order);
        assertEquals(0, widget.renderCacheCommandCount());
    }

    private static final class Backend implements RenderBackend, UiPostEffectBackend {
        private boolean effects;
        private DrawList last;
        private UiLayerBounds bounds;
        private int calls;

        @Override public void beginFrame(FrameContext frame) {}
        @Override public void endFrame() {}
        @Override public boolean supportsPostEffects() { return effects; }

        @Override
        public RenderTarget createRenderTarget(int width, int height, RenderTargetOptions options) {
            return new SimpleRenderTarget(width, height);
        }

        @Override
        public void render(DrawList commands, RenderTarget target) {
            calls++;
            last = commands;
        }

        @Override
        public void renderWithPostEffect(DrawList commands, UiLayerBounds bounds, UiPostEffectChain chain) {
            this.bounds = bounds;
            last = commands;
        }
    }
}
