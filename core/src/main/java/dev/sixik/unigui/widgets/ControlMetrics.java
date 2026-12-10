package dev.sixik.unigui.widgets;

/**
 * Единая шкала размеров стандартных контролов в UI-пикселях.
 *
 * <p>Кнопки, поля, выпадающие списки, вкладки и строки списков берут размеры отсюда, поэтому рядом в одной строке
 * они всегда одной высоты. Новый контрол должен использовать эти значения, а не собственные константы.</p>
 */
public final class ControlMetrics {
    /**
     * Высота однострочного контрола: кнопки, поля ввода, заголовка выпадающего списка, вкладки.
     */
    public static final float CONTROL_HEIGHT = 18.0f;
    /**
     * Высота строки списка, дерева и меню.
     */
    public static final float ROW_HEIGHT = CONTROL_HEIGHT;
    /**
     * Высота полосы, внутри которой лежат контролы: панели инструментов, строки меню, боковой навигации.
     */
    public static final float BAR_HEIGHT = 22.0f;
    /**
     * Горизонтальный отступ текста от края контрола.
     */
    public static final float CONTROL_PADDING_X = 8.0f;
    /**
     * Радиус скругления контролов и выпадающих панелей.
     */
    public static final float CONTROL_RADIUS = 4.0f;
    /**
     * Зазор между контролом и открытой под ним панелью.
     */
    public static final float POPUP_GAP = 2.0f;

    private ControlMetrics() {
    }
}
