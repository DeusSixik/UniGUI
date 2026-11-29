package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Immutable compatible layout contract used by the original widget helper methods.
 *
 * <p>It remains public and supported for integrations that construct constraints
 * directly. New extended layout code should prefer {@link LayoutStyle} via
 * {@code WidgetBase.layout(style -> ...)}.</p>
 *
 * @param preferredWidth      Preferred width; {@code AUTO} means content-sized.
 * @param preferredHeight     Preferred height; {@code AUTO} means content-sized.
 * @param minWidth            Minimum width, non-negative.
 * @param minHeight           Minimum height, non-negative.
 * @param maxWidth            Maximum width; infinity means unbounded.
 * @param maxHeight           Maximum height; infinity means unbounded.
 * @param margin              Outer margin around the widget.
 * @param horizontalAlignment Horizontal alignment of the widget.
 * @param verticalAlignment   Vertical alignment of the widget.
 * @param grow                Expansion weight of the widget along the parent's main axis.
 */
@AiDoc(
        summary = "Immutable legacy layout constraint contract retained for backward compatibility.",
        purpose = "Supports direct constraint construction and legacy widget helpers alongside `LayoutStyle`.",
        useWhen = "Interoperating with legacy constraint APIs; prefer `LayoutStyle` for new widget configuration.",
        criticalRules = {
                "`AUTO` is `Float.NaN` for preferred dimensions; check with `LayoutConstraints.isAuto(value)`.",
                "Negative or non-finite min/grow values are clamped to `0`; `maxWidth`/`maxHeight` are at least their corresponding min and default to `POSITIVE_INFINITY` when non-finite."
        },
        related = {"LayoutStyle", "LayoutStyleLegacyAdapter", "LayoutSize", "Alignment"})
public record LayoutConstraints(float preferredWidth, float preferredHeight, float minWidth, float minHeight,
                                float maxWidth, float maxHeight, EdgeInsets margin, Alignment horizontalAlignment,
                                Alignment verticalAlignment, float grow) {
    /**
     * {@code AUTO} marker: sized by content or parent constraints.
     */
    public static final float AUTO = Float.NaN;
    /**
     * Default constraints: {@code auto} sizes, zero margins, {@code STRETCH} alignment.
     */
    public static final LayoutConstraints DEFAULT = new LayoutConstraints(
            AUTO, AUTO,
            0.0f, 0.0f,
            Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
            EdgeInsets.ZERO,
            Alignment.STRETCH, Alignment.STRETCH,
            0.0f);

    /**
     * Creates constraints with the given dimensions, margins, alignments, and grow weight.
     */
    public LayoutConstraints(float preferredWidth, float preferredHeight,
                             float minWidth, float minHeight,
                             float maxWidth, float maxHeight,
                             EdgeInsets margin,
                             Alignment horizontalAlignment, Alignment verticalAlignment,
                             float grow) {
        this.preferredWidth = sanitizeAuto(preferredWidth);
        this.preferredHeight = sanitizeAuto(preferredHeight);
        this.minWidth = sanitizeMin(minWidth);
        this.minHeight = sanitizeMin(minHeight);
        this.maxWidth = sanitizeMax(maxWidth, this.minWidth);
        this.maxHeight = sanitizeMax(maxHeight, this.minHeight);
        this.margin = margin == null ? EdgeInsets.ZERO : margin;
        this.horizontalAlignment = horizontalAlignment == null ? Alignment.STRETCH : horizontalAlignment;
        this.verticalAlignment = verticalAlignment == null ? Alignment.STRETCH : verticalAlignment;
        this.grow = Float.isFinite(grow) ? Math.max(0.0f, grow) : 0.0f;
    }

    /**
     * Checks whether the value represents {@code AUTO} (content-sized).
     */
    public static boolean isAuto(float value) {
        return Float.isNaN(value);
    }

    /**
     * Normalizes a preferred size: non-finite values become {@code AUTO}, negative values become zero.
     */
    private static float sanitizeAuto(float value) {
        if (Float.isNaN(value)) return AUTO;
        return Float.isFinite(value) ? Math.max(0.0f, value) : AUTO;
    }

    /**
     * Normalizes a minimum size: negative and non-finite values become zero.
     */
    private static float sanitizeMin(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }

    /**
     * Normalizes a maximum size: non-finite means unbounded, never clamped below min.
     */
    private static float sanitizeMax(float value, float min) {
        if (!Float.isFinite(value)) return Float.POSITIVE_INFINITY;
        return Math.max(min, value);
    }

    /**
     * Returns the preferred width.
     */
    @Override
    public float preferredWidth() {
        return preferredWidth;
    }

    /**
     * Returns the preferred height.
     */
    @Override
    public float preferredHeight() {
        return preferredHeight;
    }

    /**
     * Returns the minimum width.
     */
    @Override
    public float minWidth() {
        return minWidth;
    }

    /**
     * Returns the minimum height.
     */
    @Override
    public float minHeight() {
        return minHeight;
    }

    /**
     * Returns the maximum width.
     */
    @Override
    public float maxWidth() {
        return maxWidth;
    }

    /**
     * Returns the maximum height.
     */
    @Override
    public float maxHeight() {
        return maxHeight;
    }

    /**
     * Returns the outer margin.
     */
    @Override
    public EdgeInsets margin() {
        return margin;
    }

    /**
     * Returns the horizontal alignment.
     */
    @Override
    public Alignment horizontalAlignment() {
        return horizontalAlignment;
    }

    /**
     * Returns the vertical alignment.
     */
    @Override
    public Alignment verticalAlignment() {
        return verticalAlignment;
    }

    /**
     * Returns the expansion grow weight.
     */
    @Override
    public float grow() {
        return grow;
    }

    /**
     * Returns a copy with a new preferred size.
     */
    public LayoutConstraints preferredSize(float width, float height) {
        return new LayoutConstraints(width, height, minWidth, minHeight, maxWidth, maxHeight, margin, horizontalAlignment, verticalAlignment, grow);
    }

    /**
     * Returns a copy with a new minimum size.
     */
    public LayoutConstraints minSize(float width, float height) {
        return new LayoutConstraints(preferredWidth, preferredHeight, width, height, maxWidth, maxHeight, margin, horizontalAlignment, verticalAlignment, grow);
    }

    /**
     * Returns a copy with a new maximum size.
     */
    public LayoutConstraints maxSize(float width, float height) {
        return new LayoutConstraints(preferredWidth, preferredHeight, minWidth, minHeight, width, height, margin, horizontalAlignment, verticalAlignment, grow);
    }

    /**
     * Returns a copy with a new outer margin.
     */
    public LayoutConstraints margin(EdgeInsets margin) {
        return new LayoutConstraints(preferredWidth, preferredHeight, minWidth, minHeight, maxWidth, maxHeight, margin, horizontalAlignment, verticalAlignment, grow);
    }

    /**
     * Returns a copy with new alignment along both axes.
     */
    public LayoutConstraints align(Alignment horizontal, Alignment vertical) {
        return new LayoutConstraints(preferredWidth, preferredHeight, minWidth, minHeight, maxWidth, maxHeight, margin, horizontal, vertical, grow);
    }

    /**
     * Returns a copy with a new grow weight.
     */
    public LayoutConstraints grow(float grow) {
        return new LayoutConstraints(preferredWidth, preferredHeight, minWidth, minHeight, maxWidth, maxHeight, margin, horizontalAlignment, verticalAlignment, grow);
    }
}
