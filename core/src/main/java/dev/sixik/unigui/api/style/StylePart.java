package dev.sixik.unigui.api.style;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * Именованная часть контрола. Все её свойства используют существующие ключи каскада.
 *
 * @param target тип владельца в пакете стилей
 * @param name имя части внутри типа
 * @param states допустимые состояния, включая их сочетания
 * @param properties свойства в порядке показа в Inspector
 */
public record StylePart(String target, String name, List<WidgetState> states, List<Property> properties) {
    /** Контрол, который позволяет редактору показать состояние без имитации ввода. */
    public interface Preview {
        /** Временно меняет только оформление. Значение null возвращает реальное состояние. */
        void previewStyleState(WidgetState state);
    }

    /** Имя в блоке Part, ключ стиля и соответствующий атрибут экземпляра в XAML. */
    public record Property(String name, StyleKey<?> key, String attribute,
                           String activeAttribute, WidgetState activeWhen) {
        public Property(String name, StyleKey<?> key, String attribute) {
            this(name, key, attribute, null, null);
        }

        /** Если выставлен хотя бы один из activeWhen, действует альтернативный атрибут. */
        public String attributeFor(WidgetState state) {
            return activeWhen != null && (state.mask() & activeWhen.mask()) != 0 ? activeAttribute : attribute;
        }

        /** Все поля экземпляра, связанные с одним ключом каскада. */
        public List<String> attributes() {
            return activeAttribute == null ? List.of(attribute) : List.of(attribute, activeAttribute);
        }

        public Property {
            if (name.isBlank() || attribute.isBlank()) throw new IllegalArgumentException("Empty part property");
            Objects.requireNonNull(key, "key");
            if ((activeAttribute == null) != (activeWhen == null) || activeWhen == WidgetState.NORMAL
                    || activeAttribute != null && (activeAttribute.isBlank() || activeAttribute.equals(attribute))) {
                throw new IllegalArgumentException("Invalid state attribute for " + name);
            }
        }
    }

    public StylePart {
        if (target.isBlank() || name.isBlank()) throw new IllegalArgumentException("Empty part name or target");
        states = List.copyOf(states);
        properties = List.copyOf(properties);
        if (!states.contains(WidgetState.NORMAL) || properties.isEmpty()) {
            throw new IllegalArgumentException("Part " + name + " requires NORMAL and at least one property");
        }
        var names = new HashSet<String>();
        var keys = new HashSet<StyleKey<?>>();
        for (Property property : properties) {
            if (!names.add(property.name())) throw new IllegalArgumentException("Duplicate " + name + "." + property.name());
            if (!keys.add(property.key())) throw new IllegalArgumentException("Duplicate style key " + property.key().id());
        }
    }

    /** Возвращает описание свойства по имени части, например color у Thumb. */
    public Property property(String propertyName) {
        for (Property property : properties) if (property.name().equals(propertyName)) return property;
        throw new IllegalArgumentException("Unknown property '" + propertyName + "' on " + target + "." + name);
    }

    /** Состояния кнопки и контролов диапазона, включая сочетания флагов ввода. */
    public static final List<WidgetState> INTERACTION_STATES = java.util.Arrays.stream(WidgetState.values())
            .filter(state -> !state.contains(WidgetState.CHECKED) && !state.contains(WidgetState.SELECTED)
                    && !state.contains(WidgetState.INDETERMINATE)).toList();

    public static final List<WidgetState> SLIDER_STATES = INTERACTION_STATES;
    public static final StylePart SLIDER_TRACK = new StylePart(StyleIds.Widget.SLIDER, "Track", SLIDER_STATES, List.of(
            new Property("color", StyleKeys.TRACK_COLOR, "trackColor"),
            new Property("thickness", StyleKeys.TRACK_THICKNESS, "trackThickness")));
    public static final StylePart SLIDER_FILL = new StylePart(StyleIds.Widget.SLIDER, "Fill", SLIDER_STATES, List.of(
            new Property("color", StyleKeys.ACCENT_COLOR, "fillColor")));
    public static final StylePart SLIDER_THUMB = new StylePart(StyleIds.Widget.SLIDER, "Thumb", SLIDER_STATES, List.of(
            new Property("color", StyleKeys.THUMB_COLOR, "knobColor"),
            new Property("thickness", StyleKeys.THUMB_THICKNESS, "thumbThickness"),
            new Property("radius", StyleKeys.THUMB_RADIUS, "thumbRadius")));
    public static final List<StylePart> SLIDER = List.of(SLIDER_TRACK, SLIDER_FILL, SLIDER_THUMB);

