package dev.sixik.unigui.api.widget.visual;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

/**
 * Fill type of a widget surface.
 *
 * <p>Replaces the legacy implicit logic where texture or color presence was inferred from nullable
 * fields in {@code BoxState}. The background source is now selected explicitly and can be switched
 * via style ({@code background.kind}), code, or XML:</p>
 *
 * <ul>
 *     <li>{@link #NONE} — no background is drawn, only border and content;</li>
 *     <li>{@link #COLOR} — flat solid color fill;</li>
 *     <li>{@link #TEXTURE} — textured fill with tint and fit mode;</li>
 *     <li>{@link #SHADER} — procedural shader background.</li>
 * </ul>
 */
@AiDoc(
        summary = "Explicit surface background fill mode (NONE, COLOR, TEXTURE, SHADER).",
        purpose = "Replaces implicit null-field guessing in Surface rendering and allows switching background types cleanly via styles or XML.",
        useWhen = {"Configuring Surface#backgroundKind or parsing background.kind style attributes."},
        related = {"Surface"}
)
@WikiPage(
        title = "BackgroundKind",
        slug = "background-kind",
        category = "<key:widget.base.category>",
        summary = "<key:background.kind.summary>",
        order = 60)
@WikiSection(title = "<key:background.kind.section.overview.title>", markdown = "<key:background.kind.section.overview.body>", order = 10)
@WikiLink(label = "Surface", target = "page:surface")
@WikiLink(label = "SurfaceWidget", target = "page:surface-widget")
public enum BackgroundKind {
    NONE,
    COLOR,
    TEXTURE,
    SHADER;

    /**
     * Parses a kind from a style/XML string.
     *
     * @param value string such as {@code "color"}, {@code "texture"}, {@code "shader"}, or {@code "none"}
     * @return parsed kind, or {@code null} if the string is empty
     */
    public static BackgroundKind parse(String value) {
        if (value == null) return null;
        String normalized = value.trim().toLowerCase();
        if (normalized.isEmpty() || normalized.equals("null")) return null;
        return switch (normalized) {
            case "none" -> NONE;
            case "color", "fill", "solid" -> COLOR;
            case "texture", "image" -> TEXTURE;
            case "shader" -> SHADER;
            default -> throw new IllegalArgumentException("Unknown background kind '" + value + "'");
        };
    }
}
