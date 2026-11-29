package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.Paint;

/**
 * Render context for a single inline span after text layout.
 *
 * <p>{@link dev.sixik.unigui.impl.text.TextEngine} first measures the line and determines the
 * final position of the inline content, then passes the resulting bounds here. The renderer must
 * not recompute wrapping, baseline, or alignment on its own: it simply draws inside the provided
 * rectangle via {@link dev.sixik.unigui.api.render.DrawScope}.</p>
 *
 * @param span       source inline span
 * @param bounds     final root/screen bounds for drawing
 * @param lineHeight height of the line containing the span
 * @param paint      base paint of the current text; the renderer may use its color as a tint
 */
@AiDoc(
        summary = "Layout context passed to InlineContentRenderer containing final screen bounds and color tint.",
        purpose = "Supplies exact coordinates and visual properties computed by TextEngine.",
        useWhen = {"Drawing inline content inside an InlineContentRenderer implementation."},
        related = {"InlineContentRenderer", "InlineContentSpan"}
)
public record InlineContentContext(
        InlineContentSpan span,
        RectView bounds,
        float lineHeight,
        Paint paint
) {
    /**
     * Returns the stable id of the inline content.
     *
     * @return span id, or an empty string if the span is absent
     */
    public String id() {
        return span == null ? "" : span.id();
    }

    /**
     * @return X coordinate of the final bounds
     */
    public float x() {
        return bounds == null ? 0.0f : bounds.x();
    }

    /**
     * @return Y coordinate of the final bounds
     */
    public float y() {
        return bounds == null ? 0.0f : bounds.y();
    }

    /**
     * @return width of the inline content in UI pixels
     */
    public float width() {
        return bounds == null ? 0.0f : bounds.width();
    }

    /**
     * @return height of the inline content in UI pixels
     */
    public float height() {
        return bounds == null ? 0.0f : bounds.height();
    }

    /**
     * Convenience accessor for the base paint color.
     *
     * @return text color, or {@code null} if paint is absent
     */
    public ColorView color() {
        return paint == null ? null : paint.color();
    }

    /**
     * Base text paint as-is: the content is tinted with the text color.
     *
     * @return text paint (never {@code null})
     */
    public Paint tintPaint() {
        return paint == null ? new Paint() : paint;
    }

    /**
     * Untinted paint: white RGB with the text's alpha channel.
     *
     * <p>Suitable for colored icons: original texture colors are preserved while text fade/opacity
     * continues to affect the content.</p>
     *
     * @return a new paint instance
     */
    public Paint untintedPaint() {
        Paint result = paint == null ? new Paint() : paint.copy();
        float alpha = paint == null ? 1.0f : paint.color().a();
        result.color().set(1.0f, 1.0f, 1.0f, alpha);
        return result.clearGradient();
    }
}
