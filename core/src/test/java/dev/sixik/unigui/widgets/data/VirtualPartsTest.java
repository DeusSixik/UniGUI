package dev.sixik.unigui.widgets.data;

import dev.sixik.unigui.api.event.PointerEnteredEvent;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.sort.SortDirection;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.StylePart.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class VirtualPartsTest {
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext render = new DefaultRenderContext(commands);
    private final DefaultUIContext context = new DefaultUIContext().theme(Theme.EMPTY);

    private void paint(WidgetBase view) {
        view.measure(new LayoutContext(180, 100));
        view.arrange(new MutableRect(0, 0, 180, 100));
        commands.clear();
        view.renderCached(render);
    }

    private List<DrawCommand> color(String hex) {
        return commands.commands().stream().filter(c -> c.paint() != null && c.paint().color() != null)
                .filter(c -> c.paint().color().toHexString(false).equals(hex)).toList();
    }

    private List<String> text(String hex) {
        return color(hex).stream().filter(c -> c.type() == DrawCommandType.TEXT)
                .map(c -> c.richText().plainText()).toList();
    }

    private VirtualTableView table() {
        var table = new VirtualTableView().addColumn("A", 70).addColumn("B", 70)
                .headerHeight(20).rowHeight(20).rowCount(100).overscan(0)
                .cellTextProvider((row, column) -> row + "." + column);
        table.setUiContextInternal(context);
        return table;
    }

    @Test
    void metadataAgreesWithSchemaAndOnlyAcceptsRealStates() {
        for (String name : List.of("VirtualListView", "VirtualTableView")) {
            var type = Schema.builtIns().type(name).orElseThrow();
            assertFalse(type.styleParts().isEmpty());
            assertEquals(type.styleParts(), List.copyOf(StyleKeyRegistry.builtIns().parts(name)));
            for (var part : type.styleParts()) {
                assertFalse(part.states().contains(PRESSED));
                assertFalse(part.states().contains(CHECKED));
                for (var prop : part.properties()) assertTrue(type.property(prop.attribute()).orElseThrow().writable());
            }
        }
        assertThrows(IllegalArgumentException.class, () -> table().previewPart(TABLE_HEADER, 0, 0, SELECTED));
        assertThrows(IllegalArgumentException.class, () -> table().previewPart(TABLE_CELL, 0, 2, NORMAL));
        assertThrows(IllegalArgumentException.class, () -> table().partValue(THUMB_RADIUS, 3f));
    }

    @Test
    void listClearsHoverOnDetachAndDoesNotStorePreviewOnRecycledWidget() {
        var list = new VirtualListView().itemHeight(20).overscan(0).offscreenCacheSize(12)
                .itemCount(100).itemFactory(i -> new Label("Item " + i));
        list.setUiContextInternal(context);
        list.style(s -> s.putPart(LIST_ROW, "background", HOVERED, MutableColor.fromHex("#00FF00"))
                .putPart(LIST_SELECTION, "color", SELECTED, MutableColor.fromHex("#FF0000")));
        paint(list);
        var first = list.children().get(0);
        first.handle(new PointerEnteredEvent(first, 1, 1, 1, 1, 1));
        paint(list);
        assertEquals(1, color("#00FF00").size());
        list.previewPart(LIST_SELECTION, 0, 0, SELECTED);
        paint(list);
        assertEquals(1, color("#FF0000").size());
        assertTrue(color("#00FF00").isEmpty());
        list.scrollTo(200);
        paint(list);
        assertTrue(color("#FF0000").isEmpty());
        assertFalse(first.hovered());
        list.clearPartPreview();
        paint(list);
        assertSame(first, list.children().get(0));
        assertTrue(color("#00FF00").isEmpty());
        assertTrue(color("#FF0000").isEmpty());
        assertEquals(-1, list.selectedIndex());
    }

    @Test
    void previewRevealsOneGridItemAndRestoresTheViewportWithoutRealizingTheModel() {
        var calls = new AtomicInteger();
        var list = new VirtualListView().grid(true).gridColumns(3).gridCellHeight(20).overscan(0)
                .itemFactory(index -> { calls.incrementAndGet(); return new Label("X"); }).itemCount(100_000);
        list.setUiContextInternal(context);
        list.partValue(FOCUS_RING_COLOR, MutableColor.fromHex("#FF00FF"));
        paint(list);
        list.scrollTo(80);
        paint(list);
        int active = list.activeIndex();
        list.previewPart(LIST_ROW, 99_999, 0, FOCUSED);
        paint(list);
        assertEquals(1, color("#FF00FF").size());
        assertEquals(100_000, list.lastVisibleIndexExclusive());
        assertTrue(calls.get() < 100);
        assertEquals(active, list.activeIndex());
        list.clearPartPreview();
        paint(list);
        assertEquals(80, list.scrollY());
        assertTrue(color("#FF00FF").isEmpty());
    }

    @Test
    void hoveredCellAndHeaderDoNotLeakToOtherColumnsOrCachedText() {
        var table = table();
        table.style(s -> s.putPart(TABLE_CELL, "textColor", HOVERED, MutableColor.fromHex("#FF0000"))
                .putPart(TABLE_CELL, "background", HOVERED, MutableColor.fromHex("#FF00FF"))
                .putPart(TABLE_HEADER, "textColor", HOVERED, MutableColor.fromHex("#00FF00")));
        paint(table);
        table.handle(new PointerMovedEvent(table, 80, 25, 80, 25, 0));
        paint(table);
        assertEquals(List.of("0.1"), text("#FF0000"));
        assertEquals(1, color("#FF00FF").size());
        assertTrue(text("#00FF00").isEmpty());
        table.handle(new PointerMovedEvent(table, 10, 25, 10, 25, 0));
        table.scrollTo(200);
        paint(table);
        assertEquals(List.of("10.0"), text("#FF0000"));
        table.handle(new PointerMovedEvent(table, 80, 10, 80, 10, 0));
        paint(table);
        assertEquals(List.of("B"), text("#00FF00"));
        assertTrue(text("#FF0000").isEmpty());
        assertTrue(color("#FF00FF").isEmpty());
    }

    @Test
    void changingCellStatesRestoresTheBasePaintForFollowingRows() {
        var table = table().selectRow(1);
        table.style(s -> s.putPart(TABLE_CELL, "textColor", SELECTED, MutableColor.fromHex("#FF0000"))
                .putPart(TABLE_CELL, "background", SELECTED, MutableColor.fromHex("#FF00FF")));
        paint(table);
        assertEquals(List.of("1.0", "1.1"), text("#FF0000"));
        assertEquals(2, color("#FF00FF").size());
        table.previewPart(TABLE_CELL, 1, 0, NORMAL);
        paint(table);
        assertEquals(List.of("1.1"), text("#FF0000"));
        assertEquals(1, color("#FF00FF").size());
        assertEquals(1, table.selectedRow());
    }

    @Test
    void sortedPreviewTargetsSourceRowAndRestoresBothScrollOffsets() {
        var table = table().addColumn("C", 130).sortKeyProvider((row, col) -> row)
                .sortBy(0, SortDirection.DESCENDING);
        table.style(s -> s.putPart(TABLE_CELL, "textColor", SELECTED.and(FOCUSED), MutableColor.fromHex("#FF00FF"))
                .putPart(TABLE_CELL, "focusColor", FOCUSED, MutableColor.fromHex("#00FF00")));
        paint(table);
        table.scrollTo(80).scrollXTo(10);
        int active = table.activeRow();
        int column = table.activeColumn();
        var changes = new AtomicInteger();
        table.onSelectionChanged(event -> changes.incrementAndGet());
        table.onSortChanged(event -> changes.incrementAndGet());
        table.previewPart(TABLE_CELL, 2, 2, SELECTED.and(FOCUSED));
        paint(table);
        assertEquals(List.of("2.2"), text("#FF00FF"));
        assertEquals(1, color("#00FF00").size());
        assertTrue(table.scrollY() > 1000);
        assertTrue(table.scrollX() > 10);
        assertEquals(active, table.activeRow());
        assertEquals(column, table.activeColumn());
        assertEquals(-1, table.selectedRow());
        table.clearPartPreview();
        paint(table);
        assertEquals(80, table.scrollY());
        assertEquals(10, table.scrollX());
        assertEquals(0, changes.get());
        assertTrue(text("#FF00FF").isEmpty());
    }

    @Test
    void changesToRowAndColumnIdentityNeverTransferTheForcedState() {
        var table = table();
        paint(table);
        table.previewPart(TABLE_CELL, 4, 1, HOVERED);
        table.removeRows(4, 1);
        assertFalse(table.previewingPart());
        assertSame(NORMAL, table.partState(TABLE_CELL, 4, 1));
        table.previewPart(TABLE_HEADER, 0, 0, HOVERED);
        table.moveColumn(0, 1);
        assertFalse(table.previewingPart());
        table.previewPart(TABLE_ROW, 15, 0, SELECTED);
        table.insertRows(0, 5);
        assertFalse(table.previewingPart());
        var list = new VirtualListView().itemCount(50);
        list.previewPart(LIST_ROW, 5, 0, FOCUSED);
        list.itemCount(1).itemCount(50);
        assertFalse(list.previewingPart());
        list.previewPart(LIST_ROW, 3, 0, SELECTED);
        list.itemFactory(index -> new Label("New " + index));
        assertFalse(list.previewingPart());
    }

    @Test
    void packAndLocalValuesSurviveSerializationAndPreviewDoesNot() {
        String xml = """
                <StylePack id="shop"><Style id="offers" target="VirtualTableView">
                  <Part name="Selection"><State name="SELECTED+HOVERED">
                    <Setter property="color" value="#FF0000"/>
                  </State></Part>
                </Style></StylePack>""";
        context.theme(StylePack.from(StylePackXml.toXmlString(StylePack.from(xml))));
        var original = (VirtualTableView) Xaml.load("""
                <VirtualTableView columns="A:70|B:70" rowCount="10" selectionColor="#00FF00"
                    cellFocusColor="#123456" sortIndicatorShape="triangle"/>""");
        for (var table : List.of(original, (VirtualTableView) Xaml.load(Xaml.saveBaml(original)))) {
            table.setUiContextInternal(context);
            String before = Xaml.save(table);
            table.previewPart(TABLE_SELECTION, 1, 0, SELECTED.and(HOVERED));
            paint(table);
            assertEquals(1, color("#00FF00").size());
            assertEquals(before, Xaml.save(table));
            assertSame(TableSortIndicatorStyle.TRIANGLE, table.partValue(TABLE_SORT_INDICATOR_STYLE));
            table.partValue(TABLE_SELECTED_COLOR, null);
            paint(table);
            assertEquals(1, color("#FF0000").size());
            table.rowCount(1);
            paint(table);
            table.rowCount(10);
            paint(table);
            assertTrue(color("#FF0000").isEmpty());
        }
    }
}
