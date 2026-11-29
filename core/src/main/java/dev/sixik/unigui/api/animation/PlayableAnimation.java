package dev.sixik.unigui.api.animation;

/**
 * Common contract for a controllable animation.
 */
public interface PlayableAnimation {
    /**
     * Advances the animation by one step.
     */
    void update(float deltaSeconds);

    /**
     * @return whether the animation is finished or cancelled
     */
    boolean isFinished();

    /**
     * Cancels the animation.
     */
    void cancel();
}
