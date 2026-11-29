package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.render.TextureHandle;

/**
 * Handler for a single string marker type {@code {type:argument@size}}.
 *
 * <p>Registered in {@link InlineMarkers} under its type name. The parser has already split the
 * type, argument, and optional size; the handler is only responsible for creating the span.</p>
 *
 * <pre>{@code
 * InlineMarkers.register("key", (argument, size) -> {
 *     TextureHandle icon = KeyIcons.forBinding(argument);
 *     return icon == null ? null : InlineContentSpan.sized("key:" + argument, size, InlineContentRenderer.texture(icon));
 * });
 * // "Hold {key:key.attack} to move"
 * }</pre>
 */
@AiDoc(
        summary = "Factory turning one string marker type ({type:argument@size}) into an InlineContentSpan.",
        purpose = "Lets mods add new inline marker kinds (keys, items, fluids) without writing a parser.",
        useWhen = {"Registering a custom marker type through InlineMarkers.register."},
        criticalRules = {
                "Return null when the argument cannot be resolved: the marker is then kept as literal text.",
                "Give the span a stable id derived from the argument so equal markers produce equal RichText."
        },
        related = {"InlineMarkers", "InlineSize", "InlineContentSpan"}
)
@FunctionalInterface
public interface InlineMarkerHandler {
    /**
     * Handler that turns an argument into a textured icon.
     *
     * @param type     type name, used as the span id prefix
     * @param textures resolver returning a texture by id and pixel dimensions
     * @param tint     {@code true} to tint the icon with the text color
     * @return marker handler
     */
    static InlineMarkerHandler textures(String type, InlineTextureResolver textures, boolean tint) {
        String prefix = type == null || type.isBlank() ? "texture" : type;
        return (argument, size) -> {
            if (textures == null) return null;
            int width = Math.max(1, Math.round(size.pixelWidth(TextRun.DEFAULT_PIXEL_SIZE)));
            int height = Math.max(1, Math.round(size.pixelHeight(TextRun.DEFAULT_PIXEL_SIZE)));
            TextureHandle texture = textures.resolve(argument, width, height);
            if (texture == null) return null;
            return InlineContentSpan.sized(prefix + ":" + argument, size, InlineContentRenderer.texture(texture, tint));
        };
    }

    /**
     * Creates a span for a marker.
     *
     * @param argument the portion after {@code type:} without the size suffix, already trimmed
     * @param size     the size parsed from the {@code @...} suffix, or {@link InlineSize#DEFAULT} if omitted
     * @return the created span, or {@code null} if the marker cannot be resolved
     */
    InlineContentSpan create(String argument, InlineSize size);
}
