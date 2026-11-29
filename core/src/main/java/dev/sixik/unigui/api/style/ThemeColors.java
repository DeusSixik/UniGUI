package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.ColorView;

import java.util.Objects;

/**
 * Immutable group of color design tokens for a theme.
 *
 * <p>Colors are stored as component snapshots of {@link ColorView}; mutating a passed-in
 * color instance after building cannot alter an existing group.</p>
 */
@AiDoc(
        summary = "Immutable palette of semantic surface, border, text, accent, and status color tokens.",
        purpose = "Stores snapshotted `ColorView` tokens used by `ThemeTokens` to populate default widget state colors.",
        useWhen = "Customize or inspect theme palette colors inside `ThemeTokens`.",
        criticalRules = {
                "All color tokens are defensively copied as immutable RGBA snapshots on `build()`.",
                "None of the color tokens may be null; use `toBuilder()` to derive a modified palette."
        },
        related = {"ThemeTokens", "ThemeShapes", "ThemeSpacing", "ThemeTypography", "ColorView"})
public final class ThemeColors {
    private final ColorView surface;
    private final ColorView surfaceHover;
    private final ColorView surfacePressed;
    private final ColorView surfaceSelected;
    private final ColorView surfaceDisabled;
    private final ColorView border;
    private final ColorView borderStrong;
    private final ColorView borderDisabled;
    private final ColorView textPrimary;
    private final ColorView textSecondary;
    private final ColorView textMuted;
    private final ColorView textOnAccent;
    private final ColorView accent;
    private final ColorView accentHover;
    private final ColorView accentDim;
    private final ColorView success;

    private ThemeColors(Builder builder) {
        surface = copy(builder.surface);
        surfaceHover = copy(builder.surfaceHover);
        surfacePressed = copy(builder.surfacePressed);
        surfaceSelected = copy(builder.surfaceSelected);
        surfaceDisabled = copy(builder.surfaceDisabled);
        border = copy(builder.border);
        borderStrong = copy(builder.borderStrong);
        borderDisabled = copy(builder.borderDisabled);
        textPrimary = copy(builder.textPrimary);
        textSecondary = copy(builder.textSecondary);
        textMuted = copy(builder.textMuted);
        textOnAccent = copy(builder.textOnAccent);
        accent = copy(builder.accent);
        accentHover = copy(builder.accentHover);
        accentDim = copy(builder.accentDim);
        success = copy(builder.success);
    }

    /**
     * @return builder initialized with neutral dark default colors
     */
    public static Builder builder() {
        return new Builder();
    }

    private static ColorView copy(ColorView value) {
        Objects.requireNonNull(value, "color token");
        return new ImmutableColor(value.r(), value.g(), value.b(), value.a());
    }

    /**
     * @return builder initialized with this group's values
     */
    public Builder toBuilder() {
        return new Builder(this);
    }

    /**
     * @return base surface color
     */
    public ColorView surface() {
        return surface;
    }

    /**
     * @return hovered surface color
     */
    public ColorView surfaceHover() {
        return surfaceHover;
    }

    /**
     * @return pressed surface color
     */
    public ColorView surfacePressed() {
        return surfacePressed;
    }

    /**
     * @return selected surface color
     */
    public ColorView surfaceSelected() {
        return surfaceSelected;
    }

    /**
     * @return disabled surface color
     */
    public ColorView surfaceDisabled() {
        return surfaceDisabled;
    }

    /**
     * @return default border color
     */
    public ColorView border() {
        return border;
    }

    /**
     * @return emphasized border color
     */
    public ColorView borderStrong() {
        return borderStrong;
    }

    /**
     * @return disabled border color
     */
    public ColorView borderDisabled() {
        return borderDisabled;
    }

    /**
     * @return primary text color
     */
    public ColorView textPrimary() {
        return textPrimary;
    }

    /**
     * @return secondary text color
     */
    public ColorView textSecondary() {
        return textSecondary;
    }

    /**
     * @return muted text color
     */
    public ColorView textMuted() {
        return textMuted;
    }

    /**
     * @return text color placed on top of the accent surface
     */
    public ColorView textOnAccent() {
        return textOnAccent;
    }

    /**
     * @return primary accent color
     */
    public ColorView accent() {
        return accent;
    }

    /**
     * @return hovered accent color
     */
    public ColorView accentHover() {
        return accentHover;
    }

    /**
     * @return dimmed accent color
     */
    public ColorView accentDim() {
        return accentDim;
    }

    /**
     * @return success state color
     */
    public ColorView success() {
        return success;
    }

