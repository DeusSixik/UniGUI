package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.animation.AnimationEasing;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.ImageFit;
import dev.sixik.unigui.api.render.SliceBorders;
import dev.sixik.unigui.api.render.TextureGroup;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.render.shaders.ShaderInputs;
import dev.sixik.unigui.api.text.TextTransform;
import dev.sixik.unigui.api.widget.visual.BackgroundKind;

/**
 * Built-in typed keys for the style system.
 *
 * <p>These keys are used by Java builders, StylePack XML, and the editor inspector.
 * Raw string ids are defined separately in {@link StyleIds.Key}, while this class pairs each id
 * with its expected Java value type.</p>
 */
@AiDoc(
        summary = "Catalog of standard typed `StyleKey` constants for built-in UniGUI widget properties.",
        purpose = "Provides compile-time type-safe keys for background, border, text, control, tree, table, plot, graph, and transition properties.",
        useWhen = "Read or write any built-in style property on `Style`, `MutableStyle`, or `StylePack`.",
        criticalRules = {
                "Always use these constants for standard properties so `StyleKeyRegistry` and XML serialization match.",
                "Never pass a value whose runtime type does not match the constant's generic `StyleKey<T>` type."
        },
        related = {"StyleKey", "StyleIds", "StyleKeyRegistry", "Style", "MutableStyle"})
public final class StyleKeys {
    /**
     * Optional renderer override for the widget type to which this style applies.
     *
     * <p>The value is a {@link dev.sixik.unigui.api.widget.render.WidgetRender} or its string
     * id from the registry. A renderer assigned directly on a widget instance still takes priority
     * over this key.</p>
     */
    public static final StyleKey<Object> RENDERER = StyleKey.of(StyleIds.Key.RENDERER, Object.class);

    /** Заливка, тень и свечение изменяют только отрисовку поверхности. */
    public static final StyleKey<SurfaceEffects.Gradient> BACKGROUND_GRADIENT = StyleKey.of(StyleIds.Key.BACKGROUND_GRADIENT, SurfaceEffects.Gradient.class);
    public static final StyleKey<SurfaceEffects.Shadow> SHADOW = StyleKey.of(StyleIds.Key.SHADOW, SurfaceEffects.Shadow.class);
    public static final StyleKey<SurfaceEffects.Glow> GLOW = StyleKey.of(StyleIds.Key.GLOW, SurfaceEffects.Glow.class);

    /**
     * Surface background source: none, color, texture, or shader.
     */
    public static final StyleKey<BackgroundKind> BACKGROUND_KIND = StyleKey.of(StyleIds.Key.BACKGROUND_KIND, BackgroundKind.class);

    /**
     * Background fill color of the widget's base rectangle.
     */
    public static final StyleKey<ColorView> BACKGROUND_COLOR = StyleKey.of(StyleIds.Key.BACKGROUND_COLOR, ColorView.class);

    /**
     * Background texture of the widget.
     */
    public static final StyleKey<TextureHandle> BACKGROUND_TEXTURE = StyleKey.of(StyleIds.Key.BACKGROUND_TEXTURE, TextureHandle.class);

    /**
     * Ordered group of texture layers for the background surface.
     */
    public static final StyleKey<TextureGroup> BACKGROUND_TEXTURE_GROUP =
            StyleKey.of(StyleIds.Key.BACKGROUND_TEXTURE_GROUP, TextureGroup.class);

    /**
     * Normalized source rectangle for a single background texture.
     */
    public static final StyleKey<RectView> BACKGROUND_TEXTURE_SOURCE =
            StyleKey.of(StyleIds.Key.BACKGROUND_TEXTURE_SOURCE, RectView.class);
    /**
     * Layers above the base background and below the border. An empty group hides inherited layers.
     */
    public static final StyleKey<TextureGroup> OVERLAY_TEXTURES = StyleKey.of(StyleIds.Key.OVERLAY_TEXTURES, TextureGroup.class);
    /**
     * Uniforms and sampler bindings are replaced together so a name cannot denote both.
     */
    public static final StyleKey<ShaderInputs> SHADER_INPUTS = StyleKey.of(StyleIds.Key.SHADER_INPUTS, ShaderInputs.class);
    public static final StyleKey<ShaderDrawOptions> SHADER_OPTIONS = StyleKey.of(StyleIds.Key.SHADER_OPTIONS, ShaderDrawOptions.class);

    /**
     * Tint color applied to the background texture.
     */
    public static final StyleKey<ColorView> BACKGROUND_TEXTURE_TINT = StyleKey.of(StyleIds.Key.BACKGROUND_TEXTURE_TINT, ColorView.class);

    /**
     * Fit mode for placing the background texture within widget bounds.
     */
    public static final StyleKey<ImageFit> BACKGROUND_TEXTURE_FIT = StyleKey.of(StyleIds.Key.BACKGROUND_TEXTURE_FIT, ImageFit.class);

