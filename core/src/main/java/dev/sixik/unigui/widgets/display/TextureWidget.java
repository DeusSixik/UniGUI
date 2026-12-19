package dev.sixik.unigui.widgets.display;

import dev.sixik.unigui.api.animation.TransitionSpec;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.style.StyleAnimationIds;
import dev.sixik.unigui.api.style.StyleIds;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;
import dev.sixik.unigui.xaml.load.TextureResolution;

@AiDoc(
        summary = "Base widget for rendering textures, UV regions, nine-slice borders, and image handles.",
        purpose = "Displays GPU textures with controllable sampling, UV coordinate mapping, and scaling.",
        useWhen = {
                "Rendering item icons, custom GUI backgrounds, or sprite assets.",
                "Configuring nearest/linear filtering or wrap modes on images."
        },
        criticalRules = {
                "texture() provides TextureHandle reference resolved by graphics backend.",
                "Supports nine-slice scaling and mipmapped textures."
        },
        related = {"ImageView", "TextureHandle", "TextureFilter", "TextureWrap"})
@WikiPage(
        title = "<key:texture.widget.title>",
        slug = "texture-widget",
        category = "<key:core.widgets.display.category>",
        summary = "<key:texture.widget.summary>",
        order = 90)
@WikiSection(
        title = "<key:texture.widget.section.overview.title>",
        markdown = "<key:texture.widget.section.overview.body>",
        order = 10)
@WikiExample(
        title = "<key:texture.widget.example.basic.title>",
        code = "<key:texture.widget.example.basic.code>",
        order = 10)
@XamlWidget("TextureWidget")
public class TextureWidget extends WidgetBase {
    public static final String STYLE_TYPE = StyleIds.Widget.TEXTURE_WIDGET;
    private static final String TEXTURE_CROSSFADE_KEY = "TextureWidget.textureCrossfade";
    private final OverridableColor tint = new OverridableColor(
            new MutableColor(1, 1, 1, 1), () -> invalidate(InvalidationFlags.VISUAL));
    private final MutableRect source = new MutableRect(0.0f, 0.0f, 1.0f, 1.0f);
    private final MutableRect previousSource = new MutableRect(0.0f, 0.0f, 1.0f, 1.0f);
    private final MutableColor previousTint = new MutableColor(1.0f, 1.0f, 1.0f, 1.0f);
    private TextureHandle texture;
    private TextureHandle previousTexture;
    private ImageFit fit;
    private ImageFit previousFit = ImageFit.STRETCH;
    private SliceBorders sliceBorders;
    private SliceBorders previousSliceBorders = SliceBorders.ZERO;
    private Float radius;
    private float textureCrossfadeProgress = 1.0f;

    public TextureWidget() {
        source.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
    }

    public TextureWidget(TextureHandle texture) {
        this();
        this.texture = texture;
    }

    private static float sanitizeRadius(Float value) {
        return value != null && Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }

    private static MutableColor multipliedAlpha(ColorView color, float alphaMultiplier) {
        ColorView safe = color == null ? new MutableColor() : color;
        float multiplier = Float.isFinite(alphaMultiplier) ? Math.max(0.0f, Math.min(1.0f, alphaMultiplier)) : 1.0f;
        return new MutableColor(safe.r(), safe.g(), safe.b(), safe.a() * multiplier);
    }

    public TextureHandle texture() {
        return texture;
    }

