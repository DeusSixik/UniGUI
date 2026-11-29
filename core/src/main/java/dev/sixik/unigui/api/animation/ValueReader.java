package dev.sixik.unigui.api.animation;

/**
 * Reads the current property value before starting a typed animation.
 */
@FunctionalInterface
public interface ValueReader<T> {
    /**
     * Returns the value that will serve as the transition start.
     */
    T get();
}
