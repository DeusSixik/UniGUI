package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Immutable font metrics for a single requested pixel size.
 *
 * <p>All values are expressed in logical UI pixels. The constructor normalizes invalid values
 * to {@code 0.0f} so that text layout never receives NaN/Infinity from a backend font parser.</p>
 *
 * @param ascent     distance from the baseline to the top of the glyph area
 * @param descent    distance from the baseline to the bottom of the glyph area
 * @param lineGap    additional spacing between lines
 * @param lineHeight total line height
 */
@AiDoc(
        summary = "Immutable typographic metrics descriptor (ascent, descent, line gap, line height) for a font face at a given size.",
        purpose = "Used by TextEngine and layout routines to compute vertical text positioning.",
        useWhen = {"Performing vertical text alignment, baseline positioning, or multi-line layout."},
        related = {"FontFace", "TextEngine"}
)
public record FontMetrics(float ascent, float descent, float lineGap, float lineHeight) {
    /**
     * Normalizes metrics into finite, non-negative values.
     */
    public FontMetrics {
        ascent = finiteNonNegative(ascent);
        descent = finiteNonNegative(descent);
        lineGap = finiteNonNegative(lineGap);
        lineHeight = finiteNonNegative(lineHeight);
    }

    private static float finiteNonNegative(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }
}