    /**
     * Mutable builder for color tokens prior to publishing an immutable snapshot.
     */
    public static final class Builder {
        private ColorView surface = color(0x1B, 0x1F, 0x26, 235);
        private ColorView surfaceHover = color(0x2A, 0x30, 0x3B, 255);
        private ColorView surfacePressed = color(0x6B, 0x4A, 0x2C, 255);
        private ColorView surfaceSelected = color(0xC9, 0x8A, 0x4B, 255);
        private ColorView surfaceDisabled = color(0x17, 0x1A, 0x20, 185);
        private ColorView border = color(0x33, 0x3A, 0x48, 255);
        private ColorView borderStrong = color(0x45, 0x4E, 0x60, 255);
        private ColorView borderDisabled = color(0x25, 0x2A, 0x34, 205);
        private ColorView textPrimary = color(0xE8, 0xEA, 0xEE, 255);
        private ColorView textSecondary = color(0x9A, 0xA2, 0xB1, 255);
        private ColorView textMuted = color(0x5C, 0x65, 0x77, 225);
        private ColorView textOnAccent = color(0x20, 0x12, 0x06, 255);
        private ColorView accent = color(0xC9, 0x8A, 0x4B, 255);
        private ColorView accentHover = color(0xE0, 0xA6, 0x68, 255);
        private ColorView accentDim = color(0x6B, 0x4A, 0x2C, 255);
        private ColorView success = color(0x5F, 0xAE, 0x7A, 255);

        private Builder() {
        }

        private Builder(ThemeColors source) {
            surface = source.surface;
            surfaceHover = source.surfaceHover;
            surfacePressed = source.surfacePressed;
            surfaceSelected = source.surfaceSelected;
            surfaceDisabled = source.surfaceDisabled;
            border = source.border;
            borderStrong = source.borderStrong;
            borderDisabled = source.borderDisabled;
            textPrimary = source.textPrimary;
            textSecondary = source.textSecondary;
            textMuted = source.textMuted;
            textOnAccent = source.textOnAccent;
            accent = source.accent;
            accentHover = source.accentHover;
            accentDim = source.accentDim;
            success = source.success;
        }

        private static ColorView require(ColorView value) {
            return Objects.requireNonNull(value, "color token");
        }

        private static ColorView color(int r, int g, int b, int a) {
            return new ImmutableColor(r / 255.0f, g / 255.0f, b / 255.0f, a / 255.0f);
        }

        /**
         * Sets the base surface color.
         */
        public Builder surface(ColorView value) {
            surface = require(value);
            return this;
        }

        /**
         * Sets the hovered surface color.
         */
        public Builder surfaceHover(ColorView value) {
            surfaceHover = require(value);
            return this;
        }

        /**
         * Sets the pressed surface color.
         */
        public Builder surfacePressed(ColorView value) {
            surfacePressed = require(value);
            return this;
        }

        /**
         * Sets the selected surface color.
         */
        public Builder surfaceSelected(ColorView value) {
            surfaceSelected = require(value);
            return this;
        }

        /**
         * Sets the disabled surface color.
         */
        public Builder surfaceDisabled(ColorView value) {
            surfaceDisabled = require(value);
            return this;
        }

        /**
         * Sets the default border color.
         */
        public Builder border(ColorView value) {
            border = require(value);
            return this;
        }

        /**
         * Sets the emphasized border color.
         */
        public Builder borderStrong(ColorView value) {
            borderStrong = require(value);
            return this;
        }

        /**
         * Sets the disabled border color.
         */
        public Builder borderDisabled(ColorView value) {
            borderDisabled = require(value);
            return this;
        }

        /**
         * Sets the primary text color.
         */
        public Builder textPrimary(ColorView value) {
            textPrimary = require(value);
            return this;
        }

        /**
         * Sets the secondary text color.
         */
        public Builder textSecondary(ColorView value) {
            textSecondary = require(value);
            return this;
        }

        /**
         * Sets the muted text color.
         */
        public Builder textMuted(ColorView value) {
            textMuted = require(value);
            return this;
        }

        /**
         * Sets the text color placed on top of the accent surface.
         */
        public Builder textOnAccent(ColorView value) {
            textOnAccent = require(value);
            return this;
        }

        /**
         * Sets the primary accent color.
         */
        public Builder accent(ColorView value) {
            accent = require(value);
            return this;
        }

        /**
         * Sets the hovered accent color.
         */
        public Builder accentHover(ColorView value) {
            accentHover = require(value);
            return this;
        }

        /**
         * Sets the dimmed accent color.
         */
        public Builder accentDim(ColorView value) {
            accentDim = require(value);
            return this;
        }

        /**
         * Sets the success state color.
         */
        public Builder success(ColorView value) {
            success = require(value);
            return this;
        }

        /**
         * @return immutable color token group
         */
        public ThemeColors build() {
            return new ThemeColors(this);
        }
    }

    private record ImmutableColor(float r, float g, float b, float a) implements ColorView {
    }
}
