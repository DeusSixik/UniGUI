package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;

/**
 * Transition for an RGBA color.
 *
 * <p>{@code ColorTransition} decomposes the color into four independent {@link FloatTransition}
 * instances: red, green, blue, and alpha. This allows it to share the same {@link TransitionSpec},
 * easing, repeat, and yoyo behavior as scalar numeric properties.</p>
 *
 * <p>Results are written into a caller-provided {@link MutableColor} to avoid allocating a new color
 * on every frame. This matters for UI animations that may tick hundreds of times per second across
 * a large widget tree.</p>
 *
 * <pre>{@code
 * ColorTransition transition = new ColorTransition(oldColor, newColor,
 *         TransitionSpec.of(0.25f, AnimationEasing.EASE_OUT));
 * transition.tick(deltaSeconds, widget.background());
 * }</pre>
 *
 * @see FloatTransition
 * @see TransitionSpec
 */
public final class ColorTransition {
    private final FloatTransition red;
    private final FloatTransition green;
    private final FloatTransition blue;
    private final FloatTransition alpha;

    /**
     * Creates a transition between two colors.
     *
     * @param start starting color; {@code null} defaults to transparent black
     * @param end   target color; {@code null} falls back to {@code start}
     * @param spec  transition timing; {@code null} defaults to {@link TransitionSpec#DEFAULT}
     */
    public ColorTransition(ColorView start, ColorView end, TransitionSpec spec) {
        ColorView safeStart = start == null ? new MutableColor() : start;
        ColorView safeEnd = end == null ? safeStart : end;
        TransitionSpec normalized = spec == null ? TransitionSpec.DEFAULT : spec;
        this.red = new FloatTransition(safeStart.r(), safeEnd.r(), normalized);
        this.green = new FloatTransition(safeStart.g(), safeEnd.g(), normalized);
        this.blue = new FloatTransition(safeStart.b(), safeEnd.b(), normalized);
        this.alpha = new FloatTransition(safeStart.a(), safeEnd.a(), normalized);
    }

    /**
     * Checks whether all four color channels have finished.
     *
     * @return {@code true} if the red, green, blue, and alpha transitions have all finished
     */
    public boolean finished() {
        return red.finished() && green.finished() && blue.finished() && alpha.finished();
    }

    /**
     * Advances the transition and writes the resulting color into {@code target}.
     *
     * @param deltaSeconds frame delta time in seconds
     * @param target       mutable color to populate with the current value; {@code null} is ignored
     */
    public void tick(float deltaSeconds, MutableColor target) {
        if (target == null) return;
        target.set(
                red.tick(deltaSeconds),
                green.tick(deltaSeconds),
                blue.tick(deltaSeconds),
                alpha.tick(deltaSeconds));
    }

    /**
     * Forces the final color into {@code target}.
     *
     * <p>Useful when an owner stops a transition early and wants to guarantee the property is left
     * in a consistent final state.</p>
     *
     * @param target mutable color to populate with the final value; {@code null} is ignored
     */
    public void finish(MutableColor target) {
        if (target == null) return;
        target.set(red.finalValue(), green.finalValue(), blue.finalValue(), alpha.finalValue());
    }
}