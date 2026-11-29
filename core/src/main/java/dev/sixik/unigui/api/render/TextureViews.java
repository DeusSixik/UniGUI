package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.MutableRect;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.List;

/**
 * Internal helpers for texture views: UV composition and view expansion in draw commands.
 *
 * <p>A view ({@link TextureRegion}, {@link AnimatedTexture}) never reaches the backend directly:
 * backends bind only physical handles or resolve {@link TextureHandle#id()}. Therefore {@link DrawList}
 * replaces the view with its physical texture ({@link TextureHandle#base()}) and remaps the command's
 * UVs into the view's sub-region.</p>
 */
@AiDoc(
        summary = "Package-private helper utilities resolving texture view hierarchies (TextureRegion, AnimatedTexture) to base textures and remapped UVs.",
        purpose = "Flattens nested texture views during DrawList recording so render backends only bind physical textures.",
        useWhen = {
                "Composing nested UV regions relative to a physical base texture.",
                "Expanding DrawCommand texture references in DrawList before backend submission."
        },
        related = {"TextureHandle", "TextureRegion", "AnimatedTexture", "DrawList"}
)
final class TextureViews {
    private TextureViews() {
    }

    /**
     * Computes the UV region occupied by a view within the physical texture.
     *
     * <p>If the parent is itself a view, the region is nested into its current region so a region
     * inside an animation or a region of a region yields the correct result.</p>
     *
     * @param parent  parent view or texture
     * @param u       normalized region start U within parent
     * @param v       normalized region start V within parent
     * @param uWidth  normalized region width within parent
     * @param vHeight normalized region height within parent
     * @param out     destination for the result relative to {@code parent.base()}
     */
    static void compose(TextureHandle parent, float u, float v, float uWidth, float vHeight, MutableRect out) {
        if (parent.resolveUv(out)) {
            float parentU = out.x();
            float parentV = out.y();
            float parentWidth = out.width();
            float parentHeight = out.height();
            out.set(parentU + u * parentWidth, parentV + v * parentHeight,
                    uWidth * parentWidth, vHeight * parentHeight);
        } else {
            out.set(u, v, uWidth, vHeight);
        }
    }

    /**
     * If the command's texture is a view, replaces it with the physical texture and remaps UVs.
     *
     * <p>Regular handles pass through without allocations (cost: one virtual call).
     * For {@link DrawCommandType#MESH}, a new mesh is created because the original may belong to the caller.</p>
     *
     * @param command command already owned by the draw list
     * @param scratch temporary rectangle reused across calls
     */
    static void resolve(DrawCommand command, MutableRect scratch) {
        TextureHandle texture = command.texture();
        if (texture == null || !texture.resolveUv(scratch)) return;
        float ru = scratch.x();
        float rv = scratch.y();
        float rw = scratch.width();
        float rh = scratch.height();

        switch (command.type()) {
            case TEXTURE -> {
                var uv = command.uv();
                command.uv(ru + uv.x() * rw, rv + uv.y() * rh, uv.width() * rw, uv.height() * rh);
            }
            case TEXTURED_QUAD -> command.texturedQuad(
                    command.quadX1(), command.quadY1(), command.quadX2(), command.quadY2(),
                    command.quadX3(), command.quadY3(), command.quadX4(), command.quadY4(),
                    ru + command.quadU1() * rw, rv + command.quadV1() * rh,
                    ru + command.quadU2() * rw, rv + command.quadV2() * rh,
                    ru + command.quadU3() * rw, rv + command.quadV3() * rh,
                    ru + command.quadU4() * rw, rv + command.quadV4() * rh);
            case MESH -> {
                DrawMesh mesh = command.mesh();
                if (mesh != null) command.meshOwned(remap(mesh, ru, rv, rw, rh));
            }
            default -> {
                // Other command types do not use the command's texture UVs.
            }
        }
        command.texture(texture.base());
    }

    private static DrawMesh remap(DrawMesh mesh, float ru, float rv, float rw, float rh) {
        List<DrawVertex> source = mesh.vertices();
        ObjectArrayList<DrawVertex> mapped = new ObjectArrayList<>(source.size());
        for (int i = 0, size = source.size(); i < size; i++) {
            DrawVertex vertex = source.get(i);
            mapped.add(new DrawVertex(vertex.x(), vertex.y(),
                    ru + vertex.u() * rw, rv + vertex.v() * rh, vertex.color()));
        }
        return DrawMesh.owned(mapped);
    }
}
