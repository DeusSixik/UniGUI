package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiExample;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiMethod;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiParameter;
import dev.sixik.unigui.api.docs.WikiReturn;
import dev.sixik.unigui.api.docs.WikiSection;
import dev.sixik.unigui.api.editor.CommandManager;
import dev.sixik.unigui.api.editor.KeyBinding;
import dev.sixik.unigui.api.event.Event;
import dev.sixik.unigui.api.event.EventListener;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.api.event.FocusGainedEvent;
import dev.sixik.unigui.api.event.FocusLostEvent;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.event.PointerEvent;
import dev.sixik.unigui.api.event.PointerExitedEvent;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.event.ScrollEvent;
import dev.sixik.unigui.api.event.TextChangedEvent;
import dev.sixik.unigui.api.event.TextInputEvent;
import dev.sixik.unigui.api.event.WidgetEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.input.MouseCursor;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.input.TextChange;
import dev.sixik.unigui.api.input.TextEditorModel;
import dev.sixik.unigui.api.input.TextHistory;
import dev.sixik.unigui.api.input.TextLineIndex;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.style.Style;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.TextRun;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.WidgetStyles;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

/**
 * Multiline editable text widget for editor surfaces and code-like inputs.
 */
@AiDoc(
        summary = "Multi-line text editor with line wrapping, selection, and scrollbar support.",
        purpose = "Full-featured multi-line text input for notes, logs, and document authoring.",
        useWhen = {"Multi-line text entries, long comments, description editors."},
        related = {"TextInput", "CodeEditor"}
)
@WikiPage(
        title = "<key:text.area.title>",
        slug = "text-area",
        category = "<key:core.widgets.interaction.category>",
        summary = "<key:text.area.summary>",
        order = 170
)
@WikiSection(
        title = "<key:text.area.section.overview.title>",
        markdown = "<key:text.area.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:text.area.example.basic.title>",
        code = "<key:text.area.example.basic.code>",
        order = 10
)
@WikiLink(label = "TextInput", target = "page:text-input")
@WikiLink(label = "CodeEditor", target = "page:code-editor")
@XamlWidget("TextArea")
public class TextArea extends Box {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.TEXT_AREA;

    protected static final float TEXT_PADDING = 4.0f;
    protected static final float APPROX_CHAR_WIDTH = TextEngine.APPROX_CHAR_WIDTH;
    private static final float SCROLLBAR_SIZE = 3.0f;
    private static final float SCROLLBAR_MIN_THUMB = 8.0f;
    /**
     * Полоса у края поля, отданная прокрутке, когда она не лежит поверх текста.
     */
    private static final float SCROLLBAR_LANE = SCROLLBAR_SIZE + 2.0f;
    private static final MutableColor SCROLLBAR_TRACK = new MutableColor(0.0f, 0.0f, 0.0f, 0.24f);
    private static final MutableColor SCROLLBAR_THUMB = new MutableColor(0.55f, 0.62f, 0.72f, 0.72f);
    private static final MutableColor SCROLLBAR_THUMB_ACTIVE = new MutableColor(0.72f, 0.79f, 0.90f, 1.0f);
    /**
     * На сколько полоса под указателем толще обычной и насколько шире её область нажатия со стороны текста.
     */
    private static final float SCROLLBAR_GROWTH = 2.0f;

    private final TextEditorModel editor = new TextEditorModel();
    private final MutableColor textColor = new MutableColor(1.0f, 1.0f, 1.0f, 1.0f);
    private final MutableColor placeholderColor = new MutableColor(0.65f, 0.65f, 0.65f, 0.9f);
    private final MutableColor caretColor = new MutableColor(0.25f, 0.78f, 1.0f, 1.0f);
    private final MutableColor selectionColor = new MutableColor(0.29f, 0.62f, 1.0f, 0.35f);
    private String placeholder = "";
    private FontFace font;
    private float pixelSize = TextRun.DEFAULT_PIXEL_SIZE;
    private float explicitLineHeight;
    private int visibleLines = 6;
    private float scrollStep = 16.0f;
    /**
     * Команда отмены последнего действия (по умолчанию Ctrl+Z).
     */
    public static final String COMMAND_UNDO = "text.undo";
    /**
     * Команда повтора отменённого действия (по умолчанию Ctrl+Y и Ctrl+Shift+Z).
     */
    public static final String COMMAND_REDO = "text.redo";

    private static final float CARET_BLINK_PERIOD_SECONDS = 1.0f;
    private static final long MULTI_CLICK_NANOS = 400_000_000L;
    private static final float MULTI_CLICK_DISTANCE = 4.0f;
    /**
     * Скорость автопрокрутки при выделении за краем поля: пикселей в секунду на пиксель выхода за край.
     */
    private static final float AUTO_SCROLL_SPEED = 12.0f;
    private static final int SELECT_CHARS = 0;
    private static final int SELECT_WORDS = 1;
    private static final int SELECT_LINES = 2;

    private final TextHistory history = new TextHistory();
    private final CommandManager editorCommands = new CommandManager();
    private int editDepth;
    private boolean applyingHistory;
    private float caretTime;
    private boolean caretVisible = true;
    private long lastClickNanos;
    private int clickCount;
    private float lastClickX;
    private float lastClickY;
    private int pointerSelectionMode = SELECT_CHARS;
    private int pointerSelectionAnchorEnd;
    private float lastPointerLocalX;
    private float lastPointerLocalY;
    private boolean focused;
    private boolean selectingWithPointer;
    private int pointerSelectionAnchor;
    private float horizontalScrollPixels;
    private float verticalScrollPixels;
    private float desiredCursorXPixels = Float.NaN;
    /*
     * Кэш раскладки строк. Ширины всех строк известны всегда (нужны для горизонтальной прокрутки), а суммы
     * ширин префиксов, текст и RichText строки строятся лениво, когда строку рисуют или в ней ищут позицию.
     * Правка модели заменяет только затронутые строки (см. applyEdit); полная перестройка нужна при смене
     * шрифта, backend'а или показе placeholder'а.
     */
    private boolean metricsValid;
    private Object measuredMetricsSource;
    private RenderContext metricsContext;
    /**
     * true, если отображается не text() (placeholder), и строки берутся из ownLines.
     */
    private boolean usingOwnLines;
    private String ownDisplayText = "";
    private final TextLineIndex ownLines = new TextLineIndex();
    private final ArrayList<LineLayout> lineLayouts = new ArrayList<>();
    private final GlyphWidths glyphWidths = new GlyphWidths();
    private float measuredTextWidth;
    private boolean visualOnlyTextChanges;
    private boolean readOnly;
    private boolean overlayScrollBars = true;
    private boolean followCaretRequested = true;
    private ScrollDragAxis draggingScrollAxis = ScrollDragAxis.NONE;
    private ScrollDragAxis hoveredScrollAxis = ScrollDragAxis.NONE;
    private boolean selectionKeptWithoutFocus;
    private float scrollDragPointerOffsetPixels;

