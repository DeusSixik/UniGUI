package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.*;

/**
 * Procedural decaying oscillation for short UI feedback.
 *
 * <p>{@code ShakeAnimation} stores only the effect offset and does not overwrite the owner's base
 * position. The owner adds {@link #offsetX()} and {@link #offsetY()} on top of its current
 * position and removes them once the animation completes. Multiple instances can play concurrently
 * with their offsets summed.</p>
 *
 * <p>This class allocates no objects during {@link #update(float)}. It implements
 * {@link PlayableAnimation} and can be driven directly by {@link AnimationController}.</p>
 */
@AiDoc(
        summary = "Procedural decaying sinusoidal shake animation producing additive X/Y offsets.",
        purpose = "Provides zero-allocation error, impact, or click-feedback shake offsets layered on top of a widget's base transform.",
        useWhen = {
                "Play a temporary horizontal or 2D shake effect via AnimationController.",
                "Combine shake offsets additively with layout positions or LayoutTransitionAnimation."
        },
        criticalRules = {
                "cycles is clamped to at least 1; non-finite amplitudes or durations clamp to 0.",
                "offsetX() and offsetY() return 0 once finished or cancelled."
        },
        related = {"PlayableAnimation", "AnimationController", "LayoutTransitionAnimation"})
@WikiPage(
        title = "ShakeAnimation",
        slug = "shake-animation",
        category = "<key:core.animation.category>",
        summary = "<key:shake.animation.summary>",
        order = 80)
@WikiSection(title = "<key:shake.animation.section.overview.title>", markdown = "<key:shake.animation.section.overview.body>", order = 10)
@WikiExample(title = "<key:shake.animation.example.basic.title>", code = "<key:shake.animation.example.basic.code>", order = 10)
@WikiLink(label = "AnimationController", target = "page:animation-controller")
@WikiLink(label = "LayoutTransitionAnimation", target = "page:layout-transition-animation")
public final class ShakeAnimation implements PlayableAnimation {
    private final float amplitudeX;
    private final float amplitudeY;
    private final float durationSeconds;
    private final int cycles;
    private float elapsedSeconds;
    private boolean cancelled;

    /**
     * Creates a horizontal shake animation.
     *
     * @param amplitude       maximum horizontal amplitude
     * @param durationSeconds effect duration in seconds
     * @param cycles          number of oscillation cycles
     */
    public ShakeAnimation(float amplitude, float durationSeconds, int cycles) {
        this(amplitude, 0.0f, durationSeconds, cycles);
    }

    /**
     * Creates a two-axis shake animation.
     *
     * @param amplitudeX      maximum horizontal amplitude
     * @param amplitudeY      maximum vertical amplitude
     * @param durationSeconds effect duration in seconds
     * @param cycles          number of oscillation cycles
     */
    public ShakeAnimation(float amplitudeX, float amplitudeY, float durationSeconds, int cycles) {
        this.amplitudeX = finiteOrZero(amplitudeX);
        this.amplitudeY = finiteOrZero(amplitudeY);
        this.durationSeconds = finiteOrZero(durationSeconds) > 0.0f
                ? finiteOrZero(durationSeconds) : 0.0f;
        this.cycles = Math.max(1, cycles);
    }

    private static float finiteOrZero(float value) {
        return Float.isFinite(value) ? value : 0.0f;
    }

    /**
     * @return horizontal amplitude
     */
    public float amplitudeX() {
        return amplitudeX;
    }

    /**
     * @return vertical amplitude
     */
    public float amplitudeY() {
        return amplitudeY;
    }

    /**
     * @return effect duration in seconds
     */
    public float durationSeconds() {
        return durationSeconds;
    }

    /**
     * @return number of oscillation cycles
     */
    public int cycles() {
        return cycles;
    }

    /**
     * @return elapsed time in seconds
     */
    public float elapsedSeconds() {
        return elapsedSeconds;
    }

    /**
     * @return current horizontal offset
     */
    public float offsetX() {
        return offset(amplitudeX);
    }

    /**
     * @return current vertical offset
     */
    public float offsetY() {
        return offset(amplitudeY);
    }

    @Override
    public void update(float deltaSeconds) {
        if (cancelled || isFinished()) return;
        elapsedSeconds = Math.min(durationSeconds, elapsedSeconds + AnimationClock.sanitizeDelta(deltaSeconds));
    }

    @Override
    public boolean isFinished() {
        return cancelled || durationSeconds <= 0.0f || elapsedSeconds >= durationSeconds;
    }

    /**
     * Ends the shake animation and resets its offset to zero.
     */
    @Override
    public void cancel() {
        cancelled = true;
        elapsedSeconds = durationSeconds;
    }

    private float offset(float amplitude) {
        if (amplitude == 0.0f || durationSeconds <= 0.0f || isFinished()) return 0.0f;
        float progress = Easing.clamp01(elapsedSeconds / durationSeconds);
        float decay = 1.0f - progress;
        return (float) Math.sin(progress * cycles * Math.PI * 2.0f) * amplitude * decay;
    }
}