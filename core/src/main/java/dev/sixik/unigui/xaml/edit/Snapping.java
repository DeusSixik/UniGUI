package dev.sixik.unigui.xaml.edit;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;

import java.util.ArrayList;
import java.util.List;

/**
 * Прилипание при переносе и изменении размера: стороны виджета выравниваются по сторонам соседей и родителя, середина —
 * по их серединам. Расположение соседей снимается один раз, в начале жеста.
 *
 * <p>Сдвиг после прилипания целый, поэтому середина может отстоять от чужой на полпикселя: такое положение тоже
 * считается выровненным.</p>
 */
public final class Snapping {
    /**
     * Расхождение из-за округления до целого пикселя.
     */
    private static final float ROUNDING = 0.51f;

    /**
     * Линия выравнивания.
     *
     * @param vertical {@code true} — вертикальная линия, {@code at} — её X
     * @param at       место поперёк линии
     * @param from     начало вдоль линии
     * @param to       конец вдоль линии
     */
    public record Guide(boolean vertical, float at, float from, float to) {
    }

    /**
     * Сдвиг жеста в целых пикселях.
     *
     * @param dx вправо
     * @param dy вниз
     */
    public record Shift(float dx, float dy) {
    }

    private final List<RectView> targets = new ArrayList<>();

    /**
     * @param container  содержимое родителя без его отступов
     * @param neighbours соседи, которые в этом жесте стоят на месте; пустые пропускаются
     */
    public Snapping(RectView container, List<RectView> neighbours) {
        add(container);
        neighbours.forEach(this::add);
    }

    private void add(RectView box) {
        if (box.width() <= 0.0f || box.height() <= 0.0f) return;
        MutableRect copy = new MutableRect();
        copy.set(box);
        targets.add(copy);
    }

    /**
     * Уточняет перенос.
     *
     * @param box   место виджета в начале жеста; у растянутой оси размер нулевой: за указателем идёт только её начало
     * @param dx    сдвиг указателя вправо
     * @param dy    сдвиг указателя вниз
     * @param reach с какого расстояния прилипать
     * @return сдвиг виджета
     */
    public Shift move(RectView box, float dx, float dy, float reach) {
        return new Shift(Math.round(dx + nearest(true, lines(box, true, null), dx, reach, false)),
                Math.round(dy + nearest(false, lines(box, false, null), dy, reach, false)));
    }

    /**
     * Уточняет сдвиг стороны при изменении размера. Линия, на которой сторона стояла с самого начала, её не держит:
     * иначе размер нельзя было бы поменять на пару пикселей.
     *
     * @param box        место виджета в начале жеста
     * @param horizontal {@code -1} тянут левую сторону, {@code 1} правую, {@code 0} никакую
     * @param vertical   {@code -1} верхнюю, {@code 1} нижнюю, {@code 0} никакую
     * @param dx         сдвиг указателя вправо
     * @param dy         сдвиг указателя вниз
     * @param reach      с какого расстояния прилипать
     * @return сдвиг стороны
     */
    public Shift resize(RectView box, int horizontal, int vertical, float dx, float dy, float reach) {
        return new Shift(dx + nearest(true, lines(box, true, horizontal), dx, reach, true),
                dy + nearest(false, lines(box, false, vertical), dy, reach, true));
    }

    /**
     * @param box место виджета сейчас
     * @return линии, по которым он выровнен
     */
    public List<Guide> guides(RectView box) {
        List<Guide> found = new ArrayList<>();
        collect(found, box, true, lines(box, true, null));
        collect(found, box, false, lines(box, false, null));
        return found;
    }

    /**
     * @param box        место виджета сейчас
     * @param horizontal какую боковую сторону тянут
     * @param vertical   какую из верхней и нижней сторон тянут
     * @return линии, по которым выровнены только эти стороны
     */
    public List<Guide> guides(RectView box, int horizontal, int vertical) {
        List<Guide> found = new ArrayList<>();
        collect(found, box, true, lines(box, true, horizontal));
        collect(found, box, false, lines(box, false, vertical));
        return found;
    }

    /**
     * Сторона или середина прямоугольника по одной оси. Сторона выравнивается только по сторонам, середина — по серединам.
     */
    private record Line(float at, boolean center) {
    }

    /**
     * @param side {@code null} — все линии, {@code -1} начало, {@code 1} конец, {@code 0} ни одной
     */
    private static List<Line> lines(RectView box, boolean horizontal, Integer side) {
        float start = horizontal ? box.x() : box.y();
        float size = horizontal ? box.width() : box.height();
        if (side == null && size <= 0.0f) return List.of(new Line(start, false));
        if (side == null)
            return List.of(new Line(start, false), new Line(start + size * 0.5f, true), new Line(start + size, false));
        return side == 0 ? List.of() : List.of(new Line(side < 0 ? start : start + size, false));
    }

    /**
     * Поправка к сдвигу до ближайшей линии; {@code 0}, если рядом ничего нет.
     */
    private float nearest(boolean horizontal, List<Line> own, float delta, float reach, boolean leave) {
        float best = 0.0f;
        float distance = reach;
        for (RectView target : targets) {
            for (Line there : lines(target, horizontal, null)) {
                for (Line line : own) {
                    if (line.center() != there.center() || leave && Math.abs(there.at() - line.at()) < ROUNDING)
                        continue;
                    float correction = there.at() - (line.at() + delta);
                    if (Math.abs(correction) >= distance) continue;
                    distance = Math.abs(correction);
                    best = correction;
                }
            }
        }
        return best;
    }

    private void collect(List<Guide> found, RectView box, boolean horizontal, List<Line> own) {
        for (RectView target : targets) {
            for (Line there : lines(target, horizontal, null)) {
                for (Line line : own) {
                    if (line.center() != there.center() || Math.abs(there.at() - line.at()) >= ROUNDING) continue;
                    float from = horizontal ? Math.min(box.y(), target.y()) : Math.min(box.x(), target.x());
                    float to = horizontal ? Math.max(box.y() + box.height(), target.y() + target.height())
                            : Math.max(box.x() + box.width(), target.x() + target.width());
                    merge(found, new Guide(horizontal, there.at(), from, to));
                }
            }
        }
    }

    /**
     * Несколько соседей на одной линии дают одну общую линию.
     */
    private static void merge(List<Guide> found, Guide next) {
        for (int i = 0; i < found.size(); i++) {
            Guide known = found.get(i);
            if (known.vertical() != next.vertical() || Math.abs(known.at() - next.at()) >= ROUNDING) continue;
            found.set(i, new Guide(known.vertical(), known.at(), Math.min(known.from(), next.from()), Math.max(known.to(), next.to())));
            return;
        }
        found.add(next);
    }
}
