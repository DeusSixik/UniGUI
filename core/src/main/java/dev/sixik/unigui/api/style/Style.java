package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.*;

import java.util.Map;

/**
 * Immutable view of a widget's style property set.
 *
 * <p>{@code Style} stores values keyed by typed {@link StyleKey} and {@link WidgetState}.
 * The same key can hold a base value for {@link WidgetState#NORMAL} alongside overrides for
 * states such as {@link WidgetState#HOVERED} or {@link WidgetState#PRESSED}.</p>
 *
 * <p>Widgets typically do not construct a {@code Style} directly. Instead, they obtain one from a
 * {@link Theme}, {@link StylePack}, or local style scope, and read values via
 * {@link #get(StyleKey, WidgetState, Object)}.</p>
 *
 * <pre>{@code
 * ColorView color = style.get(StyleKeys.TEXT_COLOR, WidgetState.HOVERED, fallbackColor);
 * }</pre>
 *
 * @see MutableStyle
 * @see ResolvedStyle
 * @see StylePack
 */
@AiDoc(
        summary = "Read-only, typed style values with optional widget-state overrides.",
        purpose = "Represents one style layer that widgets, themes, and style packs can query without casting arbitrary maps.",
        useWhen = {
                "Read a visual property with an explicit fallback.",
                "Parse a standalone XML `<Style>` element or inline style declaration."
        },
        criticalRules = {
                "Always query with the matching `StyleKey<T>`; the key defines the Java value type.",
                "State lookup may fall back to `WidgetState.NORMAL`, then to the caller-supplied fallback.",
                "`Style.from` parses one `<Style>` only; use `StylePack.from` for definitions, selectors, bindings, and animations.",
                "Treat maps returned by `values` as read-only snapshots."
        },
        related = {"MutableStyle", "StyleKey", "StyleKeys", "WidgetState", "StylePack"},
        examples = @AiDoc.Example(
                title = "Read a state-aware value",
                code = """
                        ColorView color = style.get(
                                StyleKeys.TEXT_COLOR,
                                WidgetState.HOVERED,
                                fallbackColor);
                        """))
@WikiPage(
        title = "Style",
        slug = "style",
        category = "<key:style.category>",
        summary = "<key:style.summary>",
        order = 10)
@WikiSection(title = "<key:style.section.overview.title>",
        markdown = "<key:style.section.overview.body>", order = 10)
@WikiSection(title = "<key:style.section.cascade.title>",
        markdown = "<key:style.section.cascade.body>", order = 20)
@WikiExample(title = "<key:style.example.inline.title>",
        code = "<key:style.example.inline.code>", order = 10)
public interface Style {
    /**
     * Empty style that always returns the supplied fallback.
     */
    Style EMPTY = new Style() {
    };

    /**
     * Parses a single XML {@code <Style>} element using the built-in property registry.
     *
     * <p>Reads only style properties: {@code <Setter>} and {@code <State>}. {@link StyleDefinition}-level
     * attributes, {@code <Event>} bindings, and renderer references are not captured in {@code Style};
     * for a complete style pack, use {@link StylePack#from(String)}.</p>
     *
     * @param xml XML with a {@code <Style>} root element
     * @return parsed style
     */
    @AiDoc(section = "Parsing", sectionOrder = 10, order = 10,
            summary = "Parses one XML `<Style>` element with the built-in property registry.")
    @WikiMethod(title = "from(String)", summary = "<key:style.method.from.summary>",
            section = "<key:style.api.section.creation>", sectionOrder = 10, order = 10)
    @WikiReturn("<key:style.method.from.return>")
    static Style from(@WikiParameter(name = "xml", description = "<key:style.method.from.xml>") String xml) {
        return StylePackXml.parseStyle(xml);
    }

