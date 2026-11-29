package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Vertical alignment of atomic inline content within a line of text.
 *
 * <p>An inline span is not a child widget: it participates in line measurement as an indivisible
 * character and receives its final bounds only at render time. This alignment determines where
 * those bounds are placed relative to the current line height.</p>
 *
 * @see InlineContentSpan
 * @see InlineContentContext
 */
@AiDoc(
        summary = "Vertical alignment mode for inline content spans relative to text line height.",
        purpose = "Controls whether inline icons align to line TOP, CENTER, BOTTOM, or BASELINE.",
        useWhen = {"Configuring vertical alignment of inline content in RichText."},
        related = {"InlineContentSpan", "TextEngine"}
)
public enum InlineContentAlignment {
    /**
     * Centers inline content vertically within the line height.
     */
    CENTER,

    /**
     * Aligns inline content to the top edge of the line.
     */
    TEXT_TOP,

    /**
     * Aligns inline content to the bottom edge of the line.
     */
    TEXT_BOTTOM,

    /**
     * Places the bottom edge of the inline content on the baseline of adjacent text, like a regular glyph.
     * If the line contains no text runs, behaves like {@link #CENTER}.
     */
    BASELINE
}
