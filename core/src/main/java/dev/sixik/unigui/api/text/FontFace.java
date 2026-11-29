package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Backend-independent handle of a single font face.
 *
 * <p>A face describes font data and provides metrics for a requested pixel size. Ownership of the
 * GPU atlas, glyph cache, and backend texture resources remains inside the renderer or text engine:
 * the public API must not leak those implementation details.</p>
 *
 * @see FontRegistry
 * @see FontMetrics
 */
@AiDoc(
        summary = "Font face abstraction providing glyph rasterization and typographic metrics (ascent, descent, line height).",
        purpose = "Decouples text rendering and layout from underlying graphics APIs or desktop font systems.",
        useWhen = {"Measuring text bounds or configuring custom fonts for RichText and TextRun."},
        related = {"FontMetrics", "FontRegistry", "RichText", "TextEngine"}
)
public interface FontFace {
    /**
     * Returns the stable font identifier.
     *
     * @return the id under which this face is registered in {@link FontRegistry}
     */
    String id();

    /**
     * Returns the font metrics for the specified size.
     *
     * @param pixelSize text size in logical UI pixels
     * @return ascent/descent/line-height metrics for the given size
     */
    FontMetrics metrics(float pixelSize);

    /**
     * Measures the horizontal advance of a single Unicode code point.
     *
     * <p>Accepts a code point rather than a Java {@code char} so that surrogate pairs and emoji-like
     * characters do not break cursor/selection math.</p>
     *
     * @param codePoint Unicode code point
     * @param pixelSize text size in logical UI pixels
     * @return horizontal advance of the glyph
     */
    float advance(int codePoint, float pixelSize);
}