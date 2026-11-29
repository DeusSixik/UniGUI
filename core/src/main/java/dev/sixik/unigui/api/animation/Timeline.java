package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.AiDoc;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Objects;
import java.util.function.Function;

/**
 * Composition of multiple animations.
 *
 * <p>{@code Timeline} allocates no tasks or callback objects during updates. Sequential mode ticks
 * only the active element, while parallel mode iterates over a pre-built list. All child entries
 * share the common {@link PlayableAnimation} contract.</p>
 */
@AiDoc(
        summary = "Composable PlayableAnimation for sequential, parallel, staggered, and delayed animation choreography.",
        purpose = "Combines multiple PlayableAnimation instances into sequences, parallel groups, staggered lists, or timed delays.",
        useWhen = {
                "Chain animations back-to-back with Timeline.sequence(...) and Timeline.delay(seconds).",
                "Run animations together with Timeline.parallel(...) or offset item entrances with Timeline.stagger(...)."
        },
        criticalRules = {
                "stagger(...) invokes the item factory eagerly at construction time and rejects negative or non-finite offsetMilliseconds or null returned animations.",
                "Cancelling a Timeline cancels all child animations."
        },
        related = {"PlayableAnimation", "AnimationController", "FloatTransition", "Tween"})
public final class Timeline implements PlayableAnimation {
    private final Mode mode;
    private final ObjectArrayList<PlayableAnimation> children;
    private final FloatArrayList staggerStartTimes;
    private int sequenceIndex;
    private float staggerElapsedSeconds;
    private boolean cancelled;

    private Timeline(Mode mode, PlayableAnimation[] animations) {
        this.mode = mode;
        this.children = new ObjectArrayList<>(animations.length);
        this.staggerStartTimes = null;
        for (PlayableAnimation animation : animations) {
            if (animation != null) children.add(animation);
        }
    }

    private Timeline(ObjectArrayList<PlayableAnimation> animations, float offsetSeconds) {
        this.mode = Mode.STAGGER;
        this.children = animations;
        this.staggerStartTimes = new FloatArrayList(animations.size());
        for (int i = 0; i < animations.size(); i++) {
            staggerStartTimes.add(offsetSeconds * i);
        }
    }

    /**
     * Creates a sequential playback timeline.
     */
    public static Timeline sequence(PlayableAnimation... animations) {
        return new Timeline(Mode.SEQUENCE, animations == null ? new PlayableAnimation[0] : animations);
    }

    /**
     * Creates a parallel playback timeline.
     */
    public static Timeline parallel(PlayableAnimation... animations) {
        return new Timeline(Mode.PARALLEL, animations == null ? new PlayableAnimation[0] : animations);
    }

    /**
     * Launches item animations with a uniform time offset between consecutive starts.
     *
     * <p>The factory runs once when creating the timeline, so user animations and their writers
     * are constructed outside the per-frame hot path. All items are known up front, and each child
     * is not updated until its scheduled start time is reached.</p>
     *
     * @param items              items to create animations for
     * @param factory            animation factory invoked once per item
     * @param offsetMilliseconds delay between consecutive starts in milliseconds
     * @param <T>                item type
     * @return staggered timeline
     * @throws NullPointerException     if {@code factory} is {@code null}
     * @throws IllegalArgumentException if {@code factory} returns {@code null} or {@code offsetMilliseconds} is invalid
     */
    public static <T> Timeline stagger(Iterable<? extends T> items,
                                       Function<? super T, ? extends PlayableAnimation> factory,
                                       float offsetMilliseconds) {
        Objects.requireNonNull(factory, "factory");
        if (!Float.isFinite(offsetMilliseconds) || offsetMilliseconds < 0.0f) {
            throw new IllegalArgumentException("offsetMilliseconds must be finite and non-negative");
        }

        ObjectArrayList<PlayableAnimation> animations = new ObjectArrayList<>();
        if (items != null) {
            for (T item : items) {
                PlayableAnimation animation = factory.apply(item);
                if (animation == null) {
                    throw new IllegalArgumentException("stagger factory returned null animation");
                }
                animations.add(animation);
            }
        }
        return new Timeline(animations, offsetMilliseconds * 0.001f);
    }

    /**
     * Creates a delay step suitable for inclusion in a sequence.
     */
    public static PlayableAnimation delay(float seconds) {
        return new DelayAnimation(seconds);
    }

    @Override
    public void update(float deltaSeconds) {
        if (cancelled || isFinished()) return;
        float delta = AnimationClock.sanitizeDelta(deltaSeconds);
        if (mode == Mode.SEQUENCE) {
            while (sequenceIndex < children.size()) {
                PlayableAnimation animation = children.get(sequenceIndex);
                animation.update(delta);
                if (!animation.isFinished()) break;
                sequenceIndex++;
            }
        } else if (mode == Mode.PARALLEL) {
            for (int i = 0; i < children.size(); i++) {
                PlayableAnimation animation = children.get(i);
                if (!animation.isFinished()) animation.update(delta);
            }
        } else {
            updateStagger(delta);
        }
    }

    @Override
    public boolean isFinished() {
        if (cancelled) return true;
        if (mode == Mode.SEQUENCE) return sequenceIndex >= children.size();
        if (mode == Mode.STAGGER) {
            for (int i = 0; i < children.size(); i++) {
                if (staggerElapsedSeconds < staggerStartTimes.getFloat(i)
                        || !children.get(i).isFinished()) return false;
            }
            return true;
        }
        for (int i = 0; i < children.size(); i++) {
            if (!children.get(i).isFinished()) return false;
        }
        return true;
    }

    @Override
    public void cancel() {
        if (cancelled) return;
        cancelled = true;
        for (int i = 0; i < children.size(); i++) children.get(i).cancel();
    }

    private void updateStagger(float delta) {
        float previousElapsed = staggerElapsedSeconds;
        staggerElapsedSeconds += delta;
        for (int i = 0; i < children.size(); i++) {
            float start = staggerStartTimes.getFloat(i);
            if (staggerElapsedSeconds < start) break;

            PlayableAnimation animation = children.get(i);
            if (animation.isFinished()) continue;
            float animationDelta = previousElapsed < start
                    ? staggerElapsedSeconds - start
                    : delta;
            if (animationDelta > 0.0f) animation.update(animationDelta);
        }
    }

    private enum Mode {SEQUENCE, PARALLEL, STAGGER}

    /**
     * Simple allocation-free per-frame delay.
     */
    private static final class DelayAnimation implements PlayableAnimation {
        private final float duration;
        private float elapsed;
        private boolean cancelled;

        private DelayAnimation(float seconds) {
            duration = Float.isFinite(seconds) ? Math.max(0.0f, seconds) : 0.0f;
        }

        @Override
        public void update(float deltaSeconds) {
            if (cancelled) return;
            elapsed = Math.min(duration, elapsed + AnimationClock.sanitizeDelta(deltaSeconds));
        }

        @Override
        public boolean isFinished() {
            return cancelled || elapsed >= duration;
        }

        @Override
        public void cancel() {
            cancelled = true;
        }
    }
}