package dev.sixik.unigui.widgets;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.style.MutableStyle;
import dev.sixik.unigui.api.style.Style;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;

/**
 * Общие стили компонентов и готовые варианты оформления встроенных виджетов.
 */
public final class WidgetStyles {
    /**
     * Запрещает создавать экземпляр каталога стилей.
     */
    private WidgetStyles() {
    }

    /**
     * Создаёт новый прозрачный цвет для объявления стиля.
     *
     * @return отдельный полностью прозрачный цвет
     */
    private static MutableColor transparent() {
        return MutableColor.rgba(0.0f, 0.0f, 0.0f, 0.0f);
    }

    /**
     * Стили однострочных и многострочных текстовых полей.
     */
    public static final class TextInput {
        /**
         * Оформление поля по умолчанию; уступает стилям темы и экземпляра.
         */
        public static final Style DEFAULT_CHROME = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.08f, 0.086f, 0.10f, 1.0f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.18f, 0.20f, 0.23f, 1.0f))
                .put(StyleKeys.BORDER_COLOR, WidgetState.HOVERED, MutableColor.rgba(0.30f, 0.33f, 0.38f, 1.0f))
                .put(StyleKeys.BORDER_COLOR, WidgetState.FOCUSED, MutableColor.rgba(0.29f, 0.62f, 1.0f, 1.0f))
                .put(StyleKeys.RADIUS, ControlMetrics.CONTROL_RADIUS);

        /**
         * Вариант без рамки и кольца фокуса, сохраняющий остальное оформление поля.
         */
        public static final Style UNCHROMED = new MutableStyle()
                .put(StyleKeys.BORDER_VISIBLE, false)
                .put(StyleKeys.BORDER_COLOR, WidgetState.NORMAL, transparent())
                .put(StyleKeys.BORDER_COLOR, WidgetState.HOVERED, transparent())
                .put(StyleKeys.BORDER_COLOR, WidgetState.FOCUSED, transparent())
                .put(StyleKeys.FOCUS_RING_COLOR, transparent());

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private TextInput() {
        }
    }

    /**
     * Варианты поверхности для элементов, которые рисуют собственное содержимое.
     */
    public static final class Surface {
        /**
         * Скрывает стандартные фон и рамку.
         */
        public static final Style UNSURFACED = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, false)
                .put(StyleKeys.BORDER_VISIBLE, false);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Surface() {
        }
    }

    /**
     * Стили обычных кнопок.
     */
    public static final class Button {
        /**
         * Стандартная поверхность; цвета задаются темой.
         */
        public static final Style DEFAULT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BORDER_VISIBLE, true);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Button() {
        }
    }

    /**
     * Стили ползунков и полос прокрутки.
     */
    public static final class RangeControls {
        /**
         * Стандартное оформление Slider с прежней геометрией.
         */
        public static final Style SLIDER = new MutableStyle()
                .put(StyleKeys.TRACK_THICKNESS, 0.0f)
                .put(StyleKeys.THUMB_THICKNESS, 8.0f)
                .put(StyleKeys.THUMB_RADIUS, 2.0f);

        /**
         * Стандартное оформление ScrollBar с прежней геометрией.
         */
        public static final Style SCROLL_BAR = new MutableStyle()
                .put(StyleKeys.THUMB_THICKNESS, WidgetState.NORMAL, 3.0f)
                .put(StyleKeys.THUMB_THICKNESS, WidgetState.HOVERED, 6.0f)
                .put(StyleKeys.THUMB_THICKNESS, WidgetState.PRESSED, 6.0f);

        private RangeControls() {
        }
    }

    /**
     * Стили checked-контролов с самостоятельными индикаторами.
     */
    public static final class CheckedControls {
        /**
         * Стандартная геометрия RadioButton.
         */
        public static final Style RADIO_BUTTON = new MutableStyle()
                .putAll(Surface.UNSURFACED)
                .put(StyleKeys.RADIO_OUTER_SIZE, 12.0f)
                .put(StyleKeys.RADIO_INNER_SIZE, 6.0f)
                .put(StyleKeys.RADIO_TEXT_GAP, 4.0f);

        private CheckedControls() {
        }
    }

    /**
     * Стили многострочных текстовых полей.
     */
    public static final class TextArea {
        /**
         * Поверхность редактора по умолчанию; уступает стилям темы и экземпляра.
         */
        public static final Style DEFAULT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.04f, 0.04f, 0.04f, 0.82f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.35f, 0.35f, 0.35f, 1.0f));

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private TextArea() {
        }
    }

    /**
     * Стили контейнеров-карточек {@code View}.
     */
    public static final class View {
        /**
         * Поверхность {@code View} по умолчанию; уступает стилям темы и экземпляра.
         */
        public static final Style DEFAULT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.030f, 0.036f, 0.050f, 0.92f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.20f, 0.28f, 0.38f, 0.82f))
                .put(StyleKeys.RADIUS, 5.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private View() {
        }
    }

    /**
     * Стили поверхностей предпросмотра предметов и сущностей Minecraft.
     */
    public static final class MinecraftPreview {
        /**
         * Поверхность предпросмотра по умолчанию; уступает стилям темы и экземпляра.
         */
        public static final Style DEFAULT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.035f, 0.040f, 0.055f, 0.94f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.20f, 0.23f, 0.30f, 0.92f))
                .put(StyleKeys.RADIUS, 4.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private MinecraftPreview() {
        }
    }

    /**
     * Стили визуальной дорожки разделителя панелей.
     */
    public static final class Splitter {
        /**
         * Дорожка разделителя по умолчанию; уступает стилям темы и экземпляра.
         */
        public static final Style DEFAULT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.09f, 0.10f, 0.12f, 0.95f))
                .put(StyleKeys.BORDER_VISIBLE, false)
                .put(StyleKeys.RADIUS, 2.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Splitter() {
        }
    }

    /**
     * Стили виджетов отображения табличных данных.
     */
    public static final class Data {
        /**
         * Стандартное оформление {@code VirtualTableView}; уступает теме и локальным стилям.
         *
         * <p>Фон и рамка самого виджета по умолчанию не рисуются: таблица состоит из шапки и строк.
         * Достаточно объявить {@code background.visible} и {@code border.visible}, чтобы получить
         * обрамляющую поверхность.</p>
         */
        public static final Style VIRTUAL_TABLE_VIEW = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, false)
                .put(StyleKeys.BORDER_VISIBLE, false)
                .put(StyleKeys.BORDER_WIDTH, 1.0f)
                .put(StyleKeys.RADIUS, 0.0f)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.04f, 0.04f, 0.04f, 0.82f))
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.25f, 0.25f, 0.25f, 0.65f))
                .put(StyleKeys.TEXT_COLOR, MutableColor.rgba(1.0f, 1.0f, 1.0f, 1.0f))
                .put(StyleKeys.TABLE_HEADER_COLOR, MutableColor.rgba(0.10f, 0.10f, 0.10f, 1.0f))
                .put(StyleKeys.TABLE_HEADER_HOVER_COLOR, MutableColor.rgba(0.17f, 0.17f, 0.18f, 1.0f))
                .put(StyleKeys.TABLE_ROW_COLOR, MutableColor.rgba(0.04f, 0.04f, 0.04f, 0.35f))
                .put(StyleKeys.TABLE_ALTERNATE_ROW_COLOR, MutableColor.rgba(0.08f, 0.08f, 0.08f, 0.35f))
                .put(StyleKeys.TABLE_HOVER_COLOR, MutableColor.rgba(1.0f, 1.0f, 1.0f, 0.07f))
                .put(StyleKeys.TABLE_SELECTED_COLOR, MutableColor.rgba(0.18f, 0.45f, 0.75f, 0.42f))
                .put(StyleKeys.TABLE_GRID_COLOR, MutableColor.rgba(0.25f, 0.25f, 0.25f, 0.65f))
                .put(StyleKeys.TABLE_GRID_LINES, dev.sixik.unigui.api.style.TableGridLines.BOTH)
                .put(StyleKeys.TABLE_ACTIVE_CELL_COLOR, MutableColor.rgba(1.0f, 1.0f, 1.0f, 0.72f))
                .put(StyleKeys.TABLE_CELL_PADDING, 3.0f)
                .put(StyleKeys.TABLE_SORT_INDICATOR_STYLE, dev.sixik.unigui.api.style.TableSortIndicatorStyle.CHEVRON);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Data() {
        }
    }

    /**
     * Стили виджетов визуализации данных: {@code Sparkline}, {@code Chart} и {@code GraphView}.
     *
     * <p>Значения воспроизводят прежнюю тёмную палитру. Цвета, которые пользователь задал на экземпляре
     * через {@code lineColor()}, {@code barColor()} и аналогичные методы, остаются приоритетнее стиля.</p>
     */
    public static final class Plot {
        /**
         * Компактный график тренда без фона и рамки; тонкая линия с лёгкой заливкой под ней.
         */
        public static final Style SPARKLINE = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, false)
                .put(StyleKeys.BORDER_VISIBLE, false)
                .put(StyleKeys.BACKGROUND_COLOR, c(0.04f, 0.05f, 0.07f, 0.55f))
                .put(StyleKeys.BORDER_COLOR, c(0.20f, 0.25f, 0.33f, 0.80f))
                .put(StyleKeys.BORDER_WIDTH, 1.0f)
                .put(StyleKeys.RADIUS, 3.0f)
                .put(StyleKeys.TEXT_COLOR, c(0.92f, 0.96f, 1.0f, 1.0f))
                .put(StyleKeys.TEXT_SIZE, 9.0f)
                .put(StyleKeys.PLOT_LINE_COLOR, c(0.25f, 0.85f, 1.0f, 1.0f))
                .put(StyleKeys.PLOT_LINE_WIDTH, 1.5f)
                .put(StyleKeys.PLOT_FILL_COLOR, c(0.25f, 0.85f, 1.0f, 0.34f))
                .put(StyleKeys.PLOT_FILL_VISIBLE, true)
                .put(StyleKeys.PLOT_POINT_COLOR, c(0.90f, 0.96f, 1.0f, 0.96f))
                .put(StyleKeys.PLOT_POINT_HOVER_COLOR, c(1.0f, 0.84f, 0.34f, 1.0f))
                .put(StyleKeys.PLOT_POINT_RADIUS, 3.0f)
                .put(StyleKeys.PLOT_TOOLTIP_BACKGROUND_COLOR, c(0.025f, 0.030f, 0.040f, 0.96f))
                .put(StyleKeys.PLOT_TOOLTIP_BORDER_COLOR, c(0.25f, 0.78f, 1.0f, 0.92f))
                .put(StyleKeys.PLOT_TOOLTIP_TEXT_COLOR, c(0.92f, 0.96f, 1.0f, 1.0f));
        /**
         * Полноразмерный график с осями, сеткой, столбцами и поверхностью-подложкой.
         */
        public static final Style CHART = new MutableStyle()
                .putAll(SPARKLINE)
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.PLOT_LINE_WIDTH, 2.0f)
                .put(StyleKeys.PLOT_AXIS_COLOR, c(0.35f, 0.45f, 0.58f, 0.85f))
                .put(StyleKeys.PLOT_GRID_COLOR, c(0.35f, 0.45f, 0.58f, 0.22f))
                .put(StyleKeys.PLOT_GRID_VISIBLE, true)
                .put(StyleKeys.PLOT_BAR_COLOR, c(0.25f, 0.72f, 1.0f, 0.72f))
                .put(StyleKeys.PLOT_BAR_HOVER_COLOR, c(1.0f, 0.78f, 0.28f, 0.88f))
                .put(StyleKeys.PLOT_BAR_GAP, 4.0f)
                .put(StyleKeys.PLOT_BAR_RADIUS, 2.0f);
        /**
         * Диаграмма связей: круглые узлы, направленные рёбра со стрелками и подсветка связей наведённого узла.
         */
        public static final Style GRAPH_VIEW = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, c(0.04f, 0.05f, 0.07f, 0.55f))
                .put(StyleKeys.BORDER_COLOR, c(0.20f, 0.25f, 0.33f, 0.80f))
                .put(StyleKeys.BORDER_WIDTH, 1.0f)
                .put(StyleKeys.RADIUS, 3.0f)
                .put(StyleKeys.TEXT_COLOR, c(0.75f, 0.90f, 1.0f, 1.0f))
                .put(StyleKeys.TEXT_SIZE, 9.0f)
                .put(StyleKeys.GRAPH_NODE_COLOR, c(0.25f, 0.78f, 1.0f, 0.95f))
                .put(StyleKeys.GRAPH_NODE_HOVER_COLOR, c(1.0f, 0.78f, 0.28f, 1.0f))
                .put(StyleKeys.GRAPH_NODE_BORDER_COLOR, c(0.0f, 0.0f, 0.0f, 0.40f))
                .put(StyleKeys.GRAPH_NODE_RADIUS, 6.0f)
                .put(StyleKeys.GRAPH_EDGE_COLOR, c(0.55f, 0.68f, 0.82f, 0.70f))
                .put(StyleKeys.GRAPH_EDGE_HOVER_COLOR, c(1.0f, 0.78f, 0.28f, 0.95f))
                .put(StyleKeys.GRAPH_EDGE_WIDTH, 1.5f)
                .put(StyleKeys.GRAPH_ARROW_SIZE, 7.0f)
                .put(StyleKeys.PLOT_TOOLTIP_BACKGROUND_COLOR, c(0.025f, 0.030f, 0.040f, 0.96f))
                .put(StyleKeys.PLOT_TOOLTIP_BORDER_COLOR, c(0.25f, 0.78f, 1.0f, 0.92f))
                .put(StyleKeys.PLOT_TOOLTIP_TEXT_COLOR, c(0.92f, 0.96f, 1.0f, 1.0f));

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Plot() {
        }

        private static MutableColor c(float r, float g, float b, float a) {
            return MutableColor.rgba(r, g, b, a);
        }
    }

    /**
     * Стили элементов навигации и их поверхностей.
     */
    public static final class Navigation {
        /**
         * Стандартное оформление строк и маркеров TreeView.
         */
        public static final Style TREE_VIEW = new MutableStyle()
                .put(StyleKeys.TREE_ROW_HEIGHT, ControlMetrics.ROW_HEIGHT)
                .put(StyleKeys.TREE_ROW_STYLE, dev.sixik.unigui.api.style.TreeRowStyle.PILL)
                .put(StyleKeys.TREE_DISCLOSURE_STYLE, dev.sixik.unigui.api.style.TreeDisclosureStyle.CHEVRON)
                .put(StyleKeys.TREE_ROW_RADIUS, 4.0f)
                .put(StyleKeys.TREE_ROW_INSET_X, 4.0f)
                .put(StyleKeys.TREE_ROW_INSET_Y, 1.0f)
                .put(StyleKeys.TREE_INDENT_WIDTH, 18.0f)
                .put(StyleKeys.TREE_FOLDER_FILL_ENABLED, false)
                .put(StyleKeys.TREE_HOVER_COLOR, MutableColor.rgba(0.165f, 0.184f, 0.216f, 1.0f))
                .put(StyleKeys.TREE_SELECTED_COLOR, MutableColor.rgba(0.149f, 0.251f, 0.369f, 1.0f))
                .put(StyleKeys.TREE_TEXT_COLOR, MutableColor.rgba(0.604f, 0.643f, 0.690f, 1.0f))
                .put(StyleKeys.TREE_SELECTED_TEXT_COLOR, MutableColor.rgba(0.910f, 0.933f, 0.957f, 1.0f))
                .put(StyleKeys.TREE_DISABLED_TEXT_COLOR, MutableColor.rgba(0.373f, 0.404f, 0.447f, 1.0f))
                .put(StyleKeys.TREE_DISCLOSURE_COLOR, MutableColor.rgba(0.373f, 0.404f, 0.447f, 1.0f))
                .put(StyleKeys.TREE_ICON_COLOR, MutableColor.rgba(0.604f, 0.643f, 0.690f, 1.0f));

        /**
         * Боковая навигация: полноширинные строки, шеврон у групп, акцентная заливка выбранного пункта.
         *
         * <p>Использует ключи {@code tree.*}, потому что {@code NavigationView} построен на {@code TreeView}.
         * Фон и рамка выключены: подложку даёт контейнер, в котором лежит навигация.</p>
         */
        public static final Style NAVIGATION_VIEW = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, false)
                .put(StyleKeys.BORDER_VISIBLE, false)
                .put(StyleKeys.TREE_ROW_HEIGHT, ControlMetrics.BAR_HEIGHT)
                .put(StyleKeys.TREE_ROW_STYLE, dev.sixik.unigui.api.style.TreeRowStyle.FULL_WIDTH)
                .put(StyleKeys.TREE_DISCLOSURE_STYLE, dev.sixik.unigui.api.style.TreeDisclosureStyle.CHEVRON)
                .put(StyleKeys.TREE_INDENT_WIDTH, 16.0f)
                .put(StyleKeys.TREE_HOVER_COLOR, MutableColor.rgba(0.200f, 0.243f, 0.290f, 1.0f))
                .put(StyleKeys.TREE_SELECTED_COLOR, MutableColor.rgba(0.0f, 0.396f, 0.667f, 1.0f))
                .put(StyleKeys.TREE_TEXT_COLOR, MutableColor.rgba(0.835f, 0.871f, 0.906f, 1.0f))
                .put(StyleKeys.TREE_SELECTED_TEXT_COLOR, MutableColor.rgba(1.0f, 1.0f, 1.0f, 1.0f))
                .put(StyleKeys.TREE_DISABLED_TEXT_COLOR, MutableColor.rgba(0.435f, 0.482f, 0.529f, 1.0f))
                .put(StyleKeys.TREE_DISCLOSURE_COLOR, MutableColor.rgba(0.835f, 0.871f, 0.906f, 1.0f))
                .put(StyleKeys.TREE_ICON_COLOR, MutableColor.rgba(0.690f, 0.745f, 0.800f, 1.0f));

        /**
         * Форма элементов пути навигации; цвета состояний задаются во время работы.
         */
        public static final Style BREADCRUMB_ITEM = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BORDER_VISIBLE, false)
                .put(StyleKeys.RADIUS, 3.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Navigation() {
        }
    }

    /**
     * Стили поверхностей стыковки панелей и административной консоли.
     */
    public static final class Tools {
        /**
         * Поверхность корня стыковки; уступает стилям темы и экземпляра.
         */
        public static final Style DOCKING_ROOT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.105f, 0.105f, 0.112f, 1.0f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.070f, 0.070f, 0.075f, 1.0f))
                .put(StyleKeys.BORDER_WIDTH, 1.0f)
                .put(StyleKeys.RADIUS, 0.0f);

        /**
         * Стандартная корневая поверхность расширяемой административной консоли.
         */
        public static final Style ADMIN_CONSOLE = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.025f, 0.030f, 0.038f, 0.96f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.28f, 0.36f, 0.44f, 0.82f))
                .put(StyleKeys.RADIUS, 6.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Tools() {
        }
    }

    /**
     * Стили заголовков и вариантов списков выбора.
     */
    public static final class Selection {
        /**
         * Поверхность без рамки для кнопок-заголовков {@code ComboBox} и {@code DropDownBox}.
         */
        public static final Style DROPDOWN_HEADER = new MutableStyle()
                .put(StyleKeys.BORDER_VISIBLE, true);

        /**
         * Стандартная поверхность списка ComboBox; уступает теме и локальным стилям.
         */
        public static final Style DROPDOWN_HOST = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.118f, 0.129f, 0.149f, 0.97f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.180f, 0.200f, 0.231f, 1.0f))
                .put(StyleKeys.RADIUS, ControlMetrics.CONTROL_RADIUS);

        /**
         * Прозрачная поверхность без рамки для строк вариантов {@code ComboBox}.
         */
        public static final Style DROPDOWN_OPTION = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.0f, 0.0f, 0.0f, 0.0f))
                .put(StyleKeys.BACKGROUND_COLOR, WidgetState.HOVERED, MutableColor.rgba(0.24f, 0.28f, 0.35f, 0.92f))
                .put(StyleKeys.BACKGROUND_COLOR, WidgetState.PRESSED, MutableColor.rgba(0.24f, 0.28f, 0.35f, 0.92f))
                .put(StyleKeys.BACKGROUND_COLOR, WidgetState.CHECKED, MutableColor.rgba(0.149f, 0.251f, 0.369f, 1.0f))
                .put(StyleKeys.BORDER_VISIBLE, false)
                .put(StyleKeys.RADIUS, 4.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Selection() {
        }
    }

    /**
     * Стили перемещаемых окон с изменяемым размером.
     */
    public static final class Window {
        /**
         * Поверхность окна по умолчанию; уступает стилям темы и экземпляра.
         */
        public static final Style DEFAULT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.220f, 0.220f, 0.235f, 1.0f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.070f, 0.070f, 0.075f, 1.0f))
                .put(StyleKeys.RADIUS, 4.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Window() {
        }
    }

    /**
     * Стили поверхностей всплывающих подсказок.
     */
    public static final class Tooltip {
        /**
         * Поверхность подсказки по умолчанию; уступает стилям темы и экземпляра.
         */
        public static final Style DEFAULT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.02f, 0.025f, 0.035f, 0.94f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.25f, 0.78f, 1.0f, 0.85f))
                .put(StyleKeys.RADIUS, 3.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Tooltip() {
        }
    }

    /**
     * Стили временных уведомлений.
     */
    public static final class Toast {
        /**
         * Поверхность уведомления по умолчанию; уступает стилям темы и экземпляра.
         */
        public static final Style DEFAULT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.035f, 0.043f, 0.060f, 0.96f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.30f, 0.78f, 1.0f, 0.75f))
                .put(StyleKeys.RADIUS, 5.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Toast() {
        }
    }

    /**
     * Стили поверхностей всплывающих окон, привязанных к элементу.
     */
    public static final class Popup {
        /**
         * Поверхность всплывающего окна по умолчанию; уступает стилям темы и экземпляра.
         */
        public static final Style DEFAULT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.025f, 0.030f, 0.040f, 0.97f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.25f, 0.78f, 1.0f, 0.90f))
                .put(StyleKeys.RADIUS, 3.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private Popup() {
        }
    }

    /**
     * Стили поверхностей контекстных меню.
     */
    public static final class ContextMenu {
        /**
         * Поверхность контекстного меню по умолчанию; уступает стилям темы и экземпляра.
         */
        public static final Style DEFAULT = new MutableStyle()
                .put(StyleKeys.BACKGROUND_VISIBLE, true)
                .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.025f, 0.030f, 0.040f, 0.98f))
                .put(StyleKeys.BORDER_VISIBLE, true)
                .put(StyleKeys.BORDER_COLOR, MutableColor.rgba(0.25f, 0.78f, 1.0f, 0.85f))
                .put(StyleKeys.RADIUS, 3.0f);

        /**
         * Запрещает создавать экземпляр пространства имён стилей.
         */
        private ContextMenu() {
        }
    }
}
