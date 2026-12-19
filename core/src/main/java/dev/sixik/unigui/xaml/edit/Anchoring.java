package dev.sixik.unigui.xaml.edit;

import dev.sixik.unigui.xaml.UiNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Якоря: положение виджета относительно родителя без вёрстки потоком, как у RectTransform в Unity, в упрощённой
 * форме. Работают двумя способами в зависимости от того, где лежит виджет.
 *
 * <ul>
 *   <li><b>Слот стека или ячейка сетки</b> (ребёнок {@code StackPanel} или {@code GridBox}): выравнивания
 *       {@code horizontalAlignment} и {@code verticalAlignment} (start, center, end, stretch) плюс {@code margin} как
 *       отступы. Все дети стека лежат в одном слоте, ребёнок сетки — в своей ячейке, поэтому виджет держит угол,
 *       сторону или центр слота при любом его размере.</li>
 *   <li><b>Абсолютное положение</b> ({@code position="absolute"} в любом родителе): якорь задают отступы
 *       {@code left}/{@code right}/{@code top}/{@code bottom}. Заданный {@code left} — привязка к левому краю,
 *       {@code right} — к правому, оба — растяжение. Центрирование здесь недоступно: положение по центру нужно
 *       выражать слотом стека.</li>
 * </ul>
 *
 * <p>Перемещение мышью меняет только отступы, поэтому якорь остаётся прежним.</p>
 */
public final class Anchoring {
    private static final java.util.List<String> ALIGNMENTS = java.util.List.of("start", "center", "end", "stretch");

    private Anchoring() {
    }

    /**
     * Определяет способ размещения узла.
     *
     * @param session сессия
     * @param node    узел
     * @return способ или {@link Mode#NONE}
     */
    public static Mode mode(EditorSession session, UiNode node) {
        return mode(LayoutPlacement.find(session, node));
    }

    private static Mode mode(LayoutPlacement placement) {
        if (placement == null || placement.root()) return Mode.NONE;
        if (placement.absolute()) return Mode.ABSOLUTE;
        return switch (placement.parent()) {
            case GRID, STACK -> Mode.SLOT;
            case FLEX, OTHER -> Mode.NONE;
        };
    }

    /**
     * Текущая привязка по оси.
     *
     * @param session    сессия
     * @param node       узел
     * @param horizontal {@code true} для горизонтали
     * @return {@code start}, {@code center}, {@code end} или {@code stretch}
     */
    public static String alignment(EditorSession session, UiNode node, boolean horizontal) {
        var placement = LayoutPlacement.find(session, node);
        return placement == null ? "stretch" : alignment(placement, node, horizontal);
    }

    private static boolean hasEdge(String value) {
        return value != null && !value.trim().equalsIgnoreCase("auto");
    }

    private static String alignment(LayoutPlacement placement, UiNode node, boolean horizontal) {
        if (mode(placement) == Mode.ABSOLUTE) {
            boolean first = hasEdge(placement.value(node, horizontal ? "left" : "top", null));
            boolean last = hasEdge(placement.value(node, horizontal ? "right" : "bottom", null));
            if (first && last) return "stretch";
            return last ? "end" : "start";
        }
        String value = placement.value(node, horizontal ? "horizontalAlignment" : "verticalAlignment", "stretch")
                .trim().toLowerCase(Locale.ROOT);
        return ALIGNMENTS.contains(value) ? value : "stretch";
    }

