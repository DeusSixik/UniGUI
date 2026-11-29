package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;

/**
 * Linear gradient brush for SDF text.
 *
 * <p>The gradient is evaluated in the coordinate space of the text command's bounds rather than
 * per glyph. This gives the string a cohesive fill: at {@code 0} degrees the color progresses
 * left-to-right across the entire text, and at {@code 90} degrees top-to-bottom. In the Minecraft
 * SDF backend, color is interpolated via vertex colors so SDF anti-aliasing remains intact.</p>
 *
 * @param startColor   color at the start of the gradient direction
 * @param endColor     color at the end of the gradient direction
 * @param angleDegrees direction angle in degrees; {@code 0} is left-to-right, {@code 90} is top-to-bottom
 */
@AiDoc(
        summary = "Linear multi-stop or two-color gradient implementation of TextBrush.",
        purpose = "Interpolates colors along a directional angle across text extent coordinates.",
        useWhen = {"Rendering gradient text headers, titles, or badges."},
        related = {"TextBrush", "RichText"}
)
public record LinearGradientTextBrush(ColorView startColor, ColorView endColor,
                                      float angleDegrees) implements TextBrush {
    public LinearGradientTextBrush {
        startColor = TextBrush.snapshotOrWhite(startColor);
        endColor = TextBrush.snapshotOrWhite(endColor);
        angleDegrees = Float.isFinite(angleDegrees) ? angleDegrees : 0.0f;
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) return 0.0f;
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    @Override
    public TextBrush copy() {
        return new LinearGradientTextBrush(startColor, endColor, angleDegrees);
    }

    /**
     * Returns the normalized position of a point along the gradient axis.
     *
     * @param x      x-coordinate of the point in UI space
     * @param y      y-coordinate of the point in UI space
     * @param bounds bounds of the text command
     * @return value between {@code 0} and {@code 1}
     */
    public float factor(float x, float y, RectView bounds) {
        if (bounds == null) return 0.5f;
        double radians = Math.toRadians(angleDegrees);
        float dirX = (float) Math.cos(radians);
        float dirY = (float) Math.sin(radians);
        float width = Math.abs(bounds.width());
        float height = Math.abs(bounds.height());
        float range = Math.abs(width * dirX) + Math.abs(height * dirY);
        if (range <= 0.0001f) return 0.5f;
        float centerX = bounds.x() + bounds.width() * 0.5f;
        float centerY = bounds.y() + bounds.height() * 0.5f;
        float projection = (x - centerX) * dirX + (y - centerY) * dirY;
        return clamp01((projection / range) + 0.5f);
    }

    /**
     * Computes the gradient color at a given point. Convenient for custom backends; hot paths may
     * compute components directly to avoid per-vertex object allocations.
     */
    public ColorView colorAt(float x, float y, RectView bounds) {
        float t = factor(x, y, bounds);
        return new TextBrush.ColorSnapshot(
                lerp(startColor.r(), endColor.r(), t),
                lerp(startColor.g(), endColor.g(), t),
                lerp(startColor.b(), endColor.b(), t),
                lerp(startColor.a(), endColor.a(), t));
    }
}