    /**
     * Nine-slice border insets of the background texture in texture pixels.
     */
    public static final StyleKey<SliceBorders> SLICE_BORDERS = StyleKey.of(StyleIds.Key.SLICE_BORDERS, SliceBorders.class);

    /**
     * Whether the background surface is rendered.
     */
    public static final StyleKey<Boolean> BACKGROUND_VISIBLE = StyleKey.of(StyleIds.Key.BACKGROUND_VISIBLE, Boolean.class);

    /**
     * Background shader of the widget.
     */
    public static final StyleKey<ShaderHandle> BACKGROUND_SHADER = StyleKey.of(StyleIds.Key.BACKGROUND_SHADER, ShaderHandle.class);

    /**
     * Border color of the widget.
     */
    public static final StyleKey<ColorView> BORDER_COLOR = StyleKey.of(StyleIds.Key.BORDER_COLOR, ColorView.class);

    /**
     * Whether the surface border is rendered.
     */
    public static final StyleKey<Boolean> BORDER_VISIBLE = StyleKey.of(StyleIds.Key.BORDER_VISIBLE, Boolean.class);

    /**
     * Primary text color.
     */
    public static final StyleKey<ColorView> TEXT_COLOR = StyleKey.of(StyleIds.Key.TEXT_COLOR, ColorView.class);

    /** Идентификатор шрифта. Файл ищется в пакете того виджета, к которому применён стиль. */
    public static final StyleKey<String> TEXT_FONT = StyleKey.of(StyleIds.Key.TEXT_FONT, String.class);

    /**
     * Text size in logical UI pixels for text controls.
     */
    public static final StyleKey<Float> TEXT_SIZE = StyleKey.of(StyleIds.Key.TEXT_SIZE, Float.class);

    /**
     * Межбуквенный интервал в долях размера шрифта.
     */
    public static final StyleKey<Float> TEXT_TRACKING = StyleKey.of(StyleIds.Key.TEXT_TRACKING, Float.class);

    /**
     * Text transformation applied before measurement and rendering.
     */
    public static final StyleKey<TextTransform> TEXT_TRANSFORM = StyleKey.of(StyleIds.Key.TEXT_TRANSFORM, TextTransform.class);

    /**
     * Fill color of the {@code Checkbox} indicator box per state.
     */
    public static final StyleKey<ColorView> CHECKBOX_BACKGROUND_COLOR =
            StyleKey.of(StyleIds.Key.CHECKBOX_BACKGROUND_COLOR, ColorView.class);

    /**
     * Color of the mark (dot, check, or cross) inside a checked {@code Checkbox}; falls back to accent color when unset.
     */
    public static final StyleKey<ColorView> CHECKBOX_MARK_COLOR =
            StyleKey.of(StyleIds.Key.CHECKBOX_MARK_COLOR, ColorView.class);

    /**
     * Shape of the mark inside a checked {@code Checkbox}: dot, square, check, or cross.
     */
    public static final StyleKey<CheckboxMarkShape> CHECKBOX_MARK_SHAPE =
            StyleKey.of(StyleIds.Key.CHECKBOX_MARK_SHAPE, CheckboxMarkShape.class);

    /**
     * Selection cursor and hue marker color for {@code ColorPicker}.
     */
    public static final StyleKey<ColorView> COLOR_PICKER_SELECTION_COLOR =
            StyleKey.of(StyleIds.Key.COLOR_PICKER_SELECTION_COLOR, ColorView.class);

    /**
     * Border color of the color plane in {@code ColorPicker}.
     */
    public static final StyleKey<ColorView> COLOR_PICKER_PLANE_BORDER_COLOR =
            StyleKey.of(StyleIds.Key.COLOR_PICKER_PLANE_BORDER_COLOR, ColorView.class);

    /**
     * Border color of preview, current, and original swatches in {@code ColorPicker}.
     */
    public static final StyleKey<ColorView> COLOR_PICKER_SWATCH_BORDER_COLOR =
            StyleKey.of(StyleIds.Key.COLOR_PICKER_SWATCH_BORDER_COLOR, ColorView.class);

    /**
     * Placeholder text color in input-like widgets.
     */
    public static final StyleKey<ColorView> PLACEHOLDER_COLOR = StyleKey.of(StyleIds.Key.PLACEHOLDER_COLOR, ColorView.class);

    /**
     * Caret color in single-line and multi-line text editors.
     */
    public static final StyleKey<ColorView> CARET_COLOR = StyleKey.of(StyleIds.Key.CARET_COLOR, ColorView.class);

    /**
     * Outer focus ring color for text fields.
     */
    public static final StyleKey<ColorView> FOCUS_RING_COLOR = StyleKey.of(StyleIds.Key.FOCUS_RING_COLOR, ColorView.class);

