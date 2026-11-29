package dev.sixik.unigui.api.posteffect;

import dev.sixik.unigui.api.docs.*;

/**
 * Bounds of a UI layer that can be rendered into a temporary texture and processed through a PostEffect.
 *
 * <p>Coordinates are specified in the same coordinate system in which the backend executes {@code DrawList}.
 * Core does not store window/player/render-hook objects and therefore remains independent of Minecraft.</p>
 *
 * @param x      left coordinate of the layer
 * @param y      top coordinate of the layer
 * @param width  layer width
 * @param height layer height
 * @param scale  additional target scale; {@code 1} means one texel per UI unit
 */
@WikiPage(
        title = "UiLayerBounds",
        slug = "ui-layer-bounds",
        category = "<key:ui.layer.bounds.category>",
        summary = "<key:ui.layer.bounds.summary>",
        order = 80
)
@WikiSection(
        title = "<key:ui.layer.bounds.section.overview.title>",
        markdown = "<key:ui.layer.bounds.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:ui.layer.bounds.example.viewport.title>",
        code = "<key:ui.layer.bounds.example.viewport.code>",
        order = 20
)
@AiDoc(
        summary = "Record holding coordinates, dimensions, and resolution scale for an offscreen post-processing layer target.",
        purpose = "Provides normalized layer boundaries and calculates clamped offscreen texture pixel dimensions.",
        useWhen = {"Allocating intermediate render targets or calculating post-effect viewport UVs."},
        related = {"UiPostEffectRenderer", "UiPostEffectBackend"}
)
public record UiLayerBounds(float x, float y, float width, float height, float scale) {
    /**
     * Creates bounds without additional scale.
     */
    @WikiMethod(
            title = "<key:ui.layer.bounds.method.of.title>",
            summary = "<key:ui.layer.bounds.method.of.summary>"
    )
    @WikiReturn("<key:ui.layer.bounds.method.of.return>")
    public static UiLayerBounds of(
            @WikiParameter(description = "<key:ui.layer.bounds.method.of.x>") float x,
            @WikiParameter(description = "<key:ui.layer.bounds.method.of.y>") float y,
            @WikiParameter(description = "<key:ui.layer.bounds.method.of.width>") float width,
            @WikiParameter(description = "<key:ui.layer.bounds.method.of.height>") float height) {
        return new UiLayerBounds(x, y, width, height, 1.0f);
    }

    /**
     * Creates bounds covering the full viewport.
     */
    @WikiMethod(
            title = "<key:ui.layer.bounds.method.viewport.title>",
            summary = "<key:ui.layer.bounds.method.viewport.summary>"
    )
    @WikiReturn("<key:ui.layer.bounds.method.viewport.return>")
    public static UiLayerBounds viewport(
            @WikiParameter(description = "<key:ui.layer.bounds.method.viewport.width>") float width,
            @WikiParameter(description = "<key:ui.layer.bounds.method.viewport.height>") float height) {
        return of(0.0f, 0.0f, width, height);
    }

    private static float finite(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }

    /**
     * @return safe width of at least {@code 1}
     */
    @WikiMethod(
            title = "<key:ui.layer.bounds.method.safe_width.title>",
            summary = "<key:ui.layer.bounds.method.safe_width.summary>"
    )
    @WikiReturn("<key:ui.layer.bounds.method.safe_width.return>")
    public float safeWidth() {
        return Math.max(1.0f, finite(width, 1.0f));
    }

    /**
     * @return safe height of at least {@code 1}
     */
    @WikiMethod(
            title = "<key:ui.layer.bounds.method.safe_height.title>",
            summary = "<key:ui.layer.bounds.method.safe_height.summary>"
    )
    @WikiReturn("<key:ui.layer.bounds.method.safe_height.return>")
    public float safeHeight() {
        return Math.max(1.0f, finite(height, 1.0f));
    }

    /**
     * @return safe scale of at least {@code 0.01}
     */
    @WikiMethod(
            title = "<key:ui.layer.bounds.method.safe_scale.title>",
            summary = "<key:ui.layer.bounds.method.safe_scale.summary>"
    )
    @WikiReturn("<key:ui.layer.bounds.method.safe_scale.return>")
    public float safeScale() {
        return Math.max(0.01f, finite(scale, 1.0f));
    }

    /**
     * @return offscreen target width in texels
     */
    @WikiMethod(
            title = "<key:ui.layer.bounds.method.target_width.title>",
            summary = "<key:ui.layer.bounds.method.target_width.summary>"
    )
    @WikiReturn("<key:ui.layer.bounds.method.target_width.return>")
    public int targetWidth() {
        return Math.max(1, Math.round(safeWidth() * safeScale()));
    }

    /**
     * @return offscreen target height in texels
     */
    @WikiMethod(
            title = "<key:ui.layer.bounds.method.target_height.title>",
            summary = "<key:ui.layer.bounds.method.target_height.summary>"
    )
    @WikiReturn("<key:ui.layer.bounds.method.target_height.return>")
    public int targetHeight() {
        return Math.max(1, Math.round(safeHeight() * safeScale()));
    }
}