    public TextArea() {
        mouseCursor(MouseCursor.TEXT);
        boxVisualEnabled(false);
        focusable(true);
        editor.onEdit(this::applyEdit);
        editorCommands.register(COMMAND_UNDO, "Undo", this::undo).enabledWhen(this::canUndo);
        editorCommands.register(COMMAND_REDO, "Redo", this::redo).enabledWhen(this::canRedo);
        editorCommands.bind(COMMAND_UNDO, KeyBinding.ctrl(KeyCodes.Z));
        editorCommands.bind(COMMAND_REDO, KeyBinding.ctrl(KeyCodes.Y));
        editorCommands.bind(COMMAND_REDO, KeyBinding.of(KeyCodes.Z, KeyModifiers.CONTROL | KeyModifiers.SHIFT));
        editor.onChanged((oldText, newText) -> {
            invalidate(visualOnlyTextChanges ? InvalidationFlags.VISUAL : InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
            emit(new TextChangedEvent(this, oldText, newText));
        });
        textColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        placeholderColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        caretColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        selectionColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        applyComponentStyleDefaults(WidgetStyles.TextArea.DEFAULT);
    }

    /**
     * Возвращает стандартный стиль многострочного редактора, уступающий стилям темы и экземпляра.
     *
     * @return стандартные значения оформления многострочного редактора
     */
    @Override
    protected Style defaultStyle() {
        return WidgetStyles.TextArea.DEFAULT;
    }

    public TextArea(String text) {
        this();
        editor.silentText(normalizeEditableText(text));
        editor.cursorIndex(text().length());
        clearLineMetrics();
    }

    public TextEditorModel editorModel() {
        return editor;
    }

    public String text() {
        return editor.text();
    }

    @XamlProperty(value = "text", category = "Content", defaultValue = "", description = "Editable multiline text value.")
    public TextArea text(String text) {
        editor.text(normalizeEditableText(text));
        return this;
    }

    public String placeholder() {
        return placeholder;
    }

    @XamlProperty(value = "placeholder", category = "Content", defaultValue = "", description = "Placeholder text shown while the value is empty.")
    public TextArea placeholder(String placeholder) {
        String normalized = normalizeEditableText(placeholder);
        if (Objects.equals(this.placeholder, normalized)) return this;
        this.placeholder = normalized;
        clearLineMetrics();
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public FontFace fontFace() {
        return font;
    }

    public float fontSize() {
        return pixelSize;
    }

    @XamlProperty(value = "fontSize", category = "Appearance", defaultValue = "9", description = "Default text size in UI pixels.")
    public TextArea fontSize(float pixelSize) {
        return font(font, pixelSize);
    }

    public TextArea font(FontFace font, float pixelSize) {
        float normalizedSize = Float.isFinite(pixelSize) ? Math.max(1.0f, pixelSize) : TextRun.DEFAULT_PIXEL_SIZE;
        if (this.font == font && this.pixelSize == normalizedSize) return this;
        this.font = font;
        this.pixelSize = normalizedSize;
        clearLineMetrics();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public float lineHeight() {
        return explicitLineHeight;
    }

    public float effectiveLineHeight() {
        return explicitLineHeight > 0.0f
                ? explicitLineHeight
                : Math.max(12.0f, TextEngine.lineHeight(richText("Ag")) + 4.0f);
    }

    @XamlProperty(value = "lineHeight", category = "Appearance", defaultValue = "0", description = "Line height in UI pixels; 0 uses font metrics.")
    public TextArea lineHeight(float lineHeight) {
        float normalized = Float.isFinite(lineHeight) ? Math.max(0.0f, lineHeight) : 0.0f;
        if (this.explicitLineHeight == normalized) return this;
        this.explicitLineHeight = normalized;
        clearLineMetrics();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public int visibleLines() {
        return visibleLines;
    }

    @XamlProperty(value = "visibleLines", category = "Layout", defaultValue = "6", description = "Preferred visible line count used during measurement.")
    public TextArea visibleLines(int visibleLines) {
        int normalized = Math.max(1, visibleLines);
        if (this.visibleLines == normalized) return this;
        this.visibleLines = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public int cursorIndex() {
        return editor.cursorIndex();
    }

    @XamlProperty(value = "cursorIndex", category = "Behavior", defaultValue = "0", description = "Initial cursor position in the editable text.")
    public TextArea cursorIndex(int cursorIndex) {
        history.seal();
        if (editor.cursorIndex(cursorIndex)) {
            resetDesiredCursorX();
            requestCursorFollow();
            invalidate(InvalidationFlags.VISUAL);
        }
        return this;
    }

    public int selectionStart() {
        return editor.selectionStart();
    }

    public int selectionEnd() {
        return editor.selectionEnd();
    }

    public boolean hasSelection() {
        return editor.hasSelection();
    }

    public String selectedText() {
        return editor.selectedText();
    }

    public TextArea select(int start, int end) {
        history.seal();
        if (editor.select(start, end)) {
            resetDesiredCursorX();
            requestCursorFollow();
            invalidate(InvalidationFlags.VISUAL);
        }
        return this;
    }

    public TextArea selectAll() {
        return select(0, text().length());
    }

    public TextArea clearSelection() {
        if (editor.clearSelection()) {
            invalidate(InvalidationFlags.VISUAL);
        }
        return this;
    }

    public int maxLength() {
        return editor.maxLength() == Integer.MAX_VALUE ? 0 : editor.maxLength();
    }

    @XamlProperty(value = "maxLength", category = "Behavior", defaultValue = "0", description = "Maximum editable character count; 0 means unlimited.")
    public TextArea maxLength(int maxLength) {
        int normalized = Math.max(0, maxLength);
        if (editor.maxLength(normalized == 0 ? Integer.MAX_VALUE : normalized)) {
            clearLineMetrics();
            invalidate(InvalidationFlags.VISUAL);
        }
        return this;
    }

    public boolean readOnly() {
        return readOnly;
    }

    @XamlProperty(value = "readOnly", category = "Behavior", defaultValue = "false", description = "When true, user input cannot mutate the text value.")
    public TextArea readOnly(boolean readOnly) {
        if (this.readOnly == readOnly) return this;
        this.readOnly = readOnly;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    protected boolean canMutateText() {
        return !readOnly;
    }

    public boolean focused() {
        return focused;
    }

    public float scrollX() {
        return horizontalScrollPixels;
    }

    public float scrollY() {
        return verticalScrollPixels;
    }

    @XamlProperty(value = "scrollX", category = "Behavior", defaultValue = "0", description = "Initial horizontal scroll offset in UI pixels.")
    public TextArea scrollX(float scrollX) {
        return scrollTo(scrollX, verticalScrollPixels);
    }

    @XamlProperty(value = "scrollY", category = "Behavior", defaultValue = "0", description = "Initial vertical scroll offset in UI pixels.")
    public TextArea scrollY(float scrollY) {
        return scrollTo(horizontalScrollPixels, scrollY);
    }

    public float scrollStep() {
        return scrollStep;
    }

    @XamlProperty(value = "scrollStep", category = "Behavior", defaultValue = "16", description = "UI pixels scrolled per wheel/page delta unit.")
    public TextArea scrollStep(float scrollStep) {
        this.scrollStep = Float.isFinite(scrollStep) ? Math.max(1.0f, scrollStep) : 16.0f;
        return this;
    }

    public TextArea scrollTo(float x, float y) {
        updateLineMetrics(null);
        float nextX = clamp(Float.isFinite(x) ? x : 0.0f, 0.0f, maxScrollX());
        float nextY = clamp(Float.isFinite(y) ? y : 0.0f, 0.0f, maxScrollY());
        followCaretRequested = false;
        if (horizontalScrollPixels == nextX && verticalScrollPixels == nextY) return this;
        horizontalScrollPixels = nextX;
        verticalScrollPixels = nextY;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public TextArea scrollBy(float dx, float dy) {
        return scrollTo(horizontalScrollPixels + dx, verticalScrollPixels + dy);
    }

    public MutableColor textColor() {
        return textColor;
    }

    public MutableColor placeholderColor() {
        return placeholderColor;
    }

    public MutableColor caretColor() {
        return caretColor;
    }

    /**
     * @return заливка выделенного текста; полупрозрачная, чтобы текст под ней читался
     */
    public MutableColor selectionColor() {
        return selectionColor;
    }

    public boolean visualOnlyTextChanges() {
        return visualOnlyTextChanges;
    }

    @XamlProperty(value = "visualOnlyTextChanges", category = "Behavior", defaultValue = "false", description = "Whether text changes invalidate visuals only instead of layout.")
    public TextArea visualOnlyTextChanges(boolean visualOnlyTextChanges) {
        if (this.visualOnlyTextChanges == visualOnlyTextChanges) return this;
        this.visualOnlyTextChanges = visualOnlyTextChanges;
        return this;
    }

    /**
     * @return {@code true}, если полосы прокрутки лежат поверх текста
     */
    public boolean overlayScrollBars() {
        return overlayScrollBars;
    }

    /**
     * @param overlayScrollBars {@code false} оставляет полосам прокрутки место справа и снизу, и текст они не закрывают
     * @return это поле
     */
    @XamlProperty(value = "overlayScrollBars", category = "Behavior", defaultValue = "true", description = "Whether scrollbars float above the text without reserving space.")
    public TextArea overlayScrollBars(boolean overlayScrollBars) {
        if (this.overlayScrollBars == overlayScrollBars) return this;
        this.overlayScrollBars = overlayScrollBars;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * @return остаётся ли выделение, когда поле теряет фокус
     */
    public boolean selectionKeptWithoutFocus() {
        return selectionKeptWithoutFocus;
    }

    /**
     * @param kept {@code true} оставляет выделение и показывает его без фокуса, например пока открыто меню поля
     * @return это поле
     */
    public TextArea selectionKeptWithoutFocus(boolean kept) {
        if (selectionKeptWithoutFocus == kept) return this;
        selectionKeptWithoutFocus = kept;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Над полосой прокрутки обычная стрелка, а не текстовый курсор.
     */
    @Override
    public MouseCursor mouseCursorAt(float localX, float localY) {
        MouseCursor cursor = super.mouseCursorAt(localX, localY);
        if (cursor != MouseCursor.TEXT || selectingWithPointer) return cursor;
        return draggingScrollAxis != ScrollDragAxis.NONE || hitScrollBar(localX, localY) != ScrollDragAxis.NONE
                ? MouseCursor.DEFAULT : cursor;
    }

    private void hoverScrollBar(ScrollDragAxis axis) {
        if (hoveredScrollAxis == axis) return;
        hoveredScrollAxis = axis;
        invalidate(InvalidationFlags.VISUAL);
    }

    private boolean scrollBarActive(ScrollDragAxis axis) {
        return draggingScrollAxis == axis || draggingScrollAxis == ScrollDragAxis.NONE && hoveredScrollAxis == axis;
    }

    private float scrollbarLane() {
        return overlayScrollBars ? 0.0f : SCROLLBAR_LANE;
    }

    public EventSubscription onTextChanged(EventListener<? super TextChangedEvent> listener) {
        return on(TextChangedEvent.TYPE, listener);
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(0.0f, 0.0f);
            return;
        }
        updateLineMetrics(null);
        float width = Math.max(120.0f, measuredTextWidth + leftTextPadding() + rightTextPadding());
        float height = effectiveLineHeight() * visibleLines + topTextPadding() + bottomTextPadding();
        setDesiredSize(resolveDesiredSize(context, width, height));
    }

    @Override
    protected void applyTheme() {
        super.applyTheme();
        textColor.set(styleValue(StyleKeys.TEXT_COLOR, textColor));
        placeholderColor.set(styleValue(StyleKeys.PLACEHOLDER_COLOR, placeholderColor));
        caretColor.set(styleValue(StyleKeys.ACCENT_COLOR, caretColor));
    }

    @Override
    protected WidgetState styleState() {
        if (!enabled()) return super.styleState();
        return focused ? WidgetState.FOCUSED : super.styleState();
    }

    @Override
    public void handle(Event event) {
        if (visibility() != Visibility.VISIBLE || !enabled()) return;
        super.handle(event);
        if (event.isCancelled() || fromChild(event)) return;

        if (event instanceof FocusGainedEvent) {
            setFocused(true);
            return;
        }
        if (event instanceof FocusLostEvent) {
            selectingWithPointer = false;
            draggingScrollAxis = ScrollDragAxis.NONE;
            UIContext context = uiContext();
            if (context != null) {
                context.releasePointer(0, this);
            }
            if (!selectionKeptWithoutFocus) clearSelection();
            setFocused(false);
            return;
        }
        if (event instanceof PointerEvent pointerEvent && pointerEvent.phase() == EventPhase.CAPTURE) return;

        if (event instanceof PointerExitedEvent) {
            hoverScrollBar(ScrollDragAxis.NONE);
        } else if (event instanceof PointerMovedEvent pointer && !selectingWithPointer) {
            hoverScrollBar(hitScrollBar(localXFromRoot(pointer.rootX()), localYFromRoot(pointer.rootY())));
        }

        if (event instanceof PointerMovedEvent pointer && draggingScrollAxis != ScrollDragAxis.NONE) {
            updateScrollBarDrag(pointer.rootX(), pointer.rootY());
            event.cancel();
            return;
        }

        if (event instanceof PointerReleasedEvent pointer && pointer.button() == PointerButton.PRIMARY && draggingScrollAxis != ScrollDragAxis.NONE) {
            updateScrollBarDrag(pointer.rootX(), pointer.rootY());
            draggingScrollAxis = ScrollDragAxis.NONE;
            UIContext context = uiContext();
            if (context != null) {
                context.releasePointer(pointer.pointerId(), this);
            }
            event.cancel();
            return;
        }

        if (event instanceof PointerPressedEvent pointer && pointer.button() == PointerButton.PRIMARY) {
            ScrollDragAxis scrollAxis = hitScrollBar(localXFromRoot(pointer.rootX()), localYFromRoot(pointer.rootY()));
            if (scrollAxis != ScrollDragAxis.NONE) {
                beginScrollBarDrag(pointer, scrollAxis);
                event.cancel();
                return;
            }

            UIContext context = uiContext();
            if (context != null) {
                context.focusManager().requestFocus(this);
            } else {
                setFocused(true);
            }
            float localX = localXFromRoot(pointer.rootX());
            float localY = localYFromRoot(pointer.rootY());
            long now = System.nanoTime();
            boolean repeated = now - lastClickNanos <= MULTI_CLICK_NANOS
                    && Math.abs(localX - lastClickX) <= MULTI_CLICK_DISTANCE
                    && Math.abs(localY - lastClickY) <= MULTI_CLICK_DISTANCE;
            clickCount = repeated ? clickCount % 3 + 1 : 1;
            lastClickNanos = now;
            lastClickX = localX;
            lastClickY = localY;
            lastPointerLocalX = localX;
            lastPointerLocalY = localY;
            history.seal();
            int cursor = indexAtLocal(localX, localY);
            if (clickCount == 2 && !isShowingPlaceholder()) {
                int[] word = wordRangeAt(cursor);
                pointerSelectionMode = SELECT_WORDS;
                pointerSelectionAnchor = word[0];
                pointerSelectionAnchorEnd = word[1];
                select(word[0], word[1]);
            } else if (clickCount == 3 && !isShowingPlaceholder()) {
                int[] line = lineRangeAt(cursor);
                pointerSelectionMode = SELECT_LINES;
                pointerSelectionAnchor = line[0];
                pointerSelectionAnchorEnd = line[1];
                select(line[0], line[1]);
            } else {
                pointerSelectionMode = SELECT_CHARS;
                moveCursor(cursor, false);
                pointerSelectionAnchor = cursor;
                pointerSelectionAnchorEnd = cursor;
            }
            selectingWithPointer = true;
            if (context != null) {
                context.capturePointer(pointer.pointerId(), this);
            }
            event.cancel();
            return;
        }

        if (event instanceof PointerMovedEvent pointer && selectingWithPointer) {
            lastPointerLocalX = localXFromRoot(pointer.rootX());
            lastPointerLocalY = localYFromRoot(pointer.rootY());
            extendPointerSelection();
            event.cancel();
            return;
        }

        if (event instanceof PointerReleasedEvent pointer && selectingWithPointer) {
            selectingWithPointer = false;
            UIContext context = uiContext();
            if (context != null) {
                context.releasePointer(pointer.pointerId(), this);
            }
            event.cancel();
            return;
        }

        if (event instanceof ScrollEvent scroll && scroll.phase() != EventPhase.CAPTURE) {
            float beforeX = horizontalScrollPixels;
            float beforeY = verticalScrollPixels;
            if (KeyModifiers.has(scroll.modifiers(), KeyModifiers.SHIFT)) {
                scrollBy(-scroll.deltaY() * scrollStep, 0.0f);
            } else {
                scrollBy(-scroll.deltaX() * scrollStep, -scroll.deltaY() * scrollStep);
            }
            if (beforeX != horizontalScrollPixels || beforeY != verticalScrollPixels) {
                event.cancel();
            }
            return;
        }

        if (!focused) return;

        if (event instanceof TextInputEvent input && input.phase() == EventPhase.TARGET) {
            insertCodePoint(input.codePoint());
            event.cancel();
        } else if (event instanceof KeyPressedEvent key && key.phase() == EventPhase.TARGET) {
            if (handleKey(key.keyCode(), key.modifiers())) {
                event.cancel();
            }
        }
    }

    /**
     * @param event событие
     * @return {@code true}, если оно пришло от виджета, вложенного в поле: тексту оно не предназначено
     */
    protected final boolean fromChild(Event event) {
        if (!(event instanceof WidgetEvent widgetEvent)) return false;
        Widget target = widgetEvent.target();
        if (target == this) return false;
        while (target != null && target != this) target = target.parent();
        return target == this;
    }

    @Override
    protected void renderContent(RenderContext context) {
        applyTheme();
        renderTextArea(context);
        super.renderContent(context);
    }

    protected void renderTextArea(RenderContext context) {
        updateLineMetrics(context);
        if (followCaretRequested) {
            ensureCursorVisible();
            followCaretRequested = false;
        }
        DrawScope draw = new DrawScope(context, transform(), layoutBounds());
        if (renderCustomVisual(draw)) {
            return;
        }
        if (backgroundVisible()) {
            draw.roundedRect(layoutBounds().x(), layoutBounds().y(),
                    layoutBounds().width(), layoutBounds().height(), radius(),
                    Paint.fill(background()));
        }
        if (borderVisible() && borderWidth() > 0.0f) {
            draw.roundedRect(layoutBounds().x(), layoutBounds().y(),
                    layoutBounds().width(), layoutBounds().height(), radius(),
                    Paint.stroke(borderColor(), borderWidth()));
        }
        renderTextBackground(draw);
        float viewportX = textViewportX();
        float viewportY = textViewportY();
        float viewportWidth = textViewportWidth();
        float viewportHeight = textViewportHeight();
        float lineHeight = effectiveLineHeight();
        float textHeight = Math.max(1.0f, lineHeight - 2.0f);
        boolean showingPlaceholder = isShowingPlaceholder();
        draw.pushTextClip(viewportX, viewportY, viewportWidth, viewportHeight);
        try {
            if ((focused || selectionKeptWithoutFocus) && hasSelection() && !showingPlaceholder) {
                renderTextSelection(draw, viewportX, viewportY, viewportHeight, lineHeight);
            }
            for (int row = firstVisibleRow(), last = lastVisibleRow(); row <= last; row++) {
                int line = lineOfRow(row);
                float lineY = viewportY + row * lineHeight - verticalScrollPixels;
                if (lineLayouts.get(line).width <= 0.0f && lineEndOf(line) == lineStartOf(line)) continue;
                drawTextLine(draw, line,
                        viewportX - horizontalScrollPixels,
                        lineY,
                        Math.max(viewportWidth, lineLayouts.get(line).width),
                        textHeight,
                        showingPlaceholder);
            }
            if (focused && caretVisible) {
                int caretLine = displayLineOf(cursorIndex());
                int localCursor = Math.max(0, Math.min(lineLength(caretLine), cursorIndex() - lineStartOf(caretLine)));
                float caretX = viewportX + prefixWidth(caretLine, localCursor) - horizontalScrollPixels;
                float caretY = viewportY + rowOfLine(caretLine) * lineHeight - verticalScrollPixels;
                draw.rect(caretX,
                        caretY,
                        1.0f,
                        lineHeight,
                        Paint.fill(caretColor));
            }
        } finally {
            draw.popClip();
        }
        renderTextScrollbars(draw, viewportX, viewportY, viewportWidth, viewportHeight, lineHeight);
    }

    private void renderTextSelection(DrawScope draw, float viewportX, float viewportY, float viewportHeight, float lineHeight) {
        int selectionStart = Math.min(selectionStart(), selectionEnd());
        int selectionEnd = Math.max(selectionStart(), selectionEnd());
        int lineCount = displayLineCount();
        int first = Math.max(firstVisibleRow(), rowOfLine(displayLineOf(selectionStart)));
        int last = Math.min(lastVisibleRow(), rowOfLine(displayLineOf(selectionEnd)));
        for (int row = first; row <= last; row++) {
            int line = lineOfRow(row);
            float lineY = viewportY + row * lineHeight - verticalScrollPixels;
            int start = lineStartOf(line);
            int end = lineEndOf(line);

            boolean intersectsText = selectionStart < end && selectionEnd > start;
            boolean selectsLineBreak = line < lineCount - 1
                    && selectionStart <= end
                    && selectionEnd > end;
            boolean selectsEmptyLine = start == end
                    && selectionStart <= start
                    && selectionEnd > start;
            if (!intersectsText && !selectsLineBreak && !selectsEmptyLine) continue;

            int length = end - start;
            int localStart = clamp(selectionStart - start, 0, length);
            int localEnd = intersectsText ? clamp(selectionEnd - start, 0, length) : localStart;
            float selectionX = prefixWidth(line, localStart);
            float selectionEndX = prefixWidth(line, localEnd);
            if (selectsLineBreak) {
                selectionEndX = Math.max(selectionEndX, lineLayouts.get(line).width + APPROX_CHAR_WIDTH);
            }
            if (selectsEmptyLine || selectionEndX <= selectionX) {
                selectionEndX = selectionX + APPROX_CHAR_WIDTH;
            }
            draw.rect(viewportX + selectionX - horizontalScrollPixels,
                    lineY,
                    Math.max(1.0f, selectionEndX - selectionX),
                    lineHeight,
                    Paint.fill(selectionColor));
        }
    }

    private void renderTextScrollbars(DrawScope draw, float viewportX, float viewportY,
                                      float viewportWidth, float viewportHeight, float lineHeight) {
        float contentHeight = rowCount() * lineHeight;
        float maxY = Math.max(0.0f, contentHeight - viewportHeight);
        float maxX = Math.max(0.0f, measuredTextWidth - viewportWidth);
        if (maxY > 0.0f && viewportHeight > 0.0f) {
            float trackX = layoutBounds().x() + verticalScrollbarLocalX();
            float thumbHeight = Math.max(SCROLLBAR_MIN_THUMB,
                    viewportHeight * Math.min(1.0f, viewportHeight / Math.max(viewportHeight, contentHeight)));
            float thumbTravel = Math.max(1.0f, viewportHeight - thumbHeight);
            float thumbY = viewportY + thumbTravel * Math.min(1.0f, verticalScrollPixels / maxY);
            boolean active = scrollBarActive(ScrollDragAxis.VERTICAL);
            float size = SCROLLBAR_SIZE + (active ? SCROLLBAR_GROWTH : 0.0f);
            draw.rect(trackX, viewportY, size, viewportHeight, Paint.fill(SCROLLBAR_TRACK));
            draw.rect(trackX, thumbY, size, thumbHeight, Paint.fill(active ? SCROLLBAR_THUMB_ACTIVE : SCROLLBAR_THUMB));
            renderScrollMarks(draw, trackX, viewportY, size, viewportHeight);
        }
        if (maxX > 0.0f && viewportWidth > 0.0f) {
            float trackY = layoutBounds().y() + horizontalScrollbarLocalY();
            float thumbWidth = Math.max(SCROLLBAR_MIN_THUMB,
                    viewportWidth * Math.min(1.0f, viewportWidth / Math.max(viewportWidth, measuredTextWidth)));
            float thumbTravel = Math.max(1.0f, viewportWidth - thumbWidth);
            float thumbX = viewportX + thumbTravel * Math.min(1.0f, horizontalScrollPixels / maxX);
            boolean active = scrollBarActive(ScrollDragAxis.HORIZONTAL);
            float size = SCROLLBAR_SIZE + (active ? SCROLLBAR_GROWTH : 0.0f);
            draw.rect(viewportX, trackY, viewportWidth, size, Paint.fill(SCROLLBAR_TRACK));
            draw.rect(thumbX, trackY, thumbWidth, size, Paint.fill(active ? SCROLLBAR_THUMB_ACTIVE : SCROLLBAR_THUMB));
        }
    }

    /**
     * Рисует слой между фоном поля и текстом: подсветку строк, gutter, отметки. По умолчанию ничего не рисует.
     *
     * @param draw область рисования поля без клипа текста
     */
    protected void renderTextBackground(DrawScope draw) {
    }

    /**
     * Рисует отметки поверх вертикальной полосы прокрутки, пока она видна. По умолчанию ничего не рисует.
     *
     * @param draw   область рисования поля
     * @param x      левый край полосы
     * @param y      верх полосы
     * @param width  ширина полосы
     * @param height высота полосы; строка экрана {@code r} из {@link #rowCount()} лежит на {@code y + r * height / rowCount()}
     */
    protected void renderScrollMarks(DrawScope draw, float x, float y, float width, float height) {
    }

    /**
     * Рисует текст одной видимой строки. Наследники переопределяют метод, чтобы раскрасить строку
     * (подсветка синтаксиса), не рисуя текст дважды.
     *
     * @param draw        область рисования с уже установленным клипом текста
     * @param line        номер отображаемой строки с нуля
     * @param x           левый край строки с учётом горизонтальной прокрутки
     * @param y           верхний край строки
     * @param width       ширина области текста строки
     * @param height      высота глифов
     * @param placeholder {@code true}, если показывается placeholder, а не текст
     */
    protected void drawTextLine(DrawScope draw, int line, float x, float y, float width, float height, boolean placeholder) {
        RichText richText = lineRichText(line);
        if (richText.isEmpty()) return;
        TextEngine.drawInline(draw, richText, x, y, width, height,
                Paint.fill(placeholder ? placeholderColor : textColor));
    }

    /**
     * Первая строка, хотя бы касающаяся области текста.
     *
     * @return номер строки с нуля
     */
    protected int firstVisibleLine() {
        return lineOfRow(firstVisibleRow());
    }

    /**
     * @return первая видимая строка экрана, хотя бы касающаяся области текста, с нуля
     */
    protected int firstVisibleRow() {
        ensureLineMetrics();
        float lineHeight = Math.max(1.0f, effectiveLineHeight());
        int row = (int) Math.ceil(verticalScrollPixels / lineHeight - 1.0f);
        return clamp(row, 0, rowCount() - 1);
    }

    /**
     * Последняя строка, хотя бы касающаяся области текста.
     *
     * @return номер строки с нуля
     */
    protected int lastVisibleLine() {
        return lineOfRow(lastVisibleRow());
    }

    /**
     * @return последняя видимая строка экрана, хотя бы касающаяся области текста, с нуля
     */
    protected int lastVisibleRow() {
        ensureLineMetrics();
        float lineHeight = Math.max(1.0f, effectiveLineHeight());
        int row = (int) Math.floor((verticalScrollPixels + textViewportHeight()) / lineHeight);
        return clamp(row, 0, rowCount() - 1);
    }

    /**
     * Строки на экране. Наследник может спрятать строки текста (свернуть блок); тогда строк экрана меньше, чем строк
     * текста, и все расчёты высоты, прокрутки и навигации идут по ним.
     *
     * @return число строк экрана, не меньше 1
     */
    protected int rowCount() {
        return displayLineCount();
    }

    /**
     * @param line строка текста с нуля
     * @return строка экрана, на которой она видна; у спрятанной — строка, за которой она спрятана
     */
    protected int rowOfLine(int line) {
        return line;
    }

    /**
     * @param row строка экрана с нуля
     * @return строка текста, которая на ней видна
     */
    protected int lineOfRow(int row) {
        return row;
    }

    /**
     * @param line строка текста с нуля
     * @return {@code true}, если строка спрятана и не рисуется
     */
    protected final boolean lineHidden(int line) {
        return lineOfRow(rowOfLine(line)) != line;
    }

    protected String displayText() {
        return text().isEmpty() ? placeholder : text();
    }

    protected boolean isShowingPlaceholder() {
        return text().isEmpty() && !placeholder.isEmpty();
    }

    protected float leftTextPadding() {
        return TEXT_PADDING;
    }

    protected float rightTextPadding() {
        return TEXT_PADDING;
    }

    protected float topTextPadding() {
        return TEXT_PADDING;
    }

    protected float bottomTextPadding() {
        return TEXT_PADDING;
    }

    protected float textViewportX() {
        return layoutBounds().x() + leftTextPadding();
    }

    protected float textViewportY() {
        return layoutBounds().y() + topTextPadding();
    }

    protected float textViewportWidth() {
        return Math.max(0.0f, layoutBounds().width() - leftTextPadding() - rightTextPadding() - scrollbarLane());
    }

    protected float textViewportHeight() {
        return Math.max(0.0f, layoutBounds().height() - topTextPadding() - bottomTextPadding() - scrollbarLane());
    }

    protected void copySelection() {
        UIContext context = uiContext();
        if (context != null && hasSelection()) {
            context.clipboard().setText(selectedText());
        }
    }

    protected void cutSelection() {
        copySelection();
        if (!canMutateText()) return;
        edit(TextHistory.EditKind.OTHER, this::deleteSelectionNow);
    }

    private void deleteSelectionNow() {
        if (editor.deleteSelectionIfNeeded()) {
            resetDesiredCursorX();
            requestCursorFollow();
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    protected String sanitizeTextInput(String text) {
        return normalizeEditableText(text);
    }

    /**
     * Приводит кэш строк в соответствие с текстом. Вызов с контекстом рендера запоминает его backend для
     * измерения глифов; смена backend'а перестраивает кэш целиком. Вызов с {@code null} использует последний
     * известный контекст.
     *
     * @param context контекст рендера или {@code null}
     */
    protected void updateLineMetrics(RenderContext context) {
        if (context != null) {
            Object source = context.backend();
            metricsContext = context;
            if (source != measuredMetricsSource) {
                measuredMetricsSource = source;
                clearLineMetrics();
            }
        }
        if (metricsValid) return;
        rebuildLineMetrics();
    }

    /**
     * Сбрасывает кэш строк и ширин глифов; следующий доступ перестроит его целиком.
     */
    protected void clearLineMetrics() {
        metricsValid = false;
        glyphWidths.clear();
    }

    private void ensureLineMetrics() {
        if (!metricsValid) rebuildLineMetrics();
    }

    private void rebuildLineMetrics() {
        String display = displayText();
        usingOwnLines = display != text();
        if (usingOwnLines) {
            ownDisplayText = display == null ? "" : display;
            ownLines.reset(ownDisplayText);
        } else {
            ownDisplayText = "";
            ownLines.reset("");
        }
        TextLineIndex lines = displayLines();
        String value = displayString();
        int count = lines.lineCount();
        lineLayouts.clear();
        lineLayouts.ensureCapacity(count);
        float maxWidth = 0.0f;
        for (int line = 0; line < count; line++) {
            LineLayout layout = new LineLayout(measureRange(value, lines.lineStart(line), lines.lineEnd(line)));
            maxWidth = Math.max(maxWidth, layout.width);
            lineLayouts.add(layout);
        }
        measuredTextWidth = maxWidth;
        metricsValid = true;
        horizontalScrollPixels = clamp(horizontalScrollPixels, 0.0f, maxScrollX());
        verticalScrollPixels = clamp(verticalScrollPixels, 0.0f, maxScrollY());
    }

    /**
     * Обновляет кэш строк после правки модели: заменяет только затронутые строки.
     */
    private void applyEdit(TextChange change) {
        if (metricsValid) {
            TextLineIndex.LineSplice splice = change.lines();
            int linesAfter = editor.lines().lineCount();
            boolean displayIsText = displayText() == text();
            if (usingOwnLines || !displayIsText
                    || lineLayouts.size() != linesAfter - splice.newLineCount() + splice.oldLineCount()) {
                metricsValid = false;
            } else {
                spliceLineLayouts(splice);
            }
        }
        if (!applyingHistory) {
            // Правка вне действия пользователя (программная замена текста): старые записи больше не совпадают с текстом.
            if (editDepth > 0) {
                history.record(change);
            } else {
                history.clear();
            }
        }
        textEdited(change);
    }

    private void spliceLineLayouts(TextLineIndex.LineSplice splice) {
        int first = splice.firstLine();
        boolean widestRemoved = false;
        for (int line = first, end = first + splice.oldLineCount(); line < end; line++) {
            if (lineLayouts.get(line).width >= measuredTextWidth) widestRemoved = true;
        }
        lineLayouts.subList(first, first + splice.oldLineCount()).clear();
        TextLineIndex lines = editor.lines();
        String value = text();
        LineLayout[] added = new LineLayout[splice.newLineCount()];
        float addedWidth = 0.0f;
        for (int i = 0; i < added.length; i++) {
            int line = first + i;
            added[i] = new LineLayout(measureRange(value, lines.lineStart(line), lines.lineEnd(line)));
            addedWidth = Math.max(addedWidth, added[i].width);
        }
        lineLayouts.addAll(first, Arrays.asList(added));
        if (widestRemoved) {
            float maxWidth = 0.0f;
            for (int i = 0, size = lineLayouts.size(); i < size; i++) {
                maxWidth = Math.max(maxWidth, lineLayouts.get(i).width);
            }
            measuredTextWidth = maxWidth;
        } else {
            measuredTextWidth = Math.max(measuredTextWidth, addedWidth);
        }
        horizontalScrollPixels = clamp(horizontalScrollPixels, 0.0f, maxScrollX());
        verticalScrollPixels = clamp(verticalScrollPixels, 0.0f, maxScrollY());
    }

    /**
     * Вызывается после каждой правки модели, когда кэш строк уже обновлён. Наследники обновляют здесь
     * собственные построчные кэши.
     *
     * @param change применённая правка
     */
    protected void textEdited(TextChange change) {
    }

    private float measureRange(String value, int start, int end) {
        float width = 0.0f;
        for (int i = start; i < end; ) {
            int codePoint = value.codePointAt(i);
            width += glyphWidth(codePoint);
            i += Character.charCount(codePoint);
        }
        return width;
    }

    /**
     * @return ширина табуляции в пробелах
     */
    protected int tabColumns() {
        return 4;
    }

    /**
     * Шрифты не знают ширины табуляции, поэтому рисуется она пробелами.
     *
     * @param text часть строки
     * @return она же с пробелами вместо табуляций
     */
    protected final String drawnText(String text) {
        return text.indexOf('\t') < 0 ? text : text.replace("\t", " ".repeat(tabColumns()));
    }

    private float glyphWidth(int codePoint) {
        if (codePoint == '\t') return glyphWidth(' ') * tabColumns();
        float cached = glyphWidths.get(codePoint);
        if (!Float.isNaN(cached)) return cached;
        float width = TextEngine.measureLineWidth(metricsContext, richText(new String(Character.toChars(codePoint))));
        glyphWidths.put(codePoint, width);
        return width;
    }

    private TextLineIndex displayLines() {
        return usingOwnLines ? ownLines : editor.lines();
    }

    private String displayString() {
        return usingOwnLines ? ownDisplayText : text();
    }

    /**
     * @return число отображаемых строк (строк текста или placeholder'а), не меньше 1
     */
    protected int displayLineCount() {
        ensureLineMetrics();
        return lineLayouts.size();
    }

    /**
     * @param index смещение в отображаемом тексте
     * @return номер отображаемой строки с нуля
     */
    protected int displayLineOf(int index) {
        ensureLineMetrics();
        return displayLines().lineOf(index);
    }

    private int lineStartOf(int line) {
        return displayLines().lineStart(line);
    }

    private int lineEndOf(int line) {
        return displayLines().lineEnd(line);
    }

    private int lineLength(int line) {
        return lineEndOf(line) - lineStartOf(line);
    }

    /**
     * Ширина начала строки до {@code localIndex} символов.
     *
     * @param line       номер отображаемой строки с нуля
     * @param localIndex смещение от начала строки в char; приводится к длине строки
     * @return ширина в UI-пикселях
     */
    protected float prefixWidth(int line, int localIndex) {
        ensureLineMetrics();
        int clampedLine = clamp(line, 0, lineLayouts.size() - 1);
        float[] prefix = prefixWidths(clampedLine);
        return prefix[clamp(localIndex, 0, prefix.length - 1)];
    }

    private float[] prefixWidths(int line) {
        LineLayout layout = lineLayouts.get(line);
        if (layout.prefixWidths != null) return layout.prefixWidths;
        String value = displayString();
        int start = lineStartOf(line);
        int end = lineEndOf(line);
        float[] prefix = new float[end - start + 1];
        float width = 0.0f;
        for (int i = start; i < end; ) {
            int codePoint = value.codePointAt(i);
            int next = i + Character.charCount(codePoint);
            width += glyphWidth(codePoint);
            for (int fill = i + 1; fill <= next; fill++) {
                prefix[fill - start] = width;
            }
            i = next;
        }
        layout.prefixWidths = prefix;
        return prefix;
    }

    /**
     * @param line номер отображаемой строки с нуля
     * @return текст строки без перевода строки
     */
    protected String lineText(int line) {
        ensureLineMetrics();
        LineLayout layout = lineLayouts.get(clamp(line, 0, lineLayouts.size() - 1));
        if (layout.text == null) {
            layout.text = displayString().substring(lineStartOf(line), lineEndOf(line));
        }
        return layout.text;
    }

    /**
     * @param line номер отображаемой строки с нуля
     * @return строка в виде {@link RichText} шрифта поля
     */
    protected RichText lineRichText(int line) {
        ensureLineMetrics();
        LineLayout layout = lineLayouts.get(clamp(line, 0, lineLayouts.size() - 1));
        if (layout.richText == null) {
            layout.richText = richText(drawnText(lineText(line)));
        }
        return layout.richText;
    }

    protected void ensureCursorVisible() {
        if (isShowingPlaceholder() || text().isEmpty()) {
            horizontalScrollPixels = 0.0f;
            verticalScrollPixels = 0.0f;
            return;
        }
        int line = displayLineOf(cursorIndex());
        float lineHeight = effectiveLineHeight();
        float caretX = prefixWidth(line, cursorIndex() - lineStartOf(line));
        float viewportWidth = textViewportWidth();
        if (viewportWidth <= 0.0f || measuredTextWidth <= viewportWidth) {
            horizontalScrollPixels = 0.0f;
        } else if (caretX - horizontalScrollPixels > viewportWidth) {
            horizontalScrollPixels = caretX - viewportWidth + 1.0f;
        } else if (caretX - horizontalScrollPixels < 0.0f) {
            horizontalScrollPixels = caretX;
        }

        float lineTop = rowOfLine(line) * lineHeight;
        float lineBottom = lineTop + lineHeight;
        float viewportHeight = textViewportHeight();
        if (viewportHeight <= 0.0f || contentHeight() <= viewportHeight) {
            verticalScrollPixels = 0.0f;
        } else if (lineBottom - verticalScrollPixels > viewportHeight) {
            verticalScrollPixels = lineBottom - viewportHeight;
        } else if (lineTop - verticalScrollPixels < 0.0f) {
            verticalScrollPixels = lineTop;
        }

        horizontalScrollPixels = clamp(horizontalScrollPixels, 0.0f, maxScrollX());
        verticalScrollPixels = clamp(verticalScrollPixels, 0.0f, maxScrollY());
    }

    /**
     * @return контекст последнего кадра, по которому меряется текст, или {@code null} до первого кадра
     */
    protected final RenderContext metricsContext() {
        return metricsContext;
    }

    protected int indexAtLocal(float localX, float localY) {
        updateLineMetrics(null);
        float lineHeight = effectiveLineHeight();
        int row = (int) Math.floor((localY - topTextPadding() + verticalScrollPixels) / Math.max(1.0f, lineHeight));
        int lineIndex = lineOfRow(clamp(row, 0, rowCount() - 1));
        float x = Math.max(0.0f, localX - leftTextPadding() + horizontalScrollPixels);
        return indexAtLineX(lineIndex, x);
    }

    /**
     * Полоса тонкая, поэтому нажимается вся область от неё до края поля и немного со стороны текста.
     */
    private ScrollDragAxis hitScrollBar(float localX, float localY) {
        updateLineMetrics(null);
        if (verticalScrollbarVisible()
                && localX >= verticalScrollbarLocalX() - (overlayScrollBars ? 0.0f : SCROLLBAR_GROWTH)
                && localX <= layoutBounds().width()
                && localY >= 0.0f
                && localY <= topTextPadding() + textViewportHeight()) {
            return ScrollDragAxis.VERTICAL;
        }
        if (horizontalScrollbarVisible()
                && localX >= leftTextPadding()
                && localX <= leftTextPadding() + textViewportWidth()
                && localY >= horizontalScrollbarLocalY() - (overlayScrollBars ? 0.0f : SCROLLBAR_GROWTH)
                && localY <= layoutBounds().height()) {
            return ScrollDragAxis.HORIZONTAL;
        }
        return ScrollDragAxis.NONE;
    }

    private void beginScrollBarDrag(PointerEvent pointer, ScrollDragAxis axis) {
        UIContext context = uiContext();
        if (context != null) {
            context.focusManager().requestFocus(this);
            context.capturePointer(pointer.pointerId(), this);
        } else {
            setFocused(true);
        }
        selectingWithPointer = false;
        draggingScrollAxis = axis;
        scrollDragPointerOffsetPixels = scrollBarPointerOffset(axis,
                localXFromRoot(pointer.rootX()),
                localYFromRoot(pointer.rootY()));
        updateScrollBarDrag(pointer.rootX(), pointer.rootY());
    }

    private void updateScrollBarDrag(float rootX, float rootY) {
        updateLineMetrics(null);
        if (draggingScrollAxis == ScrollDragAxis.VERTICAL) {
            float maxY = maxScrollY();
            if (maxY <= 0.0f) return;
            float travel = Math.max(1.0f, textViewportHeight() - verticalScrollbarThumbHeight());
            float thumbTop = localYFromRoot(rootY) - topTextPadding() - scrollDragPointerOffsetPixels;
            scrollTo(horizontalScrollPixels, maxY * clamp(thumbTop / travel, 0.0f, 1.0f));
        } else if (draggingScrollAxis == ScrollDragAxis.HORIZONTAL) {
            float maxX = maxScrollX();
            if (maxX <= 0.0f) return;
            float travel = Math.max(1.0f, textViewportWidth() - horizontalScrollbarThumbWidth());
            float thumbLeft = localXFromRoot(rootX) - leftTextPadding() - scrollDragPointerOffsetPixels;
            scrollTo(maxX * clamp(thumbLeft / travel, 0.0f, 1.0f), verticalScrollPixels);
        }
    }

    private float scrollBarPointerOffset(ScrollDragAxis axis, float localX, float localY) {
        if (axis == ScrollDragAxis.VERTICAL) {
            float thumbY = verticalScrollbarThumbLocalY();
            float thumbHeight = verticalScrollbarThumbHeight();
            if (localY >= thumbY && localY <= thumbY + thumbHeight) {
                return localY - thumbY;
            }
            return thumbHeight * 0.5f;
        }
        if (axis == ScrollDragAxis.HORIZONTAL) {
            float thumbX = horizontalScrollbarThumbLocalX();
            float thumbWidth = horizontalScrollbarThumbWidth();
            if (localX >= thumbX && localX <= thumbX + thumbWidth) {
                return localX - thumbX;
            }
            return thumbWidth * 0.5f;
        }
        return 0.0f;
    }

    private boolean verticalScrollbarVisible() {
        return maxScrollY() > 0.0f && textViewportHeight() > 0.0f;
    }

    private boolean horizontalScrollbarVisible() {
        return maxScrollX() > 0.0f && textViewportWidth() > 0.0f;
    }

    private float verticalScrollbarLocalX() {
        return leftTextPadding() + Math.max(0.0f, textViewportWidth() + scrollbarLane() - SCROLLBAR_SIZE);
    }

    private float horizontalScrollbarLocalY() {
        return topTextPadding() + Math.max(0.0f, textViewportHeight() + scrollbarLane() - SCROLLBAR_SIZE);
    }

    private float verticalScrollbarThumbHeight() {
        float viewportHeight = textViewportHeight();
        if (viewportHeight <= 0.0f) return 0.0f;
        float contentHeight = contentHeight();
        float proportionalHeight = viewportHeight * Math.min(1.0f, viewportHeight / Math.max(viewportHeight, contentHeight));
        return Math.min(viewportHeight, Math.max(SCROLLBAR_MIN_THUMB, proportionalHeight));
    }

    private float verticalScrollbarThumbLocalY() {
        float maxY = maxScrollY();
        float travel = Math.max(1.0f, textViewportHeight() - verticalScrollbarThumbHeight());
        return topTextPadding() + travel * (maxY <= 0.0f ? 0.0f : Math.min(1.0f, verticalScrollPixels / maxY));
    }

    private float horizontalScrollbarThumbWidth() {
        float viewportWidth = textViewportWidth();
        if (viewportWidth <= 0.0f) return 0.0f;
        float proportionalWidth = viewportWidth * Math.min(1.0f, viewportWidth / Math.max(viewportWidth, measuredTextWidth));
        return Math.min(viewportWidth, Math.max(SCROLLBAR_MIN_THUMB, proportionalWidth));
    }

    private float horizontalScrollbarThumbLocalX() {
        float maxX = maxScrollX();
        float travel = Math.max(1.0f, textViewportWidth() - horizontalScrollbarThumbWidth());
        return leftTextPadding() + travel * (maxX <= 0.0f ? 0.0f : Math.min(1.0f, horizontalScrollPixels / maxX));
    }

    private float localXFromRoot(float rootX) {
        return rootX - layoutBounds().x();
    }

    private float localYFromRoot(float rootY) {
        return rootY - layoutBounds().y();
    }

    private int indexAtLineX(int line, float x) {
        int start = lineStartOf(line);
        int end = lineEndOf(line);
        if (end <= start) return start;
        String value = displayString();
        float[] prefix = prefixWidths(line);
        for (int index = start; index < end; ) {
            int next = index + Character.charCount(value.codePointAt(index));
            float midpoint = (prefix[index - start] + prefix[Math.min(next, end) - start]) * 0.5f;
            if (x < midpoint) return index;
            index = next;
        }
        return end;
    }

    protected void moveCursor(int cursorIndex, boolean extendSelection) {
        moveCursor(cursorIndex, extendSelection, false);
    }

    protected void moveCursor(int cursorIndex, boolean extendSelection, int selectionAnchor) {
        history.seal();
        boolean changed = extendSelection
                ? editor.select(selectionAnchor, cursorIndex)
                : editor.moveCursor(cursorIndex, false);
        if (changed) {
            resetDesiredCursorX();
            requestCursorFollow();
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    protected void moveCursor(int cursorIndex, boolean extendSelection, boolean keepDesiredCursorX) {
        history.seal();
        if (editor.moveCursor(cursorIndex, extendSelection)) {
            if (!keepDesiredCursorX) resetDesiredCursorX();
            requestCursorFollow();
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

    protected boolean handleKey(int keyCode, int modifiers) {
        if (editorCommands.commandForKey(keyCode, modifiers).isPresent()) {
            editorCommands.handleKey(keyCode, modifiers);
            return true;
        }
        if (KeyModifiers.has(modifiers, KeyModifiers.CONTROL)) {
            return handleControlKey(keyCode, modifiers);
        }

        boolean extendSelection = KeyModifiers.has(modifiers, KeyModifiers.SHIFT);
        return switch (keyCode) {
            case KeyCodes.BACKSPACE -> {
                if (canMutateText()) backspace();
                yield true;
            }
            case KeyCodes.DELETE -> {
                if (canMutateText()) delete();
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
                moveCursor(smartHomeIndex(cursorIndex()), extendSelection);
                yield true;
            }
            case KeyCodes.END -> {
                moveCursor(lineEndOf(displayLineOf(cursorIndex())), extendSelection);
                yield true;
            }
            case KeyCodes.UP -> {
                moveVertical(-1, extendSelection);
                yield true;
            }
            case KeyCodes.DOWN -> {
                moveVertical(1, extendSelection);
                yield true;
            }
            case KeyCodes.PAGE_UP -> {
                moveVertical(-pageLineDelta(), extendSelection);
                yield true;
            }
            case KeyCodes.PAGE_DOWN -> {
                moveVertical(pageLineDelta(), extendSelection);
                yield true;
            }
            case KeyCodes.ENTER, KeyCodes.KEYPAD_ENTER -> {
                edit(TextHistory.EditKind.OTHER, this::insertNewline);
                yield true;
            }
            case KeyCodes.TAB -> {
                edit(TextHistory.EditKind.OTHER, () -> handleTabKey(modifiers));
                yield true;
            }
            case KeyCodes.ESCAPE -> {
                UIContext context = uiContext();
                if (context != null) {
                    context.focusManager().clearFocus();
                } else {
                    setFocused(false);
                }
                yield true;
            }
            default -> !KeyCodes.isFunctionKey(keyCode);
        };
    }

    protected boolean handleControlKey(int keyCode, int modifiers) {
        boolean extendSelection = KeyModifiers.has(modifiers, KeyModifiers.SHIFT);
        return switch (keyCode) {
            case KeyCodes.BACKSPACE -> {
                if (canMutateText()) backspaceWord();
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
                if (canMutateText()) cutSelection();
                yield true;
            }
            case KeyCodes.V -> {
                if (canMutateText()) pasteClipboard();
                yield true;
            }
            case KeyCodes.DELETE -> {
                if (canMutateText()) deleteWord();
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
            default -> !KeyCodes.isFunctionKey(keyCode);
        };
    }

    protected void moveVertical(int lineDelta, boolean extendSelection) {
        updateLineMetrics(null);
        int current = displayLineOf(cursorIndex());
        if (!Float.isFinite(desiredCursorXPixels)) {
            desiredCursorXPixels = prefixWidth(current, cursorIndex() - lineStartOf(current));
        }
        int targetLineIndex = lineOfRow(clamp(rowOfLine(current) + lineDelta, 0, rowCount() - 1));
        int targetIndex = indexAtLineX(targetLineIndex, desiredCursorXPixels);
        moveCursor(targetIndex, extendSelection, true);
    }

    private int pageLineDelta() {
        return Math.max(1, (int) Math.floor(textViewportHeight() / Math.max(1.0f, effectiveLineHeight())));
    }

    protected void insertCodePoint(int codePoint) {
        if (!canMutateText()) return;
        if (codePoint == '\r' || codePoint == '\n') {
            edit(TextHistory.EditKind.OTHER, this::insertNewline);
            return;
        }
        if (codePoint == '\t') {
            edit(TextHistory.EditKind.OTHER, () -> handleTabKey(0));
            return;
        }
        if (!Character.isValidCodePoint(codePoint) || !TextEditorModel.isPrintable(codePoint)) return;
        edit(TextHistory.EditKind.TYPING, () -> typeText(new String(Character.toChars(codePoint))));
    }

    /**
     * Вставляет набранный символ. Наследники переопределяют метод для автозакрытия скобок и кавычек.
     *
     * @param typed набранный символ
     */
    protected void typeText(String typed) {
        insertText(typed);
    }

    /**
     * Вставляет перевод строки. Наследники переопределяют метод для автоотступа.
     */
    protected void insertNewline() {
        insertText("\n");
    }

    protected void handleTabKey(int modifiers) {
        if (canMutateText()) insertText("\t");
    }

    protected void insertText(String text) {
        edit(TextHistory.EditKind.OTHER, () -> {
            if (editor.insertText(sanitizeTextInput(text))) afterTextMutation();
        });
    }

    /**
     * Заменяет диапазон текста одной правкой и ставит каретку после вставки.
     *
     * @param start начало диапазона
     * @param end   конец диапазона
     * @param text  новый текст
     */
    protected void replaceRange(int start, int end, String text) {
        edit(TextHistory.EditKind.OTHER, () -> {
            if (editor.replace(start, end, sanitizeTextInput(text))) afterTextMutation();
        });
    }

    protected void backspace() {
        edit(TextHistory.EditKind.DELETE, () -> {
            if (editor.backspace()) afterTextMutation();
        });
    }

    protected void backspaceWord() {
        edit(TextHistory.EditKind.DELETE, () -> {
            if (editor.backspaceWord()) afterTextMutation();
        });
    }

    protected void delete() {
        edit(TextHistory.EditKind.DELETE, () -> {
            if (editor.delete()) afterTextMutation();
        });
    }

    protected void deleteWord() {
        edit(TextHistory.EditKind.DELETE, () -> {
            if (editor.deleteWord()) afterTextMutation();
        });
    }

    protected void pasteClipboard() {
        UIContext context = uiContext();
        if (context == null) return;
        String clipboard = context.clipboard().getText();
        if (clipboard == null || clipboard.isEmpty()) return;
        edit(TextHistory.EditKind.OTHER, () -> insertText(clipboard));
    }

    private void afterTextMutation() {
        resetDesiredCursorX();
        requestCursorFollow();
        invalidate(InvalidationFlags.VISUAL);
    }

    /**
     * Выполняет действие пользователя как одну запись истории. Вложенные вызовы попадают в запись внешнего
     * действия. В режиме только для чтения действие не выполняется.
     *
     * @param kind   вид действия
     * @param action правки текста
     * @return {@code false}, если текст нельзя менять
     */
    protected final boolean edit(TextHistory.EditKind kind, Runnable action) {
        if (!canMutateText()) return false;
        if (editDepth > 0) {
            action.run();
            return true;
        }
        history.begin(kind, selectionAnchorOrCursor(), cursorIndex());
        editDepth++;
        try {
            action.run();
        } finally {
            editDepth--;
            history.end(selectionAnchorOrCursor(), cursorIndex());
        }
        return true;
    }

    private int selectionAnchorOrCursor() {
        return editor.hasSelection() ? editor.selectionAnchor() : cursorIndex();
    }

    /**
     * @return история правок поля
     */
    public TextHistory history() {
        return history;
    }

    /**
     * Команды поля и их сочетания клавиш. Сочетание можно переназначить через {@link CommandManager#bind}.
     *
     * @return команды поля
     */
    public CommandManager editorCommands() {
        return editorCommands;
    }

    public boolean canUndo() {
        return canMutateText() && history.canUndo();
    }

    public boolean canRedo() {
        return canMutateText() && history.canRedo();
    }

    /**
     * Отменяет последнее действие и восстанавливает выделение до него.
     *
     * @return {@code true}, если было что отменять
     */
    public boolean undo() {
        if (!canMutateText()) return false;
        TextHistory.Group group = history.popUndo();
        if (group == null) return false;
        List<TextHistory.Edit> edits = group.edits();
        applyHistory(() -> {
            for (int i = edits.size() - 1; i >= 0; i--) {
                TextHistory.Edit edit = edits.get(i);
                editor.replace(edit.offset(), edit.offset() + edit.inserted().length(), edit.removed());
            }
        });
        restoreSelection(group.anchorBefore(), group.focusBefore());
        return true;
    }

    /**
     * Повторяет отменённое действие и восстанавливает выделение после него.
     *
     * @return {@code true}, если было что повторять
     */
    public boolean redo() {
        if (!canMutateText()) return false;
        TextHistory.Group group = history.popRedo();
        if (group == null) return false;
        List<TextHistory.Edit> edits = group.edits();
        applyHistory(() -> {
            for (TextHistory.Edit edit : edits) {
                editor.replace(edit.offset(), edit.offset() + edit.removed().length(), edit.inserted());
            }
        });
        restoreSelection(group.anchorAfter(), group.focusAfter());
        return true;
    }

    private void applyHistory(Runnable action) {
        applyingHistory = true;
        try {
            action.run();
        } finally {
            applyingHistory = false;
        }
    }

    private void restoreSelection(int anchor, int focus) {
        if (anchor == focus) {
            editor.cursorIndex(focus);
        } else {
            editor.select(anchor, focus);
        }
        afterTextMutation();
    }

    /**
     * Позиция «умного» Home: первый непробельный символ строки, а если каретка уже там — начало строки.
     *
     * @param index текущая позиция
     * @return позиция после Home
     */
    protected int smartHomeIndex(int index) {
        int line = displayLineOf(index);
        int start = lineStartOf(line);
        int end = lineEndOf(line);
        String value = displayString();
        int indentEnd = start;
        while (indentEnd < end && (value.charAt(indentEnd) == ' ' || value.charAt(indentEnd) == '\t')) indentEnd++;
        return index == indentEnd ? start : indentEnd;
    }

    /**
     * Диапазон слова под позицией: буквы и цифры, пробельный промежуток или один знак.
     *
     * @param index позиция в тексте
     * @return {@code [начало, конец)}
     */
    protected int[] wordRangeAt(int index) {
        String value = text();
        int length = value.length();
        if (length == 0) return new int[]{0, 0};
        int position = TextEditorModel.clampToCodePointBoundary(value, Math.min(index, length));
        // За концом строки берём символ слева от каретки.
        if (position == length || value.charAt(position) == '\n') {
            if (position == 0 || value.charAt(position - 1) == '\n') return new int[]{position, position};
            position = value.offsetByCodePoints(position, -1);
        }
        int kind = charClass(value.codePointAt(position));
        int start = position;
        while (start > 0) {
            int previous = value.offsetByCodePoints(start, -1);
            int codePoint = value.codePointAt(previous);
            if (codePoint == '\n' || charClass(codePoint) != kind || kind == 2) break;
            start = previous;
        }
        int end = position + Character.charCount(value.codePointAt(position));
        while (end < length && kind != 2) {
            int codePoint = value.codePointAt(end);
            if (codePoint == '\n' || charClass(codePoint) != kind) break;
            end += Character.charCount(codePoint);
        }
        return new int[]{start, end};
    }

    private static int charClass(int codePoint) {
        if (Character.isLetterOrDigit(codePoint) || codePoint == '_') return 0;
        if (codePoint == ' ' || codePoint == '\t') return 1;
        return 2;
    }

    /**
     * Диапазон строки под позицией вместе с её переводом строки.
     *
     * @param index позиция в тексте
     * @return {@code [начало, конец)}
     */
    protected int[] lineRangeAt(int index) {
        TextLineIndex lines = editor.lines();
        int line = lines.lineOf(index);
        int end = line + 1 < lines.lineCount() ? lines.lineStart(line + 1) : lines.lineEnd(line);
        return new int[]{lines.lineStart(line), end};
    }

    private void extendPointerSelection() {
        int index = indexAtLocal(lastPointerLocalX, lastPointerLocalY);
        if (pointerSelectionMode == SELECT_CHARS || isShowingPlaceholder()) {
            moveCursor(index, true, pointerSelectionAnchor);
            return;
        }
        int[] range = pointerSelectionMode == SELECT_WORDS ? wordRangeAt(index) : lineRangeAt(index);
        if (range[0] < pointerSelectionAnchor) {
            moveCursor(range[0], true, pointerSelectionAnchorEnd);
        } else {
            moveCursor(Math.max(range[1], pointerSelectionAnchorEnd), true, pointerSelectionAnchor);
        }
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        float delta = frame == null ? 1.0f / 60.0f : frame.deltaSeconds();
        if (!Float.isFinite(delta) || delta <= 0.0f) delta = 1.0f / 60.0f;
        if (selectingWithPointer) autoScrollSelection(delta);
        if (!focused) return;
        caretTime += delta;
        // Мигание 50/50: перерисовка только на смене фазы.
        boolean visible = (caretTime % CARET_BLINK_PERIOD_SECONDS) < CARET_BLINK_PERIOD_SECONDS * 0.5f;
        if (visible != caretVisible) {
            caretVisible = visible;
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    /**
     * Прокручивает поле, пока указатель при выделении находится за краем области текста.
     */
    private void autoScrollSelection(float delta) {
        float left = leftTextPadding();
        float top = topTextPadding();
        float right = left + textViewportWidth();
        float bottom = top + textViewportHeight();
        float dx = lastPointerLocalX < left ? lastPointerLocalX - left
                : lastPointerLocalX > right ? lastPointerLocalX - right : 0.0f;
        float dy = lastPointerLocalY < top ? lastPointerLocalY - top
                : lastPointerLocalY > bottom ? lastPointerLocalY - bottom : 0.0f;
        if (dx == 0.0f && dy == 0.0f) return;
        scrollBy(dx * AUTO_SCROLL_SPEED * delta, dy * AUTO_SCROLL_SPEED * delta);
        extendPointerSelection();
    }

    /**
     * @return {@code true}, если каретка в текущей фазе мигания видна
     */
    public boolean caretVisible() {
        return caretVisible;
    }

    protected float textIndexX(int index) {
        int line = displayLineOf(index);
        int clamped = TextEditorModel.clampToCodePointBoundary(displayString(), index);
        return textViewportX() + prefixWidth(line, clamped - lineStartOf(line)) - horizontalScrollPixels;
    }

    protected float textIndexY(int index) {
        return textViewportY() + rowOfLine(displayLineOf(index)) * effectiveLineHeight() - verticalScrollPixels;
    }

    protected float textRangeWidth(int startIndex, int endIndex) {
        int line = displayLineOf(startIndex);
        String value = displayString();
        int start = TextEditorModel.clampToCodePointBoundary(value, startIndex);
        int end = TextEditorModel.clampToCodePointBoundary(value, endIndex);
        if (end < start) {
            int swap = start;
            start = end;
            end = swap;
        }
        int lineStart = lineStartOf(line);
        end = Math.min(end, lineEndOf(line));
        return Math.max(0.0f, prefixWidth(line, end - lineStart) - prefixWidth(line, start - lineStart));
    }

    protected int lineStartIndex(int oneBasedLine) {
        ensureLineMetrics();
        return lineStartOf(oneBasedLine - 1);
    }

    protected int lineEndIndex(int oneBasedLine) {
        ensureLineMetrics();
        return lineEndOf(oneBasedLine - 1);
    }

    protected int lineColumnToIndex(int oneBasedLine, int oneBasedColumn) {
        ensureLineMetrics();
        int start = lineStartOf(oneBasedLine - 1);
        int end = lineEndOf(oneBasedLine - 1);
        String value = displayString();
        int remainingColumns = Math.max(0, oneBasedColumn - 1);
        int index = start;
        while (index < end && remainingColumns > 0) {
            index += Character.charCount(value.codePointAt(index));
            remainingColumns--;
        }
        return Math.min(index, end);
    }

    protected float lineColumnX(int oneBasedLine, int oneBasedColumn) {
        return textIndexX(lineColumnToIndex(oneBasedLine, oneBasedColumn));
    }

    protected void requestCursorFollow() {
        followCaretRequested = true;
        caretTime = 0.0f;
        caretVisible = true;
    }

    protected float contentHeight() {
        return rowCount() * effectiveLineHeight();
    }

    protected float maxScrollX() {
        return Math.max(0.0f, measuredTextWidth - textViewportWidth());
    }

    protected float maxScrollY() {
        return Math.max(0.0f, contentHeight() - textViewportHeight());
    }

    protected RichText richText(String text) {
        return RichText.of(text, font, pixelSize);
    }

    private void setFocused(boolean focused) {
        if (this.focused == focused) return;
        this.focused = focused;
        applyTheme();
        invalidate(InvalidationFlags.VISUAL);
    }

    protected void resetDesiredCursorX() {
        desiredCursorXPixels = Float.NaN;
    }

    private static String normalizeEditableText(String text) {
        if (text == null || text.isEmpty()) return "";
        String normalizedBreaks = text.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder builder = new StringBuilder(normalizedBreaks.length());
        normalizedBreaks.codePoints()
                .filter(codePoint -> codePoint == '\n' || codePoint == '\t' || TextEditorModel.isPrintable(codePoint))
                .forEach(builder::appendCodePoint);
        return builder.toString();
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private enum ScrollDragAxis {
        NONE,
        HORIZONTAL,
        VERTICAL
    }

    /**
     * Кэш одной строки: ширина всегда, остальное лениво.
     */
    private static final class LineLayout {
        final float width;
        float[] prefixWidths;
        String text;
        RichText richText;

        LineLayout(float width) {
            this.width = width;
        }
    }

    /**
     * Ширины глифов текущего шрифта и backend'а: массив для частых символов, таблица для остальных.
     */
    private static final class GlyphWidths {
        private static final int DIRECT = 256;
        private final float[] direct = new float[DIRECT];
        private final HashMap<Integer, Float> other = new HashMap<>();

        GlyphWidths() {
            clear();
        }

        void clear() {
            Arrays.fill(direct, Float.NaN);
            other.clear();
        }

        float get(int codePoint) {
            if (codePoint >= 0 && codePoint < DIRECT) return direct[codePoint];
            Float width = other.get(codePoint);
            return width == null ? Float.NaN : width;
        }

        void put(int codePoint, float width) {
            if (codePoint >= 0 && codePoint < DIRECT) {
                direct[codePoint] = width;
            } else {
                other.put(codePoint, width);
            }
        }
    }
}
