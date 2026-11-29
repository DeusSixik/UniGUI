package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Built-in numeric widget properties supported by the base transition engine.
 *
 * <p>These enum constants serve as stable keys for transform and opacity animations in
 * {@code WidgetBase}. For custom numeric parameters not listed in this enum, use a
 * {@link FloatValueReader}/{@link FloatValueWriter} pair: the widget provides the getter and setter,
 * and the engine drives a standard {@link FloatTransition}.</p>
 *
 * <p>Example: built-in scale tween.</p>
 *
 * <pre>{@code
 * widget.animateScale(1.08f, 1.08f, TransitionSpec.of(0.18f, AnimationEasing.EASE_OUT));
 * }</pre>
 *
 * @see FloatTransition
 * @see TransitionSpec
 */
@AiDoc(
        summary = "Stable keys for built-in numeric widget properties driven by FloatTransition.",
        purpose = "Identifies opacity, translation offset, scale, rotation, and custom pivot properties on WidgetBase.",
        useWhen = {
                "Target built-in widget transform or opacity channels in transition helpers.",
                "Distinguish built-in widget properties from custom FloatValueReader/FloatValueWriter animations."
        },
        related = {"FloatTransition", "TransitionSpec", "TransformOrigin"})
public enum AnimatedProperty {
    /**
     * Overall widget opacity in the range 0..1.
     */
    OPACITY,
    /**
     * Horizontal widget offset layered on top of its layout position.
     */
    POSITION_X,
    /**
     * Vertical widget offset layered on top of its layout position.
     */
    POSITION_Y,
    /**
     * Horizontal scale factor.
     */
    SCALE_X,
    /**
     * Vertical scale factor.
     */
    SCALE_Y,
    /**
     * Rotation in degrees around the current pivot.
     */
    ROTATION_DEGREES,
    /**
     * X coordinate of the custom pivot in UI pixels.
     */
    PIVOT_X,
    /**
     * Y coordinate of the custom pivot in UI pixels.
     */
    PIVOT_Y
}