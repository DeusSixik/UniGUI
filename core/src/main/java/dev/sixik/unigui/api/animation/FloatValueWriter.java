package dev.sixik.unigui.api.animation;

/**
 * Applies a float value computed by the generic animation engine.
 *
 * <p>Used together with {@link FloatValueReader} for custom numeric properties. The writer should
 * be lightweight and avoid allocating objects, as it is called every frame while the transition is active.</p>
 *
 * @see FloatValueReader
 * @see FloatTransition
 */
@FunctionalInterface
public interface FloatValueWriter {
    /**
     * Writes the new property value.
     *
     * @param value value computed by the transition for the current frame
     */
    void set(float value);
}