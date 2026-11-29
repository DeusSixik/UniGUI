package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.ColorView;

/**
 * Describes a text fill that the backend applies to glyphs instead of a plain RGB color.
 *
 * <p>When a brush is set, its RGB serves as the primary text color: {@link TextRun#color()} and
 * the paint color no longer multiply the fill color, contributing only their alpha components.
 * This allows clean gradients and future shader/text effects without unintended tinting from the
 * widget color.</p>
 *
 * <p>On backends without brush support, the value falls back to the regular paint/run color.
 * The Minecraft backend supports {@link LinearGradientTextBrush} for both SDF and vanilla font paths.</p>
 */
@AiDoc(
        summary = "Procedural fill brush for styling text glyphs with solid colors, multi-color linear gradients, or custom shaders.",
        purpose = "Allows rich visual fills on text without altering glyph geometry.",
        useWhen = {"Applying gradients or textured fills across RichText runs."},
        related = {"SolidTextBrush", "LinearGradientTextBrush", "RichText"}
)
public interface TextBrush {
    /**
     * Creates a solid brush. Usually {@link TextRun#color()} is sufficient, but this variant is
     * convenient for APIs where all fill options share a single type.
     */
    static TextBrush solid(ColorView color) {
        return new SolidTextBrush(color);
    }

    /**
     * Creates a linear gradient stretched across the text command's bounds.
     *
     * @param startColor   color at the start of the direction
     * @param endColor     color at the end of the direction
     * @param angleDegrees direction angle in degrees; {@code 0} runs left-to-right,
     *                     {@code 90} runs top-to-bottom
     * @return gradient brush
     */
    static TextBrush linearGradient(ColorView startColor, ColorView endColor, float angleDegrees) {
        return new LinearGradientTextBrush(startColor, endColor, angleDegrees);
    }

    /**
     * Parses an XML/XAML brush string.
     *
     * <p>Supports {@code solid(#RRGGBB)}, bare {@code #RRGGBB}, and
     * {@code linear-gradient(#RRGGBB, #RRGGBB, angle)}. An empty string or {@code none}
     * returns {@code null}, clearing the brush.</p>
     *
     * @param value string representation of the brush
     * @return parsed brush, or {@code null}
     */
    static TextBrush parse(String value) {
        return TextBrushParser.parse(value);
    }

    /**
     * Creates an immutable snapshot of a color so rich text is unaffected by subsequent MutableColor mutations.
     */
    static ColorView snapshot(ColorView color) {
        return color == null ? null : new ColorSnapshot(color.r(), color.g(), color.b(), color.a());
    }

    /**
     * Creates a color snapshot or returns opaque white as a neutral fill color.
     */
    static ColorView snapshotOrWhite(ColorView color) {
        return color == null ? new ColorSnapshot(1.0f, 1.0f, 1.0f, 1.0f) : snapshot(color);
    }

    /**
     * Creates an independent copy of the brush for immutable rich-text snapshots.
     *
     * @return copy of the brush
     */
    TextBrush copy();

    /**
     * Immutable snapshot of a brush color.
     */
    record ColorSnapshot(float r, float g, float b, float a) implements ColorView {
    }
}