    private static final WidgetState SCROLL_ACTIVE = WidgetState.HOVERED.and(WidgetState.PRESSED);
    public static final StylePart SCROLL_BAR_TRACK = new StylePart(StyleIds.Widget.SCROLL_BAR, "Track",
            INTERACTION_STATES, SLIDER_TRACK.properties());
    public static final StylePart SCROLL_BAR_THUMB = new StylePart(StyleIds.Widget.SCROLL_BAR, "Thumb",
            INTERACTION_STATES, List.of(
            new Property("color", StyleKeys.THUMB_COLOR, "thumbColor", "thumbHoverColor", SCROLL_ACTIVE),
            new Property("thickness", StyleKeys.THUMB_THICKNESS, "idleThickness", "hoverThickness", SCROLL_ACTIVE),
            new Property("radius", StyleKeys.THUMB_RADIUS, "thumbRadius")));
    public static final List<StylePart> SCROLL_BAR = List.of(SCROLL_BAR_TRACK, SCROLL_BAR_THUMB);

    public static final List<WidgetState> PROGRESS_STATES = java.util.Arrays.stream(WidgetState.values())
            .filter(state -> INTERACTION_STATES.contains(state.without(WidgetState.INDETERMINATE))
                    && !state.contains(WidgetState.PRESSED)).toList();
    public static final StylePart PROGRESS_BAR_TRACK = new StylePart(StyleIds.Widget.PROGRESS_BAR, "Track",
            PROGRESS_STATES, SLIDER_TRACK.properties());
    public static final StylePart PROGRESS_BAR_FILL = new StylePart(StyleIds.Widget.PROGRESS_BAR, "Fill",
            PROGRESS_STATES, SLIDER_FILL.properties());
    public static final List<StylePart> PROGRESS_BAR = List.of(PROGRESS_BAR_TRACK, PROGRESS_BAR_FILL);

    public static final List<WidgetState> TOGGLE_STATES = java.util.Arrays.stream(WidgetState.values())
            .filter(state -> INTERACTION_STATES.contains(state.without(WidgetState.CHECKED))).toList();
    public static final List<WidgetState> CHECKBOX_STATES = java.util.Arrays.stream(WidgetState.values())
            .filter(state -> TOGGLE_STATES.contains(state)
                    || INTERACTION_STATES.contains(state.without(WidgetState.INDETERMINATE))).toList();

    public static final List<StylePart> BUTTON = buttonParts(StyleIds.Widget.BUTTON, INTERACTION_STATES);
    public static final List<StylePart> TOGGLE_BUTTON = buttonParts(StyleIds.Widget.TOGGLE_BUTTON, TOGGLE_STATES);
    public static final StylePart CHECKBOX_INDICATOR = new StylePart(StyleIds.Widget.CHECKBOX, "Indicator",
            CHECKBOX_STATES, List.of(
            new Property("background", StyleKeys.CHECKBOX_BACKGROUND_COLOR, "uncheckedBackground"),
            new Property("color", StyleKeys.CHECKBOX_MARK_COLOR, "checkedBackground"),
            new Property("shape", StyleKeys.CHECKBOX_MARK_SHAPE, "markShape")));
    public static final List<StylePart> CHECKBOX = buttonParts(StyleIds.Widget.CHECKBOX, CHECKBOX_STATES);

