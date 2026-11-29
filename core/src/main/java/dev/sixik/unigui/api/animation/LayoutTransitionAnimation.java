package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.*;

/**
 * Additive visual offset for FLIP layout-position animations.
 *
 * <p>Layout immediately commits the widget's final bounds, while this animation temporarily shifts
 * its visual rendering back to the previous position and eases the offset down to zero.
 * Layout sizing and hit-testing continue to use the up-to-date layout bounds.</p>
 *
 * <p>This class allocates no temporary objects during {@link #update(float)} and composes safely
 * with other transform effects such as shake.</p>
 */
@AiDoc(
        summary = "Allocation-free FLIP visual offset animation that eases from a previous layout position to zero.",
        purpose = "Smooths layout reflows visually while keeping hit-testing and layout bounds immediately up to date.",
        useWhen = {
                "Animate a widget from its old layout position to its new arranged bounds without altering layout state.",
                "Layer visual position offsets additively alongside ShakeAnimation."
        },
        criticalRules = {
                "Cancelling or finishing immediately snaps offsetX and offsetY to 0.",
                "Does not mutate widget bounds directly; owners read offsetX() and offsetY()."
        },
        related = {"PlayableAnimation", "AnimationController", "ShakeAnimation"})
@WikiPage(
        title = "LayoutTransitionAnimation",
        slug = "layout-transition-animation",
        category = "<key:core.animation.category>",
        summary = "<key:layout.transition.animation.summary>",
        order = 90)
@WikiSection(title = "<key:layout.transition.animation.section.overview.title>", markdown = "<key:layout.transition.animation.section.overview.body>", order = 10)
@WikiExample(title = "<key:layout.transition.animation.example.basic.title>", code = "<key:layout.transition.animation.example.basic.code>", order = 10)
@WikiLink(label = "AnimationController", target = "page:animation-controller")
@WikiLink(label = "WidgetBase", target = "page:widget-base")
public final class LayoutTransitionAnimation implements PlayableAnimation {
    private final float startOffsetX;
    private final float startOffsetY;
    private final float durationSeconds;
    private final Easing easing;
    private float elapsedSeconds;
    private float offsetX;
    private float offsetY;
    private boolean finished;

    public LayoutTransitionAnimation(float offsetX,
                                     float offsetY,
                                     float durationSeconds,
                                     Easing easing) {
        this.startOffsetX = finite(offsetX);
        this.startOffsetY = finite(offsetY);
        this.durationSeconds = Float.isFinite(durationSeconds)
                ? Math.max(0.0f, durationSeconds)
                : 0.0f;
        this.easing = easing == null ? AnimationEasing.LINEAR : easing;
        this.offsetX = this.startOffsetX;
        this.offsetY = this.startOffsetY;
        if (this.durationSeconds <= 0.0f
                || (this.startOffsetX == 0.0f && this.startOffsetY == 0.0f)) {
            finish();
        }
    }

    private static float finite(float value) {
        return Float.isFinite(value) ? value : 0.0f;
    }

    /**
     * @return current horizontal offset relative to the new layout bounds
     */
    public float offsetX() {
        return offsetX;
    }

    /**
     * @return current vertical offset relative to the new layout bounds
     */
    public float offsetY() {
        return offsetY;
    }

    /**
     * @return transition duration in seconds
     */
    public float durationSeconds() {
        return durationSeconds;
    }

    /**
     * @return normalized progress from {@code 0} to {@code 1}
     */
    public float progress() {
        return durationSeconds <= 0.0f
                ? 1.0f
                : Easing.clamp01(elapsedSeconds / durationSeconds);
    }

    @Override
    public void update(float deltaSeconds) {
        if (finished) return;
        float delta = AnimationClock.sanitizeDelta(deltaSeconds);
        if (delta <= 0.0f) return;

        elapsedSeconds = Math.min(durationSeconds, elapsedSeconds + delta);
        float remaining = 1.0f - easing.apply(progress());
        offsetX = startOffsetX * remaining;
        offsetY = startOffsetY * remaining;
        if (elapsedSeconds >= durationSeconds) finish();
    }

    @Override
    public boolean isFinished() {
        return finished;
    }

    @Override
    public void cancel() {
        finish();
    }

    private void finish() {
        elapsedSeconds = durationSeconds;
        offsetX = 0.0f;
        offsetY = 0.0f;
        finished = true;
    }
}
