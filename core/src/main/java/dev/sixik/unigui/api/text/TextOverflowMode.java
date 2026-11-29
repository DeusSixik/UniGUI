package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiExample;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

/**
 * Behavior of a text widget when text does not fit within the available bounds.
 *
 * <p>This enum describes visual overflow only. Text measurement and fallback plain text remain
 * unchanged, while the renderer chooses whether to allow overflow, clip, shrink, or enable
 * dynamic scrolling on hover.</p>
 */
@AiDoc(
        summary = "Enumeration configuring visual clipping, truncation, shrinking, or marquee scrolling when text exceeds available bounds.",
        purpose = "Dictates how renderers handle overflowing text lines in widgets without changing underlying layout measurements or plain text contents.",
        useWhen = {
                "Configuring text overflow handling on LabelWidget, ButtonWidget, or custom text renderers.",
                "Selecting ellipsis truncation (...) or hover-triggered marquee scrolling for constrained UI space."
        },
        criticalRules = {
                "ELLIPSIS mode applies strictly to single-line text; for multi-line wrapped text it falls back to CLIP.",
                "Overflow settings affect visual rendering only; layout bounding boxes and text measurements remain unmodified."
        },
        related = {"RichText", "TextEngine"}
)
@WikiPage(
        title = "<key:text.overflow.mode.title>",
        slug = "text-overflow-mode",
        category = "<key:text.overflow.mode.category>",
        summary = "<key:text.overflow.mode.summary>",
        order = 20)
@WikiSection(
        title = "<key:text.overflow.mode.section.overview.title>",
        markdown = "<key:text.overflow.mode.section.overview.body>",
        order = 10)
@WikiSection(
        title = "<key:text.overflow.mode.section.modes.title>",
        markdown = "<key:text.overflow.mode.section.modes.body>",
        order = 20)
@WikiExample(
        title = "<key:text.overflow.mode.example.ellipsis.title>",
        code = "<key:text.overflow.mode.example.ellipsis.code>",
        order = 10)
@WikiExample(
        title = "<key:text.overflow.mode.example.marquee.title>",
        code = "<key:text.overflow.mode.example.marquee.code>",
        order = 20)
public enum TextOverflowMode {
    /**
     * Text is drawn in full and may extend beyond the widget bounds.
     */
    VISIBLE,

    /**
     * Text is clipped to the widget's clip/scissor region.
     */
    CLIP,

    /**
     * Single-line text is truncated and ends with an ellipsis {@code ...}, as in the Unity editor.
     *
     * <p>One more character is removed than strictly needed for plain clipping, and the freed space
     * is occupied by {@code ...}; the resulting string always fits within the available width. For
     * line-wrapped text this mode behaves like {@link #CLIP}.</p>
     */
    ELLIPSIS,

    /**
     * The renderer attempts to shrink the text so it fits within the available width.
     */
    SHRINK_TO_FIT,

    /**
     * Text is clipped at rest and scrolls horizontally while hovered.
     */
    MARQUEE_ON_HOVER
}