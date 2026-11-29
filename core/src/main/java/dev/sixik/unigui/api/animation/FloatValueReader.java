package dev.sixik.unigui.api.animation;

/**
 * Reads the current float value of a custom widget property for the generic animation engine.
 *
 * <p>This interface is used when a property is not part of {@link AnimatedProperty}, yet still needs
 * to be smoothly updated through {@link FloatTransition}. The widget supplies a reader together with
 * {@link FloatValueWriter}: the reader captures the initial value and the writer applies per-frame values.</p>
 *
 * <pre>{@code
 * widget.animateParameter(key, progress::value, progress::value, 86.0f, transition);
 * }</pre>
 *
 * @see FloatValueWriter
 */
@FunctionalInterface
public interface FloatValueReader {
    /**
     * Returns the current property value.
     *
     * @return float value used as the transition start
     */
    float get();
}