    /**
     * Accent color for selected, focused, or active widget parts.
     */
    public static final StyleKey<ColorView> ACCENT_COLOR = StyleKey.of(StyleIds.Key.ACCENT_COLOR, ColorView.class);

    /**
     * Track color for slider, progress, and scrollbar widgets.
     */
    public static final StyleKey<ColorView> TRACK_COLOR = StyleKey.of(StyleIds.Key.TRACK_COLOR, ColorView.class);

    /**
     * Thumb/handle color for slider and scrollbar widgets.
     */
    public static final StyleKey<ColorView> THUMB_COLOR = StyleKey.of(StyleIds.Key.THUMB_COLOR, ColorView.class);

    /**
     * Thumb corner radius in logical UI pixels; half its size forms a circle.
     */
    public static final StyleKey<Float> THUMB_RADIUS = StyleKey.of(StyleIds.Key.THUMB_RADIUS, Float.class);

    /**
     * Thickness of a slider, scrollbar, progress or loading track in UI pixels. Zero selects the automatic size.
     */
    public static final StyleKey<Float> TRACK_THICKNESS = StyleKey.of(StyleIds.Key.TRACK_THICKNESS, Float.class);

    /**
     * {@code Slider} thumb width or {@code ScrollBar} thumb thickness in logical pixels.
     */
    public static final StyleKey<Float> THUMB_THICKNESS = StyleKey.of(StyleIds.Key.THUMB_THICKNESS, Float.class);

    /**
     * Progress fill color for {@code HoldButton}.
     */
    public static final StyleKey<ColorView> HOLD_COLOR = StyleKey.of(StyleIds.Key.HOLD_COLOR, ColorView.class);

    /**
     * Outer indicator size of {@code RadioButton} in logical pixels.
     */
    public static final StyleKey<Float> RADIO_OUTER_SIZE = StyleKey.of(StyleIds.Key.RADIO_OUTER_SIZE, Float.class);

    /**
     * Inner selected mark size of {@code RadioButton} in logical pixels.
     */
    public static final StyleKey<Float> RADIO_INNER_SIZE = StyleKey.of(StyleIds.Key.RADIO_INNER_SIZE, Float.class);

    /**
     * Gap between the {@code RadioButton} indicator and its label in logical pixels.
     */
    public static final StyleKey<Float> RADIO_TEXT_GAP = StyleKey.of(StyleIds.Key.RADIO_TEXT_GAP, Float.class);

    /**
     * Border thickness in logical UI pixels.
     */
    public static final StyleKey<Float> BORDER_WIDTH = StyleKey.of(StyleIds.Key.BORDER_WIDTH, Float.class);

    /**
     * Corner radius in logical UI pixels.
     */
    public static final StyleKey<Float> RADIUS = StyleKey.of(StyleIds.Key.RADIUS, Float.class);

    /**
     * Whether {@code Shape} is rendered as a stroke instead of a fill.
     */
    public static final StyleKey<Boolean> SHAPE_STROKE = StyleKey.of(StyleIds.Key.SHAPE_STROKE, Boolean.class);

    /**
     * Fill color of a {@code Shape} primitive.
     */
    public static final StyleKey<ColorView> SHAPE_COLOR = StyleKey.of(StyleIds.Key.SHAPE_COLOR, ColorView.class);

    /**
     * Geometric primitive type for {@code Shape}: {@code rect}, {@code rounded-rect}, {@code circle}, or {@code line}.
     */
    public static final StyleKey<String> SHAPE_TYPE = StyleKey.of(StyleIds.Key.SHAPE_TYPE, String.class);

    /**
     * Fill or stroke color of a vector {@code Path}.
     */
    public static final StyleKey<ColorView> PATH_COLOR = StyleKey.of(StyleIds.Key.PATH_COLOR, ColorView.class);

    /**
     * Whether a vector {@code Path} is rendered as a stroke instead of a fill.
     */
    public static final StyleKey<Boolean> PATH_STROKE = StyleKey.of(StyleIds.Key.PATH_STROKE, Boolean.class);

    /**
     * Stroke width of a vector {@code Path}.
     */
    public static final StyleKey<Float> PATH_STROKE_WIDTH = StyleKey.of(StyleIds.Key.PATH_STROKE_WIDTH, Float.class);

