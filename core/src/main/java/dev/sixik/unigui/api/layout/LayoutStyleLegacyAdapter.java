package dev.sixik.unigui.api.layout;

/**
 * Compatibility adapter between the current {@link LayoutStyle} API and the immutable
 * legacy {@link LayoutConstraints} contract.
 *
 * <p>This class isolates legacy format conversion rules from the primary style API.
 * New code should configure {@link LayoutStyle} directly.</p>
 */
public final class LayoutStyleLegacyAdapter {
    private LayoutStyleLegacyAdapter() {
    }

    /**
     * Creates a mutable style from legacy constraints.
     *
     * @param constraints legacy constraints or {@code null}
     * @return new style populated with the converted values
     */
    public static LayoutStyle fromConstraints(LayoutConstraints constraints) {
        LayoutConstraints source = constraints == null ? LayoutConstraints.DEFAULT : constraints;
        LayoutStyle style = new LayoutStyle()
                .width(source.preferredWidth())
                .height(source.preferredHeight())
                .minWidth(source.minWidth())
                .minHeight(source.minHeight())
                .maxWidth(source.maxWidth())
                .maxHeight(source.maxHeight())
                .margin(source.margin())
                .flexGrow(source.grow())
                .flexShrink(source.grow() > 0.0f ? 1.0f : 0.0f);
        style.setLegacyAlignmentInternal(source.horizontalAlignment(), source.verticalAlignment());
        return style;
    }

    /**
     * Converts the current style to legacy constraints.
     *
     * <p>Percentage values cannot be represented in legacy {@code LayoutConstraints};
     * the corresponding value from {@code fallback} is preserved instead.</p>
     *
     * @param style    current style or {@code null}
     * @param fallback values for fields absent from the legacy contract
     * @return legacy constraints
     */
    public static LayoutConstraints toConstraints(LayoutStyle style, LayoutConstraints fallback) {
        LayoutStyle sourceStyle = style == null ? new LayoutStyle() : style;
        LayoutConstraints source = fallback == null ? LayoutConstraints.DEFAULT : fallback;
        float preferredWidth = legacyPreferred(sourceStyle.width(), source.preferredWidth());
        float preferredHeight = legacyPreferred(sourceStyle.height(), source.preferredHeight());
        float resolvedMinWidth = legacyMinimum(sourceStyle.minWidth(), source.minWidth());
        float resolvedMinHeight = legacyMinimum(sourceStyle.minHeight(), source.minHeight());
        float resolvedMaxWidth = legacyMaximum(sourceStyle.maxWidth(), source.maxWidth());
        float resolvedMaxHeight = legacyMaximum(sourceStyle.maxHeight(), source.maxHeight());
        return new LayoutConstraints(
                preferredWidth, preferredHeight,
                resolvedMinWidth, resolvedMinHeight,
                resolvedMaxWidth, resolvedMaxHeight,
                sourceStyle.margin(),
                sourceStyle.legacyHorizontalAlignmentInternal(),
                sourceStyle.legacyVerticalAlignmentInternal(),
                sourceStyle.flexGrow());
    }

    private static float legacyPreferred(SizeValue value, float fallback) {
        return value.isAuto() ? LayoutConstraints.AUTO : value.isPixels() ? value.value() : fallback;
    }

    private static float legacyMinimum(SizeValue value, float fallback) {
        return value.isAuto() ? 0.0f : value.isPixels() ? value.value() : fallback;
    }

    private static float legacyMaximum(SizeValue value, float fallback) {
        return value.isAuto() ? Float.POSITIVE_INFINITY : value.isPixels() ? value.value() : fallback;
    }
}
