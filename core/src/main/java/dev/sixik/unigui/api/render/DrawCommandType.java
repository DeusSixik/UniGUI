package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Type of a command in a retained draw list.
 *
 * <p>{@link DrawCommand} holds a shared set of fields, while this enum tells the backend which of them
 * to interpret: bounds/paint for a rectangle, texture/uv for an image, shader/uniforms for a shader command,
 * and so on.</p>
 */
@AiDoc(
        summary = "Enumeration of draw command categories recorded into DrawList.",
        purpose = "Informs RenderBackend which payload fields in DrawCommand (bounds, paint, texture, uv, shader, path, mesh) must be processed.",
        useWhen = {
                "Differentiating command processing inside a RenderBackend drawing loop.",
                "Instantiating or recycling DrawCommand objects via DrawList#obtain(DrawCommandType)."
        },
        criticalRules = {
                "Backends must exhaustively handle or gracefully ignore all command types.",
                "PUSH_CLIP and POP_CLIP commands must always be processed in matching pairs."
        },
        related = {"DrawCommand", "DrawList", "RenderBackend"}
)
public enum DrawCommandType {
    /**
     * Rectangle without rounded corners.
     */
    RECT,
    /**
     * Rectangle with rounded corners.
     */
    ROUNDED_RECT,
    /**
     * Line between two points.
     */
    LINE,
    /**
     * Ellipse or circle within bounds.
     */
    CIRCLE,
    /**
     * Vector path.
     */
    PATH,
    /**
     * Plain or rich text.
     */
    TEXT,
    /**
     * Texture within bounds/uv.
     */
    TEXTURE,
    /**
     * Arbitrary textured quad with four positions and UVs.
     */
    TEXTURED_QUAD,
    /**
     * Start of a clip/scissor region.
     */
    PUSH_CLIP,
    /**
     * End of the most recent clip/scissor region.
     */
    POP_CLIP,
    /**
     * Arbitrary triangle mesh.
     */
    MESH,
    /**
     * Quad drawn using a shader.
     */
    SHADER,
    /**
     * Low-level draw command marker/placeholder.
     */
    DRAW_CMD,
    /**
     * Backend callback via {@link CustomDraw}.
     */
    CUSTOM
}
