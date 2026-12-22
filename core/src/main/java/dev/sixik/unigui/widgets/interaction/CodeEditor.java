package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.backend.UniGuiLogger;
import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.editor.KeyBinding;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.*;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.TextRun;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.ChildSlot;
import dev.sixik.unigui.widgets.IndexedParts;
import dev.sixik.unigui.widgets.PartValues;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Popup;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

import java.util.*;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntConsumer;

/**
 * Code-oriented multiline editor built on top of {@link TextArea}.
 */
@AiDoc(
        summary = "Rich code editor widget supporting syntax highlighting, diagnostics, line numbers, and autocompletion.",
        purpose = "Provides a complete text editing environment for source code, configuration files, and script authoring.",
        useWhen = {
                "Editing code or XML/JSON documents within the UI.",
                "In-game script editors, shader tweak panes, or configuration file viewing."
        },
        criticalRules = {
                "Integrates CodeTokenizer for lexical styling and CodeValidator for real-time error annotations.",
                "CompletionProvider handles popup suggestion list when typing."
        },
        related = {"XmlCodeEditor", "CodeTokenizer", "CodeValidator", "CompletionProvider", "TextArea"})
@WikiPage(
        title = "<key:code.editor.title>",
        slug = "code-editor",
        category = "<key:core.widgets.interaction.category>",
        summary = "<key:code.editor.summary>",
        order = 260)
@WikiSection(
        title = "<key:code.editor.section.overview.title>",
        markdown = "<key:code.editor.section.overview.body>",
        order = 10)
@WikiExample(
        title = "<key:code.editor.example.basic.title>",
        code = "<key:code.editor.example.basic.code>",
        order = 10)
@XamlWidget("CodeEditor")
public class CodeEditor extends TextArea implements IndexedParts.Preview {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.CODE_EDITOR;
    /**
     * Переключает строчный (или блочный) комментарий у выделенных строк. Ctrl+/.
     */
    public static final String COMMAND_TOGGLE_COMMENT = "code.toggleComment";
    /**
     * Дублирует выделенные строки ниже. Ctrl+Shift+D.
     */
    public static final String COMMAND_DUPLICATE_LINES = "code.duplicateLines";
    /**
     * Переносит выделенные строки вверх. Alt+Up.
     */
    public static final String COMMAND_MOVE_LINES_UP = "code.moveLinesUp";
    /**
     * Переносит выделенные строки вниз. Alt+Down.
     */
    public static final String COMMAND_MOVE_LINES_DOWN = "code.moveLinesDown";
    /**
     * Ставит каретку на следующую проблему и показывает её. F8.
     */
    public static final String COMMAND_NEXT_PROBLEM = "code.nextProblem";
    /**
     * Ставит каретку на предыдущую проблему и показывает её. Shift+F8.
     */
    public static final String COMMAND_PREVIOUS_PROBLEM = "code.previousProblem";
    /**
     * Предлагает исправления проблемы у каретки. Alt+Enter.
     */
    public static final String COMMAND_SHOW_ACTIONS = "code.showActions";
    /**
     * Открывает поиск в тексте. Ctrl+F.
     */
    public static final String COMMAND_FIND = "code.find";
    /**
     * Открывает поиск с заменой. Ctrl+H.
     */
    public static final String COMMAND_REPLACE = "code.replace";
    /**
     * Переходит к следующему совпадению. F3.
     */
    public static final String COMMAND_FIND_NEXT = "code.findNext";
    /**
     * Переходит к предыдущему совпадению. Shift+F3.
     */
    public static final String COMMAND_FIND_PREVIOUS = "code.findPrevious";
    /**
     * Сворачивает блок у каретки. Ctrl+Shift+[.
     */
    public static final String COMMAND_FOLD = "code.fold";
    /**
     * Открывает переход к строке. Ctrl+G.
     */
    public static final String COMMAND_GO_TO_LINE = "code.goToLine";
    /**
     * Разворачивает блок у каретки. Ctrl+Shift+].
     */
    public static final String COMMAND_UNFOLD = "code.unfold";
    /**
     * Сворачивает все блоки. Ctrl+Alt+[.
     */
    public static final String COMMAND_FOLD_ALL = "code.foldAll";
    private final CodeCompletionList completionList = new CodeCompletionList(this, this::acceptRow);
    /**
     * Разворачивает все блоки. Ctrl+Alt+].
     */
    public static final String COMMAND_UNFOLD_ALL = "code.unfoldAll";
    private final CodePopup completionPopup = new CodePopup(completionList);
    /**
     * Задержка автопроверки по умолчанию после последней правки, мс.
     */
    public static final int DEFAULT_VALIDATION_DELAY_MS = 300;
    private final CodeHintView hintView = new CodeHintView(this, this::applyAction);
    private static final float GUTTER_PADDING = 6.0f;
    private final CodePopup hintPopup = new CodePopup(hintView);
    private static final float GUTTER_MIN_WIDTH = 28.0f;
    private static final float GUTTER_MARK = 2.0f;
    private static final float DIAGNOSTIC_UNDERLINE_MIN_WIDTH = 4.0f;
    /**
     * Сколько указатель стоит на месте, прежде чем появится описание, с.
     */
    private static final float HOVER_DELAY = 0.45f;
    /**
     * За сколько секунд можно перевести указатель со слова в окно, чтобы оно не закрылось.
     */
    private static final float HOVER_GRACE = 0.3f;
    private static final int DEFAULT_MAX_VISIBLE_COMPLETIONS = 8;
    /**
     * Больше вхождений слова под кареткой не ищется.
     */
    private static final int OCCURRENCE_LIMIT = 5_000;
    /**
     * Белая заливка: цвет раскрашенной строки целиком задают её фрагменты (бэкенды умножают цвета).
     */
    private static final MutableColor WHITE = new MutableColor(1.0f, 1.0f, 1.0f, 1.0f);
    /**
     * Ширина колонки стрелок сворачивания в полосе номеров.
     */
    private static final float FOLD_COLUMN = 10.0f;
    /**
     * Сколько символов просматривать в каждую сторону при поиске парной скобки.
     */
    private static final int BRACKET_SCAN_LIMIT = 20_000;
    private static final UniGuiLogger LOG = UniGuiRuntime.logger(CodeEditor.class);
    private final StateColor lineNumberColor = new StateColor(this, 0.50f, 0.56f, 0.66f, 0.95f);
    private final StateColor gutterColor = new StateColor(this, 0.02f, 0.025f, 0.035f, 0.70f);
    private final MutableColor diagnosticRowColor = new MutableColor(0.95f, 0.18f, 0.18f, 0.16f);
    private final MutableColor errorColor = new MutableColor(1.0f, 0.25f, 0.25f, 0.92f);
    private final MutableColor warningColor = new MutableColor(1.0f, 0.72f, 0.20f, 0.90f);
    private final MutableColor infoColor = new MutableColor(0.32f, 0.68f, 1.0f, 0.85f);
    private final StateColor popupSelectionColor = new StateColor(this, 0.11f, 0.24f, 0.34f, 0.96f);
    /**
     * Самое серьёзное замечание каждой строки: им красятся строка и отметка у номера.
     */
    private final Map<Integer, Diagnostic> worstByLine = new HashMap<>();
    private final MutableColor searchPanelColor = new MutableColor(0.11f, 0.12f, 0.15f, 1.0f);
    private final MutableColor searchMatchColor = new MutableColor(0.90f, 0.70f, 0.24f, 0.30f);
    private final MutableColor currentMatchColor = new MutableColor(1.0f, 0.60f, 0.16f, 0.62f);
    private final MutableColor occurrenceColor = new MutableColor(0.55f, 0.75f, 1.0f, 0.22f);
    private final LineTokenCache lineTokens = new LineTokenCache();
    private final MutableColor currentLineColor = new MutableColor(1.0f, 1.0f, 1.0f, 0.045f);
    private final MutableColor bracketMatchColor = new MutableColor(0.55f, 0.75f, 1.0f, 0.55f);
    /**
     * Цвет текста, с которым построены раскрашенные строки: TextRun хранит снимок цвета.
     */
    private final MutableColor styledTextColor = new MutableColor(Float.NaN, Float.NaN, Float.NaN, Float.NaN);
    /**
     * Результат фоновой проверки, ждущий применения в {@link #tick}.
     */
    private final AtomicReference<ValidationResult> pendingValidation = new AtomicReference<>();
    /**
     * Первые строки свёрнутых блоков, с нуля.
     */
    private final TreeSet<Integer> collapsed = new TreeSet<>();
    private final MutableColor foldMarkerColor = new MutableColor(1.0f, 1.0f, 1.0f, 0.10f);
    private CodeHoverProvider hoverProvider = CodeHoverProvider.NONE;
    private CodeActionProvider actionProvider = CodeActionProvider.NONE;
    /**
     * Полоса поиска; создаётся, когда её открывают впервые.
     */
    private CodeSearchBar searchBar;
    private final ChildSlot barSlot = new ChildSlot(this);
    private float layoutScale = 1.0f;
    private CodeGoToBar goToBar;
    private float goToOriginScroll;
    private boolean highlightOccurrences = true;
    private long occurrenceKey = Long.MIN_VALUE;
    private long occurrenceVersion = -1L;
    private int[] occurrenceStarts = new int[16];
    private int occurrenceCount;
    private int occurrenceLength;
    private CodeSearchQuery searchQuery = CodeSearchQuery.EMPTY;
    private CodeSearch found;
    private CodeSearchQuery foundQuery;
    private long foundVersion = -1L;
    /**
     * Откуда ищется набираемый текст: совпадение уточняется на месте, а не убегает вперёд с каждой буквой.
     */
    private int searchOrigin;
    private int matchStart = -1;
    private int matchEnd = -1;
    private String replaceProblem = "";
    private IntConsumer caretListener;
    private int reportedCaret = -1;
    private int hintStart;
    private int hintEnd;
    /**
     * Окно открыто с клавиатуры и живёт до следующей клавиши, а не пока указатель рядом.
     */
    private boolean hintPinned;
    /**
     * Указатель стоит на слове, к которому относится окно.
     */
    private boolean hintPointed;
    private float hintGrace;
    private float pointerX;
    private float pointerY;
    /**
     * Сколько секунд указатель неподвижен; отрицательное — ждать нечего.
     */
    private float pointerRest = -1.0f;
    private List<Diagnostic> diagnostics = List.of();
    private String cleanText = "";
    private boolean dirty;
    private boolean lineNumbersVisible = true;
    private String languageId = "";
    private CodeLanguagePreset languagePreset = CodeLanguagePreset.NONE;
    private int tabSize = 4;
    private TabInputMode tabInputMode = TabInputMode.INSERT_TAB;
    private TabStorageMode tabStorageMode = TabStorageMode.PRESERVE;
    private CodeTokenizer tokenizer = CodeTokenizer.NONE;
    private CodeValidator validator = CodeValidator.NONE;
    private CompletionProvider completionProvider = CompletionProvider.NONE;
    private OverlayLayer explicitCompletionOverlayLayer;
    private List<CompletionItem> activeCompletionItems = List.of();
    private int selectedCompletionIndex;
    private int maxVisibleCompletionItems = DEFAULT_MAX_VISIBLE_COMPLETIONS;
    private CodeEditingRules editingRules = CodeEditingRules.DEFAULT;
    private boolean autoIndent = true;
    private boolean autoClosePairs = true;
    private long bracketCacheVersion = -1;
    private int bracketCacheCursor = -1;
    private int[] bracketMatch;
    private CodeLanguage language = CodeLanguages.PLAIN;
    /**
     * Тема, заданная явно; {@code null} — тема из стилей.
     */
    private CodeTheme codeTheme;
    /**
     * Тема из стилей {@code code.token.*} поверх {@link CodeTheme#DARK}.
     */
    private CodeTheme styledCodeTheme = CodeTheme.DARK;
    /**
     * Тема, с которой построены раскрашенные строки кэша.
     */
    private CodeTheme renderedCodeTheme;
    private boolean autoValidate = true;
    private int validationDelayMs = DEFAULT_VALIDATION_DELAY_MS;
    /**
     * Сколько секунд осталось до автопроверки; отрицательное — проверка не запланирована.
     */
    private float validationCountdown = -1.0f;
    private Executor validationExecutor;
    private long validatedVersion = -1L;
    private long loggedTokenizerFailureVersion = -1L;
    private FoldingProvider foldingProvider = FoldingProvider.INDENT;
    /**
     * Последняя спрятанная строка блока для каждой строки текста (с нуля) или {@code -1}.
     */
    private int[] foldEnds = new int[0];
    private boolean foldsDirty = true;
    /**
     * Строка текста для каждой строки экрана; {@code null}, пока ничего не свёрнуто.
     */
    private int[] lineOfRow;
    private int[] rowOfLine;
    private boolean rowsDirty = true;
    /**
     * Строка, которую сейчас правят: её свёрнутый блок переживает недописанный тег или скобку.
     */
    private int editedFoldLine = -1;
    /**
     * Каретку двигает стрелка влево или вправо: спрятанный блок она перешагивает, а не раскрывает.
     */
    private boolean steppingOverFolds;
    private boolean gutterHovered;
    private final PartValues partValues = new PartValues(StylePart.CODE_EDITOR);
    private StylePart previewPart;
    private WidgetState previewState;
    private int previewIndex;
    private float savedScrollY;
    private boolean revealPreviewLine;
    private CodeCompletionList previewCompletions;

    public CodeEditor() {
        initializeCodeEditor();
    }
    public CodeEditor(String text) {
        super(text);
        cleanText = text();
        initializeCodeEditor();
    }

    List<StylePart> editorParts() {
        return StylePart.CODE_EDITOR;
    }

    private StateColor localColor(StyleKey<?> key) {
        if (StyleKeys.CODE_GUTTER_COLOR.equals(key)) return gutterColor;
        if (StyleKeys.CODE_LINE_NUMBER_COLOR.equals(key)) return lineNumberColor;
        if (StyleKeys.CODE_SELECTION_COLOR.equals(key)) return selectionColor;
        if (StyleKeys.CARET_COLOR.equals(key)) return caretColor;
        if (StyleKeys.CODE_COMPLETION_SELECTION.equals(key)) return popupSelectionColor;
        return null;
    }

    @Override
    public <V> V partValue(StyleKey<V> key) {
        StateColor local = localColor(key);
        return local == null ? partValues.get(key) : key.type().cast(local.declared());
    }

