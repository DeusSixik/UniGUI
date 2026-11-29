package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * A single layout atom inside {@link RichText}.
 *
 * <p>A span can be a regular text run ({@link TextRun}) or an indivisible inline content item
 * ({@link InlineContentSpan}). The text engine iterates over the span list left to right,
 * measuring each atom and preserving fallback text for debugging, clipboard, search, and
 * serialization.</p>
 *
 * @see RichText#spans()
 */
@AiDoc(
        summary = "Base interface for atoms in a RichText stream (TextRun or InlineContentSpan).",
        purpose = "Unifies text runs and non-text inline items into a single layout sequence.",
        useWhen = {"Iterating over all atoms in a RichText via RichText#spans()."},
        related = {"RichText", "TextRun", "InlineContentSpan"}
)
public interface RichTextSpan {
    /**
     * Plain-text representation of this span.
     *
     * @return text used outside the rich-render path
     */
    String fallbackText();

    /**
     * @return {@code true} if the span should not participate in layout or rendering
     */
    default boolean isEmpty() {
        return fallbackText().isEmpty();
    }
}
