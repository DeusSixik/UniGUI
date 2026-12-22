package dev.sixik.unigui.widgets;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.display.OverridableColor;
import dev.sixik.unigui.xaml.XamlProperty;

/**
 * Controls that draw a track and their own parts. Use an enclosing Box for an outer surface.
 * The mutable colors are local values. Renderers read resolved colors without modifying them.
 *
 * @param <T> concrete control type
 */
public abstract class TrackWidget<T extends TrackWidget<T>> extends WidgetBase {
    private final OverridableColor track;
    private Float trackThickness;
    private boolean themeEnabled = true;

    protected TrackWidget(float r, float g, float b, float a) {
        track = partColor(r, g, b, a);
    }

    @SuppressWarnings("unchecked")
    protected final T self() {
        return (T) this;
    }

    @Override
    public T renderer(WidgetRender renderer) {
        super.renderer(renderer);
        return self();
    }

    public boolean themeEnabled() {
        return themeEnabled;
    }

    @XamlProperty(value = "themeEnabled", category = "Appearance", defaultValue = "true", description = "Use global theme colors and metrics. Local declarations still apply.")
    public T themeEnabled(boolean enabled) {
        if (themeEnabled != enabled) {
            themeEnabled = enabled;
            invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        }
        return self();
    }

    @Override
    protected boolean includeTheme() {
        return themeEnabled;
    }

    protected final OverridableColor partColor(float r, float g, float b, float a) {
        return new OverridableColor(new MutableColor(r, g, b, a), () -> invalidate(InvalidationFlags.VISUAL));
    }

    /** Локальная толщина дорожки. Значение null оставляет выбор стилю. */
    public Float trackThickness() {
        return trackThickness;
    }

    /** Задаёт толщину дорожки без изменения размера контрола. */
    public T trackThickness(Float value) {
        trackThickness = value;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    public MutableColor trackColor() {
        return track.value();
    }

    public final ColorView renderedTrackColor() {
        return styleValue(StyleKeys.TRACK_COLOR, track.value());
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (StyleKeys.TRACK_THICKNESS.equals(key)) return key.type().cast(trackThickness);
        if (StyleKeys.TRACK_COLOR.equals(key) && track.overridden()) return key.type().cast(track.value());
        return super.instanceStyleValue(key, state);
    }

    /** Zero or an absent thickness uses the automatic size. */
    protected final float trackThickness(float available, float automatic) {
        Float size = styleValue(StyleKeys.TRACK_THICKNESS, null);
        float result = size != null && Float.isFinite(size) && size > 0 ? size : automatic;
        return Math.min(available, Math.max(1, result));
    }
}
