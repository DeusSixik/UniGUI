package dev.sixik.unigui.api.animation;

/**
 * Primitive int interpolator without per-frame boxing.
 */
@FunctionalInterface
public interface IntInterpolator {
    /**
     * Linear interpolation rounded to the nearest integer.
     */
    IntInterpolator LINEAR = IntInterpolator::linear;

    private static int linear(int start, int end, float progress) {
        long delta = (long) end - start;
        return (int) (start + Math.round(delta * (double) progress));
    }

    /**
     * Interpolates between two integer values for progress in 0..1.
     */
    int interpolate(int start, int end, float progress);
}
