package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.Objects;

/**
 * Atomic non-text span inside {@link RichText}.
 *
 * <p>A span occupies a fixed width and height in a line, carries a plain fallback, and is drawn
 * via {@link InlineContentRenderer}. It does not participate in the widget tree, receive input
 * events, or store layout state. To the text engine it is a single indivisible layout atom,
 * analogous to one Unicode code point.</p>
 *
 * <p>{@code fallbackText} is used for clipboard operations, search, debug text, and serialization.
 * By default the Unicode object replacement character is used.</p>
 *
 * <h2>Sizing in em</h2>
 * <p>A span can be tied to the text size: {@link #em(String, float, float, float, InlineContentRenderer)}
 * stores {@link #emWidth()}/{@link #emHeight()} ratios, while {@link #width()}/{@link #height()} hold
 * pixels for the current size. {@link RichText#withTextStyle(Float, Float, TextTransform)} and
 * {@link RichText.Builder} rescale such spans for the new {@code pixelSize}, so the icon grows
 * alongside the font. Spans with absolute pixel dimensions remain unchanged.</p>
 *
 * <h2>Equality</h2>
 * <p>Because a renderer is typically a lambda, two identical spans produced by separate calls to
 * {@link RichText#resolve(String)} would otherwise have distinct renderer references. If {@link #id()}
 * is non-empty, it identifies the content: spans with equal id, dimensions, margins, and alignment
 * are considered equal regardless of renderer. Spans without an id compare renderer by reference.</p>
 *
 * <h2>Margins</h2>
 * <p>{@link #marginLeft()} and {@link #marginRight()} add horizontal spacing around the span: the
 * width consumed in the line equals {@link #advance()}, while the renderer receives bounds excluding
 * the margins.</p>
 */
@AiDoc(
        summary = "Atomic non-text layout item (icon, texture, badge) embedded in a RichText sequence.",
        purpose = "Participates in line breaking and text alignment, providing fallback plain text.",
        useWhen = {"Embedding inline graphics into text without creating separate widget nodes."},
        criticalRules = {
                "A non-empty id identifies the content: spans with equal id, size, margins and alignment are equal regardless of renderer.",
                "em-sized spans (emWidth/emHeight > 0) are rescaled by RichText.withTextStyle and RichText.Builder to follow the text size.",
                "The line advance is marginLeft + width + marginRight; the renderer receives bounds without margins."
        },
        related = {"RichText", "InlineContentRenderer", "InlineContentAlignment", "InlineMarkers"}
)
public final class InlineContentSpan implements RichTextSpan {
    /**
     * Standard fallback string for an atomic inline object.
     */
    public static final String DEFAULT_FALLBACK_TEXT = "￼";

    private final String id;
    private final String fallbackText;
    private final float width;
    private final float height;
    private final InlineContentAlignment alignment;
    private final InlineContentRenderer renderer;
    private final float marginLeft;
    private final float marginRight;
    private final float emWidth;
    private final float emHeight;

    /**
     * Creates a span with absolute dimensions and zero margins.
     *
     * <p>Dimensions are clamped to non-negative values, an empty fallback is replaced with
     * {@link #DEFAULT_FALLBACK_TEXT}, and a missing renderer becomes a safe NOOP.</p>
     *
     * @param id           stable content identifier (see the Equality section)
     * @param fallbackText plain-text fallback for the span
     * @param width        width in UI pixels
     * @param height       height in UI pixels
     * @param alignment    vertical alignment within the line
     * @param renderer     renderer receiving final bounds after layout
     */
    public InlineContentSpan(String id, String fallbackText, float width, float height,
                             InlineContentAlignment alignment, InlineContentRenderer renderer) {
        this(id, fallbackText, width, height, alignment, renderer, 0.0f, 0.0f, 0.0f, 0.0f);
    }

