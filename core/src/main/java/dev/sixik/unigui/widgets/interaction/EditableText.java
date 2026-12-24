package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.WikiMethod;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.MouseCursor;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.input.TextEditorModel;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.text.*;
import dev.sixik.unigui.impl.widget.TextStyle;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.xaml.XamlProperty;

import java.util.List;

/**
 * Общая модель ввода и оформление текста. Однострочное поле и редактор
 * самостоятельно рассчитывают видимые строки, выделение и позицию каретки.
 *
 * @param <T> конкретный тип поля
 */
public abstract class EditableText<T extends EditableText<T>> extends SurfaceWidget<T> implements FontTarget, StylePart.Preview {
    private WidgetState previewState;

    @Override
    public void previewStyleState(WidgetState state) {
        if (previewState == state) return;
        previewState = state;
        invalidateStyleState();
    }

    protected final TextEditorModel editor = new TextEditorModel();
    protected final TextStyle textStyle = new TextStyle();
    private final StateColor textColor = new StateColor(this, 1, 1, 1, 1);
    private final StateColor placeholderColor = new StateColor(this, 0.65f, 0.65f, 0.65f, 0.9f);
    final StateColor caretColor = new StateColor(this, 0.25f, 0.78f, 1, 1);
    final StateColor selectionColor = new StateColor(this, 0.29f, 0.62f, 1, 0.35f);
    private FontFace font;
    private Float declaredSize;
    protected boolean focused;
    private int dragPointer = -1;
    private boolean visualOnlyTextChanges;
    protected static final float CARET_BLINK_PERIOD_SECONDS = 1.0f;
    private float caretTime;
    private boolean caretVisible = true;

