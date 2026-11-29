package dev.sixik.unigui.api.animation;

/**
 * Typed blending rule between two values.
 *
 * <p>This interface allows {@link Tween} to operate on any user-defined type without knowing its
 * internal structure. An interpolator is typically declared once as a constant and reused:</p>
 *
 * <pre>{@code
 * Interpolator<Point> POINTS = (start, end, progress) -> new Point(
 *         start.x() + (end.x() - start.x()) * progress,
 *         start.y() + (end.y() - start.y()) * progress);
 * }</pre>
 *
 * <p>For hot numeric paths, prefer primitive specializations
 * {@link FloatInterpolator} and {@link IntInterpolator} to avoid boxing overhead.</p>
 */
@FunctionalInterface
public interface Interpolator<T> {
    /**
     * Interpolates a value for progress in 0..1.
     *
     * <p>Implementations must not mutate {@code start} or {@code end}: {@link Tween} retains these
     * references for subsequent frames and retargeting.</p>
     */
    T interpolate(T start, T end, float progress);
}
