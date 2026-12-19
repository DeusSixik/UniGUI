package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.animation.TransitionSpec;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.render.WidgetRole;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.WidgetStyles;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

import java.util.Objects;

@AiDoc(
        summary = "Circular option selector for mutually exclusive choices inside a RadioGroup.",
        purpose = "Allows users to select one option from a set of mutually exclusive values.",
        useWhen = {"Choosing one difficulty, payment method, render quality setting."},
        related = {"RadioGroup", "Checkbox"}
)
@WikiPage(
        title = "<key:radio.button.title>",
        slug = "radio-button",
        category = "<key:core.widgets.interaction.category>",
        summary = "<key:radio.button.summary>",
        order = 90
)
@WikiSection(
        title = "<key:radio.button.section.overview.title>",
        markdown = "<key:radio.button.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:radio.button.example.basic.title>",
        code = "<key:radio.button.example.basic.code>",
        order = 10
)
@WikiLink(label = "RadioGroup", target = "page:radio-group")
@WikiLink(label = "Checkbox", target = "page:checkbox")
@XamlWidget("RadioButton")
public class RadioButton extends ButtonBase<RadioButton> {
    /**
     * Style type id для StylePack selector/binding.
     */
    public static final String STYLE_TYPE = StyleIds.Widget.RADIO_BUTTON;
    public static final float DEFAULT_SELECTION_ANIMATION_SECONDS = 0.12f;
    private static final float OUTER_SIZE = 12.0f;
    private static final float INNER_SIZE = 6.0f;
    private static final float TEXT_GAP = 4.0f;
    private static final Object SELECTION_PROGRESS_ANIMATION_KEY = new Object();
    private final StateColor checkedColor = new StateColor(this, 0.30f, 0.62f, 0.95f, 1.0f);
    private String value;
    private RadioGroup group;
    private boolean checked;
    private Float outerSize;
    private Float innerSize;
    private Float textGap;
    private boolean labelLeft;
    private float selectionProgress;
    private TransitionSpec selectionAnimation = TransitionSpec.of(DEFAULT_SELECTION_ANIMATION_SECONDS);
    public RadioButton() {
        this("", "");
    }

    public RadioButton(String text) {
        this(text, text);
    }

    public RadioButton(String text, String value) {
        super(text);
        this.value = normalize(value);
        textPadding(0, 0);
        applyComponentStyleDefaults(WidgetStyles.CheckedControls.RADIO_BUTTON);
        onClick(event -> checked(true));
    }

    public RadioButton(RichText text) {
        this(text, text == null ? "" : text.plainText());
    }

    public RadioButton(RichText text, String value) {
        super(text);
        this.value = normalize(value);
        textPadding(0, 0);
        applyComponentStyleDefaults(WidgetStyles.CheckedControls.RADIO_BUTTON);
        onClick(event -> checked(true));
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
    }

    private static float positiveOr(float value, float fallback) {
        return Float.isFinite(value) && value > 0.0f ? value : fallback;
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) return 0.0f;
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    /**
     * Возвращает стандартный стиль переключателя, индикатор которого рисуется самим элементом.
     *
     * @return стандартные значения без фоновой поверхности и рамки
     */
    @Override
    protected Style defaultStyle() {
        return WidgetStyles.CheckedControls.RADIO_BUTTON;
    }

    public String value() {
        return value;
    }

    @XamlProperty(value = "value", category = "Behavior", defaultValue = "", description = "Radio option value associated with this button.")
    public RadioButton value(String value) {
        String normalized = normalize(value);
        if (Objects.equals(this.value, normalized)) return this;
        this.value = normalized;
        return this;
    }

    public boolean checked() {
        return checked;
    }

    public RadioButton checked(boolean checked) {
        setChecked(checked, true);
        return this;
    }

    @XamlProperty(value = "checked", category = "Behavior", defaultValue = "false", description = "Initial checked state without emitting change events during XML load.")
    public RadioButton silentChecked(boolean checked) {
        setChecked(checked, false);
        return this;
    }

    public float outerSize() {
        return outerSize == null ? OUTER_SIZE : outerSize;
    }

