package dev.sixik.unigui.widgets;

import dev.sixik.unigui.api.style.MutableStyle;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.WidgetState;

import java.util.List;

/** Локальные атрибуты всех частей одного контрола. Отдельных таблиц для строк нет. */
public final class PartValues {
    private final List<StylePart> parts;
    private MutableStyle overrides;

    public PartValues(List<StylePart> parts) {
        this.parts = List.copyOf(parts);
    }

    public <V> V get(StyleKey<V> key) {
        return overrides == null ? null : overrides.get(key, WidgetState.NORMAL, null);
    }

    public <V> void set(StyleKey<V> key, V value) {
        if (!supports(key)) throw new IllegalArgumentException("Unknown part key " + key.id());
        if (value == null) {
            if (overrides != null) overrides.remove(key);
        } else {
            if (overrides == null) overrides = new MutableStyle();
            overrides.put(key, value);
        }
    }

    private boolean supports(StyleKey<?> key) {
        for (StylePart part : parts) {
            for (var property : part.properties()) if (property.key().equals(key)) return true;
        }
        return false;
    }

    public long version(long ownerVersion) {
        return overrides == null ? ownerVersion : ownerVersion * 31 + overrides.version();
    }
}
