package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.*;

/**
 * Immutable timing description of a single transition animation.
 *
 * <p>{@code TransitionSpec} holds neither elapsed time nor any target property reference.
 * It defines motion rules only: duration, easing, repeat count, and auto-reverse mode.
 * Runtime state lives in {@link FloatTransition} or higher-level widget wrappers. For arbitrary
 * types, {@link Tween} applies the same rules, and {@link IntTransition} handles unboxed integers.</p>
 *
 * <p>{@link #repeatCount()} specifies the number of additional cycles after the initial pass.
 * For example, {@code repeat(2)} yields three passes total (initial + two repeats). For endless
 * repetition, use {@link #loop()} or {@link #repeatForever()}.</p>
 *
 * <pre>{@code
 * TransitionSpec click = TransitionSpec.of(0.12f, AnimationEasing.EASE_OUT).yoyo();
 * TransitionSpec pulse = TransitionSpec.of(0.70f, AnimationEasing.EASE_IN_OUT).loop().yoyo();
 * }</pre>
 *
 * @param durationSeconds duration of a single pass in seconds
 * @param easing          easing function for a single pass
 * @param repeatCount     number of additional repeats or {@link #REPEAT_FOREVER}
 * @param autoReverse     when {@code true}, every second cycle runs from end back to start
 * @see FloatTransition
 * @see IntTransition
 * @see Tween
 */
@AiDoc(
        summary = "Immutable timing specification (duration, easing, repeatCount, autoReverse) for transitions.",
        purpose = "Describes reusable transition timing shared across FloatTransition, IntTransition, ColorTransition, and Tween.",
        useWhen = {
                "Configure duration, easing, loops, or yoyo behavior for property transitions.",
                "Reuse a shared TransitionSpec constant across many widgets without allocating."
        },
        criticalRules = {
                "repeatCount is the number of extra passes after the first (repeat(2) = 3 total passes); -1 (REPEAT_FOREVER) loops infinitely.",
                "Non-finite or negative durations are normalized to 0; null easing defaults to AnimationEasing.LINEAR."
        },
        related = {"FloatTransition", "IntTransition", "ColorTransition", "Tween", "AnimationEasing"})
@WikiPage(
        title = "TransitionSpec",
        slug = "transition-spec",
        category = "<key:core.animation.category>",
        summary = "<key:transition.spec.summary>",
        order = 30)
@WikiSection(title = "<key:transition.spec.section.overview.title>", markdown = "<key:transition.spec.section.overview.body>", order = 10)
@WikiExample(title = "<key:transition.spec.example.basic.title>", code = "<key:transition.spec.example.basic.code>", order = 10)
@WikiLink(label = "Easing", target = "page:easing")
@WikiLink(label = "Tween", target = "page:tween")
public record TransitionSpec(float durationSeconds,
                             Easing easing,
                             int repeatCount,
                             boolean autoReverse) {
    /**
     * Sentinel value for infinite repetition.
     */
    public static final int REPEAT_FOREVER = -1;
    /**
     * Default short UI transition for hover/click feedback.
     */
    public static final TransitionSpec DEFAULT = new TransitionSpec(0.16f, AnimationEasing.EASE_OUT);
    /**
     * Instant application of the target value with no intermediate frames.
     */
    public static final TransitionSpec INSTANT = new TransitionSpec(0.0f, AnimationEasing.LINEAR);

    /**
     * Creates a one-shot transition without repeats or auto-reverse.
     *
     * @param durationSeconds duration in seconds
     * @param easing          easing function
     */
    public TransitionSpec(float durationSeconds, Easing easing) {
        this(durationSeconds, easing, 0, false);
    }

    /**
     * Normalizes duration, easing, and repeat count.
     */
    public TransitionSpec {
        durationSeconds = Float.isFinite(durationSeconds) ? Math.max(0.0f, durationSeconds) : 0.0f;
        easing = easing == null ? AnimationEasing.LINEAR : easing;
        repeatCount = repeatCount < 0 ? REPEAT_FOREVER : repeatCount;
    }

    /**
     * Creates a transition with the default {@link AnimationEasing#EASE_OUT}.
     *
     * @param durationSeconds duration in seconds
     * @return new {@code TransitionSpec}
     */
    public static TransitionSpec of(float durationSeconds) {
        return new TransitionSpec(durationSeconds, AnimationEasing.EASE_OUT);
    }

    /**
     * Creates a transition with an explicit easing function.
     *
     * @param durationSeconds duration in seconds
     * @param easing          easing function
     * @return new {@code TransitionSpec}
     */
    public static TransitionSpec of(float durationSeconds, Easing easing) {
        return new TransitionSpec(durationSeconds, easing);
    }

    /**
     * Adds a finite number of repeats after the initial pass.
     *
     * @param repeatCount number of extra passes; negative values clamp to 0
     * @return copy of this spec with the updated repeat count
     */
    public TransitionSpec repeat(int repeatCount) {
        return new TransitionSpec(durationSeconds, easing, Math.max(0, repeatCount), autoReverse);
    }

    /**
     * Enables infinite repetition for the transition.
     *
     * @return copy of this spec with {@link #REPEAT_FOREVER}
     */
    public TransitionSpec loop() {
        return repeatForever();
    }

    /**
     * Enables infinite repetition for the transition.
     *
     * @return copy of this spec with {@link #REPEAT_FOREVER}
     */
    public TransitionSpec repeatForever() {
        return new TransitionSpec(durationSeconds, easing, REPEAT_FOREVER, autoReverse);
    }

    /**
     * Enables auto-reverse: start -> end -> start -> ...
     *
     * @return copy of this spec with auto-reverse enabled
     */
    public TransitionSpec yoyo() {
        return new TransitionSpec(durationSeconds, easing, repeatCount, true);
    }

    /**
     * Disables auto-reverse.
     *
     * @return copy of this spec with auto-reverse disabled
     */
    public TransitionSpec noYoyo() {
        return new TransitionSpec(durationSeconds, easing, repeatCount, false);
    }

    /**
     * Resets repetition while preserving duration, easing, and auto-reverse.
     *
     * @return one-shot copy of this spec
     */
    public TransitionSpec oneShot() {
        return new TransitionSpec(durationSeconds, easing, 0, autoReverse);
    }

    /**
     * Checks whether this transition repeats indefinitely.
     *
     * @return {@code true} if the repeat count equals {@link #REPEAT_FOREVER}
     */
    public boolean infinite() {
        return repeatCount == REPEAT_FOREVER;
    }
}