    /**
     * Parses a single XML {@code <Style>} element using the specified property registry.
     *
     * @param xml      XML with a {@code <Style>} root element
     * @param registry registry of known style properties
     * @return parsed style
     */
    @AiDoc(section = "Parsing", sectionOrder = 10, order = 20,
            summary = "Parses one XML `<Style>` element with a custom property registry.")
    @WikiMethod(title = "from(String, StyleKeyRegistry)", summary = "<key:style.method.from_registry.summary>",
            section = "<key:style.api.section.creation>", sectionOrder = 10, order = 20)
    @WikiReturn("<key:style.method.from.return>")
    static Style from(
            @WikiParameter(name = "xml", description = "<key:style.method.from.xml>") String xml,
            @WikiParameter(name = "registry", description = "<key:style.method.from_registry.registry>") StyleKeyRegistry registry) {
        return StylePackXml.parseStyle(xml, registry);
    }

    /**
     * Parses inline declarations such as {@code "background: #7a1f1f; radius: 8;"}.
     * This shorthand skips invalid declarations; to inspect diagnostics, use
     * {@link StyleTextParser#parseEditor(String)}.
     *
     * @param text inline style declarations
     * @return parsed style
     */
    @AiDoc(section = "Parsing", sectionOrder = 10, order = 30,
            summary = "Parses semicolon-separated inline declarations and skips invalid entries.")
    @WikiMethod(title = "fromText(String)", summary = "<key:style.method.from_text.summary>",
            section = "<key:style.api.section.creation>", sectionOrder = 10, order = 30)
    @WikiReturn("<key:style.method.from_text.return>")
    static Style fromText(@WikiParameter(name = "text", description = "<key:style.method.from_text.text>") String text) {
        return StyleTextParser.parse(text);
    }

    /**
     * Returns the style version for caching and invalidation.
     *
     * <p>The version must change whenever values are modified. Immutable styles may return {@code 0}.</p>
     *
     * @return monotonic or aggregated version number
     */
    default long version() {
        return 0L;
    }

    /** Есть ли зависящие от состояния свойства, способные изменить размер виджета. */
    default boolean hasStatefulLayout() {
        for (var entry : values().entrySet()) {
            if (entry.getKey() == WidgetState.NORMAL) continue;
            for (var key : entry.getValue().keySet()) {
                if (StyleKeys.affectsLayout(key)) return true;
            }
        }
        return false;
    }

    /**
     * Returns the property value for the specified state.
     *
     * <p>Each layer tries matching subsets in decreasing order of specificity,
     * ending with {@link WidgetState#NORMAL}. The highest layer with a value wins.</p>
     *
     * @param key      typed property key
     * @param state    widget state; {@code null} is treated as {@link WidgetState#NORMAL}
     * @param fallback default value
     * @param <T>      Java type of the property
     * @return resolved value or {@code fallback}
     */
    @AiDoc(section = "Reading", sectionOrder = 20, order = 10,
            summary = "Reads a typed property for a widget state, using the supplied fallback when absent.")
    @WikiMethod(title = "get(StyleKey, WidgetState, T)", summary = "<key:style.method.get.summary>",
            section = "<key:style.api.section.reading>", sectionOrder = 20, order = 10)
    @WikiReturn("<key:style.method.get.return>")
    default <T> T get(
            @WikiParameter(name = "key", description = "<key:style.method.get.key>") StyleKey<T> key,
            @WikiParameter(name = "state", description = "<key:style.method.get.state>") WidgetState state,
            @WikiParameter(name = "fallback", description = "<key:style.method.get.fallback>") T fallback) {
        if (this == EMPTY) return fallback;
        Object value = (state == null ? WidgetState.NORMAL : state).lookup(values(), key);
        return value == null ? fallback : key.type().cast(value);
    }

    /**
     * Returns a snapshot of all values grouped by widget state.
     *
     * <p>Used by the editor, serialization, and debug inspectors. Returned maps must be treated
     * as read-only snapshots.</p>
     *
     * @return style values by state
     */
    default Map<WidgetState, Map<StyleKey<?>, Object>> values() {
        return Map.of();
    }

    /**
     * Returns values for a single widget state.
     *
     * @param state widget state; {@code null} is treated as {@link WidgetState#NORMAL}
     * @return read-only map of values or an empty map
     */
    default Map<StyleKey<?>, Object> values(WidgetState state) {
        WidgetState normalized = state == null ? WidgetState.NORMAL : state;
        Map<StyleKey<?>, Object> values = values().get(normalized);
        return values == null ? Map.of() : values;
    }
}
