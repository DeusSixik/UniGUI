package dev.sixik.unigui.widgets.data;

import dev.sixik.unigui.api.event.ScrollEvent;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.TransformGeometry;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.TextOverflowMode;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.xaml.Xaml;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VirtualViewContractTest {
    private static void layout(WidgetBase widget, int width, int height) {
        widget.measure(new LayoutContext(width, height));
        widget.arrange(new MutableRect(0, 0, width, height));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 3})
    void gridExportsTheRequestedColumnsAcrossResizesAndModeChanges(int columns) {
        var list = new VirtualListView().grid(true).gridCellWidth(40).gridCellHeight(20)
                .gridColumns(columns).itemCount(100);
        layout(list, 226, 60);
        assertEquals(columns == 0 ? 5 : columns, list.gridColumns());
        for (boolean grid : new boolean[]{true, false}) {
            list.grid(grid);
            layout(list, 226, 60);
            for (var copy : List.of(Xaml.load(Xaml.save(list)), Xaml.load(Xaml.saveBaml(list)))) {
                var restored = assertInstanceOf(VirtualListView.class, copy);
                assertEquals(columns, restored.configuredGridColumns());
                restored.grid(true);
                layout(restored, 146, 60);
                assertEquals(columns == 0 ? 3 : columns, restored.gridColumns());
                layout(restored, 226, 60);
                assertEquals(columns == 0 ? 5 : columns, restored.gridColumns());
            }
        }
    }

    @Test
    void scrollStepSurvivesExportAndDrivesBothTableAxes() {
        var table = new VirtualTableView().addColumn("Name", 150).addColumn("Group", 120)
                .rowCount(100).scrollStep(7.5f);
        for (var view : List.of(table, Xaml.load(Xaml.save(table), VirtualTableView.class),
                (VirtualTableView) Xaml.load(Xaml.saveBaml(table)))) {
            layout(view, 160, 96);
            var wheel = new ScrollEvent(view, 50, 50, 50, 50, -2, -1);
            view.handle(wheel);
            assertTrue(wheel.isCancelled());
            assertEquals(7.5f, view.scrollY());
            assertEquals(15, view.scrollX());
            assertEquals(7.5f, view.verticalScrollBar().step());
            assertEquals(7.5f, view.horizontalScrollBar().step());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void activeIndexWaitsForDataAndFinalViewportThenAllowsManualScroll(boolean grid) {
        var before = new VirtualListView().activeIndex(52).itemCount(100);
        var after = new VirtualListView().itemCount(100).activeIndex(52);
        for (var list : List.of(before, after,
                Xaml.load("<VirtualListView activeIndex='52' itemCount='100'/>", VirtualListView.class))) {
            list.grid(grid).gridColumns(4).itemHeight(12).gridCellHeight(12).overscan(0);
            list.layout(s -> s.rowGap(2));
            layout(list, 200, 40);
            assertEquals(52, list.activeIndex());
            float bottom = (grid ? 13 : 52) * 14 + 12;
            assertEquals(bottom - 40, list.scrollY());
            assertTrue(list.firstVisibleIndex() <= 52 && list.lastVisibleIndexExclusive() > 52);
            list.scrollTo(0);
            layout(list, 200, 40);
            assertEquals(0, list.scrollY());
            list.activeIndex(52);
            assertEquals(bottom - 40, list.scrollY());
        }
    }

    @Test
    void deferredNavigationHandlesAnEmptyViewportAndCanBeCancelled() {
        var list = new VirtualListView().itemHeight(10).activeIndex(40);
        layout(list, 100, 0);
        list.itemCount(100);
        layout(list, 100, 0);
        layout(list, 100, 50);
        assertEquals(360, list.scrollY());
        var cancelled = new VirtualListView().activeIndex(40).itemCount(100).activeIndex(-1);
        layout(cancelled, 100, 50);
        assertEquals(-1, cancelled.activeIndex());
        assertEquals(0, cancelled.scrollY());
        var manual = new VirtualListView().itemCount(100).activeIndex(40).scrollTo(10);
        layout(manual, 100, 50);
        assertEquals(10, manual.scrollY());
    }

    @Test
    void shrinkToFitKeepsTheAlignedOriginOfEachCellAndPaddedLabel() {
        String longText = "Pending long assignment which exceeds its cell";
        var table = new VirtualTableView().columns(List.of(new VirtualTableColumn("Name", 120),
                        new VirtualTableColumn("Status", 90).overflowMode(TextOverflowMode.SHRINK_TO_FIT)))
                .rowCount(3).rowHeight(22).headerHeight(24)
                .cellTextProvider((row, column) -> column == 1 ? longText : "");
        var label = new Label(longText).shrinkToFit();
        label.layout(s -> s.padding(8, 12));
        for (WidgetBase view : List.of(table, label)) {
            view.setUiContextInternal(new DefaultUIContext());
            int width = view == table ? 220 : 90;
            view.measure(new LayoutContext(width, 100));
            view.arrange(new MutableRect(20, 30, width, 100));
            for (boolean transformed : new boolean[]{false, true}) {
                if (transformed) {
                    view.transform().position().set(3, 5);
                    view.transform().pivot().set(42, 15);
                    view.transform().scale().set(1.25f, 0.75f);
                    view.transform().setRotationDegrees(15);
                }
                var commands = new DrawList();
                view.render(new DefaultRenderContext(commands));
                var labels = commands.commands().stream().filter(c -> c.type() == DrawCommandType.TEXT
                        && longText.equals(c.richText().plainText())).toList();
                assertEquals(view == table ? 3 : 1, labels.size());
                for (var command : labels) {
                    var b = command.bounds();
                    assertTrue(command.transform().scale().x() < view.transform().scale().x());
                    var expected = TransformGeometry.transformPoint(b.x(), b.y(), view.layoutBounds(), view.transform());
                    var actual = TransformGeometry.transformPoint(b.x(), b.y(), b, command.transform());
                    assertEquals(expected.x(), actual.x(), 0.001f);
                    assertEquals(expected.y(), actual.y(), 0.001f);
                }
            }
        }
    }

    @Test
    void tableReadsLiveTextOnEveryPassAndPreservesModelIdentityWhenReordered() {
        var values = new String[]{"First", "Second"};
        var table = new VirtualTableView().addColumn("Name", 120).addColumn("Group", 120)
                .headerHeight(0).rowCount(100).rowHeight(18).overscan(1)
                .cellTextProvider((row, column) -> values[column] + row);
        table.setUiContextInternal(new DefaultUIContext());
        layout(table, 300, 90);
        var commands = new DrawList();
        var context = new DefaultRenderContext(commands);
        var first = tableTexts(table, context, commands);
        assertEquals(List.of("First0", "Second0", "First1", "Second1"), first.subList(0, 4));
        assertEquals(first, tableTexts(table, context, commands));
        values[0] = "Updated";
        assertEquals("Updated0", tableTexts(table, context, commands).get(0));
        table.moveColumn(0, 1);
        assertEquals(List.of("Second0", "Updated0"), tableTexts(table, context, commands).subList(0, 2));
        table.cellRichTextProvider((row, column) -> column == 1 ? RichText.plain("Rich") : null);
        assertEquals(List.of("Rich", "Updated0"), tableTexts(table, context, commands).subList(0, 2));
        table.cellRichTextProvider(null);
        table.scrollTo(180);
        layout(table, 300, 90);
        assertEquals(List.of("Second9", "Updated9"), tableTexts(table, context, commands).subList(0, 2));
        table.cellTextProvider((row, column) -> column == 0 ? "Only" : "");
        assertTrue(tableTexts(table, context, commands).stream().allMatch("Only"::equals));
    }

    private static List<String> tableTexts(VirtualTableView table, DefaultRenderContext context, DrawList commands) {
        commands.clear();
        table.renderCached(context);
        return commands.commands().stream().filter(c -> c.type() == DrawCommandType.TEXT)
                .map(c -> c.richText().plainText()).toList();
    }

    @Test
    void cachedAndUncachedVisibleLabelsProduceTheSameCommandsWhileScrolling() {
        assertEquals(frames(false), frames(true));
    }

    private static List<List<String>> frames(boolean cache) {
        var list = new VirtualListView().itemHeight(18).overscan(1).offscreenCacheSize(4)
                .itemFactory(i -> new Label("Item " + i).renderCachingEnabled(cache)).itemCount(10_000);
        list.setUiContextInternal(new DefaultUIContext());
        layout(list, 480, 360);
        var commands = new DrawList();
        var context = new DefaultRenderContext(commands);
        var result = new ArrayList<List<String>>();
        for (int y : new int[]{1800, 1818, 1800}) {
            list.scrollTo(y);
            layout(list, 480, 360);
            var rows = list.children().stream().filter(Label.class::isInstance).map(Label.class::cast).toList();
            assertEquals(23, rows.size());
            for (var row : rows) row.resetRenderCacheStats();
            for (int frame = 0; frame < 10; frame++) {
                commands.clear();
                list.renderCached(context);
                var texts = commands.commands().stream().filter(c -> c.type() == DrawCommandType.TEXT)
                        .map(c -> c.richText().plainText() + "@" + c.bounds().y()).toList();
                assertEquals(rows.size(), texts.size());
                assertTrue(texts.get(0).startsWith("Item " + (y / 18 - 1) + "@"));
                result.add(texts);
            }
            for (var row : rows) {
                assertEquals(cache ? 9 : 0, row.renderCacheHits());
                assertEquals(cache ? 1 : 0, row.renderCacheRebuilds());
            }
        }
        return result;
    }
}
