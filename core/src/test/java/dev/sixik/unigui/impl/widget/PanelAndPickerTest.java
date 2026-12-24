package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.Overflow;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.TreeDisclosureStyle;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.input.TransformHitTester;
import dev.sixik.unigui.impl.layout.ZOrder;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.WrapPanel;
import dev.sixik.unigui.widgets.containers.GridBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.api.layout.AlignContent;
import dev.sixik.unigui.api.layout.FlexDirection;
import dev.sixik.unigui.api.layout.GridTrack;
import dev.sixik.unigui.widgets.docking.DockArea;
import dev.sixik.unigui.widgets.docking.DockPane;
import dev.sixik.unigui.widgets.docking.DockTheme;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Popup;
import dev.sixik.unigui.widgets.feedback.WindowWidget;
import dev.sixik.unigui.widgets.interaction.ColorPicker;
import dev.sixik.unigui.widgets.interaction.DatePicker;
import dev.sixik.unigui.widgets.interaction.SearchableGridPickerWidget;
import dev.sixik.unigui.widgets.navigation.TreeView;
import dev.sixik.unigui.xaml.Xaml;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class PanelAndPickerTest {
    @Test
    void renderOrderIsStableAndNeverMutatesTheTree() {
        var first = new Box();
        var second = new Box();
        var back = new Box();
        Widget[] tree = {first, second, back};
        assertSame(tree, ZOrder.paintSnapshot(tree));
        back.layoutStyle().zIndex(-1);
        assertArrayEquals(new Widget[]{back, first, second}, ZOrder.paintSnapshot(tree));
        assertArrayEquals(new Widget[]{first, second, back}, tree);
    }

    private final DefaultUIContext ui = new DefaultUIContext();
    private final TransformHitTester hitTester = new TransformHitTester();

    private void layout(WidgetBase root, float width, float height) {
        root.setUiContextInternal(ui);
        root.measure(new LayoutContext(width, height));
        root.arrange(new MutableRect(0, 0, width, height));
    }

    private static DrawList paint(Widget root) {
        DrawList list = new DrawList();
        root.render(new DefaultRenderContext(list));
        return list;
    }

    @Test
    void pickerDialogKeepsItsPartsAndAppliesTileGapOnBothAxes() {
        for (float gap : new float[]{6, -2, Float.NaN}) {
            var picker = new SearchableGridPickerWidget<String>("Pick", new Box(), "None", "Select",
                    90, 34, 28, gap, 300, 240) {
                @Override protected String entryIdText(String entry) { return entry; }
                @Override protected String searchText(String entry) { return entry; }
                @Override protected void clearSelectedPreview() {}
                @Override protected void updateSelectedPreview(String entry) {}
                @Override protected void renderEntryIcon(RenderContext context, String entry, float x, float y,
                                                         float size, float opacity, Runnable repaint) {}
            };
            var grid = picker.resultGrid().gridColumns(2);
            assertSame(picker.dialogOverlay().content(), grid.parent());
            assertSame(grid.parent(), picker.searchField().parent());
            picker.entries(List.of("A", "B", "C", "D"));
            layout(grid, 100, 120);
            assertEquals(4, grid.children().size());
            float expected = Float.isNaN(gap) ? 4 : Math.max(0, gap);
            var first = grid.children().get(0).layoutBounds();
            var second = grid.children().get(1).layoutBounds();
            var third = grid.children().get(2).layoutBounds();
            assertEquals((100 + expected) / 2, second.x() - first.x(), 0.001f);
            assertEquals(grid.gridCellHeight() + expected, third.y() - first.y(), 0.001f);
            picker.dispose();
        }
    }

    private Widget hit(Widget root, float x, float y) {
        return hitTester.hitTest(root, x, y).orElseThrow().widget();
    }

    private static PointerPressedEvent press(Widget widget, int id, float x, float y) {
        return new PointerPressedEvent(widget, widget.layoutBounds().x() + x, widget.layoutBounds().y() + y,
                x, y, id, PointerButton.PRIMARY);
    }

    private static PointerReleasedEvent release(Widget widget, int id, float x, float y) {
        return new PointerReleasedEvent(widget, widget.layoutBounds().x() + x, widget.layoutBounds().y() + y,
                x, y, id, PointerButton.PRIMARY);
    }

    @Test
    void clipAndContentShareOneTransformOnPanelsScrollViewsAndDocks() {
        var panel = new Box();
        panel.layoutStyle().overflow(Overflow.HIDDEN);
        var child = new Box();
        child.layoutStyle().size(120, 100);
        panel.addChild(child);
        var scroll = new ScrollView(new Box());
        var dock = new DockingRoot().addDocument("a", "A", new Box());
        for (WidgetBase root : List.of(panel, scroll, dock)) {
            layout(root, 120, 100);
            var body = root.children().get(0);
            ((WidgetBase) body).renderer((draw, widget) ->
                    draw.rectFilled(10, 50, 4, 4, MutableColor.rgba(0.123f, 0, 0, 1)));
            root.transform().position().set(30, 20);
            var commands = paint(root).commands();
            var clip = commands.stream().filter(c -> c.type() == DrawCommandType.PUSH_CLIP).findFirst().orElseThrow();
            var content = commands.stream().filter(c -> c.paint() != null && c.paint().color().r() == 0.123f)
                    .findFirst().orElseThrow();
            for (var command : List.of(clip, content)) {
                assertEquals(1, command.transformStackSize());
                assertEquals(30, command.transformStack().get(0).transform().position().x());
                assertEquals(20, command.transformStack().get(0).transform().position().y());
            }
            assertSame(body, hit(root, 40, 70));
            assertTrue(hitTester.hitTest(root, 10, 50).isEmpty());
        }
    }

    @Test
    void sparseOverlaySlotsSurviveXmlAndBaml() {
        var layer = new OverlayLayer();
        layer.addOverlay(new WindowWidget("one", new Box()));
        layer.addOverlay(new WindowWidget("two", new Box()));
        for (Widget copy : List.of(Xaml.load(Xaml.save(layer)), Xaml.load(Xaml.saveBaml(layer)))) {
            var restored = assertInstanceOf(OverlayLayer.class, copy);
            assertNull(restored.content());
            assertEquals(List.of("one", "two"), restored.windows().windows().stream().map(WindowWidget::title).toList());
        }
    }

    @Test
    void generatedCalendarPopupIsRecreatedOnceAfterLoading() {
        var layer = new OverlayLayer(new DatePicker());
        assertEquals(2, layer.children().size());
        assertEquals(List.of(layer.content()), layer.persistentChildren());
        for (Widget copy : List.of(Xaml.load(Xaml.save(layer)), Xaml.load(Xaml.saveBaml(layer)))) {
            var restored = assertInstanceOf(OverlayLayer.class, copy);
            var date = assertInstanceOf(DatePicker.class, restored.content());
            assertEquals(List.of(date, date.popup()), restored.children());
        }
    }

    @Test
    void modalScrimBlocksUnderlyingTargetsUntilTheWindowIsHidden() {
        var base = new Box();
        var modal = new WindowWidget().position(100, 100);
        var layer = new OverlayLayer(base).addOverlay(modal);
        modal.openModal();
        layout(layer, 640, 480);
        assertSame(layer, hit(layer, 5, 5));
        modal.visible(false);
        assertSame(base, hit(layer, 5, 5));
        assertEquals(0, layer.windows().modalStackDepth());
    }

    @Test
    void rejectedDockRestoreLeavesBothOwnersIntact() {
        var old = new Box();
        var dock = new DockingRoot().addDocument("x", "X", old);
        var owned = new Box();
        var popup = new Popup().content(owned);
        var snapshot = dock.manager().snapshot();
        assertThrows(IllegalArgumentException.class, () -> dock.restoreLayout(snapshot,
                java.util.Map.of("x", DockPane.document("x", "X", owned))));
        assertSame(old, dock.manager().selectedPane().content());
        assertSame(dock, old.parent());
        assertSame(popup, owned.parent());
    }

    @Test
    void gridMeasuresIndividualTracksAndArrangesEqualFractions() {
        var grid = new GridBox().columns(2).spacing(5);
        var shortLabel = new Label("AA");
        var longLabel = new Label("BBBB");
        grid.addChild(shortLabel);
        grid.addChild(longLabel);
        layout(grid, 200, 100);
        assertEquals(shortLabel.desiredSize().width() + longLabel.desiredSize().width() + 5, grid.desiredSize().width());
        assertEquals(102.5f, longLabel.layoutBounds().x());
        grid.layoutStyle().columnGap(7).rowGap(3);
        assertEquals(7, grid.horizontalSpacing());
        assertEquals(3, grid.verticalSpacing());
        grid.gridColumns(GridTrack.auto(), GridTrack.auto());
        layout(grid, 200, 100);
        assertEquals(shortLabel.desiredSize().width() + longLabel.desiredSize().width() + 7, grid.desiredSize().width());
    }

    @Test
    void wrapPanelUsesCurrentGapsAndPreservesExplicitAlignment() {
        var wrap = new WrapPanel().spacing(5).lineSpacing(10);
        for (int i = 0; i < 3; i++) {
            var box = new Box();
            box.layoutStyle().size(40, i == 1 ? 20 : 10);
            wrap.addChild(box);
        }
        layout(wrap, 100, 100);
        assertEquals(30, wrap.children().get(2).layoutBounds().y());
        wrap.layoutStyle().alignContent(AlignContent.STRETCH);
        layout(wrap, 100, 100);
        assertEquals(60, wrap.children().get(2).layoutBounds().y());
        wrap.orientation(Orientation.VERTICAL);
        assertEquals(5, wrap.layoutStyle().rowGap());
        assertEquals(10, wrap.layoutStyle().columnGap());
        wrap.layoutStyle().flexDirection(FlexDirection.ROW_REVERSE).columnGap(6);
        wrap.lineSpacing(12);
        assertEquals(FlexDirection.ROW_REVERSE, wrap.layoutStyle().flexDirection());
        assertEquals(6, wrap.spacing());
        assertEquals(12, wrap.layoutStyle().rowGap());
    }

    @Test
    void managedOwnersRejectFreeMutationAndPreserveBothSlotsOnFailure() {
        for (var type : List.of(OverlayLayer.class, WindowWidget.class, Popup.class, DockingRoot.class)) {
            assertFalse(ChildContainer.class.isAssignableFrom(type));
            assertThrows(NoSuchMethodException.class, () -> type.getMethod("addChild", Widget.class));
        }
        var first = new Box();
        var second = new Box();
        var popup = new Popup().content(first);
        var window = new WindowWidget().content(second);
        assertThrows(IllegalArgumentException.class, () -> window.content(first));
        assertSame(first, popup.content());
        assertSame(second, window.content());
        var dock = new DockingRoot();
        assertThrows(IllegalArgumentException.class, () -> dock.addDocument("a", "A", first));
        assertTrue(dock.manager().empty());
        popup.content(null);
        dock.addDocument("a", "A", first);
        assertSame(dock, first.parent());
        assertThrows(IllegalArgumentException.class, () -> dock.addDocument("b", "B", first));
        assertEquals(1, dock.manager().paneCount());
    }

    @Test
    void collapsedWindowRestoresTheVisibilityOfEachSlot() {
        var hidden = new Box().visibility(Visibility.HIDDEN);
        var next = new Box();
        var window = new WindowWidget("Window", hidden).collapsed(true);
        assertEquals(Visibility.COLLAPSED, hidden.visibility());
        window.content(next);
        assertNull(hidden.parent());
        assertEquals(Visibility.HIDDEN, hidden.visibility());
        assertEquals(Visibility.COLLAPSED, next.visibility());
        window.collapsed(false);
        assertTrue(next.visible());
    }

    @Test
    void wrappingAndFloatingTransferOneLiveChild() {
        var child = new Box();
        var window = new WindowWidget("A", child).dockPaneId("a");
        window.setUiContextInternal(ui);
        window.dockingEnabled(true);
        var dock = window.dockingRoot();
        assertSame(dock, child.parent());
        assertSame(ui, child.uiContext());
        window.dockingEnabled(false);
        assertSame(window, child.parent());
        assertTrue(dock.children().isEmpty());
        window.dockingEnabled(true);
        var floating = dock.manager().floatPane("a");
        assertSame(floating, child.parent());
        assertTrue(dock.children().isEmpty());
        assertNull(child.uiContext());
    }

    @Test
    void overlaysUseTheirActualPaintOrderEvenWhenTheBaseHasHigherZIndex() {
        var base = new Box();
        base.layout(style -> style.zIndex(99));
        var front = new Box();
        front.layout(style -> style.size(80, 60).zIndex(-1));
        var layer = new OverlayLayer(base).addOverlay(front);
        layout(layer, 100, 100);
        assertSame(front, hit(layer, 10, 10));
        layer.removeOverlay(front);
        assertSame(base, hit(layer, 10, 10));
        assertNull(front.parent());
        assertNull(front.uiContext());
    }

    @Test
    void modalScrimRunsBetweenBaseAndWindowOnlyOnce() {
        var order = new ArrayList<String>();
        var layer = new OverlayLayer(new Box().renderer((draw, widget) -> order.add("content")));
        layer.style(style -> style.renderer((dev.sixik.unigui.api.widget.render.WidgetRender)
                (draw, widget) -> order.add("layer")));
        layer.modalScrimRenderer((draw, widget) -> order.add("scrim"));
        var window = new WindowWidget().renderer((draw, widget) -> order.add("window"));
        layer.addOverlay(window);
        window.openModal();
        layout(layer, 500, 400);
        paint(layer);
        assertEquals(List.of("layer", "content", "scrim", "window"), order);
    }

    @Test
    void scrollBarsWinOverContentAndTheGapsHaveNoContentHit() {
        var content = new Box();
        content.layout(style -> style.zIndex(50));
        var scroll = new ScrollView(content).contentSize(300, 300).scrollbarSize(10).scrollbarGap(4)
                .overlayScrollBars(false);
        scroll.layout(style -> style.overflow(Overflow.AUTO));
        layout(scroll, 100, 100);
        scroll.scrollTo(10, 20);
        assertSame(content, hit(scroll, 85, 85));
        assertSame(scroll, hit(scroll, 88, 50));
        assertSame(scroll, hit(scroll, 50, 88));
        assertSame(scroll.horizontalScrollBar(), hit(scroll, 50, 95));
        assertSame(scroll.verticalScrollBar(), hit(scroll, 95, 50));
        var clip = paint(scroll).commands().stream().filter(c -> c.type() == DrawCommandType.PUSH_CLIP)
                .findFirst().orElseThrow().bounds();
        assertEquals(86, clip.width());
        assertEquals(86, clip.height());
        scroll.overlayScrollBars(true);
        layout(scroll, 100, 100);
        var bar = scroll.verticalScrollBar().layoutBounds();
        assertSame(scroll.verticalScrollBar(), hit(scroll, bar.x() + bar.width() / 2, 50));
    }

    @Test
    void throwingScrollChildRestoresRenderState() {
        var content = new Box().renderer((draw, widget) -> { throw new IllegalStateException("child"); });
        var scroll = new ScrollView(content);
        scroll.opacity(0.5f);
        layout(scroll, 100, 100);
        var list = new DrawList();
        var context = new DefaultRenderContext(list);
        context.pushTextPixelSnap(true);
        assertThrows(IllegalStateException.class, () -> scroll.render(context));
        assertTrue(context.textPixelSnapEnabled());
        context.popTextPixelSnap();
        assertEquals(1f, context.opacityMultiplier());
        assertTrue(context.transformStack().isEmpty());
        assertEquals(DrawCommandType.POP_CLIP, list.commands().get(list.size() - 1).type());
        var previous = PanelChildren.pushRenderCullBounds(null);
        PanelChildren.restoreRenderCullBounds(previous);
        assertNull(previous);
    }

    @Test
    void dockSelectionControlsPaintAndHitBeforeTheNextArrange() {
        var log = new ArrayList<String>();
        var first = new Box().renderer((draw, widget) -> log.add("first"));
        var second = new Box().renderer((draw, widget) -> log.add("second"));
        var dock = new DockingRoot().addDocument("a", "A", first).addDocument("b", "B", second);
        dock.renderer((draw, widget) -> log.add("root")).paneRenderer((draw, widget) -> log.add("tabs"));
        layout(dock, 320, 180);
        first.arrange(new MutableRect(0, 0, 320, 180));
        assertSame(second, hit(dock, 100, 60));
        assertSame(dock, hit(dock, 100, 5));
        paint(dock);
        assertEquals(List.of("root", "second", "tabs"), log);
        dock.selectPane("a");
        assertSame(first, hit(dock, 100, 60));
        assertSame(dock, hit(dock, 100, 5));
    }

    @Test
    void localDockMetricsSurviveThemeChangesAndCanBeCleared() {
        var dock = new DockingRoot();
        float original = dock.tabHeight();
        dock.tabHeight(original).splitHandleThickness(9).splitHandleStyle(DockingRoot.SplitHandleStyle.BLOCK);
        dock.theme(DockTheme.editor().tabHeight(35).splitThickness(4).splitStyle(DockingRoot.SplitHandleStyle.SEAM));
        assertEquals(original, dock.tabHeight());
        assertEquals(9, dock.splitHandleThickness());
        assertEquals(DockingRoot.SplitHandleStyle.BLOCK, dock.splitHandleStyle());
        dock.tabHeight(Float.NaN).splitHandleThickness(Float.NaN).splitHandleStyle(null);
        assertEquals(35, dock.tabHeight());
        assertEquals(4, dock.splitHandleThickness());
        assertEquals(DockingRoot.SplitHandleStyle.SEAM, dock.splitHandleStyle());
    }

    @Test
    void foreignPointerCannotTearOffOrReleaseAnotherTab() {
        var dock = new DockingRoot().addDocument("a", "A", new Box()).addDocument("b", "B", new Box());
        layout(dock, 320, 180);
        dock.handle(press(dock, 3, 6, 6));
        dock.handle(new PointerMovedEvent(dock, 30, 6, 30, 6, 3));
        assertTrue(dock.dockDragging());
        dock.handle(new PointerMovedEvent(dock, 160, 90, 160, 90, 4));
        dock.handle(release(dock, 4, 160, 90));
        assertNull(dock.lastFloatingWindow());
        assertSame(dock, ui.capturedPointer(3));
        dock.enabled(false);
        assertNull(ui.capturedPointer(3));
        assertFalse(dock.dragController().active());
        assertFalse(dock.dockDropPreview().valid());
    }

    @Test
    void detachingSplitDragReleasesTheOldContext() {
        var dock = new DockingRoot().addDocument("a", "A", new Box());
        dock.manager().splitPane("a", DockArea.RIGHT, new DockPane("b", "B", new Box()));
        layout(dock, 320, 180);
        dock.handle(press(dock, 1, 160, 90));
        assertSame(dock, ui.capturedPointer(1));
        dock.setUiContextInternal(null);
        assertNull(ui.capturedPointer(1));
    }

    @Test
    void resizeCannotStealACaptionButtonAndCancelledReleaseStopsDragging() {
        var window = new WindowWidget().resizable(true).position(10, 10).open();
        var layer = new OverlayLayer().addOverlay(window);
        layout(layer, 600, 400);
        var button = window.closeButton();
        ui.routedEvents().dispatch(press(button, 2, 2, 2));
        assertFalse(window.resizing());
        ui.routedEvents().dispatch(release(button, 2, 2, 2));
        assertFalse(window.opened());
        window.open();
        layout(layer, 600, 400);
        window.handle(press(window, 3, 30, 12));
        assertTrue(window.dragging());
        window.handle(press(window, 4, 1, 1));
        assertFalse(window.resizing());
        var event = release(window, 3, 50, 50);
        event.cancel();
        window.handle(event);
        assertFalse(window.dragging());
        assertNull(ui.capturedPointer(3));
    }

    @Test
    void rowRendererStartsWithNoButtonSurfaceAndRespectsExplicitStyles() {
        var tree = new TreeView();
        var node = tree.addRoot("Leaf");
        tree.rowRenderer((draw, row) -> {});
        layout(tree, 240, 160);
        var row = node.rowButton();
        assertTrue(paint(row).commands().isEmpty());
        row.style(s -> s.put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.25f, 0, 0, 1)));
        var commands = paint(row).commands();
        assertEquals(1, commands.size());
        assertEquals(0.25f, commands.get(0).paint().color().r());
        row.styleClear();
        assertTrue(paint(row).commands().isEmpty());
        tree.rowRenderer(null);
        tree.style(s -> s.put(StyleKeys.TREE_HOVER_COLOR, MutableColor.rgba(0.375f, 0, 0, 1)));
        ui.hoverManager().updateHover(row, 1, 1, 1, 1, 0);
        var highlights = paint(row).commands().stream()
                .filter(c -> c.type() == DrawCommandType.ROUNDED_RECT).toList();
        assertEquals(1, highlights.size());
        assertEquals(0.375f, highlights.get(0).paint().color().r());
    }

    @Test
    void treeRendererIsSeparateFromVisibleRowRenderers() {
        var tree = new TreeView();
        var branch = tree.addRoot("a");
        branch.addChild("b");
        var log = new ArrayList<String>();
        tree.renderer((draw, widget) -> log.add("tree"));
        tree.rowRenderer((draw, row) -> log.add("row"));
        layout(tree, 240, 160);
        paint(tree);
        assertEquals(List.of("tree", "row", "row"), log);
        branch.expanded(false);
        tree.rowRenderer(null);
        tree.style(style -> style.put(StyleKeys.TREE_DISCLOSURE_STYLE, TreeDisclosureStyle.TRIANGLE));
        layout(tree, 240, 160);
        var commands = paint(tree).commands();
        assertEquals(1, commands.stream().filter(c -> c.type() == DrawCommandType.PATH).count());
        assertEquals(1, tree.visibleNodes().size());
    }

    @Test
    void calendarOwnerAndLabelsHaveIndependentCallbacks() {
        var date = new DatePicker();
        var layer = new OverlayLayer(date);
        var log = new ArrayList<String>();
        date.renderer((draw, widget) -> log.add("owner"));
        date.labelRenderer((draw, picker, part, text, bounds) -> {
            assertSame(date, picker);
            assertTrue(bounds.width() > 0 && !text.isBlank());
            log.add(part.name());
        });
        date.popup().open();
        layout(layer, 640, 480);
        paint(layer);
        assertEquals(1, log.stream().filter("owner"::equals).count());
        assertEquals(1, log.stream().filter("MONTH"::equals).count());
        assertEquals(7, log.stream().filter("WEEKDAY"::equals).count());
        date.visible(false);
        assertFalse(date.popup().opened());
    }

    @Test
    void colorPartsHaveIndependentCallbacksAndPointerOwnership() {
        var color = new ColorPicker();
        var layer = new OverlayLayer(color);
        var log = new ArrayList<String>();
        var plane = new AtomicReference<Widget>();
        color.renderer((draw, widget) -> log.add("picker"));
        color.partRenderer(ColorPicker.Part.COLOR_PLANE, (draw, picker, part, widget) -> {
            plane.set(widget);
            log.add(part.name());
        });
        color.partRenderer(ColorPicker.Part.HUE_BAR, (draw, picker, part, widget) -> log.add(part.name()));
        color.popup().open();
        layout(layer, 640, 480);
        paint(layer);
        assertEquals(List.of("picker", "COLOR_PLANE", "HUE_BAR"), log);
        var target = plane.get();
        target.handle(press(target, 7, 4, 4));
        int argb = color.argb();
        target.handle(release(target, 8, 60, 40));
        assertEquals(argb, color.argb());
        assertSame(target, ui.capturedPointer(7));
        color.type(ColorPicker.Type.ARGB);
        assertNull(ui.capturedPointer(7));
        color.type(ColorPicker.Type.HSV);
        color.popup().onOpenChanged(() -> log.add("dismiss"));
        target.handle(press(target, 9, 4, 4));
        color.popup().close();
        assertNull(ui.capturedPointer(9));
        assertTrue(log.contains("dismiss"));
    }

    @Test
    void planeBorderReadsAndClearsTheOwnerStyle() {
        var color = new ColorPicker();
        var layer = new OverlayLayer(color);
        color.style(style -> style.put(StyleKeys.COLOR_PICKER_PLANE_BORDER_COLOR, MutableColor.rgba(0.123f, 0, 0, 1)));
        color.popup().open();
        layout(layer, 640, 480);
        assertTrue(hasMarker(paint(layer)));
        color.styleClear();
        assertFalse(hasMarker(paint(layer)));
    }

    private static boolean hasMarker(DrawList list) {
        return list.commands().stream().anyMatch(c -> c.paint() != null && c.paint().isStroke()
                && c.paint().color().r() == 0.123f);
    }
}
