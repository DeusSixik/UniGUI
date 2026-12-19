package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;

import java.util.ArrayList;
import java.util.Objects;

/**
 * Single texture layer of a surface: texture plus its placement and tinting.
 *
 * <p>A layer is a mutable value object: handle, fit, UV source, nine-slice borders, and tint live together
 * so a stack of textures can be drawn in one pass without spreading settings across parallel arrays.
 * A {@code null} texture represents an empty layer that rendering skips.</p>
 */
@AiDoc(
        summary = "Mutable single-layer texture descriptor bundling texture handle, UV bounds, tint color, ImageFit, and slice borders.",
        purpose = "Encapsulates complete rendering parameters for a single layer in multi-textured widget surfaces.",
        useWhen = {
                "Configure visual layers for composite widget backgrounds in `TextureGroup` or `Surface`.",
                "Adjust tint color, insets, and nine-slice borders on an individual surface layer."
        },
        criticalRules = {
                "Null texture represents an empty/invisible layer skipped during rendering.",
                "`fit` determines how the layer conforms to the widget layout bounds."
        },
        related = {"TextureGroup", "TextureHandle", "ImageFit", "SliceBorders", "ColorView"})
public final class TextureLayer {
    private final MutableRect source = new MutableRect(0.0f, 0.0f, 1.0f, 1.0f);
    private final MutableColor tint = new MutableColor(1.0f, 1.0f, 1.0f, 1.0f);
    private TextureHandle texture;
    private ImageFit fit = ImageFit.STRETCH;
    private SliceBorders sliceBorders = SliceBorders.ZERO;
    private float insetLeft;
    private float insetTop;
    private float insetRight;
    private float insetBottom;
    private boolean visible = true;
    private ArrayList<Runnable> listeners;

    /**
     * Creates a layer with a texture and default placement (full UV, stretch, white tint).
     *
     * @param texture texture handle or {@code null} for an empty layer
     */
    public TextureLayer(TextureHandle texture) {
        this.texture = texture;
    }

    /** Subscribes an owner to placement, visibility, texture and color changes. */
    public void addChangeListener(Runnable listener) {
        Objects.requireNonNull(listener, "listener");
        if (listeners == null) {
            listeners = new ArrayList<>(1);
            source.onChanged(this::changed);
            tint.onChanged(this::changed);
        }
        listeners.add(listener);
    }

    public void removeChangeListener(Runnable listener) {
        if (listeners == null || !listeners.remove(listener) || !listeners.isEmpty()) return;
        listeners = null;
        source.onChanged(null);
        tint.onChanged(null);
    }

    private void changed() {
        if (listeners != null) listeners.forEach(Runnable::run);
    }

    private static boolean sameRect(MutableRect left, MutableRect right) {
        return Float.compare(left.x(), right.x()) == 0
                && Float.compare(left.y(), right.y()) == 0
                && Float.compare(left.width(), right.width()) == 0
                && Float.compare(left.height(), right.height()) == 0;
    }

    private static boolean sameColor(MutableColor left, MutableColor right) {
        return Float.compare(left.r(), right.r()) == 0
                && Float.compare(left.g(), right.g()) == 0
                && Float.compare(left.b(), right.b()) == 0
                && Float.compare(left.a(), right.a()) == 0;
    }

    private static float finite(float value) {
        return Float.isFinite(value) ? value : 0.0f;
    }

    /**
     * @return texture handle or {@code null}
     */
    public TextureHandle texture() {
        return texture;
    }

    /**
     * Sets the texture handle.
     *
     * @param texture handle or {@code null} to clear the layer
     * @return this layer for chained configuration
     */
    public TextureLayer texture(TextureHandle texture) {
        if (this.texture == texture) return this;
        this.texture = texture;
        changed();
        return this;
    }

    /**
     * @return live UV source rectangle
     */
    public MutableRect source() {
        return source;
    }

    /**
     * Sets the UV source rectangle.
     *
     * @param u      starting U coordinate
     * @param v      starting V coordinate
     * @param width  UV region width
     * @param height UV region height
     * @return this layer for chained configuration
     */
    public TextureLayer source(float u, float v, float width, float height) {
        source.set(u, v, width, height);
        return this;
    }

    /**
     * @return live layer tint color
     */
    public MutableColor tint() {
        return tint;
    }

    /**
     * Sets the layer tint color.
     *
     * @param color new tint; {@code null} is ignored
     * @return this layer for chained configuration
     */
    public TextureLayer tint(ColorView color) {
        if (color != null) tint.set(color);
        return this;
    }

