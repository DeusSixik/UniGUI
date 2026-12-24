package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.animation.AnimationEasing;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.text.TextTransform;
import dev.sixik.unigui.api.widget.visual.BackgroundKind;

import java.util.*;

/**
 * Registry of style properties that can be parsed, serialized, and edited as data.
 *
 * <p>{@link StyleKey} itself only knows the property id and Java type. The registry adds metadata:
 * display name, category, default value, and {@link StyleValueCodec}. The XML loader and editor
 * inspector use this registry instead of hard-coding property lists in the UI.</p>
 */
public final class StyleKeyRegistry {
    private final Map<String, StylePropertyDescriptor<?>> descriptors = new LinkedHashMap<>();
    private final Map<String, Map<String, StylePart>> parts = new LinkedHashMap<>();

    /** Регистрирует части внешнего типа в том же реестре, что и кодеки его свойств. */
    public StyleKeyRegistry registerParts(Collection<StylePart> definitions) {
        for (StylePart part : definitions) {
            var byName = parts.computeIfAbsent(part.target(), ignored -> new LinkedHashMap<>());
            for (StylePart.Property property : part.properties()) {
                if (descriptor(property.key()).isEmpty()) {
                    throw new IllegalArgumentException("Missing codec for " + property.key().id());
                }
                for (var other : byName.values()) {
                    if (other.properties().stream().anyMatch(p -> p.key().equals(property.key()))) {
                        throw new IllegalArgumentException("Key " + property.key().id() + " already belongs to "
                                + other.target() + "." + other.name());
                    }
                }
            }
            if (byName.putIfAbsent(part.name(), part) != null) {
                throw new IllegalArgumentException("Duplicate part " + part.target() + "." + part.name());
            }
        }
        return this;
    }

    /** Возвращает доступные части целевого типа в порядке регистрации. */
    public Collection<StylePart> parts(String target) {
        return Collections.unmodifiableCollection(parts.getOrDefault(target, Map.of()).values());
    }

    /**
     * Creates an empty registry.
     *
     * @return new registry with no registered properties
     */
    public static StyleKeyRegistry empty() {
        return new StyleKeyRegistry();
    }

