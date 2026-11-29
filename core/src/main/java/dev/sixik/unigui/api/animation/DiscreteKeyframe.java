package dev.sixik.unigui.api.animation;

/**
 * Discrete keyframe: the previous value is held until {@link #timeSeconds()},
 * after which the property immediately snaps to {@link #value()}.
 *
 * @param timeSeconds time offset from the start of the storyboard in seconds
 * @param value       property value
 * @param <T>         value type
 */
public record DiscreteKeyframe<T>(float timeSeconds, T value) implements Keyframe<T> {
    public DiscreteKeyframe {
        if (!Float.isFinite(timeSeconds) || timeSeconds < 0.0f) {
            throw new IllegalArgumentException("Время keyframe должно быть конечным и неотрицательным.");
        }
    }
}