    public static final StylePart COMBO_HEADER = new StylePart(StyleIds.Widget.COMBO_BOX, "Header",
            INTERACTION_STATES, List.of(
            new Property("background", StyleKeys.COMBO_HEADER_BACKGROUND, "headerBackground"),
            new Property("textColor", StyleKeys.COMBO_HEADER_TEXT_COLOR, "headerTextColor")));
    public static final StylePart COMBO_ARROW = new StylePart(StyleIds.Widget.COMBO_BOX, "Arrow",
            INTERACTION_STATES, List.of(new Property("color", StyleKeys.COMBO_ARROW_COLOR, "arrowColor")));
    public static final StylePart COMBO_POPUP = new StylePart(StyleIds.Widget.COMBO_BOX, "Popup",
            List.of(WidgetState.NORMAL, WidgetState.HOVERED, WidgetState.DISABLED),
            List.of(new Property("background", StyleKeys.COMBO_POPUP_BACKGROUND, "popupBackground")));
    public static final StylePart COMBO_OPTION = new StylePart(StyleIds.Widget.COMBO_BOX, "Option",
            TOGGLE_STATES, List.of(
            new Property("background", StyleKeys.COMBO_OPTION_BACKGROUND, "optionBackground"),
            new Property("textColor", StyleKeys.COMBO_OPTION_TEXT_COLOR, "optionTextColor")));
    public static final List<StylePart> COMBO_BOX = List.of(COMBO_HEADER, COMBO_ARROW, COMBO_POPUP, COMBO_OPTION);

    public static final List<WidgetState> ROW_STATES = java.util.Arrays.stream(WidgetState.values())
            .filter(state -> INTERACTION_STATES.contains(state.without(WidgetState.SELECTED))).toList();
    public static final StylePart TREE_ROW = new StylePart(StyleIds.Widget.TREE_VIEW, "Row", ROW_STATES, List.of(
            new Property("textColor", StyleKeys.TREE_TEXT_COLOR, "rowTextColor"),
            new Property("selectedTextColor", StyleKeys.TREE_SELECTED_TEXT_COLOR, "selectedTextColor"),
            new Property("disabledTextColor", StyleKeys.TREE_DISABLED_TEXT_COLOR, "disabledTextColor"),
            new Property("hoverColor", StyleKeys.TREE_HOVER_COLOR, "rowHoverColor"),
            new Property("selectedColor", StyleKeys.TREE_SELECTED_COLOR, "rowSelectedColor"),
            new Property("radius", StyleKeys.TREE_ROW_RADIUS, "rowRadius"),
            new Property("iconColor", StyleKeys.TREE_ICON_COLOR, "rowIconColor")));
    public static final StylePart TREE_EXPANDER = new StylePart(StyleIds.Widget.TREE_VIEW, "Expander", ROW_STATES, List.of(
            new Property("color", StyleKeys.TREE_DISCLOSURE_COLOR, "expanderColor"),
            new Property("shape", StyleKeys.TREE_DISCLOSURE_STYLE, "expanderShape")));
    public static final List<StylePart> TREE_VIEW = List.of(TREE_ROW, TREE_EXPANDER);

    /** Виртуальные строки не имеют состояния захвата кнопки. */
    public static final List<WidgetState> VIRTUAL_ROW_STATES = ROW_STATES.stream()
            .filter(state -> !state.contains(WidgetState.PRESSED)).toList();

    public static final StylePart LIST_ROW = new StylePart(StyleIds.Widget.VIRTUAL_LIST_VIEW, "Row",
            VIRTUAL_ROW_STATES, List.of(new Property("background", StyleKeys.VIRTUAL_LIST_ROW_COLOR, "rowBackground")));
    public static final StylePart LIST_SELECTION = new StylePart(StyleIds.Widget.VIRTUAL_LIST_VIEW, "Selection",
            VIRTUAL_ROW_STATES, List.of(
            new Property("color", StyleKeys.ACCENT_COLOR, "selectionColor"),
            new Property("focusColor", StyleKeys.FOCUS_RING_COLOR, "rowFocusColor")));
    public static final List<StylePart> VIRTUAL_LIST = List.of(LIST_ROW, LIST_SELECTION);

