package dev.sixik.unigui.xaml.edit;

import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Изменение размера виджета за маркер рамки. Противоположная сторона остаётся на месте, якорь не меняется.
 *
 * <p>Что записывается, зависит от размещения. Виджет в потоке ({@code HBox}, {@code VBox}) получает {@code width} и
 * {@code height}. У виджета с якорем ({@link Anchoring}) вместе с размером меняется отступ, если тянут сторону, которую
 * якорь не держит. Растянутый виджет без заданного размера остаётся растянутым: меняются только его отступы.</p>
 *
 * <p>Объект создаётся в начале жеста и помнит исходные значения, поэтому каждый вызов {@link #to} считает от начала, и
 * округление не накапливается. Весь жест — один шаг отмены.</p>
 */
public final class Resizing {
    private final EditorSession session;
    private final UiNode node;
    private final int horizontal;
    private final int vertical;
    private final float width;
    private final float height;
    private final Axis x;
    private final Axis y;
    private final ValueEditing.InsetsValue margin;
    private final Object gesture = new Object();
    private float currentWidth;
    private float currentHeight;

    private Resizing(EditorSession session, UiNode node, int horizontal, int vertical, float width, float height,
                     ValueEditing.InsetsValue margin) {
        this.session = session;
        this.node = node;
        this.horizontal = horizontal;
        this.vertical = vertical;
        this.width = currentWidth = width;
        this.height = currentHeight = height;
        this.margin = margin;
        this.x = new Axis(session, node, true);
        this.y = new Axis(session, node, false);
    }

    /**
     * @param session сессия
     * @param node    узел
     * @return {@code true}, если у виджета есть ширина и высота
     */
    public static boolean supported(EditorSession session, UiNode node) {
        Optional<TypeInfo<?>> type = session.schema().type(node.type());
        return type.isPresent() && type.get().property("width").isPresent() && type.get().property("height").isPresent();
    }

    /**
     * Начинает жест.
     *
     * @param session    сессия
     * @param node       узел
     * @param horizontal какую сторону тянут: {@code -1} левую, {@code 1} правую, {@code 0} никакую
     * @param vertical   {@code -1} верхнюю, {@code 1} нижнюю, {@code 0} никакую
     * @param width      ширина виджета сейчас
     * @param height     высота виджета сейчас
     * @return жест или пусто, если размер этого узла задать нельзя
     */
    public static Optional<Resizing> begin(EditorSession session, UiNode node, int horizontal, int vertical,
                                           float width, float height) {
        if (!supported(session, node)) return Optional.empty();
        ValueEditing.InsetsValue margin;
        try {
            margin = ValueEditing.InsetsValue.parse(node.attributeText("margin", "0"));
        } catch (IllegalArgumentException bound) {
            return Optional.empty(); // отступ приходит из привязки: двигать его нельзя, а без него сторона уедет
        }
        return Optional.of(new Resizing(session, node, horizontal, vertical, width, height, margin));
    }

    /**
     * Ставит размер по сдвигу указателя от начала жеста.
     *
     * @param dx           сдвиг вправо в пикселях раскладки
     * @param dy           сдвиг вниз
     * @param proportional {@code true} — сохранить отношение сторон; действует на угловые маркеры
     * @return {@code true}, если документ изменён
     */
    public boolean to(float dx, float dy, boolean proportional) {
        float nextWidth = Math.max(1.0f, Math.round(width + dx * horizontal));
        float nextHeight = Math.max(1.0f, Math.round(height + dy * vertical));
        float widest = (float) Math.floor(width + x.room(horizontal));
        float highest = (float) Math.floor(height + y.room(vertical));
        if (proportional && horizontal != 0 && vertical != 0 && width > 0.0f && height > 0.0f) {
            float scale = Math.min(Math.max(nextWidth / width, nextHeight / height), Math.min(widest / width, highest / height));
            nextWidth = Math.max(1.0f, Math.round(width * scale));
            nextHeight = Math.max(1.0f, Math.round(height * scale));
        }
        nextWidth = Math.min(nextWidth, widest);
        nextHeight = Math.min(nextHeight, highest);
        if (horizontal == 0) nextWidth = width;
        if (vertical == 0) nextHeight = height;
        if (nextWidth == currentWidth && nextHeight == currentHeight) return false;
        List<Edit> edits = new ArrayList<>();
        double[] insets = {margin.top(), margin.right(), margin.bottom(), margin.left()};
        if (horizontal != 0) x.resize(edits, insets, horizontal, nextWidth, nextWidth - width);
        if (vertical != 0) y.resize(edits, insets, vertical, nextHeight, nextHeight - height);
        ValueEditing.InsetsValue moved = new ValueEditing.InsetsValue(insets[0], insets[1], insets[2], insets[3]);
        // Отступ, который в этом жесте уже сдвигали, возвращается и к исходному значению.
        if (!moved.equals(margin) || marginTouched) {
            marginTouched = true;
            edits.add(Edits.setProperty(node, "margin", moved.format()));
        }
        if (edits.isEmpty() || !session.apply(Edits.group("Resize", edits), gesture)) return false;
        currentWidth = nextWidth;
        currentHeight = nextHeight;
        return true;
    }

    private boolean marginTouched;

    /**
     * @return ширина, поставленная последним сдвигом
     */
    public float width() {
        return currentWidth;
    }

    /**
     * @return высота, поставленная последним сдвигом
     */
    public float height() {
        return currentHeight;
    }

    /**
     * Одна ось: чем держится виджет и какие значения были в начале жеста.
     */
    private final class Axis {
        private final String size;
        private final String firstName;
        private final String lastName;
        /**
         * Место отступов этой оси в порядке «верх, право, низ, лево».
         */
        private final int firstInset;
        private final int lastInset;
        private final Anchoring.Mode mode;
        private final String alignment;
        private final boolean stretched;
        private final Double first;
        private final Double last;

        private Axis(EditorSession session, UiNode node, boolean horizontal) {
            size = horizontal ? "width" : "height";
            firstName = horizontal ? "left" : "top";
            lastName = horizontal ? "right" : "bottom";
            firstInset = horizontal ? 3 : 0;
            lastInset = horizontal ? 1 : 2;
            mode = Anchoring.mode(session, node);
            alignment = mode == Anchoring.Mode.NONE ? "start" : Anchoring.alignment(session, node, horizontal);
            String written = node.attributeText(size, "").trim();
            stretched = alignment.equals("stretch") && (written.isEmpty() || written.equalsIgnoreCase("auto"));
            first = number(node, firstName);
            last = number(node, lastName);
        }

        /**
         * Сколько места есть у стороны. В ячейке отступ не бывает отрицательным, и за её край сторону не увести: размер
         * рос бы в другую сторону.
         */
        private double room(int side) {
            if (mode != Anchoring.Mode.SLOT || side == 0) return Double.POSITIVE_INFINITY;
            double before = side < 0 ? inset(firstInset) : inset(lastInset);
            boolean held = alignment.equals("center") || !stretched && (side < 0 == alignment.equals("end"));
            return held ? Double.POSITIVE_INFINITY : before;
        }

        private double inset(int index) {
            double[] insets = {margin.top(), margin.right(), margin.bottom(), margin.left()};
            return Math.max(0.0, insets[index]);
        }

        /**
         * @param side  сторона, которую тянут
         * @param value новый размер
         * @param grown насколько он больше исходного
         */
        private void resize(List<Edit> edits, double[] insets, int side, float value, float grown) {
            boolean absolute = mode == Anchoring.Mode.ABSOLUTE;
            if (stretched) {
                boolean movesFirst = side < 0;
                if (!absolute) insets[movesFirst ? firstInset : lastInset] -= grown;
                else shift(edits, movesFirst ? firstName : lastName, movesFirst ? first : last, -grown);
                return;
            }
            edits.add(Edits.setProperty(node, size, ValueEditing.format(value)));
            if (mode == Anchoring.Mode.NONE) return;
            if (alignment.equals("end")) {
                // Правый край держит якорь: когда тянут его самого, отступ уступает место.
                if (side < 0) return;
                if (absolute) shift(edits, lastName, last, -grown);
                else insets[lastInset] -= grown;
            } else if (alignment.equals("center")) {
                // Центр остаётся на месте, поэтому виджет сдвигается на половину прироста вслед за стороной.
                Anchoring.shiftInsets(insets, firstInset, lastInset, alignment, side * grown / 2.0);
            } else if (side < 0) {
                if (absolute) shift(edits, firstName, first, -grown);
                else insets[firstInset] -= grown;
            }
        }

        private void shift(List<Edit> edits, String property, Double from, float delta) {
            if (from != null) edits.add(Edits.setProperty(node, property, ValueEditing.format(from + delta)));
            else if (property.equals(firstName) && node.attributeText(property).isEmpty()) {
                edits.add(Edits.setProperty(node, property, ValueEditing.format(delta)));
            }
        }

        private static Double number(UiNode node, String property) {
            try {
                return node.attributeText(property).map(text -> Double.valueOf(text.trim().replace("px", ""))).orElse(null);
            } catch (NumberFormatException notPixels) {
                return null;
            }
        }
    }
}
