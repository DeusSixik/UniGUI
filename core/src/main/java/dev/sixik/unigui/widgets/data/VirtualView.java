package dev.sixik.unigui.widgets.data;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.IndexedParts;
import dev.sixik.unigui.widgets.PartValues;

import java.util.List;

/**
 * Общий контракт виртуальных частей. Состояние хранится у владельца по индексу модели,
 * без ссылок на элементы кэша и без создания виджета на каждую ячейку.
 *
 * @param <T> тип представления
 */
public abstract class VirtualView<T extends VirtualView<T>> extends WidgetBase implements IndexedParts.Preview {
    private final PartValues values;
    private StylePart previewPart;
    private int previewIndex = -1;
    private int previewColumn = -1;
    private WidgetState previewState;
    private boolean revealPending;

    protected VirtualView(List<StylePart> parts) {
        values = new PartValues(parts);
    }

    @Override
    public final <V> V partValue(StyleKey<V> key) {
        return values.get(key);
    }

    @Override
    @SuppressWarnings("unchecked")
    public final <V> T partValue(StyleKey<V> key, V value) {
        values.set(key, value);
        invalidate(InvalidationFlags.VISUAL);
        return (T) this;
    }

    @Override
    protected <V> V instanceStyleValue(StyleKey<V> key, WidgetState state) {
        V value = partValue(key);
        return value != null ? value : super.instanceStyleValue(key, state);
    }

    @Override
    protected StyleSource explainStyleFallback(StyleKey<?> key, WidgetState state) {
        if (StyleKeys.TABLE_CELL_COLOR.equals(key) || StyleKeys.VIRTUAL_LIST_ROW_COLOR.equals(key)) {
            return new StyleSource("Default", this, null, new MutableColor(0, 0, 0, 0));
        }
        return super.explainStyleFallback(key, state);
    }

    @Override
    public long currentRenderStyleVersion() {
        return values.version(super.currentRenderStyleVersion());
    }

    /**
     * Применяет состояние к конкретной части. Для заголовка index задаёт столбец,
     * для остальных частей — строку модели. Значение null возвращает режим Live.
     */
    public final void previewPart(StylePart part, int index, int column, WidgetState state) {
        if (state == null) {
            clearPartPreview();
            return;
        }
        if (index < 0 || index >= partCount(part) || column < 0 || column >= Math.max(1, partColumns(part))
                || !part.states().contains(state)) {
            throw new IllegalArgumentException("Invalid preview for " + part.name() + " at " + index + ", " + column);
        }
        if (previewPart == null) saveScroll();
        revealPending |= previewPart != part || previewIndex != index || previewColumn != column;
        previewPart = part;
        previewIndex = index;
        previewColumn = column;
        previewState = state;
        invalidate(InvalidationFlags.VISUAL | (revealPending ? InvalidationFlags.LAYOUT : 0));
    }

    /** Восстанавливает прокрутку без изменения выбора и активного элемента. */
    public final void clearPartPreview() {
        if (previewPart == null) return;
        previewPart = null;
        previewState = null;
        previewIndex = previewColumn = -1;
        revealPending = false;
        restoreScroll();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    /** Возвращает false и после удаления строки, к которой относился предпросмотр. */
    public final boolean previewingPart() {
        return previewPart != null;
    }

    /** Индекс текущего объекта предпросмотра или -1 в режиме Live. */
    protected final int previewIndex() {
        return previewIndex;
    }

    protected final void requestPreviewReveal() {
        if (previewPart != null) revealPending = true;
    }

    protected final void arrangePreview() {
        if (previewPart == null) return;
        if (previewIndex >= partCount(previewPart) || previewColumn >= Math.max(1, partColumns(previewPart))) {
            clearPartPreview();
        } else if (revealPending && layoutBounds().width() > 0 && layoutBounds().height() > 0) {
            revealPending = false;
            revealPart(previewPart, previewIndex, previewColumn);
        }
    }

    protected final WidgetState previewState(int index) {
        return index == previewIndex ? previewState : null;
    }

    protected final boolean previews(StylePart part) {
        return previewPart == part;
    }

    protected final int previewColumn() {
        return previewColumn;
    }

    protected abstract void saveScroll();

    protected abstract void restoreScroll();

    protected abstract void revealPart(StylePart part, int index, int column);
}
