package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;

/**
 * Vertex of an arbitrary {@link DrawMesh}.
 *
 * <p>The color is snapshotted in the constructor so subsequent mutations to a mutable color object do not
 * alter an already recorded draw command.</p>
 *
 * @param x     vertex X coordinate
 * @param y     vertex Y coordinate
 * @param u     texture U coordinate
 * @param v     texture V coordinate
 * @param color vertex color
 */
@AiDoc(
        summary = "Individual vertex descriptor combining position (x, y), texture coordinates (u, v), and vertex tint color.",
        purpose = "Constitutes the basic building block of DrawMesh geometry.",
        useWhen = {
                "Constructing custom meshes or triangle lists.",
                "Consuming vertex output from RibbonMesh tessellation."
        },
        criticalRules = {
                "Vertex colors are defensively snapshotted upon creation to prevent external mutation.",
                "UV coordinates default to 0.0 when using the position-and-color constructor."
        },
        related = {"DrawMesh", "DrawPoint", "RibbonMesh"}
)
public record DrawVertex(float x, float y, float u, float v, ColorView color) {
    /**
     * Normalizes vertex color into an immutable snapshot.
     */
    public DrawVertex {
        color = color == null ? new MutableColor() : new MutableColor(color.r(), color.g(), color.b(), color.a());
    }

    /**
     * Creates a vertex without explicit texture coordinates.
     *
     * @param x     X coordinate
     * @param y     Y coordinate
     * @param color vertex color
     */
    public DrawVertex(float x, float y, ColorView color) {
        this(x, y, 0.0f, 0.0f, color);
    }

    /**
     * Creates an independent copy of the vertex.
     *
     * @return new vertex with the same values
     */
    public DrawVertex copy() {
        return new DrawVertex(x, y, u, v, color);
    }
}