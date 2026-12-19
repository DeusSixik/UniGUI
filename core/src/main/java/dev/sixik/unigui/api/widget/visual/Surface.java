package dev.sixik.unigui.api.widget.visual;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.style.BoxStyle;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.ImageFit;
import dev.sixik.unigui.api.render.SliceBorders;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderUniforms;
import dev.sixik.unigui.api.render.shaders.ShaderInputs;

/**
 * Current surface values used for drawing. Local declarations survive theme changes
 * and inline overrides in a separate immutable {@link BoxStyle}.
 */
@AiDoc(
        summary = "Composable mutable visual surface holding background (color, texture, shader), border, and corner radius properties.",
        purpose = "Replaces visual inheritance from Box by providing a uniform surface model with explicit-override tracking against theme updates.",
        useWhen = {"Configuring or reading a SurfaceWidget's background, texture, shader, border, or corner radius."},
        criticalRules = {
                "Properties mutated outside themeUpdating(true) are marked explicit and protected from subsequent theme overrides.",
                "effectiveKind() resolves explicit backgroundKind first, otherwise infers NONE/SHADER/TEXTURE/COLOR from populated fields."
        },
        related = {"BackgroundKind", "WidgetRender"}
)
@WikiPage(
        title = "Surface",
        slug = "surface",
        category = "<key:widget.base.category>",
        summary = "<key:surface.summary>",
        order = 20)
@WikiSection(title = "<key:surface.section.overview.title>", markdown = "<key:surface.section.overview.body>", order = 10)
@WikiExample(title = "<key:surface.example.basic.title>", code = "<key:surface.example.basic.code>", order = 10)
@WikiLink(label = "BackgroundKind", target = "page:background-kind")
@WikiLink(label = "WidgetRender", target = "page:widget-render")
@WikiLink(label = "SurfaceWidget", target = "page:surface-widget")
public final class Surface {
    private final Runnable onChanged;
    private final MutableColor background = new MutableColor(0.0f, 0.0f, 0.0f, 0.0f);
    private final MutableColor backgroundTextureTint = new MutableColor(1.0f, 1.0f, 1.0f, 1.0f);
    private final MutableRect backgroundTextureSource = new MutableRect(0.0f, 0.0f, 1.0f, 1.0f);
    private final MutableColor borderColor = new MutableColor(1.0f, 1.0f, 1.0f, 1.0f);
    private TextureHandle backgroundTexture;
    private ImageFit backgroundTextureFit = ImageFit.STRETCH;
    private SliceBorders sliceBorders = SliceBorders.ZERO;
    private ShaderHandle backgroundShader;
    private ShaderUniforms shaderUniforms;
    private ShaderInputs shaderInputs = ShaderInputs.EMPTY;
    private ShaderDrawOptions shaderOptions;
    private BackgroundKind backgroundKind;
    private boolean backgroundVisible;
    private boolean borderVisible;
    private float borderWidth = 1.0f;
    private float radius;
    private BoxStyle declarations = BoxStyle.EMPTY;
    private boolean updatingTheme;

    /**
     * Creates a surface with an invalidation callback.
     *
     * @param onChanged invoked whenever any visual property changes
     */
    public Surface(Runnable onChanged) {
        this.onChanged = onChanged == null ? () -> {
        } : onChanged;
        background.onChanged(() -> {
            if (!updatingTheme) declare(StyleKeys.BACKGROUND_COLOR, background);
            fireChanged();
        });
        backgroundTextureTint.onChanged(() -> {
            if (!updatingTheme) declare(StyleKeys.BACKGROUND_TEXTURE_TINT, backgroundTextureTint);
            fireChanged();
        });
        backgroundTextureSource.onChanged(() -> {
            if (!updatingTheme) declare(StyleKeys.BACKGROUND_TEXTURE_SOURCE, backgroundTextureSource);
            fireChanged();
        });
        borderColor.onChanged(() -> {
            if (!updatingTheme) declare(StyleKeys.BORDER_COLOR, borderColor);
            fireChanged();
        });
    }

    private void fireChanged() {
        onChanged.run();
    }

    /**
     * @return live background color
     */
    public MutableColor background() {
        return background;
    }

    /** Returns only properties authored on this instance, excluding theme and animation values. */
    public BoxStyle declarations() {
        return declarations;
    }

    /** Replaces local declarations. The widget resolves their effective values on the next pass. */
    public void declarations(BoxStyle style) {
        if (declarations == style) return;
        declarations = java.util.Objects.requireNonNull(style, "style");
        fireChanged();
    }

