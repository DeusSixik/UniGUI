package dev.sixik.unigui.api.core;

import dev.sixik.unigui.api.docs.*;

/**
 * Scale provider modeled after Unity's Canvas Scaler.
 *
 * <p>Compares the current viewport against a reference resolution and computes a continuous scale.
 * {@link #match(float)} controls whether width, height, or a blend of both dominates. This is useful
 * for UIs that should look consistent across 1920x1080, 2560x1440, and other resolutions without
 * manually adjusting font sizes, scissor bounds, and spacing.</p>
 *
 * <pre>{@code
 * UnityLikeUIScaleProvider scale = new UnityLikeUIScaleProvider()
 *         .referenceResolution(1920.0f, 1080.0f)
 *         .matchHeight()
 *         .scaleRange(0.75f, 2.0f);
 * scale.viewportSize(framebufferWidth, framebufferHeight);
 * }</pre>
 *
 * @see UIScaleProvider
 */
@AiDoc(
        summary = "Adaptive UI scale provider inspired by Unity Canvas Scaler (Scale With Screen Size).",
        purpose = "Computes a clamped log-interpolated scale factor from the current viewport and a target reference resolution.",
        useWhen = {"Building responsive UIs targeting a fixed design resolution such as 1920x1080."},
        criticalRules = {
                "Call `viewportSize(width, height)` or `viewport(width, height)` whenever the framebuffer resizes.",
                "`match` is clamped to [0.0, 1.0] where 0.0 matches width, 1.0 matches height, and 0.5 balances both."
        },
        related = {"UIScaleProvider", "MutableUIScaleProvider"}
)
@WikiPage(
        title = "UnityLikeUIScaleProvider",
        slug = "unity-like-ui-scale-provider",
        category = "<key:core.runtime.category>",
        summary = "<key:unity.scale.provider.summary>",
        order = 30)
@WikiSection(title = "<key:unity.scale.provider.section.overview.title>", markdown = "<key:unity.scale.provider.section.overview.body>", order = 10)
@WikiExample(title = "<key:unity.scale.provider.example.basic.title>", code = "<key:unity.scale.provider.example.basic.code>", order = 10)
@WikiLink(label = "UIScaleProvider", target = "page:ui-scale-provider")
@WikiLink(label = "UIContext", target = "page:ui-context")
public final class UnityLikeUIScaleProvider implements UIScaleProvider {
    /**
     * Default reference width for Full-HD UI layouts.
     */
    public static final float DEFAULT_REFERENCE_WIDTH = 1920.0f;

    /**
     * Default reference height for Full-HD UI layouts.
     */
    public static final float DEFAULT_REFERENCE_HEIGHT = 1080.0f;

    private float referenceWidth = DEFAULT_REFERENCE_WIDTH;
    private float referenceHeight = DEFAULT_REFERENCE_HEIGHT;

    private float viewportWidth = DEFAULT_REFERENCE_WIDTH;
    private float viewportHeight = DEFAULT_REFERENCE_HEIGHT;

    /**
     * 0.0 - match width, 1.0 - match height, 0.5 - balanced.
     */
    private float match = 1.0f;

    private float userScale = 1.0f;
    private float minScale = 0.75f;
    private float maxScale = 2.5f;

    private static float sanitizeSize(float value, float fallback) {
        return Math.max(1.0f, finiteOr(value, fallback));
    }

