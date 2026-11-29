package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.math.MutableVec2;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.math.Vec2View;

/**
 * Named point within rectangular bounds.
 *
 * <p>Anchor coordinates are specified relative to bounds: {@code 0.0} corresponds to the left or top
 * edge, {@code 0.5} to the center, and {@code 1.0} to the right or bottom edge. Unlike
 * {@link TransformOrigin}, this enum does not mutate widget state and is suitable for computing a
 * pivot, popup attachment point, or effect origin.</p>
 *
 * <p>For one-off calculations, use {@link #resolve(RectView)}. On hot paths, pass a pre-allocated
 * {@link MutableVec2} to {@link #resolve(RectView, MutableVec2)} to avoid allocations.</p>
 */
public enum Anchor {
    /**
     * Top-left corner.
     */
    LEFT_TOP(0.0f, 0.0f),
    /**
     * Center of the top edge.
     */
    TOP(0.5f, 0.0f),
    /**
     * Top-right corner.
     */
    RIGHT_TOP(1.0f, 0.0f),
    /**
     * Center of the left edge.
     */
    LEFT_CENTER(0.0f, 0.5f),
    /**
     * Center of the rectangle.
     */
    CENTER(0.5f, 0.5f),
    /**
     * Center of the right edge.
     */
    RIGHT_CENTER(1.0f, 0.5f),
    /**
     * Bottom-left corner.
     */
    LEFT_BOTTOM(0.0f, 1.0f),
    /**
     * Center of the bottom edge.
     */
    BOTTOM(0.5f, 1.0f),
    /**
     * Bottom-right corner.
     */
    RIGHT_BOTTOM(1.0f, 1.0f);

    private final float relativeX;
    private final float relativeY;

    Anchor(float relativeX, float relativeY) {
        this.relativeX = relativeX;
        this.relativeY = relativeY;
    }

    /**
     * @return relative X coordinate in the range 0..1
     */
    public float relativeX() {
        return relativeX;
    }

    /**
     * @return relative Y coordinate in the range 0..1
     */
    public float relativeY() {
        return relativeY;
    }

    /**
     * Resolves the absolute point inside {@code bounds}.
     *
     * @param bounds rectangular bounds
     * @return a new vector containing the resolved absolute coordinates
     */
    public Vec2View resolve(RectView bounds) {
        return resolve(bounds, new MutableVec2());
    }

    /**
     * Resolves the absolute point without allocating a new object.
     *
     * @param bounds rectangular bounds
     * @param result destination vector populated with the resolved coordinates
     * @return the passed {@code result} instance
     */
    public MutableVec2 resolve(RectView bounds, MutableVec2 result) {
        if (bounds == null) throw new IllegalArgumentException("bounds must not be null");
        if (result == null) throw new IllegalArgumentException("result must not be null");
        return result.set(
                bounds.x() + bounds.width() * relativeX,
                bounds.y() + bounds.height() * relativeY);
    }
}