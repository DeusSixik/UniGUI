package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Immutable group of typography visual tokens for a theme.
 */
@AiDoc(
        summary = "Immutable group of font size and weight design tokens.",
        purpose = "Provides standardized typography tokens (`bodySize`, `smallSize`, `titleSize`, `bodyWeight`) inside `ThemeTokens`.",
        useWhen = "Configure or read shared text sizes and body font weight for a `ThemeTokens` snapshot.",
        criticalRules = {
                "Font sizes must be finite and strictly positive; `bodyWeight` must be between 100 and 900.",
                "Use `toBuilder()` to derive a modified copy without mutating existing snapshots."
        },
        related = {"ThemeTokens", "ThemeColors", "ThemeShapes", "ThemeSpacing"})
public final class ThemeTypography {
    private final float bodySize;
    private final float smallSize;
    private final float titleSize;
    private final int bodyWeight;

    private ThemeTypography(Builder builder) {
        bodySize = positive(builder.bodySize, "bodySize");
        smallSize = positive(builder.smallSize, "smallSize");
        titleSize = positive(builder.titleSize, "titleSize");
        bodyWeight = builder.bodyWeight;
        if (bodyWeight < 100 || bodyWeight > 900) {
            throw new IllegalArgumentException("bodyWeight must be between 100 and 900");
        }
    }

    /**
     * @return builder initialized with default typography values
     */
    public static Builder builder() {
        return new Builder();
    }

    private static float positive(float value, String name) {
        if (!Float.isFinite(value) || value <= 0.0f) {
            throw new IllegalArgumentException(name + " must be finite and positive");
        }
        return value;
    }

    /**
     * @return primary body text size
     */
    public float bodySize() {
        return bodySize;
    }

    /**
     * @return secondary/small text size
     */
    public float smallSize() {
        return smallSize;
    }

    /**
     * @return title text size
     */
    public float titleSize() {
        return titleSize;
    }

    /**
     * @return primary body font weight
     */
    public int bodyWeight() {
        return bodyWeight;
    }

    /**
     * @return builder initialized with this group's values
     */
    public Builder toBuilder() {
        return new Builder().bodySize(bodySize).smallSize(smallSize).titleSize(titleSize).bodyWeight(bodyWeight);
    }

    /**
     * Mutable builder for typography tokens prior to publishing an immutable snapshot.
     */
    public static final class Builder {
        private float bodySize = 14.0f;
        private float smallSize = 12.0f;
        private float titleSize = 18.0f;
        private int bodyWeight = 400;

        /**
         * Sets the primary body text size.
         */
        public Builder bodySize(float value) {
            bodySize = value;
            return this;
        }

        /**
         * Sets the secondary/small text size.
         */
        public Builder smallSize(float value) {
            smallSize = value;
            return this;
        }

        /**
         * Sets the title text size.
         */
        public Builder titleSize(float value) {
            titleSize = value;
            return this;
        }

        /**
         * Sets the primary body font weight.
         */
        public Builder bodyWeight(int value) {
            bodyWeight = value;
            return this;
        }

        /**
         * @return immutable typography token group
         */
        public ThemeTypography build() {
            return new ThemeTypography(this);
        }
    }
}
