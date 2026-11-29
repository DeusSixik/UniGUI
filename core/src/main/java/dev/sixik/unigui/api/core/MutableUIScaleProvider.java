package dev.sixik.unigui.api.core;

/**
 * Mutable UI scale provider for screens with manual scale control.
 *
 * <p>Useful for settings menus, editor previews, and tests where the scale must change without
 * creating a new {@link UIContext}. Values always pass through {@link UIScaleProvider#sanitize(float)},
 * so callers can safely forward user input.</p>
 */
public final class MutableUIScaleProvider implements UIScaleProvider {
    private float scale;

    /**
     * Creates a provider with scale {@code 1.0f}.
     */
    public MutableUIScaleProvider() {
        this(1.0f);
    }

    /**
     * Creates a provider with the given scale.
     *
     * @param scale initial scale; invalid values are replaced with {@code 1.0f}
     */
    public MutableUIScaleProvider(float scale) {
        this.scale = UIScaleProvider.sanitize(scale);
    }

    /**
     * @return current normalized scale
     */
    @Override
    public float scale() {
        return scale;
    }

    /**
     * Updates the provider scale.
     *
     * @param scale new scale; invalid values are replaced with {@code 1.0f}
     * @return this provider for fluent configuration
     */
    public MutableUIScaleProvider scale(float scale) {
        this.scale = UIScaleProvider.sanitize(scale);
        return this;
    }
}