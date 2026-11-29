package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.widget.Widget;

/**
 * Compiled accessor for a single widget property.
 *
 * <p>An accessor is created or registered once. The storyboard player retains the direct reference
 * and does not parse property paths during per-frame updates.</p>
 *
 * @param <T> property value type
 */
public interface PropertyAccessor<T> {
    /**
     * @return Java value type used to validate track compatibility
     */
    Class<T> valueType();

    /**
     * Reads the current property value.
     */
    T get(Widget widget);

    /**
     * Writes the property value.
     */
    void set(Widget widget, T value);
}
