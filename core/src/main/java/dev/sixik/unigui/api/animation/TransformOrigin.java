package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Named pivot positions for widget transform animations.
 *
 * <p>The origin defines the point around which scale and rotation are applied. Values
 * {@link #relativeX()} and {@link #relativeY()} are specified relative to the widget's layout
 * bounds: {@code 0.0} is the left/top edge, {@code 0.5} is the center, and {@code 1.0} is the
 * right/bottom edge.</p>
 *
 * <p>{@link #CUSTOM} disables automatic pivot recalculation. Use it when code manually sets or
 * animates the pixel pivot via {@link AnimatedProperty#PIVOT_X} and
 * {@link AnimatedProperty#PIVOT_Y}.</p>
 *
 * <pre>{@code
 * button.transformOrigin(TransformOrigin.CENTER);
 * button.animateScale(1.08f, 1.08f, TransitionSpec.of(0.16f));
 * }</pre>
 *
 * @see AnimatedProperty#PIVOT_X
 * @see AnimatedProperty#PIVOT_Y
 */
@AiDoc(
        summary = "Named relative pivot positions (plus CUSTOM) for widget scale and rotation transforms.",
        purpose = "Controls how a widget's transform pivot is derived from its layout bounds or preserved for custom pixel coordinates.",
        useWhen = {
                "Anchor scale or rotation animations around CENTER, corners, or edges of a widget.",
                "Select CUSTOM when animating pivot coordinates manually with PIVOT_X/PIVOT_Y."
        },
        related = {"AnimatedProperty", "Anchor"})
public enum TransformOrigin {
    /**
     * Keep the current pivot unchanged; coordinates are managed by user code or a separate animation.
     */
    CUSTOM(Float.NaN, Float.NaN),
    /**
     * Top-left corner.
     */
    LEFT_TOP(0.0f, 0.0f),
    /**
     * Center of the top edge.
     */
    TOP(0.5f, 0.0f),
    /**
     * Top-right corner.
     */
    RIGHT_TOP(1.0f, 0.0f),
    /**
     * Center of the left edge.
     */
    LEFT_CENTER(0.0f, 0.5f),
    /**
     * Center of the widget.
     */
    CENTER(0.5f, 0.5f),
    /**
     * Center of the right edge.
     */
    RIGHT_CENTER(1.0f, 0.5f),
    /**
     * Bottom-left corner.
     */
    LEFT_BOTTOM(0.0f, 1.0f),
    /**
     * Center of the bottom edge.
     */
    BOTTOM(0.5f, 1.0f),
    /**
     * Bottom-right corner.
     */
    RIGHT_BOTTOM(1.0f, 1.0f);

    private final float relativeX;
    private final float relativeY;

    TransformOrigin(float relativeX, float relativeY) {
        this.relativeX = relativeX;
        this.relativeY = relativeY;
    }

    /**
     * Returns the relative X pivot position.
     *
     * @return 0..1 for preset origins, or {@link Float#NaN} for {@link #CUSTOM}
     */
    public float relativeX() {
        return relativeX;
    }

    /**
     * Returns the relative Y pivot position.
     *
     * @return 0..1 for preset origins, or {@link Float#NaN} for {@link #CUSTOM}
     */
    public float relativeY() {
        return relativeY;
    }

    /**
     * Checks whether this origin leaves the current custom pivot untouched without automatic recalculation.
     *
     * @return {@code true} only for {@link #CUSTOM}
     */
    public boolean custom() {
        return this == CUSTOM;
    }
}