package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;

import java.util.Objects;

/**
 * Square icon that can be drawn at any point in the UI.
 *
 * <p>An icon is decoupled from widgets: docking tabs, window titles, menus, and buttons all accept the same
 * abstraction and render it into a {@code size x size} square. This removes the need to build a
 * {@code CanvasWidget} for every icon and allows atlases, glyphs, and procedural vector drawings to share
 * a single API.</p>
 *
 * <p>The {@code tint} parameter is the color suggested by the theme (e.g., muted for an inactive tab).
 * Monochrome icons ({@link #mask}, {@link #glyph}) are tinted completely by it, whereas colored icons
 * ({@link #texture}) and custom lambda drawers use only its alpha channel so inactive tab dimming and
 * drag fading work uniformly for any icon. Procedural icons can be supplied as plain lambdas.</p>
 */
@AiDoc(
        summary = "Lightweight functional abstraction for rendering square icons from textures, atlases, masks, glyphs, or procedural drawing.",
        purpose = "Allows dock tabs, window headers, buttons, and menus to render icons uniformly without wrapping them in widgets.",
        useWhen = {
                "Create colored icons via `UiIcon.texture(...)`, tinted masks via `UiIcon.mask(...)`, or font glyphs via `UiIcon.glyph(...)`.",
                "Provide a procedural vector icon using a lambda `(draw, x, y, size, tint) -> ...`."
        },
        criticalRules = {
                "`UiIcon.NONE` occupies zero space (`isNone() == true`) and draws nothing.",
                "Colored texture icons preserve their RGB colors and apply only `tint.a()`, while mask/glyph icons apply the full `tint`."
        },
        related = {"DrawScope", "TextureHandle", "ColorView"}
)
@FunctionalInterface
public interface UiIcon {
    /**
     * Empty icon placeholder: draws nothing and reserves no space.
     */
    UiIcon NONE = new UiIcon() {
        @Override
        public void draw(DrawScope draw, float x, float y, float size, ColorView tint) {
        }

        @Override
        public boolean isNone() {
            return true;
        }
    };

    /**
     * Colored icon from a full texture. Texture colors are preserved; only alpha is taken from the theme tint.
     *
     * @param texture icon texture
     * @return icon
     */
    static UiIcon texture(TextureHandle texture) {
        return texture(texture, 0.0f, 0.0f, 1.0f, 1.0f);
    }

    /**
     * Colored icon from an atlas region. Texture colors are preserved; only alpha is taken from the theme tint.
     *
     * @param texture atlas texture
     * @param u       left boundary of the region in {@code 0..1} range
     * @param v       top boundary of the region in {@code 0..1} range
     * @param uWidth  region width in {@code 0..1} range
     * @param vHeight region height in {@code 0..1} range
     * @return icon
     */
    static UiIcon texture(TextureHandle texture, float u, float v, float uWidth, float vHeight) {
        Objects.requireNonNull(texture, "texture");
        return (draw, x, y, size, tint) -> draw.textureTinted(texture,
                new TexturePlacement(x, y, size, size, u, v, uWidth, vHeight), 0.0f,
                new MutableColor(1.0f, 1.0f, 1.0f, tint.a()));
    }

    /**
     * Monochrome mask icon: the entire texture is tinted with the theme color.
     *
     * @param texture white/alpha icon mask
     * @return icon
     */
    static UiIcon mask(TextureHandle texture) {
        Objects.requireNonNull(texture, "texture");
        return (draw, x, y, size, tint) -> draw.textureTinted(texture,
                new TexturePlacement(x, y, size, size, 0.0f, 0.0f, 1.0f, 1.0f), 0.0f, tint);
    }

    /**
     * Icon from a short text glyph (icon-font character or emoji), tinted with the theme color.
     *
     * @param glyph text rendered inside the square
     * @return icon
     */
    static UiIcon glyph(String glyph) {
        String text = glyph == null ? "" : glyph;
        if (text.isEmpty()) return NONE;
        return (draw, x, y, size, tint) -> draw.text(text, x, y, size, size, Paint.fill(tint));
    }

    /**
     * Draws the icon inside a square.
     *
     * @param draw drawing scope
     * @param x    left edge of the square
     * @param y    top edge of the square
     * @param size square side length in UI pixels
     * @param tint theme-suggested color
     */
    void draw(DrawScope draw, float x, float y, float size, ColorView tint);

    /**
     * Returns {@code true} for {@link #NONE}: such an icon occupies no space in a header.
     *
     * @return whether the icon is empty
     */
    default boolean isNone() {
        return false;
    }
}
