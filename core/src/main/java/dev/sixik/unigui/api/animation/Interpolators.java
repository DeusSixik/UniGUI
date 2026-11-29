package dev.sixik.unigui.api.animation;

/**
 * Standard object interpolators for {@link Tween}.
 */
public final class Interpolators {
    /**
     * Linear {@link Float} interpolator.
     *
     * <p>For hot UI paths, prefer {@link FloatInterpolator#LINEAR}, because this variant produces
     * a boxed result.</p>
     */
    public static final Interpolator<Float> FLOAT = FloatInterpolator.LINEAR::interpolate;

    /**
     * Linear {@link Integer} interpolator rounded to the nearest integer.
     *
     * <p>For frequently updated values, prefer {@link IntInterpolator#LINEAR} together with
     * {@link IntTransition} to avoid allocating an {@link Integer} on every frame.</p>
     */
    public static final Interpolator<Integer> INTEGER = IntInterpolator.LINEAR::interpolate;

    private static final Interpolator<Object> DISCRETE =
            (start, end, progress) -> progress < 1.0f ? start : end;

    private Interpolators() {
    }

    /**
     * Returns a discrete interpolator: {@code start} is kept until the end of the transition, then {@code end} is selected.
     * Suitable for enums, strings, textures, and other non-interpolated states.
     */
    @SuppressWarnings("unchecked")
    public static <T> Interpolator<T> discrete() {
        return (Interpolator<T>) DISCRETE;
    }

    /**
     * Creates a step interpolator with the given switching threshold.
     *
     * @param threshold switching progress, clamped to 0..1
     */
    public static <T> Interpolator<T> step(float threshold) {
        float normalized = Easing.clamp01(threshold);
        return (start, end, progress) -> progress < normalized ? start : end;
    }
}
