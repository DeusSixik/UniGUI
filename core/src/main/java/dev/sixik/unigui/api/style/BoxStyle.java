package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.render.TextureGroup;
import dev.sixik.unigui.api.render.TextureLayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Неизменяемые объявления фона и рамки одного слоя. Отсутствующий ключ наследуется.
 * Ноль, прозрачный цвет, false и BackgroundKind.NONE задают явные значения.
 * Цвета и параметры слоёв копируются, текстуры и шейдеры остаются ссылками на ресурсы.
 */
public final class BoxStyle implements Style {
    public static final BoxStyle EMPTY = new BoxStyle(Map.of());
    private static final Set<StyleKey<?>> KEYS = Set.of(
            StyleKeys.BACKGROUND_GRADIENT, StyleKeys.SHADOW, StyleKeys.GLOW,
            StyleKeys.BACKGROUND_KIND, StyleKeys.BACKGROUND_COLOR, StyleKeys.BACKGROUND_VISIBLE,
            StyleKeys.BACKGROUND_TEXTURE, StyleKeys.BACKGROUND_TEXTURE_GROUP,
            StyleKeys.BACKGROUND_TEXTURE_SOURCE, StyleKeys.OVERLAY_TEXTURES,
            StyleKeys.SHADER_INPUTS, StyleKeys.SHADER_OPTIONS,
            StyleKeys.BACKGROUND_TEXTURE_TINT, StyleKeys.BACKGROUND_TEXTURE_FIT,
            StyleKeys.SLICE_BORDERS, StyleKeys.BACKGROUND_SHADER,
            StyleKeys.BORDER_VISIBLE, StyleKeys.BORDER_COLOR, StyleKeys.BORDER_WIDTH, StyleKeys.RADIUS);

    private final Map<StyleKey<?>, Object> declarations;

    private BoxStyle(Map<StyleKey<?>, Object> declarations) {
        this.declarations = Map.copyOf(declarations);
    }

    /** Возвращает копию с заменой одного ключа. Для снятия значения используйте {@link #without}. */
    public <T> BoxStyle copyWith(StyleKey<T> key, T value) {
        if (!KEYS.contains(key)) throw new IllegalArgumentException("Not a box property: " + key);
        Object stored = key.type().cast(Objects.requireNonNull(value, "value"));
        stored = snapshot(stored);
        if (stored.equals(declarations.get(key))) return this;
        var next = new HashMap<>(declarations);
        next.put(key, stored);
        return new BoxStyle(next);
    }

    /** Возвращает новый слой без локального значения ключа. */
    public BoxStyle without(StyleKey<?> key) {
        if (!declarations.containsKey(key)) return this;
        if (declarations.size() == 1) return EMPTY;
        var next = new HashMap<>(declarations);
        next.remove(key);
        return new BoxStyle(next);
    }

    /** Накладывает явно заданные поля справа. Список текстур заменяется целиком. */
    public BoxStyle merge(BoxStyle overlay) {
        if (overlay.declarations.isEmpty()) return this;
        if (declarations.isEmpty()) return overlay;
        var next = new HashMap<>(declarations);
        next.putAll(overlay.declarations);
        return new BoxStyle(next);
    }

    @Override
    public <T> T get(StyleKey<T> key, WidgetState state, T fallback) {
        Object value = declarations.get(key);
        return value == null ? fallback : key.type().cast(snapshot(value));
    }

    @Override
    public Map<WidgetState, Map<StyleKey<?>, Object>> values() {
        if (declarations.isEmpty()) return Map.of();
        if (!declarations.containsKey(StyleKeys.BACKGROUND_TEXTURE_GROUP)
                && !declarations.containsKey(StyleKeys.OVERLAY_TEXTURES)
                && !declarations.containsKey(StyleKeys.SHADER_OPTIONS)) {
            return Map.of(WidgetState.NORMAL, declarations);
        }
        var copy = new HashMap<>(declarations);
        copy.replaceAll((key, value) -> snapshot(value));
        return Map.of(WidgetState.NORMAL, Map.copyOf(copy));
    }

    static Object snapshot(Object value) {
        if (value instanceof ColorView color && !(value instanceof Color))
            return new Color(color.r(), color.g(), color.b(), color.a());
        if (value instanceof RectView rect && !(value instanceof Source))
            return new Source(rect.x(), rect.y(), rect.width(), rect.height());
        if (value instanceof ShaderDrawOptions options) return options.copy();
        if (value instanceof TextureGroup group) return copyLayers(group);
        return value;
    }

    private static TextureGroup copyLayers(TextureGroup group) {
        var result = new ArrayList<TextureLayer>(group.layers().size());
        for (TextureLayer layer : group.layers()) {
            var source = layer.source();
            result.add(new TextureLayer(layer.texture())
                    .source(source.x(), source.y(), source.width(), source.height())
                    .tint(layer.tint()).fit(layer.fit()).sliceBorders(layer.sliceBorders())
                    .insets(layer.insetLeft(), layer.insetTop(), layer.insetRight(), layer.insetBottom())
                    .visible(layer.visible()));
        }
        return new TextureGroup(result);
    }

    private record Color(float r, float g, float b, float a) implements ColorView {}
    private record Source(float x, float y, float width, float height) implements RectView {}
}
