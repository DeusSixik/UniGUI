package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.ColorView;

import java.util.Locale;

/**
 * A single styled text run within {@link RichText}.
 *
 * <p>A run stores only the text and style attributes needed by the text engine: font face, size,
 * color tint, brush fill, tracking, and transform. Both color and brush are snapshotted at creation
 * time so immutable rich text does not depend on subsequent mutations of mutable objects.</p>
 *
 * @param text      run text
 * @param font      font face, or {@code null} to let the backend choose its default
 * @param pixelSize text size in UI pixels
 * @param color     color tint for this run, or {@code null} to use the widget paint color
 * @param brush     text fill brush, or {@code null} for regular solid paint/run color
 * @param tracking  дополнительный интервал между глифами в долях размера шрифта
 * @param transform text transform applied before storing the run
 * @param explicitSize сохранять ли размер фрагмента при наследовании стиля виджета
 */
@AiDoc(
        summary = "Homogeneously styled contiguous substring within a RichText instance.",
        purpose = "Combines a text string with font face, pixel size, color, brush, tracking, and text transform.",
        useWhen = {"Inspecting individual styled segments of a RichText model."},
        related = {"RichText", "RichTextSpan", "FontFace", "TextBrush"}
)
public record TextRun(String text, FontFace font, float pixelSize, ColorView color, TextBrush brush,
                      float tracking, TextTransform transform, boolean explicitSize) implements RichTextSpan {

    /** Обычный фрагмент наследует размер текста при применении стиля виджета. */
    public TextRun(String text, FontFace font, float pixelSize, ColorView color, TextBrush brush,
                   float tracking, TextTransform transform) {
        this(text, font, pixelSize, color, brush, tracking, transform, false);
    }
    /**
     * Standard text size for plain widgets and fallback measurements.
     *
     * <p>Equals the native size of the Minecraft font, so default text is drawn at scale 1 and takes
     * exactly as much space as the same text drawn by vanilla.</p>
     */
    public static final float DEFAULT_PIXEL_SIZE = 9.0f;

    /**
     * Normalizes the text run: null text becomes an empty string, pixel size is clamped to at least
     * 1px, tracking is non-negative, and color/brush are stored as immutable snapshots.
     */
    public TextRun {
        text = text == null ? "" : text;
        transform = transform == null ? TextTransform.NONE : transform;
        if (transform == TextTransform.UPPERCASE) {
            text = text.toUpperCase(Locale.ROOT);
        }
        pixelSize = Float.isFinite(pixelSize) ? Math.max(1.0f, pixelSize) : DEFAULT_PIXEL_SIZE;
        tracking = Float.isFinite(tracking) ? Math.max(0.0f, tracking) : 0.0f;
        color = TextBrush.snapshot(color);
        brush = brush == null ? null : brush.copy();
    }

    /**
     * Creates a run without an explicit color, brush, tracking, or transform.
     */
    public TextRun(String text, FontFace font, float pixelSize) {
        this(text, font, pixelSize, null, null, 0.0f, TextTransform.NONE);
    }

    /**
     * Creates a run with a color, without brush, tracking, or transform.
     */
    public TextRun(String text, FontFace font, float pixelSize, ColorView color) {
        this(text, font, pixelSize, color, null, 0.0f, TextTransform.NONE);
    }


    /**
     * Creates a run with a color tint and brush fill.
     */
    public TextRun(String text, FontFace font, float pixelSize, ColorView color, TextBrush brush) {
        this(text, font, pixelSize, color, brush, 0.0f, TextTransform.NONE);
    }

    /**
     * Creates a run with tracking and no transform.
     */
    public TextRun(String text, FontFace font, float pixelSize, ColorView color, float tracking) {
        this(text, font, pixelSize, color, null, tracking, TextTransform.NONE);
    }

    /**
     * Compatibility constructor for the legacy full run API without a brush.
     */
    public TextRun(String text, FontFace font, float pixelSize, ColorView color,
                   float tracking, TextTransform transform) {
        this(text, font, pixelSize, color, null, tracking, transform);
    }

    /** Интервал перед очередным глифом этой строки в логических пикселях. */
    public float trackingAdvance() {
        return tracking * pixelSize;
    }

    @Override
    public String fallbackText() {
        return text;
    }

    /**
     * @return {@code true} if the run contains no text
     */
    @Override
    public boolean isEmpty() {
        return text.isEmpty();
    }

    /**
     * Compares all style properties except the text itself.
     *
     * @param other another run
     * @return {@code true} if the runs can be merged into one without changing appearance
     */
    public boolean hasSameStyle(TextRun other) {
        return other != null
                && font == other.font && explicitSize == other.explicitSize
                && Float.compare(pixelSize, other.pixelSize) == 0
                && Float.compare(tracking, other.tracking) == 0
                && transform == other.transform
                && java.util.Objects.equals(color, other.color)
                && java.util.Objects.equals(brush, other.brush);
    }

    /**
     * @param text new run text
     * @return copy with the same style and new text, or {@code this} if text is unchanged
     */
    public TextRun withText(String text) {
        String normalized = text == null ? "" : text;
        if (normalized.equals(this.text)) return this;
        return new TextRun(normalized, font, pixelSize, color, brush, tracking, transform, explicitSize);
    }

    /**
     * @param font new font face, or {@code null} to let the backend choose its default
     * @return copy with the new font, or {@code this} if the font is unchanged
     */
    public TextRun withFont(FontFace font) {
        if (font == this.font) return this;
        return new TextRun(text, font, pixelSize, color, brush, tracking, transform, explicitSize);
    }

    /**
     * @param pixelSize new text size in UI pixels
     * @return copy with the new size, or {@code this} if the size is unchanged
     */
    public TextRun withPixelSize(float pixelSize) {
        if (Float.compare(pixelSize, this.pixelSize) == 0) return this;
        return new TextRun(text, font, pixelSize, color, brush, tracking, transform, explicitSize);
    }
}
