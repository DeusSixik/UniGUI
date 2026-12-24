package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Simple mutable theme mapping {@code widgetType -> Style}.
 *
 * <p>{@code MutableTheme} is suitable for Java-only configuration without selectors or StylePack XML:
 * one style is assigned per widget type, and a separate fallback applies to all unknown types.
 * For richer matching by id, class, or state, use {@link StylePack}.</p>
 */
@AiDoc(
        summary = "Simple mutable `Theme` mapping widget type ids to `Style` instances.",
        purpose = "Configures per-widget-type styles, a fallback style, and optional `ThemeTokens` in Java without XML or selectors.",
        useWhen = {
                "Configure a straightforward widget-type theme in Java code.",
                "Use `StylePack` instead when you need style classes, explicit style ids, custom renderers, or animations."
        },
        criticalRules = {
                "`put(null or empty, style)` updates the fallback style.",
                "Active `ThemeTokens` are layered beneath the resolved widget style via `ResolvedStyle`."
        },
        related = {"Theme", "Style", "ThemeTokens", "StylePack"})
public final class MutableTheme implements Theme {
    private final Map<String, Style> styles = new HashMap<>();
    private Style fallback = Style.EMPTY;
    private ThemeTokens tokens = ThemeTokens.EMPTY;
    // При замене слоя переносим его накопленную версию сюда, иначе удаление
    // единственной декларации может погасить прибавку за изменение самой темы.
    private long version;

    /**
     * Returns tokens used after style rules as a fallback layer.
     *
     * @return immutable token snapshot
     */
    @Override
    public ThemeTokens tokens() {
        return tokens;
    }

    /**
     * Sets the theme token snapshot.
     *
     * @param tokens new snapshot or {@link ThemeTokens#EMPTY}
     * @return this theme for fluent configuration
     */
    public MutableTheme tokens(ThemeTokens tokens) {
        this.tokens = tokens == null ? ThemeTokens.EMPTY : tokens;
        version++;
        return this;
    }

    /**
     * Sets the fallback style of the theme.
     *
     * @param fallback style for unknown or empty widget types
     * @return this theme for fluent configuration
     */
    public MutableTheme fallback(Style fallback) {
        version += this.fallback.version();
        this.fallback = fallback == null ? Style.EMPTY : fallback;
        version++;
        return this;
    }

    /**
     * Assigns a style to a widget type.
     *
     * @param widgetType widget type id; empty or null id updates the fallback
     * @param style      style for the type or {@link Style#EMPTY}
     * @return this theme for fluent configuration
     */
    public MutableTheme put(String widgetType, Style style) {
        if (widgetType == null || widgetType.isEmpty()) {
            return fallback(style);
        }
        Style previous = styles.put(widgetType, style == null ? Style.EMPTY : style);
        if (previous != null) version += previous.version();
        version++;
        return this;
    }

    @Override
    public long version() {
        // Токены неизменяемы, их замена уже учтена в tokens(...).
        long result = version + fallback.version();
        for (Style style : styles.values()) {
            result += style.version();
        }
        return result;
    }

    @Override
    public Style styleFor(String widgetType) {
        Style style = widgetType == null || widgetType.isEmpty()
                ? fallback
                : styles.getOrDefault(widgetType, fallback);
        if (tokens.asStyle() == Style.EMPTY) return style;
        return ResolvedStyle.of(List.of(tokens.asStyle(), style));
    }
}