    /**
     * @return layer fit mode
     */
    public ImageFit fit() {
        return fit;
    }

    /**
     * Sets the layer fit mode.
     *
     * @param fit mode; {@code null} is treated as {@link ImageFit#STRETCH}
     * @return this layer for chained configuration
     */
    public TextureLayer fit(ImageFit fit) {
        ImageFit next = fit == null ? ImageFit.STRETCH : fit;
        if (this.fit == next) return this;
        this.fit = next;
        changed();
        return this;
    }

    /**
     * @return nine-slice borders in texture pixels
     */
    public SliceBorders sliceBorders() {
        return sliceBorders;
    }

    /**
     * Sets the nine-slice borders.
     *
     * @param borders borders; {@code null} resets to zero borders
     * @return this layer for chained configuration
     */
    public TextureLayer sliceBorders(SliceBorders borders) {
        SliceBorders next = borders == null ? SliceBorders.ZERO : borders;
        if (sliceBorders.equals(next)) return this;
        sliceBorders = next;
        changed();
        return this;
    }

    /**
     * Sets uniform nine-slice borders on all sides.
     *
     * @param border border width in texture pixels
     * @return this layer for chained configuration
     */
    public TextureLayer sliceBorders(float border) {
        return sliceBorders(SliceBorders.all(border));
    }

    /**
     * Returns the left layer inset in logical pixels.
     */
    public float insetLeft() {
        return insetLeft;
    }

    /**
     * Returns the top layer inset in logical pixels.
     */
    public float insetTop() {
        return insetTop;
    }

    /**
     * Returns the right layer inset in logical pixels.
     */
    public float insetRight() {
        return insetRight;
    }

    /**
     * Returns the bottom layer inset in logical pixels.
     */
    public float insetBottom() {
        return insetBottom;
    }

    /**
     * Sets layer insets from target bounds in logical pixels.
     */
    public TextureLayer insets(float left, float top, float right, float bottom) {
        insetLeft = finite(left);
        insetTop = finite(top);
        insetRight = finite(right);
        insetBottom = finite(bottom);
        changed();
        return this;
    }

    /**
     * Sets uniform inset on all sides in logical pixels.
     */
    public TextureLayer inset(float value) {
        return insets(value, value, value, value);
    }

    /**
     * Computes target bounds of the layer accounting for insets.
     */
    public MutableRect bounds(float x, float y, float width, float height) {
        return new MutableRect(x + insetLeft, y + insetTop,
                Math.max(0.0f, width - insetLeft - insetRight),
                Math.max(0.0f, height - insetTop - insetBottom));
    }

    /**
     * @return {@code true} if the layer participates in rendering
     */
    public boolean visible() {
        return visible;
    }

    /**
     * Shows or hides the layer without removing it from the stack.
     *
     * @param visible {@code true} to render the layer
     * @return this layer for chained configuration
     */
    public TextureLayer visible(boolean visible) {
        if (this.visible == visible) return this;
        this.visible = visible;
        changed();
        return this;
    }

    /**
     * @return {@code true} if the layer has nothing to draw
     */
    public boolean isEmpty() {
        return texture == null;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof TextureLayer other)) return false;
        return Objects.equals(texture, other.texture)
                && sameRect(source, other.source)
                && sameColor(tint, other.tint)
                && fit == other.fit
                && Objects.equals(sliceBorders, other.sliceBorders)
                && Float.compare(insetLeft, other.insetLeft) == 0
                && Float.compare(insetTop, other.insetTop) == 0
                && Float.compare(insetRight, other.insetRight) == 0
                && Float.compare(insetBottom, other.insetBottom) == 0
                && visible == other.visible;
    }

    @Override
    public int hashCode() {
        return Objects.hash(texture,
                Float.floatToIntBits(source.x()), Float.floatToIntBits(source.y()),
                Float.floatToIntBits(source.width()), Float.floatToIntBits(source.height()),
                Float.floatToIntBits(tint.r()), Float.floatToIntBits(tint.g()),
                Float.floatToIntBits(tint.b()), Float.floatToIntBits(tint.a()),
                fit, sliceBorders, insetLeft, insetTop, insetRight, insetBottom, visible);
    }

    @Override
    public String toString() {
        return "TextureLayer(" + (texture == null ? "empty" : texture.id()) + " " + fit + ")";
    }
}