    /**
     * Creates a registry populated with standard UniGUI style properties.
     *
     * @return registry containing built-in colors, borders, radii, texture fit, and control properties
     */
    public static StyleKeyRegistry builtIns() {
        StyleValueCodec<ColorView> color = StyleValueCodec.color();
        StyleValueCodec<Float> number = StyleValueCodec.floatingPoint();
        StyleValueCodec<Integer> integer = StyleValueCodec.of(value -> {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("Expected integer value.");
            }
            return Integer.parseInt(value.trim());
        }, String::valueOf);
        StyleValueCodec<ImageFit> imageFit = StyleValueCodec.enumCodec(ImageFit.class);
        StyleValueCodec<Boolean> bool = StyleValueCodec.of(StyleKeyRegistry::parseBoolean, Object::toString);
        StyleValueCodec<RectView> source = StyleValueCodec.of(
                value -> dev.sixik.unigui.xaml.schema.Converters.RECT.convert(value, dev.sixik.unigui.xaml.schema.LoadContext.DEFAULT),
                value -> value.x() + " " + value.y() + " " + value.width() + " " + value.height());
        StyleValueCodec<ShaderDrawOptions> options = StyleValueCodec.of(ShaderStyleCodec::options,
                value -> value.builtinUniforms() + " " + value.blend() + " " + value.squareVertexOffset());
        StyleValueCodec<SliceBorders> sliceBorders = StyleValueCodec.of(
                value -> dev.sixik.unigui.xaml.schema.Converters.SLICE_BORDERS.convert(value, dev.sixik.unigui.xaml.schema.LoadContext.DEFAULT),
                value -> value.left() + " " + value.top() + " " + value.right() + " " + value.bottom());
        StyleValueCodec<TextureHandle> texture = StyleValueCodec.of(value -> {
            String[] parts = value.trim().split("\\s+");
            if (parts.length != 1 && parts.length != 3) {
                throw new IllegalArgumentException("Expected texture id and optional width/height.");
            }
            int width = parts.length == 3 ? Integer.parseInt(parts[1]) : 16;
            int height = parts.length == 3 ? Integer.parseInt(parts[2]) : 16;
            return new SimpleTextureHandle(parts[0], width, height);
        }, value -> value.id() + " " + value.width() + " " + value.height());
        StyleValueCodec<TextureGroup> textureGroup = StyleValueCodec.of(
                StyleKeyRegistry::parseTextureGroup,
                StyleKeyRegistry::formatTextureGroup);
        StyleValueCodec<AnimationEasing> easing = StyleValueCodec.enumCodec(AnimationEasing.class);
        StyleValueCodec<BackgroundKind> backgroundKind = StyleValueCodec.enumCodec(BackgroundKind.class);
        StyleValueCodec<VirtualListViewMode> virtualListViewMode = StyleValueCodec.enumCodec(VirtualListViewMode.class);
        StyleValueCodec<EdgeInsets> edgeInsets = StyleValueCodec.of(
                value -> dev.sixik.unigui.xaml.schema.Converters.INSETS.convert(value, dev.sixik.unigui.xaml.schema.LoadContext.DEFAULT),
                value -> value.top() + " " + value.right() + " " + value.bottom() + " " + value.left());
        StyleValueCodec<TreeRowStyle> treeRowStyle = StyleValueCodec.enumCodec(TreeRowStyle.class);
        StyleValueCodec<TreeDisclosureStyle> treeDisclosureStyle = StyleValueCodec.enumCodec(TreeDisclosureStyle.class);
        StyleValueCodec<ShaderHandle> shader = StyleValueCodec.of(
                value -> value == null || value.isBlank() ? null : ShaderHandle.resource(value.trim()),
                value -> value == null ? "" : value.id());
        return empty()
                .register(new StylePropertyDescriptor<>(StyleKeys.BACKGROUND_GRADIENT, "Gradient", "Effects", null,
                        StyleValueCodec.of(SurfaceEffects.Gradient::parse, SurfaceEffects.Gradient::format),
                        "horizontal|vertical #start #end, or none."))
                .register(new StylePropertyDescriptor<>(StyleKeys.SHADOW, "Shadow", "Effects", null,
                        StyleValueCodec.of(SurfaceEffects.Shadow::parse, SurfaceEffects.Shadow::format),
                        "X Y radius #color, or none."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GLOW, "Glow", "Effects", null,
                        StyleValueCodec.of(SurfaceEffects.Glow::parse, SurfaceEffects.Glow::format),
                        "Radius #color [pulse period in seconds], or none."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BACKGROUND_KIND, "Background kind", "Background", null, backgroundKind, "Background source: none, color, texture or shader."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BACKGROUND_COLOR, "Background color", "Background", null, color, "Main fill color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BACKGROUND_VISIBLE, "Background visible", "Background", false, bool, "Whether the surface background is rendered."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BACKGROUND_SHADER, "Background shader", "Background", null, shader, "Shader resource id used when background kind is shader."))
                .register(new StylePropertyDescriptor<>(StyleKeys.SHADER_INPUTS, "Shader inputs", "Background", null,
                        new ShaderStyleCodec(texture), "Comma-separated name, type and value bindings, e.g. Speed number 2, Noise texture demo:noise 16 16. Use none to clear."))
                .register(new StylePropertyDescriptor<>(StyleKeys.SHADER_OPTIONS, "Shader options", "Background", null,
                        options, "Built-in uniforms, blending and square vertex offset, e.g. true true -0.25."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BACKGROUND_TEXTURE_SOURCE, "Texture source", "Background", null,
                        source, "Normalized source rectangle in u v width height order."))
                .register(new StylePropertyDescriptor<>(StyleKeys.OVERLAY_TEXTURES, "Overlay textures", "Background", null,
                        textureGroup, "Texture group painted above the base. Separate layers with |. Use none to hide inherited layers."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BACKGROUND_TEXTURE, "Background texture", "Background", null, texture, "Texture id, optionally followed by source width and height."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BACKGROUND_TEXTURE_GROUP, "Background texture group", "Background", null, textureGroup, "Separate layers with |. Each layer uses id,width,height,fit,u,v,uw,vh,left,top,right,bottom,tint,slice-left,slice-top,slice-right,slice-bottom and optional visibility."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BACKGROUND_TEXTURE_TINT, "Texture tint", "Background", null, color, "Tint applied over the background texture."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BACKGROUND_TEXTURE_FIT, "Texture fit", "Background", ImageFit.STRETCH, imageFit, "Texture placement mode."))
                .register(new StylePropertyDescriptor<>(StyleKeys.SLICE_BORDERS, "Slice borders", "Background", SliceBorders.ZERO, sliceBorders, "Nine-slice borders in texture pixels: left top right bottom."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BORDER_COLOR, "Border color", "Border", null, color, "Stroke color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BORDER_VISIBLE, "Border visible", "Border", false, bool, "Whether the surface border is rendered."))
                .register(new StylePropertyDescriptor<>(StyleKeys.BORDER_WIDTH, "Border width", "Border", 0.0f, number, "Stroke width in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.RADIUS, "Radius", "Border", 0.0f, number, "Corner radius in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.SHAPE_STROKE, "Shape stroke", "Shape", null, bool, "Whether a Shape uses its border as a stroke."))
                .register(new StylePropertyDescriptor<>(StyleKeys.SHAPE_COLOR, "Shape color", "Shape", null, color, "Shape fill color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.SHAPE_TYPE, "Shape type", "Shape", null, StyleValueCodec.string(), "Shape primitive: rect, rounded-rect, circle or line."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PATH_COLOR, "Path color", "Path", null, color, "Vector path fill or stroke color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PATH_STROKE, "Path stroke", "Path", null, bool, "Whether a vector path is rendered as a stroke."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PATH_STROKE_WIDTH, "Path stroke width", "Path", null, number, "Vector path stroke width in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_VIEW_MODE, "View mode", "VirtualListView", VirtualListViewMode.LIST, virtualListViewMode, "Whether virtual items are arranged as a list or grid."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_ITEM_HEIGHT, "Item height", "VirtualListView", 18.0f, number, "Height of one item in list mode."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_GRID_CELL_WIDTH, "Grid cell width", "VirtualListView", 96.0f, number, "Preferred grid cell width used by responsive auto-fit."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_GRID_CELL_HEIGHT, "Grid cell height", "VirtualListView", 96.0f, number, "Fixed grid cell height."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_GRID_COLUMNS, "Grid columns", "VirtualListView", 0, integer, "Fixed grid column count; zero enables responsive auto-fit."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_ROW_GAP, "Row gap", "VirtualListView", 0.0f, number, "Vertical gap between virtual rows."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_COLUMN_GAP, "Column gap", "VirtualListView", 0.0f, number, "Horizontal gap between grid cells."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_PADDING, "Padding", "VirtualListView", EdgeInsets.ZERO, edgeInsets, "Viewport padding in CSS order: top right bottom left."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_OVERSCAN, "Overscan", "VirtualListView", 1, integer, "Extra virtual rows realized before and after the viewport."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_OFFSCREEN_CACHE_SIZE, "Offscreen cache size", "VirtualListView", 0, integer, "Maximum number of offscreen item widgets retained by index."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_SCROLL_STEP, "Scroll step", "VirtualListView", 16.0f, number, "UI pixels scrolled per wheel delta unit."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_CONSUME_WHEEL_AT_BOUNDS, "Consume wheel at bounds", "VirtualListView", true, bool, "Whether the view retains wheel ownership at scroll bounds."))
                .register(new StylePropertyDescriptor<>(StyleKeys.COMBO_HEADER_BACKGROUND, "Header background", "ComboBox", null, color, "Header background of the combo box."))
                .register(new StylePropertyDescriptor<>(StyleKeys.COMBO_HEADER_TEXT_COLOR, "Header text", "ComboBox", null, color, "Header text of the combo box."))
                .register(new StylePropertyDescriptor<>(StyleKeys.COMBO_ARROW_COLOR, "Arrow color", "ComboBox", null, color, "Arrow color of the combo box."))
                .register(new StylePropertyDescriptor<>(StyleKeys.COMBO_POPUP_BACKGROUND, "Popup background", "ComboBox", null, color, "Popup background of the combo box."))
                .register(new StylePropertyDescriptor<>(StyleKeys.COMBO_OPTION_BACKGROUND, "Option background", "ComboBox", null, color, "Option background of the combo box."))
                .register(new StylePropertyDescriptor<>(StyleKeys.COMBO_OPTION_TEXT_COLOR, "Option text", "ComboBox", null, color, "Option text of the combo box."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_ROW_HEIGHT, "Tree row height", "TreeView", 18.0f, number, "Height of each visible tree row in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_ROW_STYLE, "Tree row style", "TreeView", TreeRowStyle.PILL, treeRowStyle, "Whether row highlight is inset or full-width."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_DISCLOSURE_STYLE, "Tree disclosure style", "TreeView", TreeDisclosureStyle.CHEVRON, treeDisclosureStyle, "Shape of the branch expansion marker."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_ROW_RADIUS, "Tree row radius", "TreeView", 4.0f, number, "Corner radius of inset row highlights."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_ROW_INSET_X, "Tree row horizontal inset", "TreeView", 4.0f, number, "Horizontal inset of row highlights."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_ROW_INSET_Y, "Tree row vertical inset", "TreeView", 1.0f, number, "Vertical inset of row highlights."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_INDENT_WIDTH, "Tree indent width", "TreeView", 18.0f, number, "Indent added for each tree depth."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_FOLDER_FILL_ENABLED, "Tree filled folder icons", "TreeView", false, bool, "Whether built-in folder icons are filled."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_HOVER_COLOR, "Tree hover color", "TreeView", null, color, "Background color of a hovered tree row."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_SELECTED_COLOR, "Tree selected color", "TreeView", null, color, "Background color of the selected tree row."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_TEXT_COLOR, "Tree text color", "TreeView", null, color, "Text color of an ordinary tree row."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_SELECTED_TEXT_COLOR, "Tree selected text color", "TreeView", null, color, "Text color of the selected tree row."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_DISABLED_TEXT_COLOR, "Tree disabled text color", "TreeView", null, color, "Text color of a non-selectable tree row."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_DISCLOSURE_COLOR, "Tree disclosure color", "TreeView", null, color, "Color of branch expansion markers."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TREE_ICON_COLOR, "Tree icon color", "TreeView", null, color, "Color of built-in folder and file icons."))
                .register(new StylePropertyDescriptor<>(StyleKeys.VIRTUAL_LIST_ROW_COLOR, "List row background", "VirtualListView", null, color, "Background behind each realized item and its selection."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_CELL_COLOR, "Table cell background", "VirtualTableView", null, color, "Fill drawn between the row background and cell text."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_HEADER_COLOR, "Table header color", "VirtualTableView", null, color, "Background color of the table header."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_HEADER_HOVER_COLOR, "Table header hover color", "VirtualTableView", null, color, "Background color of a hovered or dragged column header."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_HEADER_TEXT_COLOR, "Table header text color", "VirtualTableView", null, color, "Text color of column headers; falls back to the text color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_ROW_COLOR, "Table row color", "VirtualTableView", null, color, "Background color of even table rows."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_ALTERNATE_ROW_COLOR, "Table alternate row color", "VirtualTableView", null, color, "Background color of odd table rows; transparent disables zebra striping."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_HOVER_COLOR, "Table hover color", "VirtualTableView", null, color, "Background color of the row under the pointer."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_SELECTED_COLOR, "Table selected color", "VirtualTableView", null, color, "Background color of selected rows."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_GRID_COLOR, "Table grid color", "VirtualTableView", null, color, "Color of grid lines and column dividers."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_GRID_LINES, "Table grid lines", "VirtualTableView", TableGridLines.BOTH, StyleValueCodec.enumCodec(TableGridLines.class), "Which grid lines are drawn between cells."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_ACTIVE_CELL_COLOR, "Table active cell color", "VirtualTableView", null, color, "Outline color of the active cell and column drop marker."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_CELL_PADDING, "Table cell padding", "VirtualTableView", 3.0f, number, "Horizontal text padding inside cells and headers."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_SORT_INDICATOR_STYLE, "Table sort indicator style", "VirtualTableView", TableSortIndicatorStyle.CHEVRON, StyleValueCodec.enumCodec(TableSortIndicatorStyle.class), "Shape of the sort direction indicator."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TABLE_SORT_INDICATOR_COLOR, "Table sort indicator color", "VirtualTableView", null, color, "Color of the sort direction indicator; falls back to the header text color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TEXT_COLOR, "Text color", "Text", null, color, "Primary text color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TEXT_FONT, "Font", "Text", null,
                        StyleValueCodec.of(value -> {
                            if (value.isBlank()) throw new IllegalArgumentException("Enter a font id.");
                            return value.trim();
                        }, value -> value), "Font from the pack or the application registry."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TEXT_SIZE, "Text size", "Text", null, number, "The text size in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TEXT_TRACKING, "Character spacing", "Text", null, number, "Spacing in em. For example, 0.1 adds 2 pixels at size 20."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TEXT_TRANSFORM, "Text conversion", "Text", null,
                        StyleValueCodec.enumCodec(TextTransform.class), "Text transformation before measurement and rendering."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CHECKBOX_BACKGROUND_COLOR,
                        "The color of the flag indicator", "Controls", null, color,
                        "The fill color of the square Checkbox indicator for the state."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CHECKBOX_MARK_COLOR,
                        "Checkbox mark color", "Controls", null, color,
                        "Color of the Checkbox mark (dot, check or cross); falls back to the accent color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CHECKBOX_MARK_SHAPE,
                        "Checkbox mark shape", "Controls", CheckboxMarkShape.DOT,
                        StyleValueCodec.enumCodec(CheckboxMarkShape.class),
                        "Shape of the Checkbox mark: dot, square, check or cross."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLACEHOLDER_COLOR, "Placeholder color", "Text", null, color, "Placeholder text color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CARET_COLOR, "Caret color", "Text", null, color, "Text editor caret color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.FOCUS_RING_COLOR, "Focus ring color", "Focus", null, color, "Outer focus ring color for text inputs."))
                .register(new StylePropertyDescriptor<>(StyleKeys.COLOR_PICKER_SELECTION_COLOR,
                        "Selection", "Color picker", null, color, "Selected color indicator."))
                .register(new StylePropertyDescriptor<>(StyleKeys.COLOR_PICKER_PLANE_BORDER_COLOR,
                        "Plane border", "Color picker", null, color, "Color plane border."))
                .register(new StylePropertyDescriptor<>(StyleKeys.COLOR_PICKER_SWATCH_BORDER_COLOR,
                        "Swatch border", "Color picker", null, color, "Color swatch border."))
                .register(new StylePropertyDescriptor<>(StyleKeys.ACCENT_COLOR, "Accent color", "Accent", null, color, "Accent color for active controls."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TRACK_COLOR, "Track color", "Controls", null, color, "Track color for slider/progress controls."))
                .register(new StylePropertyDescriptor<>(StyleKeys.THUMB_COLOR, "Thumb color", "Controls", null, color, "Thumb color for slider/scroll controls."))
                .register(new StylePropertyDescriptor<>(StyleKeys.THUMB_RADIUS, "Slider radius", "Controls", null, number,
                        "The radius of the slider’s rounding; half of its size forms a circle."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TRACK_THICKNESS, "Track thickness", "Controls", null, number,
                        "Track thickness in logical pixels; zero uses the widget's automatic size."))
                .register(new StylePropertyDescriptor<>(StyleKeys.THUMB_THICKNESS, "Thumb thickness", "Controls", null, number,
                        "Slider thumb width or ScrollBar thumb thickness in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.HOLD_COLOR, "Hold color", "Controls", null, color,
                        "HoldButton progress fill color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.RADIO_OUTER_SIZE, "RadioButton outer size", "Controls", null, number,
                        "RadioButton indicator outer size in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.RADIO_INNER_SIZE, "RadioButton inner size", "Controls", null, number,
                        "RadioButton selected mark size in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.RADIO_TEXT_GAP, "RadioButton text gap", "Controls", null, number,
                        "Gap between the RadioButton indicator and its label in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_LINE_COLOR, "Plot line color", "Plot", null, color,
                        "Series line color of Sparkline and line Chart."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_LINE_WIDTH, "Plot line width", "Plot", null, number,
                        "Series line thickness in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_FILL_COLOR, "Plot fill color", "Plot", null, color,
                        "Fill color of the area under the series line."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_FILL_VISIBLE, "Plot fill visible", "Plot", true, bool,
                        "Whether the area under the series line is filled."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_POINT_COLOR, "Plot point color", "Plot", null, color,
                        "Data point marker color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_POINT_HOVER_COLOR, "Plot point hover color", "Plot", null, color,
                        "Color of the hovered data point marker and the hover guide."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_POINT_RADIUS, "Plot point radius", "Plot", null, number,
                        "Data point marker radius in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_AXIS_COLOR, "Plot axis color", "Plot", null, color,
                        "Axis line and tick mark color of Chart."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_GRID_COLOR, "Plot grid color", "Plot", null, color,
                        "Color of the horizontal grid lines of Chart."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_GRID_VISIBLE, "Plot grid visible", "Plot", true, bool,
                        "Whether Chart draws the horizontal grid and the value axis labels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_BAR_COLOR, "Plot bar color", "Plot", null, color,
                        "Bar fill color of bar Chart."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_BAR_HOVER_COLOR, "Plot bar hover color", "Plot", null, color,
                        "Fill color of the hovered bar."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_BAR_GAP, "Plot bar gap", "Plot", null, number,
                        "Gap between neighbouring bars in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_BAR_RADIUS, "Plot bar radius", "Plot", null, number,
                        "Corner radius of the bar end that faces away from the baseline."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_TOOLTIP_BACKGROUND_COLOR, "Plot tooltip background", "Plot", null, color,
                        "Background color of the hover tooltip."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_TOOLTIP_BORDER_COLOR, "Plot tooltip border", "Plot", null, color,
                        "Border color of the hover tooltip."))
                .register(new StylePropertyDescriptor<>(StyleKeys.PLOT_TOOLTIP_TEXT_COLOR, "Plot tooltip text", "Plot", null, color,
                        "Text color of the hover tooltip."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_GRID_BACKGROUND, "Canvas background", "NodeGraph", null, color, "Canvas background in the node graph."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_GRID_COLOR, "Minor grid lines", "NodeGraph", null, color, "Minor grid lines in the node graph."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_GRID_MAJOR_COLOR, "Major grid lines", "NodeGraph", null, color, "Major grid lines in the node graph."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_NODE_SHADOW, "Node shadow", "NodeGraph", null, color, "Node shadow in the node graph."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_PORT_COLOR, "Port marker", "NodeGraph", null, color, "Port marker in the node graph."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_SELECTION_FILL, "Selection rectangle fill", "NodeGraph", null, color, "Selection rectangle fill in the node graph."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_SELECTION_BORDER, "Selection rectangle border", "NodeGraph", null, color, "Selection rectangle border in the node graph."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_NODE_COLOR, "Graph node color", "GraphView", null, color,
                        "Node fill color of GraphView."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_NODE_HOVER_COLOR, "Graph node hover color", "GraphView", null, color,
                        "Fill color of the hovered node."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_NODE_BORDER_COLOR, "Graph node border color", "GraphView", null, color,
                        "Node outline color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_NODE_RADIUS, "Graph node radius", "GraphView", null, number,
                        "Node radius in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_EDGE_COLOR, "Graph edge color", "GraphView", null, color,
                        "Edge line and arrowhead color."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_EDGE_HOVER_COLOR, "Graph edge hover color", "GraphView", null, color,
                        "Color of the edges attached to the hovered node."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_EDGE_WIDTH, "Graph edge width", "GraphView", null, number,
                        "Edge line thickness in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.GRAPH_ARROW_SIZE, "Graph arrow size", "GraphView", null, number,
                        "Arrowhead length of directed edges in logical pixels."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TRANSITION_DURATION, "Transition duration", "Animation", 0.0f, number, "Automatic style transition duration in seconds."))
                .register(new StylePropertyDescriptor<>(StyleKeys.TRANSITION_EASING, "Transition easing", "Animation", AnimationEasing.EASE_OUT, easing, "Automatic style transition easing curve."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_GUTTER_COLOR, "Gutter background", "Code", null, color, "Gutter background in the code editor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_LINE_NUMBER_COLOR, "Line numbers", "Code", null, color, "Line numbers in the code editor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_SELECTION_COLOR, "Selection background", "Code", null, color, "Selection background in the code editor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_COMPLETION_BACKGROUND, "Completion panel background", "Code", null, color, "Completion panel background in the code editor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_COMPLETION_SELECTION, "Highlighted suggestion", "Code", null, color, "Highlighted suggestion in the code editor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_COMPLETION_TEXT, "Suggestion label", "Code", null, color, "Suggestion label in the code editor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_COMPLETION_DETAIL, "Suggestion details", "Code", null, color, "Suggestion details in the code editor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_COMPLETION_MATCH, "Matching characters", "Code", null, color, "Matching characters in the code editor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_KEYWORD, "Code keyword color", "Code", null, color, "Syntax highlight color of keyword tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_STRING, "Code string color", "Code", null, color, "Syntax highlight color of string tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_NUMBER, "Code number color", "Code", null, color, "Syntax highlight color of number tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_COMMENT, "Code comment color", "Code", null, color, "Syntax highlight color of comment tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_CONSTANT, "Code constant color", "Code", null, color, "Syntax highlight color of constant tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_OPERATOR, "Code operator color", "Code", null, color, "Syntax highlight color of operator tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_PUNCTUATION, "Code punctuation color", "Code", null, color, "Syntax highlight color of punctuation tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_TAG, "Code tag color", "Code", null, color, "Syntax highlight color of tag tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_ATTRIBUTE, "Code attribute color", "Code", null, color, "Syntax highlight color of attribute tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_PROPERTY, "Code property color", "Code", null, color, "Syntax highlight color of property tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_ENTITY, "Code entity color", "Code", null, color, "Syntax highlight color of entity tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_TYPE, "Code type color", "Code", null, color, "Syntax highlight color of type tokens in CodeEditor."))
                .register(new StylePropertyDescriptor<>(StyleKeys.CODE_TOKEN_FUNCTION, "Code function color", "Code", null, color, "Syntax highlight color of function tokens in CodeEditor."))
                .registerParts(StylePart.SLIDER)
                .registerParts(StylePart.SCROLL_BAR)
                .registerParts(StylePart.PROGRESS_BAR)
                .registerParts(StylePart.BUTTON)
                .registerParts(StylePart.TOGGLE_BUTTON)
                .registerParts(StylePart.CHECKBOX)
                .registerParts(StylePart.COMBO_BOX)
                .registerParts(StylePart.TREE_VIEW)
                .registerParts(StylePart.VIRTUAL_LIST)
                .registerParts(StylePart.VIRTUAL_TABLE)
                .registerParts(StylePart.CODE_EDITOR)
                .registerParts(StylePart.XML_CODE_EDITOR)
                .registerParts(StylePart.NODE_GRAPH);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    static boolean parseBoolean(String value) {
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        throw new IllegalArgumentException("Expected true or false.");
    }

    private static TextureGroup parseTextureGroup(String value) {
        TextureGroup.Builder group = TextureGroup.builder();
        if (value == null || value.isBlank() || "none".equalsIgnoreCase(value.trim())) return group.build();
        for (String encodedLayer : value.split("[;|]")) {
            String[] parts = encodedLayer.trim().split(",", -1);
            if (parts.length != 17 && parts.length != 18)
                throw new IllegalArgumentException("Expected 17 texture layer fields and optional visibility.");
            TextureHandle texture = parts[0].isBlank() ? null
                    : new SimpleTextureHandle(parts[0].trim(), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            TextureLayer layer = new TextureLayer(texture)
                    .fit(ImageFit.valueOf(parts[3].trim().toUpperCase(java.util.Locale.ROOT)))
                    .source(Float.parseFloat(parts[4]), Float.parseFloat(parts[5]), Float.parseFloat(parts[6]), Float.parseFloat(parts[7]))
                    .insets(Float.parseFloat(parts[8]), Float.parseFloat(parts[9]), Float.parseFloat(parts[10]), Float.parseFloat(parts[11]))
                    .tint(MutableColor.fromHex(parts[12]))
                    .sliceBorders(new SliceBorders(Float.parseFloat(parts[13]), Float.parseFloat(parts[14]), Float.parseFloat(parts[15]), Float.parseFloat(parts[16])));
            if (parts.length == 18) layer.visible(parseBoolean(parts[17].trim()));
            group.add(layer);
        }
        return group.build();
    }

    private static String formatTextureGroup(TextureGroup group) {
        if (group.layers().isEmpty()) return "none";
        StringBuilder encoded = new StringBuilder();
        for (TextureLayer layer : group.layers()) {
            if (encoded.length() > 0) encoded.append('|');
            TextureHandle texture = layer.texture();
            SliceBorders slice = layer.sliceBorders();
            if (texture == null) encoded.append(",0,0");
            else encoded.append(texture.id()).append(',').append(texture.width()).append(',').append(texture.height());
            encoded.append(',').append(layer.fit()).append(',')
                    .append(layer.source().x()).append(',').append(layer.source().y()).append(',')
                    .append(layer.source().width()).append(',').append(layer.source().height()).append(',')
                    .append(layer.insetLeft()).append(',').append(layer.insetTop()).append(',')
                    .append(layer.insetRight()).append(',').append(layer.insetBottom()).append(',')
                    .append(MutableColor.rgba(layer.tint().r(), layer.tint().g(), layer.tint().b(), layer.tint().a()).toHexString(true)).append(',')
                    .append(slice.left()).append(',').append(slice.top()).append(',').append(slice.right()).append(',').append(slice.bottom());
            if (!layer.visible()) encoded.append(",false");
        }
        return encoded.toString();
    }

    /**
     * Registers a property descriptor.
     *
     * @param descriptor property metadata
     * @param <T>        Java type of the property value
     * @return this registry for fluent configuration
     */
    public <T> StyleKeyRegistry register(StylePropertyDescriptor<T> descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        descriptors.put(descriptor.key().id(), descriptor);
        return this;
    }

    /**
     * Looks up a descriptor by string property id.
     *
     * @param propertyId property id from XML/StylePack
     * @return descriptor or {@link Optional#empty()}
     */
    public Optional<StylePropertyDescriptor<?>> descriptor(String propertyId) {
        return Optional.ofNullable(descriptors.get(normalize(propertyId)));
    }

    /**
     * Looks up a descriptor by typed key and verifies type compatibility.
     *
     * @param key property key
     * @param <T> Java type of the property value
     * @return typed descriptor or {@link Optional#empty()}
     */
    public <T> Optional<StylePropertyDescriptor<T>> descriptor(StyleKey<T> key) {
        Objects.requireNonNull(key, "key");
        StylePropertyDescriptor<?> descriptor = descriptors.get(key.id());
        if (descriptor == null || !descriptor.key().type().equals(key.type())) {
            return Optional.empty();
        }
        @SuppressWarnings("unchecked")
        StylePropertyDescriptor<T> typed = (StylePropertyDescriptor<T>) descriptor;
        return Optional.of(typed);
    }

    /**
     * Returns all registered descriptors.
     *
     * @return read-only view of descriptors in registration order
     */
    public Collection<StylePropertyDescriptor<?>> descriptors() {
        return Collections.unmodifiableCollection(descriptors.values());
    }
}
