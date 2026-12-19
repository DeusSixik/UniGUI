package dev.sixik.unigui.widgets.display;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.style.StyleAnimationIds;
import dev.sixik.unigui.api.style.StyleIds;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

@AiDoc(
        summary = "Horizontal or vertical divider line widget for visually grouping interface sections.",
        purpose = "Demarcates visual boundaries between toolbar buttons, menu lists, or layout columns.",
        useWhen = {
                "Separating toolbar action groups.",
                "Dividing headers, body content, and footer toolbars."
        },
        criticalRules = {
                "orientation determines axis (HORIZONTAL expands width, VERTICAL expands height).",
                "thickness controls stroke line weight in pixels."
        },
        related = {"Box", "Orientation", "WidgetBase"})
@WikiPage(
        title = "<key:separator.title>",
        slug = "separator",
        category = "<key:core.widgets.display.category>",
        summary = "<key:separator.summary>",
        order = 60)
@WikiSection(
        title = "<key:separator.section.overview.title>",
        markdown = "<key:separator.section.overview.body>",
        order = 10)
@WikiExample(
        title = "<key:separator.example.basic.title>",
        code = "<key:separator.example.basic.code>",
        order = 10)
@XamlWidget("Separator")
public final class Separator extends WidgetBase {
    public static final String STYLE_TYPE = StyleIds.Widget.SEPARATOR;
    private final OverridableColor color = new OverridableColor(
            new MutableColor(1, 1, 1, 1), () -> invalidate(InvalidationFlags.VISUAL));
    private Orientation orientation = Orientation.HORIZONTAL;
    private float thickness = 1.0f;

    @WikiMethod(
            title = "<key:separator.method.color.title>",
            summary = "<key:separator.method.color.summary>")
    public MutableColor color() {
        return color.value();
    }

    public Orientation orientation() {
        return orientation;
    }

    @XamlProperty(value = "orientation", category = "Layout", defaultValue = "horizontal", description = "Axis along which the separator is rendered.")
    @WikiMethod(
            title = "<key:separator.method.orientation.title>",
            summary = "<key:separator.method.orientation.summary>")
    public Separator orientation(Orientation orientation) {
        Orientation normalized = orientation == null ? Orientation.HORIZONTAL : orientation;
        if (this.orientation == normalized) return this;
        this.orientation = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public float thickness() {
        return thickness;
    }

    @XamlProperty(value = "thickness", category = "Appearance", defaultValue = "1", description = "Separator thickness in UI pixels.")
    @WikiMethod(
            title = "<key:separator.method.thickness.title>",
            summary = "<key:separator.method.thickness.summary>")
    public Separator thickness(float thickness) {
        thickness = Float.isFinite(thickness) ? Math.max(0, thickness) : 0;
        if (this.thickness == thickness) return this;
        this.thickness = thickness;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(0, 0);
        } else if (orientation == Orientation.VERTICAL) {
            setDesiredSize(resolveDesiredSize(context, thickness, 0));
        } else {
            setDesiredSize(resolveDesiredSize(context, 0, thickness));
        }
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (StyleKeys.ACCENT_COLOR.equals(key) && color.overridden()) return key.type().cast(color());
        return super.instanceStyleValue(key, state);
    }

    @Override
    protected void paintContent(DrawScope draw) {
        boolean horizontal = orientation != Orientation.VERTICAL;
        float width = horizontal ? layoutBounds().width() : Math.min(thickness, layoutBounds().width());
        float height = horizontal ? Math.min(thickness, layoutBounds().height()) : layoutBounds().height();
        if (width <= 0 || height <= 0) return;
        draw.rectFilled(layoutBounds().x(), layoutBounds().y(), width, height, styleValue(StyleKeys.ACCENT_COLOR, color()));
    }

    public static final class StyleProperties {
        public static final String ACCENT_COLOR = StyleIds.Key.ACCENT_COLOR;

        private StyleProperties() {
        }
    }

    public static final class AnimationProperties {
        public static final String ACCENT_COLOR = StyleAnimationIds.Property.ACCENT_COLOR;
        public static final String OPACITY = StyleAnimationIds.Property.OPACITY;
        public static final java.util.List<String> ALL = java.util.List.of(ACCENT_COLOR, OPACITY);

        private AnimationProperties() {
        }
    }
}