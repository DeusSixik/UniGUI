package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.layout.GridTrack;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.Xaml;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Адаптивный режим {@link GridBox}: число колонок следует за доступной шириной.
 */
final class GridBoxAutoFillTest {
    private static GridBox grid(int children) {
        GridBox grid = new GridBox().minColumnWidth(100.0f).horizontalSpacing(10.0f).verticalSpacing(5.0f);
        for (int index = 0; index < children; index++) {
            Box box = new Box();
            box.layout(style -> style.height(20.0f));
            grid.addChild(box);
        }
        return grid;
    }

    private static void layout(GridBox grid, float width) {
        grid.applyQueuedMutations();
        for (Widget child : grid.children()) {
            if (child instanceof ChildContainer panel) panel.applyQueuedMutations();
        }
        grid.measure(new LayoutContext(width, 1000.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, width, grid.desiredSize().height()));
    }

    @Test
    void formulaFitsAsManyMinWidthColumnsAsPossible() {
        // n * 100 + (n - 1) * 10 <= width
        assertEquals(1, GridBox.resolveAutoFillColumns(3, 100.0f, 0, 10.0f, 50.0f), "never below one column");
        assertEquals(1, GridBox.resolveAutoFillColumns(3, 100.0f, 0, 10.0f, 209.0f));
        assertEquals(2, GridBox.resolveAutoFillColumns(3, 100.0f, 0, 10.0f, 210.0f));
        assertEquals(9, GridBox.resolveAutoFillColumns(3, 100.0f, 0, 10.0f, 1000.0f));
        assertEquals(4, GridBox.resolveAutoFillColumns(3, 100.0f, 4, 10.0f, 1000.0f), "maxColumns caps the count");
        assertEquals(3, GridBox.resolveAutoFillColumns(3, 0.0f, 0, 10.0f, 1000.0f), "disabled -> fixed columns");
        assertEquals(3, GridBox.resolveAutoFillColumns(3, 100.0f, 0, 10.0f, Float.POSITIVE_INFINITY),
                "unbounded width -> fixed columns");
    }

    @Test
    void wideGridPutsMoreItemsPerRowAndStretchesThem() {
        GridBox grid = grid(10);
        layout(grid, 650.0f); // floor((650 + 10) / 110) = 6 columns
        assertEquals(6, grid.resolveColumns(650.0f));
        RectView first = grid.children().get(0).layoutBounds();
        RectView sixth = grid.children().get(5).layoutBounds();
        RectView seventh = grid.children().get(6).layoutBounds();
        assertEquals((650.0f - 5 * 10.0f) / 6.0f, first.width(), 0.5f, "columns stretch to fill the row");
        assertEquals(0.0f, sixth.y(), 0.5f, "six items fit in the first row");
        assertEquals(25.0f, seventh.y(), 0.5f, "seventh wraps to the second row");
        assertEquals(45.0f, grid.desiredSize().height(), 0.5f, "two rows of 20 + 5 gap");
    }

    @Test
    void narrowGridFallsBackToFewerColumnsAndTallerContent() {
        GridBox grid = grid(10);
        layout(grid, 320.0f); // floor((320 + 10) / 110) = 3 columns
        assertEquals(3, grid.resolveColumns(320.0f));
        layout(grid, 300.0f);
        assertEquals(2, grid.resolveColumns(300.0f));
        RectView first = grid.children().get(0).layoutBounds();
        assertEquals(145.0f, first.width(), 0.5f, "(300 - 10) / 2: leftover width is shared");
        assertEquals(5 * 20.0f + 4 * 5.0f, grid.desiredSize().height(), 0.5f, "five rows");
    }

    @Test
    void explicitTemplateDisablesAutoFill() {
        GridBox grid = grid(4);
        grid.gridColumns(GridTrack.fr(1.0f), GridTrack.fr(1.0f));
        layout(grid, 1000.0f);
        assertEquals(25.0f, grid.children().get(2).layoutBounds().y(), 0.5f, "template keeps two columns");
    }

    @Test
    void xamlAttributesEnableAutoFill() {
        GridBox grid = (GridBox) Xaml.load("<GridBox minColumnWidth=\"120\" maxColumns=\"5\"/>");
        assertEquals(120.0f, grid.minColumnWidth(), 0.0f);
        assertEquals(5, grid.maxColumns());
    }
}