    /**
     * Creates a square inline span with absolute dimensions.
     *
     * @param id           stable span identifier
     * @param fallbackText plain fallback
     * @param size         width and height in UI pixels
     * @param renderer     inline content renderer
     */
    public InlineContentSpan(String id, String fallbackText, float size, InlineContentRenderer renderer) {
        this(id, fallbackText, size, size, InlineContentAlignment.CENTER, renderer);
    }

    private InlineContentSpan(String id, String fallbackText, float width, float height,
                              InlineContentAlignment alignment, InlineContentRenderer renderer,
                              float marginLeft, float marginRight, float emWidth, float emHeight) {
        this.id = id == null ? "" : id;
        this.fallbackText = normalizeFallback(fallbackText);
        this.width = sanitize(width);
        this.height = sanitize(height);
        this.alignment = alignment == null ? InlineContentAlignment.CENTER : alignment;
        this.renderer = renderer == null ? InlineContentRenderer.NOOP : renderer;
        this.marginLeft = sanitize(marginLeft);
        this.marginRight = sanitize(marginRight);
        this.emWidth = sanitize(emWidth);
        this.emHeight = sanitize(emHeight);
    }

    /**
     * Creates a span with absolute dimensions, center alignment, and the default fallback.
     *
     * @param id       stable content identifier
     * @param width    width in UI pixels
     * @param height   height in UI pixels
     * @param renderer inline content renderer
     * @return new span
     */
    public static InlineContentSpan of(String id, float width, float height, InlineContentRenderer renderer) {
        return new InlineContentSpan(id, DEFAULT_FALLBACK_TEXT, width, height, InlineContentAlignment.CENTER, renderer);
    }

    /**
     * Creates a span whose size is specified relative to the text size.
     *
     * @param id        stable content identifier
     * @param emWidth   width in em (1.0 = {@code pixelSize})
     * @param emHeight  height in em
     * @param pixelSize current text size used to compute pixel dimensions
     * @param renderer  inline content renderer
     * @return new span that scales with the text
     */
    public static InlineContentSpan em(String id, float emWidth, float emHeight, float pixelSize,
                                       InlineContentRenderer renderer) {
        float size = textSize(pixelSize);
        return new InlineContentSpan(id, DEFAULT_FALLBACK_TEXT, emWidth * size, emHeight * size,
                InlineContentAlignment.CENTER, renderer, 0.0f, 0.0f, emWidth, emHeight);
    }

    /**
     * Creates a span from a size parsed out of a marker ({@code @16}, {@code @16x8}, {@code @1.2em}).
     *
     * @param id       stable content identifier
     * @param size     size; {@code null} defaults to {@link InlineSize#DEFAULT} (1em)
     * @param renderer inline content renderer
     * @return new span
     */
    public static InlineContentSpan sized(String id, InlineSize size, InlineContentRenderer renderer) {
        InlineSize normalized = size == null ? InlineSize.DEFAULT : size;
        return normalized.em()
                ? em(id, normalized.width(), normalized.height(), TextRun.DEFAULT_PIXEL_SIZE, renderer)
                : of(id, normalized.width(), normalized.height(), renderer);
    }

    private static String normalizeFallback(String fallbackText) {
        return fallbackText == null || fallbackText.isEmpty() ? DEFAULT_FALLBACK_TEXT : fallbackText;
    }

    private static float sanitize(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }

    private static float textSize(float pixelSize) {
        return Float.isFinite(pixelSize) && pixelSize > 0.0f ? pixelSize : TextRun.DEFAULT_PIXEL_SIZE;
    }

    /**
     * @return stable content identifier
     */
    public String id() {
        return id;
    }

    @Override
    public String fallbackText() {
        return fallbackText;
    }

    /**
     * @return content width in UI pixels excluding margins
     */
    public float width() {
        return width;
    }

    /**
     * @return content height in UI pixels
     */
    public float height() {
        return height;
    }

