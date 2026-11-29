package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.RectView;

import java.util.Objects;

/**
 * Result of placing a source texture inside destination bounds.
 *
 * <p>Stores the final screen coordinates and UV region. {@link #fit(TextureHandle, RectView, ImageFit)}
 * applies {@link ImageFit#STRETCH}, {@link ImageFit#CONTAIN}, or {@link ImageFit#COVER} so a widget
 * can pass a ready geometry/UV pair to the backend.</p>
 *
 * @param x       destination X coordinate
 * @param y       destination Y coordinate
 * @param width   destination width
 * @param height  destination height
 * @param u       starting source U coordinate
 * @param v       starting source V coordinate
 * @param uWidth  width of the source UV region
 * @param vHeight height of the source UV region
 */
@AiDoc(
        summary = "Immutable computed destination coordinates and normalized source UV boundaries resulting from an ImageFit calculation.",
        purpose = "Pre-calculates final screen bounds and UV texture coordinates for immediate draw command dispatch.",
        useWhen = {
                "Position an image within widget bounds while honoring aspect ratio via `fit(TextureHandle, RectView, ImageFit)`.",
                "Extract fitted screen coordinates and UV rect to pass directly into `DrawScope#texture`."
        },
        criticalRules = {
                "Screen coordinates (`x`, `y`, `width`, `height`) are in UI points, while UV parameters (`u`, `v`, `uWidth`, `vHeight`) are normalized `0.0..1.0`.",
                "`ImageFit.CONTAIN` centers the image inside destination bounds, letterboxing or pillarboxing empty space.",
                "`ImageFit.COVER` centers and crops the image UVs to completely fill destination bounds without distortion."
        },
        related = {"ImageFit", "TextureHandle", "RectView", "DrawScope"},
        examples = {
                @AiDoc.Example(
                        title = "Compute letterboxed texture placement",
                        order = 10,
                        code = """
                                TexturePlacement p = TexturePlacement.fit(icon, widget.layoutBounds(), ImageFit.CONTAIN);
                                scope.texture(icon, p.x(), p.y(), p.width(), p.height(), p.u(), p.v(), p.uWidth(), p.vHeight(), Paint.NONE);
                                """)
        })
public record TexturePlacement(float x, float y, float width, float height,
                               float u, float v, float uWidth, float vHeight) {
    /**
     * Fits the entire texture inside the destination.
     *
     * @param texture     texture
     * @param destination destination bounds
     * @param fit         fit mode
     * @return computed placement
     */
    public static TexturePlacement fit(TextureHandle texture, RectView destination, ImageFit fit) {
        Objects.requireNonNull(texture, "texture");
        return fit(texture.width(), texture.height(), destination, fit);
    }

    /**
     * Fits the entire texture by its physical dimensions, even before the handle is created.
     *
     * @param textureWidth  texture width in physical pixels
     * @param textureHeight texture height in physical pixels
     * @param destination   target widget bounds
     * @param fit           fit mode; null corresponds to STRETCH
     * @return computed placement
     */
    public static TexturePlacement fit(int textureWidth, int textureHeight, RectView destination, ImageFit fit) {
        return fit(textureWidth, textureHeight, 0, 0, 1, 1, destination, fit);
    }

    /**
     * Fits a sub-region of a texture inside the destination.
     *
     * @param texture     texture
     * @param source      source UV region in {@code 0..1} range
     * @param destination destination bounds
     * @param fit         fit mode
     * @return computed placement
     */
    public static TexturePlacement fit(TextureHandle texture, RectView source,
                                       RectView destination, ImageFit fit) {
        Objects.requireNonNull(texture, "texture");
        Objects.requireNonNull(source, "source");
        return fit(texture.width(), texture.height(), source.x(), source.y(), source.width(), source.height(),
                destination, fit);
    }

    /**
     * Fits a rectangular UV region while respecting aspect ratio.
     *
     * @param textureWidth  physical texture width
     * @param textureHeight physical texture height
     * @param u             left UV coordinate
     * @param v             top UV coordinate
     * @param uWidth        UV width as a fraction of the texture
     * @param vHeight       UV height as a fraction of the texture
     * @param destination   target widget bounds
     * @param fit           fit mode
     * @return resulting geometry and UVs
     */
    private static TexturePlacement fit(int textureWidth, int textureHeight, float u, float v,
                                        float uWidth, float vHeight, RectView destination, ImageFit fit) {
        Objects.requireNonNull(destination, "destination");
        ImageFit effectiveFit = fit == null ? ImageFit.STRETCH : fit;

        float x = destination.x();
        float y = destination.y();
        float width = Math.max(0.0f, destination.width());
        float height = Math.max(0.0f, destination.height());
        uWidth = Math.max(0.0f, uWidth);
        vHeight = Math.max(0.0f, vHeight);
        if (width <= 0.0f || height <= 0.0f || uWidth <= 0.0f || vHeight <= 0.0f) {
            return new TexturePlacement(x, y, 0.0f, 0.0f, u, v, 0.0f, 0.0f);
        }

        float sourceWidth = Math.max(1.0f, textureWidth) * uWidth;
        float sourceHeight = Math.max(1.0f, textureHeight) * vHeight;
        float sourceAspect = sourceWidth / sourceHeight;
        float destinationAspect = width / height;

        if (effectiveFit == ImageFit.CONTAIN) {
            if (sourceAspect > destinationAspect) {
                float fittedHeight = width / sourceAspect;
                y += (height - fittedHeight) * 0.5f;
                height = fittedHeight;
            } else {
                float fittedWidth = height * sourceAspect;
                x += (width - fittedWidth) * 0.5f;
                width = fittedWidth;
            }
        } else if (effectiveFit == ImageFit.COVER) {
            if (sourceAspect > destinationAspect) {
                float visibleWidth = uWidth * destinationAspect / sourceAspect;
                u += (uWidth - visibleWidth) * 0.5f;
                uWidth = visibleWidth;
            } else {
                float visibleHeight = vHeight * sourceAspect / destinationAspect;
                v += (vHeight - visibleHeight) * 0.5f;
                vHeight = visibleHeight;
            }
        }

        return new TexturePlacement(x, y, width, height, u, v, uWidth, vHeight);
    }
}
