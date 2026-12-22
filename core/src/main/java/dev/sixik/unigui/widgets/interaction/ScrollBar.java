package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.animation.AnimationEasing;
import dev.sixik.unigui.api.animation.FloatValueWriter;
import dev.sixik.unigui.api.animation.TransitionSpec;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.style.Style;
import dev.sixik.unigui.api.style.StyleAnimationIds;
import dev.sixik.unigui.api.style.StyleIds;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.widgets.WidgetStyles;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.OverridableColor;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

@AiDoc(
        summary = "Draggable scrollbar control for scrolling content along horizontal or vertical axes.",
        purpose = "Provides an interactive scrollbar track and thumb for navigating larger scrollable viewports.",
        useWhen = {
                "Scroll large documents, lists, or custom canvas areas.",
                "Custom scrolling implementation alongside ScrollView."
        },
        criticalRules = {
                "Orientation defines the axis of movement (VERTICAL or HORIZONTAL).",
                "Thumb size is proportional to pageSize divided by range."
        },
        related = {"ScrollView", "VirtualListView", "Slider"})
@WikiPage(
        title = "<key:scroll.bar.title>",
        slug = "scroll-bar",
        category = "<key:core.widgets.interaction.category>",
        summary = "<key:scroll.bar.summary>",
        order = 190)
@WikiSection(
        title = "<key:scroll.bar.section.overview.title>",
        markdown = "<key:scroll.bar.section.overview.body>",
        order = 10)
@WikiExample(
        title = "<key:scroll.bar.example.basic.title>",
        code = "<key:scroll.bar.example.basic.code>",
        order = 10)
