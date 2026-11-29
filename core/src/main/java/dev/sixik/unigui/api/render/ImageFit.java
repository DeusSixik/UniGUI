package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.*;

/**
 * Strategy for fitting a texture inside a target rectangle.
 *
 * @see TexturePlacement#fit(TextureHandle, dev.sixik.unigui.api.math.RectView, ImageFit)
 */
@AiDoc(
        summary = "Aspect-ratio and sizing strategies for fitting textures inside arbitrary target rectangle bounds.",
        purpose = "Governs how source image content conforms to widget layout dimensions.",
        useWhen = {
                "`STRETCH`: Scale image to completely fill destination bounds without preserving aspect ratio.",
                "`CONTAIN`: Scale image preserving aspect ratio until it is completely visible inside destination bounds (letterboxing).",
                "`COVER`: Scale image preserving aspect ratio until destination bounds are completely filled (cropping overflow).",
                "`NINE_SLICE`: Deconstruct texture into 4 fixed corners, 4 stretching edges, and 1 center area using slice borders."
        },
        criticalRules = {
                "`NINE_SLICE` requires valid `SliceBorders` defined on the widget visual surface.",
                "`CONTAIN` and `COVER` calculate aspect ratios using `TextureHandle#width()` and `height()`."
        },
        related = {"TexturePlacement", "TextureHandle", "SliceBorders", "NineSlice"},
        examples = {
                @AiDoc.Example(
                        title = "Compute contained placement",
                        order = 10,
                        code = """
                                TexturePlacement p = TexturePlacement.fit(icon, widgetBounds, ImageFit.CONTAIN);
                                scope.texture(icon, p.x(), p.y(), p.width(), p.height(), Paint.NONE);
                                """)
        })
@WikiPage(
        title = "ImageFit",
        slug = "image-fit",
        category = "<key:core.textures.category>",
        summary = "<key:image.fit.summary>",
        order = 70)
@WikiSection(title = "<key:image.fit.section.overview.title>", markdown = "<key:image.fit.section.overview.body>", order = 10)
@WikiExample(title = "<key:image.fit.example.basic.title>", code = "<key:image.fit.example.basic.code>", order = 10)
@WikiLink(label = "TextureHandle", target = "page:texture-handle")
@WikiLink(label = "NineSlice", target = "page:nine-slice")
@WikiLink(label = "Surface", target = "page:surface")
public enum ImageFit {
    /**
     * Stretch the source to fill the entire destination without preserving aspect ratio.
     */
    STRETCH,

    /**
     * Preserve aspect ratio and fit the entire source inside the destination.
     */
    CONTAIN,

    /**
     * Preserve aspect ratio and completely fill the destination, cropping overflow if needed.
     */
    COVER,

    /**
     * Nine-slice stretching: corners remain unscaled, edges stretch along one axis, center stretches along both.
     *
     * <p>Borders are read from the widget's slice settings in texture pixels
     * (see {@link dev.sixik.unigui.api.widget.visual.Surface#sliceBorders()}).
     * Rendered via {@link DrawScope#nineSlice(NineSlice, float, float, float, float, Paint)}.</p>
     */
    NINE_SLICE
}
