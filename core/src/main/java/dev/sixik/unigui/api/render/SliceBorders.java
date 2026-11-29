package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.Objects;

/**
 * Immutable nine-slice border insets measured in texture pixels.
 *
 * <p>Used by widgets when {@code ImageFit.NINE_SLICE} is selected for a background texture:
 * corners are drawn unscaled, edges stretch along one axis, and the center stretches along both.
 * Zero borders degenerate into a regular stretch.</p>
 *
 * @param left   left border in texture pixels
 * @param top    top border in texture pixels
 * @param right  right border in texture pixels
 * @param bottom bottom border in texture pixels
 * @see NineSlice
 * @see ImageFit#NINE_SLICE
 */
@AiDoc(
        summary = "Immutable nine-slice border inset metrics measured in native texture pixels.",
        purpose = "Specifies unscaled corner dimensions for nine-slice panel rendering.",
        useWhen = {
                "Define nine-slice border insets for widget visual surfaces via `SliceBorders.all(border)` or `SliceBorders.symmetric(h, v)`.",
                "Build a NineSlice directly from borders using `slice(TextureHandle)`."
        },
        criticalRules = {
                "Values are in raw texture pixels, not screen UI pixels.",
                "Negative insets are sanitized to 0.0.",
                "Zero borders (`isZero()`) degrade nine-slice rendering to a simple stretch."
        },
        related = {"NineSlice", "ImageFit", "TextureHandle", "DrawScope"},
        examples = {
                @AiDoc.Example(
                        title = "Create uniform slice borders",
                        order = 10,
                        code = """
                                SliceBorders borders = SliceBorders.all(6.0f);
                                NineSlice slice = borders.slice(texture);
                                """)
        })
public record SliceBorders(float left, float top, float right, float bottom) {
    /**
     * Zero borders: nine-slice degenerates into a stretch.
     */
    public static final SliceBorders ZERO = new SliceBorders(0.0f, 0.0f, 0.0f, 0.0f);

    public SliceBorders {
        left = sanitize(left);
        top = sanitize(top);
        right = sanitize(right);
        bottom = sanitize(bottom);
    }

    /**
     * Creates uniform borders on all four sides.
     *
     * @param border border width in texture pixels
     * @return new borders
     */
    public static SliceBorders all(float border) {
        return new SliceBorders(border, border, border, border);
    }

    /**
     * Creates symmetric horizontal and vertical borders.
     *
     * @param horizontal left/right borders
     * @param vertical   top/bottom borders
     * @return new borders
     */
    public static SliceBorders symmetric(float horizontal, float vertical) {
        return new SliceBorders(horizontal, vertical, horizontal, vertical);
    }

    private static float sanitize(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }

    /**
     * Checks whether all borders are zero.
     *
     * @return {@code true} if nine-slice will degenerate into a stretch
     */
    public boolean isZero() {
        return left == 0.0f && top == 0.0f && right == 0.0f && bottom == 0.0f;
    }

    /**
     * Builds a {@link NineSlice} for a texture using these borders.
     *
     * @param texture source texture
     * @return nine-slice for {@link DrawScope#nineSlice}
     */
    public NineSlice slice(TextureHandle texture) {
        return NineSlice.of(Objects.requireNonNull(texture, "texture"), left, top, right, bottom);
    }
}