    /**
     * Ставит якорь.
     *
     * @param session    сессия
     * @param node       узел
     * @param horizontal {@code start}, {@code center}, {@code end} или {@code stretch}
     * @param vertical   то же по вертикали
     * @return {@code true}, если якорь поставлен; иначе причина в {@link EditorSession.Channel#EDIT}
     */
    public static boolean anchor(EditorSession session, UiNode node, String horizontal, String vertical) {
        var placement = LayoutPlacement.find(session, node);
        Mode mode = mode(placement);
        if (mode == Mode.NONE) return refuse(session, "Anchors need a stack slot, grid cell or absolute positioning.");
        if (!ALIGNMENTS.contains(horizontal) || !ALIGNMENTS.contains(vertical)) {
            return refuse(session, "An anchor is start, center, end or stretch on each axis.");
        }
        if (mode == Mode.SLOT) {
            return session.transaction("Set anchor", () -> session.apply(Edits.setProperty(node, "horizontalAlignment", horizontal))
                    && session.apply(Edits.setProperty(node, "verticalAlignment", vertical)));
        }
        if (horizontal.equals("center") || vertical.equals("center")) {
            return refuse(session, "A centered anchor needs a StackPanel slot; absolute positions anchor to edges.");
        }
        return session.transaction("Set anchor", () -> insets(session, placement, true, horizontal)
                && insets(session, placement, false, vertical));
    }

    /**
     * Абсолютный якорь по оси: какие из двух отступов заданы; прежнее значение сохраняется, иначе 0.
     */
    private static boolean insets(EditorSession session, LayoutPlacement placement, boolean horizontal, String alignment) {
        String first = horizontal ? "left" : "top";
        String last = horizontal ? "right" : "bottom";
        boolean wantFirst = alignment.equals("start") || alignment.equals("stretch");
        boolean wantLast = alignment.equals("end") || alignment.equals("stretch");
        return apply(session, placement, first, wantFirst) && apply(session, placement, last, wantLast);
    }

    private static boolean apply(EditorSession session, LayoutPlacement placement, String property, boolean wanted) {
        UiNode node = placement.node();
        boolean has = hasEdge(placement.value(node, property, null));
        if (wanted == has) return true;
        if (hasEdge(placement.inherited(property))) {
            // Removing a local override reveals the style edge. Use auto to release it.
            return session.apply(wanted ? Edits.removeProperty(node, property) : Edits.setProperty(node, property, "auto"));
        }
        return session.apply(wanted ? Edits.setProperty(node, property, "0") : Edits.removeProperty(node, property));
    }

    /**
     * Сдвигает виджет на {@code dx, dy} в пикселях раскладки, меняя только отступы так, чтобы якорь остался прежним.
     * Подряд идущие сдвиги сливаются в один шаг отмены.
     *
     * @param session сессия
     * @param node    узел
     * @param dx      сдвиг вправо
     * @param dy      сдвиг вниз
     * @return {@code true}, если отступы изменены
     */
    public static boolean move(EditorSession session, UiNode node, float dx, float dy) {
        var placement = LayoutPlacement.find(session, node);
        List<Edit> edits = moveEdits(placement, node, dx, dy);
        if (edits.isEmpty()) return mode(placement) == Mode.ABSOLUTE;
        return session.apply(edits.size() == 1 ? edits.get(0) : Edits.group("Move", edits));
    }

    /**
     * Правки, которые сдвигают виджет, не трогая якорь. Ничего не применяет: так сдвиг нескольких виджетов
     * складывается в одну правку.
     *
     * @param session сессия
     * @param node    узел
     * @param dx      сдвиг вправо
     * @param dy      сдвиг вниз
     * @return правки; пусто, если узел стоит в потоке или его отступы заданы не числами
     */
    public static List<Edit> moveEdits(EditorSession session, UiNode node, float dx, float dy) {
        return moveEdits(session, node, node, dx, dy);
    }

    /**
     * То же, но сдвиг считается от исходных отступов. Отступ в ячейке не бывает отрицательным, поэтому виджет упирается
     * в край; счёт от начала жеста не теряет пройденное за краем расстояние.
     *
     * @param session сессия
     * @param node    узел
     * @param origin  копия узла, снятая в начале жеста
     * @param dx      сдвиг вправо от начала
     * @param dy      сдвиг вниз от начала
     * @return правки; пусто, если узел стоит в потоке или его отступы заданы не числами
     */
    public static List<Edit> moveEdits(EditorSession session, UiNode node, UiNode origin, float dx, float dy) {
        return moveEdits(LayoutPlacement.find(session, node), origin, dx, dy);
    }

