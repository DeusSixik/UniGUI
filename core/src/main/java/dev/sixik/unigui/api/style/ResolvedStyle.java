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
    public boolean hasStatefulLayout() {
        for (int i = 0; i < layers.size(); i++) {
            if (layers.get(i).hasStatefulLayout()) return true;
        }
        return false;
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
        if (layers.size() == 1) return layers.get(0).values();
        // В одном слое более конкретное правило сильнее. Между слоями сильнее
        // верхний слой даже при меньшей специфичности. При экспорте добавляем
        // правило на пересечении только если простое объединение изменило бы результат.
        var merged = new HashMap<WidgetState, Map<StyleKey<?>, Object>>();
        var keys = new HashSet<StyleKey<?>>();
        for (Style layer : layers) {
            var snapshot = layer.values();
            var normal = snapshot.get(WidgetState.NORMAL);
            if (normal != null) {
                // Полностью перекрытые правила не должны делать метрики зависимыми от состояния.
                for (var entry : merged.entrySet()) {
                    if (entry.getKey() != WidgetState.NORMAL) entry.getValue().keySet().removeAll(normal.keySet());
                }
                keys.removeAll(normal.keySet());
            }
            snapshot.forEach((state, declarations) -> {
                merged.computeIfAbsent(state, ignored -> new HashMap<>()).putAll(declarations);
                if (state != WidgetState.NORMAL) keys.addAll(declarations.keySet());
            });
        }
        for (WidgetState state : WidgetState.values()) {
            if (state == WidgetState.NORMAL) continue;
            for (var key : keys) {
                Object expected = get(key, state, null);
                if (expected == null || Objects.equals(expected, state.lookup(merged, key))) continue;
                merged.computeIfAbsent(state, ignored -> new HashMap<>()).put(key, expected);
            }
        }
        merged.values().removeIf(Map::isEmpty);
        merged.replaceAll((state, declarations) -> Map.copyOf(declarations));
        return Map.copyOf(merged);
    }
}
