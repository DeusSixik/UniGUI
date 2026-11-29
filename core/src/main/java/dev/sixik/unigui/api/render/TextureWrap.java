package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Wrapping mode for texture coordinates outside the {@code 0..1} range.
 */
@AiDoc(
        summary = "UV coordinate wrapping behaviors when sampling textures beyond the normalized 0.0 to 1.0 UV boundary.",
        purpose = "Defines edge tiling, repeating, or clamping behavior for UV texture coordinates.",
        useWhen = {
                "Use `CLAMP_TO_EDGE` for single UI icons, spritesheets, and standard 9-slice frames to prevent opposite edge bleeding.",
                "Use `REPEAT` for seamless scrolling backgrounds, tiled wallpaper panels, and pattern fills.",
                "Use `MIRRORED_REPEAT` for symmetric tiled textures where adjacent tiles mirror each other."
        },
        criticalRules = {
                "Default in UniGUI is `CLAMP_TO_EDGE`.",
                "When using `REPEAT` or `MIRRORED_REPEAT` on atlas sub-regions, wrapping must be handled via custom shader math or standalone textures; raw GL wrap modes repeat the entire texture atlas."
        },
        related = {"TextureOptions", "TextureHandle", "TextureFilter", "DrawScope"},
        examples = {
                @AiDoc.Example(
                        title = "Configure repeating wallpaper wrap",
                        order = 10,
                        code = """
                                TextureOptions tiled = TextureOptions.defaults().wrap(TextureWrap.REPEAT);
                                """)
        })
public enum TextureWrap {
    /**
     * Clamps coordinates to the texture edge.
     */
    CLAMP_TO_EDGE,

    /**
     * Repeats the texture.
     */
    REPEAT,

    /**
     * Repeats the texture, mirroring every second tile.
     */
    MIRRORED_REPEAT
}