    public static final StylePart TABLE_HEADER = new StylePart(StyleIds.Widget.VIRTUAL_TABLE_VIEW, "Header",
            List.of(WidgetState.NORMAL, WidgetState.HOVERED, WidgetState.DISABLED), List.of(
            new Property("background", StyleKeys.TABLE_HEADER_COLOR, "headerBackground"),
            new Property("hoverColor", StyleKeys.TABLE_HEADER_HOVER_COLOR, "headerHoverColor"),
            new Property("textColor", StyleKeys.TABLE_HEADER_TEXT_COLOR, "headerTextColor"),
            new Property("sortColor", StyleKeys.TABLE_SORT_INDICATOR_COLOR, "sortIndicatorColor"),
            new Property("sortShape", StyleKeys.TABLE_SORT_INDICATOR_STYLE, "sortIndicatorShape")));
    public static final StylePart TABLE_ROW = new StylePart(StyleIds.Widget.VIRTUAL_TABLE_VIEW, "Row",
            VIRTUAL_ROW_STATES, List.of(
            new Property("background", StyleKeys.TABLE_ROW_COLOR, "rowBackground"),
            new Property("alternateBackground", StyleKeys.TABLE_ALTERNATE_ROW_COLOR, "alternateRowBackground"),
            new Property("hoverColor", StyleKeys.TABLE_HOVER_COLOR, "rowHoverColor")));
    public static final StylePart TABLE_CELL = new StylePart(StyleIds.Widget.VIRTUAL_TABLE_VIEW, "Cell",
            VIRTUAL_ROW_STATES, List.of(
            new Property("background", StyleKeys.TABLE_CELL_COLOR, "cellBackground"),
            new Property("textColor", StyleKeys.TEXT_COLOR, "cellTextColor"),
            new Property("focusColor", StyleKeys.TABLE_ACTIVE_CELL_COLOR, "cellFocusColor")));
    public static final StylePart TABLE_SELECTION = new StylePart(StyleIds.Widget.VIRTUAL_TABLE_VIEW, "Selection",
            VIRTUAL_ROW_STATES, List.of(new Property("color", StyleKeys.TABLE_SELECTED_COLOR, "selectionColor")));
    public static final List<StylePart> VIRTUAL_TABLE = List.of(TABLE_HEADER, TABLE_ROW, TABLE_CELL, TABLE_SELECTION);

    private static final List<WidgetState> GRAPH_STATES = List.of(WidgetState.NORMAL, WidgetState.DISABLED);
    private static final List<WidgetState> WIRE_STATES = VIRTUAL_ROW_STATES.stream()
            .filter(s -> !s.contains(WidgetState.FOCUSED)).toList();

    public static final StylePart GRAPH_GRID = new StylePart(StyleIds.Widget.NODE_GRAPH, "Grid", GRAPH_STATES,
            List.of(new Property("background", StyleKeys.GRAPH_GRID_BACKGROUND, "canvasColor"),
                    new Property("color", StyleKeys.GRAPH_GRID_COLOR, "gridColor"),
                    new Property("majorColor", StyleKeys.GRAPH_GRID_MAJOR_COLOR, "majorGridColor")));
    public static final StylePart GRAPH_NODE = new StylePart(StyleIds.Widget.NODE_GRAPH, "Node",
            ROW_STATES.stream().filter(s -> !s.contains(WidgetState.FOCUSED)).toList(), List.of(
            new Property("background", StyleKeys.GRAPH_NODE_COLOR, "nodeBackground"),
            new Property("borderColor", StyleKeys.GRAPH_NODE_BORDER_COLOR, "nodeBorderColor"),
            new Property("shadowColor", StyleKeys.GRAPH_NODE_SHADOW, "nodeShadowColor")));
    public static final StylePart GRAPH_PORT = new StylePart(StyleIds.Widget.NODE_GRAPH, "Port",
            List.of(WidgetState.NORMAL, WidgetState.HOVERED, WidgetState.DISABLED),
            List.of(new Property("color", StyleKeys.GRAPH_PORT_COLOR, "portColor")));
    public static final StylePart GRAPH_WIRE = new StylePart(StyleIds.Widget.NODE_GRAPH, "Wire", WIRE_STATES,
            List.of(new Property("color", StyleKeys.GRAPH_EDGE_COLOR, "wireColor"),
                    new Property("width", StyleKeys.GRAPH_EDGE_WIDTH, "wireWidth")));
    public static final StylePart GRAPH_SELECTION = new StylePart(StyleIds.Widget.NODE_GRAPH, "Selection",
            List.of(WidgetState.NORMAL), List.of(
            new Property("fill", StyleKeys.GRAPH_SELECTION_FILL, "selectionBoxFillColor"),
            new Property("borderColor", StyleKeys.GRAPH_SELECTION_BORDER, "selectionBoxBorderColor")));
    public static final List<StylePart> NODE_GRAPH = List.of(GRAPH_GRID, GRAPH_NODE, GRAPH_PORT, GRAPH_WIRE, GRAPH_SELECTION);

