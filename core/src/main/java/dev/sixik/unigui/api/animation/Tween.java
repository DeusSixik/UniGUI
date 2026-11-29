package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.*;

import java.util.Objects;

/**
 * Typed deterministic transition between two values.
 *
 * <p>{@code Tween<T>} is agnostic to the internal structure of {@code T}: the blending rule is
 * supplied via {@link Interpolator}. This allows it to animate vectors, colors, rectangles, and
 * application-specific types without modifying UniGUI core.</p>
 *
 * <pre>{@code
 * record Point(float x, float y) {}
 *
 * Interpolator<Point> points = (a, b, t) -> new Point(
 *         a.x() + (b.x() - a.x()) * t,
 *         a.y() + (b.y() - a.y()) * t);
 *
 * Tween<Point> movement = new Tween<>(
 *         new Point(0.0f, 0.0f),
 *         new Point(100.0f, 40.0f),
 *         TransitionSpec.of(0.3f),
 *         points,
 *         model::position);
 * }</pre>
 *
 * <p>The tween retains references to {@code start}/{@code end} without copying user objects, so
 * the interpolator must not mutate them unexpectedly. For {@code float} and {@code int} on hot
 * paths, prefer {@link FloatTransition} and {@link IntTransition} because generic numeric tweens
 * box results on every frame.</p>
 */
@AiDoc(
        summary = "Generic deterministic PlayableAnimation interpolating any type T using TransitionSpec and Interpolator<T>.",
        purpose = "Animates custom value types (vectors, colors, domain objects) with optional ValueReader/ValueWriter binding and retargeting.",
        useWhen = {
                "Animate custom or composite value types via an Interpolator<T> and optional ValueWriter<T>.",
                "Drive typed transitions inside AnimationController or Timeline."
        },
        criticalRules = {
                "Prefer FloatTransition or IntTransition for primitive numeric hot paths to avoid per-frame boxing.",
                "Interpolator must not mutate the start or end references retained by Tween."
        },
        related = {"TransitionSpec", "Interpolator", "Interpolators", "FloatTransition", "IntTransition", "PlayableAnimation"})
@WikiPage(
        title = "Tween",
        slug = "tween",
        category = "<key:core.animation.category>",
        summary = "<key:tween.summary>",
        order = 20)
@WikiSection(title = "<key:tween.section.overview.title>", markdown = "<key:tween.section.overview.body>", order = 10)
@WikiExample(title = "<key:tween.example.basic.title>", code = "<key:tween.example.basic.code>", order = 10)
@WikiLink(label = "TransitionSpec", target = "page:transition-spec")
@WikiLink(label = "Easing", target = "page:easing")
@WikiLink(label = "AnimationController", target = "page:animation-controller")
public final class Tween<T> implements PlayableAnimation {
    private static final int INFINITE_COMPACT_CYCLES = 4096;
    private final TransitionSpec spec;
    private final Interpolator<T> interpolator;
    private final ValueWriter<? super T> writer;
    private T start;
    private T end;
    private T current;
    private float elapsedSeconds;
    private boolean cancelled;

    /**
     * Creates a transition without automatically writing results to an external property.
     */
    public Tween(T start, T end, TransitionSpec spec, Interpolator<T> interpolator) {
        this(start, end, spec, interpolator, null);
    }

    /**
     * Creates a transition with a writer that receives the interpolated value on each update.
     */
    public Tween(T start,
                 T end,
                 TransitionSpec spec,
                 Interpolator<T> interpolator,
                 ValueWriter<? super T> writer) {
        this.start = start;
        this.end = end;
        this.spec = spec == null ? TransitionSpec.DEFAULT : spec;
        this.interpolator = Objects.requireNonNull(interpolator, "interpolator");
        this.writer = writer;
        this.current = valueAt(0.0f);
    }

    /**
     * Creates a transition after reading the initial value once through {@code reader}.
     *
     * <p>A named factory is used instead of an overloaded constructor so method references do not
     * collide with the {@code start} parameter of type {@code T}.</p>
     */
    public static <T> Tween<T> from(ValueReader<? extends T> reader,
                                    T end,
                                    TransitionSpec spec,
                                    Interpolator<T> interpolator,
                                    ValueWriter<? super T> writer) {
        T start = Objects.requireNonNull(reader, "reader").get();
        return new Tween<>(start, end, spec, interpolator, writer);
    }

    /**
     * @return starting value of the transition
     */
    public T start() {
        return start;
    }

    /**
     * @return target value of the transition
     */
    public T end() {
        return end;
    }

    /**
     * @return current value without advancing time
     */
    public T value() {
        return current;
    }

    /**
     * Alias for {@link #value()} used by the animation controller API.
     */
    public T currentValue() {
        return current;
    }

    /**
     * @return elapsed time in seconds
     */
    public float elapsedSeconds() {
        return elapsedSeconds;
    }

    /**
     * Checks configuration compatibility for reuse via {@link #retarget(Object)}.
     */
    public boolean matches(TransitionSpec requestedSpec, Interpolator<T> requestedInterpolator) {
        TransitionSpec normalizedSpec = requestedSpec == null ? TransitionSpec.DEFAULT : requestedSpec;
        return spec.equals(normalizedSpec) && interpolator == requestedInterpolator;
    }

    /**
     * @return {@code true} if the transition has completed all cycles
     */
    public boolean finished() {
        return spec.durationSeconds() <= 0.0f
                || (!spec.infinite() && elapsedSeconds >= totalDurationSeconds());
    }

    /**
     * Retargets the transition from its current value without a visual jump.
     */
    public Tween<T> retarget(T newEnd) {
        start = current;
        end = newEnd;
        elapsedSeconds = 0.0f;
        cancelled = false;
        current = valueAt(0.0f);
        return this;
    }

    /**
     * @return value at which the transition will settle, accounting for yoyo mode
     */
    public T finalValue() {
        if (spec.durationSeconds() <= 0.0f || spec.infinite()) return end;
        int cycles = cycleCount();
        return spec.autoReverse() && cycles % 2 == 0 ? start : end;
    }

    /**
     * Advances the transition and returns the updated value.
     */
    public T tick(float deltaSeconds) {
        if (cancelled) return current;

        float duration = spec.durationSeconds();
        if (duration <= 0.0f) {
            current = end;
        } else {
            elapsedSeconds += AnimationClock.sanitizeDelta(deltaSeconds);
            if (spec.infinite()) {
                compactInfiniteElapsed(duration);
            } else {
                elapsedSeconds = Math.min(totalDurationSeconds(), elapsedSeconds);
            }
            current = valueAt(elapsedSeconds);
        }
        if (writer != null) writer.set(current);
        return current;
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
     * Cancels the transition, keeping the last computed value.
     */
    @Override
    public void cancel() {
        cancelled = true;
    }

    private T valueAt(float elapsed) {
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
