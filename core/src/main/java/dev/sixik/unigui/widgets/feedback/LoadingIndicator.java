package dev.sixik.unigui.widgets.feedback;


import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.LayoutSize;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.style.StyleIds;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.widgets.TrackWidget;
import dev.sixik.unigui.widgets.display.OverridableColor;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

/**
 * Generic animated activity indicator.
 *
 * <p>{@link Mode#BAR} communicates that work is in progress without exposing a
 * progress range. Use {@link ProgressBar#indeterminate(boolean)} when the UI
 * represents progress for a ranged operation, but the current value is unknown.</p>
 */
@AiDoc(summary = "Multi-mode loading and progress feedback widget supporting spinner, bar, pulse, and dot animations.")
@WikiPage(
        title = "LoadingIndicator",
        slug = "loading-indicator",
        category = "<key:feedback.category>",
        summary = "<key:loading.indicator.summary>"
)
@WikiSection(
        title = "<key:wiki.section.overview.title>",
        markdown = "<key:loading.indicator.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:loading.indicator.example.basic.title>",
        code = "LoadingIndicator indicator = new LoadingIndicator();\nindicator.mode(LoadingIndicator.Mode.SPINNER).start();"
)
@WikiLink(
        label = "Spinner",
        target = "page:spinner",
        description = "<key:spinner.summary>"
)
@WikiLink(
        label = "ProgressBar",
        target = "page:progress-bar",
        description = "<key:progress.bar.summary>"
)
@XamlWidget("LoadingIndicator")
public class LoadingIndicator extends TrackWidget<LoadingIndicator> {
    public static final String STYLE_TYPE = StyleIds.Widget.LOADING_INDICATOR;

    public static final float DEFAULT_PREFERRED_SIZE = 24.0f;
    public static final float DEFAULT_BAR_PREFERRED_WIDTH = 96.0f;
    public static final float DEFAULT_BAR_PREFERRED_HEIGHT = 8.0f;
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final float PI = (float) Math.PI;
    private final OverridableColor accentColor = partColor(0.25f, 0.78f, 1.0f, 1.0f);
    private final MutableColor secondaryColor = new MutableColor(1.0f, 1.0f, 1.0f, 0.95f);
    private Mode mode = Mode.SPINNER;
    private Spinner.Style spinnerStyle = Spinner.Style.DEFAULT;
    private boolean running = true;
    // Several spinner styles span more than one cycle. Changing speed must not rewind them.
    private double cycles;
    private ColorView accent;
    private final MutableColor fadedColor = new MutableColor();
    private float speed = 1.0f;
    private int segments = 8;
    private int dots;
    private int activeDots = 4;
    private int arcs = 3;
    private float thickness = 3.0f;
    private float radius;
    private float angle = (float) (Math.PI * 1.45);
    private float preferredWidth = Float.NaN;
    private float preferredHeight = Float.NaN;

    @AiDoc(summary = "Constructs a LoadingIndicator initialized with SPINNER mode and default styling.")
    @WikiMethod(summary = "<key:loading.indicator.method.ctorDefault>")
    public LoadingIndicator() {
        super(0.16f, 0.17f, 0.19f, 0.75f);
        secondaryColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
    }

    private static float positiveOr(float value, float fallback) {
        return Float.isFinite(value) && value > 0.0f ? value : fallback;
    }

    private static float wrap01(float value) {
        if (!Float.isFinite(value)) return 0.0f;
        float wrapped = value % 1.0f;
        return wrapped < 0.0f ? wrapped + 1.0f : wrapped;
    }

    private static void strokeCircle(DrawScope draw, float centerX, float centerY, float radius,
                                     int segments, ColorView color, float thickness) {
        draw.pathClear();
        for (int i = 0; i <= segments; i++) {
            float a = i * TAU / segments;
            draw.pathLineTo(centerX + cos(a) * radius, centerY + sin(a) * radius);
        }
        draw.pathStroke(color, false, thickness);
    }

    private static void strokeArc(DrawScope draw, float centerX, float centerY, float radius,
                                  float minAngle, float maxAngle, int segments,
                                  ColorView color, float thickness) {
        draw.pathClear();
        int count = Math.max(2, segments);
        for (int i = 0; i < count; i++) {
            float t = i / (float) (count - 1);
            float a = minAngle + t * (maxAngle - minAngle);
            draw.pathLineTo(centerX + cos(a) * radius, centerY + sin(a) * radius);
        }
        draw.pathStroke(color, false, thickness);
    }