    @Override
    public <V> CodeEditor partValue(StyleKey<V> key, V value) {
        StateColor local = localColor(key);
        if (local == null) partValues.set(key, value);
        else {
            local.declare((ColorView) key.type().cast(value));
            if (value == null) local.resolve(null);
        }
        invalidate(InvalidationFlags.VISUAL);
        completionList.invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    protected <V> V instanceStyleValue(StyleKey<V> key, WidgetState state) {
        V local = partValue(key);
        return local != null ? local : super.instanceStyleValue(key, state);
    }

    @Override
    public long currentRenderStyleVersion() {
        long version = partValues.version(super.currentRenderStyleVersion());
        version = version * 31 + lineNumberColor.revision();
        version = version * 31 + gutterColor.revision();
        version = version * 31 + selectionColor.revision();
        version = version * 31 + caretColor.revision();
        return version * 31 + popupSelectionColor.revision();
    }

    @Override
    protected StyleSource explainStyleFallback(StyleKey<?> key, WidgetState state) {
        if (key.equals(StyleKeys.CARET_COLOR)) {
            var accent = styleValue(StyleKeys.ACCENT_COLOR, state, null);
            if (accent != null) return new StyleSource("Accent", this, null, accent);
        }
        StateColor local = localColor(key);
        if (local != null) {
            ColorView color = local.value;
            if (key.equals(StyleKeys.CODE_COMPLETION_SELECTION) && state.contains(WidgetState.HOVERED)
                    && !state.contains(WidgetState.SELECTED)) color = CodeCompletionList.faded(color);
            return new StyleSource("Default", this, null, color);
        }
        if (key.equals(StyleKeys.CODE_COMPLETION_BACKGROUND)) {
            var sources = completionPopup().explainStyle(StyleKeys.BACKGROUND_COLOR, completionPopup().activeState());
            if (!sources.isEmpty()) return sources.get(0);
        }
        if (key.equals(StyleKeys.CODE_COMPLETION_TEXT)) {
            return new StyleSource("Editor text", this, null, styleValue(StyleKeys.TEXT_COLOR, textColor()));
        }
        if (key.equals(StyleKeys.CODE_COMPLETION_DETAIL)) return new StyleSource("Default", this, null, lineNumberColor());
        if (key.equals(StyleKeys.CODE_COMPLETION_MATCH)) return new StyleSource("Default", this, null, infoColor());
        return super.explainStyleFallback(key, state);
    }

    @Override
    public int partCount(StylePart part) {
        if (!editorParts().contains(part)) return 0;
        return switch (part.name()) {
            case "Gutter" -> lineNumbersVisible ? 1 : 0;
            case "LineNumbers" -> lineNumbersVisible ? lineCount() : 0;
            case "CompletionPopup" -> completionPopupOpened() ? activeCompletionItems.size() : CodeCompletionList.SAMPLE_SIZE;
            default -> 1;
        };
    }

    @Override
    public void previewPart(StylePart part, int index, int column, WidgetState state) {
        if (state == null) {
            clearPartPreview();
            return;
        }
        if (column != 0 || index < 0 || index >= partCount(part) || !part.states().contains(state)) {
            throw new IllegalArgumentException("Invalid " + part.name() + " preview at " + index);
        }
        if (previewPart != part) clearPartPreview();
        if (previewPart == null) savedScrollY = scrollY();
        revealPreviewLine |= part.name().equals("LineNumbers") && (previewPart == null || previewIndex != index);
        if (part.name().equals("CompletionPopup") && completionPopupOpened()) completionList.previewRow(index);
        previewPart = part;
        previewIndex = index;
        previewState = state;
        invalidate(InvalidationFlags.VISUAL);
        completionList.invalidate(InvalidationFlags.VISUAL);
    }

    @Override
    public void clearPartPreview() {
        if (previewPart == null) return;
        boolean restore = previews("LineNumbers");
        if (previews("CompletionPopup")) completionList.restoreRows();
        previewPart = null;
        previewState = null;
        revealPreviewLine = false;
        if (restore && savedScrollY != scrollY()) scrollTo(scrollX(), savedScrollY);
        invalidate(InvalidationFlags.VISUAL);
        completionList.invalidate(InvalidationFlags.VISUAL);
    }

    @Override
    public boolean previewingPart() {
        return previewPart != null;
    }

    private boolean previews(String name) {
        return previewPart != null && previewPart.name().equals(name);
    }

    private WidgetState editorState() {
        WidgetState state = enabled() ? WidgetState.NORMAL : WidgetState.DISABLED;
        return focused() ? state.and(WidgetState.FOCUSED) : state;
    }

    private int hoveredLine() {
        if (!gutterHovered || pointerY < textViewportY() || pointerY >= textViewportY() + textViewportHeight()) return -1;
        int row = (int) Math.floor((pointerY - textViewportY() + scrollY()) / Math.max(1, effectiveLineHeight()));
        return row >= 0 && row < rowCount() ? lineOfRow(row) : -1;
    }

    private WidgetState lineState(int index, int cursorLine, int hoverLine) {
        if (previews("LineNumbers") && index == previewIndex) return previewState;
        WidgetState state = enabled() ? WidgetState.NORMAL : WidgetState.DISABLED;
        if (index == cursorLine && focused()) state = state.and(WidgetState.FOCUSED);
        return index == hoverLine ? state.and(WidgetState.HOVERED) : state;
    }

    private WidgetState gutterState() {
        if (previews("Gutter")) return previewState;
        return gutterHovered ? editorState().and(WidgetState.HOVERED) : editorState();
    }

    private WidgetState selectionState() {
        if (previews("Selection")) return previewState;
        return hasSelection() ? editorState().and(WidgetState.SELECTED) : editorState();
    }

    WidgetState completionState(int index) {
        if (previews("CompletionPopup") && index == previewIndex) return previewState;
        return completionPopupOpened() ? completionList.rowState(index) : WidgetState.NORMAL;
    }

    ColorView completionColor(StyleKey<ColorView> key, WidgetState state, ColorView fallback) {
        return styleValue(key, state, fallback);
    }

    @Override
    public WidgetState partState(StylePart part, int index, int column) {
        return switch (part.name()) {
            case "Gutter" -> gutterState();
            case "LineNumbers" -> lineState(index, editorModel().lines().lineOf(cursorIndex()), hoveredLine());
            case "Selection" -> selectionState();
            case "Caret" -> previews("Caret") ? previewState : styleState();
            case "CompletionPopup" -> completionState(index);
            default -> throw new IllegalArgumentException("Unknown editor part " + part.name());
        };
    }

    private static CodeTokenizer documentTokenizer(CodeLineTokenizer lineTokenizer) {
        if (lineTokenizer == null) return CodeTokenizer.NONE;
        if (lineTokenizer instanceof CodeTokenizer tokenizer) return tokenizer;
        return new LineTokenizerAdapter(lineTokenizer);
    }

    private static boolean wordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static ColorView markColor(ColorView color) {
        return new MutableColor(color.r(), color.g(), color.b(), 0.9f);
    }

    private static String lineOf(String text, int[] starts, int line) {
        return text.substring(starts[line], line + 1 < starts.length ? starts[line + 1] - 1 : text.length());
    }

    private static int newlines(String text, int from, int to) {
        int count = 0;
        for (int i = from; i < to; i++) if (text.charAt(i) == '\n') count++;
        return count;
    }

    private static int mapPosition(int line, int column, List<LineChange> changes, int[] newStarts) {
        int index = Math.max(0, Math.min(line, changes.size() - 1));
        LineChange change = changes.get(index);
        int mapped = column >= change.oldPrefix()
                ? column - change.oldPrefix() + change.newPrefix()
                : Math.min(column, change.newPrefix());
        return newStarts[index] + Math.max(0, Math.min(mapped, change.text().length()));
    }

    private static String leadingWhitespace(String line) {
        int end = 0;
        while (end < line.length() && (line.charAt(end) == ' ' || line.charAt(end) == '\t')) end++;
        return line.substring(0, end);
    }

    private static int scan(String value, int from, char self, char target, int step) {
        int depth = 0;
        int limit = step > 0 ? Math.min(value.length(), from + BRACKET_SCAN_LIMIT) : Math.max(-1, from - BRACKET_SCAN_LIMIT);
        for (int i = from + step; i != limit; i += step) {
            char c = value.charAt(i);
            if (c == self) {
                depth++;
            } else if (c == target) {
                if (depth == 0) return i;
                depth--;
            }
        }
        return -1;
    }

    private static List<CodeDiagnostic> validate(CodeValidator validator, String text, String languageId) {
        if (validator == CodeValidator.NONE) return List.of();
        try {
            List<CodeDiagnostic> diagnostics = validator.validate(new CodeValidationContext(text, languageId));
            if (diagnostics == null || diagnostics.isEmpty()) return List.of();
            List<CodeDiagnostic> normalized = new ArrayList<>(diagnostics.size());
            for (CodeDiagnostic diagnostic : diagnostics) {
                if (diagnostic != null) normalized.add(diagnostic);
            }
            return List.copyOf(normalized);
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private static List<Diagnostic> normalizeDiagnostics(List<Diagnostic> diagnostics) {
        if (diagnostics == null || diagnostics.isEmpty()) return List.of();
        List<Diagnostic> normalized = new ArrayList<>(diagnostics.size());
        for (Diagnostic diagnostic : diagnostics) {
            if (diagnostic != null) normalized.add(diagnostic);
        }
        return List.copyOf(normalized);
    }

    private void initializeCodeEditor() {
        placeholder("Code...");
        editorCommands().register(COMMAND_TOGGLE_COMMENT, "Toggle Comment", this::toggleComment);
        editorCommands().register(COMMAND_DUPLICATE_LINES, "Duplicate Lines", this::duplicateLines);
        editorCommands().register(COMMAND_MOVE_LINES_UP, "Move Lines Up", () -> moveLines(-1));
        editorCommands().register(COMMAND_MOVE_LINES_DOWN, "Move Lines Down", () -> moveLines(1));
        editorCommands().register(COMMAND_NEXT_PROBLEM, "Next Problem", () -> goToProblem(1));
        editorCommands().register(COMMAND_PREVIOUS_PROBLEM, "Previous Problem", () -> goToProblem(-1));
        editorCommands().register(COMMAND_SHOW_ACTIONS, "Show Fixes", this::showActions);
        editorCommands().register(COMMAND_FIND, "Find", () -> openSearchAtCaret(false));
        editorCommands().register(COMMAND_REPLACE, "Replace", () -> openSearchAtCaret(true));
        editorCommands().register(COMMAND_FIND_NEXT, "Find Next", this::findNext);
        editorCommands().register(COMMAND_FIND_PREVIOUS, "Find Previous", this::findPrevious);
        editorCommands().bind(COMMAND_FIND, KeyBinding.of(KeyCodes.F, KeyModifiers.CONTROL));
        editorCommands().bind(COMMAND_REPLACE, KeyBinding.of(KeyCodes.H, KeyModifiers.CONTROL));
        editorCommands().bind(COMMAND_FIND_NEXT, KeyBinding.of(KeyCodes.F3, 0));
        editorCommands().bind(COMMAND_FIND_PREVIOUS, KeyBinding.of(KeyCodes.F3, KeyModifiers.SHIFT));
        editorCommands().register(COMMAND_GO_TO_LINE, "Go to Line", this::openGoToLine);
        editorCommands().bind(COMMAND_GO_TO_LINE, KeyBinding.of(KeyCodes.G, KeyModifiers.CONTROL));
        occurrenceColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        editorCommands().register(COMMAND_FOLD, "Fold", this::foldAtCaret);
        editorCommands().register(COMMAND_UNFOLD, "Unfold", this::unfoldAtCaret);
        editorCommands().register(COMMAND_FOLD_ALL, "Fold All", this::foldAll);
        editorCommands().register(COMMAND_UNFOLD_ALL, "Unfold All", this::unfoldAll);
        int controlShift = KeyModifiers.CONTROL | KeyModifiers.SHIFT;
        int controlAlt = KeyModifiers.CONTROL | KeyModifiers.ALT;
        editorCommands().bind(COMMAND_FOLD, KeyBinding.of(KeyCodes.LEFT_BRACKET, controlShift, "Ctrl+Shift+["));
        editorCommands().bind(COMMAND_UNFOLD, KeyBinding.of(KeyCodes.RIGHT_BRACKET, controlShift, "Ctrl+Shift+]"));
        editorCommands().bind(COMMAND_FOLD_ALL, KeyBinding.of(KeyCodes.LEFT_BRACKET, controlAlt, "Ctrl+Alt+["));
        editorCommands().bind(COMMAND_UNFOLD_ALL, KeyBinding.of(KeyCodes.RIGHT_BRACKET, controlAlt, "Ctrl+Alt+]"));
        foldMarkerColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        for (MutableColor color : List.of(searchPanelColor, searchMatchColor, currentMatchColor)) {
            color.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        }
        editorCommands().bind(COMMAND_NEXT_PROBLEM, KeyBinding.of(KeyCodes.F8, 0));
        editorCommands().bind(COMMAND_PREVIOUS_PROBLEM, KeyBinding.of(KeyCodes.F8, KeyModifiers.SHIFT));
        editorCommands().bind(COMMAND_SHOW_ACTIONS, KeyBinding.of(KeyCodes.ENTER, KeyModifiers.ALT, "Alt+Enter"));
        editorCommands().bind(COMMAND_TOGGLE_COMMENT, KeyBinding.of(KeyCodes.SLASH, KeyModifiers.CONTROL, "Ctrl+/"));
        editorCommands().bind(COMMAND_DUPLICATE_LINES, KeyBinding.of(KeyCodes.D, KeyModifiers.CONTROL | KeyModifiers.SHIFT));
        editorCommands().bind(COMMAND_MOVE_LINES_UP, KeyBinding.of(KeyCodes.UP, KeyModifiers.ALT));
        editorCommands().bind(COMMAND_MOVE_LINES_DOWN, KeyBinding.of(KeyCodes.DOWN, KeyModifiers.ALT));
        currentLineColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        bracketMatchColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        onTextChanged(event -> updateDirty(event.newText()));
        diagnosticRowColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        errorColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        warningColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        infoColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        scheduleValidation();
    }

    @Override
    @XamlProperty(value = "text", category = "Content", defaultValue = "", description = "Editable source text.")
    public CodeEditor text(String text) {
        super.text(text);
        return this;
    }

    @Override
    @XamlProperty(value = "placeholder", category = "Content", defaultValue = "Code...", description = "Placeholder text shown while the editor is empty.")
    public CodeEditor placeholder(String placeholder) {
        super.placeholder(placeholder);
        return this;
    }

    @Override
    @XamlProperty(value = "fontSize", category = "Appearance", defaultValue = "9", description = "Default editor text size in UI pixels.")
    public CodeEditor fontSize(float pixelSize) {
        super.fontSize(pixelSize);
        return this;
    }

    @Override
    public CodeEditor font(FontFace font, float pixelSize) {
        super.font(font, pixelSize);
        return this;
    }

    @Override
    @XamlProperty(value = "lineHeight", category = "Appearance", defaultValue = "0", description = "Line height in UI pixels; 0 uses font metrics.")
    public CodeEditor lineHeight(float lineHeight) {
        super.lineHeight(lineHeight);
        return this;
    }

    @Override
    @XamlProperty(value = "readOnly", category = "Behavior", defaultValue = "false", description = "When true, user input cannot mutate editor text.")
    public CodeEditor readOnly(boolean readOnly) {
        super.readOnly(readOnly);
        return this;
    }

    public CodeEditor loadText(String text) {
        text(text);
        return markClean();
    }

    @WikiMethod(
            title = "<key:code.editor.method.dirty.title>",
            summary = "<key:code.editor.method.dirty.summary>")
    public boolean dirty() {
        return dirty;
    }

    @XamlProperty(value = "dirty", category = "State", defaultValue = "false", description = "Whether editor contents differ from the last clean snapshot.")
    public CodeEditor dirty(boolean dirty) {
        if (this.dirty == dirty) return this;
        this.dirty = dirty;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @WikiMethod(
            title = "<key:code.editor.method.mark_clean.title>",
            summary = "<key:code.editor.method.mark_clean.summary>")
    public CodeEditor markClean() {
        cleanText = text();
        return dirty(false);
    }

    public boolean lineNumbersVisible() {
        return lineNumbersVisible;
    }

    @XamlProperty(value = "lineNumbers", category = "Appearance", defaultValue = "true", description = "Whether the line-number gutter is rendered.")
    @WikiMethod(
            title = "<key:code.editor.method.line_numbers.title>",
            summary = "<key:code.editor.method.line_numbers.summary>")
    public CodeEditor lineNumbersVisible(boolean lineNumbersVisible) {
        if (this.lineNumbersVisible == lineNumbersVisible) return this;
        this.lineNumbersVisible = lineNumbersVisible;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public String languageId() {
        return languageId;
    }

    @XamlProperty(value = "languageId", category = "Behavior", defaultValue = "", description = "Stable language id used by tokenizer, validator and completion providers.")
    public CodeEditor languageId(String languageId) {
        String normalized = languageId == null ? "" : languageId.trim();
        if (Objects.equals(this.languageId, normalized)) return this;
        this.languageId = normalized;
        clearSyntaxCache();
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public CodeLanguagePreset languagePreset() {
        return languagePreset;
    }

    @XamlProperty(value = "languagePreset", category = "Behavior", defaultValue = "NONE", description = "Built-in language preset used to install a default tokenizer.")
    @WikiMethod(
            title = "<key:code.editor.method.language_preset.title>",
            summary = "<key:code.editor.method.language_preset.summary>")
    public CodeEditor languagePreset(CodeLanguagePreset languagePreset) {
        CodeLanguagePreset normalized = languagePreset == null ? CodeLanguagePreset.NONE : languagePreset;
        if (this.languagePreset == normalized) {
            if (!isLanguagePresetApplied(normalized)) {
                CodeLanguagePresets.apply(this, normalized);
            }
            return this;
        }
        this.languagePreset = normalized;
        CodeLanguagePresets.apply(this, normalized);
        return this;
    }

    private boolean isLanguagePresetApplied(CodeLanguagePreset preset) {
        return switch (preset) {
            case NONE -> languageId.isEmpty() && tokenizer == CodeTokenizer.NONE;
            case XAML -> languageId.equals("xaml") && tokenizer == CodeLanguagePresets.xamlTokenizer();
        };
    }

    /**
     * @return язык редактора; {@link CodeLanguages#PLAIN}, если язык не задан
     */
    public CodeLanguage language() {
        return language;
    }

    /**
     * Ставит язык: идентификатор, токенизатор, правила редактирования, проверку и автодополнение.
     * Проверка и автодополнение, заданные раньше отдельно, заменяются языковыми.
     *
     * @param language язык; {@code null} означает {@link CodeLanguages#PLAIN}
     * @return этот редактор
     */
    public CodeEditor language(CodeLanguage language) {
        CodeLanguage next = language == null ? CodeLanguages.PLAIN : language;
        return applyLanguage(next, next.id(), documentTokenizer(next.tokenizer()));
    }

    /**
     * Общая часть {@link #language(CodeLanguage)} и пресета {@code NONE}, который сохраняет пустой id.
     */
    CodeEditor applyLanguage(CodeLanguage language, String id, CodeTokenizer tokenizer) {
        this.language = language;
        languageId(id);
        tokenizer(tokenizer);
        editingRules(language.editingRules());
        completionProvider(language.completionProvider());
        hoverProvider(language.hoverProvider());
        actionProvider(language.actionProvider());
        foldingProvider(language.foldingProvider());
        validator(language.validator());
        return this;
    }

    /**
     * @return идентификатор языка для XAML-атрибута {@code language}
     */
    public String languageName() {
        return language.id();
    }

    /**
     * Ставит язык из {@link CodeLanguages} по идентификатору; неизвестный идентификатор даёт обычный текст.
     *
     * @param id идентификатор языка: {@code xaml}, {@code json}, {@code plain} или зарегистрированный
     * @return этот редактор
     */
    @XamlProperty(value = "language", category = "Behavior", defaultValue = "plain", description = "Registered code language id: plain, xaml, json or a custom one.")
    public CodeEditor languageName(String id) {
        return language(CodeLanguages.get(id));
    }

    /**
     * @return явно заданная тема подсветки или {@code null}, если цвета берутся из стилей
     */
    public CodeTheme codeTheme() {
        return codeTheme;
    }

    /**
     * Задаёт тему подсветки поверх стилей. Без неё цвета берутся из ключей стиля {@code code.token.*}, а где
     * их нет — из {@link CodeTheme#DARK}.
     *
     * @param codeTheme тема или {@code null}, чтобы вернуть цвета из стилей
     * @return этот редактор
     */
    public CodeEditor codeTheme(CodeTheme codeTheme) {
        this.codeTheme = codeTheme;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * @return тема, которой рисуется подсветка сейчас
     */
    public CodeTheme effectiveCodeTheme() {
        return codeTheme != null ? codeTheme : styledCodeTheme;
    }

    /**
     * @param style стиль токена
     * @return цвет токена: явный, затем по виду из темы, затем цвет текста
     */
    public ColorView tokenColor(TokenStyle style) {
        if (style != null && style.hasColor()) return style.color();
        if (style != null && style.hasKind()) {
            ColorView color = effectiveCodeTheme().color(style.kind());
            if (color != null) return color;
        }
        return textColor();
    }

    public boolean autoValidate() {
        return autoValidate;
    }

    @XamlProperty(value = "autoValidate", category = "Behavior", defaultValue = "true", description = "Whether the language validator runs automatically after a pause in typing.")
    public CodeEditor autoValidate(boolean autoValidate) {
        this.autoValidate = autoValidate;
        if (autoValidate) {
            scheduleValidation();
        } else {
            validationCountdown = -1.0f;
        }
        return this;
    }

    public int validationDelayMs() {
        return validationDelayMs;
    }

    @XamlProperty(value = "validationDelayMs", category = "Behavior", defaultValue = "300", description = "Pause after the last edit before automatic validation, in milliseconds.")
    public CodeEditor validationDelayMs(int validationDelayMs) {
        this.validationDelayMs = Math.max(0, validationDelayMs);
        return this;
    }

    /**
     * @return исполнитель фоновой проверки или {@code null}, если проверка идёт в кадре
     */
    public Executor validationExecutor() {
        return validationExecutor;
    }

    /**
     * Переносит автопроверку в фон. Результат применяется в ближайшем кадре и только если текст с тех пор не
     * менялся; устаревший отбрасывается.
     *
     * @param executor исполнитель или {@code null}, чтобы проверять в кадре
     * @return этот редактор
     */
    public CodeEditor validationExecutor(Executor executor) {
        this.validationExecutor = executor;
        return this;
    }

    /**
     * @return версия текста, для которой показана диагностика автопроверки; {@code -1}, если её не было
     */
    public long validatedVersion() {
        return validatedVersion;
    }

    public int tabSize() {
        return tabSize;
    }

    @XamlProperty(value = "tabSize", category = "Behavior", defaultValue = "4", description = "Visual and insertion width used for indentation tabs.")
    public CodeEditor tabSize(int tabSize) {
        int normalized = Math.max(1, Math.min(32, tabSize));
        if (this.tabSize == normalized) return this;
        this.tabSize = normalized;
        clearLineMetrics();
        lineTokens.clearStyledText();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    protected int tabColumns() {
        return tabSize;
    }

    public TabInputMode tabInputMode() {
        return tabInputMode;
    }

    @XamlProperty(value = "tabInputMode", category = "Behavior", defaultValue = "INSERT_TAB", description = "How the Tab key inserts indentation.")
    public CodeEditor tabInputMode(TabInputMode tabInputMode) {
        TabInputMode normalized = tabInputMode == null ? TabInputMode.INSERT_TAB : tabInputMode;
        if (this.tabInputMode == normalized) return this;
        this.tabInputMode = normalized;
        return this;
    }

    public TabStorageMode tabStorageMode() {
        return tabStorageMode;
    }

    @XamlProperty(value = "tabStorageMode", category = "Behavior", defaultValue = "PRESERVE", description = "Optional storage conversion applied after Tab indentation.")
    public CodeEditor tabStorageMode(TabStorageMode tabStorageMode) {
        TabStorageMode normalized = tabStorageMode == null ? TabStorageMode.PRESERVE : tabStorageMode;
        if (this.tabStorageMode == normalized) return this;
        this.tabStorageMode = normalized;
        return this;
    }

    public CodeTokenizer tokenizer() {
        return tokenizer;
    }

    @WikiMethod(
            title = "<key:code.editor.method.tokenizer.title>",
            summary = "<key:code.editor.method.tokenizer.summary>")
    public CodeEditor tokenizer(CodeTokenizer tokenizer) {
        CodeTokenizer normalized = tokenizer == null ? CodeTokenizer.NONE : tokenizer;
        if (this.tokenizer == normalized) return this;
        this.tokenizer = normalized;
        clearSyntaxCache();
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public CodeValidator validator() {
        return validator;
    }

    @WikiMethod(
            title = "<key:code.editor.method.validator.title>",
            summary = "<key:code.editor.method.validator.summary>")
    public CodeEditor validator(CodeValidator validator) {
        CodeValidator next = validator == null ? CodeValidator.NONE : validator;
        if (this.validator == next) return this;
        this.validator = next;
        if (next == CodeValidator.NONE) {
            validationCountdown = -1.0f;
        } else {
            scheduleValidation();
        }
        return this;
    }

    public CompletionProvider completionProvider() {
        return completionProvider;
    }

    @WikiMethod(
            title = "<key:code.editor.method.completion_provider.title>",
            summary = "<key:code.editor.method.completion_provider.summary>")
    public CodeEditor completionProvider(CompletionProvider completionProvider) {
        this.completionProvider = completionProvider == null ? CompletionProvider.NONE : completionProvider;
        hideCompletionPopup();
        return this;
    }

    public OverlayLayer completionOverlayLayer() {
        return explicitCompletionOverlayLayer == null ? OverlayLayer.topmost(this) : explicitCompletionOverlayLayer;
    }

    public CodeEditor completionOverlayLayer(OverlayLayer overlayLayer) {
        if (explicitCompletionOverlayLayer == overlayLayer) return this;
        explicitCompletionOverlayLayer = overlayLayer;
        if (completionPopup.opened()) completionPopup.open(completionOverlayLayer());
        return this;
    }

    public Popup completionPopup() {
        return completionPopup.popup();
    }

    public boolean completionPopupOpened() {
        return completionPopup.opened();
    }

    public List<CompletionItem> activeCompletionItems() {
        return activeCompletionItems;
    }

    public int selectedCompletionIndex() {
        return selectedCompletionIndex;
    }

    public CodeEditor selectedCompletionIndex(int index) {
        if (activeCompletionItems.isEmpty()) {
            selectedCompletionIndex = 0;
            return this;
        }
        int clamped = Math.max(0, Math.min(index, activeCompletionItems.size() - 1));
        if (selectedCompletionIndex == clamped) return this;
        selectedCompletionIndex = clamped;
        completionList.select(clamped);
        return this;
    }

    public int maxVisibleCompletionItems() {
        return maxVisibleCompletionItems;
    }

    @XamlProperty(value = "maxVisibleCompletionItems", category = "Behavior", defaultValue = "8", description = "Maximum completion rows shown in the popup.")
    public CodeEditor maxVisibleCompletionItems(int maxVisibleCompletionItems) {
        int normalized = Math.max(1, maxVisibleCompletionItems);
        if (this.maxVisibleCompletionItems == normalized) return this;
        this.maxVisibleCompletionItems = normalized;
        if (!activeCompletionItems.isEmpty()) {
            showCompletionPopup();
        }
        return this;
    }

    /**
     * Открывает список подсказок у каретки. Если слово уже дописано, показываются все варианты, чтобы выбрать другой.
     *
     * @return этот редактор
     */
    public CodeEditor showCompletionPopup() {
        List<CompletionItem> items = completionItems();
        List<CodeMatcher.Match> matches = CodeMatcher.filter(items, text(), cursorIndex());
        int selected = 0;
        if (matches.isEmpty() || finished(matches.get(0))) {
            matches = items.stream().map(item -> CodeMatcher.match(item, "")).toList();
            for (int i = 0; i < matches.size(); i++) if (finished(matches.get(i))) selected = i;
        }
        return showCompletions(matches, selected);
    }

    private CodeEditor showCompletions(List<CodeMatcher.Match> matches, int selected) {
        if (matches.isEmpty()) return hideCompletionPopup();
        hideHint();
        activeCompletionItems = matches.stream().map(CodeMatcher.Match::item).toList();
        selectedCompletionIndex = Math.min(selected, matches.size() - 1);
        completionList.show(matches, selectedCompletionIndex, maxVisibleCompletionItems);
        updateCompletionAnchor();
        completionPopup.open(completionOverlayLayer());
        return this;
    }

    /**
     * Обновляет список после правки; он закрывается, когда подсказывать больше нечего.
     */
    private void refreshCompletions() {
        List<CodeMatcher.Match> matches = CodeMatcher.filter(completionItems(), text(), cursorIndex());
        if (matches.isEmpty() || finished(matches.get(0))) hideCompletionPopup();
        else showCompletions(matches, 0);
    }

    /**
     * Слово уже набрано целиком: список только перехватывал бы Enter.
     */
    private boolean finished(CodeMatcher.Match match) {
        String pattern = CodeMatcher.pattern(match.item(), text(), cursorIndex());
        return !pattern.isEmpty() && match.item().insertText().equals(pattern);
    }

    public CodeEditor hideCompletionPopup() {
        completionPopup.close();
        activeCompletionItems = List.of();
        selectedCompletionIndex = 0;
        return this;
    }

    private void acceptRow(int row) {
        if (row >= activeCompletionItems.size()) return;
        CompletionItem item = activeCompletionItems.get(row);
        // Щелчок по списку забрал фокус; набор продолжается в тексте.
        returnFocus();
        acceptCompletion(item);
    }

    private void returnFocus() {
        if (uiContext() != null) uiContext().focusManager().requestFocus(this);
    }

    public CodeEditor acceptSelectedCompletion() {
        if (activeCompletionItems.isEmpty()) return this;
        return acceptCompletion(activeCompletionItems.get(selectedCompletionIndex));
    }

    public CodeEditor scrollToLine(int line) {
        int target = Math.max(1, Math.min(line, lineCount()));
        revealLine(target - 1);
        scrollTo(scrollX(), rowOfLine(target - 1) * effectiveLineHeight());
        return this;
    }

    public int lineCount() {
        return editorModel().lines().lineCount();
    }

    public List<Diagnostic> diagnostics() {
        return diagnostics;
    }

    public Optional<Diagnostic> firstDiagnostic() {
        return diagnostics.stream().findFirst();
    }

    public CodeEditor scrollToFirstDiagnostic() {
        firstDiagnostic()
                .filter(Diagnostic::hasLocation)
                .ifPresent(diagnostic -> scrollToLine(diagnostic.line()));
        return this;
    }

    public CodeEditor diagnostics(List<Diagnostic> diagnostics) {
        this.diagnostics = normalizeDiagnostics(diagnostics);
        worstByLine.clear();
        for (Diagnostic diagnostic : this.diagnostics) {
            if (!diagnostic.hasLocation()) continue;
            worstByLine.merge(diagnostic.line(), diagnostic,
                    (a, b) -> b.severity().ordinal() < a.severity().ordinal() ? b : a);
        }
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public CodeEditor codeDiagnostics(List<CodeDiagnostic> diagnostics) {
        if (diagnostics == null || diagnostics.isEmpty()) return clearDiagnostics();
        List<Diagnostic> converted = new ArrayList<>(diagnostics.size());
        for (CodeDiagnostic diagnostic : diagnostics) {
            if (diagnostic != null) converted.add(Diagnostic.from(diagnostic));
        }
        return diagnostics(converted);
    }

    public CodeEditor diagnostic(Severity severity, int line, int column, String message) {
        List<Diagnostic> next = new ArrayList<>(diagnostics);
        next.add(new Diagnostic(severity, line, column, message));
        return diagnostics(next);
    }

    public CodeEditor clearDiagnostics() {
        return diagnostics(List.of());
    }

    public List<CodeDiagnostic> validateCode() {
        List<CodeDiagnostic> result = safeValidate();
        codeDiagnostics(result);
        return result;
    }

    public List<CompletionItem> completionItems() {
        if (completionProvider == CompletionProvider.NONE) return List.of();
        try {
            List<CompletionItem> items = completionProvider.complete(new CompletionContext(
                    text(), languageId, cursorIndex(), selectionStart(), selectionEnd()));
            if (items == null || items.isEmpty()) return List.of();
            List<CompletionItem> normalized = new ArrayList<>(items.size());
            for (CompletionItem item : items) {
                if (item != null && !item.label().isEmpty()) normalized.add(item);
            }
            return List.copyOf(normalized);
        } catch (RuntimeException failure) {
            LOG.debug("CodeEditor completion for '{}' failed: {}", languageId, failure.toString());
            return List.of();
        }
    }

    public CodeEditor acceptCompletion(CompletionItem item) {
        if (item == null || item.insertText().isEmpty()) return this;
        int from = hasSelection() ? selectionStart() : cursorIndex();
        int to = hasSelection() ? selectionEnd() : cursorIndex();
        if (item.hasReplacementRange()) {
            from = TextEditorModel.clampToCodePointBoundary(text(), Math.min(item.replaceStart(), item.replaceEnd()));
            to = TextEditorModel.clampToCodePointBoundary(text(), Math.max(item.replaceStart(), item.replaceEnd()));
        }
        int start = from;
        int end = to;
        edit(TextHistory.EditKind.OTHER, () -> {
            replaceRange(start, end, item.insertText());
            if (item.caretOffset() >= 0) moveCursorInEdit(start + item.caretOffset());
        });
        hideCompletionPopup();
        if (item.continues()) showCompletionPopup();
        return this;
    }

    public CodeHoverProvider hoverProvider() {
        return hoverProvider;
    }

    /**
     * Задаёт источник описаний, которые появляются, когда указатель остановился на слове.
     *
     * @param provider источник; {@code null} отключает описания
     * @return этот редактор
     */
    public CodeEditor hoverProvider(CodeHoverProvider provider) {
        hoverProvider = provider == null ? CodeHoverProvider.NONE : provider;
        hideHint();
        return this;
    }

    public CodeActionProvider actionProvider() {
        return actionProvider;
    }

    /**
     * Задаёт источник исправлений для проблем: их предлагают окно у ошибки и Alt+Enter.
     *
     * @param provider источник; {@code null} отключает исправления
     * @return этот редактор
     */
    public CodeEditor actionProvider(CodeActionProvider provider) {
        actionProvider = provider == null ? CodeActionProvider.NONE : provider;
        hideHint();
        return this;
    }

    /**
     * @return цвет выбранной строки в списке подсказок и исправлений
     */
    public MutableColor popupSelectionColor() {
        return popupSelectionColor.value;
    }

    /**
     * @return окно с описанием, проблемой и исправлениями; открывает его редактор
     */
    public Popup hintPopup() {
        return hintPopup.popup();
    }

    /**
     * @return показано ли окно с описанием или проблемой
     */
    public boolean hintPopupOpened() {
        return hintPopup.opened();
    }

    /**
     * @return исправления, которые предлагает открытое окно
     */
    public List<CodeAction> activeActions() {
        return hintPopupOpened() ? hintView.actions() : List.of();
    }

    ColorView tokenColor(String kind) {
        return effectiveCodeTheme().color(kind);
    }

    /**
     * Применяет исправление одной записью отмены; каретка остаётся у того же текста.
     *
     * @param action исправление для текущего текста
     * @return этот редактор
     */
    public CodeEditor applyAction(CodeAction action) {
        hideHint();
        returnFocus();
        int length = text().length();
        if (action.edits().stream().anyMatch(edit -> edit.end() > length)) return this; // текст успел измениться
        int caret = cursorIndex();
        int shift = 0;
        for (CodeAction.Edit edit : action.edits()) {
            if (edit.end() <= cursorIndex()) shift += edit.text().length() - (edit.end() - edit.start());
            else if (edit.start() < cursorIndex()) caret = edit.start() + edit.text().length();
        }
        int target = caret + shift;
        edit(TextHistory.EditKind.OTHER, () -> {
            for (int i = action.edits().size() - 1; i >= 0; i--) {
                CodeAction.Edit edit = action.edits().get(i);
                replaceRange(edit.start(), edit.end(), edit.text());
            }
            moveCursorInEdit(Math.max(0, Math.min(target, text().length())));
        });
        if (validationCountdown > 0.0f) validationCountdown = 0.0f; // результат исправления виден сразу
        return this;
    }

    /**
     * Закрывает окно с описанием или проблемой.
     */
    public void hideHint() {
        hintPopup.close();
        hintPinned = false;
        pointerRest = -1.0f;
    }

    /**
     * Показывает исправления проблемы под кареткой, а если там её нет — на строке каретки.
     */
    public void showActions() {
        validatePending();
        int cursor = cursorIndex();
        List<Diagnostic> problems = problemsAt(cursor);
        if (problems.isEmpty()) {
            int line = editorModel().lines().lineOf(cursor) + 1;
            problems = diagnostics.stream().filter(item -> item.hasLocation() && item.line() == line).toList();
        }
        showProblems(problems);
    }

    private void showProblems(List<Diagnostic> problems) {
        if (problems.isEmpty()) return;
        int[] range = rangeOf(problems.get(0));
        openHint(problems, null, range[0], range[1], true);
    }

    private void goToProblem(int step) {
        validatePending();
        int cursor = cursorIndex();
        List<Diagnostic> ordered = diagnostics.stream().filter(Diagnostic::hasLocation)
                .sorted(Comparator.comparingInt(item -> rangeOf(item)[0])).toList();
        if (ordered.isEmpty()) return;
        Diagnostic next = null;
        for (Diagnostic item : ordered) {
            int start = rangeOf(item)[0];
            if (step > 0 && start > cursor) {
                next = item;
                break;
            }
            if (step < 0 && start < cursor) next = item;
        }
        if (next == null) next = ordered.get(step > 0 ? 0 : ordered.size() - 1);
        revealPosition(next.line(), next.column());
        showProblems(problemsAt(rangeOf(next)[0]));
    }

    /**
     * Ставит каретку в позицию и прокручивает текст к ней.
     *
     * @param line   строка с единицы
     * @param column колонка с единицы
     * @return этот редактор
     */
    public CodeEditor revealPosition(int line, int column) {
        return revealIndex(lineColumnToIndex(line, column));
    }

    /**
     * Ставит каретку в позицию текста и прокручивает текст к ней.
     *
     * @param index смещение в тексте
     * @return этот редактор
     */
    public CodeEditor revealIndex(int index) {
        moveCursor(Math.max(0, Math.min(index, text().length())), false);
        requestCursorFollow();
        return this;
    }

    /**
     * Сообщает о новом месте каретки, пока поле в фокусе; не чаще раза за кадр.
     *
     * @param listener получает смещение в тексте; {@code null} убирает слушателя
     * @return этот редактор
     */
    public CodeEditor onCaretMoved(IntConsumer listener) {
        caretListener = listener;
        return this;
    }

    /**
     * Позиции замечаний должны относиться к тексту, который на экране.
     */
    private void validatePending() {
        if (validationCountdown < 0.0f || validationExecutor != null) return;
        validationCountdown = -1.0f;
        runAutoValidation();
    }

    private int[] rangeOf(Diagnostic diagnostic) {
        int start = lineColumnToIndex(diagnostic.line(), diagnostic.column());
        int end = diagnostic.hasRange() ? lineColumnToIndex(diagnostic.endLine(), diagnostic.endColumn()) : start + 1;
        return new int[]{start, Math.max(start + 1, end)};
    }

    private List<Diagnostic> problemsAt(int index) {
        return diagnostics.stream().filter(item -> {
            if (!item.hasLocation()) return false;
            int[] range = rangeOf(item);
            return index >= range[0] && index < range[1];
        }).toList();
    }

    private void openHint(List<Diagnostic> problems, CodeHover hover, int start, int end, boolean pinned) {
        List<CodeAction> actions = problems.isEmpty() || validationCountdown >= 0.0f || readOnly()
                ? List.of() : actionsFor(start, problems);
        if (!hintView.show(problems, actions, hover, pinned)) return;
        hideCompletionPopup();
        hintStart = start;
        hintEnd = end;
        hintPinned = pinned;
        hintPointed = true;
        hintGrace = 0.0f;
        updateHintAnchor();
        hintPopup.open(completionOverlayLayer());
    }

    private List<CodeAction> actionsFor(int index, List<Diagnostic> problems) {
        try {
            List<CodeAction> actions = actionProvider.actions(contextAt(index), problems);
            return actions == null ? List.of() : List.copyOf(actions);
        } catch (RuntimeException failure) {
            LOG.debug("CodeEditor fixes for '{}' failed: {}", languageId, failure.toString());
            return List.of();
        }
    }

    private CompletionContext contextAt(int index) {
        return new CompletionContext(text(), languageId, index, index, index);
    }

    private void updateHintAnchor() {
        updateLineMetrics(null);
        int start = Math.min(hintStart, text().length());
        int lineEnd = editorModel().lines().lineEnd(editorModel().lines().lineOf(start));
        hintPopup.anchor(textIndexX(start), textIndexY(start),
                textRangeWidth(start, Math.max(start, Math.min(hintEnd, lineEnd))), effectiveLineHeight());
    }

    /**
     * Символ под указателем или {@code -1}, если там нет текста.
     */
    private int indexUnder(float rootX, float rootY) {
        if (isShowingPlaceholder() || rootY < textViewportY() || rootY >= textViewportY() + textViewportHeight()
                || rootX < textViewportX() || rootX >= textViewportX() + textViewportWidth()) return -1;
        int index = indexAtLocal(rootX - layoutBounds().x(), rootY - layoutBounds().y());
        if (rootY >= textIndexY(index) + effectiveLineHeight()) return -1;
        if (textIndexX(index) > rootX) index--;
        TextLineIndex lines = editorModel().lines();
        return index < 0 || index >= lines.lineEnd(lines.lineOf(index)) ? -1 : index;
    }

    private void hoverAt(float rootX, float rootY) {
        if (completionPopupOpened()) return;
        if (lineNumbersVisible && rootX >= layoutBounds().x() && rootX < layoutBounds().x() + gutterWidth()) {
            int row = (int) Math.floor((rootY - textViewportY() + scrollY()) / Math.max(1.0f, effectiveLineHeight()));
            int line = lineOfRow(Math.max(0, Math.min(row, rowCount() - 1))) + 1;
            List<Diagnostic> problems = diagnostics.stream()
                    .filter(item -> item.hasLocation() && item.line() == line).toList();
            if (problems.isEmpty()) return;
            int[] range = rangeOf(problems.get(0));
            openHint(problems, null, range[0], range[1], false);
            return;
        }
        int index = indexUnder(rootX, rootY);
        if (index < 0) return;
        CodeHover hover = null;
        try {
            hover = hoverProvider.hover(contextAt(index)).orElse(null);
        } catch (RuntimeException failure) {
            LOG.debug("CodeEditor hover for '{}' failed: {}", languageId, failure.toString());
        }
        List<Diagnostic> problems = problemsAt(index);
        if (hover == null && problems.isEmpty()) return;
        // Исправления ищутся по самим замечаниям, поэтому якорем может быть и слово внутри ошибки.
        int[] range = hover != null ? new int[]{hover.start(), hover.end()} : rangeOf(problems.get(0));
        int length = text().length();
        openHint(problems, hover, Math.min(range[0], length), Math.min(range[1], length), false);
    }

    private void tickHint(float delta) {
        if (pointerRest >= 0.0f && (pointerRest += delta) >= HOVER_DELAY) {
            pointerRest = -1.0f;
            hoverAt(pointerX, pointerY);
        }
        if (!hintPopup.opened() || hintPinned) return;
        hintGrace = hintPointed || hintView.hovered() ? 0.0f : hintGrace + delta;
        if (hintGrace > HOVER_GRACE) hideHint();
    }

    private boolean popupHovered() {
        return completionPopupOpened() && completionList.hovered() || hintPopupOpened() && hintView.hovered();
    }

    @Override
    public void handle(Event event) {
        if (!acceptsInput(event)) return;
        if (event instanceof PointerPressedEvent pressed && pressed.button() == PointerButton.PRIMARY
                && pressed.phase() != EventPhase.CAPTURE && !event.isCancelled() && !fromChild(event)) {
            int line = foldClickAt(pressed.rootX(), pressed.rootY());
            if (line >= 0) {
                toggleFold(line + 1);
                event.cancel();
                return;
            }
        }
        super.handle(event);
        if (fromChild(event)) return;
        if (event instanceof PointerMovedEvent moved) {
            if (gutterHovered && pointerY != moved.rootY()) invalidate(InvalidationFlags.VISUAL);
            setGutterHovered(lineNumbersVisible && moved.rootX() >= layoutBounds().x()
                    && moved.rootX() < layoutBounds().x() + leftTextPadding());
        } else if (event instanceof PointerExitedEvent) {
            setGutterHovered(false);
        }
        if (event instanceof PointerEvent pointer && pointer.phase() == EventPhase.CAPTURE) return;
        if (event instanceof PointerMovedEvent moved) {
            if (hintPopup.opened()) {
                int index = indexUnder(moved.rootX(), moved.rootY());
                hintPointed = index >= hintStart && index < hintEnd;
            }
            boolean busy = hintPopup.opened() && (hintPinned || hintPointed) || moved.isCancelled();
            pointerRest = busy ? -1.0f : 0.0f;
            pointerX = moved.rootX();
            pointerY = moved.rootY();
        } else if (event instanceof PointerExitedEvent) {
            pointerRest = -1.0f;
            hintPointed = false;
        } else if (event instanceof PointerPressedEvent || event instanceof ScrollEvent) {
            hideHint();
        } else if (event instanceof FocusLostEvent && !popupHovered()) {
            hideCompletionPopup();
            hideHint();
        }
    }

    /**
     * Открывает полосу «Go to line» над текстом. Ctrl+G.
     *
     * @return этот редактор
     */
    public CodeEditor openGoToLine() {
        if (searchOpened()) closeSearch();
        hideCompletionPopup();
        hideHint();
        if (goToBar == null) goToBar = new CodeGoToBar(this);
        if (!goToLineOpened()) {
            goToOriginScroll = scrollY();
            barSlot.set(goToBar.root());
        }
        goToBar.open();
        updateGoToStatus();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Закрывает полосу перехода.
     *
     * @param go поставить каретку на набранную строку; иначе вернуть прокрутку, какой она была до полосы
     */
    public void closeGoToLine(boolean go) {
        if (!goToLineOpened()) return;
        int[] target = go ? goToTarget(goToBar.text()) : null;
        boolean inside = goToBar.focusInside();
        barSlot.set(null);
        if (inside) returnFocus();
        if (target != null) {
            revealPosition(target[0], target[1]);
        } else {
            scrollTo(scrollX(), goToOriginScroll);
        }
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    /**
     * @return открыта ли полоса перехода к строке
     */
    public boolean goToLineOpened() {
        return goToBar != null && barSlot.get() == goToBar.root();
    }

    /**
     * @return набирают ли сейчас номер строки
     */
    public boolean goToLineFocused() {
        return goToLineOpened() && goToBar.focusInside();
    }

    /**
     * Набранное в полосе перехода: текст прокручивается так, чтобы строка была посередине.
     */
    void goToTyped(String text) {
        int[] target = goToTarget(text);
        if (target != null) {
            revealLine(target[0] - 1);
            float lineHeight = effectiveLineHeight();
            scrollTo(scrollX(), rowOfLine(target[0] - 1) * lineHeight - (textViewportHeight() - lineHeight) * 0.5f);
        }
        updateGoToStatus();
    }

    private int[] goToTarget(String text) {
        return CodeGoToBar.parse(text, editorModel().lines().lineOf(cursorIndex()) + 1, lineCount());
    }

    private void updateGoToStatus() {
        String text = goToBar.text();
        int[] target = goToTarget(text);
        if (text.isBlank()) goToBar.status("Lines 1-" + lineCount(), false);
        else if (target == null) goToBar.status("Not a line number", true);
        else goToBar.status("Line " + target[0] + " of " + lineCount(), false);
    }

    private float openBarHeight() {
        if (searchOpened()) return searchBar.height();
        return goToLineOpened() ? goToBar.height() : 0.0f;
    }

    @Override
    public List<Widget> children() {
        return barSlot.children();
    }

    @Override
    public void setUiContextInternal(UIContext context) {
        super.setUiContextInternal(context);
        barSlot.updateContext(context);
    }

    @Override
    protected void paintChildren(DrawScope draw, boolean custom) {
        barSlot.render(draw.context());
    }

    @Override
    public void dispose() {
        if (previewCompletions != null) previewCompletions.dispose();
        barSlot.set(null);
        if (searchBar != null) searchBar.root().dispose();
        if (goToBar != null) goToBar.root().dispose();
        searchBar = null;
        goToBar = null;
        super.dispose();
    }

    /**
     * @return подсвечивать ли другие вхождения слова под кареткой
     */
    public boolean highlightOccurrences() {
        return highlightOccurrences;
    }

    /**
     * @param highlight подсвечивать другие вхождения слова под кареткой; @return этот редактор
     */
    public CodeEditor highlightOccurrences(boolean highlight) {
        if (highlightOccurrences == highlight) return this;
        highlightOccurrences = highlight;
        occurrenceKey = Long.MIN_VALUE;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * @return цвет подсветки вхождений слова под кареткой
     */
    public MutableColor occurrenceColor() {
        return occurrenceColor;
    }

    /**
     * @return сколько раз в тексте встречается слово под кареткой; {@code 0}, если оно одно или его нет
     */
    public int occurrenceCount() {
        occurrences();
        return occurrenceCount;
    }

    /**
     * Начала всех вхождений слова под кареткой или выделенного слова, целым словом и с учётом регистра.
     * Пересчитывается при правке или переходе каретки; заполнено {@link #occurrenceCount} элементов.
     */
    private int[] occurrences() {
        long version = editorModel().version();
        int anchor = selectionStart();
        int focus = selectionEnd();
        long key = version * 31L * 31L + anchor * 31L + focus;
        if (key == occurrenceKey && version == occurrenceVersion) return occurrenceStarts;
        occurrenceKey = key;
        occurrenceVersion = version;
        occurrenceCount = 0;
        String word = highlightOccurrences && !isShowingPlaceholder() ? wordAtCaret() : "";
        occurrenceLength = word.length();
        if (word.isEmpty()) return occurrenceStarts;
        String text = text();
        int count = 0;
        for (int at = text.indexOf(word); at >= 0 && count < OCCURRENCE_LIMIT; at = text.indexOf(word, at + 1)) {
            if (at > 0 && wordChar(text.charAt(at - 1))) continue;
            int end = at + word.length();
            if (end < text.length() && wordChar(text.charAt(end))) continue;
            if (count == occurrenceStarts.length)
                occurrenceStarts = Arrays.copyOf(occurrenceStarts, Math.max(16, count * 2));
            occurrenceStarts[count++] = at;
        }
        occurrenceCount = count < 2 ? 0 : count;
        return occurrenceStarts;
    }

    /**
     * @return слово у каретки или выделенное целое слово в одну строку; пустая строка, если слова нет
     */
    private String wordAtCaret() {
        String text = text();
        int start = selectionStart();
        int end = selectionEnd();
        if (start == end) {
            while (start > 0 && wordChar(text.charAt(start - 1))) start--;
            while (end < text.length() && wordChar(text.charAt(end))) end++;
        } else {
            if (start > 0 && wordChar(text.charAt(start - 1))) return "";
            if (end < text.length() && wordChar(text.charAt(end))) return "";
            for (int i = start; i < end; i++) if (!wordChar(text.charAt(i))) return "";
        }
        if (end - start > 100) return "";
        return text.substring(start, end);
    }

    private void renderOccurrences(DrawScope draw) {
        if (!focused() || !highlightOccurrences || occurrenceColor.a() <= 0.0f) return;
        int[] starts = occurrences();
        if (occurrenceCount == 0) return;
        TextLineIndex lines = editorModel().lines();
        int from = lines.lineStart(firstVisibleLine());
        int to = lines.lineEnd(lastVisibleLine());
        int index = Arrays.binarySearch(starts, 0, occurrenceCount, from);
        if (index < 0) index = -index - 1;
        float lineHeight = effectiveLineHeight();
        draw.pushClip(textViewportX(), textViewportY(), textViewportWidth(), textViewportHeight());
        try {
            for (; index < occurrenceCount && starts[index] <= to; index++) {
                int start = starts[index];
                if (lineHidden(lines.lineOf(start))) continue;
                draw.rect(textIndexX(start), textIndexY(start), textRangeWidth(start, start + occurrenceLength),
                        lineHeight, Paint.fill(occurrenceColor));
            }
        } finally {
            draw.popClip();
        }
    }

    /**
     * Отметки на вертикальной полосе прокрутки: совпадения поиска или вхождения слова, поверх них проблемы и строка
     * каретки. Отметки, попавшие в один пиксель, рисуются один раз.
     */
    @Override
    protected void renderScrollMarks(DrawScope draw, float x, float y, float width, float height) {
        int rows = rowCount();
        if (rows <= 0 || height <= 0.0f || isShowingPlaceholder()) return;
        float scale = height / rows;
        float markHeight = Math.max(2.0f, scale);
        TextLineIndex lines = editorModel().lines();
        int last = Integer.MIN_VALUE;
        if (searchOpened()) {
            CodeSearch matches = matches();
            int current = currentMatch();
            Paint paint = Paint.fill(markColor(searchMatchColor));
            for (int i = 0; i < matches.count(); i++) {
                int pixel = (int) (rowOfLine(lines.lineOf(matches.start(i))) * scale);
                if (pixel == last && i != current) continue;
                last = pixel;
                draw.rect(x, y + pixel, width, markHeight, i == current ? Paint.fill(markColor(currentMatchColor)) : paint);
            }
        } else if (focused()) {
            int[] starts = occurrences();
            Paint paint = Paint.fill(markColor(occurrenceColor));
            for (int i = 0; i < occurrenceCount; i++) {
                int pixel = (int) (rowOfLine(lines.lineOf(starts[i])) * scale);
                if (pixel == last) continue;
                last = pixel;
                draw.rect(x, y + pixel, width, markHeight, paint);
            }
        }
        for (Diagnostic problem : worstByLine.values()) {
            int line = Math.max(1, Math.min(problem.line(), lineCount())) - 1;
            draw.rect(x, y + (int) (rowOfLine(line) * scale), width, markHeight,
                    Paint.fill(markColor(diagnosticColor(problem))));
        }
        if (focused()) {
            float caret = y + (int) (rowOfLine(lines.lineOf(cursorIndex())) * scale);
            draw.rect(x, caret, width, 1.0f, Paint.fill(markColor(textColor())));
        }
    }

    /**
     * @return правило, по которому находятся сворачиваемые блоки
     */
    public FoldingProvider foldingProvider() {
        return foldingProvider;
    }

    /**
     * Ставит правило сворачивания. Обычно его задаёт язык ({@link CodeLanguage#foldingProvider()}).
     *
     * @param provider правило; {@code null} или {@link FoldingProvider#NONE} убирают стрелки
     * @return этот редактор
     */
    public CodeEditor foldingProvider(FoldingProvider provider) {
        FoldingProvider next = provider == null ? FoldingProvider.NONE : provider;
        if (next == foldingProvider) return this;
        foldingProvider = next;
        foldsDirty = true;
        foldsChanged();
        return this;
    }

    /**
     * @return блоки, которые сейчас можно свернуть, по возрастанию первой строки
     */
    public List<CodeFold> folds() {
        int[] ends = foldEnds();
        List<CodeFold> result = new ArrayList<>();
        for (int line = 0; line < ends.length; line++) {
            if (ends[line] >= 0) result.add(new CodeFold(line + 1, ends[line] + 1));
        }
        return result;
    }

    /**
     * @return первые строки свёрнутых блоков, с единицы, по возрастанию
     */
    public List<Integer> foldedLines() {
        foldEnds();
        return collapsed.stream().map(line -> line + 1).toList();
    }

    /**
     * @param line строка с единицы; @return {@code true}, если с неё начинается свёрнутый блок
     */
    public boolean folded(int line) {
        foldEnds();
        return collapsed.contains(line - 1);
    }

    /**
     * @param line строка с единицы; @return {@code true}, если строка спрятана в свёрнутом блоке
     */
    public boolean isLineHidden(int line) {
        return line >= 1 && line <= lineCount() && lineHidden(line - 1);
    }

    /**
     * Сворачивает блок, который начинается на строке. Каретка из спрятанных строк переходит в конец этой строки.
     *
     * @param line строка с единицы
     * @return этот редактор
     */
    public CodeEditor fold(int line) {
        int index = line - 1;
        int[] ends = foldEnds();
        if (index < 0 || index >= ends.length || ends[index] < 0 || !collapsed.add(index)) return this;
        foldsChanged();
        caretOutOfFolds();
        return this;
    }

    /**
     * @param line первая строка свёрнутого блока, с единицы; @return этот редактор
     */
    public CodeEditor unfold(int line) {
        if (collapsed.remove(line - 1)) foldsChanged();
        return this;
    }

    /**
     * @param line строка с единицы; @return этот редактор
     */
    public CodeEditor toggleFold(int line) {
        return folded(line) ? unfold(line) : fold(line);
    }

    /**
     * Сворачивает все блоки. Ctrl+Alt+[.
     */
    public CodeEditor foldAll() {
        int[] ends = foldEnds();
        boolean changed = false;
        for (int line = 0; line < ends.length; line++) {
            if (ends[line] >= 0) changed |= collapsed.add(line);
        }
        if (changed) {
            foldsChanged();
            caretOutOfFolds();
        }
        return this;
    }

    /**
     * Разворачивает все блоки. Ctrl+Alt+].
     */
    public CodeEditor unfoldAll() {
        if (!collapsed.isEmpty()) {
            collapsed.clear();
            foldsChanged();
        }
        return this;
    }

    /**
     * Ctrl+Shift+[: ближайший к каретке ещё не свёрнутый блок.
     */
    private void foldAtCaret() {
        int line = editorModel().lines().lineOf(cursorIndex());
        int[] ends = foldEnds();
        for (int start = Math.min(line, ends.length - 1); start >= 0; start--) {
            if (ends[start] >= line && !collapsed.contains(start)) {
                fold(start + 1);
                return;
            }
        }
    }

    /**
     * Ctrl+Shift+]: блок на строке каретки или ближайший свёрнутый вокруг неё.
     */
    private void unfoldAtCaret() {
        int line = editorModel().lines().lineOf(cursorIndex());
        int[] ends = foldEnds();
        if (collapsed.remove(line)) {
            foldsChanged();
            return;
        }
        for (Integer start = collapsed.lower(line); start != null; start = collapsed.lower(start)) {
            if (start < ends.length && ends[start] >= line) {
                collapsed.remove(start);
                foldsChanged();
                return;
            }
        }
    }

    /**
     * Разворачивает блоки, в которых спрятана строка.
     */
    private void revealLine(int index) {
        if (collapsed == null || collapsed.isEmpty()) return;
        int[] ends = foldEnds();
        if (collapsed.removeIf(start -> start < index && start < ends.length && ends[start] >= index)) foldsChanged();
    }

    private void caretOutOfFolds() {
        TextLineIndex lines = editorModel().lines();
        int line = lines.lineOf(cursorIndex());
        if (lineHidden(line)) cursorIndex(lines.lineEnd(lineOfRow(rowOfLine(line))));
    }

    /**
     * Стрелка влево или вправо попала в спрятанную строку: каретка перешагивает весь блок.
     */
    private void stepOverFold(int before, boolean extend) {
        TextLineIndex lines = editorModel().lines();
        int line = lines.lineOf(cursorIndex());
        if (!lineHidden(line)) return;
        int row = rowOfLine(line);
        int visible = lineOfRow(row);
        int target = lines.lineEnd(visible);
        if (cursorIndex() > before && row + 1 < rowCount()) target = lines.lineStart(lineOfRow(row + 1));
        moveCursor(target, extend, false);
    }

    private void foldsChanged() {
        rowsDirty = true;
        invalidate(InvalidationFlags.LAYOUT);
        invalidate(InvalidationFlags.VISUAL);
    }

    private int[] foldEnds() {
        if (foldsDirty && collapsed != null) {
            foldsDirty = false;
            List<CodeFold> found;
            try {
                found = foldingProvider.folds(text());
            } catch (RuntimeException failure) {
                LOG.debug("CodeEditor folding for '{}' failed: {}", languageId, failure.toString());
                found = List.of();
            }
            int[] ends = CodeFolds.ends(found, lineCount());
            foldEnds = ends;
            int kept = editedFoldLine;
            collapsed.removeIf(start -> start != kept && (start >= ends.length || ends[start] < 0));
            rowsDirty = true;
        }
        return foldEnds;
    }

    /**
     * @return строка текста для каждой строки экрана или {@code null}, если ничего не свёрнуто
     */
    private int[] rows() {
        if (collapsed == null) return null;
        int[] ends = foldEnds();
        if (!rowsDirty) return lineOfRow;
        rowsDirty = false;
        lineOfRow = null;
        rowOfLine = null;
        if (collapsed.isEmpty() || isShowingPlaceholder()) return null;
        int count = ends.length;
        int[] toRow = new int[count];
        int[] toLine = new int[count];
        int row = -1;
        int hiddenUntil = -1;
        for (int line = 0; line < count; line++) {
            if (line <= hiddenUntil) {
                toRow[line] = row;
                continue;
            }
            toLine[++row] = line;
            toRow[line] = row;
            if (ends[line] >= 0 && collapsed.contains(line)) hiddenUntil = ends[line];
        }
        rowOfLine = toRow;
        lineOfRow = Arrays.copyOf(toLine, row + 1);
        return lineOfRow;
    }

    @Override
    protected int rowCount() {
        int[] rows = rows();
        return rows == null ? super.rowCount() : rows.length;
    }

    @Override
    protected int rowOfLine(int line) {
        int[] rows = rows();
        if (rows == null || rowOfLine.length == 0) return line;
        return rowOfLine[Math.max(0, Math.min(line, rowOfLine.length - 1))];
    }

    @Override
    protected int lineOfRow(int row) {
        int[] rows = rows();
        if (rows == null || rows.length == 0) return row;
        return rows[Math.max(0, Math.min(row, rows.length - 1))];
    }

    @Override
    protected void ensureCursorVisible() {
        if (collapsed != null) revealLine(editorModel().lines().lineOf(cursorIndex()));
        super.ensureCursorVisible();
    }

    /**
     * Сдвигает свёрнутые блоки ниже правки. Блок, первая строка которого попала в изменённые строки, переезжает на
     * ближайшую строку с тем же содержимым (так переживают правки из инспектора); если её нет, блок разворачивается.
     */
    private void shiftFolds(TextChange change) {
        if (collapsed == null) return;
        foldsDirty = true;
        rowsDirty = true;
        editedFoldLine = -1;
        if (collapsed.isEmpty()) return;
        String removed = change.removedText();
        String inserted = change.insertedText();
        int first = editorModel().lines().lineOf(change.offset());
        int oldCount = newlines(removed, 0, removed.length()) + 1;
        int newCount = newlines(inserted, 0, inserted.length()) + 1;
        int delta = newCount - oldCount;
        if (oldCount == 1 && delta == 0) {
            editedFoldLine = first;
            return;
        }
        String current = text();
        String before = null;
        int[] oldStarts = null;
        int[] newStarts = null;
        List<Integer> moved = new ArrayList<>(collapsed.size());
        for (int start : collapsed) {
            if (start < first) {
                moved.add(start);
            } else if (start >= first + oldCount) {
                moved.add(start + delta);
            } else {
                if (before == null) {
                    int end = change.offset() + inserted.length();
                    before = current.substring(0, change.offset()) + removed + current.substring(end);
                    oldStarts = CodeFolds.lineStarts(before);
                    newStarts = CodeFolds.lineStarts(current);
                }
                String line = lineOf(before, oldStarts, start);
                int found = -1;
                for (int distance = 0; distance < Math.max(oldCount, newCount) && found < 0; distance++) {
                    for (int candidate : new int[]{start + distance, start - distance}) {
                        if (candidate >= first && candidate < first + newCount && candidate < newStarts.length
                                && lineOf(current, newStarts, candidate).equals(line)) {
                            found = candidate;
                            break;
                        }
                    }
                }
                if (found >= 0) moved.add(found);
                else if (start == first) moved.add(start);
            }
        }
        collapsed.clear();
        collapsed.addAll(moved);
    }

    /**
     * @return строка с нуля, по стрелке или многоточию которой пришёлся щелчок, или {@code -1}
     */
    private int foldClickAt(float rootX, float rootY) {
        if (collapsed == null || foldingProvider == FoldingProvider.NONE || isShowingPlaceholder()) return -1;
        if (rootY < textViewportY() || rootY >= textViewportY() + textViewportHeight()) return -1;
        int row = (int) Math.floor((rootY - textViewportY() + scrollY()) / Math.max(1.0f, effectiveLineHeight()));
        if (row < 0 || row >= rowCount()) return -1;
        int line = lineOfRow(row);
        int[] ends = foldEnds();
        if (line >= ends.length || ends[line] < 0) return -1;
        if (lineNumbersVisible) {
            float right = layoutBounds().x() + leftTextPadding() - GUTTER_PADDING + 1.0f;
            if (rootX >= right - FOLD_COLUMN - 2.0f && rootX < right + 3.0f) return line;
        }
        if (collapsed.contains(line)) {
            float x = foldMarkerX(line);
            if (rootX >= x && rootX < x + foldMarkerWidth() && rootX >= textViewportX()) return line;
        }
        return -1;
    }

    private void setGutterHovered(boolean hovered) {
        if (gutterHovered == hovered) return;
        gutterHovered = hovered;
        invalidate(InvalidationFlags.VISUAL);
    }

    private void renderFoldArrow(DrawScope draw, float x, float y, boolean folded, ColorView color) {
        float cx = x + FOLD_COLUMN * 0.5f;
        float cy = y + effectiveLineHeight() * 0.5f;
        Paint paint = Paint.stroke(color, 1.0f);
        if (folded) {
            draw.line(cx - 1.5f, cy - 3.0f, cx + 1.5f, cy, paint);
            draw.line(cx + 1.5f, cy, cx - 1.5f, cy + 3.0f, paint);
        } else {
            draw.line(cx - 3.0f, cy - 1.5f, cx, cy + 1.5f, paint);
            draw.line(cx, cy + 1.5f, cx + 3.0f, cy - 1.5f, paint);
        }
    }

    /**
     * Многоточие после первой строки свёрнутого блока; щелчок по нему разворачивает блок.
     */
    private void renderFoldMarkers(DrawScope draw) {
        if (collapsed == null || collapsed.isEmpty() || isShowingPlaceholder()) return;
        float lineHeight = effectiveLineHeight();
        float width = foldMarkerWidth();
        draw.pushClip(textViewportX(), textViewportY(), textViewportWidth(), textViewportHeight());
        try {
            for (int row = firstVisibleRow(), last = lastVisibleRow(); row <= last; row++) {
                int line = lineOfRow(row);
                if (!collapsed.contains(line)) continue;
                float x = foldMarkerX(line);
                float y = lineY(line + 1);
                draw.roundedRectFilled(x, y + 1.0f, width, lineHeight - 2.0f, 2.0f, foldMarkerColor);
                draw.text(RichText.plain("..."), x + 3.0f, y, width - 6.0f, lineHeight, Paint.fill(lineNumberColor()));
            }
        } finally {
            draw.popClip();
        }
    }

    private float foldMarkerX(int line) {
        return textIndexX(editorModel().lines().lineEnd(line)) + 4.0f;
    }

    private float foldMarkerWidth() {
        return TextEngine.measureLineWidth("...") + 6.0f;
    }

    /**
     * Открывает полосу поиска над текстом и ставит в неё курсор.
     *
     * @param replace показать и строку замены; у поля только для чтения её нет
     * @return этот редактор
     */
    public CodeEditor openSearch(boolean replace) {
        if (goToLineOpened()) closeGoToLine(false);
        if (searchBar == null) searchBar = new CodeSearchBar(this);
        hideCompletionPopup();
        hideHint();
        searchBar.replaceShown(replace && !readOnly());
        searchBar.show(searchQuery);
        if (!searchOpened()) {
            searchOrigin = selectionStartOrCursor();
            barSlot.set(searchBar.root());
        }
        searchBar.focus(false);
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Команда с клавиатуры: выделенное в одной строке становится запросом.
     */
    private void openSearchAtCaret(boolean replace) {
        String selected = selectedText();
        searchOrigin = selectionStartOrCursor();
        if (!selected.isEmpty() && selected.indexOf('\n') < 0) {
            searchQuery = new CodeSearchQuery(selected, searchQuery.matchCase(), searchQuery.wholeWord(), false);
        }
        int origin = searchOrigin;
        openSearch(replace);
        searchOrigin = origin;
        if (matchCount() > 0) searchTyped(searchQuery);
    }

    /**
     * Закрывает полосу поиска и возвращает курсор в текст; показанное совпадение остаётся выделенным.
     */
    public void closeSearch() {
        if (!searchOpened()) return;
        boolean inside = searchBar.focusInside();
        boolean atMatch = currentMatch() >= 0;
        // Полоса ещё разбирает свою клавишу, поэтому убирается перед следующей раскладкой.
        barSlot.set(null);
        if (inside) returnFocus();
        if (atMatch) select(matchStart, matchEnd);
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    /**
     * @return открыта ли полоса поиска
     */
    public boolean searchOpened() {
        return searchBar != null && barSlot.get() == searchBar.root();
    }

    /**
     * @return набирают ли сейчас в полосе поиска: у самого текста фокуса в это время нет
     */
    public boolean searchFocused() {
        return searchOpened() && searchBar.focusInside();
    }

    /**
     * @return что ищется
     */
    public CodeSearchQuery searchQuery() {
        return searchQuery;
    }

    /**
     * Меняет запрос; каретка остаётся на месте. Совпадения подсвечены, пока открыта полоса поиска.
     *
     * @param query что искать; {@code null} — ничего
     * @return этот редактор
     */
    public CodeEditor searchQuery(CodeSearchQuery query) {
        searchQuery = query == null ? CodeSearchQuery.EMPTY : query;
        replaceProblem = "";
        if (searchBar != null) searchBar.show(searchQuery);
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Запрос набирают в полосе: показывается ближайшее совпадение после места, где поиск открыли.
     */
    void searchTyped(CodeSearchQuery query) {
        searchQuery = query;
        replaceProblem = "";
        CodeSearch matches = matches();
        if (matches.count() > 0) {
            int next = matches.firstFrom(Math.min(searchOrigin, text().length()));
            showMatch(next == matches.count() ? 0 : next);
        } else {
            matchStart = -1;
        }
        invalidate(InvalidationFlags.VISUAL);
    }

    /**
     * @return сколько раз запрос встречается в тексте
     */
    public int matchCount() {
        return matches().count();
    }

    /**
     * @return почему запрос или шаблон замены не работает; пустая строка, если всё в порядке
     */
    public String searchProblem() {
        return replaceProblem.isEmpty() ? matches().problem() : replaceProblem;
    }

    /**
     * Выделяет следующее совпадение; после последнего идёт первое.
     */
    public void findNext() {
        CodeSearch matches = matches();
        if (matches.count() == 0) return;
        int current = currentMatch();
        int next = current >= 0 ? current + 1 : matches.firstFrom(cursorIndex());
        showMatch(next >= matches.count() ? 0 : next);
        searchOrigin = matchStart;
    }

    /**
     * Выделяет предыдущее совпадение; перед первым идёт последнее.
     */
    public void findPrevious() {
        CodeSearch matches = matches();
        if (matches.count() == 0) return;
        int current = currentMatch();
        int previous = (current >= 0 ? current : matches.firstFrom(cursorIndex())) - 1;
        showMatch(previous < 0 ? matches.count() - 1 : previous);
        searchOrigin = matchStart;
    }

    /**
     * Заменяет показанное совпадение и переходит к следующему. Если каретка не на совпадении, только находит его.
     *
     * @param replacement новый текст; при поиске по выражению в нём работают {@code $1}, {@code \n} и {@code \t}
     * @return {@code true}, если совпадение заменено
     */
    public boolean replaceCurrent(String replacement) {
        if (!canMutateText()) return false;
        int current = currentMatch();
        if (current < 0) {
            findNext();
            return false;
        }
        String value;
        try {
            value = matches().replacement(current, replacement == null ? "" : replacement);
        } catch (IllegalArgumentException wrongGroup) {
            replaceProblem = "No such group";
            return false;
        }
        replaceProblem = "";
        int start = matchStart;
        int end = matchEnd;
        edit(TextHistory.EditKind.OTHER, () -> {
            replaceRange(start, end, value);
            moveCursorInEdit(Math.min(text().length(), start + value.length()));
        });
        matchStart = -1;
        findNext();
        return true;
    }

    /**
     * Заменяет все совпадения одним шагом отмены.
     *
     * @param replacement новый текст; при поиске по выражению в нём работают {@code $1}, {@code \n} и {@code \t}
     * @return сколько совпадений заменено
     */
    public int replaceAll(String replacement) {
        CodeSearch matches = matches();
        int count = matches.count();
        if (count == 0 || !canMutateText()) return 0;
        int[] caret = new int[1];
        String value;
        try {
            value = matches.replaceAll(replacement == null ? "" : replacement, cursorIndex(), caret);
        } catch (IllegalArgumentException wrongGroup) {
            replaceProblem = "No such group";
            return 0;
        }
        replaceProblem = "";
        edit(TextHistory.EditKind.OTHER, () -> {
            replaceRange(matches.start(0), matches.end(count - 1), value);
            moveCursorInEdit(Math.max(0, Math.min(caret[0], text().length())));
        });
        matchStart = -1;
        return count;
    }

    /**
     * @return фон полосы поиска
     */
    public MutableColor searchPanelColor() {
        return searchPanelColor;
    }

    /**
     * @return подложка совпадений
     */
    public MutableColor searchMatchColor() {
        return searchMatchColor;
    }

    /**
     * @return подложка показанного совпадения
     */
    public MutableColor currentMatchColor() {
        return currentMatchColor;
    }

    private int selectionStartOrCursor() {
        return hasSelection() ? Math.min(selectionStart(), selectionEnd()) : cursorIndex();
    }

    private CodeSearch matches() {
        long version = editorModel().version();
        if (found == null || version != foundVersion || !searchQuery.equals(foundQuery)) {
            found = CodeSearch.run(text(), searchQuery);
            foundQuery = searchQuery;
            foundVersion = version;
        }
        return found;
    }

    /**
     * @return показанное совпадение, пока каретка с него не ушла, или {@code -1}
     */
    private int currentMatch() {
        if (matchStart < 0 || cursorIndex() != matchEnd) return -1;
        return matches().at(matchStart, matchEnd);
    }

    private void showMatch(int index) {
        CodeSearch matches = matches();
        matchStart = matches.start(index);
        matchEnd = matches.end(index);
        select(matchStart, matchEnd);
        // Совпадение за краем ставится ближе к середине: видно, что вокруг него.
        float lineHeight = effectiveLineHeight();
        float top = editorModel().lines().lineOf(matchStart) * lineHeight;
        float shown = textViewportHeight();
        if (shown > 0.0f && (top < scrollY() || top + lineHeight > scrollY() + shown)) {
            scrollTo(scrollX(), top - (shown - lineHeight) * 0.4f);
        }
        requestCursorFollow();
        invalidate(InvalidationFlags.VISUAL);
    }

    private void updateSearchStatus() {
        String problem = searchProblem();
        if (!problem.isEmpty() || searchQuery.text().isEmpty()) {
            searchBar.status(problem, true);
            return;
        }
        int count = matches().count();
        int current = currentMatch();
        searchBar.status(count == 0 ? "No results" : current < 0 ? count + " found" : current + 1 + " of " + count, count == 0);
    }

    private void renderMatches(DrawScope draw) {
        CodeSearch matches = matches();
        if (matches.count() == 0 || isShowingPlaceholder()) return;
        TextLineIndex lines = editorModel().lines();
        int firstLine = firstVisibleLine();
        int lastLine = lastVisibleLine();
        int from = lines.lineStart(firstLine);
        int to = lines.lineEnd(lastLine);
        int current = currentMatch();
        int index = matches.firstFrom(from);
        if (index > 0 && matches.end(index - 1) > from) index--; // начинается выше, но заходит на экран
        draw.pushClip(textViewportX(), textViewportY(), textViewportWidth(), textViewportHeight());
        try {
            for (; index < matches.count() && matches.start(index) <= to; index++) {
                int start = matches.start(index);
                int end = matches.end(index);
                int last = Math.min(lastLine, lines.lineOf(end));
                for (int line = Math.max(firstLine, lines.lineOf(start)); line <= last; line++) {
                    if (lineHidden(line)) continue;
                    int left = Math.max(start, lines.lineStart(line));
                    int right = Math.min(end, lines.lineEnd(line));
                    if (right < left) continue;
                    draw.rect(textIndexX(left), textIndexY(left), Math.max(2.0f, textRangeWidth(left, right)),
                            effectiveLineHeight(), Paint.fill(index == current ? currentMatchColor : searchMatchColor));
                }
            }
        } finally {
            draw.popClip();
        }
    }

    @Override
    protected float topTextPadding() {
        return super.topTextPadding() + openBarHeight();
    }

    @Override
    public void measure(LayoutContext context) {
        layoutScale = context == null ? 1.0f : context.scale();
        super.measure(context);
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        Widget bar = barSlot.get();
        if (bar == null) return;
        bar.measure(new LayoutContext(bounds.width(), openBarHeight(), layoutScale));
        bar.arrange(new MutableRect(bounds.x(), bounds.y(), bounds.width(), openBarHeight()));
    }

    public CodeEditor convertIndentation(TabStorageMode mode) {
        TabStorageMode normalized = mode == null ? tabStorageMode : mode;
        if (normalized == TabStorageMode.PRESERVE) return this;
        String converted = switch (normalized) {
            case PRESERVE -> text();
            case CONVERT_TABS_TO_SPACES -> text().replace("\t", spaces(tabSize));
            case CONVERT_SPACES_TO_TABS -> convertLeadingSpacesToTabs(text());
        };
        if (!Objects.equals(converted, text())) {
            text(converted);
            requestCursorFollow();
        }
        return this;
    }

    public MutableColor lineNumberColor() {
        return lineNumberColor.value;
    }

    public MutableColor gutterColor() {
        return gutterColor.value;
    }

    public MutableColor diagnosticRowColor() {
        return diagnosticRowColor;
    }

    public MutableColor errorColor() {
        return errorColor;
    }

    public MutableColor warningColor() {
        return warningColor;
    }

    public MutableColor infoColor() {
        return infoColor;
    }

    @Override
    protected float leftTextPadding() {
        return super.leftTextPadding() + (lineNumbersVisible ? gutterWidth() : 0.0f);
    }

    @Override
    public CodeEditor scrollTo(float x, float y) {
        super.scrollTo(x, y);
        updateCompletionAnchorIfOpen();
        return this;
    }

    @Override
    protected void moveCursor(int cursorIndex, boolean extendSelection) {
        super.moveCursor(cursorIndex, extendSelection);
        updateCompletionAnchorIfOpen();
    }

    @Override
    protected void moveCursor(int cursorIndex, boolean extendSelection, int selectionAnchor) {
        super.moveCursor(cursorIndex, extendSelection, selectionAnchor);
        updateCompletionAnchorIfOpen();
    }

    @Override
    protected void moveCursor(int cursorIndex, boolean extendSelection, boolean keepDesiredCursorX) {
        super.moveCursor(cursorIndex, extendSelection, keepDesiredCursorX);
        if (!steppingOverFolds) revealLine(editorModel().lines().lineOf(cursorIndex()));
        updateCompletionAnchorIfOpen();
    }

    @Override
    protected boolean handleKey(int keyCode, int modifiers) {
        if (KeyModifiers.has(modifiers, KeyModifiers.CONTROL) && keyCode == KeyCodes.SPACE) {
            showCompletionPopup();
            return true;
        }
        if (hintPopupOpened() && keyCode == KeyCodes.ESCAPE) {
            hideHint();
            return true;
        }
        if (goToLineOpened() && keyCode == KeyCodes.ESCAPE && !completionPopupOpened()) {
            closeGoToLine(false);
            return true;
        }
        if (searchOpened() && keyCode == KeyCodes.ESCAPE && !completionPopupOpened()) {
            closeSearch();
            return true;
        }
        if (hintPopupOpened() && modifiers == 0 && hintView.selectedAction() != null) {
            if (keyCode == KeyCodes.DOWN || keyCode == KeyCodes.UP) {
                hintView.moveSelection(keyCode == KeyCodes.DOWN ? 1 : -1);
                return true;
            }
            if (keyCode == KeyCodes.ENTER || keyCode == KeyCodes.KEYPAD_ENTER) {
                applyAction(hintView.selectedAction());
                return true;
            }
        }
        if (completionPopupOpened()) {
            switch (keyCode) {
                case KeyCodes.DOWN -> selectedCompletionIndex(selectedCompletionIndex + 1);
                case KeyCodes.UP -> selectedCompletionIndex(selectedCompletionIndex - 1);
                case KeyCodes.PAGE_DOWN -> selectedCompletionIndex(selectedCompletionIndex + maxVisibleCompletionItems);
                case KeyCodes.PAGE_UP -> selectedCompletionIndex(selectedCompletionIndex - maxVisibleCompletionItems);
                case KeyCodes.ENTER, KeyCodes.KEYPAD_ENTER, KeyCodes.TAB -> acceptSelectedCompletion();
                case KeyCodes.ESCAPE -> hideCompletionPopup();
                default -> {
                    return handleEditingKey(keyCode, modifiers);
                }
            }
            return true;
        }
        return handleEditingKey(keyCode, modifiers);
    }

    /**
     * Обычная клавиша: после правки список подсказок обновляется, после перехода каретки — закрывается.
     */
    private boolean handleEditingKey(int keyCode, int modifiers) {
        long version = editorModel().version();
        int cursor = cursorIndex();
        boolean stepping = keyCode == KeyCodes.LEFT || keyCode == KeyCodes.RIGHT;
        steppingOverFolds = stepping;
        boolean handled;
        try {
            handled = super.handleKey(keyCode, modifiers);
        } finally {
            steppingOverFolds = false;
        }
        boolean edited = editorModel().version() != version;
        if (stepping && !edited) stepOverFold(cursor, KeyModifiers.has(modifiers, KeyModifiers.SHIFT));
        if (completionPopupOpened()) {
            if (edited && (keyCode == KeyCodes.BACKSPACE || keyCode == KeyCodes.DELETE)) refreshCompletions();
            else if (edited || cursorIndex() != cursor) hideCompletionPopup();
        }
        // Переход к проблеме сам двигает каретку и открывает окно у неё.
        boolean atHint = hintPinned && cursorIndex() == hintStart;
        if (hintPopupOpened() && !atHint && (edited || cursorIndex() != cursor)) hideHint();
        return handled;
    }

    @Override
    protected void insertCodePoint(int codePoint) {
        long version = editorModel().version();
        int cursor = cursorIndex();
        super.insertCodePoint(codePoint);
        if (editorModel().version() == version && cursorIndex() == cursor) return;
        hideHint();
        if (completionPopupOpened()) refreshCompletions();
        if (!completionPopupOpened() && completionTriggered(codePoint)) refreshCompletions();
    }

    private boolean completionTriggered(int codePoint) {
        if (completionProvider == CompletionProvider.NONE || !Character.isBmpCodePoint(codePoint)) return false;
        try {
            return completionProvider.triggers(contextAt(cursorIndex()), (char) codePoint);
        } catch (RuntimeException failure) {
            LOG.debug("CodeEditor completion for '{}' failed: {}", languageId, failure.toString());
            return false;
        }
    }

    @Override
    protected void handleTabKey(int modifiers) {
        if (!canMutateText()) return;
        if (KeyModifiers.has(modifiers, KeyModifiers.SHIFT)) {
            outdentLines();
            return;
        }
        int[] lines = selectedLines();
        if (hasSelection() && lines[0] != lines[1]) {
            indentLines();
            return;
        }
        insertText(indentUnit());
        convertIndentation(tabStorageMode);
    }

    public CodeEditingRules editingRules() {
        return editingRules;
    }

    /**
     * Задаёт правила комментариев, скобок и автоотступа. {@link #languagePreset} ставит правила языка.
     *
     * @param editingRules правила; {@code null} означает {@link CodeEditingRules#DEFAULT}
     * @return этот редактор
     */
    public CodeEditor editingRules(CodeEditingRules editingRules) {
        this.editingRules = editingRules == null ? CodeEditingRules.DEFAULT : editingRules;
        bracketCacheVersion = -1;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public boolean autoIndent() {
        return autoIndent;
    }

    @XamlProperty(value = "autoIndent", category = "Behavior", defaultValue = "true", description = "Whether Enter keeps and adjusts indentation.")
    public CodeEditor autoIndent(boolean autoIndent) {
        this.autoIndent = autoIndent;
        return this;
    }

    public boolean autoClosePairs() {
        return autoClosePairs;
    }

    @XamlProperty(value = "autoClosePairs", category = "Behavior", defaultValue = "true", description = "Whether brackets and quotes are closed automatically.")
    public CodeEditor autoClosePairs(boolean autoClosePairs) {
        this.autoClosePairs = autoClosePairs;
        return this;
    }

    public MutableColor currentLineColor() {
        return currentLineColor;
    }

    public MutableColor bracketMatchColor() {
        return bracketMatchColor;
    }

    private String indentUnit() {
        return tabInputMode == TabInputMode.INSERT_SPACES ? spaces(tabSize) : "\t";
    }

    @Override
    protected void insertNewline() {
        if (!autoIndent) {
            super.insertNewline();
            return;
        }
        String value = text();
        int start = selectionStart();
        int end = selectionEnd();
        TextLineIndex lines = editorModel().lines();
        int lineStart = lines.lineStart(lines.lineOf(start));
        int lineEnd = lines.lineEnd(lines.lineOf(end));
        String before = value.substring(lineStart, start);
        String after = value.substring(end, lineEnd);
        String indent = leadingWhitespace(before);
        String trimmedBefore = before.stripTrailing();
        char lastBefore = trimmedBefore.isEmpty() ? 0 : trimmedBefore.charAt(trimmedBefore.length() - 1);
        char closer = lastBefore == 0 ? 0 : CodeEditingRules.closerOf(editingRules.bracketPairs(), lastBefore);
        CodeEditingRules.IndentRule rule = editingRules.indentRule();
        boolean increase = closer != 0 || rule.increaseAfter(before);
        String afterTrimmed = after.stripLeading();
        boolean split = (closer != 0 && !afterTrimmed.isEmpty() && afterTrimmed.charAt(0) == closer)
                || rule.splitBetween(before, after);
        String first = "\n" + indent + (increase ? indentUnit() : "");
        // Пробелы после каретки уходят вместе с переносом: новая строка начинается с отступа.
        int replaceEnd = end + (after.length() - afterTrimmed.length());
        replaceRange(start, replaceEnd, split ? first + "\n" + indent : first);
        if (split) editorModel().cursorIndex(start + first.length());
    }

    @Override
    protected void typeText(String typed) {
        if (!autoClosePairs || typed.length() != 1) {
            super.typeText(typed);
            return;
        }
        char c = typed.charAt(0);
        String pairs = editingRules.autoClosePairs();
        String value = text();
        int cursor = cursorIndex();
        char closer = CodeEditingRules.closerOf(pairs, c);
        boolean isCloser = CodeEditingRules.openerOf(pairs, c) != 0;
        if (hasSelection() && closer != 0) {
            // Ввод открывающего символа при выделении оборачивает выделение.
            int start = selectionStart();
            int end = selectionEnd();
            String inner = value.substring(start, end);
            replaceRange(start, end, c + inner + closer);
            editorModel().select(start + 1, start + 1 + inner.length());
            return;
        }
        char next = cursor < value.length() ? value.charAt(cursor) : 0;
        if (isCloser && !hasSelection() && next == c) {
            // Перешагиваем закрывающий символ, который уже стоит справа.
            moveCursorInEdit(cursor + 1);
            return;
        }
        if (closer != 0 && canAutoClose(c, closer, value, cursor)) {
            replaceRange(cursor, cursor, "" + c + closer);
            editorModel().cursorIndex(cursor + 1);
            return;
        }
        super.typeText(typed);
    }

    private boolean canAutoClose(char open, char close, String value, int cursor) {
        char next = cursor < value.length() ? value.charAt(cursor) : 0;
        boolean nextFree = next == 0 || Character.isWhitespace(next)
                || CodeEditingRules.openerOf(editingRules.autoClosePairs(), next) != 0;
        if (!nextFree) return false;
        if (open == close) {
            // Кавычку после буквы не закрываем: это апостроф или конец строки.
            char previous = cursor > 0 ? value.charAt(cursor - 1) : 0;
            return previous == 0 || !(Character.isLetterOrDigit(previous) || previous == open);
        }
        return true;
    }

    @Override
    protected void backspace() {
        if (autoClosePairs && !hasSelection() && canMutateText()) {
            String value = text();
            int cursor = cursorIndex();
            if (cursor > 0 && cursor < value.length()) {
                char closer = CodeEditingRules.closerOf(editingRules.autoClosePairs(), value.charAt(cursor - 1));
                if (closer != 0 && value.charAt(cursor) == closer) {
                    edit(TextHistory.EditKind.DELETE, () -> replaceRange(cursor - 1, cursor + 1, ""));
                    return;
                }
            }
        }
        super.backspace();
    }

    private void moveCursorInEdit(int index) {
        editorModel().cursorIndex(index);
        requestCursorFollow();
        invalidate(InvalidationFlags.VISUAL);
    }

    /**
     * Строки, затронутые выделением: строка, на которой выделение кончается в нулевой колонке, не входит.
     *
     * @return {@code [первая, последняя]}, номера с нуля
     */
    private int[] selectedLines() {
        TextLineIndex lines = editorModel().lines();
        int start = selectionStart();
        int end = selectionEnd();
        int first = lines.lineOf(start);
        int last = lines.lineOf(end);
        if (last > first && lines.lineStart(last) == end) last--;
        return new int[]{first, last};
    }

    /**
     * Заменяет строки {@code first..last} одной правкой и переносит выделение по колонкам: позиции после
     * изменённого начала строки сдвигаются вместе с текстом.
     */
    private void applyLineChanges(int first, int last, List<LineChange> changes) {
        TextLineIndex lines = editorModel().lines();
        int regionStart = lines.lineStart(first);
        int regionEnd = lines.lineEnd(last);
        int anchor = editorModel().hasSelection() ? editorModel().selectionAnchor() : cursorIndex();
        int focus = editorModel().hasSelection() ? editorModel().selectionFocus() : cursorIndex();
        int anchorLine = lines.lineOf(anchor) - first;
        int anchorColumn = anchor - lines.lineStart(lines.lineOf(anchor));
        int focusLine = lines.lineOf(focus) - first;
        int focusColumn = focus - lines.lineStart(lines.lineOf(focus));
        StringBuilder block = new StringBuilder();
        int[] newStarts = new int[changes.size()];
        for (int i = 0; i < changes.size(); i++) {
            if (i > 0) block.append('\n');
            newStarts[i] = regionStart + block.length();
            block.append(changes.get(i).text());
        }
        edit(TextHistory.EditKind.OTHER, () -> {
            replaceRange(regionStart, regionEnd, block.toString());
            int newAnchor = mapPosition(anchorLine, anchorColumn, changes, newStarts);
            int newFocus = mapPosition(focusLine, focusColumn, changes, newStarts);
            if (newAnchor == newFocus) {
                editorModel().cursorIndex(newFocus);
            } else {
                editorModel().select(newAnchor, newFocus);
            }
        });
    }

    private List<String> lineTexts(int first, int last) {
        TextLineIndex lines = editorModel().lines();
        String value = text();
        List<String> result = new ArrayList<>(last - first + 1);
        for (int line = first; line <= last; line++) {
            result.add(value.substring(lines.lineStart(line), lines.lineEnd(line)));
        }
        return result;
    }

    /**
     * Добавляет единицу отступа в начало выделенных строк (пустые строки не трогает).
     */
    public void indentLines() {
        int[] range = selectedLines();
        String unit = indentUnit();
        List<LineChange> changes = new ArrayList<>();
        for (String line : lineTexts(range[0], range[1])) {
            changes.add(line.isEmpty()
                    ? new LineChange(line, 0, 0)
                    : new LineChange(unit + line, 0, unit.length()));
        }
        applyLineChanges(range[0], range[1], changes);
    }

    /**
     * Убирает единицу отступа (табуляцию или до {@code tabSize} пробелов) в начале выделенных строк.
     */
    public void outdentLines() {
        int[] range = selectedLines();
        List<LineChange> changes = new ArrayList<>();
        boolean changed = false;
        for (String line : lineTexts(range[0], range[1])) {
            int remove = 0;
            if (!line.isEmpty() && line.charAt(0) == '\t') {
                remove = 1;
            } else {
                while (remove < line.length() && remove < tabSize && line.charAt(remove) == ' ') remove++;
            }
            changed |= remove > 0;
            changes.add(new LineChange(line.substring(remove), remove, 0));
        }
        if (changed) applyLineChanges(range[0], range[1], changes);
    }

    /**
     * Дублирует выделенные строки ниже; выделение переходит на копию.
     */
    public void duplicateLines() {
        if (!canMutateText()) return;
        int[] range = selectedLines();
        TextLineIndex lines = editorModel().lines();
        int blockStart = lines.lineStart(range[0]);
        int blockEnd = lines.lineEnd(range[1]);
        String block = text().substring(blockStart, blockEnd);
        int anchor = editorModel().hasSelection() ? editorModel().selectionAnchor() : cursorIndex();
        int focus = editorModel().hasSelection() ? editorModel().selectionFocus() : cursorIndex();
        int shift = block.length() + 1;
        edit(TextHistory.EditKind.OTHER, () -> {
            replaceRange(blockEnd, blockEnd, "\n" + block);
            if (anchor == focus) {
                editorModel().cursorIndex(focus + shift);
            } else {
                editorModel().select(anchor + shift, focus + shift);
            }
        });
    }

    /**
     * Переносит выделенные строки на одну строку вверх или вниз.
     *
     * @param direction {@code -1} вверх, {@code 1} вниз
     */
    public void moveLines(int direction) {
        if (!canMutateText()) return;
        int[] range = selectedLines();
        TextLineIndex lines = editorModel().lines();
        int other = direction < 0 ? range[0] - 1 : range[1] + 1;
        if (other < 0 || other >= lines.lineCount()) return;
        String value = text();
        String block = value.substring(lines.lineStart(range[0]), lines.lineEnd(range[1]));
        String neighbour = value.substring(lines.lineStart(other), lines.lineEnd(other));
        int regionStart = lines.lineStart(Math.min(range[0], other));
        int regionEnd = lines.lineEnd(Math.max(range[1], other));
        String replacement = direction < 0 ? block + "\n" + neighbour : neighbour + "\n" + block;
        int shift = direction < 0 ? -(neighbour.length() + 1) : neighbour.length() + 1;
        int anchor = editorModel().hasSelection() ? editorModel().selectionAnchor() : cursorIndex();
        int focus = editorModel().hasSelection() ? editorModel().selectionFocus() : cursorIndex();
        edit(TextHistory.EditKind.OTHER, () -> {
            replaceRange(regionStart, regionEnd, replacement);
            if (anchor == focus) {
                editorModel().cursorIndex(focus + shift);
            } else {
                editorModel().select(anchor + shift, focus + shift);
            }
        });
    }

    /**
     * Комментирует выделенные строки или снимает комментарий, если закомментированы все непустые строки.
     * Строчный комментарий ставится на наименьший отступ; без строчного каждая строка оборачивается блочным.
     */
    public void toggleComment() {
        if (!canMutateText()) return;
        CodeEditingRules rules = editingRules;
        if (!rules.hasLineComment() && !rules.hasBlockComment()) return;
        int[] range = selectedLines();
        List<String> texts = lineTexts(range[0], range[1]);
        int minIndent = Integer.MAX_VALUE;
        boolean allCommented = true;
        boolean anyContent = false;
        for (String line : texts) {
            String trimmed = line.strip();
            if (trimmed.isEmpty()) continue;
            anyContent = true;
            minIndent = Math.min(minIndent, leadingWhitespace(line).length());
            allCommented &= rules.hasLineComment()
                    ? trimmed.startsWith(rules.lineComment())
                    : trimmed.startsWith(rules.blockCommentStart()) && trimmed.endsWith(rules.blockCommentEnd())
                    && trimmed.length() >= rules.blockCommentStart().length() + rules.blockCommentEnd().length();
        }
        if (!anyContent) return;
        List<LineChange> changes = new ArrayList<>(texts.size());
        for (String line : texts) {
            if (line.isBlank()) {
                changes.add(new LineChange(line, line.length(), line.length()));
                continue;
            }
            int indent = leadingWhitespace(line).length();
            if (rules.hasLineComment()) {
                String marker = rules.lineComment();
                if (allCommented) {
                    int remove = marker.length() + (line.startsWith(" ", indent + marker.length()) ? 1 : 0);
                    changes.add(new LineChange(line.substring(0, indent) + line.substring(indent + remove),
                            indent + remove, indent));
                } else {
                    changes.add(new LineChange(line.substring(0, minIndent) + marker + " " + line.substring(minIndent),
                            minIndent, minIndent + marker.length() + 1));
                }
            } else {
                String open = rules.blockCommentStart();
                String close = rules.blockCommentEnd();
                int contentEnd = line.stripTrailing().length();
                if (allCommented) {
                    int innerStart = indent + open.length();
                    if (line.startsWith(" ", innerStart)) innerStart++;
                    int innerEnd = contentEnd - close.length();
                    if (innerEnd > innerStart && line.charAt(innerEnd - 1) == ' ') innerEnd--;
                    innerEnd = Math.max(innerStart, innerEnd);
                    changes.add(new LineChange(line.substring(0, indent) + line.substring(innerStart, innerEnd),
                            innerStart, indent));
                } else {
                    changes.add(new LineChange(line.substring(0, indent) + open + " " + line.substring(indent, contentEnd)
                            + " " + close + line.substring(contentEnd), indent, indent + open.length() + 1));
                }
            }
        }
        applyLineChanges(range[0], range[1], changes);
    }

    /**
     * Находит скобку у каретки (справа, иначе слева) и её пару.
     *
     * @return {@code [позиция скобки, позиция пары]} или {@code null}
     */
    public int[] matchingBracket() {
        long version = editorModel().version();
        int cursor = cursorIndex();
        if (version == bracketCacheVersion && cursor == bracketCacheCursor) return bracketMatch;
        bracketCacheVersion = version;
        bracketCacheCursor = cursor;
        bracketMatch = findMatchingBracket(cursor);
        return bracketMatch;
    }

    private int[] findMatchingBracket(int cursor) {
        String value = text();
        String pairs = editingRules.bracketPairs();
        if (pairs.isEmpty() || value.isEmpty()) return null;
        int[] candidates = {cursor, cursor - 1};
        for (int position : candidates) {
            if (position < 0 || position >= value.length()) continue;
            char c = value.charAt(position);
            char closer = CodeEditingRules.closerOf(pairs, c);
            if (closer != 0) {
                int match = scan(value, position, c, closer, 1);
                return match < 0 ? null : new int[]{position, match};
            }
            char opener = CodeEditingRules.openerOf(pairs, c);
            if (opener != 0) {
                int match = scan(value, position, c, opener, -1);
                return match < 0 ? null : new int[]{position, match};
            }
        }
        return null;
    }

    @Override
    protected void paintContent(DrawScope draw) {
        if (previewPart != null && previewIndex >= partCount(previewPart)) clearPartPreview();
        updateCompletionAnchorIfOpen();
        if (hintPopup.opened()) updateHintAnchor();
        super.paintContent(draw);
        if (previews("CompletionPopup") && !completionPopupOpened()) {
            if (previewCompletions == null) previewCompletions = CodeCompletionList.sample(this);
            previewCompletions.paintSample(draw, textViewportX(), textViewportY(), textViewportWidth(),
                    textViewportHeight(), textIndexX(cursorIndex()), textIndexY(cursorIndex()) + effectiveLineHeight());
        }
        if (barSlot.get() == null) return;
        RectView b = layoutBounds();
        draw.rect(b.x(), b.y(), b.width(), openBarHeight(), Paint.fill(searchPanelColor));
    }

    @Override
    protected ColorView visibleCaretColor() {
        if (!previews("Caret")) return super.visibleCaretColor();
        return styleValue(StyleKeys.CARET_COLOR, previewState,
                styleValue(StyleKeys.ACCENT_COLOR, previewState, caretColor()));
    }

    @Override
    protected void paintSelection(DrawScope draw, float viewportX, float viewportY, float lineHeight) {
        int start = selectionStart();
        int end = selectionEnd();
        if (previews("Selection")) {
            if (!hasSelection()) {
                // Временный фрагмент находится в видимой области и не попадает в историю правок.
                var lines = editorModel().lines();
                for (int row = firstVisibleRow(), last = lastVisibleRow(); row <= last; row++) {
                    if ((row + 1) * lineHeight <= scrollY()) continue;
                    int line = lineOfRow(row);
                    start = lines.lineStart(line);
                    end = lines.lineEnd(line);
                    if (end > start) break;
                }
                if (start == end) return;
            }
        } else if (!hasSelection() || (!focused() && !selectionKeptWithoutFocus())) return;
        ColorView color = styleValue(StyleKeys.CODE_SELECTION_COLOR, selectionState(), selectionColor());
        renderTextSelection(draw, viewportX, viewportY, lineHeight, start, end, color);
    }

    @Override
    protected void renderTextBackground(DrawScope draw) {
        if (revealPreviewLine && textViewportHeight() > 0) {
            revealPreviewLine = false;
            float top = rowOfLine(previewIndex) * effectiveLineHeight();
            float bottom = top + effectiveLineHeight();
            if (top < scrollY()) scrollTo(scrollX(), top);
            else if (bottom > scrollY() + textViewportHeight()) scrollTo(scrollX(), bottom - textViewportHeight());
        }
        renderCodeDecorations(draw);
    }

    /**
     * Рисует слой под текстом: текущую строку, парные скобки, подложку ошибок, номера строк и подчёркивания.
     * Вызывается после фона поля, поэтому видна и при включённом фоне.
     *
     * @param draw область рисования поля
     */
    protected void renderCodeDecorations(DrawScope draw) {
        float viewportY = textViewportY();
        float viewportHeight = textViewportHeight();
        draw.pushClip(layoutBounds().x(), viewportY, layoutBounds().width(), viewportHeight);
        try {
            renderCurrentLine(draw);
            renderDiagnosticRows(draw);
            if (searchOpened()) renderMatches(draw);
            else renderOccurrences(draw);
            renderBracketMatch(draw);
            if (lineNumbersVisible) renderLineNumbers(draw);
            renderFoldMarkers(draw);
            renderDiagnosticUnderlines(draw);
        } finally {
            draw.popClip();
        }
    }

    private void renderCurrentLine(DrawScope draw) {
        if (!focused() || isShowingPlaceholder() || currentLineColor.a() <= 0.0f) return;
        TextLineIndex lines = editorModel().lines();
        if (hasSelection() && lines.lineOf(selectionStart()) != lines.lineOf(selectionEnd())) return;
        float y = textIndexY(cursorIndex());
        if (!lineVisible(y)) return;
        draw.rect(textViewportX(), y, textViewportWidth(), effectiveLineHeight(), Paint.fill(currentLineColor));
    }

    private void renderBracketMatch(DrawScope draw) {
        if (!focused() || isShowingPlaceholder() || hasSelection()) return;
        int[] match = matchingBracket();
        if (match == null) return;
        for (int position : match) {
            if (lineHidden(editorModel().lines().lineOf(position))) continue;
            float y = textIndexY(position);
            if (!lineVisible(y)) continue;
            float x = textIndexX(position);
            float width = Math.max(1.0f, textRangeWidth(position, position + 1));
            draw.rect(x, y, width, effectiveLineHeight(), Paint.stroke(bracketMatchColor, 1.0f));
        }
    }

    protected ColorView diagnosticColor(Diagnostic diagnostic) {
        return switch (diagnostic.severity()) {
            case ERROR -> errorColor;
            case WARNING -> warningColor;
            case INFO -> infoColor;
        };
    }

    private void renderDiagnosticRows(DrawScope draw) {
        for (Diagnostic diagnostic : worstByLine.values()) {
            float y = lineY(diagnostic.line());
            if (!lineVisible(y)) continue;
            ColorView color = diagnostic.severity() == Severity.ERROR ? diagnosticRowColor
                    : CodeCompletionList.faded(diagnosticColor(diagnostic), 0.12f);
            draw.rect(layoutBounds().x(), y, layoutBounds().width(), effectiveLineHeight(), Paint.fill(color));
        }
    }

    private void renderDiagnosticUnderlines(DrawScope draw) {
        for (Diagnostic diagnostic : diagnostics) {
            if (!diagnostic.hasLocation()) continue;
            float y = lineY(diagnostic.line());
            if (!lineVisible(y)) continue;
            int startIndex = lineColumnToIndex(diagnostic.line(), diagnostic.column());
            int endIndex = diagnostic.hasRange()
                    ? lineColumnToIndex(diagnostic.endLine(), diagnostic.endColumn())
                    : lineColumnToIndex(diagnostic.line(), diagnostic.column() + 1);
            float x = textIndexX(startIndex);
            float width = Math.max(DIAGNOSTIC_UNDERLINE_MIN_WIDTH, textRangeWidth(startIndex, endIndex));
            draw.rect(x,
                    y + Math.max(1.0f, effectiveLineHeight() - 2.0f),
                    width,
                    1.0f,
                    Paint.fill(diagnosticColor(diagnostic)));
        }
    }

    private void renderLineNumbers(DrawScope draw) {
        float lineHeight = effectiveLineHeight();
        float gutterRight = layoutBounds().x() + leftTextPadding() - GUTTER_PADDING - foldColumn();
        ColorView gutter = styleValue(StyleKeys.CODE_GUTTER_COLOR, gutterState(), gutterColor());
        draw.rectFilled(layoutBounds().x(), textViewportY(), gutterWidth(), textViewportHeight(), gutter);
        int[] ends = foldEnds();
        int cursorLine = editorModel().lines().lineOf(cursorIndex());
        int hoverLine = hoveredLine();
        WidgetState base = enabled() ? WidgetState.NORMAL : WidgetState.DISABLED;
        ColorView normal = styleValue(StyleKeys.CODE_LINE_NUMBER_COLOR, base, lineNumberColor());
        Paint numberPaint = Paint.fill(normal);
        for (int row = firstVisibleRow(), lastRow = lastVisibleRow(); row <= lastRow; row++) {
            int index = lineOfRow(row);
            int line = index + 1;
            WidgetState state = lineState(index, cursorLine, hoverLine);
            ColorView color = state == base ? normal : styleValue(StyleKeys.CODE_LINE_NUMBER_COLOR, state, normal);
            if (index < ends.length && ends[index] >= 0 && (gutterHovered || collapsed.contains(index))) {
                renderFoldArrow(draw, gutterRight + 1.0f, lineY(line), collapsed.contains(index), color);
            }
            String number = Integer.toString(line);
            float textWidth = TextEngine.measureLineWidth(number);
            float x = gutterRight - textWidth;
            draw.text(RichText.plain(number), x, lineY(line), textWidth, lineHeight, numberPaint.color(color));
            Diagnostic problem = worstByLine.get(line);
            if (problem != null) {
                draw.rect(layoutBounds().x(), lineY(line), GUTTER_MARK, lineHeight, Paint.fill(diagnosticColor(problem)));
            }
        }
    }

    @Override
    protected void textMetricsChanged() {
        super.textMetricsChanged();
        if (lineTokens != null) lineTokens.clearStyledText();
    }

    @Override
    protected void applyTheme() {
        super.applyTheme();
        CodeTheme theme = CodeTheme.DARK;
        for (String kind : TokenKind.STANDARD) {
            ColorView fallback = CodeTheme.DARK.color(kind);
            ColorView value = styleValue(StyleKeys.codeTokenColor(kind), fallback);
            if (value != fallback) theme = theme.with(kind, value);
        }
        if (!theme.equals(styledCodeTheme)) {
            styledCodeTheme = theme;
            invalidate(InvalidationFlags.VISUAL);
        }
    }

    @Override
    protected void drawTextLine(DrawScope draw, int line, float x, float y, float width, float height, boolean placeholder) {
        if (placeholder || tokenizer == CodeTokenizer.NONE) {
            super.drawTextLine(draw, line, x, y, width, height, placeholder);
            return;
        }
        LineTokenCache.Line entry = syntaxLine(line);
        if (entry == null || entry.tokens.length == 0) {
            super.drawTextLine(draw, line, x, y, width, height, false);
            return;
        }
        ColorView color = textColor();
        if (color.r() != styledTextColor.r() || color.g() != styledTextColor.g()
                || color.b() != styledTextColor.b() || color.a() != styledTextColor.a()) {
            styledTextColor.set(color.r(), color.g(), color.b(), color.a());
            lineTokens.clearStyledText();
        }
        CodeTheme theme = effectiveCodeTheme();
        if (!theme.equals(renderedCodeTheme)) {
            renderedCodeTheme = theme;
            lineTokens.clearStyledText();
        }
        if (entry.richText == null) entry.richText = styledLine(lineText(line), entry.tokens);
        TextEngine.drawInline(draw, entry.richText, x, y, width, height, textStyle.fill(WHITE));
    }

    @Override
    protected void textEdited(TextChange change) {
        super.textEdited(change);
        // Вызывается и из конструктора TextArea, до инициализации полей этого класса.
        if (lineTokens == null) return;
        if (tokenizer instanceof CodeLineTokenizer) {
            lineTokens.splice(change.lines(), editorModel().lines().lineCount());
        } else {
            lineTokens.invalidate();
        }
        shiftDiagnostics(change.lines());
        shiftFolds(change);
        scheduleValidation();
    }

    /**
     * Сдвигает диагностику ниже правки на число вставленных или удалённых строк, пока не пришла новая.
     */
    private void shiftDiagnostics(TextLineIndex.LineSplice splice) {
        int delta = splice.newLineCount() - splice.oldLineCount();
        if (delta == 0 || diagnostics.isEmpty()) return;
        int firstAfter = splice.firstLine() + splice.oldLineCount() + 1; // первая строка ниже правки, с единицы
        List<Diagnostic> shifted = new ArrayList<>(diagnostics.size());
        boolean changed = false;
        for (Diagnostic diagnostic : diagnostics) {
            if (diagnostic.hasLocation() && diagnostic.line() >= firstAfter) {
                shifted.add(new Diagnostic(diagnostic.severity(), diagnostic.line() + delta, diagnostic.column(),
                        diagnostic.endLine() + delta, diagnostic.endColumn(), diagnostic.message()));
                changed = true;
            } else {
                shifted.add(diagnostic);
            }
        }
        if (changed) diagnostics(shifted);
    }

    private void scheduleValidation() {
        if (!autoValidate || validator == CodeValidator.NONE) return;
        validationCountdown = validationDelayMs / 1000.0f;
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        barSlot.tick(frame);
        ValidationResult ready = pendingValidation.getAndSet(null);
        if (ready != null) applyValidation(ready);
        float delta = frame == null ? 1.0f / 60.0f : frame.deltaSeconds();
        if (!Float.isFinite(delta) || delta <= 0.0f) delta = 1.0f / 60.0f;
        tickHint(delta);
        if (!collapsed.isEmpty()) revealLine(editorModel().lines().lineOf(cursorIndex()));
        if (searchOpened()) updateSearchStatus();
        if (focused() && reportedCaret != cursorIndex()) {
            reportedCaret = cursorIndex();
            if (caretListener != null) caretListener.accept(reportedCaret);
        }
        // Щелчок мимо закрывает окно сам, без участия редактора.
        if (!activeCompletionItems.isEmpty() && !completionPopupOpened()) hideCompletionPopup();
        if (validationCountdown < 0.0f) return;
        validationCountdown -= delta;
        if (validationCountdown > 0.0f) return;
        validationCountdown = -1.0f;
        runAutoValidation();
    }

    private void runAutoValidation() {
        CodeValidator current = validator;
        if (current == CodeValidator.NONE) return;
        long version = editorModel().version();
        String value = text();
        String id = languageId;
        Executor executor = validationExecutor;
        if (executor == null) {
            applyValidation(new ValidationResult(current, version, validate(current, value, id)));
            return;
        }
        try {
            executor.execute(() -> pendingValidation.set(new ValidationResult(current, version, validate(current, value, id))));
        } catch (RuntimeException failure) {
            LOG.debug("CodeEditor validation executor rejected the task: {}", failure.toString());
            applyValidation(new ValidationResult(current, version, validate(current, value, id)));
        }
    }

    /**
     * Применяет результат, только если текст и проверка не сменились с момента запуска.
     */
    private void applyValidation(ValidationResult result) {
        if (result.validator() != validator || result.version() != editorModel().version()) return;
        validatedVersion = result.version();
        codeDiagnostics(result.diagnostics());
    }

    /**
     * Токены строки для отрисовки: построчный токенизатор разбирает только недостающие строки, токенизатор
     * документа целиком перезапускается после правки.
     */
    private LineTokenCache.Line syntaxLine(int line) {
        try {
            return syntaxLineUnchecked(line);
        } catch (RuntimeException failure) {
            // Сломанный токенизатор не должен ронять кадр: строка рисуется без подсветки.
            logTokenizerFailure(failure);
            lineTokens.invalidate();
            return null;
        }
    }

    private void logTokenizerFailure(RuntimeException failure) {
        long version = editorModel().version();
        if (loggedTokenizerFailureVersion == version) return;
        loggedTokenizerFailureVersion = version;
        LOG.debug("CodeEditor tokenizer for '{}' failed: {}", languageId, failure.toString());
    }

    private LineTokenCache.Line syntaxLineUnchecked(int line) {
        String value = text();
        if (tokenizer instanceof CodeLineTokenizer lineTokenizer) {
            if (!lineTokens.valid()) lineTokens.reset(lineCount());
            if (line >= lineTokens.size()) return null;
            return lineTokens.ensure(line, lineTokenizer, editorModel().lines(), value);
        }
        if (!lineTokens.valid()) {
            lineTokens.fillFromDocument(safeTokenize(value), editorModel().lines(), value);
        }
        return line < lineTokens.size() ? lineTokens.ensure(line, null, editorModel().lines(), value) : null;
    }

    /**
     * Строит строку из фрагментов: текст между токенами цветом поля, токены — своим цветом.
     */
    private RichText styledLine(String lineText, CodeToken[] tokens) {
        FontFace font = fontFace();
        List<TextRun> runs = new ArrayList<>(tokens.length * 2 + 1);
        int position = 0;
        for (CodeToken token : tokens) {
            if (token.startIndex() > position) {
                runs.add(textStyle.run(drawnText(lineText.substring(position, token.startIndex())), font, textColor()));
            }
            ColorView color = tokenColor(token.style());
            runs.add(textStyle.run(drawnText(lineText.substring(token.startIndex(), token.endIndex())), font, color));
            position = token.endIndex();
        }
        if (position < lineText.length()) {
            runs.add(textStyle.run(drawnText(lineText.substring(position)), font, textColor()));
        }
        return new RichText(runs);
    }

    private List<CodeToken> safeTokenize(String value) {
        try {
            List<CodeToken> tokens = tokenizer.tokenize(new CodeTokenizationContext(value, languageId));
            return tokens == null ? List.of() : tokens;
        } catch (RuntimeException failure) {
            logTokenizerFailure(failure);
            return List.of();
        }
    }

    private List<CodeDiagnostic> safeValidate() {
        return validate(validator, text(), languageId);
    }

    private String convertLeadingSpacesToTabs(String value) {
        if (value == null || value.isEmpty()) return "";
        String[] lines = value.split("\n", -1);
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) builder.append('\n');
            String line = lines[i];
            int spaces = 0;
            while (spaces < line.length() && line.charAt(spaces) == ' ') spaces++;
            int tabs = spaces / tabSize;
            int remainder = spaces % tabSize;
            builder.append("\t".repeat(tabs));
            builder.append(" ".repeat(remainder));
            builder.append(line.substring(spaces));
        }
        return builder.toString();
    }

    private String spaces(int count) {
        return " ".repeat(Math.max(0, count));
    }

    private float lineY(int line) {
        int index = Math.max(1, line) - 1;
        if (lineHidden(index)) return Float.NEGATIVE_INFINITY;
        return textViewportY() + rowOfLine(index) * effectiveLineHeight() - scrollY();
    }

    private boolean lineVisible(float y) {
        return y + effectiveLineHeight() >= textViewportY()
                && y <= textViewportY() + textViewportHeight();
    }

    private float gutterWidth() {
        int digits = Math.max(2, Integer.toString(lineCount()).length());
        return Math.max(GUTTER_MIN_WIDTH, digits * TextEngine.measureLineWidth("0") + GUTTER_PADDING * 2.0f) + foldColumn();
    }

    private float foldColumn() {
        return foldingProvider == FoldingProvider.NONE ? 0.0f : FOLD_COLUMN;
    }

    private void updateDirty(String currentText) {
        dirty(!currentText.equals(cleanText));
    }

    private void updateCompletionAnchorIfOpen() {
        if (completionPopupOpened()) {
            updateCompletionAnchor();
        }
    }

    private void updateCompletionAnchor() {
        updateLineMetrics(null);
        int cursor = cursorIndex();
        completionPopup.anchor(textIndexX(cursor), textIndexY(cursor), 1.0f, effectiveLineHeight());
    }

    private void clearSyntaxCache() {
        lineTokens.invalidate();
    }

    public enum TabInputMode {
        INSERT_TAB,
        INSERT_SPACES
    }

    public enum TabStorageMode {
        PRESERVE,
        CONVERT_TABS_TO_SPACES,
        CONVERT_SPACES_TO_TABS
    }

    public enum Severity {
        ERROR,
        WARNING,
        INFO
    }

    /**
     * Новый текст строки и границы её неизменного начала до и после правки.
     */
    private record LineChange(String text, int oldPrefix, int newPrefix) {
    }

    private record ValidationResult(CodeValidator validator, long version, List<CodeDiagnostic> diagnostics) {
    }

    public record Diagnostic(Severity severity,
                             int line,
                             int column,
                             int endLine,
                             int endColumn,
                             String message) {
        public Diagnostic(Severity severity, int line, int column, String message) {
            this(severity, line, column, line, column + 1, message);
        }

        public Diagnostic {
            severity = severity == null ? Severity.ERROR : severity;
            endLine = Math.max(line, endLine);
            endColumn = endLine == line ? Math.max(column, endColumn) : Math.max(1, endColumn);
            message = message == null ? "" : message.trim();
        }

        public static Diagnostic from(CodeDiagnostic diagnostic) {
            if (diagnostic == null) return new Diagnostic(Severity.ERROR, 1, 1, "");
            return new Diagnostic(
                    diagnostic.severity(),
                    diagnostic.line(),
                    diagnostic.column(),
                    diagnostic.endLine(),
                    diagnostic.endColumn(),
                    diagnostic.message());
        }

        public boolean hasLocation() {
            return line >= 1 && column >= 1;
        }

        public boolean hasRange() {
            return hasLocation() && endLine >= line && (endLine > line || endColumn > column);
        }
    }








}
