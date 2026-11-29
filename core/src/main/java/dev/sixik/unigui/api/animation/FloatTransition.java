package dev.sixik.unigui.api.animation;

/**
 * Deterministic transition of a single {@code float} value.
 *
 * <p>{@code FloatTransition} holds runtime animation state: start value, end value,
 * {@link TransitionSpec}, and elapsed time. Widgets use it for opacity, position, scale,
 * rotation, and custom numeric parameters.</p>
 *
 * <p>This class does not know where to apply its output; it simply returns the current value via
 * {@link #value()} or {@link #tick(float)}. Binding to a specific property happens externally:
 * built-in properties use {@link AnimatedProperty}, while custom ones use
 * {@link FloatValueReader}/{@link FloatValueWriter}.</p>
 *
 * <pre>{@code
 * FloatTransition transition = new FloatTransition(0.0f, 1.0f,
 *         TransitionSpec.of(0.25f, AnimationEasing.EASE_OUT));
 *
 * float opacity = transition.tick(frame.deltaSeconds());
 * }</pre>
 *
 * <p>For infinite transitions, accumulated time is periodically compacted so long-running UI
 * sessions do not lose floating-point precision.</p>
 *
 * @see TransitionSpec
 * @see ColorTransition
 */
public final class FloatTransition implements PlayableAnimation {
    private static final int INFINITE_COMPACT_CYCLES = 4096;
    private final TransitionSpec spec;
    private final FloatInterpolator interpolator;
    private float start;
    private float end;
    private float elapsedSeconds;
    private boolean cancelled;

    /**
     * Creates a transition between two float values.
     *
     * @param start initial value; non-finite numbers are replaced with 0
     * @param end   target value; non-finite numbers are replaced with 0
     * @param spec  transition timing; {@code null} defaults to {@link TransitionSpec#DEFAULT}
     */
    public FloatTransition(float start, float end, TransitionSpec spec) {
        this(start, end, spec, FloatInterpolator.LINEAR);
    }

    /**
     * Creates a transition with a primitive interpolator.
     */
    public FloatTransition(float start, float end, TransitionSpec spec, FloatInterpolator interpolator) {
        this.start = sanitize(start);
        this.end = sanitize(end);
        this.spec = spec == null ? TransitionSpec.DEFAULT : spec;
        this.interpolator = interpolator == null ? FloatInterpolator.LINEAR : interpolator;
    }

    private static float sanitize(float value) {
        return Float.isFinite(value) ? value : 0.0f;
    }

    /**
     * @return starting value of the transition
     */
    public float start() {
        return start;
    }

    /**
     * @return target value of the transition
     */
    public float end() {
        return end;
    }

    /**
     * @return elapsed time in seconds
     */
    public float elapsedSeconds() {
        return elapsedSeconds;
    }

    /**
     * @return duration of a single pass in seconds
     */
    public float durationSeconds() {
        return spec.durationSeconds();
    }

    /**
     * Checks whether this transition can be reused with the requested configuration.
     *
     * @param requestedSpec         requested timing spec
     * @param requestedInterpolator requested interpolator
     * @return {@code true} if the transition can be retargeted without allocating a new instance
     */
    public boolean matches(TransitionSpec requestedSpec, FloatInterpolator requestedInterpolator) {
        TransitionSpec normalizedSpec = requestedSpec == null ? TransitionSpec.DEFAULT : requestedSpec;
        FloatInterpolator normalizedInterpolator = requestedInterpolator == null
                ? FloatInterpolator.LINEAR : requestedInterpolator;
        return spec.equals(normalizedSpec) && interpolator == normalizedInterpolator;
    }

    /**
     * Checks whether the transition has finished.
     *
     * <p>An infinite transition is never considered finished until explicitly cancelled by its owner.</p>
     *
     * @return {@code true} if the transition has completed all cycles
     */
    public boolean finished() {
        return spec.durationSeconds() <= 0.0f
                || (!spec.infinite() && elapsedSeconds >= totalDurationSeconds());
    }

    /**
     * Returns the current value without advancing time.
     *
     * @return value at the current {@link #elapsedSeconds()}
     */
    public float value() {
        return valueAt(elapsedSeconds);
    }

    /**
     * Alias for {@link #value()} providing a unified transition API.
     */
    public float currentValue() {
        return value();
    }

    /**
     * Retargets the transition from its current value without a visual jump.
     */
    public FloatTransition retarget(float newEnd) {
        this.start = value();
        this.end = sanitize(newEnd);
        this.elapsedSeconds = 0.0f;
        this.cancelled = false;
        return this;
    }

    /**
     * Returns the value at which the transition will settle.
     *
     * <p>For a yoyo transition, the final value depends on the cycle count: if the last cycle
     * reverses back, the final value is {@link #start()}.</p>
     *
     * @return final runtime value
     */
    public float finalValue() {
        if (spec.durationSeconds() <= 0.0f || spec.infinite()) return end;
        int cycles = cycleCount();
        return spec.autoReverse() && cycles % 2 == 0 ? start : end;
    }

    /**
     * Advances the transition and returns the updated value.
     *
     * @param deltaSeconds frame delta time in seconds; negative and non-finite values are ignored
     * @return value after advancing time
     */
    public float tick(float deltaSeconds) {
        if (cancelled) return value();
        float duration = spec.durationSeconds();
        if (duration <= 0.0f) return end;

        elapsedSeconds += AnimationClock.sanitizeDelta(deltaSeconds);
        if (spec.infinite()) {
            compactInfiniteElapsed(duration);
        } else {
            elapsedSeconds = Math.min(totalDurationSeconds(), elapsedSeconds);
        }
        return value();
    }

    @Override
    public void update(float deltaSeconds) {
        tick(deltaSeconds);
    }

    @Override
    public boolean isFinished() {
        return cancelled || finished();
    }

    /**
     * Cancels the transition.
     */
    @Override
    public void cancel() {
        cancelled = true;
    }

    private float valueAt(float elapsed) {
        float duration = spec.durationSeconds();
        if (duration <= 0.0f) return end;
        if (!spec.infinite() && elapsed >= totalDurationSeconds()) return finalValue();

        int cycleIndex = Math.max(0, (int) Math.floor(elapsed / duration));
        float cycleElapsed = elapsed - cycleIndex * duration;
        float t = Easing.clamp01(cycleElapsed / duration);
        if (spec.autoReverse() && cycleIndex % 2 == 1) {
            t = 1.0f - t;
        }

        float eased = spec.easing().apply(t);
        return interpolator.interpolate(start, end, eased);
    }

    private void compactInfiniteElapsed(float duration) {
        float compactAfter = duration * INFINITE_COMPACT_CYCLES;
        if (elapsedSeconds < compactAfter) return;

        int cycleIndex = Math.max(0, (int) Math.floor(elapsedSeconds / duration));
        float cycleElapsed = elapsedSeconds - cycleIndex * duration;
        int preservedCycle = spec.autoReverse() ? cycleIndex % 2 : 0;
        elapsedSeconds = preservedCycle * duration + cycleElapsed;
    }

    private float totalDurationSeconds() {
        return spec.durationSeconds() * cycleCount();
    }

    private int cycleCount() {
        return spec.repeatCount() + 1;
    }

}