    private static float sectionFillAlpha(float start, float a, float arcAngle) {
        float value = 0.0f;
        if (start > a && start < a + arcAngle) {
            value = 1.0f - (start - a) / arcAngle;
        } else if (start < a) {
            value = 1.0f;
        }
        return 1.0f - value;
    }

    private static float sectionFadeAlpha(float start, float a, float arcAngle) {
        float value = 0.0f;
        if (start > a && start < a + arcAngle) {
            value = 1.0f - (start - a) / arcAngle;
        } else if (start < a) {
            value = 1.0f;
        }
        return value;
    }

    private static float wrapRadians(float value) {
        float wrapped = value % TAU;
        return wrapped < 0.0f ? wrapped + TAU : wrapped;
    }

    private static float sin(float value) {
        return (float) Math.sin(value);
    }

    private static float cos(float value) {
        return (float) Math.cos(value);
    }

    private MutableColor colorWithAlpha(ColorView source, float alphaMultiplier) {
        return fadedColor.set(source.r(), source.g(), source.b(), source.a() * clamp01(alphaMultiplier));
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) return 1.0f;
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    @AiDoc(summary = "Returns the active display mode (SPINNER, BAR, DOTS).")
    @WikiMethod(summary = "<key:loading.indicator.method.modeGet>")
    @WikiReturn("<key:loading.indicator.return.mode>")
    public Mode mode() {
        return mode;
    }