    public static final List<StylePart> CODE_EDITOR = codeParts(StyleIds.Widget.CODE_EDITOR);
    public static final List<StylePart> XML_CODE_EDITOR = codeParts(StyleIds.Widget.XML_CODE_EDITOR);

    private static List<StylePart> codeParts(String target) {
        var lines = INTERACTION_STATES.stream().filter(s -> !s.contains(WidgetState.PRESSED)).toList();
        var selection = VIRTUAL_ROW_STATES.stream().filter(s -> !s.contains(WidgetState.HOVERED)).toList();
        var popup = VIRTUAL_ROW_STATES.stream().filter(s -> !s.contains(WidgetState.FOCUSED)
                && !s.contains(WidgetState.DISABLED)).toList();
        return List.of(
                new StylePart(target, "Gutter", lines, List.of(
                        new Property("background", StyleKeys.CODE_GUTTER_COLOR, "gutterColor"))),
                new StylePart(target, "LineNumbers", lines, List.of(
                        new Property("color", StyleKeys.CODE_LINE_NUMBER_COLOR, "lineNumberColor"))),
                new StylePart(target, "Selection", selection, List.of(
                        new Property("color", StyleKeys.CODE_SELECTION_COLOR, "selectionColor"))),
                new StylePart(target, "Caret", lines, List.of(
                        new Property("color", StyleKeys.CARET_COLOR, "caretColor"))),
                new StylePart(target, "CompletionPopup", popup, List.of(
                        new Property("background", StyleKeys.CODE_COMPLETION_BACKGROUND, "completionBackground"),
                        new Property("selectionColor", StyleKeys.CODE_COMPLETION_SELECTION, "popupSelectionColor"),
                        new Property("textColor", StyleKeys.CODE_COMPLETION_TEXT, "completionTextColor"),
                        new Property("detailColor", StyleKeys.CODE_COMPLETION_DETAIL, "completionDetailColor"),
                        new Property("matchColor", StyleKeys.CODE_COMPLETION_MATCH, "completionMatchColor"))));
    }

    private static List<StylePart> buttonParts(String target, List<WidgetState> states) {
        StylePart background = new StylePart(target, "Background", states, List.of(
                new Property("color", StyleKeys.BACKGROUND_COLOR, "background"),
                new Property("visible", StyleKeys.BACKGROUND_VISIBLE, "backgroundVisible")));
        StylePart label = new StylePart(target, "Label", states, List.of(
                new Property("color", StyleKeys.TEXT_COLOR, "textColor"),
                new Property("font", StyleKeys.TEXT_FONT, "font"),
                new Property("size", StyleKeys.TEXT_SIZE, "fontSize")));
        StylePart ring = new StylePart(target, "FocusRing", states, List.of(
                new Property("color", StyleKeys.FOCUS_RING_COLOR, "focusRingColor")));
        return target.equals(StyleIds.Widget.CHECKBOX) ? List.of(background, label, CHECKBOX_INDICATOR, ring)
                : List.of(background, label, ring);
    }
}
