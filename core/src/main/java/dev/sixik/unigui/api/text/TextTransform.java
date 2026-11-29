package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Simple transformation operation applied to a {@link TextRun} prior to layout and rendering.
 *
 * <p>The transform is stored in the run as data so that RichText remains serializable and suitable
 * for inspector/editor scenarios. More complex effects belong in the style/render layer rather
 * than inside this enum.</p>
 *
 * <p>The transform is applied immediately in the {@link TextRun} constructor: {@link TextRun#text()}
 * already holds the transformed text, and the original un-transformed string is not retained.</p>
 */
@AiDoc(
        summary = "Case transformation rules applied to text runs (NONE, UPPERCASE).",
        purpose = "Transforms run text eagerly when the TextRun is created; TextRun.text() holds the transformed string.",
        useWhen = {"Applying uppercase or capitalization styles to buttons or headers."},
        related = {"TextRun", "RichText"}
)
public enum TextTransform {
    /**
     * Leaves the text unchanged.
     */
    NONE,

    /**
     * Converts the text to uppercase using locale-independent rules.
     */
    UPPERCASE
}