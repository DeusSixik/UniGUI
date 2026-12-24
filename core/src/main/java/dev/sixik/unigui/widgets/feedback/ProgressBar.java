package dev.sixik.unigui.widgets.feedback;


import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.style.StyleAnimationIds;
import dev.sixik.unigui.api.style.StyleIds;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.widgets.TrackWidget;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.OverridableColor;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

/**
 * Progress widget for operations with a measurable range.
 *
 * <p>Use {@link #indeterminate(boolean)} when the operation is still progress-like,
 * but the current value is temporarily unknown. For a generic "busy" activity
 * indicator that is not tied to a range/value contract, use {@link LoadingIndicator}
 * with {@link LoadingIndicator.Mode#BAR} instead.</p>
 */
@AiDoc(summary = "Progress bar widget visualizing task progress across a numeric range with support for indeterminate mode and animations.")
@WikiPage(
        title = "ProgressBar",
        slug = "progress-bar",
        category = "<key:feedback.category>",
        summary = "<key:progress.bar.summary>"
)
@WikiSection(
        title = "<key:wiki.section.overview.title>",
        markdown = "<key:progress.bar.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:progress.bar.example.basic.title>",
        code = "ProgressBar bar = new ProgressBar();\nbar.range(0.0f, 100.0f).value(45.0f);"
)
@WikiLink(
        label = "LoadingIndicator",
        target = "page:loading-indicator",
        description = "<key:loading.indicator.summary>"
)
@XamlWidget("ProgressBar")
public class ProgressBar extends TrackWidget<ProgressBar> implements StylePart.Preview {
    private WidgetState previewState;
    public static final String STYLE_TYPE = StyleIds.Widget.PROGRESS_BAR;
    public static final float DEFAULT_PREFERRED_WIDTH = 120.0f;
    public static final float DEFAULT_PREFERRED_HEIGHT = 12.0f;
    private final OverridableColor fillColor = partColor(0.25f, 0.78f, 1.0f, 1.0f);
    private float preferredWidth = DEFAULT_PREFERRED_WIDTH;
    private float preferredHeight = DEFAULT_PREFERRED_HEIGHT;
    private float min;
    private float max = 1.0f;
    private float value;
    private Orientation orientation = Orientation.HORIZONTAL;
    private boolean indeterminate;
    private float indeterminateOffset;
    private float indeterminateSpeed = 0.85f;

