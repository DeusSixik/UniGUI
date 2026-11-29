package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

import java.util.*;

/**
 * Ordered stack of styles where later layers override earlier ones.
 *
 * <p>Used after resolving {@link StylePack} selectors: fallback, binding style, class/id selectors,
 * and explicit style id are combined into one {@code ResolvedStyle}. When reading a property, each
 * subsequent layer receives the previous layer's result as its fallback.</p>
 *
 * @see StylePack#resolveStyleFor(String, String, Collection)
 */
@AiDoc(
        summary = "Ordered composite `Style` stack where later layers override earlier ones.",
        purpose = "Combines token, fallback, binding, selector, and explicit style layers into a single `Style` view.",
        useWhen = "Layer multiple styles in ascending priority order via `ResolvedStyle.of(List)`.",
        criticalRules = {
                "Layers are ordered from lowest to highest priority.",
                "Null and `Style.EMPTY` layers are stripped during construction; `ResolvedStyle.of` returns `Style.EMPTY` if none remain."
        },
        related = {"Style", "StylePack", "ThemeTokens"})
@WikiPage(
        title = "ResolvedStyle",
        slug = "resolved-style",
        category = "<key:core.styling.category>",
        summary = "<key:resolved.style.summary>",
        order = 60)
@WikiSection(title = "<key:resolved.style.section.overview.title>", markdown = "<key:resolved.style.section.overview.body>", order = 10)
@WikiLink(label = "Style", target = "page:style")
@WikiLink(label = "StylePack", target = "page:style-pack")
public record ResolvedStyle(List<Style> layers) implements Style {
    /**
     * Creates a resolved style from a list of layers.
     *
     * @param layers layers in ascending order of priority
     */
    public ResolvedStyle(List<Style> layers) {
        if (layers == null || layers.isEmpty()) {
            this.layers = List.of();
            return;
        }
        List<Style> normalized = new ArrayList<>(layers.size());
        for (Style layer : layers) {
            if (layer != null && layer != Style.EMPTY) {
                normalized.add(layer);
            }
        }
        this.layers = List.copyOf(normalized);
    }

    /**
     * Creates a resolved style or returns {@link Style#EMPTY} if there are no non-empty layers.
     *
     * @param layers layers in ascending order of priority
     * @return resolved style or {@link Style#EMPTY}
     */
    public static Style of(List<Style> layers) {
        ResolvedStyle resolved = new ResolvedStyle(layers);
        return resolved.layers.isEmpty() ? Style.EMPTY : resolved;
    }

    /**
     * @return layers in ascending order of priority
     */
    @Override
    public List<Style> layers() {
        return layers;
    }

    @Override
    public long version() {
        long version = 0L;
        for (Style layer : layers) {
            version += layer.version();
        }
        return version;
    }

    @Override
    public <T> T get(StyleKey<T> key, WidgetState state, T fallback) {
        T value = fallback;
        for (Style layer : layers) {
            value = layer.get(key, state, value);
        }
        return value;
    }

    @Override
    public Map<WidgetState, Map<StyleKey<?>, Object>> values() {
        if (layers.isEmpty()) return Map.of();
        EnumMap<WidgetState, Map<StyleKey<?>, Object>> merged = new EnumMap<>(WidgetState.class);
        for (Style layer : layers) {
            for (Map.Entry<WidgetState, Map<StyleKey<?>, Object>> stateEntry : layer.values().entrySet()) {
                merged.computeIfAbsent(stateEntry.getKey(), ignored -> new LinkedHashMap<>())
                        .putAll(stateEntry.getValue());
            }
        }
        EnumMap<WidgetState, Map<StyleKey<?>, Object>> snapshot = new EnumMap<>(WidgetState.class);
        for (Map.Entry<WidgetState, Map<StyleKey<?>, Object>> entry : merged.entrySet()) {
            snapshot.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        return Map.copyOf(snapshot);
    }
}