    private static List<Edit> moveEdits(LayoutPlacement placement, UiNode origin, float dx, float dy) {
        Mode mode = mode(placement);
        if (mode == Mode.NONE) return List.of();
        UiNode node = placement.node();
        String horizontal = alignment(placement, origin, true);
        String vertical = alignment(placement, origin, false);
        if (mode == Mode.SLOT) {
            ValueEditing.InsetsValue margin;
            try {
                margin = ValueEditing.InsetsValue.parse(placement.value(origin, "margin", "0"));
            } catch (IllegalArgumentException failure) {
                return List.of();
            }
            double[] insets = {margin.top(), margin.right(), margin.bottom(), margin.left()};
            if (dx != 0.0f) shiftInsets(insets, 3, 1, horizontal, dx);
            if (dy != 0.0f) shiftInsets(insets, 0, 2, vertical, dy);
            return List.of(Edits.setProperty(node, "margin",
                    new ValueEditing.InsetsValue(insets[0], insets[1], insets[2], insets[3]).format()));
        }
        List<Edit> edits = new ArrayList<>();
        shift(edits, placement, origin, "left", horizontal.equals("end") ? 0 : dx);
        shift(edits, placement, origin, "right", horizontal.equals("start") ? 0 : -dx);
        shift(edits, placement, origin, "top", vertical.equals("end") ? 0 : dy);
        shift(edits, placement, origin, "bottom", vertical.equals("start") ? 0 : -dy);
        return edits;
    }

    /**
     * Сдвигает виджет в ячейке отступами одной оси. Раскладка считает отрицательный отступ нулём, поэтому писать его
     * нельзя: виджет отстал бы от указателя. У центра место задаёт разность отступов, и весь сдвиг достаётся одному.
     *
     * @param insets    отступы «верх, право, низ, лево»; меняются на месте
     * @param first     место левого или верхнего отступа
     * @param last      место правого или нижнего отступа
     * @param alignment якорь по этой оси
     * @param delta     сдвиг вправо или вниз
     */
    static void shiftInsets(double[] insets, int first, int last, String alignment, double delta) {
        double start = Math.max(0.0, insets[first]);
        double end = Math.max(0.0, insets[last]);
        if (alignment.equals("end")) {
            insets[last] = Math.max(0.0, end - delta);
        } else if (alignment.equals("center")) {
            double both = Math.min(start, end);
            double offset = start - end + 2.0 * delta;
            insets[first] = both + Math.max(0.0, offset);
            insets[last] = both + Math.max(0.0, -offset);
        } else {
            insets[first] = Math.max(0.0, start + delta);
        }
    }

    /**
     * Меняет заданный абсолютный отступ на величину; незаданный не трогает.
     */
    private static void shift(List<Edit> edits, LayoutPlacement placement, UiNode origin, String property, float delta) {
        UiNode node = placement.node();
        if (delta == 0.0f && node == origin) return;
        String current = placement.value(origin, property, null);
        if (!hasEdge(current)) return;
        double base;
        try {
            base = Double.parseDouble(current.trim().replace("px", ""));
        } catch (NumberFormatException failure) {
            return; // проценты и auto не сдвигаем
        }
        edits.add(Edits.setProperty(node, property, ValueEditing.SizeValue.parse(String.valueOf(base + delta)).format()));
    }

    private static boolean refuse(EditorSession session, String reason) {
        session.apply(new Edit() {
            @Override
            public String label() {
                return "Anchor";
            }

            @Override
            public Optional<String> check(dev.sixik.unigui.xaml.schema.Schema schema) {
                return Optional.of(reason);
            }

            @Override
            public void apply() {
                throw new IllegalStateException(reason);
            }

            @Override
            public void undo() {
                throw new IllegalStateException(reason);
            }
        });
        return false;
    }

    /**
     * Способ размещения.
     */
    public enum Mode {
        /**
         * Якоря не применимы.
         */
        NONE,
        /**
         * Слот {@code StackPanel} или ячейка {@code GridBox}: выравнивания плюс {@code margin}.
         */
        SLOT,
        /**
         * {@code position="absolute"}.
         */
        ABSOLUTE
    }
}
