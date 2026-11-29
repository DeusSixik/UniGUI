package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.Locale;

/**
 * Dimensions of inline content parsed from a string marker.
 *
 * <p>Syntax of the suffix after {@code @} in a {@code {type:argument@size}} marker:</p>
 * <ul>
 *     <li>{@code 16} — 16×16 UI-pixel square;</li>
 *     <li>{@code 16x8} (or {@code 16×8}) — 16×8 UI pixels;</li>
 *     <li>{@code 1.5em} — square of 1.5× the text size;</li>
 *     <li>{@code 2x1em} — 2×1 of the text size.</li>
 * </ul>
 *
 * @param width  width in pixels or em
 * @param height height in pixels or em
 * @param em     {@code true} if the values are relative to the text size
 */
@AiDoc(
        summary = "Width/height of inline content parsed from a marker suffix, either in UI pixels or in em.",
        purpose = "Lets marker handlers create spans that are fixed-size or follow the surrounding text size.",
        useWhen = {"Implementing an InlineMarkerHandler that needs the marker's @size suffix."},
        related = {"InlineMarkers", "InlineMarkerHandler", "InlineContentSpan"}
)
public record InlineSize(float width, float height, boolean em) {
    /**
     * Default size: a 1em square matching the current text size.
     */
    public static final InlineSize DEFAULT = new InlineSize(1.0f, 1.0f, true);

    public InlineSize {
        width = Float.isFinite(width) ? Math.max(0.0f, width) : 0.0f;
        height = Float.isFinite(height) ? Math.max(0.0f, height) : 0.0f;
    }

    /**
     * @param width  width in UI pixels
     * @param height height in UI pixels
     * @return absolute pixel size
     */
    public static InlineSize pixels(float width, float height) {
        return new InlineSize(width, height, false);
    }

    /**
     * @param width  width in em
     * @param height height in em
     * @return size that scales with the text size
     */
    public static InlineSize ems(float width, float height) {
        return new InlineSize(width, height, true);
    }

    /**
     * Parses a marker size suffix.
     *
     * @param value string such as {@code 16}, {@code 16x8}, {@code 1.5em}, {@code 2x1em}
     * @return parsed size, or {@code null} if the string is not a valid positive size
     */
    public static InlineSize parse(String value) {
        if (value == null) return null;
        String normalized = value.trim().toLowerCase(Locale.ROOT).replace('×', 'x');
        if (normalized.isEmpty()) return null;
        boolean em = normalized.endsWith("em");
        if (em) normalized = normalized.substring(0, normalized.length() - 2).trim();
        int separator = normalized.indexOf('x');
        try {
            float width;
            float height;
            if (separator < 0) {
                width = height = Float.parseFloat(normalized);
            } else {
                width = Float.parseFloat(normalized.substring(0, separator).trim());
                height = Float.parseFloat(normalized.substring(separator + 1).trim());
            }
            if (!(Float.isFinite(width) && width > 0.0f && Float.isFinite(height) && height > 0.0f)) return null;
            return new InlineSize(width, height, em);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String format(float value) {
        return value == Math.rint(value) ? Integer.toString((int) value) : Float.toString(value);
    }

    /**
     * Pixel width at the specified text size.
     *
     * @param pixelSize text size
     * @return width in UI pixels
     */
    public float pixelWidth(float pixelSize) {
        return em ? width * pixelSize : width;
    }

    /**
     * Pixel height at the specified text size.
     *
     * @param pixelSize text size
     * @return height in UI pixels
     */
    public float pixelHeight(float pixelSize) {
        return em ? height * pixelSize : height;
    }

    @Override
    public String toString() {
        String body = width == height ? format(width) : format(width) + "x" + format(height);
        return em ? body + "em" : body;
    }
}
