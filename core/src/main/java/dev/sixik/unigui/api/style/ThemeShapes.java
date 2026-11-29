package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Immutable group of geometric visual tokens for a theme.
 */
@AiDoc(
        summary = "Immutable group of corner radius and border width design tokens.",
        purpose = "Provides standardized geometry tokens (`radiusSm`, `radiusMd`, `radiusLg`, `borderWidth`) inside `ThemeTokens`.",
        useWhen = "Configure or read shared corner radii and border thickness for a `ThemeTokens` snapshot.",
        criticalRules = {
                "All shape values must be finite and non-negative.",
                "Use `toBuilder()` to derive a modified copy without mutating existing snapshots."
        },
        related = {"ThemeTokens", "ThemeColors", "ThemeSpacing", "ThemeTypography"})
public final class ThemeShapes {
    private final float radiusSm;
    private final float radiusMd;
    private final float radiusLg;
    private final float borderWidth;

    private ThemeShapes(Builder builder) {
        radiusSm = nonNegative(builder.radiusSm, "radiusSm");
        radiusMd = nonNegative(builder.radiusMd, "radiusMd");
        radiusLg = nonNegative(builder.radiusLg, "radiusLg");
        borderWidth = nonNegative(builder.borderWidth, "borderWidth");
    }

    /**
     * @return builder initialized with default shape values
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
     * @return builder initialized with this group's values
     */
    public Builder toBuilder() {
        return new Builder().radiusSm(radiusSm).radiusMd(radiusMd).radiusLg(radiusLg).borderWidth(borderWidth);
    }

    /**
     * @return small corner radius
     */
    public float radiusSm() {
        return radiusSm;
    }

    /**
     * @return medium (default) corner radius
     */
    public float radiusMd() {
        return radiusMd;
    }

    /**
     * @return large corner radius
     */
    public float radiusLg() {
        return radiusLg;
    }

    /**
     * @return default border width
     */
    public float borderWidth() {
        return borderWidth;
    }

    /**
     * Mutable builder for geometric tokens prior to publishing an immutable snapshot.
     */
    public static final class Builder {
        private float radiusSm = 3.0f;
        private float radiusMd = 5.0f;
        private float radiusLg = 10.0f;
        private float borderWidth = 1.0f;

        /**
         * Sets the small corner radius.
         */
        public Builder radiusSm(float value) {
            radiusSm = value;
            return this;
        }

        /**
         * Sets the medium corner radius.
         */
        public Builder radiusMd(float value) {
            radiusMd = value;
            return this;
        }

        /**
         * Sets the large corner radius.
         */
        public Builder radiusLg(float value) {
            radiusLg = value;
            return this;
        }

        /**
         * Sets the border width.
         */
        public Builder borderWidth(float value) {
            borderWidth = value;
            return this;
        }

        /**
         * @return immutable shape token group
         */
        public ThemeShapes build() {
            return new ThemeShapes(this);
        }
    }
}
