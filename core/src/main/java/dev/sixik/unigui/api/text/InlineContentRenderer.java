package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.TextureHandle;

/**
 * Renderer for a single atomic inline span inside {@link RichText}.
 *
 * <p>The renderer is invoked after text layout and receives an {@link InlineContentContext} with
 * the final bounds. It can draw a texture, icon, shape, or any short sequence of draw commands
 * without turning the inline content into a separate widget.</p>
 *
 * <pre>{@code
 * RichText text = RichText.builder()
 *         .append("Status ")
 *         .inline("status:ok", "[ok]", 10.0f, 10.0f, (draw, context) ->
 *                 draw.circle(context.x(), context.y(), context.width(), context.height(),
 *                         Paint.fill(context.color())))
 *         .build();
 * }</pre>
 *
 * @see InlineContentSpan
 * @see InlineContentContext
 */
@AiDoc(
        summary = "Procedural rendering callback for drawing InlineContentSpan instances.",
        purpose = "Receives calculated bounding coordinates during layout and executes drawing via DrawScope.",
        useWhen = {"Implementing custom drawing for inline items (e.g. animated icons or item stacks)."},
        related = {"InlineContentSpan", "DrawScope", "InlineContentContext"}
)
@FunctionalInterface
public interface InlineContentRenderer {
    /**
     * No-op renderer for safely producing no visual output.
     */
    InlineContentRenderer NOOP = (draw, context) -> {
    };

    /**
     * Renderer that draws a texture without tinting it with the text color.
     *
     * <p>The paint alpha is preserved (so fade animations continue to work) while RGB is replaced
     * with white, keeping colored icons consistent with their source texture inside colored text.</p>
     *
     * @param texture texture handle; if {@code null}, the span reserves space but draws nothing
     * @return texture renderer
     */
    static InlineContentRenderer texture(TextureHandle texture) {
        return texture(texture, false);
    }

    /**
     * Renderer that draws a texture.
     *
     * @param texture texture handle; if {@code null}, the span reserves space but draws nothing
     * @param tint    {@code true} to multiply the texture by the text color (suitable for monochrome
     *                glyph icons), {@code false} to preserve original texture colors while respecting alpha
     * @return texture renderer
     */
    static InlineContentRenderer texture(TextureHandle texture, boolean tint) {
        if (texture == null) return NOOP;
        return (draw, context) -> draw.texture(texture, context.x(), context.y(), context.width(), context.height(),
                tint ? context.tintPaint() : context.untintedPaint());
    }

    /**
     * Draws the inline content within the precomputed bounds.
     *
     * @param draw    current widget draw scope
     * @param context final position, size, and paint of the inline span
     */
    void render(DrawScope draw, InlineContentContext context);
}
