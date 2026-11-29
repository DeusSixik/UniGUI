package dev.sixik.unigui.api.style;

/**
 * Shape of the checkmark inside an enabled {@code Checkbox}.
 *
 * <p>Configured via {@link StyleKeys#CHECKBOX_MARK_SHAPE}; the mark color is set by
 * {@link StyleKeys#CHECKBOX_MARK_COLOR}. The indeterminate state is always drawn as a dash.</p>
 */
public enum CheckboxMarkShape {
    /**
     * Centered circular dot; the default mark shape prior to adding this key.
     */
    DOT,
    /**
     * Centered square.
     */
    SQUARE,
    /**
     * Checkmark composed of two line segments.
     */
    CHECK,
    /**
     * Cross composed of two diagonal lines.
     */
    CROSS
}