    protected EditableText() {
        mouseCursor(MouseCursor.TEXT);
        focusable(true);
        editor.onChanged((oldText, newText) -> {
            // A drag anchor is an index into the old text.
            if (selectingWithPointer()) endPointer();
            resetCaret();
            invalidate(visualOnlyTextChanges ? InvalidationFlags.VISUAL : InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
            emit(new TextChangedEvent(this, oldText, newText));
        });
    }

    public boolean visualOnlyTextChanges() {
        return visualOnlyTextChanges;
    }

    @XamlProperty(value = "visualOnlyTextChanges", category = "Behavior", defaultValue = "false", description = "Whether text changes invalidate visuals only instead of layout.")
    public T visualOnlyTextChanges(boolean visualOnlyTextChanges) {
        this.visualOnlyTextChanges = visualOnlyTextChanges;
        return self();
    }

    @WikiMethod(order = 50, title = "<key:text.input.method.on_text_changed.title>", summary = "<key:text.input.method.on_text_changed.summary>")
    public EventSubscription onTextChanged(EventListener<? super TextChangedEvent> listener) {
        return on(TextChangedEvent.TYPE, listener);
    }

    public TextEditorModel editorModel() { return editor; }
    public String text() { return editor.text(); }
    public int cursorIndex() { return editor.cursorIndex(); }
    public int selectionStart() { return editor.selectionStart(); }
    public int selectionEnd() { return editor.selectionEnd(); }
    public boolean hasSelection() { return editor.hasSelection(); }
    public String selectedText() { return editor.selectedText(); }
    public boolean focused() { return focused; }

    public MutableColor textColor() { return textColor.value; }

    /** Локальный цвет без подстановки значения из темы. */
    public ColorView declaredTextColor() { return textColor.declared(); }

    @XamlProperty(value = "textColor", category = "Appearance", defaultValue = "#FFFFFFFF", description = "Text color.")
    public T declaredTextColor(ColorView color) {
        textColor.declare(color);
        return self();
    }
    public MutableColor placeholderColor() { return placeholderColor.value; }
    public MutableColor caretColor() { return caretColor.value; }
    public MutableColor selectionColor() { return selectionColor.value; }

    @Override
    public FontFace fontFace() { return font; }

    @Override
    public void styleFontResolver(java.util.function.Function<String, FontFace> resolver) {
        textStyle.fontResolver(resolver);
        invalidateSurfaceStyle();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    @Override
    public void fontFace(FontFace face) {
        if (font == face) return;
        font = face;
        invalidateSurfaceStyle();
        textMetricsChanged();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    /** Размер, заданный на экземпляре. Стили состояний не изменяют это значение. */
    public float fontSize() {
        return declaredSize == null ? TextRun.DEFAULT_PIXEL_SIZE : declaredSize;
    }

    @XamlProperty(value = "fontSize", category = "Appearance", defaultValue = "9", description = "Text size in UI pixels.")
    public T fontSize(float pixelSize) {
        return font(font, pixelSize);
    }

    public T font(FontFace font, float pixelSize) {
        float size = Float.isFinite(pixelSize) ? Math.max(1, pixelSize) : TextRun.DEFAULT_PIXEL_SIZE;
        if (this.font == font && declaredSize != null && declaredSize == size) return self();
        this.font = font;
        declaredSize = size;
        textStyle.resolve(this);
        textMetricsChanged();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return self();
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (key.equals(StyleKeys.TEXT_FONT) && font != null) return key.type().cast(font.id());
        if (key.equals(StyleKeys.TEXT_COLOR)) return key.type().cast(textColor.declared());
        if (key.equals(StyleKeys.TEXT_SIZE)) return key.type().cast(declaredSize);
        return super.instanceStyleValue(key, state);
    }

    @Override
    protected WidgetState styleState() {
        if (previewState != null) return previewState;
        WidgetState state = super.styleState();
        return focused ? state.and(WidgetState.FOCUSED) : state;
    }

    @Override
    protected void applyTheme() {
        if (updateSurfaceStyle()) refreshTextMetrics();
        WidgetState state = styleState();
        textColor.resolve(styleValue(StyleKeys.TEXT_COLOR, state, null));
        placeholderColor.resolve(styleValue(StyleKeys.PLACEHOLDER_COLOR, state, null));
        ColorView accent = styleValue(StyleKeys.ACCENT_COLOR, state, null);
        caretColor.resolve(styleValue(StyleKeys.CARET_COLOR, state, accent));
    }

    protected final void refreshTextMetrics() {
        if (textStyle.resolve(this)) textMetricsChanged();
    }

    protected abstract void textMetricsChanged();

    protected final void setFocused(boolean focused) {
        if (this.focused == focused) return;
        this.focused = focused;
        resetCaret();
        applyTheme();
        invalidateStyleState();
    }

    public boolean caretVisible() {
        return caretVisible;
    }

    protected final void resetCaret() {
        caretTime = 0;
        caretVisible = true;
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        if (!focused) return;
        float delta = frame == null ? 0 : frame.deltaSeconds();
        if (!Float.isFinite(delta) || delta <= 0) delta = 1.0f / 60.0f;
        caretTime = (caretTime + delta) % CARET_BLINK_PERIOD_SECONDS;
        boolean visible = caretTime < CARET_BLINK_PERIOD_SECONDS * 0.5f;
        if (visible != caretVisible) {
            caretVisible = visible;
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    protected boolean selectingWithPointer() {
        return pointerActive();
    }

    protected final boolean acceptsInput(Event event) {
        if (event instanceof FocusLostEvent) return true;
        if (!enabled() || visibility() != Visibility.VISIBLE) return false;
        if (!pointerActive() || !(event instanceof PointerEvent pointer)) return true;
        return pointer.pointerId() == dragPointer;
    }

    protected final boolean pointerActive() {
        return dragPointer >= 0;
    }

    protected final boolean beginPointer(PointerPressedEvent pointer) {
        if (pointerActive()) endPointer();
        UIContext context = uiContext();
        if (context == null) {
            setFocused(true);
        } else {
            context.focusManager().requestFocus(this);
            if (uiContext() != context || !acceptsInput(pointer)) return false;
            context.capturePointer(pointer.pointerId(), this);
        }
        dragPointer = pointer.pointerId();
        refreshTextMetrics();
        return true;
    }

    /** Dispatch listeners first, but always release an owned pointer on a cancelled primary release. */
    protected final boolean dispatchInput(Event event) {
        if (!acceptsInput(event)) return false;
        super.handle(event);
        if (event instanceof PointerEvent pointer && pointer.phase() == EventPhase.CAPTURE) return false;
        if (event instanceof FocusLostEvent) endPointer();
        if (event.isCancelled() && event instanceof PointerReleasedEvent up
                && up.button() == PointerButton.PRIMARY && up.pointerId() == dragPointer) endPointer();
        return !event.isCancelled() && acceptsInput(event);
    }

    protected void endPointer() {
        int id = dragPointer;
        dragPointer = -1;
        if (id >= 0 && uiContext() != null) uiContext().releasePointer(id, this);
    }

    @Override
    public T enabled(boolean enabled) {
        if (!enabled) endPointer();
        super.enabled(enabled);
        return self();
    }

    @Override
    public T visibility(Visibility visibility) {
        super.visibility(visibility);
        if (visibility() != Visibility.VISIBLE) endPointer();
        return self();
    }

    @Override
    public void setUiContextInternal(UIContext context) {
        if (context != uiContext()) endPointer();
        super.setUiContextInternal(context);
    }

    @Override
    public void dispose() {
        endPointer();
        super.dispose();
    }

    protected RichText richText(String text) {
        return text.isEmpty() ? RichText.EMPTY : RichText.ofSpans(List.of(textStyle.run(text, null, null)));
    }
}
