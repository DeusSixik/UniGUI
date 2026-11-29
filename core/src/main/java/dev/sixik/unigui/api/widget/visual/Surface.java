package dev.sixik.unigui.api.widget.visual;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.ImageFit;
import dev.sixik.unigui.api.render.SliceBorders;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderUniforms;

/**
 * Mutable widget surface: background (color / texture / shader) + border + corner radius.
 *
 * <p>A composable building block replacing visual inheritance from {@code Box}. {@code Box},
 * {@code Button}, {@code TextWidget}, and other controls own a {@code Surface} rather than
 * inheriting or duplicating its fields. A style can switch {@link BackgroundKind} without changing
 * the renderer — the same {@link dev.sixik.unigui.api.widget.render.WidgetRender} draws any kind.</p>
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
    private ShaderDrawOptions shaderOptions;
    private BackgroundKind backgroundKind;
    private boolean backgroundVisible;
    private boolean borderVisible;
    private float borderWidth = 1.0f;
    private float radius;
    /**
     * Background was set by code or XML and must not be overwritten by the theme.
     */
    private boolean explicitBackground;
    /**
     * Background texture was set by user code and is protected from theme updates.
     */
    private boolean explicitBackgroundTexture;
    /**
     * Background texture tint was set by user code and is protected from theme updates.
     */
    private boolean explicitBackgroundTextureTint;
    /**
     * Texture fit mode was set by user code and is protected from theme updates.
     */
    private boolean explicitBackgroundTextureFit;
    /**
     * Background shader was set by user code and is protected from theme updates.
     */
    private boolean explicitBackgroundShader;
    /**
     * Background kind was set by user code and is protected from theme updates.
     */
    private boolean explicitBackgroundKind;
    /**
     * Border was set by code or XML and must not be overwritten by the theme.
     */
    private boolean explicitBorder;
    /**
     * Corner radius was set by code or XML and must not be overwritten by the theme.
     */
    private boolean explicitRadius;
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
            if (!updatingTheme) explicitBackground = true;
            fireChanged();
        });
        backgroundTextureTint.onChanged(() -> {
            if (!updatingTheme) explicitBackgroundTextureTint = true;
            fireChanged();
        });
        backgroundTextureSource.onChanged(this::fireChanged);
        borderColor.onChanged(() -> {
            if (!updatingTheme) explicitBorder = true;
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

    /**
     * Marks the background as explicitly set.
     *
     * <p>An explicit background is no longer overwritten by the theme.</p>
     *
     * @return this surface
     */
    public Surface explicitBackground() {
        explicitBackground = true;
        return this;
    }

    /**
     * @return {@code true} if the background is explicitly set and protected from theme updates
     */
    public boolean hasExplicitBackground() {
        return explicitBackground;
    }

    /**
     * @return {@code true} if the user-provided texture is protected from theme updates
     */
    public boolean hasExplicitBackgroundTexture() {
        return explicitBackgroundTexture;
    }

    /**
     * @return {@code true} if the user-provided texture tint is protected from theme updates
     */
    public boolean hasExplicitBackgroundTextureTint() {
        return explicitBackgroundTextureTint;
    }

    /**
     * @return {@code true} if the user-provided texture fit mode is protected from theme updates
     */
    public boolean hasExplicitBackgroundTextureFit() {
        return explicitBackgroundTextureFit;
    }

    /**
     * @return {@code true} if the user-provided shader is protected from theme updates
     */
    public boolean hasExplicitBackgroundShader() {
        return explicitBackgroundShader;
    }

    /**
     * @return {@code true} if the user-provided background kind is protected from theme updates
     */
    public boolean hasExplicitBackgroundKind() {
        return explicitBackgroundKind;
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

    /**
     * @return live border color
     */
    public MutableColor borderColor() {
        return borderColor;
    }

    /**
     * Marks the border as explicitly set.
     *
     * @return this surface
     */
    public Surface explicitBorder() {
        explicitBorder = true;
        return this;
    }

    /**
     * @return {@code true} if the border is explicitly set and protected from theme updates
     */
    public boolean hasExplicitBorder() {
        return explicitBorder;
    }

    /**
     * Marks the corner radius as explicitly set.
     *
     * @return this surface
     */
    public Surface explicitRadius() {
        explicitRadius = true;
        return this;
    }

    /**
     * @return {@code true} if the corner radius is explicitly set and protected from theme updates
     */
    public boolean hasExplicitRadius() {
        return explicitRadius;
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
        if (this.backgroundTexture == texture) return this;
        this.backgroundTexture = texture;
        if (!updatingTheme) explicitBackgroundTexture = true;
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
        if (backgroundTextureFit == effective) return this;
        backgroundTextureFit = effective;
        if (!updatingTheme) explicitBackgroundTextureFit = true;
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
        if (sliceBorders.equals(effective)) return this;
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
        if (this.backgroundShader == shader) return this;
        this.backgroundShader = shader;
        if (!updatingTheme) explicitBackgroundShader = true;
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
        this.shaderUniforms = uniforms;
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
        this.shaderOptions = options;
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
        if (this.backgroundKind == kind) return this;
        this.backgroundKind = kind;
        if (!updatingTheme) explicitBackgroundKind = true;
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
        if (this.backgroundVisible == visible) return this;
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
        if (this.borderVisible == visible) return this;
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
        if (this.borderWidth == width) return this;
        this.borderWidth = width;
        if (!updatingTheme) explicitBorder = true;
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
        if (this.radius == radius) return this;
        this.radius = radius;
        if (!updatingTheme) explicitRadius = true;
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