    @XamlProperty(value = "mode", category = "Behavior", defaultValue = "spinner", description = "Indicator rendering mode.")
    @AiDoc(summary = "Sets the loading indicator display mode.")
    @WikiMethod(summary = "<key:loading.indicator.method.modeSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator mode(
            @WikiParameter(description = "<key:loading.indicator.param.mode>")
            Mode mode
    ) {
        Mode normalized = mode == null ? Mode.SPINNER : mode;
        if (this.mode == normalized) return this;
        this.mode = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns true if the animation is currently running.")
    @WikiMethod(summary = "<key:loading.indicator.method.runningGet>")
    @WikiReturn("<key:loading.indicator.return.running>")
    public boolean running() {
        return running;
    }

    @XamlProperty(value = "running", category = "Behavior", defaultValue = "true", description = "Whether the indicator animation advances over time.")
    @AiDoc(summary = "Starts or stops the animation.")
    @WikiMethod(summary = "<key:loading.indicator.method.runningSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator running(
            @WikiParameter(description = "<key:loading.indicator.param.running>")
            boolean running
    ) {
        if (this.running == running) return this;
        this.running = running;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Starts the indicator animation.")
    @WikiMethod(summary = "<key:loading.indicator.method.start>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator start() {
        return running(true);
    }

    @AiDoc(summary = "Stops the indicator animation.")
    @WikiMethod(summary = "<key:loading.indicator.method.stop>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator stop() {
        return running(false);
    }

    @AiDoc(summary = "Returns the current animation phase normalized between 0.0 and 1.0.")
    @WikiMethod(summary = "<key:loading.indicator.method.phaseGet>")
    @WikiReturn("<key:loading.indicator.return.phase>")
    public float phase() {
        return wrap01((float) (cycles % 1.0));
    }

    @XamlProperty(value = "phase", category = "Behavior", defaultValue = "0", description = "Initial animation phase in the 0..1 range.")
    @AiDoc(summary = "Manually sets the animation phase value.")
    @WikiMethod(summary = "<key:loading.indicator.method.phaseSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator phase(
            @WikiParameter(description = "<key:loading.indicator.param.phase>")
            float phase
    ) {
        float normalized = wrap01(phase);
        if (cycles == normalized) return this;
        cycles = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the animation speed multiplier.")
    @WikiMethod(summary = "<key:loading.indicator.method.speedGet>")
    @WikiReturn("<key:loading.indicator.return.speed>")
    public float speed() {
        return speed;
    }

    @XamlProperty(value = "speed", category = "Behavior", defaultValue = "1", description = "Animation speed multiplier.")
    @AiDoc(summary = "Sets the animation speed multiplier.")
    @WikiMethod(summary = "<key:loading.indicator.method.speedSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator speed(
            @WikiParameter(description = "<key:loading.indicator.param.speed>")
            float speed
    ) {
        float normalized = Float.isFinite(speed) ? Math.max(0.0f, speed) : 1.0f;
        if (this.speed == normalized) return this;
        this.speed = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the segment count for segmented styles.")
    @WikiMethod(summary = "<key:loading.indicator.method.segmentsGet>")
    @WikiReturn("<key:loading.indicator.return.segments>")
    public int segments() {
        return segments;
    }

    @XamlProperty(value = "segments", category = "Appearance", defaultValue = "8", description = "Segment count for segmented spinner styles.")
    @AiDoc(summary = "Sets the segment count for segmented styles.")
    @WikiMethod(summary = "<key:loading.indicator.method.segmentsSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator segments(
            @WikiParameter(description = "<key:loading.indicator.param.segments>")
            int segments
    ) {
        int normalized = Math.max(3, Math.min(96, segments));
        if (this.segments == normalized) return this;
        this.segments = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the active spinner style preset.")
    @WikiMethod(summary = "<key:loading.indicator.method.spinnerStyleGet>")
    @WikiReturn("<key:loading.indicator.return.spinnerStyle>")
    public Spinner.Style spinnerStyle() {
        return spinnerStyle;
    }

    @XamlProperty(value = "spinnerStyle", category = "Appearance", defaultValue = "default", description = "Visual style used when mode is spinner.")
    @AiDoc(summary = "Sets the spinner style preset.")
    @WikiMethod(summary = "<key:loading.indicator.method.spinnerStyleSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator spinnerStyle(
            @WikiParameter(description = "<key:loading.indicator.param.spinnerStyle>")
            Spinner.Style spinnerStyle
    ) {
        Spinner.Style normalized = spinnerStyle == null ? Spinner.Style.DEFAULT : spinnerStyle;
        if (this.spinnerStyle == normalized) return this;
        this.spinnerStyle = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the total dot count for dotted styles.")
    @WikiMethod(summary = "<key:loading.indicator.method.dotsGet>")
    @WikiReturn("<key:loading.indicator.return.dots>")
    public int dots() {
        return dots > 0 ? dots : mode == Mode.DOTS ? 3 : 8;
    }

    @XamlProperty(value = "dots", category = "Appearance", defaultValue = "8", description = "Dot count for dotted loading styles.")
    @AiDoc(summary = "Sets the total dot count for dotted styles.")
    @WikiMethod(summary = "<key:loading.indicator.method.dotsSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator dots(
            @WikiParameter(description = "<key:loading.indicator.param.dots>")
            int dots
    ) {
        int normalized = Math.max(2, Math.min(32, dots));
        if (this.dots == normalized) return this;
        this.dots = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the active highlighted dot count.")
    @WikiMethod(summary = "<key:loading.indicator.method.activeDotsGet>")
    @WikiReturn("<key:loading.indicator.return.activeDots>")
    public int activeDots() {
        return activeDots;
    }

    @XamlProperty(value = "activeDots", category = "Appearance", defaultValue = "4", description = "Number of highlighted dots in dotted styles.")
    @AiDoc(summary = "Sets the active highlighted dot count.")
    @WikiMethod(summary = "<key:loading.indicator.method.activeDotsSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator activeDots(
            @WikiParameter(description = "<key:loading.indicator.param.activeDots>")
            int activeDots
    ) {
        int normalized = Math.max(1, Math.min(32, activeDots));
        if (this.activeDots == normalized) return this;
        this.activeDots = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the arc count for multi-arc styles.")
    @WikiMethod(summary = "<key:loading.indicator.method.arcsGet>")
    @WikiReturn("<key:loading.indicator.return.arcs>")
    public int arcs() {
        return arcs;
    }

    @XamlProperty(value = "arcs", category = "Appearance", defaultValue = "3", description = "Arc count for multi-arc spinner styles.")
    @AiDoc(summary = "Sets the arc count for multi-arc styles.")
    @WikiMethod(summary = "<key:loading.indicator.method.arcsSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator arcs(
            @WikiParameter(description = "<key:loading.indicator.param.arcs>")
            int arcs
    ) {
        int normalized = Math.max(1, Math.min(12, arcs));
        if (this.arcs == normalized) return this;
        this.arcs = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the stroke thickness in UI pixels.")
    @WikiMethod(summary = "<key:loading.indicator.method.thicknessGet>")
    @WikiReturn("<key:loading.indicator.return.thickness>")
    public float thickness() {
        return thickness;
    }

    @XamlProperty(value = "thickness", category = "Appearance", defaultValue = "3", description = "Stroke thickness in UI pixels.")
    @AiDoc(summary = "Sets the stroke thickness in UI pixels.")
    @WikiMethod(summary = "<key:loading.indicator.method.thicknessSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator thickness(
            @WikiParameter(description = "<key:loading.indicator.param.thickness>")
            float thickness
    ) {
        float normalized = Float.isFinite(thickness) ? Math.max(1.0f, thickness) : 3.0f;
        if (this.thickness == normalized) return this;
        this.thickness = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the explicit indicator radius in UI pixels, or 0 if auto-computed.")
    @WikiMethod(summary = "<key:loading.indicator.method.radiusGet>")
    @WikiReturn("<key:loading.indicator.return.radius>")
    public float radius() {
        return radius;
    }

    @XamlProperty(value = "radius", category = "Appearance", defaultValue = "0", description = "Explicit indicator radius; 0 derives it from bounds.")
    @AiDoc(summary = "Sets an explicit indicator radius in UI pixels.")
    @WikiMethod(summary = "<key:loading.indicator.method.radiusSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator radius(
            @WikiParameter(description = "<key:loading.indicator.param.radius>")
            float radius
    ) {
        float normalized = Float.isFinite(radius) ? Math.max(0.0f, radius) : 0.0f;
        if (this.radius == normalized) return this;
        this.radius = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the arc sweep angle in radians.")
    @WikiMethod(summary = "<key:loading.indicator.method.angleGet>")
    @WikiReturn("<key:loading.indicator.return.angle>")
    public float angle() {
        return angle;
    }

    @XamlProperty(value = "angle", category = "Appearance", defaultValue = "4.555", description = "Arc sweep angle in radians for arc-based styles.")
    @AiDoc(summary = "Sets the arc sweep angle in radians.")
    @WikiMethod(summary = "<key:loading.indicator.method.angleSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator angle(
            @WikiParameter(description = "<key:loading.indicator.param.radians>")
            float radians
    ) {
        float normalized = Float.isFinite(radians) ? Math.max(0.0f, radians) : (float) (Math.PI * 1.45);
        if (this.angle == normalized) return this;
        this.angle = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Sets both preferred width and height simultaneously in UI pixels.")
    @WikiMethod(summary = "<key:loading.indicator.method.indicatorSize>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator indicatorSize(
            @WikiParameter(description = "<key:loading.indicator.param.size>")
            float size
    ) {
        float normalized = positiveOr(size, DEFAULT_PREFERRED_SIZE);
        return preferredSize(normalized, normalized);
    }

    @AiDoc(summary = "Returns the preferred indicator width.")
    @WikiMethod(summary = "<key:loading.indicator.method.preferredWidthGet>")
    @WikiReturn("<key:loading.indicator.return.preferredWidth>")
    public float preferredWidth() {
        return effectivePreferredWidth();
    }

    @XamlProperty(value = "preferredWidth", category = "Layout", defaultValue = "24", description = "Intrinsic indicator width before layout constraints are applied.")
    @AiDoc(summary = "Sets the preferred indicator width in UI pixels.")
    @WikiMethod(summary = "<key:loading.indicator.method.preferredWidthSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator preferredWidth(
            @WikiParameter(description = "<key:loading.indicator.param.preferredWidth>")
            float preferredWidth
    ) {
        float normalized = positiveOr(preferredWidth, defaultPreferredWidth());
        if (this.preferredWidth == normalized) return this;
        this.preferredWidth = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the preferred indicator height.")
    @WikiMethod(summary = "<key:loading.indicator.method.preferredHeightGet>")
    @WikiReturn("<key:loading.indicator.return.preferredHeight>")
    public float preferredHeight() {
        return effectivePreferredHeight();
    }

    @XamlProperty(value = "preferredHeight", category = "Layout", defaultValue = "24", description = "Intrinsic indicator height before layout constraints are applied.")
    @AiDoc(summary = "Sets the preferred indicator height in UI pixels.")
    @WikiMethod(summary = "<key:loading.indicator.method.preferredHeightSet>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator preferredHeight(
            @WikiParameter(description = "<key:loading.indicator.param.preferredHeight>")
            float preferredHeight
    ) {
        float normalized = positiveOr(preferredHeight, defaultPreferredHeight());
        if (this.preferredHeight == normalized) return this;
        this.preferredHeight = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Sets independent preferred width and height.")
    @WikiMethod(summary = "<key:loading.indicator.method.preferredSize>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator preferredSize(
            @WikiParameter(description = "<key:loading.indicator.param.width>")
            float width,
            @WikiParameter(description = "<key:loading.indicator.param.height>")
            float height
    ) {
        return preferredWidth(width).preferredHeight(height);
    }

    @AiDoc(summary = "Resets dimensions to the default preferred size for the current mode.")
    @WikiMethod(summary = "<key:loading.indicator.method.useDefaultPreferredSize>")
    @WikiReturn("<key:loading.indicator.return.this>")
    public LoadingIndicator useDefaultPreferredSize() {
        if (Float.isNaN(preferredWidth) && Float.isNaN(preferredHeight)) return this;
        preferredWidth = Float.NaN;
        preferredHeight = Float.NaN;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the primary accent color.")
    @WikiMethod(summary = "<key:loading.indicator.method.accentColor>")
    @WikiReturn("<key:loading.indicator.return.accentColor>")
    public MutableColor accentColor() {
        return accentColor.value();
    }

    @AiDoc(summary = "Returns the secondary highlight color.")
    @WikiMethod(summary = "<key:loading.indicator.method.secondaryColor>")
    @WikiReturn("<key:loading.indicator.return.secondaryColor>")
    public MutableColor secondaryColor() {
        return secondaryColor;
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(LayoutSize.ZERO);
            return;
        }
        setDesiredSize(resolveDesiredSize(context, effectivePreferredWidth(), effectivePreferredHeight()));
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        if (!running || visibility() != Visibility.VISIBLE || speed <= 0.0f) return;
        float deltaSeconds = frame == null ? 1.0f / 60.0f : frame.deltaSeconds();
        if (!Float.isFinite(deltaSeconds) || deltaSeconds <= 0) return;
        cycles += (double) deltaSeconds * speed;
        invalidate(InvalidationFlags.VISUAL);
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (StyleKeys.ACCENT_COLOR.equals(key) && accentColor.overridden()) return key.type().cast(accentColor());
        return super.instanceStyleValue(key, state);
    }

    public final ColorView renderedAccentColor() {
        return styleValue(StyleKeys.ACCENT_COLOR, accentColor());
    }

    @Override
    protected void paintContent(DrawScope draw) {
        if (layoutBounds().width() <= 0 || layoutBounds().height() <= 0) return;
        accent = renderedAccentColor();
        switch (mode) {
            case SPINNER -> renderSpinner(draw);
            case DOTS -> renderDots(draw);
            case BAR -> renderBar(draw);
        }
    }

    private void renderSpinner(DrawScope draw) {
        if (spinnerStyle != Spinner.Style.DEFAULT) {
            renderStyledSpinner(draw);
            return;
        }

        float size = Math.max(1.0f, Math.min(layoutBounds().width(), layoutBounds().height()));
        float dotSize = Math.max(2.0f, Math.min(size * 0.20f, thickness * 1.6f));
        float orbit = radius > 0 ? radius : Math.max(0, size * 0.5f - dotSize * 0.5f);
        float centerX = layoutBounds().x() + layoutBounds().width() * 0.5f;
        float centerY = layoutBounds().y() + layoutBounds().height() * 0.5f;

        for (int i = 0; i < segments; i++) {
            float angle = ((i / (float) segments) + phase() + 0.125f) * TAU - (float) Math.PI * 0.5f;
            float fade = (i + 1.0f) / segments;
            MutableColor color = colorWithAlpha(accent, 0.18f + fade * 0.82f);
            draw.circleFilled(
                    centerX + (float) Math.cos(angle) * orbit - dotSize * 0.5f,
                    centerY + (float) Math.sin(angle) * orbit - dotSize * 0.5f,
                    dotSize,
                    dotSize,
                    color);
        }
    }

    private void renderDots(DrawScope draw) {
        float width = layoutBounds().width();
        float height = layoutBounds().height();
        int count = dots();
        float dotSize = Math.min(height, width / (count * 1.65f));
        float gap = dotSize * 0.65f;
        float totalWidth = dotSize * count + gap * (count - 1);
        float startX = layoutBounds().x() + (width - totalWidth) * 0.5f;
        float centerY = layoutBounds().y() + height * 0.5f;

        for (int i = 0; i < count; i++) {
            float wave = (float) Math.sin((phase() + i / (float) count) * TAU);
            float scale = 0.72f + (wave + 1.0f) * 0.14f;
            float alpha = 0.35f + (wave + 1.0f) * 0.325f;
            float actualSize = dotSize * scale;
            draw.circleFilled(
                    startX + i * (dotSize + gap) + (dotSize - actualSize) * 0.5f,
                    centerY - actualSize * 0.5f,
                    actualSize,
                    actualSize,
                    colorWithAlpha(accent, alpha));
        }
    }

    private void renderBar(DrawScope draw) {
        float x = layoutBounds().x();
        float y = layoutBounds().y();
        float width = layoutBounds().width();
        float height = layoutBounds().height();
        float track = trackThickness(height, height);
        y += (height - track) * 0.5f;
        height = track;
        float radius = height * 0.5f;
        float thumbWidth = Math.min(width, Math.max(height, width * 0.35f));
        float travel = Math.max(0.0f, width - thumbWidth);
        float phase = phase();
        float pingPong = phase < 0.5f ? phase * 2.0f : (1.0f - phase) * 2.0f;

        draw.roundedRectFilled(x, y, width, height, radius, renderedTrackColor());
        draw.roundedRectFilled(x + travel * pingPong, y, thumbWidth, height, radius, accent);
    }

    private void renderStyledSpinner(DrawScope draw) {
        switch (spinnerStyle) {
            case ARC_SWEEP -> arcSweep(draw);
            case RING_ARC -> ringArc(draw);
            case DOTTED_TRAIL -> dottedTrail(draw);
            case DOTTED_PULSE -> dottedPulse(draw);
            case DISCRETE_FADE -> discreteFade(draw);
            case DOTS_Y -> dotsY(draw);
            case DOTS_FADE -> dotsFade(draw);
            case DOTS_RADIUS -> dotsRadius(draw);
            case DOTS_MOVING -> dotsMoving(draw);
            case GRADIENT_ARC -> gradientArc(draw);
            case MULTI_ARC -> multiArc(draw);
            case GROWING_ARCS -> growingArcs(draw);
            case SECTION_FADE -> sectionFade(draw);
            case DEFAULT -> {
            }
        }
    }

    private void arcSweep(DrawScope draw) {
        int segs = Math.max(8, segments);
        float time = time();
        float minSweep = TAU * 0.15f;
        float maxSweep = TAU * 0.85f;
        float sweepAngle = minSweep + (maxSweep - minSweep) * (0.5f + 0.5f * sin(time * 0.7f));
        float arcStart = time - sweepAngle * 0.5f + sin(time * 0.5f) * 0.4f;
        float arcEnd = arcStart + sweepAngle;
        strokeArc(draw, centerX(), centerY(), effectiveRadius(),
                arcStart, arcEnd, segs, accent, thickness);
    }

    private void ringArc(DrawScope draw) {
        int segs = Math.max(8, segments);
        float start = time();
        strokeCircle(draw, centerX(), centerY(), effectiveRadius(), segs, renderedTrackColor(), thickness);
        strokeArc(draw, centerX(), centerY(), effectiveRadius(), start, start + angle,
                segs, accent, thickness);
    }

    private void dottedTrail(DrawScope draw) {
        int dotCount = dots();
        float start = time();
        float offset = TAU / dotCount;
        float dotRadius = Math.max(1.0f, thickness * 0.5f);
        ColorView track = renderedTrackColor();
        for (int i = 0; i < dotCount; i++) {
            float a = wrapRadians(start + i * offset);
            draw.addCircleFilled(
                    centerX() + cos(-a) * effectiveRadius(),
                    centerY() + sin(-a) * effectiveRadius(),
                    dotRadius,
                    track,
                    8);
        }
        strokeArc(draw, centerX(), centerY(), effectiveRadius(), start, start + activeDotAngle(),
                dotCount, accent, thickness);
    }

    private void dottedPulse(DrawScope draw) {
        int dotCount = dots();
        int active = Math.max(1, Math.min(dotCount, activeDots));
        float start = time();
        float offset = TAU / dotCount;
        float nextDot = phase() * dotCount;
        float minRadius = Math.max(1.0f, thickness * 0.5f);

        for (int i = 0; i < dotCount; i++) {
            float a = wrapRadians(start + i * offset);
            float dotRadius = minRadius;
            float distance = (i - nextDot + dotCount) % dotCount;
            if (distance < active) {
                float wave = distance / active;
                dotRadius = Math.max(minRadius, sin(wave * PI) * thickness);
            }
            draw.addCircleFilled(
                    centerX() + cos(-a) * effectiveRadius(),
                    centerY() + sin(-a) * effectiveRadius(),
                    dotRadius,
                    accent,
                    8);
        }
    }

    private void discreteFade(DrawScope draw) {
        int dotCount = dots();
        float start = time();
        float step = PI / (dotCount - 1);
        start -= start % step;
        for (int i = 0; i < dotCount; i++) {
            float alpha = Math.max(0.1f, i / (float) (dotCount - 1));
            float a = start + i * step;
            draw.addCircleFilled(
                    centerX() + cos(a) * effectiveRadius(),
                    centerY() + sin(a) * effectiveRadius(),
                    thickness,
                    colorWithAlpha(accent, alpha),
                    8);
        }
    }

    private void dotsY(DrawScope draw) {
        int dotCount = dots();
        float start = time();
        float spacing = linearSpacing(dotCount);
        float offset = PI / Math.max(1, dotCount - 1);
        float centerY = centerY();
        float startX = layoutBounds().x() + (layoutBounds().width() - spacing * (dotCount - 1)) * 0.5f;
        for (int i = 0; i < dotCount; i++) {
            float a = start + (PI - i * offset);
            float y = centerY + sin(a * 1.35f) * thickness * 2.0f;
            if (y > centerY) y = centerY;
            draw.addCircleFilled(startX + i * spacing, y, thickness, accent, 8);
        }
    }

    private void dotsFade(DrawScope draw) {
        int dotCount = dots();
        float start = time();
        float spacing = linearSpacing(dotCount);
        float offset = PI / Math.max(1, dotCount - 1);
        float startX = layoutBounds().x() + (layoutBounds().width() - spacing * (dotCount - 1)) * 0.5f;
        for (int i = 0; i < dotCount; i++) {
            float alpha = Math.max(0.1f, sin((start + (PI - i * offset)) * 1.35f));
            draw.addCircleFilled(startX + i * spacing, centerY(),
                    thickness, colorWithAlpha(accent, alpha), 8);
        }
    }

    private void dotsRadius(DrawScope draw) {
        int dotCount = dots();
        float start = time();
        float spacing = linearSpacing(dotCount);
        float offset = PI / Math.max(1, dotCount - 1);
        float startX = layoutBounds().x() + (layoutBounds().width() - spacing * (dotCount - 1)) * 0.5f;
        MutableColor faded = colorWithAlpha(accent, 0.10f);
        for (int i = 0; i < dotCount; i++) {
            float dotRadius = Math.max(0.0f, thickness * sin((start + (PI - i * offset)) * 1.35f));
            float x = startX + i * spacing;
            draw.addCircleFilled(x, centerY(), thickness, faded, 8);
            draw.addCircleFilled(x, centerY(), dotRadius, accent, 8);
        }
    }

    private void dotsMoving(DrawScope draw) {
        int dotCount = dots();
        float start = time();
        float innerWidth = Math.max(1.0f, layoutBounds().width() - thickness * 2.0f);
        for (int i = 0; i < dotCount; i++) {
            float offset = (start * layoutBounds().width() / TAU + i * (innerWidth / dotCount)) % innerWidth;
            float dotRadius = thickness;
            if (offset < dotRadius) dotRadius = offset;
            if (offset > innerWidth - dotRadius) dotRadius = innerWidth - offset;
            draw.addCircleFilled(layoutBounds().x() + thickness + offset, centerY(),
                    Math.max(0.0f, dotRadius), accent, 8);
        }
    }

    private void gradientArc(DrawScope draw) {
        int segs = Math.max(8, segments);
        float start = time();
        float angleOffset = angle / segs;
        float thicknessStep = Math.max(0.25f, thickness / segs);
        for (int i = 1; i < segs; i++) {
            float a0 = start + (i - 1) * angleOffset;
            float a1 = start + i * angleOffset;
            draw.addLine(
                    centerX() + cos(a0) * effectiveRadius(),
                    centerY() + sin(a0) * effectiveRadius(),
                    centerX() + cos(a1) * effectiveRadius(),
                    centerY() + sin(a1) * effectiveRadius(),
                    accent,
                    thicknessStep * i);
        }
    }

    private void multiArc(DrawScope draw) {
        int segs = Math.max(8, segments);
        int arcCount = Math.max(1, arcs);
        float time = time();
        strokeCircle(draw, centerX(), centerY(), effectiveRadius(),
                segs, renderedTrackColor(), thickness);
        float sweepAngle = angle > 0.0f ? angle : TAU / arcCount * 0.5f;
        for (int arc = 0; arc < arcCount; arc++) {
            float arcStart = TAU * arc / arcCount + time;
            strokeArc(draw, centerX(), centerY(), effectiveRadius(),
                    arcStart, arcStart + sweepAngle,
                    segs, accent, thickness);
        }
    }

    private void growingArcs(DrawScope draw) {
        int segs = Math.max(8, segments);
        float start = time();
        float grow = (0.18f + 0.82f * Math.abs(sin(start * 0.7f))) * PI;
        strokeArc(draw, centerX(), centerY(), effectiveRadius(), start, start + grow * 2.0f,
                segs * 2, secondaryColor, thickness);
        strokeArc(draw, centerX(), centerY(), Math.max(0.0f, effectiveRadius() - thickness * 1.6f),
                start, start + grow, segs, accent, thickness);
    }

    private void sectionFade(DrawScope draw) {
        int arcCount = Math.max(2, arcs);
        int segs = Math.max(3, Math.max(12, segments) / arcCount);
        float arcAngle = TAU / arcCount;
        float angleOffset = arcAngle / segs;
        float start = (float) ((cycles % 2) * TAU);
        for (int arc = 0; arc < arcCount; arc++) {
            draw.pathClear();
            for (int i = 0; i <= segs + 1; i++) {
                float a = arcAngle * arc + i * angleOffset - PI * 0.75f;
                draw.pathLineTo(centerX() + cos(a) * effectiveRadius(), centerY() + sin(a) * effectiveRadius());
            }
            float a = arcAngle * arc;
            float alpha = start < TAU
                    ? sectionFillAlpha(start, a, arcAngle)
                    : sectionFadeAlpha(start - TAU, a, arcAngle);
            draw.pathStroke(colorWithAlpha(accent, Math.max(0.05f, alpha)), false, thickness);
        }
    }

    public static final class StyleProperties {
        public static final String ACCENT_COLOR = StyleIds.Key.ACCENT_COLOR;
        public static final String TRACK_COLOR = StyleIds.Key.TRACK_COLOR;
        public static final String TRACK_THICKNESS = StyleIds.Key.TRACK_THICKNESS;

        private StyleProperties() {
        }
    }

    private float centerX() {
        return layoutBounds().x() + layoutBounds().width() * 0.5f;
    }

    private float centerY() {
        return layoutBounds().y() + layoutBounds().height() * 0.5f;
    }

    private float time() {
        return (float) (cycles * TAU);
    }

    private float activeDotAngle() {
        int dotCount = dots();
        return Math.min(activeDots, dotCount) / (float) dotCount * TAU;
    }

    private float linearSpacing(int dotCount) {
        return Math.max(thickness * 2.4f,
                (Math.max(1.0f, layoutBounds().width()) - thickness * 2.0f) / Math.max(1, dotCount - 1));
    }

    private float effectiveRadius() {
        if (radius > 0.0f) return radius;
        float size = Math.max(1.0f, Math.min(layoutBounds().width(), layoutBounds().height()));
        return Math.max(1.0f, size * 0.5f - Math.max(1.0f, thickness));
    }

    private float effectivePreferredWidth() {
        return Float.isFinite(preferredWidth) ? preferredWidth : defaultPreferredWidth();
    }

    private float effectivePreferredHeight() {
        return Float.isFinite(preferredHeight) ? preferredHeight : defaultPreferredHeight();
    }

    private float defaultPreferredWidth() {
        return mode == Mode.BAR ? DEFAULT_BAR_PREFERRED_WIDTH : DEFAULT_PREFERRED_SIZE;
    }

    private float defaultPreferredHeight() {
        return mode == Mode.BAR ? DEFAULT_BAR_PREFERRED_HEIGHT : DEFAULT_PREFERRED_SIZE;
    }

    public enum Mode {
        SPINNER,
        DOTS,
        BAR
    }
}
