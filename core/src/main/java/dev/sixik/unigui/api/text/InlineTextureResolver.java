package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.render.TextureHandle;

/**
 * Provider of texture handles for marker-based inline icons.
 *
 * <p>The resolver receives a string id and a normalized size in UI pixels. This allows plugging in
 * Minecraft assets, SDM shop assets, or any mod-provided source without coupling {@code api.text}
 * to a specific backend.</p>
 *
 * @see InlineContentResolvers#textureMarkers(InlineTextureResolver)
 */
@AiDoc(
        summary = "Provider interface resolving string asset ids and requested UI pixel dimensions into TextureHandle instances.",
        purpose = "Decouples marker-based inline icon resolution in api.text from concrete asset/texture backends.",
        useWhen = {"Supplying textures to InlineContentResolvers.textureMarkers or InlineMarkerHandler.textures."},
        related = {"InlineContentResolvers", "InlineMarkerHandler", "TextureHandle"}
)
@FunctionalInterface
public interface InlineTextureResolver {
    /**
     * Returns a texture handle for an inline marker.
     *
     * @param id     id from the marker without the {@code icon:} or {@code texture:} prefix
     * @param width  requested width in UI pixels
     * @param height requested height in UI pixels
     * @return texture handle, or {@code null} if the marker should remain literal text
     */
    TextureHandle resolve(String id, int width, int height);
}
