package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.xaml.edit.Snapping;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class SnappingTest {
    private static final float REACH = 4.0f;

    private static RectView box(float x, float y, float width, float height) {
        return new MutableRect(x, y, width, height);
    }

    private final Snapping snapping = new Snapping(box(0, 0, 400, 300), List.of(box(50, 40, 100, 20), box(50, 200, 0, 0)));

    @Test
    void sidesSnapToSidesAndCentersToCenters() {
        RectView moving = box(200, 100, 60, 30);
        assertEquals(new Snapping.Shift(-150, 5), snapping.move(moving, -147, 5, REACH), "left to left");
        assertEquals(new Snapping.Shift(-50, 5), snapping.move(moving, -53, 5, REACH), "left to the right side of the neighbour");
        assertEquals(new Snapping.Shift(-30, 5), snapping.move(moving, -28.6f, 5, REACH), "the middle of the parent");
        assertEquals(new Snapping.Shift(-80, 5), snapping.move(moving, -80.3f, 5, REACH), "a side does not stick to a middle");
        assertEquals(new Snapping.Shift(-12, -40), snapping.move(moving, -12.2f, -38, REACH), "the axes are independent");
    }

    /** Нечётная ширина встаёт на полпикселя от середины: сдвиг остаётся целым, а линия всё равно показана. */
    @Test
    void theShiftStaysWholeForOddSizes() {
        RectView odd = box(0, 100, 61, 30);
        Snapping.Shift shift = snapping.move(odd, 168, 0, REACH);
        assertEquals(Math.round(shift.dx()), shift.dx());
        List<Snapping.Guide> guides = snapping.guides(box(shift.dx(), 100, 61, 30));
        assertTrue(guides.contains(new Snapping.Guide(true, 200, 0, 300)), guides.toString());
    }

    @Test
    void guidesJoinTheWidgetWithItsNeighbours() {
        List<Snapping.Guide> guides = snapping.guides(box(50, 100, 60, 30));
        assertEquals(List.of(new Snapping.Guide(true, 50, 40, 130)), guides);
        assertEquals(List.of(), snapping.guides(box(50, 100, 60, 30), 1, 0), "only the dragged side counts");
    }

    @Test
    void aDraggedSideSnapsButLeavesItsOwnLineFreely() {
        RectView box = box(50, 100, 90, 30);
        assertEquals(10, snapping.resize(box, 1, 0, 12, 7, REACH).dx());
        assertEquals(7, snapping.resize(box, 1, 0, 12, 7, REACH).dy(), "the other axis is left alone");
        assertEquals(2, snapping.resize(box, -1, 0, 2, 0, REACH).dx(), "it was aligned before the drag");
    }
}
