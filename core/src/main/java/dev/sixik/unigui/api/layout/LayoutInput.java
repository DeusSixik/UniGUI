package dev.sixik.unigui.api.layout;

/**
 * Available root dimensions and measurement scale for one layout pass.
 *
 * <p>Dimensions and computed bounds use logical UI pixels. {@code scale} is forwarded
 * to content measurement callbacks so platform text and custom widgets can adapt their
 * measurements. It does not scale layout dimensions or the resulting bounds.</p>
 */
public record LayoutInput(float availableWidth, float availableHeight, float scale) {
    public LayoutInput {
        availableWidth = sanitizeAvailable(availableWidth);
        availableHeight = sanitizeAvailable(availableHeight);
        scale = Float.isFinite(scale) && scale > 0.0f ? scale : 1.0f;
    }

    public static LayoutInput of(float availableWidth, float availableHeight) {
        return new LayoutInput(availableWidth, availableHeight, 1.0f);
    }

    public static LayoutInput of(float availableWidth, float availableHeight, float scale) {
        return new LayoutInput(availableWidth, availableHeight, scale);
    }

    private static float sanitizeAvailable(float value) {
        if (Float.isNaN(value)) return 0.0f;
        return Float.isFinite(value) ? Math.max(0.0f, value) : Float.POSITIVE_INFINITY;
    }

    public LayoutContext toContext() {
        return new LayoutContext(availableWidth, availableHeight, scale);
    }
}