    /** Declares a fill even when it matches the currently displayed theme color. */
    public void setBackground(ColorView color) {
        setColor(StyleKeys.BACKGROUND_COLOR, background, color);
    }

    /** Declares the texture tint independently of the active theme. */
    public void setBackgroundTextureTint(ColorView color) {
        setColor(StyleKeys.BACKGROUND_TEXTURE_TINT, backgroundTextureTint, color);
    }

    /** Declares a border color without fixing its width. */
    public void setBorderColor(ColorView color) {
        setColor(StyleKeys.BORDER_COLOR, borderColor, color);
    }

    private void setColor(StyleKey<ColorView> key, MutableColor current, ColorView color) {
        if (!updatingTheme && current.r() == color.r() && current.g() == color.g()
                && current.b() == color.b() && current.a() == color.a()) {
            declarations(declarations.copyWith(key, color));
        } else {
            current.set(color);
        }
    }

    private <T> boolean declare(StyleKey<T> key, T value) {
        BoxStyle before = declarations;
        declarations = value == null ? before.without(key) : before.copyWith(key, value);
        return before != declarations;
    }

    /** True while applying a resolved style or advancing its transition. */
    public boolean themeUpdating() {
        return updatingTheme;
    }

    /**
     * @return live texture tint color
     */
    public MutableColor backgroundTextureTint() {
        return backgroundTextureTint;
    }

    /**
     * @return live UV source rectangle of the texture
     */
    public MutableRect backgroundTextureSource() {
        return backgroundTextureSource;
    }

    /** Explicitly assigning the current rectangle also overrides an inherited source. */
    public void backgroundTextureSource(float x, float y, float width, float height) {
        RectView current = backgroundTextureSource;
        if (current.x() == x && current.y() == y && current.width() == width && current.height() == height) {
            if (!updatingTheme && declare(StyleKeys.BACKGROUND_TEXTURE_SOURCE, current)) fireChanged();
        } else {
            backgroundTextureSource.set(x, y, width, height);
        }
    }

    /**
     * @return live border color
     */
    public MutableColor borderColor() {
        return borderColor;
    }

    /**
     * @return background texture, or {@code null}
     */
    public TextureHandle backgroundTexture() {
        return backgroundTexture;
    }

    /**
     * Sets the background texture.
     */
    public Surface backgroundTexture(TextureHandle texture) {
        boolean declared = !updatingTheme && declare(StyleKeys.BACKGROUND_TEXTURE, texture);
        if (!declared && this.backgroundTexture == texture) return this;
        this.backgroundTexture = texture;
        fireChanged();
        return this;
    }

    /**
     * @return texture fit mode
     */
    public ImageFit backgroundTextureFit() {
        return backgroundTextureFit;
    }

    /**
     * Sets the texture fit mode.
     */
    public Surface backgroundTextureFit(ImageFit fit) {
        ImageFit effective = fit == null ? ImageFit.STRETCH : fit;
        boolean declared = !updatingTheme && declare(StyleKeys.BACKGROUND_TEXTURE_FIT, effective);
        if (!declared && backgroundTextureFit == effective) return this;
        backgroundTextureFit = effective;
        fireChanged();
        return this;
    }

    /**
     * @return nine-slice borders in texture pixels
     */
    public SliceBorders sliceBorders() {
        return sliceBorders;
    }

    /**
     * Sets nine-slice borders; {@code null} resets to {@link SliceBorders#ZERO}.
     */
    public Surface sliceBorders(SliceBorders borders) {
        SliceBorders effective = borders == null ? SliceBorders.ZERO : borders;
        boolean declared = !updatingTheme && declare(StyleKeys.SLICE_BORDERS, effective);
        if (!declared && sliceBorders.equals(effective)) return this;
        sliceBorders = effective;
        fireChanged();
        return this;
    }

    /**
     * @return background shader, or {@code null}
     */
    public ShaderHandle backgroundShader() {
        return backgroundShader;
    }

    /**
     * Sets the background shader.
     */
    public Surface backgroundShader(ShaderHandle shader) {
        boolean declared = !updatingTheme && declare(StyleKeys.BACKGROUND_SHADER, shader);
        if (!declared && this.backgroundShader == shader) return this;
        this.backgroundShader = shader;
        fireChanged();
        return this;
    }

