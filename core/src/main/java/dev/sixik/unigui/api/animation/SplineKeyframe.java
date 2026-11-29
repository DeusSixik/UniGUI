package dev.sixik.unigui.api.animation;

/**
 * Interpolated keyframe.
 *
 * <p>{@link #easing()} is applied to the segment from the previous keyframe to this one.
 * For cubic-bezier curves, use {@link #cubicBezier(float, Object, float, float, float, float)}.</p>
 *
 * @param timeSeconds time offset from the start of the storyboard in seconds
 * @param value       property value
 * @param easing      easing function for the incoming segment
 * @param <T>         value type
 */
public record SplineKeyframe<T>(float timeSeconds, T value, Easing easing) implements Keyframe<T> {
    public SplineKeyframe {
        if (!Float.isFinite(timeSeconds) || timeSeconds < 0.0f) {
            throw new IllegalArgumentException("Время keyframe должно быть конечным и неотрицательным.");
        }
        easing = easing == null ? AnimationEasing.LINEAR : easing;
    }

    /**
     * Creates a linearly interpolated keyframe.
     */
    public static <T> SplineKeyframe<T> linear(float timeSeconds, T value) {
        return new SplineKeyframe<>(timeSeconds, value, AnimationEasing.LINEAR);
    }

    /**
     * Creates a keyframe with a cubic-bezier easing for the incoming segment.
     */
    public static <T> SplineKeyframe<T> cubicBezier(float timeSeconds,
                                                    T value,
                                                    float x1,
                                                    float y1,
                                                    float x2,
                                                    float y2) {
        return new SplineKeyframe<>(timeSeconds, value, Easing.cubicBezier(x1, y1, x2, y2));
    }
}
