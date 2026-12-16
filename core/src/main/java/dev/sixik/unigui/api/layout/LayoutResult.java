package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.math.RectView;

import java.util.Objects;

/**
 * Computed border bounds and content overflow of one layout node.
 *
 * <p>{@code overflowLeft} and {@code overflowTop} give the extent before the content box.
 * {@code overflowWidth} and {@code overflowHeight} describe the full visible content range,
 * including descendants that extend beyond the right or bottom edges.</p>
 */
public record LayoutResult(
        LayoutNodeId id,
        float x,
        float y,
        float width,
        float height,
        float contentWidth,
        float contentHeight,
        float overflowLeft,
        float overflowTop,
        float overflowWidth,
        float overflowHeight) implements RectView {
    public LayoutResult(LayoutNodeId id,
                        float x,
                        float y,
                        float width,
                        float height,
                        float contentWidth,
                        float contentHeight,
                        float overflowWidth,
                        float overflowHeight) {
        this(id, x, y, width, height, contentWidth, contentHeight, 0.0f, 0.0f, overflowWidth, overflowHeight);
    }

    public LayoutResult(LayoutNodeId id,
                        float x,
                        float y,
                        float width,
                        float height,
                        float contentWidth,
                        float contentHeight) {
        this(id, x, y, width, height, contentWidth, contentHeight, 0.0f, 0.0f, contentWidth, contentHeight);
    }

    public LayoutResult {
        id = Objects.requireNonNull(id, "id");
        x = sanitizePosition(x);
        y = sanitizePosition(y);
        width = sanitizeSize(width);
        height = sanitizeSize(height);
        contentWidth = sanitizeSize(contentWidth);
        contentHeight = sanitizeSize(contentHeight);
        overflowLeft = sanitizeSize(overflowLeft);
        overflowTop = sanitizeSize(overflowTop);
        overflowWidth = sanitizeSize(overflowWidth);
        overflowHeight = sanitizeSize(overflowHeight);
    }

    public static LayoutResult of(LayoutNodeId id, float x, float y, float width, float height) {
        return new LayoutResult(id, x, y, width, height, width, height);
    }

    private static float sanitizePosition(float value) {
        return Float.isFinite(value) ? value : 0.0f;
    }

    private static float sanitizeSize(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }
}