    /**
     * @return shader uniforms
     */
    public ShaderUniforms shaderUniforms() {
        return shaderUniforms;
    }

    /**
     * Sets shader uniforms.
     */
    public Surface shaderUniforms(ShaderUniforms uniforms) {
        ShaderInputs inputs = declarations.get(StyleKeys.SHADER_INPUTS, WidgetState.NORMAL, ShaderInputs.EMPTY)
                .withUniforms(uniforms);
        return shaderInputs(uniforms == null && inputs == ShaderInputs.EMPTY ? null : inputs);
    }

    public ShaderInputs shaderInputs() {
        return shaderInputs;
    }

    public Surface shaderInputs(ShaderInputs inputs) {
        ShaderInputs effective = inputs == null ? ShaderInputs.EMPTY : inputs;
        boolean declared = !updatingTheme && declare(StyleKeys.SHADER_INPUTS, inputs);
        if (!declared && shaderInputs == effective) return this;
        shaderInputs = effective;
        shaderUniforms = effective.uniforms();
        fireChanged();
        return this;
    }

    /**
     * @return shader draw options
     */
    public ShaderDrawOptions shaderOptions() {
        return shaderOptions;
    }

    /**
     * Sets shader draw options.
     */
    public Surface shaderOptions(ShaderDrawOptions options) {
        boolean declared = !updatingTheme && declare(StyleKeys.SHADER_OPTIONS, options);
        if (!declared && options == null && shaderOptions == null) return this;
        this.shaderOptions = options == null ? null : options.copy();
        fireChanged();
        return this;
    }

    /**
     * @return explicit background kind, or {@code null} when inferred automatically
     */
    public BackgroundKind backgroundKind() {
        return backgroundKind;
    }

    /**
     * Sets an explicit background kind; {@code null} enables automatic inference.
     */
    public Surface backgroundKind(BackgroundKind kind) {
        boolean declared = !updatingTheme && declare(StyleKeys.BACKGROUND_KIND, kind);
        if (!declared && this.backgroundKind == kind) return this;
        this.backgroundKind = kind;
        fireChanged();
        return this;
    }

    /**
     * @return whether the background is drawn
     */
    public boolean backgroundVisible() {
        return backgroundVisible;
    }

    /**
     * Enables or disables background drawing.
     */
    public Surface backgroundVisible(boolean visible) {
        boolean declared = !updatingTheme && declare(StyleKeys.BACKGROUND_VISIBLE, visible);
        if (!declared && this.backgroundVisible == visible) return this;
        this.backgroundVisible = visible;
        fireChanged();
        return this;
    }

    /**
     * @return whether the border is drawn
     */
    public boolean borderVisible() {
        return borderVisible;
    }

    /**
     * Enables or disables border drawing.
     */
    public Surface borderVisible(boolean visible) {
        boolean declared = !updatingTheme && declare(StyleKeys.BORDER_VISIBLE, visible);
        if (!declared && this.borderVisible == visible) return this;
        this.borderVisible = visible;
        fireChanged();
        return this;
    }

    /**
     * @return border width
     */
    public float borderWidth() {
        return borderWidth;
    }

    /**
     * Sets the border width.
     */
    public Surface borderWidth(float width) {
        boolean declared = !updatingTheme && declare(StyleKeys.BORDER_WIDTH, width);
        if (!declared && this.borderWidth == width) return this;
        this.borderWidth = width;
        fireChanged();
        return this;
    }

    /**
     * @return corner radius
     */
    public float radius() {
        return radius;
    }

    /**
     * Sets the corner radius.
     */
    public Surface radius(float radius) {
        boolean declared = !updatingTheme && declare(StyleKeys.RADIUS, radius);
        if (!declared && this.radius == radius) return this;
        this.radius = radius;
        fireChanged();
        return this;
    }

    /**
     * Marks subsequent surface mutations as theme updates until disabled.
     */
    public Surface themeUpdating(boolean updatingTheme) {
        this.updatingTheme = updatingTheme;
        return this;
    }

    /**
     * Resolves the effective kind: explicit if set, otherwise inferred from populated fields.
     *
     * @return effective background kind
     */
    public BackgroundKind effectiveKind() {
        if (backgroundKind != null) return backgroundKind;
        if (!backgroundVisible) return BackgroundKind.NONE;
        if (backgroundShader != null) return BackgroundKind.SHADER;
        if (backgroundTexture != null) return BackgroundKind.TEXTURE;
        return BackgroundKind.COLOR;
    }
}