    /**
     * Linear list or grid layout mode for {@code VirtualListView}.
     */
    public static final StyleKey<VirtualListViewMode> VIRTUAL_LIST_VIEW_MODE =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_VIEW_MODE, VirtualListViewMode.class);
    /**
     * Height of a single item in list mode.
     */
    public static final StyleKey<Float> VIRTUAL_LIST_ITEM_HEIGHT =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_ITEM_HEIGHT, Float.class);
    /**
     * Preferred grid cell width used for responsive column auto-fit.
     */
    public static final StyleKey<Float> VIRTUAL_LIST_GRID_CELL_WIDTH =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_GRID_CELL_WIDTH, Float.class);
    /**
     * Fixed grid cell height.
     */
    public static final StyleKey<Float> VIRTUAL_LIST_GRID_CELL_HEIGHT =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_GRID_CELL_HEIGHT, Float.class);
    /**
     * Fixed number of grid columns; zero enables responsive auto-fit.
     */
    public static final StyleKey<Integer> VIRTUAL_LIST_GRID_COLUMNS =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_GRID_COLUMNS, Integer.class);
    /**
     * Vertical gap between rows.
     */
    public static final StyleKey<Float> VIRTUAL_LIST_ROW_GAP =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_ROW_GAP, Float.class);
    /**
     * Horizontal gap between grid cells.
     */
    public static final StyleKey<Float> VIRTUAL_LIST_COLUMN_GAP =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_COLUMN_GAP, Float.class);
    /**
     * Inner padding of the virtual viewport.
     */
    public static final StyleKey<EdgeInsets> VIRTUAL_LIST_PADDING =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_PADDING, EdgeInsets.class);
    /**
     * Number of extra virtual rows materialized outside the viewport bounds.
     */
    public static final StyleKey<Integer> VIRTUAL_LIST_OVERSCAN =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_OVERSCAN, Integer.class);
    /**
     * Maximum number of retained offscreen item widgets.
     */
    public static final StyleKey<Integer> VIRTUAL_LIST_OFFSCREEN_CACHE_SIZE =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_OFFSCREEN_CACHE_SIZE, Integer.class);
    /**
     * Vertical scroll step in logical UI pixels.
     */
    public static final StyleKey<Float> VIRTUAL_LIST_SCROLL_STEP =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_SCROLL_STEP, Float.class);
    /**
     * Whether wheel events should be consumed when at scroll bounds.
     */
    public static final StyleKey<Boolean> VIRTUAL_LIST_CONSUME_WHEEL_AT_BOUNDS =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_CONSUME_WHEEL_AT_BOUNDS, Boolean.class);

    /** Цвета составных частей ComboBox, включая вынесенный в оверлей список. */
    public static final StyleKey<ColorView> COMBO_HEADER_BACKGROUND = StyleKey.of(StyleIds.Key.COMBO_HEADER_BACKGROUND, ColorView.class);
    public static final StyleKey<ColorView> COMBO_HEADER_TEXT_COLOR = StyleKey.of(StyleIds.Key.COMBO_HEADER_TEXT_COLOR, ColorView.class);
    public static final StyleKey<ColorView> COMBO_ARROW_COLOR = StyleKey.of(StyleIds.Key.COMBO_ARROW_COLOR, ColorView.class);
    public static final StyleKey<ColorView> COMBO_POPUP_BACKGROUND = StyleKey.of(StyleIds.Key.COMBO_POPUP_BACKGROUND, ColorView.class);
    public static final StyleKey<ColorView> COMBO_OPTION_BACKGROUND = StyleKey.of(StyleIds.Key.COMBO_OPTION_BACKGROUND, ColorView.class);
    public static final StyleKey<ColorView> COMBO_OPTION_TEXT_COLOR = StyleKey.of(StyleIds.Key.COMBO_OPTION_TEXT_COLOR, ColorView.class);

    /** Фон элемента виртуального списка под выделением и содержимым шаблона. */
    public static final StyleKey<ColorView> VIRTUAL_LIST_ROW_COLOR =
            StyleKey.of(StyleIds.Key.VIRTUAL_LIST_ROW_COLOR, ColorView.class);
    /** Заливка отдельной ячейки поверх фона строки и под текстом. */
    public static final StyleKey<ColorView> TABLE_CELL_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_CELL_COLOR, ColorView.class);

    /**
     * Row height of {@code TreeView}.
     */
    public static final StyleKey<Float> TREE_ROW_HEIGHT = StyleKey.of(StyleIds.Key.TREE_ROW_HEIGHT, Float.class);
    /**
     * Row highlight shape of {@code TreeView}.
     */
    public static final StyleKey<TreeRowStyle> TREE_ROW_STYLE = StyleKey.of(StyleIds.Key.TREE_ROW_STYLE, TreeRowStyle.class);
    /**
     * Branch disclosure marker shape of {@code TreeView}.
     */
    public static final StyleKey<TreeDisclosureStyle> TREE_DISCLOSURE_STYLE =
            StyleKey.of(StyleIds.Key.TREE_DISCLOSURE_STYLE, TreeDisclosureStyle.class);
    /**
     * Row highlight corner radius of {@code TreeView}.
     */
    public static final StyleKey<Float> TREE_ROW_RADIUS = StyleKey.of(StyleIds.Key.TREE_ROW_RADIUS, Float.class);
    /**
     * Horizontal inset of {@code TreeView} row highlights.
     */
    public static final StyleKey<Float> TREE_ROW_INSET_X = StyleKey.of(StyleIds.Key.TREE_ROW_INSET_X, Float.class);
    /**
     * Vertical inset of {@code TreeView} row highlights.
     */
    public static final StyleKey<Float> TREE_ROW_INSET_Y = StyleKey.of(StyleIds.Key.TREE_ROW_INSET_Y, Float.class);
    /**
     * Per-level indentation step for child rows in {@code TreeView}.
     */
    public static final StyleKey<Float> TREE_INDENT_WIDTH = StyleKey.of(StyleIds.Key.TREE_INDENT_WIDTH, Float.class);
    /**
     * Whether built-in folder icons are drawn filled.
     */
    public static final StyleKey<Boolean> TREE_FOLDER_FILL_ENABLED =
            StyleKey.of(StyleIds.Key.TREE_FOLDER_FILL_ENABLED, Boolean.class);
    /**
     * Background highlight color of a hovered tree row.
     */
    public static final StyleKey<ColorView> TREE_HOVER_COLOR = StyleKey.of(StyleIds.Key.TREE_HOVER_COLOR, ColorView.class);
    /**
     * Background color of the selected tree row.
     */
    public static final StyleKey<ColorView> TREE_SELECTED_COLOR = StyleKey.of(StyleIds.Key.TREE_SELECTED_COLOR, ColorView.class);
    /**
     * Text color of a normal tree row.
     */
    public static final StyleKey<ColorView> TREE_TEXT_COLOR = StyleKey.of(StyleIds.Key.TREE_TEXT_COLOR, ColorView.class);
    /**
     * Text color of the selected tree row.
     */
    public static final StyleKey<ColorView> TREE_SELECTED_TEXT_COLOR =
            StyleKey.of(StyleIds.Key.TREE_SELECTED_TEXT_COLOR, ColorView.class);
    /**
     * Text color of a disabled/non-selectable tree row.
     */
    public static final StyleKey<ColorView> TREE_DISABLED_TEXT_COLOR =
            StyleKey.of(StyleIds.Key.TREE_DISABLED_TEXT_COLOR, ColorView.class);
    /**
     * Color of branch disclosure markers.
     */
    public static final StyleKey<ColorView> TREE_DISCLOSURE_COLOR =
            StyleKey.of(StyleIds.Key.TREE_DISCLOSURE_COLOR, ColorView.class);
    /**
     * Color of built-in folder and file icons.
     */
    public static final StyleKey<ColorView> TREE_ICON_COLOR = StyleKey.of(StyleIds.Key.TREE_ICON_COLOR, ColorView.class);

    /**
     * Header background color of {@code VirtualTableView}.
     */
    public static final StyleKey<ColorView> TABLE_HEADER_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_HEADER_COLOR, ColorView.class);
    /**
     * Background color of a hovered or dragged column header.
     */
    public static final StyleKey<ColorView> TABLE_HEADER_HOVER_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_HEADER_HOVER_COLOR, ColorView.class);
    /**
     * Text color of column headers; falls back to {@link #TEXT_COLOR} when unset.
     */
    public static final StyleKey<ColorView> TABLE_HEADER_TEXT_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_HEADER_TEXT_COLOR, ColorView.class);
    /**
     * Background color of even table rows.
     */
    public static final StyleKey<ColorView> TABLE_ROW_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_ROW_COLOR, ColorView.class);
    /**
     * Background color of odd table rows (zebra striping); a transparent color disables striping.
     */
    public static final StyleKey<ColorView> TABLE_ALTERNATE_ROW_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_ALTERNATE_ROW_COLOR, ColorView.class);
    /**
     * Background highlight color of a hovered table row.
     */
    public static final StyleKey<ColorView> TABLE_HOVER_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_HOVER_COLOR, ColorView.class);
    /**
     * Background color of selected table rows.
     */
    public static final StyleKey<ColorView> TABLE_SELECTED_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_SELECTED_COLOR, ColorView.class);
    /**
     * Color of grid lines and column dividers.
     */
    public static final StyleKey<ColorView> TABLE_GRID_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_GRID_COLOR, ColorView.class);
    /**
     * Set of grid lines drawn between cells.
     */
    public static final StyleKey<TableGridLines> TABLE_GRID_LINES =
            StyleKey.of(StyleIds.Key.TABLE_GRID_LINES, TableGridLines.class);
    /**
     * Outline color of the active cell and column drop marker.
     */
    public static final StyleKey<ColorView> TABLE_ACTIVE_CELL_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_ACTIVE_CELL_COLOR, ColorView.class);
    /**
     * Horizontal text padding inside cells and headers in logical UI pixels.
     */
    public static final StyleKey<Float> TABLE_CELL_PADDING =
            StyleKey.of(StyleIds.Key.TABLE_CELL_PADDING, Float.class);
    /**
     * Shape of the sort direction indicator in column headers.
     */
    public static final StyleKey<TableSortIndicatorStyle> TABLE_SORT_INDICATOR_STYLE =
            StyleKey.of(StyleIds.Key.TABLE_SORT_INDICATOR_STYLE, TableSortIndicatorStyle.class);
    /**
     * Color of the sort direction indicator; falls back to header text color when unset.
     */
    public static final StyleKey<ColorView> TABLE_SORT_INDICATOR_COLOR =
            StyleKey.of(StyleIds.Key.TABLE_SORT_INDICATOR_COLOR, ColorView.class);

    /**
     * Series line color for {@code Sparkline} and line {@code Chart}.
     */
    public static final StyleKey<ColorView> PLOT_LINE_COLOR = StyleKey.of(StyleIds.Key.PLOT_LINE_COLOR, ColorView.class);

    /**
     * Series line width in logical pixels.
     */
    public static final StyleKey<Float> PLOT_LINE_WIDTH = StyleKey.of(StyleIds.Key.PLOT_LINE_WIDTH, Float.class);

    /**
     * Fill color of the area under the series line.
     */
    public static final StyleKey<ColorView> PLOT_FILL_COLOR = StyleKey.of(StyleIds.Key.PLOT_FILL_COLOR, ColorView.class);

    /**
     * Whether the area under the series line is filled.
     */
    public static final StyleKey<Boolean> PLOT_FILL_VISIBLE = StyleKey.of(StyleIds.Key.PLOT_FILL_VISIBLE, Boolean.class);

    /**
     * Data point marker color.
     */
    public static final StyleKey<ColorView> PLOT_POINT_COLOR = StyleKey.of(StyleIds.Key.PLOT_POINT_COLOR, ColorView.class);

    /**
     * Color of the hovered data point marker and guide line.
     */
    public static final StyleKey<ColorView> PLOT_POINT_HOVER_COLOR = StyleKey.of(StyleIds.Key.PLOT_POINT_HOVER_COLOR, ColorView.class);

    /**
     * Data point marker radius in logical pixels.
     */
    public static final StyleKey<Float> PLOT_POINT_RADIUS = StyleKey.of(StyleIds.Key.PLOT_POINT_RADIUS, Float.class);

    /**
     * Axis line and tick mark color for {@code Chart}.
     */
    public static final StyleKey<ColorView> PLOT_AXIS_COLOR = StyleKey.of(StyleIds.Key.PLOT_AXIS_COLOR, ColorView.class);

    /**
     * Horizontal grid line color for {@code Chart}.
     */
    public static final StyleKey<ColorView> PLOT_GRID_COLOR = StyleKey.of(StyleIds.Key.PLOT_GRID_COLOR, ColorView.class);

    /**
     * Whether {@code Chart} draws horizontal grid lines and value axis labels.
     */
    public static final StyleKey<Boolean> PLOT_GRID_VISIBLE = StyleKey.of(StyleIds.Key.PLOT_GRID_VISIBLE, Boolean.class);

    /**
     * Bar fill color for bar {@code Chart}.
     */
    public static final StyleKey<ColorView> PLOT_BAR_COLOR = StyleKey.of(StyleIds.Key.PLOT_BAR_COLOR, ColorView.class);

    /**
     * Fill color of a hovered bar.
     */
    public static final StyleKey<ColorView> PLOT_BAR_HOVER_COLOR = StyleKey.of(StyleIds.Key.PLOT_BAR_HOVER_COLOR, ColorView.class);

    /**
     * Gap between neighboring bars in logical pixels.
     */
    public static final StyleKey<Float> PLOT_BAR_GAP = StyleKey.of(StyleIds.Key.PLOT_BAR_GAP, Float.class);

    /**
     * Corner radius of the bar end facing away from the baseline.
     */
    public static final StyleKey<Float> PLOT_BAR_RADIUS = StyleKey.of(StyleIds.Key.PLOT_BAR_RADIUS, Float.class);

    /**
     * Background color of the hover tooltip.
     */
    public static final StyleKey<ColorView> PLOT_TOOLTIP_BACKGROUND_COLOR = StyleKey.of(StyleIds.Key.PLOT_TOOLTIP_BACKGROUND_COLOR, ColorView.class);

    /**
     * Border color of the hover tooltip.
     */
    public static final StyleKey<ColorView> PLOT_TOOLTIP_BORDER_COLOR = StyleKey.of(StyleIds.Key.PLOT_TOOLTIP_BORDER_COLOR, ColorView.class);

    /**
     * Text color of the hover tooltip.
     */
    public static final StyleKey<ColorView> PLOT_TOOLTIP_TEXT_COLOR = StyleKey.of(StyleIds.Key.PLOT_TOOLTIP_TEXT_COLOR, ColorView.class);

    /** Сетка, порты и рамка выделения редактора нод. */
    public static final StyleKey<ColorView> GRAPH_GRID_BACKGROUND = StyleKey.of(StyleIds.Key.GRAPH_GRID_BACKGROUND, ColorView.class);
    public static final StyleKey<ColorView> GRAPH_GRID_COLOR = StyleKey.of(StyleIds.Key.GRAPH_GRID_COLOR, ColorView.class);
    public static final StyleKey<ColorView> GRAPH_GRID_MAJOR_COLOR = StyleKey.of(StyleIds.Key.GRAPH_GRID_MAJOR_COLOR, ColorView.class);
    public static final StyleKey<ColorView> GRAPH_NODE_SHADOW = StyleKey.of(StyleIds.Key.GRAPH_NODE_SHADOW, ColorView.class);
    public static final StyleKey<ColorView> GRAPH_PORT_COLOR = StyleKey.of(StyleIds.Key.GRAPH_PORT_COLOR, ColorView.class);
    public static final StyleKey<ColorView> GRAPH_SELECTION_FILL = StyleKey.of(StyleIds.Key.GRAPH_SELECTION_FILL, ColorView.class);
    public static final StyleKey<ColorView> GRAPH_SELECTION_BORDER = StyleKey.of(StyleIds.Key.GRAPH_SELECTION_BORDER, ColorView.class);

    /**
     * Node fill color of {@code GraphView}.
     */
    public static final StyleKey<ColorView> GRAPH_NODE_COLOR = StyleKey.of(StyleIds.Key.GRAPH_NODE_COLOR, ColorView.class);

    /**
     * Fill color of a hovered node.
     */
    public static final StyleKey<ColorView> GRAPH_NODE_HOVER_COLOR = StyleKey.of(StyleIds.Key.GRAPH_NODE_HOVER_COLOR, ColorView.class);

    /**
     * Node outline color.
     */
    public static final StyleKey<ColorView> GRAPH_NODE_BORDER_COLOR = StyleKey.of(StyleIds.Key.GRAPH_NODE_BORDER_COLOR, ColorView.class);

    /**
     * Node radius in logical pixels.
     */
    public static final StyleKey<Float> GRAPH_NODE_RADIUS = StyleKey.of(StyleIds.Key.GRAPH_NODE_RADIUS, Float.class);

    /**
     * Edge line and arrowhead color.
     */
    public static final StyleKey<ColorView> GRAPH_EDGE_COLOR = StyleKey.of(StyleIds.Key.GRAPH_EDGE_COLOR, ColorView.class);

    /**
     * Color of edges attached to a hovered node.
     */
    public static final StyleKey<ColorView> GRAPH_EDGE_HOVER_COLOR = StyleKey.of(StyleIds.Key.GRAPH_EDGE_HOVER_COLOR, ColorView.class);

    /**
     * Edge line thickness in logical pixels.
     */
    public static final StyleKey<Float> GRAPH_EDGE_WIDTH = StyleKey.of(StyleIds.Key.GRAPH_EDGE_WIDTH, Float.class);

    /**
     * Arrowhead length for directed edges in logical pixels.
     */
    public static final StyleKey<Float> GRAPH_ARROW_SIZE = StyleKey.of(StyleIds.Key.GRAPH_ARROW_SIZE, Float.class);

    /**
     * Duration of automatic style property transitions in seconds. Zero disables transitions.
     */
    public static final StyleKey<Float> TRANSITION_DURATION = StyleKey.of(StyleIds.Key.TRANSITION_DURATION, Float.class);

    /**
     * Default easing curve for automatic style property transitions.
     */
    public static final StyleKey<AnimationEasing> TRANSITION_EASING =
            StyleKey.of(StyleIds.Key.TRANSITION_EASING, AnimationEasing.class);

    /** Цвета частей редактора и его списка автодополнения. */
    public static final StyleKey<ColorView> CODE_GUTTER_COLOR = StyleKey.of(StyleIds.Key.CODE_GUTTER_COLOR, ColorView.class);
    public static final StyleKey<ColorView> CODE_LINE_NUMBER_COLOR = StyleKey.of(StyleIds.Key.CODE_LINE_NUMBER_COLOR, ColorView.class);
    public static final StyleKey<ColorView> CODE_SELECTION_COLOR = StyleKey.of(StyleIds.Key.CODE_SELECTION_COLOR, ColorView.class);
    public static final StyleKey<ColorView> CODE_COMPLETION_BACKGROUND = StyleKey.of(StyleIds.Key.CODE_COMPLETION_BACKGROUND, ColorView.class);
    public static final StyleKey<ColorView> CODE_COMPLETION_SELECTION = StyleKey.of(StyleIds.Key.CODE_COMPLETION_SELECTION, ColorView.class);
    public static final StyleKey<ColorView> CODE_COMPLETION_TEXT = StyleKey.of(StyleIds.Key.CODE_COMPLETION_TEXT, ColorView.class);
    public static final StyleKey<ColorView> CODE_COMPLETION_DETAIL = StyleKey.of(StyleIds.Key.CODE_COMPLETION_DETAIL, ColorView.class);
    public static final StyleKey<ColorView> CODE_COMPLETION_MATCH = StyleKey.of(StyleIds.Key.CODE_COMPLETION_MATCH, ColorView.class);

    /*
     * Цвета подсветки CodeEditor по видам токенов (TokenKind). Значение по умолчанию берётся из CodeTheme.DARK.
     */
    public static final StyleKey<ColorView> CODE_TOKEN_KEYWORD = StyleKey.of(StyleIds.Key.CODE_TOKEN_KEYWORD, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_STRING = StyleKey.of(StyleIds.Key.CODE_TOKEN_STRING, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_NUMBER = StyleKey.of(StyleIds.Key.CODE_TOKEN_NUMBER, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_COMMENT = StyleKey.of(StyleIds.Key.CODE_TOKEN_COMMENT, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_CONSTANT = StyleKey.of(StyleIds.Key.CODE_TOKEN_CONSTANT, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_OPERATOR = StyleKey.of(StyleIds.Key.CODE_TOKEN_OPERATOR, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_PUNCTUATION = StyleKey.of(StyleIds.Key.CODE_TOKEN_PUNCTUATION, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_TAG = StyleKey.of(StyleIds.Key.CODE_TOKEN_TAG, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_ATTRIBUTE = StyleKey.of(StyleIds.Key.CODE_TOKEN_ATTRIBUTE, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_PROPERTY = StyleKey.of(StyleIds.Key.CODE_TOKEN_PROPERTY, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_ENTITY = StyleKey.of(StyleIds.Key.CODE_TOKEN_ENTITY, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_TYPE = StyleKey.of(StyleIds.Key.CODE_TOKEN_TYPE, ColorView.class);
    public static final StyleKey<ColorView> CODE_TOKEN_FUNCTION = StyleKey.of(StyleIds.Key.CODE_TOKEN_FUNCTION, ColorView.class);

    private static final java.util.Map<String, StyleKey<ColorView>> CODE_TOKEN_KEYS = java.util.Map.ofEntries(
            java.util.Map.entry("keyword", CODE_TOKEN_KEYWORD),
            java.util.Map.entry("string", CODE_TOKEN_STRING),
            java.util.Map.entry("number", CODE_TOKEN_NUMBER),
            java.util.Map.entry("comment", CODE_TOKEN_COMMENT),
            java.util.Map.entry("constant", CODE_TOKEN_CONSTANT),
            java.util.Map.entry("operator", CODE_TOKEN_OPERATOR),
            java.util.Map.entry("punctuation", CODE_TOKEN_PUNCTUATION),
            java.util.Map.entry("tag", CODE_TOKEN_TAG),
            java.util.Map.entry("attribute", CODE_TOKEN_ATTRIBUTE),
            java.util.Map.entry("property", CODE_TOKEN_PROPERTY),
            java.util.Map.entry("entity", CODE_TOKEN_ENTITY),
            java.util.Map.entry("type", CODE_TOKEN_TYPE),
            java.util.Map.entry("function", CODE_TOKEN_FUNCTION));

    private static final java.util.Set<StyleKey<?>> LAYOUT_KEYS = java.util.Set.of(
            TEXT_FONT, TEXT_SIZE, TEXT_TRACKING, TEXT_TRANSFORM, RADIO_OUTER_SIZE, RADIO_TEXT_GAP,
            TREE_ROW_HEIGHT, TREE_INDENT_WIDTH, TREE_ROW_STYLE, VIRTUAL_LIST_VIEW_MODE,
            VIRTUAL_LIST_ITEM_HEIGHT, VIRTUAL_LIST_GRID_CELL_WIDTH, VIRTUAL_LIST_GRID_CELL_HEIGHT,
            VIRTUAL_LIST_GRID_COLUMNS, VIRTUAL_LIST_ROW_GAP, VIRTUAL_LIST_COLUMN_GAP,
            VIRTUAL_LIST_PADDING, VIRTUAL_LIST_OVERSCAN, VIRTUAL_LIST_OFFSCREEN_CACHE_SIZE);

    /**
     * Возвращает true, если изменение встроенного свойства требует пересчёта раскладки.
     */
    public static boolean affectsLayout(StyleKey<?> key) {
        return LAYOUT_KEYS.contains(key);
    }

    private StyleKeys() {
    }

    /**
     * @param kind стандартный вид токена ({@code dev.sixik.unigui.widgets.interaction.TokenKind})
     * @return ключ цвета этого вида или {@code null}, если вид не стандартный
     */
    public static StyleKey<ColorView> codeTokenColor(String kind) {
        return kind == null ? null : CODE_TOKEN_KEYS.get(kind);
    }
}
