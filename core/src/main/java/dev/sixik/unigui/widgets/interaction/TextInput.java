package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.*;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.style.StyleAnimationIds;
import dev.sixik.unigui.api.style.StyleIds;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.utils.reactive.BindingData;
import dev.sixik.unigui.api.utils.reactive.BindingKeys;
import dev.sixik.unigui.api.utils.reactive.SignalSubscription;
import dev.sixik.unigui.api.utils.reactive.StringSignal;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.render.WidgetRole;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.ControlMetrics;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

import java.util.Objects;

/**
 * Generic public single-line text editor widget.
 *
 * <p>TextInput adds single-line layout and clipboard handling to {@link EditableText}. Use it directly for raw/unframed editor
 * fields or as a base class for specialized inputs.</p>
 *
 * <p>The high-level text APIs, clipboard paste and text-input events sanitize
 * control characters, so this widget remains single-line. {@link #editorModel()}
 * exposes the low-level editor model for advanced integrations; callers that
 * mutate it directly must preserve that single-line invariant themselves.</p>
 */
@AiDoc(
        summary = "Base single-line text input widget with selection, cursor, and clipboard support.",
        purpose = "Foundation for all single-line editable text components in UniGUI.",
        useWhen = {"Building custom single-line text inputs or extending with specialized parsing."},
        related = {"TextField", "NumberField", "PasswordField", "SearchField", "TextArea"}
)
@WikiPage(
        title = "<key:text.input.title>",
        slug = "text-input",
        category = "<key:core.widgets.interaction.category>",
        summary = "<key:text.input.summary>",
        order = 110
)
@WikiSection(
        title = "<key:text.input.section.overview.title>",
        markdown = "<key:text.input.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:text.input.example.basic.title>",
        code = "<key:text.input.example.basic.code>",
        order = 10
)
@WikiLink(label = "TextField", target = "page:text-field")
@WikiLink(label = "TextArea", target = "page:text-area")
@XamlWidget("TextInput")
public class TextInput extends EditableText<TextInput> {
    public static final String STYLE_TYPE = StyleIds.Widget.TEXT_INPUT;
    /**
     * Дефолтный горизонтальный отступ текста от краёв (синхронно с Button.textPaddingX).
     */
    protected static final float DEFAULT_TEXT_PADDING_X = ControlMetrics.CONTROL_PADDING_X;
    /**
     * Дефолтная высота однострочного поля, общая с кнопкой.
     */
    protected static final float DEFAULT_FIELD_HEIGHT = ControlMetrics.CONTROL_HEIGHT;
    /**
     * Ширина каретки в пикселях UI-пространства.
     */
    protected static final float CARET_WIDTH = 2.0f;
    /**
     * Вынос фокус-кольца за границы поля.
     */
    protected static final float FOCUS_RING_OUTSET = 2.0f;
    /**
     * Толщина фокус-кольца.
     */
    protected static final float FOCUS_RING_WIDTH = 2.0f;
    private final StateColor focusBorderColor = new StateColor(this, 0.29f, 0.62f, 1.0f, 1.0f);
    private final StateColor hoverBorderColor = new StateColor(this, 0.30f, 0.33f, 0.38f, 1.0f);
    private final StateColor focusRingColor = new StateColor(this, 0.29f, 0.62f, 1.0f, 0.30f);
    private String placeholder = "";
    private int pointerSelectionAnchor;
    private float horizontalScrollPixels;
    private String measuredDisplayText;
    private String cachedLineSource;
    private RichText cachedLine;
    private Object measuredMetricsSource;
    private float[] measuredPrefixWidths = new float[]{0.0f};
    private float textPaddingLeft = Float.NaN;
    private float textPaddingRight = Float.NaN;
    @WikiMethod(order = 10, title = "<key:text.input.method.ctor.title>", summary = "<key:text.input.method.ctor.summary>")
    public TextInput() {
    }
    public TextInput(String text) {
        this();
        editor.silentText(normalize(text));
        editor.cursorIndex(editor.text().length());
    }

