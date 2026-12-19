package dev.sixik.unigui.widgets.display;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.VectorPath;
import dev.sixik.unigui.api.style.StyleIds;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

@AiDoc(
        summary = "Vector path widget drawing complex custom 2D shapes, bezier curves, and polylines.",
        purpose = "Displays complex procedural vector shapes defined by VectorPath geometry.",
        useWhen = {
                "Drawing vector icons, custom arrows, stars, or polygon emblems.",
                "Mathematical curve plotting and dynamic vector lines."
        },
        criticalRules = {
                "VectorPath must be immutable or re-assigned to update visual geometry.",
                "strokeWidth applies when stroke() is enabled."
        },
        related = {"Shape", "VectorPath", "MutableColor"})
@WikiPage(
        title = "<key:path.widget.title>",
        slug = "path",
        category = "<key:core.widgets.display.category>",
        summary = "<key:path.widget.summary>",
        order = 80)
@WikiSection(
        title = "<key:path.widget.section.overview.title>",
        markdown = "<key:path.widget.section.overview.body>",
        order = 10)
@WikiExample(
        title = "<key:path.widget.example.basic.title>",
        code = "<key:path.widget.example.basic.code>",
        order = 10)
@XamlWidget("Path")
public final class Path extends WidgetBase {
    public static final String STYLE_TYPE = StyleIds.Widget.PATH;
    private final VectorPath path = new VectorPath();
    private final OverridableColor color = new OverridableColor(
            new MutableColor(1, 1, 1, 1), () -> invalidate(InvalidationFlags.VISUAL));
    private Boolean stroke;
    private Float strokeWidth;

    public Path() {
        path.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
    }

    public VectorPath path() {
        return path;
    }

    public MutableColor color() {
        return color.value();
    }

    public boolean stroke() {
        return stroke == null || stroke;
    }

    @XamlProperty(value = "stroke", category = "Appearance", defaultValue = "true", description = "Whether the vector path is stroked instead of filled.")
    @WikiMethod(
            title = "<key:path.widget.method.stroke.title>",
            summary = "<key:path.widget.method.stroke.summary>")
    public Path stroke(boolean stroke) {
        if (this.stroke != null && this.stroke == stroke) return this;
        this.stroke = stroke;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public float strokeWidth() {
        return strokeWidth == null ? 1 : strokeWidth;
    }

    @XamlProperty(value = "strokeWidth", category = "Appearance", defaultValue = "1", description = "Path stroke width in UI pixels.")
    @WikiMethod(
            title = "<key:path.widget.method.stroke_width.title>",
            summary = "<key:path.widget.method.stroke_width.summary>")
    public Path strokeWidth(float strokeWidth) {
        float normalized = Float.isFinite(strokeWidth) ? Math.max(0.0f, strokeWidth) : 0.0f;
        if (this.strokeWidth != null && this.strokeWidth == normalized) return this;
        this.strokeWidth = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (StyleKeys.PATH_COLOR.equals(key) && color.overridden()) return key.type().cast(color());
        if (StyleKeys.PATH_STROKE_WIDTH.equals(key)) return key.type().cast(strokeWidth);
        if (StyleKeys.PATH_STROKE.equals(key)) return key.type().cast(stroke);
        return super.instanceStyleValue(key, state);
    }

    @Override
    protected void paintContent(DrawScope draw) {
        if (path.isEmpty()) return;
        boolean effectiveStroke = styleValue(StyleKeys.PATH_STROKE, true);
        ColorView effectiveColor = styleValue(StyleKeys.PATH_COLOR, color());
        float effectiveWidth = styleValue(StyleKeys.PATH_STROKE_WIDTH, 1f);
        if (effectiveStroke && (!Float.isFinite(effectiveWidth) || effectiveWidth <= 0)) return;
        Paint paint = effectiveStroke
                ? Paint.stroke(effectiveColor, effectiveWidth)
                : Paint.fill(effectiveColor);
        draw.path(path, layoutBounds().x(), layoutBounds().y(),
                layoutBounds().width(), layoutBounds().height(), paint);
    }

    public static final class StyleProperties {
        public static final String COLOR = StyleIds.Key.PATH_COLOR;
        public static final String STROKE = StyleIds.Key.PATH_STROKE;
        public static final String STROKE_WIDTH = StyleIds.Key.PATH_STROKE_WIDTH;

        private StyleProperties() {
        }
    }
}