    @XamlProperty(value = "outerSize", category = "Layout", defaultValue = "12", description = "Outer radio circle size in UI pixels.")
    public RadioButton outerSize(float outerSize) {
        float normalized = positiveOr(outerSize, OUTER_SIZE);
        if (this.outerSize != null && this.outerSize == normalized) return this;
        this.outerSize = normalized;
        if (innerSize != null && innerSize > normalized) innerSize = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public float innerSize() {
        return Math.min(outerSize(), innerSize == null ? INNER_SIZE : innerSize);
    }

    @XamlProperty(value = "innerSize", category = "Layout", defaultValue = "6", description = "Inner selected dot size in UI pixels.")
    public RadioButton innerSize(float innerSize) {
        float normalized = Math.min(positiveOr(innerSize, INNER_SIZE), outerSize());
        if (this.innerSize != null && this.innerSize == normalized) return this;
        this.innerSize = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public float textGap() {
        return textGap == null ? TEXT_GAP : textGap;
    }

    @XamlProperty(value = "textGap", category = "Layout", defaultValue = "4", description = "Gap between radio mark and label text.")
    public RadioButton textGap(float textGap) {
        float normalized = Float.isFinite(textGap) ? Math.max(0.0f, textGap) : TEXT_GAP;
        if (this.textGap != null && this.textGap == normalized) return this;
        this.textGap = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public boolean labelLeft() {
        return labelLeft;
    }

    @XamlProperty(value = "labelLeft", category = "Layout", defaultValue = "false", description = "Whether label text is rendered before the radio mark.")
    public RadioButton labelLeft(boolean labelLeft) {
        if (this.labelLeft == labelLeft) return this;
        this.labelLeft = labelLeft;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public float selectionProgress() {
        return selectionProgress;
    }

    public TransitionSpec selectionAnimation() {
        return selectionAnimation;
    }

    public RadioButton selectionAnimation(float durationSeconds) {
        return selectionAnimation(TransitionSpec.of(durationSeconds));
    }

    public RadioButton selectionAnimation(TransitionSpec selectionAnimation) {
        this.selectionAnimation = selectionAnimation == null ? TransitionSpec.DEFAULT : selectionAnimation;
        return this;
    }

    public RadioGroup group() {
        return group;
    }

    @WikiMethod(order = 10, title = "<key:radio.button.method.group.title>", summary = "<key:radio.button.method.group.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    public RadioButton group(RadioGroup group) {
        if (this.group == group) return this;
        if (this.group != null) {
            this.group.remove(this);
        }
        if (group != null) {
            group.add(this);
        }
        return this;
    }

    public MutableColor checkedColor() {
        return checkedColor.value;
    }

    public EventSubscription onCheckedChanged(EventListener<? super CheckedChangedEvent> listener) {
        return on(CheckedChangedEvent.TYPE, listener);
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(0.0f, 0.0f);
            return;
        }
        float styledOuterSize = radioOuterSize();
        float styledTextGap = radioTextGap();
        RichText label = renderedRichText();
        boolean hasText = !label.isEmpty();
        float textWidth = hasText ? styledTextGap + TextEngine.measureLineWidth(label) : 0.0f;
        float textHeight = hasText ? TextEngine.measureTextHeight(label) : 0.0f;
        measurePaddedContent(context, styledOuterSize + textWidth, Math.max(styledOuterSize, textHeight));
    }

    @Override
    protected void applyTheme() {
        super.applyTheme();
        checkedColor.resolve(styleValue(StyleKeys.ACCENT_COLOR, styleState().and(WidgetState.CHECKED), null));
    }

    @Override
    protected WidgetState styleState() {
        WidgetState state = super.styleState();
        if (checked) state = state.and(WidgetState.CHECKED);
        return state;
    }

    @Override
    protected void paintContent(DrawScope draw) {
        EdgeInsets padding = layoutStyle().padding();
        float x = layoutBounds().x() + padding.left() + textPaddingX();
        float y = layoutBounds().y() + padding.top() + textPaddingY();
        float width = Math.max(0, layoutBounds().width() - padding.horizontal() - 2 * textPaddingX());
        float height = Math.max(0, layoutBounds().height() - padding.vertical() - 2 * textPaddingY());
        float outerSize = radioOuterSize();
        float innerSize = radioInnerSize();
        float textGap = radioTextGap();
        RichText label = preparedLabel();
        boolean hasText = !label.isEmpty();

        float labelGap = hasText ? Math.max(0.0f, textGap) : 0.0f;
        float textWidth = hasText ? TextEngine.measureLineWidth(draw.context(), label) : 0.0f;
        float textHeight = hasText ? TextEngine.measureTextHeight(draw.context(), label) : 0.0f;
        float labelWidth = hasText
                ? Math.min(Math.max(0.0f, textWidth), Math.max(0.0f, width - outerSize - labelGap))
                : 0.0f;
        float indicatorX = labelLeft ? x + labelWidth + labelGap : x;
        float indicatorY = y + Math.max(0.0f, height - outerSize) * 0.5f;

        renderRadioIndicator(draw, indicatorX, indicatorY, outerSize, innerSize, selectionProgress,
                checked ? checkedColor.value : borderColor(), checkedColor.value);

        if (hasText) {
            float contentX = labelLeft ? x : x + outerSize + labelGap;
            float contentWidth = labelLeft ? labelWidth : Math.max(0.0f, width - outerSize - labelGap);
            float drawHeight = Math.min(Math.max(0.0f, height), Math.max(0.0f, textHeight));
            float drawY = y + Math.max(0.0f, height - drawHeight) * 0.5f;
            if (contentWidth > 0.0f && drawHeight > 0.0f) {
                renderLabel(draw, label, contentX, y, contentWidth, height,
                        contentX, drawY, contentWidth, drawHeight);
            }
        }
    }

    @Override
    protected WidgetRole renderRole() {
        return WidgetRole.RADIO_BUTTON;
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (StyleKeys.RADIO_OUTER_SIZE.equals(key)) return key.type().cast(outerSize);
        if (StyleKeys.RADIO_INNER_SIZE.equals(key)) return key.type().cast(innerSize);
        if (StyleKeys.RADIO_TEXT_GAP.equals(key)) return key.type().cast(textGap);
        return super.instanceStyleValue(key, state);
    }

    private float radioOuterSize() {
        return Math.max(1.0f, styleValue(StyleKeys.RADIO_OUTER_SIZE, OUTER_SIZE));
    }

    private float radioInnerSize() {
        return Math.min(radioOuterSize(), Math.max(0.0f, styleValue(StyleKeys.RADIO_INNER_SIZE, INNER_SIZE)));
    }

    private float radioTextGap() {
        return Math.max(0.0f, styleValue(StyleKeys.RADIO_TEXT_GAP, TEXT_GAP));
    }

    void setGroupInternal(RadioGroup group) {
        this.group = group;
    }

    void setCheckedFromGroup(boolean checked, boolean emitChange) {
        updateChecked(checked, emitChange);
    }

    private void setChecked(boolean checked, boolean emitChange) {
        if (group != null) {
            if (checked) {
                group.select(this, emitChange);
            } else if (group.selectedButton() == this) {
                group.clearSelection(emitChange);
            } else {
                updateChecked(false, emitChange);
            }
            return;
        }
        updateChecked(checked, emitChange);
    }

    private void updateChecked(boolean checked, boolean emitChange) {
        if (this.checked == checked) return;
        boolean oldValue = this.checked;
        this.checked = checked;
        animateSelectionProgress(checked);
        invalidateStyleState();
        if (emitChange) {
            emit(new CheckedChangedEvent(this, oldValue, checked));
        }
    }

    private void animateSelectionProgress(boolean checked) {
        animateParameter(
                SELECTION_PROGRESS_ANIMATION_KEY,
                this::selectionProgress,
                this::setSelectionProgress,
                checked ? 1.0f : 0.0f,
                selectionAnimation);
    }

    private void setSelectionProgress(float progress) {
        float normalized = clamp01(progress);
        if (this.selectionProgress == normalized) return;
        this.selectionProgress = normalized;
        invalidate(InvalidationFlags.VISUAL);
    }

    /**
     * Рисует круглый indicator radio button.
     *
     * @param draw           draw scope
     * @param x              X индикатора
     * @param y              Y индикатора
     * @param size           размер индикатора
     * @param innerSize      размер внутренней точки
     * @param progress       прогресс выбора от 0 до 1
     * @param borderColor    цвет кольца
     * @param indicatorColor цвет точки
     */
    private static void renderRadioIndicator(DrawScope draw, float x, float y, float size, float innerSize,
                                               float progress, ColorView borderColor, ColorView indicatorColor) {
        if (draw == null || size <= 0.0f) return;
        draw.circleStroke(x, y, size, size, borderColor, 1.0f);
        float normalizedProgress = Math.max(0.0f, Math.min(1.0f, progress));
        if (normalizedProgress <= 0.0f || innerSize <= 0.0f) return;
        float inner = innerSize * normalizedProgress;
        float offset = Math.max(0.0f, (size - inner) * 0.5f);
        draw.circleFilled(x + offset, y + offset, inner, inner, indicatorColor);
    }

    /**
     * Event id, которые имеет смысл показывать для checked-контролов.
     */
    public static final class AnimationEvents {
        public static final String ON_CLICK = StyleAnimationIds.Event.ON_CLICK;
        public static final String ON_CHECKED_CHANGED = StyleAnimationIds.Event.ON_CHECKED_CHANGED;
        public static final String ON_STATE_CHANGED = StyleAnimationIds.Event.ON_STATE_CHANGED;
        public static final String ON_FOCUS = StyleAnimationIds.Event.ON_FOCUS;
        public static final String ON_BLUR = StyleAnimationIds.Event.ON_BLUR;
        public static final String ON_HOVER = StyleAnimationIds.Event.ON_HOVER;
        public static final String ON_PRESS = StyleAnimationIds.Event.ON_PRESS;
        public static final String ON_RELEASE = StyleAnimationIds.Event.ON_RELEASE;
        public static final java.util.List<String> ALL = StyleAnimationIds.Event.CHECKED_CONTROL;

        private AnimationEvents() {
        }
    }
}
