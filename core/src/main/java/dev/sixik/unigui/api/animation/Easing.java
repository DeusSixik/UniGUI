package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.*;

/**
 * Maps linear animation progress into a curve with a desired motion profile.
 *
 * <p>An easing controls only time progression and is independent of the animated value type.
 * The same easing can be shared across {@link FloatTransition}, {@link IntTransition}, and any
 * {@link Tween}. Value interpolation itself is performed by {@link FloatInterpolator},
 * {@link IntInterpolator}, or {@link Interpolator}.</p>
 *
 * <p>Standard named curves live in {@link AnimationEasing}. For a curve defined by control
 * points, use {@link #cubicBezier(float, float, float, float)}. The output is intentionally not
 * clamped: elastic, back, and custom functions may overshoot outside 0..1.</p>
 *
 * <pre>{@code
 * Easing cubicIn = progress -> progress * progress * progress;
 * Easing material = Easing.cubicBezier(0.4f, 0.0f, 0.2f, 1.0f);
 * TransitionSpec transition = TransitionSpec.of(0.35f, material);
 * }</pre>
 */
@AiDoc(
        summary = "Functional time-warping curve mapping linear 0..1 progress to eased progress.",
        purpose = "Decouples timing curves (named presets, cubic-bezier, or custom lambdas) from value interpolation.",
        useWhen = {
                "Supply a timing curve to TransitionSpec or SplineKeyframe.",
                "Create CSS-compatible cubic-bezier curves via Easing.cubicBezier(x1, y1, x2, y2)."
        },
        criticalRules = {
                "cubicBezier x1 and x2 must be finite and within 0..1; y1 and y2 may overshoot outside 0..1.",
                "apply(float) output is intentionally unclamped to allow overshoot effects."
        },
        related = {"AnimationEasing", "TransitionSpec", "SplineKeyframe"})
@WikiPage(
        title = "Easing",
        slug = "easing",
        category = "<key:core.animation.category>",
        summary = "<key:easing.summary>",
        order = 40)
@WikiSection(title = "<key:easing.section.overview.title>", markdown = "<key:easing.section.overview.body>", order = 10)
@WikiExample(title = "<key:easing.example.basic.title>", code = "<key:easing.example.basic.code>", order = 10)
@WikiLink(label = "TransitionSpec", target = "page:transition-spec")
@WikiLink(label = "Tween", target = "page:tween")
@FunctionalInterface
public interface Easing {
    /**
     * Number of Newton-Raphson iterations when solving for the cubic-bezier parameter.
     */
    int BEZIER_NEWTON_ITERATIONS = 8;
    /**
     * Number of bisection fallback iterations for a stable cubic-bezier solution.
     */
    int BEZIER_BISECTION_ITERATIONS = 12;
    /**
     * Threshold below which the derivative is considered too small for Newton-Raphson.
     */
    float BEZIER_DERIVATIVE_EPSILON = 0.000001f;

    /**
     * Creates a cubic-bezier easing from two inner control points.
     *
     * <p>The start and end points are fixed at {@code (0, 0)} and {@code (1, 1)}. Coordinates
     * {@code x1}/{@code x2} are constrained to 0..1 so the X coordinate of the curve is monotonic
     * and yields a unique parameter for every progress value. Solving uses Newton-Raphson first,
     * falling back to bisection for stability.</p>
     *
     * <p>Y coordinates may lie outside 0..1 to express overshoot curves. Invalid coordinates throw
     * {@link IllegalArgumentException} at creation time rather than during rendering.</p>
     *
     * @param x1 X coordinate of the first inner control point in 0..1
     * @param y1 Y coordinate of the first inner control point
     * @param x2 X coordinate of the second inner control point in 0..1
     * @param y2 Y coordinate of the second inner control point
     * @return immutable easing function
     * @throws IllegalArgumentException if any coordinate is non-finite or X is outside 0..1
     */
    static Easing cubicBezier(float x1, float y1, float x2, float y2) {
        validateBezierCoordinate("x1", x1, true);
        validateBezierCoordinate("y1", y1, false);
        validateBezierCoordinate("x2", x2, true);
        validateBezierCoordinate("y2", y2, false);
        return new CubicBezierEasing(x1, y1, x2, y2);
    }

    /**
     * Clamps a value to the range 0..1.
     *
     * @param value input value
     * @return finite progress in 0..1; non-finite values become 0
     */
    static float clamp01(float value) {
        if (!Float.isFinite(value)) return 0.0f;
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static void validateBezierCoordinate(String name, float value, boolean horizontal) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("Cubic-bezier coordinate '" + name + "' must be finite.");
        }
        if (horizontal && (value < 0.0f || value > 1.0f)) {
            throw new IllegalArgumentException("Cubic-bezier coordinate '" + name + "' must be in range 0..1.");
        }
    }

    /**
     * Evaluates the eased progress for a linear progress input.
     *
     * @param progress linear progress in 0..1
     * @return transformed progress; may extend outside 0..1
     */
    float apply(float progress);

    /**
     * Allocation-free cubic-bezier implementation during {@link #apply(float)}.
     */
    final class CubicBezierEasing implements Easing {
        private final float ax;
        private final float bx;
        private final float cx;
        private final float ay;
        private final float by;
        private final float cy;

        private CubicBezierEasing(float x1, float y1, float x2, float y2) {
            cx = 3.0f * x1;
            bx = 3.0f * (x2 - x1) - cx;
            ax = 1.0f - cx - bx;
            cy = 3.0f * y1;
            by = 3.0f * (y2 - y1) - cy;
            ay = 1.0f - cy - by;
        }

        @Override
        public float apply(float progress) {
            float x = clamp01(progress);
            if (x <= 0.0f || x >= 1.0f) return x;

            float parameter = x;
            boolean converged = false;
            for (int iteration = 0; iteration < BEZIER_NEWTON_ITERATIONS; iteration++) {
                float error = sampleX(parameter) - x;
                if (Math.abs(error) <= 0.00001f) {
                    converged = true;
                    break;
                }
                float derivative = sampleXDerivative(parameter);
                if (Math.abs(derivative) < BEZIER_DERIVATIVE_EPSILON) break;

                float next = parameter - error / derivative;
                if (next < 0.0f || next > 1.0f) break;
                parameter = next;
            }
            if (!converged && Math.abs(sampleX(parameter) - x) > 0.00001f) {
                parameter = solveByBisection(x);
            }
            return sampleY(parameter);
        }

        private float solveByBisection(float x) {
            float lower = 0.0f;
            float upper = 1.0f;
            for (int iteration = 0; iteration < BEZIER_BISECTION_ITERATIONS; iteration++) {
                float middle = (lower + upper) * 0.5f;
                if (sampleX(middle) < x) lower = middle;
                else upper = middle;
            }
            return (lower + upper) * 0.5f;
        }

        private float sampleX(float t) {
            return ((ax * t + bx) * t + cx) * t;
        }

        private float sampleY(float t) {
            return ((ay * t + by) * t + cy) * t;
        }

        private float sampleXDerivative(float t) {
            return (3.0f * ax * t + 2.0f * bx) * t + cx;
        }
    }
}