    private static float finiteOr(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * Computes the scale relative to the reference resolution.
     *
     * @return scale clamped to {@link #minScale()}..{@link #maxScale()}
     */
    @Override
    @AiDoc(section = "Scale Calculation", sectionOrder = 10, order = 10,
            summary = "Computes the effective scale factor clamped to [minScale, maxScale].")
    public float scale() {
        float scaleX = viewportWidth / referenceWidth;
        float scaleY = viewportHeight / referenceHeight;

        float logX = (float) (Math.log(scaleX) / Math.log(2.0));
        float logY = (float) (Math.log(scaleY) / Math.log(2.0));
        float matchedScale = (float) Math.pow(2.0, lerp(logX, logY, match));

        return clamp(matchedScale * userScale, minScale, maxScale);
    }

    /**
     * Sets the current viewport dimensions.
     *
     * @param width  viewport width in backend pixels
     * @param height viewport height in backend pixels
     * @return this provider for fluent configuration
     */
    @AiDoc(section = "Configuration", sectionOrder = 20, order = 10,
            summary = "Sets the current viewport dimensions in backend pixels.")
    public UnityLikeUIScaleProvider viewport(float width, float height) {
        this.viewportWidth = sanitizeSize(width, referenceWidth);
        this.viewportHeight = sanitizeSize(height, referenceHeight);
        return this;
    }

    /**
     * Sets the reference resolution the UI was designed for.
     *
     * @param width  reference width in backend pixels
     * @param height reference height in backend pixels
     * @return this provider for fluent configuration
     */
    @AiDoc(section = "Configuration", sectionOrder = 20, order = 20,
            summary = "Sets the target reference resolution used as the 1.0x baseline.")
    public UnityLikeUIScaleProvider referenceResolution(float width, float height) {
        this.referenceWidth = sanitizeSize(width, DEFAULT_REFERENCE_WIDTH);
        this.referenceHeight = sanitizeSize(height, DEFAULT_REFERENCE_HEIGHT);
        return this;
    }

    /**
     * Sets the balance between width-based and height-based scaling.
     *
     * @param match {@code 0.0f} for width, {@code 1.0f} for height, {@code 0.5f} for balanced
     * @return this provider for fluent configuration
     */
    @AiDoc(section = "Configuration", sectionOrder = 20, order = 30,
            summary = "Sets the blend factor between width scaling (0.0) and height scaling (1.0).")
    public UnityLikeUIScaleProvider match(float match) {
        this.match = clamp(match, 0.0f, 1.0f);
        return this;
    }

    /**
     * Uses width as the primary scaling axis.
     *
     * @return this provider for fluent configuration
     */
    public UnityLikeUIScaleProvider matchWidth() {
        return match(0.0f);
    }

    /**
     * Balances scaling equally between width and height.
     *
     * @return this provider for fluent configuration
     */
    public UnityLikeUIScaleProvider matchBalanced() {
        return match(0.5f);
    }

    /**
     * Uses height as the primary scaling axis.
     *
     * @return this provider for fluent configuration
     */
    public UnityLikeUIScaleProvider matchHeight() {
        return match(1.0f);
    }

    /**
     * Applies an additional user multiplier on top of the computed scale.
     *
     * @param userScale scale multiplier, e.g. from user UI settings
     * @return this provider for fluent configuration
     */
    @AiDoc(section = "Configuration", sectionOrder = 20, order = 40,
            summary = "Applies an additional user scale multiplier before clamping.")
    public UnityLikeUIScaleProvider userScale(float userScale) {
        this.userScale = Math.max(0.01f, finiteOr(userScale, 1.0f));
        return this;
    }

    /**
     * Clamps the resulting scale to the given range.
     *
     * @param minScale minimum allowed scale
     * @param maxScale maximum allowed scale
     * @return this provider for fluent configuration
     */
    @AiDoc(section = "Configuration", sectionOrder = 20, order = 50,
            summary = "Sets the minimum and maximum bounds for the computed scale.")
    public UnityLikeUIScaleProvider scaleRange(float minScale, float maxScale) {
        float min = Math.max(0.01f, finiteOr(minScale, 0.75f));
        float max = Math.max(min, finiteOr(maxScale, 2.5f));
        this.minScale = min;
        this.maxScale = max;
        return this;
    }

    /**
     * @return reference width in backend pixels
     */
    public float referenceWidth() {
        return referenceWidth;
    }

    /**
     * @return reference height in backend pixels
     */
    public float referenceHeight() {
        return referenceHeight;
    }

    /**
     * @return current viewport width in backend pixels
     */
    public float viewportWidth() {
        return viewportWidth;
    }

    /**
     * @return current viewport height in backend pixels
     */
    public float viewportHeight() {
        return viewportHeight;
    }

    /**
     * @return balance between width-scale and height-scale
     */
    public float match() {
        return match;
    }

    /**
     * @return user scale multiplier
     */
    public float userScale() {
        return userScale;
    }

    /**
     * @return minimum resulting scale
     */
    public float minScale() {
        return minScale;
    }

    /**
     * @return maximum resulting scale
     */
    public float maxScale() {
        return maxScale;
    }

    /**
     * Updates the viewport via the common {@link UIScaleProvider} contract.
     *
     * @param width  viewport width in backend pixels
     * @param height viewport height in backend pixels
     */
    @Override
    public void viewportSize(float width, float height) {
        viewport(width, height);
    }
}