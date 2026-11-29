package dev.sixik.unigui.api.core;

import dev.sixik.unigui.api.docs.*;

/**
 * Scale provider converting between logical UI pixels and backend/framebuffer pixels.
 *
 * <p>UniGUI computes layout in logical coordinates. The render backend may operate at a different
 * scale: Minecraft GUI scale, physical window resolution, DPI, or a custom canvas scaler.
 * {@code UIScaleProvider} centralizes this conversion so text, scissor rectangles, and render bounds
 * stay aligned across resolutions.</p>
 *
 * <p>Implementations may be static ({@link #fixed(float)}) or viewport-dependent
 * ({@link UnityLikeUIScaleProvider}). Scale values are always normalized: non-finite or
 * non-positive scales are treated as {@code 1.0f}.</p>
 */
@AiDoc(
        summary = "Converts between logical UniGUI coordinates and physical backend/framebuffer pixels.",
        purpose = "Keeps layout, text rendering, and scissor rectangles aligned across different window resolutions, DPIs, and GUI scales.",
        useWhen = {"Converting pointer coordinates, layout bounds, or scissor rectangles between logical and backend pixels."},
        criticalRules = {
                "Invalid (NaN, infinite, <= 0) scale values are normalized to `1.0f` via `sanitize(float)`.",
                "Formula: `backendPixels = logicalPixels * scale`."
        },
        related = {"MutableUIScaleProvider", "UnityLikeUIScaleProvider", "UIContext"}
)
@WikiPage(
        title = "UIScaleProvider",
        slug = "ui-scale-provider",
        category = "<key:core.runtime.category>",
        summary = "<key:ui.scale.provider.summary>",
        order = 20)
@WikiSection(title = "<key:ui.scale.provider.section.overview.title>", markdown = "<key:ui.scale.provider.section.overview.body>", order = 10)
@WikiExample(title = "<key:ui.scale.provider.example.fixed.title>", code = "<key:ui.scale.provider.example.fixed.code>", order = 10)
@WikiLink(label = "UIContext", target = "page:ui-context")
@WikiLink(label = "UnityLikeUIScaleProvider", target = "page:unity-like-ui-scale-provider")
public interface UIScaleProvider {
    /**
     * Unscaled provider: 1 logical pixel equals 1 backend pixel.
     */
    UIScaleProvider IDENTITY = new UIScaleProvider() {
        @Override
        public float scale() {
            return 1.0f;
        }
    };

    /**
     * Creates a provider with a constant scale.
     *
     * @param scale desired scale; invalid values are replaced with {@code 1.0f}
     * @return immutable provider with a normalized scale
     */
    @AiDoc(section = "Factories", sectionOrder = 10, order = 10,
            summary = "Creates an immutable scale provider with a sanitized constant scale factor.")
    static UIScaleProvider fixed(float scale) {
        float normalized = sanitize(scale);
        return () -> normalized;
    }

    /**
     * Normalizes a scale factor for safe multiplication and division.
     *
     * @param scale raw scale value
     * @return {@code scale} if finite and positive, otherwise {@code 1.0f}
     */
    @AiDoc(section = "Helpers", sectionOrder = 20, order = 10,
            summary = "Sanitizes a scale factor, falling back to 1.0f for non-finite or non-positive inputs.")
    static float sanitize(float scale) {
        return Float.isFinite(scale) && scale > 0.0f ? scale : 1.0f;
    }

    /**
     * Returns the current scale factor.
     *
     * @return positive scale where {@code logical * scale = backend pixels}
     */
    @AiDoc(section = "Conversion", sectionOrder = 30, order = 10,
            summary = "Returns the active positive scale factor.")
    float scale();

    /**
     * Converts logical UI pixels to backend pixels.
     *
     * @param logicalPixels value in UniGUI layout/render API coordinates
     * @return value in backend pixels
     */
    @AiDoc(section = "Conversion", sectionOrder = 30, order = 20,
            summary = "Converts a measurement from logical UI pixels to backend pixels.")
    default float toBackendPixels(float logicalPixels) {
        return logicalPixels * sanitize(scale());
    }

    /**
     * Notifies the provider of the current viewport dimensions.
     *
     * <p>Static implementations may ignore this call. Adaptive implementations use it to recompute
     * the scale for a new window or framebuffer resolution.</p>
     *
     * @param width  viewport width in backend pixels
     * @param height viewport height in backend pixels
     */
    @AiDoc(section = "Lifecycle", sectionOrder = 40, order = 10,
            summary = "Updates the provider with the current viewport size in backend pixels.")
    default void viewportSize(float width, float height) {
    }

    /**
     * Converts backend pixels back to logical UI pixels.
     *
     * @param backendPixels value in render backend coordinates
     * @return value in logical UniGUI coordinates
     */
    @AiDoc(section = "Conversion", sectionOrder = 30, order = 30,
            summary = "Converts a measurement from backend pixels to logical UI pixels.")
    default float toLogicalPixels(float backendPixels) {
        return backendPixels / sanitize(scale());
    }
}