    @XamlProperty(value = "texture", displayName = "Texture", category = "Assets", defaultValue = "", description = "Texture resource id resolved through XmlWidgetOptions.textureResolver.")
    @WikiMethod(
            title = "<key:texture.widget.method.texture.title>",
            summary = "<key:texture.widget.method.texture.summary>")
    public TextureWidget texture(TextureHandle texture) {
        if (this.texture == texture) return this;
        this.texture = texture;
        this.previousTexture = null;
        this.textureCrossfadeProgress = 1.0f;
        stopParameterAnimation(TEXTURE_CROSSFADE_KEY);
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @XamlProperty(value = "textureWidth", displayName = "Texture Width", category = "Assets", defaultValue = "16", description = "Source texture width used for contain and cover placement.")
    public TextureWidget textureWidth(int width) {
        return texture(TextureResolution.resize(texture, width, null));
    }

    @XamlProperty(value = "textureHeight", displayName = "Texture Height", category = "Assets", defaultValue = "16", description = "Source texture height used for contain and cover placement.")
    public TextureWidget textureHeight(int height) {
        return texture(TextureResolution.resize(texture, null, height));
    }

    @XamlProperty(value = "textureSampling", displayName = "Texture Sampling", category = "Assets", defaultValue = "nearest", description = "Texture filtering mode used by the renderer backend.")
    @WikiMethod(
            title = "<key:texture.widget.method.texture_sampling.title>",
            summary = "<key:texture.widget.method.texture_sampling.summary>")
    public TextureWidget textureSampling(TextureFilter filter) {
        return texture(TextureResolution.options(texture, options -> options.sampling(filter)));
    }

    @XamlProperty(value = "textureWrap", displayName = "Texture Wrap", category = "Assets", defaultValue = "clamp-to-edge", description = "Texture coordinate wrap mode used by the renderer backend.")
    @WikiMethod(
            title = "<key:texture.widget.method.texture_wrap.title>",
            summary = "<key:texture.widget.method.texture_wrap.summary>")
    public TextureWidget textureWrap(TextureWrap wrap) {
        return texture(TextureResolution.options(texture, options -> options.wrap(wrap)));
    }

    @XamlProperty(value = "textureMipmaps", displayName = "Texture Mipmaps", category = "Assets", defaultValue = "false", description = "Whether the texture should use mipmapped sampling.")
    public TextureWidget textureMipmaps(boolean mipmaps) {
        return texture(TextureResolution.options(texture, options -> options.mipmaps(mipmaps)));
    }

    @XamlProperty(value = "texturePremultipliedAlpha", displayName = "Texture Premultiplied Alpha", category = "Assets", defaultValue = "false", description = "Whether the texture color data already uses premultiplied alpha.")
    public TextureWidget texturePremultipliedAlpha(boolean premultipliedAlpha) {
        return texture(TextureResolution.options(texture, options -> options.premultipliedAlpha(premultipliedAlpha)));
    }

    public TextureWidget animateTexture(TextureHandle texture, float durationSeconds) {
        return animateTexture(texture, TransitionSpec.of(durationSeconds));
    }

    public TextureWidget animateTexture(TextureHandle texture, TransitionSpec spec) {
        if (this.texture == texture) return this;
        TransitionSpec normalized = spec == null ? TransitionSpec.DEFAULT : spec;
        if (this.texture == null || normalized.durationSeconds() <= 0.0f) {
            return texture(texture);
        }

        previousTexture = this.texture;
        previousSource.set(source);
        previousFit = styleValue(StyleKeys.BACKGROUND_TEXTURE_FIT, ImageFit.STRETCH);
        previousSliceBorders = styleValue(StyleKeys.SLICE_BORDERS, SliceBorders.ZERO);
        previousTint.set(styleValue(StyleKeys.BACKGROUND_TEXTURE_TINT, tint()));
        this.texture = texture;
        textureCrossfadeProgress = 0.0f;
        animateParameterFrom(TEXTURE_CROSSFADE_KEY, 0.0f, this::setTextureCrossfadeProgress, 1.0f, normalized);
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public MutableColor tint() {
        return tint.value();
    }

    @XamlProperty(value = "tint", displayName = "Tint", category = "Assets", defaultValue = "#FFFFFFFF", description = "Tint color applied while drawing the texture.")
    public TextureWidget tint(ColorView color) {
        if (color != null) tint().set(color);
        return this;
    }

    public TextureWidget animateTint(ColorView color, float durationSeconds) {
        animateColor(tint(), color, durationSeconds);
        return this;
    }

    public TextureWidget animateTint(ColorView color, TransitionSpec spec) {
        animateColor(tint(), color, spec);
        return this;
    }

    public MutableRect source() {
        return source;
    }

    public TextureWidget source(float u, float v, float width, float height) {
        source.set(u, v, width, height);
        return this;
    }

    @XamlProperty(value = "source", displayName = "Source", category = "Assets", defaultValue = "0 0 1 1", description = "Normalized UV source rectangle: u v width height.")
    public TextureWidget source(RectView source) {
        this.source.set(source == null ? new MutableRect(0.0f, 0.0f, 1.0f, 1.0f) : source);
        return this;
    }

    public ImageFit fit() {
        return fit == null ? ImageFit.STRETCH : fit;
    }

    @XamlProperty(value = "fit", displayName = "Fit", category = "Assets", defaultValue = "stretch", description = "Placement mode for the texture.")
    public TextureWidget fit(ImageFit fit) {
        ImageFit effectiveFit = fit == null ? ImageFit.STRETCH : fit;
        if (this.fit == effectiveFit) return this;
        this.fit = effectiveFit;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public SliceBorders sliceBorders() {
        return sliceBorders == null ? SliceBorders.ZERO : sliceBorders;
    }

    @XamlProperty(value = "sliceBorders", displayName = "Slice Borders", category = "Assets", defaultValue = "0 0 0 0", description = "Nine-slice borders in texture pixels: left top right bottom.")
    public TextureWidget sliceBorders(SliceBorders borders) {
        SliceBorders effective = borders == null ? SliceBorders.ZERO : borders;
        if (effective.equals(sliceBorders)) return this;
        sliceBorders = effective;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public TextureWidget sliceBorders(float border) {
        return sliceBorders(SliceBorders.all(border));
    }

    public TextureWidget sliceBorders(float left, float top, float right, float bottom) {
        return sliceBorders(new SliceBorders(left, top, right, bottom));
    }

    public float radius() {
        return radius == null ? 0 : radius;
    }

    @XamlProperty(value = "radius", category = "Appearance", defaultValue = "0", description = "Corner radius used while rendering the texture.")
    public TextureWidget radius(float radius) {
        float effectiveRadius = Float.isFinite(radius) ? Math.max(0.0f, radius) : 0.0f;
        if (this.radius != null && this.radius == effectiveRadius) return this;
        this.radius = effectiveRadius;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public TextureWidget animateRadius(float radius, float durationSeconds) {
        return animateRadius(radius, TransitionSpec.of(durationSeconds));
    }

    public TextureWidget animateRadius(float radius, TransitionSpec spec) {
        animateParameter("TextureWidget.radius", this::radius, this::radius, radius, spec);
        return this;
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (StyleKeys.BACKGROUND_TEXTURE_TINT.equals(key) && tint.overridden()) return key.type().cast(tint());
        if (StyleKeys.RADIUS.equals(key)) return key.type().cast(radius);
        if (StyleKeys.BACKGROUND_TEXTURE.equals(key)) return key.type().cast(texture);
        if (StyleKeys.BACKGROUND_TEXTURE_FIT.equals(key)) return key.type().cast(fit);
        if (StyleKeys.SLICE_BORDERS.equals(key)) return key.type().cast(sliceBorders);
        return super.instanceStyleValue(key, state);
    }

    @Override
    protected void paintContent(DrawScope draw) {
        renderDefaultVisual(draw);
    }

    /**
     * Рисует стандартный визуал виджета, включая crossfade предыдущей текстуры.
     *
     * @param draw draw scope виджета
     */
    public void renderDefaultVisual(DrawScope draw) {
        WidgetState state = styleState();
        TextureHandle effectiveTexture = styleValue(StyleKeys.BACKGROUND_TEXTURE, state, texture);
        ColorView effectiveTint = styleValue(StyleKeys.BACKGROUND_TEXTURE_TINT, state, tint());
        ImageFit effectiveFit = styleValue(StyleKeys.BACKGROUND_TEXTURE_FIT, state, ImageFit.STRETCH);
        SliceBorders effectiveSliceBorders = styleValue(StyleKeys.SLICE_BORDERS, state, SliceBorders.ZERO);
        Float styledRadius = styleValue(StyleKeys.RADIUS, state, 0f);
        float effectiveRadius = sanitizeRadius(styledRadius);
        if (previousTexture != null && textureCrossfadeProgress < 1.0f) {
            renderSliced(draw, previousTexture, previousSource, previousFit, previousSliceBorders,
                    effectiveRadius, Paint.fill(multipliedAlpha(previousTint, 1.0f - textureCrossfadeProgress)));
        }
        if (effectiveTexture != null) {
            ColorView drawTint = previousTexture == null
                    ? effectiveTint
                    : multipliedAlpha(effectiveTint, textureCrossfadeProgress);
            renderSliced(draw, effectiveTexture, source, effectiveFit, effectiveSliceBorders,
                    effectiveRadius, Paint.fill(drawTint));
        }
    }

    private void renderSliced(DrawScope draw, TextureHandle handle, MutableRect uvSource,
                              ImageFit placementFit, SliceBorders borders, float effectiveRadius, Paint paint) {
        if (placementFit == ImageFit.NINE_SLICE) {
            RectView bounds = layoutBounds();
            draw.nineSlice(borders.slice(handle),
                    bounds.x(), bounds.y(), bounds.width(), bounds.height(), paint);
            return;
        }
        TexturePlacement placement = TexturePlacement.fit(handle, uvSource, layoutBounds(), placementFit);
        if (placement != null) {
            draw.texture(handle, placement, effectiveRadius, paint);
        }
    }

    private void setTextureCrossfadeProgress(float progress) {
        textureCrossfadeProgress = Math.max(0.0f, Math.min(1.0f, Float.isFinite(progress) ? progress : 1.0f));
        if (textureCrossfadeProgress >= 1.0f) {
            previousTexture = null;
        }
        invalidate(InvalidationFlags.VISUAL);
    }

    public static final class StyleProperties {
        public static final String BACKGROUND_TEXTURE = StyleIds.Key.BACKGROUND_TEXTURE;
        public static final String BACKGROUND_TEXTURE_TINT = StyleIds.Key.BACKGROUND_TEXTURE_TINT;
        public static final String BACKGROUND_TEXTURE_FIT = StyleIds.Key.BACKGROUND_TEXTURE_FIT;
        public static final String SLICE_BORDERS = StyleIds.Key.SLICE_BORDERS;
        public static final String RADIUS = StyleIds.Key.RADIUS;

        private StyleProperties() {
        }
    }

    public static final class AnimationProperties {
        public static final String TEXTURE = StyleAnimationIds.Property.TEXTURE;
        public static final String TEXTURE_TINT = StyleAnimationIds.Property.TEXTURE_TINT;
        public static final String RADIUS = StyleAnimationIds.Property.RADIUS;
        public static final String OPACITY = StyleAnimationIds.Property.OPACITY;
        public static final String SCALE = StyleAnimationIds.Property.SCALE;
        public static final String ROTATION_DEGREES = StyleAnimationIds.Property.ROTATION_DEGREES;
        public static final java.util.List<String> ALL = StyleAnimationIds.Property.TEXTURE_WIDGET;

        private AnimationProperties() {
        }
    }
}