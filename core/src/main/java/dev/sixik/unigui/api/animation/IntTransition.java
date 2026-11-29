package dev.sixik.unigui.api.animation;

/**
 * Deterministic transition of a single {@code int} value without per-frame boxing.
 *
 * <p>Matches {@link FloatTransition} in behavior: supports easing, repeat, yoyo, retargeting,
 * and infinite loops. For arbitrary object types, use {@link Tween}.</p>
 */
public final class IntTransition implements PlayableAnimation {
    private static final int INFINITE_COMPACT_CYCLES = 4096;
    private final TransitionSpec spec;
    private final IntInterpolator interpolator;
    private int start;
    private int end;
    private float elapsedSeconds;
    private boolean cancelled;

    /**
     * Creates a transition with linear integer interpolation.
     */
    public IntTransition(int start, int end, TransitionSpec spec) {
        this(start, end, spec, IntInterpolator.LINEAR);
    }

    /**
     * Creates a transition with the specified primitive interpolator.
     */
    public IntTransition(int start, int end, TransitionSpec spec, IntInterpolator interpolator) {
        this.start = start;
        this.end = end;
        this.spec = spec == null ? TransitionSpec.DEFAULT : spec;
        this.interpolator = interpolator == null ? IntInterpolator.LINEAR : interpolator;
    }

    /**
     * @return starting value of the transition
     */
    public int start() {
        return start;
    }

    /**
     * @return target value of the transition
     */
    public int end() {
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
     * Checks configuration compatibility for reuse via {@link #retarget(int)}.
     */
    public boolean matches(TransitionSpec requestedSpec, IntInterpolator requestedInterpolator) {
        TransitionSpec normalizedSpec = requestedSpec == null ? TransitionSpec.DEFAULT : requestedSpec;
        IntInterpolator normalizedInterpolator = requestedInterpolator == null
                ? IntInterpolator.LINEAR : requestedInterpolator;
        return spec.equals(normalizedSpec) && interpolator == normalizedInterpolator;
    }

    /**
     * @return {@code true} if the transition has completed all cycles
     */
    public boolean finished() {
        return spec.durationSeconds() <= 0.0f
                || (!spec.infinite() && elapsedSeconds >= totalDurationSeconds());
    }

    /**
     * @return current value without advancing time
     */
    public int value() {
        return valueAt(elapsedSeconds);
    }

    /**
     * Alias for {@link #value()} providing a unified transition API.
     */
    public int currentValue() {
        return value();
    }

    /**
     * Retargets the transition from its current value without a visual jump.
     */
    public IntTransition retarget(int newEnd) {
        start = value();
        end = newEnd;
        elapsedSeconds = 0.0f;
        cancelled = false;
        return this;
    }

    /**
     * @return value at which the transition will settle, accounting for yoyo mode
     */
    public int finalValue() {
        if (spec.durationSeconds() <= 0.0f || spec.infinite()) return end;
        int cycles = cycleCount();
        return spec.autoReverse() && cycles % 2 == 0 ? start : end;
    }

    /**
     * Advances the transition and returns the updated value.
     */
    public int tick(float deltaSeconds) {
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

    private int valueAt(float elapsed) {
        float duration = spec.durationSeconds();
        if (duration <= 0.0f) return end;
        if (!spec.infinite() && elapsed >= totalDurationSeconds()) return finalValue();

        int cycleIndex = Math.max(0, (int) Math.floor(elapsed / duration));
        float cycleElapsed = elapsed - cycleIndex * duration;
        float progress = Easing.clamp01(cycleElapsed / duration);
        if (spec.autoReverse() && cycleIndex % 2 == 1) progress = 1.0f - progress;
        return interpolator.interpolate(start, end, spec.easing().apply(progress));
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
