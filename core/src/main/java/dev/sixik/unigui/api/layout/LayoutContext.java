package dev.sixik.unigui.api.layout;

/**
 * @param availableWidth  Available parent width for layout; infinity means unbounded.
 * @param availableHeight Available parent height for layout; infinity means unbounded.
 */
public record LayoutContext(float availableWidth, float availableHeight) {
    /**
     * Creates a context with the parent's available width and height.
     */
    public LayoutContext(float availableWidth, float availableHeight) {
        this.availableWidth = sanitizeAvailable(availableWidth);
        this.availableHeight = sanitizeAvailable(availableHeight);
    }

    /**
     * Normalizes an available size: negative values become zero, infinity means unbounded.
     */
    private static float sanitizeAvailable(float value) {
        if (Float.isNaN(value)) return 0.0f;
        return Float.isFinite(value) ? Math.max(0.0f, value) : Float.POSITIVE_INFINITY;
    }

    /**
     * Returns the available width.
     */
    @Override
    public float availableWidth() {
        return availableWidth;
    }

    /**
     * Returns the available height.
     */
    @Override
    public float availableHeight() {
        return availableHeight;
    }
}
