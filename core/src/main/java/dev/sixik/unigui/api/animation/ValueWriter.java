package dev.sixik.unigui.api.animation;

/**
 * Applies the value computed by a typed animation.
 *
 * <p>The writer is invoked on every {@link Tween} update, so its implementation should be
 * lightweight and avoid unnecessary allocations.</p>
 */
@FunctionalInterface
public interface ValueWriter<T> {
    /**
     * Writes the new property value.
     */
    void set(T value);
}
