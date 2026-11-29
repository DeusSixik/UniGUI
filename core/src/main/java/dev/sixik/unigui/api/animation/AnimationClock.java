package dev.sixik.unigui.api.animation;

/**
 * Time source for the animation engine.
 */
@FunctionalInterface
public interface AnimationClock {
    /**
     * Maximum delta allowed per step.
     */
    float DEFAULT_MAX_DELTA_SECONDS = 0.25f;

    /**
     * Sanitizes an external delta value.
     */
    static float sanitizeDelta(float deltaSeconds) {
        if (!Float.isFinite(deltaSeconds) || deltaSeconds <= 0.0f) return 0.0f;
        return Math.min(deltaSeconds, DEFAULT_MAX_DELTA_SECONDS);
    }

    /**
     * Creates a clock with a fixed step.
     */
    static AnimationClock fixed(float deltaSeconds) {
        final float delta = sanitizeDelta(deltaSeconds);
        return () -> delta;
    }

    /**
     * @return frame time delta in seconds
     */
    float deltaSeconds();
}
