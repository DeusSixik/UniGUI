package dev.sixik.unigui.api.animation;

/**
 * Primitive float interpolator without per-frame boxing.
 */
@FunctionalInterface
public interface FloatInterpolator {
    /**
     * Linear interpolation.
     */
    FloatInterpolator LINEAR = (start, end, progress) -> start + (end - start) * progress;

    /**
     * Interpolates between two float values.
     */
    float interpolate(float start, float end, float progress);
}
