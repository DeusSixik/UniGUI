package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Immutable group of visual spacing and chrome dimension tokens for a theme.
 */
@AiDoc(
        summary = "Immutable group of control sizing, padding, and gap design tokens.",
        purpose = "Provides standardized spacing tokens (`controlHeight`, `controlPaddingX`, `controlGap`, `popupGap`) inside `ThemeTokens`.",
        useWhen = "Configure or read shared control dimensions and gaps for a `ThemeTokens` snapshot.",
        criticalRules = {
                "All spacing values must be finite and non-negative.",
                "Use `toBuilder()` to derive a modified copy without mutating existing snapshots."
        },
        related = {"ThemeTokens", "ThemeColors", "ThemeShapes", "ThemeTypography"})
public final class ThemeSpacing {
    private final float controlHeight;
    private final float controlPaddingX;
    private final float controlGap;
    private final float popupGap;

    private ThemeSpacing(Builder builder) {
        controlHeight = nonNegative(builder.controlHeight, "controlHeight");
        controlPaddingX = nonNegative(builder.controlPaddingX, "controlPaddingX");
        controlGap = nonNegative(builder.controlGap, "controlGap");
        popupGap = nonNegative(builder.popupGap, "popupGap");
    }

    /**
     * @return builder initialized with default spacing values
     */
    public static Builder builder() {
        return new Builder();
    }

    private static float nonNegative(float value, String name) {
        if (!Float.isFinite(value) || value < 0.0f) {
            throw new IllegalArgumentException(name + " must be finite and non-negative");
        }
        return value;
    }

    /**
     * @return standard control height
     */
    public float controlHeight() {
        return controlHeight;
    }

    /**
     * @return horizontal inner padding of a control
     */
    public float controlPaddingX() {
        return controlPaddingX;
    }

    /**
     * @return gap between visual parts inside a control
     */
    public float controlGap() {
        return controlGap;
    }

    /**
     * @return gap between a control and its popup
     */
    public float popupGap() {
        return popupGap;
    }

    /**
     * @return builder initialized with this group's values
     */
    public Builder toBuilder() {
        return new Builder().controlHeight(controlHeight).controlPaddingX(controlPaddingX)
                .controlGap(controlGap).popupGap(popupGap);
    }

    /**
     * Mutable builder for spacing tokens prior to publishing an immutable snapshot.
     */
    public static final class Builder {
        private float controlHeight = 36.0f;
        private float controlPaddingX = 12.0f;
        private float controlGap = 8.0f;
        private float popupGap = 6.0f;

        /**
         * Sets the standard control height.
         */
        public Builder controlHeight(float value) {
            controlHeight = value;
            return this;
        }

        /**
         * Sets the horizontal inner padding of a control.
         */
        public Builder controlPaddingX(float value) {
            controlPaddingX = value;
            return this;
        }

        /**
         * Sets the gap between visual parts inside a control.
         */
        public Builder controlGap(float value) {
            controlGap = value;
            return this;
        }

        /**
         * Sets the gap between a control and its popup.
         */
        public Builder popupGap(float value) {
            popupGap = value;
            return this;
        }

        /**
         * @return immutable spacing token group
         */
        public ThemeSpacing build() {
            return new ThemeSpacing(this);
        }
    }
}