@XamlWidget("ScrollBar")
public class ScrollBar extends RangeControl<ScrollBar> {
    public static final String STYLE_TYPE = StyleIds.Widget.SCROLL_BAR;
    public static final float DEFAULT_SIZE = 6.0f;
    public static final float DEFAULT_GAP = 8.0f;
    public static final float DEFAULT_PREFERRED_LENGTH = 120.0f;
    public static final float DEFAULT_PREFERRED_THICKNESS = DEFAULT_SIZE;
    /**
     * Толщина тамба в покое: тонкая полоска, не отвлекает от контента.
     */
    public static final float DEFAULT_IDLE_THICKNESS = 3.0f;
    /**
     * Толщина тамба под курсором/в драге: удобная зона хвата.
     */
    public static final float DEFAULT_HOVER_THICKNESS = 6.0f;
    /**
     * Длительность expand/collapse анимации, секунды.
     */
    public static final float DEFAULT_HOVER_ANIMATION_SECONDS = 0.15f;
    private static final Object THICKNESS_ANIMATION_KEY = new Object();
    private final OverridableColor thumbColor = partColor(0.55f, 0.58f, 0.62f, 0.60f);
    private final OverridableColor thumbHoverColor = partColor(0.80f, 0.82f, 0.86f, 0.90f);
    private final MutableColor renderThumbColor = new MutableColor(0.55f, 0.58f, 0.62f, 0.60f);
    private Float idleThickness;
    private Float hoverThickness;
    private boolean visualsInitialized;
    private float visualThickness = DEFAULT_IDLE_THICKNESS;
    private final FloatValueWriter thicknessWriter = value -> visualThickness = value;
    private TransitionSpec hoverAnimation = TransitionSpec.of(DEFAULT_HOVER_ANIMATION_SECONDS, AnimationEasing.CUBIC_OUT);
    private Orientation orientation = Orientation.VERTICAL;
    private float preferredLength = DEFAULT_PREFERRED_LENGTH;
    private float preferredThickness = DEFAULT_PREFERRED_THICKNESS;
    private float min;
    private float max;
    private float value;
    private float pageSize = 1.0f;
    private float step = 16.0f;
    public ScrollBar() {
        super(0, 0, 0, 0.28f);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float positiveOr(float value, float fallback) {
        return Float.isFinite(value) && value > 0.0f ? value : fallback;
    }

    /**
     * Возвращает стандартный стиль полосы прокрутки, самостоятельно рисующей дорожку и бегунок.
     *
     * @return стандартные значения без фоновой поверхности и рамки
     */
    @Override
    protected Style defaultStyle() {
        return WidgetStyles.RangeControls.SCROLL_BAR;
    }

    @WikiMethod(
            title = "<key:scroll.bar.method.orientation.title>",
            summary = "<key:scroll.bar.method.orientation.summary>")
    public Orientation orientation() {
        return orientation;
    }

    @XamlProperty(value = "orientation", category = "Layout", defaultValue = "vertical", description = "Scrollbar axis.")
    @WikiMethod(
            title = "<key:scroll.bar.method.set_orientation.title>",
            summary = "<key:scroll.bar.method.set_orientation.summary>")
    public ScrollBar orientation(Orientation orientation) {
        Orientation normalized = orientation == null ? Orientation.VERTICAL : orientation;
        if (this.orientation == normalized) return this;
        this.orientation = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @WikiMethod(
            title = "<key:scroll.bar.method.min.title>",
            summary = "<key:scroll.bar.method.min.summary>")
    public float min() {
        return min;
    }

    @XamlProperty(value = "min", category = "Behavior", defaultValue = "0", description = "Minimum scroll value.")
    @WikiMethod(
            title = "<key:scroll.bar.method.set_min.title>",
            summary = "<key:scroll.bar.method.set_min.summary>")
    public ScrollBar min(float min) {
        return range(min, max);
    }

    @WikiMethod(
            title = "<key:scroll.bar.method.max.title>",
            summary = "<key:scroll.bar.method.max.summary>")
    public float max() {
        return max;
    }

    @XamlProperty(value = "max", category = "Behavior", defaultValue = "0", description = "Maximum scroll value.")
    @WikiMethod(
            title = "<key:scroll.bar.method.set_max.title>",
            summary = "<key:scroll.bar.method.set_max.summary>")
    public ScrollBar max(float max) {
        return range(min, max);
    }

    @WikiMethod(
            title = "<key:scroll.bar.method.range.title>",
            summary = "<key:scroll.bar.method.range.summary>")
    public ScrollBar range(float min, float max) {
        if (max < min) {
            float swap = min;
            min = max;
            max = swap;
        }
        if (this.min == min && this.max == max) return this;
        this.min = min;
        this.max = max;
        silentValue(value);
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @WikiMethod(
            title = "<key:scroll.bar.method.value.title>",
            summary = "<key:scroll.bar.method.value.summary>")
    public float value() {
        return value;
    }

    @WikiMethod(
            title = "<key:scroll.bar.method.set_value.title>",
            summary = "<key:scroll.bar.method.set_value.summary>")
    public ScrollBar value(float value) {
        setValue(value, true);
        return this;
    }

    @XamlProperty(value = "value", category = "Behavior", defaultValue = "0", description = "Initial scroll value without emitting change events during XML load.")
    @WikiMethod(
            title = "<key:scroll.bar.method.silent_value.title>",
            summary = "<key:scroll.bar.method.silent_value.summary>")
    public ScrollBar silentValue(float value) {
        setValue(value, false);
        return this;
    }

    @WikiMethod(
            title = "<key:scroll.bar.method.page_size.title>",
            summary = "<key:scroll.bar.method.page_size.summary>")
    public float pageSize() {
        return pageSize;
    }

    @XamlProperty(value = "pageSize", category = "Behavior", defaultValue = "1", description = "Visible page size used to calculate thumb length.")
    @WikiMethod(
            title = "<key:scroll.bar.method.set_page_size.title>",
            summary = "<key:scroll.bar.method.set_page_size.summary>")
    public ScrollBar pageSize(float pageSize) {
        float normalized = Float.isFinite(pageSize) ? Math.max(1, pageSize) : 1;
        if (this.pageSize == normalized) return this;
        this.pageSize = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @WikiMethod(
            title = "<key:scroll.bar.method.step.title>",
            summary = "<key:scroll.bar.method.step.summary>")
    public float step() {
        return step;
    }

    @XamlProperty(value = "step", category = "Behavior", defaultValue = "16", description = "Keyboard nudge increment.")
    @WikiMethod(
            title = "<key:scroll.bar.method.set_step.title>",
            summary = "<key:scroll.bar.method.set_step.summary>")
    public ScrollBar step(float step) {
        this.step = Float.isFinite(step) ? Math.max(1, step) : 16;
        return this;
    }

    @WikiMethod(
            title = "<key:scroll.bar.method.thumb_color.title>",
            summary = "<key:scroll.bar.method.thumb_color.summary>")
    public MutableColor thumbColor() {
        return thumbColor.value();
    }

    /**
     * Возвращает live-цвет тамба под курсором и в драге.
     *
     * @return изменяемый hover-цвет тамба
     */
    @WikiMethod(
            title = "<key:scroll.bar.method.thumb_hover_color.title>",
            summary = "<key:scroll.bar.method.thumb_hover_color.summary>")
    public MutableColor thumbHoverColor() {
        return thumbHoverColor.value();
    }

    /**
     * Возвращает текущую отрисовываемую толщину тамба.
     *
     * <p>Значение анимируется между {@link #idleThickness()} и
     * {@link #hoverThickness()} при наведении/драге. Layout-полоса при этом не
     * меняется: хит-зона стабильна, двигается только визуал.</p>
     *
     * @return визуальная толщина в пикселях UI-пространства
     */
    public float visualThickness() {
        if (!previewingState()) return visualThickness;
        WidgetState state = styleState();
        return resolvedThickness(state, thumbActive(state));
    }

    /**
     * Возвращает толщину тамба в покое.
     *
     * @return толщина без ховера в пикселях UI-пространства
     */
    @WikiMethod(
            title = "<key:scroll.bar.method.idle_thickness.title>",
            summary = "<key:scroll.bar.method.idle_thickness.summary>")
    public float idleThickness() {
        return idleThickness == null ? DEFAULT_IDLE_THICKNESS : idleThickness;
    }

    /**
     * Задаёт толщину тамба в покое.
     *
     * @param idleThickness толщина в пикселях; минимум {@code 1}
     * @return этот scrollbar для fluent-настройки
     */
    @XamlProperty(value = "idleThickness", category = "Appearance", defaultValue = "3", description = "Thumb thickness at rest in UI pixels.")
    @WikiMethod(
            title = "<key:scroll.bar.method.set_idle_thickness.title>",
            summary = "<key:scroll.bar.method.set_idle_thickness.summary>")
    public ScrollBar idleThickness(float idleThickness) {
        float normalized = Float.isFinite(idleThickness) ? Math.max(1.0f, idleThickness) : DEFAULT_IDLE_THICKNESS;
        if (this.idleThickness != null && this.idleThickness == normalized) return this;
        this.idleThickness = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Возвращает толщину тамба под курсором и в драге.
     *
     * @return расширенная толщина в пикселях UI-пространства
     */
    @WikiMethod(
            title = "<key:scroll.bar.method.hover_thickness.title>",
            summary = "<key:scroll.bar.method.hover_thickness.summary>")
    public float hoverThickness() {
        return hoverThickness == null ? DEFAULT_HOVER_THICKNESS : hoverThickness;
    }

    /**
     * Задаёт толщину тамба под курсором и в драге.
     *
     * @param hoverThickness толщина в пикселях; минимум {@code 1}
     * @return этот scrollbar для fluent-настройки
     */
    @XamlProperty(value = "hoverThickness", category = "Appearance", defaultValue = "6", description = "Thumb thickness on hover and drag in UI pixels.")
    @WikiMethod(
            title = "<key:scroll.bar.method.set_hover_thickness.title>",
            summary = "<key:scroll.bar.method.set_hover_thickness.summary>")
    public ScrollBar hoverThickness(float hoverThickness) {
        float normalized = Float.isFinite(hoverThickness) ? Math.max(1.0f, hoverThickness) : DEFAULT_HOVER_THICKNESS;
        if (this.hoverThickness != null && this.hoverThickness == normalized) return this;
        this.hoverThickness = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Возвращает spec expand/collapse анимации.
     *
     * @return параметры перехода толщины и цвета
     */
    public TransitionSpec hoverAnimation() {
        return hoverAnimation;
    }

    /**
     * Задаёт spec expand/collapse анимации.
     *
     * @param hoverAnimation параметры перехода; {@code null} означает мгновенно
     * @return этот scrollbar для fluent-настройки
     */
    public ScrollBar hoverAnimation(TransitionSpec hoverAnimation) {
        this.hoverAnimation = hoverAnimation == null ? TransitionSpec.INSTANT : hoverAnimation;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public float preferredLength() {
        return preferredLength;
    }

    @XamlProperty(value = "preferredLength", category = "Layout", defaultValue = "120", description = "Intrinsic length along the scroll axis.")
    public ScrollBar preferredLength(float preferredLength) {
        float normalized = positiveOr(preferredLength, DEFAULT_PREFERRED_LENGTH);
        if (this.preferredLength == normalized) return this;
        this.preferredLength = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public float preferredThickness() {
        return preferredThickness;
    }

    @XamlProperty(value = "preferredThickness", category = "Layout", defaultValue = "6", description = "Intrinsic thickness across the scroll axis.")
    public ScrollBar preferredThickness(float preferredThickness) {
        float normalized = positiveOr(preferredThickness, DEFAULT_PREFERRED_THICKNESS);
        if (this.preferredThickness == normalized) return this;
        this.preferredThickness = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public ScrollBar preferredSize(float length, float thickness) {
        return preferredLength(length).preferredThickness(thickness);
    }

    @WikiMethod(
            title = "<key:scroll.bar.method.on_value_changed.title>",
            summary = "<key:scroll.bar.method.on_value_changed.summary>")
    public EventSubscription onValueChanged(EventListener<? super ScrollBarValueChangedEvent> listener) {
        return on(ScrollBarValueChangedEvent.TYPE, listener);
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(0.0f, 0.0f);
            return;
        }
        if (orientation == Orientation.VERTICAL) {
            setDesiredSize(resolveDesiredSize(context, preferredThickness, preferredLength));
        } else {
            setDesiredSize(resolveDesiredSize(context, preferredLength, preferredThickness));
        }
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        boolean active = thumbActive(state);
        if (StyleKeys.THUMB_COLOR.equals(key)) {
            OverridableColor color = active ? thumbHoverColor : thumbColor;
            if (color.overridden()) return key.type().cast(color.value());
        }
        if (StyleKeys.THUMB_THICKNESS.equals(key)) {
            return key.type().cast(active ? hoverThickness : idleThickness);
        }
        return super.instanceStyleValue(key, state);
    }

    @Override
    public void tick(dev.sixik.unigui.api.core.FrameContext frame) {
        super.tick(frame);
        syncHoverVisuals();
    }

    /**
     * Перенацеливает анимации толщины и цвета под текущее состояние.
     *
     * <p>Активность = hover или drag. Анимации идут через существующие
     * {@code animateParameter}/{@code animateColor} с ретаргетом: повторный вызов
     * в том же состоянии — no-op, смена состояния — плавный переход от текущего
     * значения. Layout не трогаем: анимируется только отрисовка.</p>
     */
    private void syncHoverVisuals() {
        if (previewingState()) return;
        WidgetState state = styleState();
        boolean active = thumbActive(state);
        float targetThickness = resolvedThickness(state, active);
        TransitionSpec transition = visualsInitialized ? hoverAnimation : TransitionSpec.INSTANT;
        visualsInitialized = true;
        animateParameterFrom(THICKNESS_ANIMATION_KEY, visualThickness, thicknessWriter, targetThickness, transition);
        ColorView target = styleValue(StyleKeys.THUMB_COLOR, state, active ? thumbHoverColor() : thumbColor());
        animateColor(renderThumbColor, target, transition);
    }

    private static boolean thumbActive(WidgetState state) {
        return state.contains(WidgetState.HOVERED) || state.contains(WidgetState.PRESSED);
    }

    private float resolvedThickness(WidgetState state, boolean active) {
        Float configured = styleValue(StyleKeys.THUMB_THICKNESS, state, null);
        return configured == null || !Float.isFinite(configured)
                ? (active ? DEFAULT_HOVER_THICKNESS : DEFAULT_IDLE_THICKNESS)
                : Math.max(1, configured);
    }

    @Override
    protected void handleRangeKey(KeyPressedEvent key) {
        if (key.keyCode() == KeyCodes.LEFT || key.keyCode() == KeyCodes.UP) {
            nudge(-1.0f);
            key.cancel();
        } else if (key.keyCode() == KeyCodes.RIGHT || key.keyCode() == KeyCodes.DOWN) {
            nudge(1.0f);
            key.cancel();
        }
    }

    @Override
    protected boolean preparePaint(RenderContext context) {
        syncHoverVisuals();
        return true;
    }

    /** Current thumb color, including any in-flight transition. */
    public ColorView renderedThumbColor() {
        if (!previewingState()) return renderThumbColor;
        WidgetState state = styleState();
        boolean active = thumbActive(state);
        return styleValue(StyleKeys.THUMB_COLOR, state, active ? thumbHoverColor() : thumbColor());
    }

    @Override
    protected void paintContent(DrawScope draw) {
        float x = layoutBounds().x();
        float y = layoutBounds().y();
        float width = layoutBounds().width();
        float height = layoutBounds().height();
        if (width <= 0 || height <= 0) return;
        boolean vertical = orientation == Orientation.VERTICAL;
        float cross = vertical ? width : height;
        float length = vertical ? height : width;
        float thickness = Math.min(visualThickness(), cross);
        float track = trackThickness(cross, cross);
        Float styledRadius = styleValue(StyleKeys.THUMB_RADIUS, null);
        float radius = styledRadius == null || !Float.isFinite(styledRadius)
                ? thickness * 0.5f : Math.max(0, styledRadius);
        float thumb = thumbLength(length);
        float offset = (length - thumb) * normalizedValue();
        // Keep the outer edge fixed while the thumb expands inward.
        if (vertical) {
            draw.roundedRectFilled(x + width - track, y, track, height, track * 0.5f, renderedTrackColor());
            draw.roundedRectFilled(x + width - thickness, y + offset, thickness, thumb, radius, renderedThumbColor());
        } else {
            draw.roundedRectFilled(x, y + height - track, width, track, track * 0.5f, renderedTrackColor());
            draw.roundedRectFilled(x + offset, y + height - thickness, thumb, thickness, radius, renderedThumbColor());
        }
    }

    private void updateFromLocal(float localX, float localY) {
        float length = Math.max(1.0f, orientation == Orientation.VERTICAL ? layoutBounds().height() : layoutBounds().width());
        float thumbLength = thumbLength(length);
        float position = orientation == Orientation.VERTICAL ? localY : localX;
        float trackTravel = length - thumbLength;
        if (trackTravel <= 0) return;
        float normalized = clamp((position - thumbLength * 0.5f) / trackTravel, 0.0f, 1.0f);
        setValue(min + normalized * (max - min), true);
    }

    @Override
    protected void updateFromPointer(float rootX, float rootY) {
        updateFromLocal(rootX - layoutBounds().x(), rootY - layoutBounds().y());
    }

    private void nudge(float direction) {
        setValue(value + step * direction, true);
    }

    private float normalizedValue() {
        float range = max - min;
        if (range <= 0.0f) return 0.0f;
        return clamp((value - min) / range, 0.0f, 1.0f);
    }

    private float thumbLength(float trackLength) {
        float contentExtent = Math.max(pageSize, pageSize + Math.max(0.0f, max - min));
        return Math.min(trackLength, Math.max(8.0f, trackLength * (pageSize / contentExtent)));
    }

    private void setValue(float value, boolean emitChange) {
        float normalized = clamp(value, min, max);
        if (this.value == normalized) return;
        float oldValue = this.value;
        this.value = normalized;
        invalidate(InvalidationFlags.VISUAL);
        if (emitChange) {
            emit(new ScrollBarValueChangedEvent(this, oldValue, this.value));
        }
    }

    public static final class StyleProperties {
        public static final String TRACK_COLOR = StyleIds.Key.TRACK_COLOR;
        public static final String TRACK_THICKNESS = StyleIds.Key.TRACK_THICKNESS;
        public static final String THUMB_COLOR = StyleIds.Key.THUMB_COLOR;
        public static final String THUMB_THICKNESS = StyleIds.Key.THUMB_THICKNESS;
        public static final String THUMB_RADIUS = StyleIds.Key.THUMB_RADIUS;

        private StyleProperties() {
        }
    }

    public static final class AnimationProperties {
        public static final String VALUE = StyleAnimationIds.Property.VALUE;
        public static final String TRACK_COLOR = StyleAnimationIds.Property.TRACK_COLOR;
        public static final String THUMB_COLOR = StyleAnimationIds.Property.THUMB_COLOR;
        public static final String OPACITY = StyleAnimationIds.Property.OPACITY;
        public static final String SCALE = StyleAnimationIds.Property.SCALE;
        public static final java.util.List<String> ALL = java.util.List.of(VALUE, TRACK_COLOR, THUMB_COLOR, OPACITY, SCALE);

        private AnimationProperties() {
        }
    }

    public static final class AnimationEvents {
        public static final String ON_VALUE_CHANGED = StyleAnimationIds.Event.ON_VALUE_CHANGED;
        public static final String ON_FOCUS = StyleAnimationIds.Event.ON_FOCUS;
        public static final String ON_BLUR = StyleAnimationIds.Event.ON_BLUR;
        public static final String ON_HOVER = StyleAnimationIds.Event.ON_HOVER;
        public static final String ON_PRESS = StyleAnimationIds.Event.ON_PRESS;
        public static final String ON_RELEASE = StyleAnimationIds.Event.ON_RELEASE;
        public static final java.util.List<String> ALL = StyleAnimationIds.Event.VALUE_CONTROL;

        private AnimationEvents() {
        }
    }
}