    @AiDoc(summary = "Constructs a ProgressBar with default [0, 1] range and styling.")
    @WikiMethod(summary = "<key:progress.bar.method.ctorDefault>")
    public ProgressBar() {
        super(0.16f, 0.16f, 0.16f, 1);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float positiveOr(float value, float fallback) {
        return Float.isFinite(value) && value > 0.0f ? value : fallback;
    }

    private static float wrap01(float value) {
        if (!Float.isFinite(value)) return 0.0f;
        return value - (float) Math.floor(value);
    }

    @AiDoc(summary = "Returns the minimum progress value.")
    @WikiMethod(summary = "<key:progress.bar.method.minGet>")
    @WikiReturn("<key:progress.bar.return.min>")
    public float min() {
        return min;
    }

    @XamlProperty(value = "min", category = "Behavior", defaultValue = "0", description = "Minimum progress value.")
    @AiDoc(summary = "Sets the minimum progress value.")
    @WikiMethod(summary = "<key:progress.bar.method.minSet>")
    @WikiReturn("<key:progress.bar.return.this>")
    public ProgressBar min(
            @WikiParameter(description = "<key:progress.bar.param.min>")
            float min
    ) {
        return range(min, max);
    }

    @AiDoc(summary = "Returns the maximum progress value.")
    @WikiMethod(summary = "<key:progress.bar.method.maxGet>")
    @WikiReturn("<key:progress.bar.return.max>")
    public float max() {
        return max;
    }

    @XamlProperty(value = "max", category = "Behavior", defaultValue = "1", description = "Maximum progress value.")
    @AiDoc(summary = "Sets the maximum progress value.")
    @WikiMethod(summary = "<key:progress.bar.method.maxSet>")
    @WikiReturn("<key:progress.bar.return.this>")
    public ProgressBar max(
            @WikiParameter(description = "<key:progress.bar.param.max>")
            float max
    ) {
        return range(min, max);
    }

    @AiDoc(summary = "Sets both minimum and maximum bounds simultaneously.")
    @WikiMethod(summary = "<key:progress.bar.method.range>")
    @WikiReturn("<key:progress.bar.return.this>")
    public ProgressBar range(
            @WikiParameter(description = "<key:progress.bar.param.min>")
            float min,
            @WikiParameter(description = "<key:progress.bar.param.max>")
            float max
    ) {
        if (max < min) {
            float swap = min;
            min = max;
            max = swap;
        }
        this.min = min;
        this.max = max;
        value(value);
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the current numeric progress value.")
    @WikiMethod(summary = "<key:progress.bar.method.valueGet>")
    @WikiReturn("<key:progress.bar.return.value>")
    public float value() {
        return value;
    }

    @XamlProperty(value = "value", category = "Behavior", defaultValue = "0", description = "Current progress value clamped to min/max.")
    @AiDoc(summary = "Sets the current numeric progress value, clamped to [min, max].")
    @WikiMethod(summary = "<key:progress.bar.method.valueSet>")
    @WikiReturn("<key:progress.bar.return.this>")
    public ProgressBar value(
            @WikiParameter(description = "<key:progress.bar.param.value>")
            float value
    ) {
        float normalized = clamp(value, min, max);
        if (this.value == normalized) return this;
        this.value = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the normalized progress ratio between 0.0 and 1.0.")
    @WikiMethod(summary = "<key:progress.bar.method.progressGet>")
    @WikiReturn("<key:progress.bar.return.progress>")
    public float progress() {
        float range = max - min;
        return range == 0.0f ? 0.0f : clamp((value - min) / range, 0.0f, 1.0f);
    }

    @AiDoc(summary = "Returns true if indeterminate animation mode is enabled.")
    @WikiMethod(summary = "<key:progress.bar.method.indeterminateGet>")
    @WikiReturn("<key:progress.bar.return.indeterminate>")
    public boolean indeterminate() {
        return indeterminate;
    }

    @XamlProperty(value = "indeterminate", category = "Behavior", defaultValue = "false", description = "Whether the progress bar shows an indeterminate animation.")
    @AiDoc(summary = "Enables or disables indeterminate continuous activity animation.")
    @WikiMethod(summary = "<key:progress.bar.method.indeterminateSet>")
    @WikiReturn("<key:progress.bar.return.this>")
    public ProgressBar indeterminate(
            @WikiParameter(description = "<key:progress.bar.param.indeterminate>")
            boolean indeterminate
    ) {
        if (this.indeterminate == indeterminate) return this;
        this.indeterminate = indeterminate;
        invalidateStyleState();
        return this;
    }

    public float indeterminateOffset() {
        return indeterminateOffset;
    }

    public float indeterminateSpeed() {
        return indeterminateSpeed;
    }

    @XamlProperty(value = "indeterminateSpeed", category = "Behavior", defaultValue = "0.85", description = "Indeterminate animation speed multiplier.")
    public ProgressBar indeterminateSpeed(float indeterminateSpeed) {
        float normalized = Float.isFinite(indeterminateSpeed) ? Math.max(0.0f, indeterminateSpeed) : 0.85f;
        if (this.indeterminateSpeed == normalized) return this;
        this.indeterminateSpeed = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * @return ось полосы: горизонтальная по умолчанию
     */
    public Orientation orientation() {
        return orientation;
    }

    /**
     * Задаёт ось полосы. Вертикальная полоса заполняется снизу вверх. Предпочтительные размеры, которые не меняли
     * вручную, меняются местами, чтобы вертикальная полоса была высокой, а не широкой.
     *
     * @param orientation ось или {@code null} (трактуется как горизонтальная)
     * @return эта полоса
     */
    @XamlProperty(value = "orientation", category = "Layout", defaultValue = "horizontal", description = "Progress bar axis; vertical bars fill from bottom to top.")
    public ProgressBar orientation(Orientation orientation) {
        Orientation normalized = orientation == null ? Orientation.HORIZONTAL : orientation;
        if (this.orientation == normalized) return this;
        boolean wasVertical = this.orientation == Orientation.VERTICAL;
        boolean untouched = preferredWidth == (wasVertical ? DEFAULT_PREFERRED_HEIGHT : DEFAULT_PREFERRED_WIDTH)
                && preferredHeight == (wasVertical ? DEFAULT_PREFERRED_WIDTH : DEFAULT_PREFERRED_HEIGHT);
        this.orientation = normalized;
        if (untouched) {
            boolean vertical = normalized == Orientation.VERTICAL;
            preferredWidth = vertical ? DEFAULT_PREFERRED_HEIGHT : DEFAULT_PREFERRED_WIDTH;
            preferredHeight = vertical ? DEFAULT_PREFERRED_WIDTH : DEFAULT_PREFERRED_HEIGHT;
        }
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public MutableColor fillColor() {
        return fillColor.value();
    }

    public float preferredWidth() {
        return preferredWidth;
    }

    @XamlProperty(value = "preferredWidth", category = "Layout", defaultValue = "120", description = "Intrinsic progress bar width before layout constraints are applied.")
    public ProgressBar preferredWidth(float preferredWidth) {
        float normalized = positiveOr(preferredWidth, DEFAULT_PREFERRED_WIDTH);
        if (this.preferredWidth == normalized) return this;
        this.preferredWidth = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public float preferredHeight() {
        return preferredHeight;
    }

    @XamlProperty(value = "preferredHeight", category = "Layout", defaultValue = "12", description = "Intrinsic progress bar height before layout constraints are applied.")
    public ProgressBar preferredHeight(float preferredHeight) {
        float normalized = positiveOr(preferredHeight, DEFAULT_PREFERRED_HEIGHT);
        if (this.preferredHeight == normalized) return this;
        this.preferredHeight = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public ProgressBar preferredSize(float width, float height) {
        return preferredWidth(width).preferredHeight(height);
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(0.0f, 0.0f);
            return;
        }
        setDesiredSize(resolveDesiredSize(context, preferredWidth, preferredHeight));
    }

    @Override
    public void previewStyleState(WidgetState state) {
        if (state == previewState) return;
        if (state != null && !StylePart.PROGRESS_STATES.contains(state)) {
            throw new IllegalArgumentException("Unsupported ProgressBar state " + state);
        }
        previewState = state;
        invalidateStyleState();
    }

    @Override
    protected WidgetState styleState() {
        if (previewState != null) return previewState;
        WidgetState state = super.styleState();
        return indeterminate ? state.and(WidgetState.INDETERMINATE) : state;
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (StyleKeys.ACCENT_COLOR.equals(key) && fillColor.overridden()) return key.type().cast(fillColor());
        return super.instanceStyleValue(key, state);
    }

    public final ColorView renderedFillColor() {
        return styleValue(StyleKeys.ACCENT_COLOR, fillColor());
    }

    @Override
    protected void paintContent(DrawScope draw) {
        float x = layoutBounds().x();
        float y = layoutBounds().y();
        float width = layoutBounds().width();
        float height = layoutBounds().height();
        if (width <= 0 || height <= 0) return;
        boolean vertical = orientation == Orientation.VERTICAL;
        if (vertical) {
            float track = trackThickness(width, width);
            x += (width - track) * 0.5f;
            width = track;
        } else {
            float track = trackThickness(height, height);
            y += (height - track) * 0.5f;
            height = track;
        }
        draw.rectFilled(x, y, width, height, renderedTrackColor());
        float length = vertical ? height : width;
        boolean moving = styleState().contains(WidgetState.INDETERMINATE);
        float fill = moving ? Math.max(8, length * 0.32f) : length * progress();
        if (fill <= 0) return;
        // В Designer показываем сегмент по центру, сохраняя фазу реальной анимации.
        float offset = previewState == null ? indeterminateOffset : 0.5f;
        float end = moving ? offset * (length + fill) : fill;
        if (moving) draw.pushClip(x, y, width, height);
        try {
            if (vertical) draw.rectFilled(x, y + height - end, width, fill, renderedFillColor());
            else draw.rectFilled(x + end - fill, y, fill, height, renderedFillColor());
        } finally {
            if (moving) draw.popClip();
        }
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        if (!indeterminate || frame == null || indeterminateSpeed == 0 || visibility() != Visibility.VISIBLE) return;
        float delta = Float.isFinite(frame.deltaSeconds()) ? Math.max(0.0f, frame.deltaSeconds()) : 0.0f;
        indeterminateOffset = wrap01(indeterminateOffset + delta * indeterminateSpeed);
        invalidate(InvalidationFlags.VISUAL);
    }

    public static final class StyleProperties {
        public static final String TRACK_COLOR = StyleIds.Key.TRACK_COLOR;
        public static final String TRACK_THICKNESS = StyleIds.Key.TRACK_THICKNESS;
        public static final String ACCENT_COLOR = StyleIds.Key.ACCENT_COLOR;

        private StyleProperties() {
        }
    }

    public static final class AnimationProperties {
        public static final String VALUE = StyleAnimationIds.Property.VALUE;
        public static final String TRACK_COLOR = StyleAnimationIds.Property.TRACK_COLOR;
        public static final String ACCENT_COLOR = StyleAnimationIds.Property.ACCENT_COLOR;
        public static final String OPACITY = StyleAnimationIds.Property.OPACITY;
        public static final String SCALE = StyleAnimationIds.Property.SCALE;
        public static final java.util.List<String> ALL = java.util.List.of(VALUE, TRACK_COLOR, ACCENT_COLOR, OPACITY, SCALE);

        private AnimationProperties() {
        }
    }

    public static final class AnimationEvents {
        public static final String ON_FOCUS = StyleAnimationIds.Event.ON_FOCUS;
        public static final String ON_BLUR = StyleAnimationIds.Event.ON_BLUR;
        public static final String ON_HOVER = StyleAnimationIds.Event.ON_HOVER;
        public static final String ON_PRESS = StyleAnimationIds.Event.ON_PRESS;
        public static final String ON_RELEASE = StyleAnimationIds.Event.ON_RELEASE;
        public static final java.util.List<String> ALL = java.util.List.of(ON_FOCUS, ON_BLUR, ON_HOVER, ON_PRESS, ON_RELEASE);

        private AnimationEvents() {
        }
    }
}
