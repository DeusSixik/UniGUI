package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.IndexedParts;
import dev.sixik.unigui.widgets.PartValues;
import dev.sixik.unigui.widgets.core.Orientation;

import java.util.List;

/**
 * Контрол с повторяющимися частями. Каскад начинается у владельца,
 * состояние берётся у конкретного дочернего виджета.
 *
 * @param <T> конкретный тип контрола
 */
public abstract class CompositeControl<T extends CompositeControl<T>> extends LinearLayout<T> implements IndexedParts {
    private final PartValues values;

    protected CompositeControl(Orientation orientation, List<StylePart> parts) {
        super(orientation);
        values = new PartValues(parts);
        themeEnabled(true);
    }

    /** Число доступных экземпляров части, включая только видимые узлы дерева. */
    public abstract int partCount(StylePart part);

    /** Возвращает экземпляр части по индексу или null, если строка исчезла. */
    public abstract WidgetBase partWidget(StylePart part, int index);

    /** Разбирает каскад владельца для состояния выбранной строки. */
    public List<StyleSource> explainPart(StyleKey<?> key, WidgetBase child) {
        return explainStyle(key, child.activeState());
    }

    /** Локальное значение атрибута, без свойств темы и текущего состояния строки. */
    public final <V> V partValue(StyleKey<V> key) {
        return values.get(key);
    }

    /** Задаёт локальный атрибут части. Значение null снимает переопределение. */
    public final <V> T partValue(StyleKey<V> key, V value) {
        values.set(key, value);
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    @Override
    protected <V> V instanceStyleValue(StyleKey<V> key, WidgetState state) {
        V value = partValue(key);
        return value != null ? value : super.instanceStyleValue(key, state);
    }

    @Override
    public long currentRenderStyleVersion() {
        return values.version(super.currentRenderStyleVersion());
    }
}
