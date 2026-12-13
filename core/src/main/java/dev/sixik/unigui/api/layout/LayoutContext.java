package dev.sixik.unigui.api.layout;

/**
 * @param availableWidth  available parent width in logical UI pixels; infinity means unbounded
 * @param availableHeight available parent height in logical UI pixels; infinity means unbounded
 * @param scale           positive platform scale passed to content measurement callbacks
 */
public record LayoutContext(float availableWidth, float availableHeight, float scale) {
    /**
     * Creates a context at the default scale.
     */
    public LayoutContext(float availableWidth, float availableHeight) {
        this(availableWidth, availableHeight, 1.0f);
    }

    /**
     * Normalizes available dimensions and scale.
     */
    public LayoutContext {
        availableWidth = sanitizeAvailable(availableWidth);
        availableHeight = sanitizeAvailable(availableHeight);
        scale = Float.isFinite(scale) && scale > 0.0f ? scale : 1.0f;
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

    /**
     * Returns the platform scale for content measurement.
     */
    @Override
    public float scale() {
        return scale;
    }
}
