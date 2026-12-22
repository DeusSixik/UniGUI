package dev.sixik.unigui.widgets;

import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Widget;

/** Части, которые повторяются по числу строк или столбцов контрола. */
public interface IndexedParts extends Widget {
    /** Предпросмотр частей, нарисованных владельцем без отдельных дочерних виджетов. */
    interface Preview extends IndexedParts {
        /** Число столбцов для второй координаты. Для одномерных частей равно нулю. */
        default int partColumns(StylePart part) { return 0; }

        /** Для зависимых размеров вторая координата определяется выбранным элементом. */
        default int partColumns(StylePart part, int index) { return partColumns(part); }

        /** Резервное значение конкретного элемента, например цвет типа порта. */
        default Object partFallback(StyleKey<?> key, int index, int column, WidgetState state) { return null; }

        /** Возвращает состояние, с которым рисуется конкретный экземпляр части. */
        WidgetState partState(StylePart part, int index, int column);

        /** Индексы начинаются с нуля. Состояние null возвращает режим Live. */
        void previewPart(StylePart part, int index, int column, WidgetState state);

        /** Снимает временные настройки отрисовки. */
        void clearPartPreview();

        /** Есть ли активный предпросмотр после изменения данных. */
        boolean previewingPart();
    }

    /** Число экземпляров части, включая строки вне видимой области. */
    int partCount(StylePart part);

    /** Локальное объявление без результата каскада. */
    <V> V partValue(StyleKey<V> key);

    /** Задаёт локальное объявление или снимает его при значении null. */
    <V> IndexedParts partValue(StyleKey<V> key, V value);
}