    /**
     * @return vertical alignment within the line
     */
    public InlineContentAlignment alignment() {
        return alignment;
    }

    /**
     * @return content renderer
     */
    public InlineContentRenderer renderer() {
        return renderer;
    }

    /**
     * @return left spacing in UI pixels
     */
    public float marginLeft() {
        return marginLeft;
    }

    /**
     * @return right spacing in UI pixels
     */
    public float marginRight() {
        return marginRight;
    }

    /**
     * @return width in em, or {@code 0} if the width is absolute
     */
    public float emWidth() {
        return emWidth;
    }

    /**
     * @return height in em, or {@code 0} if the height is absolute
     */
    public float emHeight() {
        return emHeight;
    }

    /**
     * @return {@code true} if the span's dimensions scale with the text size
     */
    public boolean scalesWithText() {
        return emWidth > 0.0f || emHeight > 0.0f;
    }

    /**
     * @return horizontal space occupied by the span in a line: {@code marginLeft + width + marginRight}
     */
    public float advance() {
        return marginLeft + width + marginRight;
    }

    /**
     * Recomputes em-based dimensions for the specified text size.
     *
     * @param pixelSize text size in UI pixels
     * @return {@code this} if the span is absolute or the size is unchanged, otherwise a new span
     */
    public InlineContentSpan withTextSize(float pixelSize) {
        if (!scalesWithText()) return this;
        float size = textSize(pixelSize);
        float nextWidth = emWidth > 0.0f ? emWidth * size : width;
        float nextHeight = emHeight > 0.0f ? emHeight * size : height;
        if (Float.compare(nextWidth, width) == 0 && Float.compare(nextHeight, height) == 0) return this;
        return new InlineContentSpan(id, fallbackText, nextWidth, nextHeight, alignment, renderer,
                marginLeft, marginRight, emWidth, emHeight);
    }

    /**
     * @param left  left spacing in UI pixels
     * @param right right spacing in UI pixels
     * @return copy with updated margins
     */
    public InlineContentSpan withMargins(float left, float right) {
        return new InlineContentSpan(id, fallbackText, width, height, alignment, renderer, left, right, emWidth, emHeight);
    }

    /**
     * @param alignment new vertical alignment
     * @return copy with updated alignment
     */
    public InlineContentSpan withAlignment(InlineContentAlignment alignment) {
        return new InlineContentSpan(id, fallbackText, width, height, alignment, renderer,
                marginLeft, marginRight, emWidth, emHeight);
    }

    /**
     * @param fallbackText new plain fallback
     * @return copy with updated fallback
     */
    public InlineContentSpan withFallbackText(String fallbackText) {
        return new InlineContentSpan(id, fallbackText, width, height, alignment, renderer,
                marginLeft, marginRight, emWidth, emHeight);
    }

    /**
     * @return {@code true} if the span has no layout area
     */
    @Override
    public boolean isEmpty() {
        return advance() <= 0.0f && height <= 0.0f;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof InlineContentSpan span)) return false;
        return id.equals(span.id)
                && fallbackText.equals(span.fallbackText)
                && Float.compare(width, span.width) == 0
                && Float.compare(height, span.height) == 0
                && Float.compare(marginLeft, span.marginLeft) == 0
                && Float.compare(marginRight, span.marginRight) == 0
                && Float.compare(emWidth, span.emWidth) == 0
                && Float.compare(emHeight, span.emHeight) == 0
                && alignment == span.alignment
                && (!id.isEmpty() || renderer == span.renderer);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(id, fallbackText, width, height, marginLeft, marginRight, emWidth, emHeight, alignment);
        return id.isEmpty() ? 31 * result + System.identityHashCode(renderer) : result;
    }

    @Override
    public String toString() {
        return "InlineContentSpan[id=" + id + ", " + width + "x" + height
                + (scalesWithText() ? " (" + emWidth + "x" + emHeight + "em)" : "")
                + ", " + alignment + "]";
    }
}