    private static String normalize(String text) {
        return TextEditorModel.sanitizePrintable(text);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    @XamlProperty(value = "text", category = "Content", defaultValue = "", description = "Editable text value.")
    public TextInput text(String text) {
        editor.text(normalize(text));
        return this;
    }

    public String placeholder() {
        return placeholder;
    }

    @XamlProperty(value = "placeholder", category = "Content", defaultValue = "", description = "Placeholder text shown while the value is empty.")
    public TextInput placeholder(String placeholder) {
        String normalized = normalize(placeholder);
        if (Objects.equals(this.placeholder, normalized)) return this;
        this.placeholder = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @XamlProperty(value = "cursorIndex", category = "Behavior", defaultValue = "0", description = "Initial cursor position in the editable text.")
    public TextInput cursorIndex(int cursorIndex) {
        if (editor.cursorIndex(cursorIndex)) {
            resetCaret();
            invalidate(InvalidationFlags.VISUAL);
        }
        return this;
    }

    public TextInput select(int start, int end) {
        if (editor.select(start, end)) {
            resetCaret();
            invalidate(InvalidationFlags.VISUAL);
        }
        return this;
    }

    public TextInput selectAll() {
        return select(0, text().length());
    }

    public TextInput clearSelection() {
        if (editor.clearSelection()) {
            invalidate(InvalidationFlags.VISUAL);
        }
        return this;
    }

    public int maxLength() {
        return editor.maxLength();
    }

    @XamlProperty(value = "maxLength", category = "Behavior", defaultValue = "0", description = "Maximum editable character count; 0 means unlimited.")
    public TextInput maxLength(int maxLength) {
        if (editor.maxLength(maxLength)) {
            invalidate(InvalidationFlags.VISUAL);
        }
        return this;
    }

    /**
     * Возвращает live-цвет рамки сфокусированного поля.
     *
     * @return изменяемый цвет фокус-рамки
     */
    public MutableColor focusBorderColor() {
        return focusBorderColor.value;
    }

    /**
     * Возвращает live-цвет рамки поля под курсором (без фокуса).
     *
     * @return изменяемый цвет hover-рамки
     */
    public MutableColor hoverBorderColor() {
        return hoverBorderColor.value;
    }

    /**
     * Возвращает live-цвет внешнего фокус-кольца.
     *
     * @return изменяемый цвет кольца вокруг сфокусированного поля
     */
    public MutableColor focusRingColor() {
        return focusRingColor.value;
    }

    /** Returns the declared left inset in UI pixels, or null when it follows layout padding. */
    public Float declaredTextPaddingLeft() {
        return Float.isNaN(textPaddingLeft) ? null : textPaddingLeft;
    }

    /** Returns the declared right inset in UI pixels, or null when it follows layout padding. */
    public Float declaredTextPaddingRight() {
        return Float.isNaN(textPaddingRight) ? null : textPaddingRight;
    }

    /** Returns the effective left inset in UI pixels. An unset side follows the larger of padding and the control default. */
    public float textPaddingLeft() {
        return Float.isNaN(textPaddingLeft) ? Math.max(DEFAULT_TEXT_PADDING_X, layoutStyle().padding().left()) : textPaddingLeft;
    }

    /**
     * Задаёт отступ текста от левого края.
     *
     * @param textPaddingLeft отступ в пикселях, отрицательные значения дают ноль, NaN сбрасывает левый отступ
     * @return этот виджет для chained-настройки
     */
    @XamlProperty(value = "textPaddingLeft", category = "Layout", defaultValue = "8", description = "Inset between the left edge and editable text.")
    public TextInput textPaddingLeft(float textPaddingLeft) {
        float normalized = Float.isFinite(textPaddingLeft) ? Math.max(0.0f, textPaddingLeft) : Float.NaN;
        if (Float.compare(this.textPaddingLeft, normalized) == 0) return this;
        this.textPaddingLeft = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Возвращает отступ текста от правого края.
     *
     * @return правый текстовый отступ в UI-пикселях
     */
    public float textPaddingRight() {
        return Float.isNaN(textPaddingRight) ? Math.max(DEFAULT_TEXT_PADDING_X, layoutStyle().padding().right()) : textPaddingRight;
    }

    /**
     * Задаёт отступ текста от правого края.
     *
     * @param textPaddingRight отступ в пикселях, отрицательные значения дают ноль, NaN сбрасывает правый отступ
     * @return этот виджет для chained-настройки
     */
    @XamlProperty(value = "textPaddingRight", category = "Layout", defaultValue = "8", description = "Inset between editable text and the right edge.")
    public TextInput textPaddingRight(float textPaddingRight) {
        float normalized = Float.isFinite(textPaddingRight) ? Math.max(0.0f, textPaddingRight) : Float.NaN;
        if (Float.compare(this.textPaddingRight, normalized) == 0) return this;
        this.textPaddingRight = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Задаёт симметричный горизонтальный отступ текста от краёв.
     *
     * <p>Шорткат для ISF-подобных кейсов: сжимает «воздух» слева и справа
     * одним вызовом, например {@code search.textPaddingX(6.0f)}.</p>
     *
     * @param textPaddingX новый отступ с обеих сторон
     * @return этот виджет для chained-настройки
     */
    @XamlProperty(value = "textPaddingX", category = "Layout", defaultValue = "8", description = "Symmetric inset between both edges and editable text.")
    public TextInput textPaddingX(float textPaddingX) {
        float normalized = Float.isFinite(textPaddingX) ? Math.max(0.0f, textPaddingX) : Float.NaN;
        if (Float.compare(this.textPaddingLeft, normalized) == 0 && Float.compare(this.textPaddingRight, normalized) == 0)
            return this;
        this.textPaddingLeft = normalized;
        this.textPaddingRight = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    protected <T> SignalSubscription createBinding(BindingData<T> key, T source) {
        if (key == BindingKeys.TEXT_INPUT_TEXT) {
            StringSignal text = BindingKeys.TEXT_INPUT_TEXT.cast(source);
            SignalSubscription signalSubscription = text.subscribe(this::text);
            EventSubscription widgetSubscription = onTextChanged(event -> text.set(event.newText()));
            return () -> {
                widgetSubscription.close();
                signalSubscription.close();
            };
        }
        return super.createBinding(key, source);
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(0.0f, 0.0f);
            return;
        }
        refreshTextMetrics();
        RichText line = displayLine(displayText());
        float width = TextEngine.measureLineWidth(line)
                + leftTextPadding()
                + rightTextPadding();
        float height = Math.max(DEFAULT_FIELD_HEIGHT, TextEngine.measureTextHeight(line) + 6.0f);
        setDesiredSize(resolveDesiredSize(context, width, height));
    }

    @Override
    protected void applyTheme() {
        super.applyTheme();
        WidgetState state = styleState();
        hoverBorderColor.resolve(styleValue(StyleKeys.BORDER_COLOR, state.and(WidgetState.HOVERED), null));
        WidgetState focus = state.and(WidgetState.FOCUSED);
        ColorView focusedAccent = styleValue(StyleKeys.ACCENT_COLOR, focus, null);
        focusBorderColor.resolve(styleValue(StyleKeys.BORDER_COLOR, focus, focusedAccent));
        ColorView ring = styleValue(StyleKeys.FOCUS_RING_COLOR, state, null);
        if (ring == null && themeEnabled()) focusRingColor.resolve(focusBorderColor.value, 0.30f);
        else focusRingColor.resolve(ring);
    }

    @Override
    public void handle(Event event) {
        if (!dispatchInput(event)) return;

        if (event instanceof FocusGainedEvent) {
            setFocused(true);
            return;
        }
        if (event instanceof FocusLostEvent) {
            clearSelection();
            setFocused(false);
            return;
        }

        if (event instanceof PointerPressedEvent pointer && pointer.button() == PointerButton.PRIMARY) {
            if (!beginPointer(pointer)) return;
            int cursor = indexAtLocalX(pointer.localX());
            moveCursor(cursor, false);
            pointerSelectionAnchor = cursor;
            event.cancel();
            return;
        }

        if (event instanceof PointerMovedEvent pointer && pointerActive()) {
            moveCursor(indexAtLocalX(pointer.localX()), true, pointerSelectionAnchor);
            event.cancel();
            return;
        }

        if (event instanceof PointerReleasedEvent pointer && pointer.button() == PointerButton.PRIMARY && pointerActive()) {
            endPointer();
            event.cancel();
            return;
        }

        if (!focused) return;

        if (event instanceof TextInputEvent input && input.phase() == EventPhase.TARGET) {
            insert(input.codePoint());
            event.cancel();
        } else if (event instanceof KeyPressedEvent key && key.phase() == EventPhase.TARGET) {
            if (handleKey(key.keyCode(), key.modifiers())) {
                event.cancel();
            }
        }
    }

    @Override
    protected void paintContent(DrawScope draw) {
        RenderContext context = draw.context();
        String visibleText = displayText();
        updateMeasuredPrefixWidths(context, visibleText);
        ensureCursorVisible();
        float viewportX = textViewportX();
        float viewportY = textViewportY();
        float viewportWidth = textViewportWidth();
        float viewportHeight = textViewportHeight();
        float textHeight = textLineHeight(context, visibleText);
        float textY = textContentY(textHeight);
        renderTextContent(draw, viewportX, viewportY, viewportWidth, viewportHeight, textY, textHeight);
    }

    @Override
    protected void paintForeground(DrawScope draw, boolean custom) {
        // Внешнее фокус-кольцо: тихий акцентный ореол поверх рамки.
        if (focused && focusRingColor.value.a() > 0) {
            draw.roundedRectStroke(
                    layoutBounds().x() - FOCUS_RING_OUTSET,
                    layoutBounds().y() - FOCUS_RING_OUTSET,
                    layoutBounds().width() + FOCUS_RING_OUTSET * 2.0f,
                    layoutBounds().height() + FOCUS_RING_OUTSET * 2.0f,
                    radius() + FOCUS_RING_OUTSET,
                    focusRingColor.value, FOCUS_RING_WIDTH);
        }
    }

    /**
     * Возвращает цвет рамки под текущее состояние.
     *
     * <p>Приоритет: фокус → акцентная рамка, hover без фокуса → приподнятая,
     * иначе базовая. Состояния видны всегда — в отличие от legacy, где фокус
     * никак не подсвечивался, хотя тема уже описывала {@code FOCUSED}-акцент.</p>
     *
     * @return цвет рамки для отрисовки
     */
    @Override
    protected ColorView effectiveBorderColor() {
        if (focused) return focusBorderColor.value;
        if (styleState().contains(WidgetState.HOVERED)) return hoverBorderColor.value;
        return borderColor();
    }

    protected void renderTextContent(DrawScope draw,
                                     float viewportX,
                                     float viewportY,
                                     float viewportWidth,
                                     float viewportHeight,
                                     float textY,
                                     float textHeight) {
        String visibleText = displayText();
        RichText line = displayLine(visibleText);
        boolean showingPlaceholder = isShowingPlaceholder();
        boolean drawSelection = focused && hasSelection() && !showingPlaceholder;
        boolean drawText = line != null && !line.isEmpty();
        boolean drawCaret = focused;
        if (!drawSelection && !drawText && !drawCaret) {
            return;
        }
        if (viewportWidth <= 0 || viewportHeight <= 0) return;
        draw.pushTextClip(viewportX, viewportY, viewportWidth, viewportHeight);
        try {
            if (drawSelection) {
                float selectionX = viewportX + prefixWidth(selectionStart()) - horizontalScrollPixels;
                float selectionWidth = Math.max(1.0f,
                        prefixWidth(selectionEnd()) - prefixWidth(selectionStart()));
                draw.rectFilled(selectionX,
                        viewportY,
                        selectionWidth,
                        viewportHeight,
                        selectionColor());
            }
            if (drawText) {
                TextEngine.drawInline(draw,
                        line,
                        viewportX - horizontalScrollPixels,
                        textY,
                        Math.max(viewportWidth, measuredTextWidth()),
                        textHeight,
                        textStyle.fill(showingPlaceholder ? placeholderColor() : textColor()));
            }
            if (drawCaret && caretVisible()) {
                float caretX = viewportX + prefixWidth(cursorIndex()) - horizontalScrollPixels;
                draw.rectFilled(caretX,
                        textY,
                        CARET_WIDTH,
                        textHeight,
                        caretColor());
            }
        } finally {
            draw.popClip();
        }
    }

    @Override
    protected WidgetRole renderRole() {
        return WidgetRole.TEXT_INPUT;
    }

    protected String displayText() {
        return text().isEmpty() ? placeholder : text();
    }

    protected boolean isShowingPlaceholder() {
        return text().isEmpty() && !placeholder.isEmpty();
    }

    protected float leftTextPadding() {
        return textPaddingLeft();
    }

    protected float rightTextPadding() {
        return textPaddingRight();
    }

    protected float textViewportX() {
        return layoutBounds().x() + leftTextPadding();
    }

    protected float textViewportWidth() {
        return Math.max(0.0f, layoutBounds().width() - leftTextPadding() - rightTextPadding());
    }

    protected float textViewportY() {
        return layoutBounds().y() + textVerticalInset();
    }

    protected float textViewportHeight() {
        float inset = textVerticalInset();
        return Math.max(1.0f, layoutBounds().height() - inset * 2.0f);
    }

    /**
     * Возвращает высоту строки по метрикам шрифта текущего render backend.
     */
    protected float textLineHeight(RenderContext context, String visibleText) {
        RichText line = displayLine(visibleText);
        float measured = TextEngine.measureTextHeight(context, line);
        return measured > 0.0f ? Math.max(TextEngine.LINE_HEIGHT, measured) : TextEngine.LINE_HEIGHT;
    }

    protected float textContentY(float contentHeight) {
        return textViewportY() + (textViewportHeight() - Math.max(0.0f, contentHeight)) * 0.5f;
    }

    protected float textVerticalInset() {
        return Math.min(3.0f, Math.max(0.0f, layoutBounds().height() * 0.5f));
    }

    @Override
    protected void textMetricsChanged() {
        measuredDisplayText = null;
        cachedLineSource = null;
        cachedLine = null;
    }

    private RichText displayLine(String visible) {
        if (!visible.equals(cachedLineSource)) {
            cachedLineSource = visible;
            cachedLine = richText(visible);
        }
        return cachedLine;
    }

    private void updateMeasuredPrefixWidths(RenderContext context, String displayText) {
        String measured = displayText == null ? "" : displayText;
        Object metricsSource = context == null ? null : context.backend();
        if (measured.equals(measuredDisplayText)
                && measuredMetricsSource == metricsSource
                && measuredPrefixWidths.length == measured.length() + 1) {
            return;
        }
        measuredDisplayText = measured;
        measuredMetricsSource = metricsSource;
        measuredPrefixWidths = new float[measured.length() + 1];
        if (measured.isEmpty()) return;
        var backend = context == null ? null : context.backend();
        var line = displayLine(measured);
        // Коды Minecraft могут занимать два символа без ширины. Преобразование регистра
        // иногда меняет длину строки (ß → SS), тогда индексы исходника и глифов различаются.
        if ((backend == null || backend.usesGlyphAdvances()) && measured.indexOf('§') < 0
                && line.textRuns().size() == 1 && measured.equals(line.plainText())) {
            TextEngine.measurePrefixes(line.textRuns().get(0), backend == null ? null : backend.defaultTextFace(),
                    measuredPrefixWidths);
            return;
        }
        for (int i = 0; i < measured.length(); ) {
            int next = measured.offsetByCodePoints(i, 1);
            RichText prefix = next == measured.length() ? displayLine(measured) : richText(measured.substring(0, next));
            float width = TextEngine.measureLineWidth(context, prefix);
            for (int j = i + 1; j <= next; j++) measuredPrefixWidths[j] = width;
            i = next;
        }
    }

    private void ensureCursorVisible() {
        if (isShowingPlaceholder() || text().isEmpty()) {
            horizontalScrollPixels = 0.0f;
            return;
        }

        float viewportWidth = textViewportWidth();
        float textWidth = measuredTextWidth();
        if (viewportWidth <= 0.0f || textWidth <= viewportWidth) {
            horizontalScrollPixels = 0.0f;
            return;
        }

        float caret = prefixWidth(cursorIndex());
        if (caret - horizontalScrollPixels > viewportWidth) {
            horizontalScrollPixels = caret - viewportWidth + 1.0f;
        } else if (caret - horizontalScrollPixels < 0.0f) {
            horizontalScrollPixels = caret;
        }
        horizontalScrollPixels = clamp(horizontalScrollPixels, 0.0f, Math.max(0.0f, textWidth - viewportWidth));
    }

    protected float measuredTextWidth() {
        return measuredPrefixWidths.length == 0 ? 0.0f : measuredPrefixWidths[measuredPrefixWidths.length - 1];
    }

    protected float prefixWidth(int index) {
        int clamped = Math.max(0, Math.min(index, measuredPrefixWidths.length - 1));
        return measuredPrefixWidths[clamped];
    }

    protected float horizontalScrollPixels() {
        return horizontalScrollPixels;
    }

    private int indexAtLocalX(float localX) {
        if (text().isEmpty()) return 0;
        String displayText = displayText();
        float x = Math.max(0.0f, localX - leftTextPadding() + horizontalScrollPixels);
        if (!displayText.equals(measuredDisplayText)) updateMeasuredPrefixWidths(null, displayText);
        for (int i = 0; i < displayText.length(); ) {
            int next = displayText.offsetByCodePoints(i, 1);
            float midpoint = (measuredPrefixWidths[i] + measuredPrefixWidths[next]) * 0.5f;
            if (x < midpoint) return sourceIndex(i);
            i = next;
        }
        return text().length();
    }

    protected int sourceIndex(int displayIndex) {
        return displayIndex;
    }

    private void moveCursor(int cursorIndex, boolean extendSelection) {
        if (editor.moveCursor(cursorIndex, extendSelection)) {
            resetCaret();
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    private void moveCursor(int cursorIndex, boolean extendSelection, int selectionAnchor) {
        boolean changed = extendSelection
                ? editor.select(selectionAnchor, cursorIndex)
                : editor.moveCursor(cursorIndex, false);
        if (changed) {
            resetCaret();
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    private int previousCursorIndex() {
        if (cursorIndex() <= 0 || text().isEmpty()) return 0;
        return text().offsetByCodePoints(cursorIndex(), -1);
    }

    private int nextCursorIndex() {
        if (cursorIndex() >= text().length() || text().isEmpty()) return text().length();
        return text().offsetByCodePoints(cursorIndex(), 1);
    }

    /** Handles target key presses after focus and cancellation checks. Return true to consume the key. */
    protected boolean handleKey(int keyCode, int modifiers) {
        if (KeyModifiers.has(modifiers, KeyModifiers.CONTROL)) {
            return handleControlKey(keyCode, modifiers);
        }

        boolean extendSelection = KeyModifiers.has(modifiers, KeyModifiers.SHIFT);
        return switch (keyCode) {
            case KeyCodes.BACKSPACE -> {
                backspace();
                yield true;
            }
            case KeyCodes.DELETE -> {
                delete();
                yield true;
            }
            case KeyCodes.LEFT -> {
                moveCursor(previousCursorIndex(), extendSelection);
                yield true;
            }
            case KeyCodes.RIGHT -> {
                moveCursor(nextCursorIndex(), extendSelection);
                yield true;
            }
            case KeyCodes.HOME -> {
                moveCursor(0, extendSelection);
                yield true;
            }
            case KeyCodes.END -> {
                moveCursor(text().length(), extendSelection);
                yield true;
            }
            case KeyCodes.ESCAPE, KeyCodes.ENTER, KeyCodes.KEYPAD_ENTER -> {
                UIContext context = uiContext();
                if (context != null) {
                    context.focusManager().clearFocus();
                } else {
                    setFocused(false);
                }
                yield true;
            }
            case KeyCodes.TAB -> false;
            default -> !KeyCodes.isFunctionKey(keyCode);
        };
    }

    private boolean handleControlKey(int keyCode, int modifiers) {
        boolean extendSelection = KeyModifiers.has(modifiers, KeyModifiers.SHIFT);
        return switch (keyCode) {
            case KeyCodes.BACKSPACE -> {
                backspaceWord();
                yield true;
            }
            case KeyCodes.DELETE -> {
                deleteWord();
                yield true;
            }
            case KeyCodes.LEFT -> {
                moveCursor(editor.previousWordBoundary(cursorIndex()), extendSelection);
                yield true;
            }
            case KeyCodes.RIGHT -> {
                moveCursor(editor.nextWordBoundary(cursorIndex()), extendSelection);
                yield true;
            }
            case KeyCodes.HOME -> {
                moveCursor(0, extendSelection);
                yield true;
            }
            case KeyCodes.END -> {
                moveCursor(text().length(), extendSelection);
                yield true;
            }
            case KeyCodes.A -> {
                selectAll();
                yield true;
            }
            case KeyCodes.C -> {
                copySelection();
                yield true;
            }
            case KeyCodes.X -> {
                cutSelection();
                yield true;
            }
            case KeyCodes.V -> {
                pasteClipboard();
                yield true;
            }
            default -> !KeyCodes.isFunctionKey(keyCode);
        };
    }

    private void insert(int codePoint) {
        if (editor.insertCodePoint(codePoint)) {
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    private void backspace() {
        if (editor.backspace()) {
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    private void backspaceWord() {
        if (editor.backspaceWord()) {
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    private void delete() {
        if (editor.delete()) {
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    private void deleteWord() {
        if (editor.deleteWord()) {
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    protected void copySelection() {
        UIContext context = uiContext();
        if (context != null && hasSelection()) {
            context.clipboard().setText(selectedText());
        }
    }

    protected void cutSelection() {
        copySelection();
        if (editor.deleteSelectionIfNeeded()) {
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    private void pasteClipboard() {
        UIContext context = uiContext();
        if (context == null) return;
        String clipboard = context.clipboard().getText();
        if (clipboard == null || clipboard.isEmpty()) return;
        String sanitized = sanitizeTextInput(clipboard);
        if (editor.insertText(sanitized)) {
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    protected String sanitizeTextInput(String text) {
        return TextEditorModel.sanitizePrintable(text);
    }

    public static final class StyleProperties {
        public static final String BACKGROUND_COLOR = StyleIds.Key.BACKGROUND_COLOR;
        public static final String BORDER_COLOR = StyleIds.Key.BORDER_COLOR;
        public static final String BORDER_WIDTH = StyleIds.Key.BORDER_WIDTH;
        public static final String RADIUS = StyleIds.Key.RADIUS;
        public static final String TEXT_COLOR = StyleIds.Key.TEXT_COLOR;
        public static final String PLACEHOLDER_COLOR = StyleIds.Key.PLACEHOLDER_COLOR;
        public static final String CARET_COLOR = StyleIds.Key.CARET_COLOR;
        public static final String FOCUS_RING_COLOR = StyleIds.Key.FOCUS_RING_COLOR;
        public static final String ACCENT_COLOR = StyleIds.Key.ACCENT_COLOR;

        private StyleProperties() {
        }
    }

    public static final class AnimationProperties {
        public static final String TEXT_COLOR = StyleAnimationIds.Property.TEXT_COLOR;
        public static final String PLACEHOLDER_COLOR = StyleAnimationIds.Property.PLACEHOLDER_COLOR;
        public static final String CARET_COLOR = StyleAnimationIds.Property.CARET_COLOR;
        public static final String BACKGROUND_COLOR = StyleAnimationIds.Property.BACKGROUND_COLOR;
        public static final String BORDER_COLOR = StyleAnimationIds.Property.BORDER_COLOR;
        public static final String BORDER_WIDTH = StyleAnimationIds.Property.BORDER_WIDTH;
        public static final String RADIUS = StyleAnimationIds.Property.RADIUS;
        public static final String OPACITY = StyleAnimationIds.Property.OPACITY;
        public static final String SCALE = StyleAnimationIds.Property.SCALE;
        public static final java.util.List<String> ALL = StyleAnimationIds.Property.TEXT_INPUT;

        private AnimationProperties() {
        }
    }

    public static final class AnimationEvents {
        public static final String ON_TEXT_CHANGED = StyleAnimationIds.Event.ON_TEXT_CHANGED;
        public static final String ON_FOCUS = StyleAnimationIds.Event.ON_FOCUS;
        public static final String ON_BLUR = StyleAnimationIds.Event.ON_BLUR;
        public static final String ON_HOVER = StyleAnimationIds.Event.ON_HOVER;
        public static final String ON_HOVER_ENTER = StyleAnimationIds.Event.ON_HOVER_ENTER;
        public static final String ON_HOVER_EXIT = StyleAnimationIds.Event.ON_HOVER_EXIT;
        public static final java.util.List<String> ALL = StyleAnimationIds.Event.TEXT_INPUT;

        private AnimationEvents() {
        }
    }
}
