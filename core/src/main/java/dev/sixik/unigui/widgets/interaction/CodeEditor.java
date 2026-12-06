package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.editor.KeyBinding;
import dev.sixik.unigui.api.input.TextChange;
import dev.sixik.unigui.api.input.TextHistory;
import dev.sixik.unigui.api.input.TextLineIndex;
import dev.sixik.unigui.api.input.TextEditorModel;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.TextRun;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Popup;

import dev.sixik.unigui.api.backend.UniGuiLogger;
import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.api.style.StyleKeys;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiExample;
import dev.sixik.unigui.api.docs.WikiMethod;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiParameter;
import dev.sixik.unigui.api.docs.WikiReturn;
import dev.sixik.unigui.api.docs.WikiSection;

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
public class CodeEditor extends TextArea {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.CODE_EDITOR;

    private static final float GUTTER_PADDING = 6.0f;
    private static final float GUTTER_MIN_WIDTH = 28.0f;
    private static final float DIAGNOSTIC_UNDERLINE_MIN_WIDTH = 4.0f;
    private static final float COMPLETION_POPUP_MIN_WIDTH = 160.0f;
    private static final float COMPLETION_POPUP_MAX_WIDTH = 280.0f;
    private static final float COMPLETION_ROW_HEIGHT = 18.0f;
    private static final int DEFAULT_MAX_VISIBLE_COMPLETIONS = 8;

    private final MutableColor lineNumberColor = new MutableColor(0.50f, 0.56f, 0.66f, 0.95f);
    private final MutableColor gutterColor = new MutableColor(0.02f, 0.025f, 0.035f, 0.70f);
    private final MutableColor diagnosticRowColor = new MutableColor(0.95f, 0.18f, 0.18f, 0.16f);
    private final MutableColor errorColor = new MutableColor(1.0f, 0.25f, 0.25f, 0.92f);
    private final MutableColor warningColor = new MutableColor(1.0f, 0.72f, 0.20f, 0.90f);
    private final MutableColor infoColor = new MutableColor(0.32f, 0.68f, 1.0f, 0.85f);
    private final CompletionAnchor completionAnchor = new CompletionAnchor();
    private final VBox completionList = new VBox();
    private final Popup completionPopup = new Popup();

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
    private OverlayLayer attachedCompletionOverlayLayer;
    private List<CompletionItem> activeCompletionItems = List.of();
    private int selectedCompletionIndex;
    private int maxVisibleCompletionItems = DEFAULT_MAX_VISIBLE_COMPLETIONS;
    /** Белая заливка: цвет раскрашенной строки целиком задают её фрагменты (бэкенды умножают цвета). */
    private static final MutableColor WHITE = new MutableColor(1.0f, 1.0f, 1.0f, 1.0f);
    private final LineTokenCache lineTokens = new LineTokenCache();
    /** Переключает строчный (или блочный) комментарий у выделенных строк. Ctrl+/. */
    public static final String COMMAND_TOGGLE_COMMENT = "code.toggleComment";
    /** Дублирует выделенные строки ниже. Ctrl+Shift+D. */
    public static final String COMMAND_DUPLICATE_LINES = "code.duplicateLines";
    /** Переносит выделенные строки вверх. Alt+Up. */
    public static final String COMMAND_MOVE_LINES_UP = "code.moveLinesUp";
    /** Переносит выделенные строки вниз. Alt+Down. */
    public static final String COMMAND_MOVE_LINES_DOWN = "code.moveLinesDown";
    /** Сколько символов просматривать в каждую сторону при поиске парной скобки. */
    private static final int BRACKET_SCAN_LIMIT = 20_000;

    private final MutableColor currentLineColor = new MutableColor(1.0f, 1.0f, 1.0f, 0.045f);
    private final MutableColor bracketMatchColor = new MutableColor(0.55f, 0.75f, 1.0f, 0.55f);
    private CodeEditingRules editingRules = CodeEditingRules.DEFAULT;
    private boolean autoIndent = true;
    private boolean autoClosePairs = true;
    private long bracketCacheVersion = -1;
    private int bracketCacheCursor = -1;
    private int[] bracketMatch;
    /** Цвет текста, с которым построены раскрашенные строки: TextRun хранит снимок цвета. */
    private final MutableColor styledTextColor = new MutableColor(Float.NaN, Float.NaN, Float.NaN, Float.NaN);
    private static final UniGuiLogger LOG = UniGuiRuntime.logger(CodeEditor.class);
    /** Задержка автопроверки по умолчанию после последней правки, мс. */
    public static final int DEFAULT_VALIDATION_DELAY_MS = 300;
    private CodeLanguage language = CodeLanguages.PLAIN;
    /** Тема, заданная явно; {@code null} — тема из стилей. */
    private CodeTheme codeTheme;
    /** Тема из стилей {@code code.token.*} поверх {@link CodeTheme#DARK}. */
    private CodeTheme styledCodeTheme = CodeTheme.DARK;
    /** Тема, с которой построены раскрашенные строки кэша. */
    private CodeTheme renderedCodeTheme;
    private boolean autoValidate = true;
    private int validationDelayMs = DEFAULT_VALIDATION_DELAY_MS;
    /** Сколько секунд осталось до автопроверки; отрицательное — проверка не запланирована. */
    private float validationCountdown = -1.0f;
    private Executor validationExecutor;
    /** Результат фоновой проверки, ждущий применения в {@link #tick}. */
    private final AtomicReference<ValidationResult> pendingValidation = new AtomicReference<>();
    private long validatedVersion = -1L;
    private long loggedTokenizerFailureVersion = -1L;

    public CodeEditor() {
        initializeCodeEditor();
    }

    public CodeEditor(String text) {
        super(text);
        cleanText = text();
        initializeCodeEditor();
    }

    private void initializeCodeEditor() {
        placeholder("Code...");
        editorCommands().register(COMMAND_TOGGLE_COMMENT, "Toggle Comment", this::toggleComment);
        editorCommands().register(COMMAND_DUPLICATE_LINES, "Duplicate Lines", this::duplicateLines);
        editorCommands().register(COMMAND_MOVE_LINES_UP, "Move Lines Up", () -> moveLines(-1));
        editorCommands().register(COMMAND_MOVE_LINES_DOWN, "Move Lines Down", () -> moveLines(1));
        editorCommands().bind(COMMAND_TOGGLE_COMMENT, KeyBinding.of(KeyCodes.SLASH, KeyModifiers.CONTROL, "Ctrl+/"));
        editorCommands().bind(COMMAND_DUPLICATE_LINES, KeyBinding.of(KeyCodes.D, KeyModifiers.CONTROL | KeyModifiers.SHIFT));
        editorCommands().bind(COMMAND_MOVE_LINES_UP, KeyBinding.of(KeyCodes.UP, KeyModifiers.ALT));
        editorCommands().bind(COMMAND_MOVE_LINES_DOWN, KeyBinding.of(KeyCodes.DOWN, KeyModifiers.ALT));
        currentLineColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        bracketMatchColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        completionList.spacing(1.0f);
        completionPopup.anchor(completionAnchor)
                .content(completionList)
                .padding(EdgeInsets.all(2.0f))
                .offset(0.0f, 2.0f)
                .closeOnOutsideClick(true);
        onTextChanged(event -> updateDirty(event.newText()));
        lineNumberColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        gutterColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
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
    @XamlProperty(value = "fontSize", category = "Appearance", defaultValue = "10", description = "Default editor text size in UI pixels.")
    public CodeEditor fontSize(float pixelSize) {
        super.fontSize(pixelSize);
        clearSyntaxCache();
        return this;
    }

    @Override
    public CodeEditor font(FontFace font, float pixelSize) {
        super.font(font, pixelSize);
        clearSyntaxCache();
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

    /** @return язык редактора; {@link CodeLanguages#PLAIN}, если язык не задан */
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

    /** Общая часть {@link #language(CodeLanguage)} и пресета {@code NONE}, который сохраняет пустой id. */
    CodeEditor applyLanguage(CodeLanguage language, String id, CodeTokenizer tokenizer) {
        this.language = language;
        languageId(id);
        tokenizer(tokenizer);
        editingRules(language.editingRules());
        completionProvider(language.completionProvider());
        validator(language.validator());
        return this;
    }

    private static CodeTokenizer documentTokenizer(CodeLineTokenizer lineTokenizer) {
        if (lineTokenizer == null) return CodeTokenizer.NONE;
        if (lineTokenizer instanceof CodeTokenizer tokenizer) return tokenizer;
        return new LineTokenizerAdapter(lineTokenizer);
    }

    /** @return идентификатор языка для XAML-атрибута {@code language} */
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

    /** @return явно заданная тема подсветки или {@code null}, если цвета берутся из стилей */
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

    /** @return тема, которой рисуется подсветка сейчас */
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

    /** @return исполнитель фоновой проверки или {@code null}, если проверка идёт в кадре */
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

    /** @return версия текста, для которой показана диагностика автопроверки; {@code -1}, если её не было */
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
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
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
        return explicitCompletionOverlayLayer == null ? findTopmostOverlayLayer() : explicitCompletionOverlayLayer;
    }

    public CodeEditor completionOverlayLayer(OverlayLayer overlayLayer) {
        if (explicitCompletionOverlayLayer == overlayLayer) return this;
        explicitCompletionOverlayLayer = overlayLayer;
        syncCompletionAttachment();
        if (!activeCompletionItems.isEmpty() && attachedCompletionOverlayLayer != null) {
            completionPopup.open();
        }
        return this;
    }

    public Popup completionPopup() {
        return completionPopup;
    }

    public boolean completionPopupOpened() {
        return completionPopup.opened() && attachedCompletionOverlayLayer != null;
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
        rebuildCompletionList();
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

    public CodeEditor showCompletionPopup() {
        List<CompletionItem> items = completionItems();
        if (items.isEmpty()) {
            return hideCompletionPopup();
        }
        int limit = Math.min(items.size(), maxVisibleCompletionItems);
        activeCompletionItems = List.copyOf(items.subList(0, limit));
        selectedCompletionIndex = Math.max(0, Math.min(selectedCompletionIndex, activeCompletionItems.size() - 1));
        updateCompletionAnchor();
        rebuildCompletionList();
        syncCompletionAttachment();
        if (attachedCompletionOverlayLayer != null) {
            completionPopup.open();
        } else {
            completionPopup.close();
        }
        return this;
    }

    public CodeEditor hideCompletionPopup() {
        completionPopup.close();
        activeCompletionItems = List.of();
        selectedCompletionIndex = 0;
        completionList.clearChildren();
        detachCompletionPopup();
        return this;
    }

    public CodeEditor acceptSelectedCompletion() {
        if (activeCompletionItems.isEmpty()) return this;
        return acceptCompletion(activeCompletionItems.get(selectedCompletionIndex));
    }

    public CodeEditor scrollToLine(int line) {
        int target = Math.max(1, Math.min(line, lineCount()));
        scrollTo(scrollX(), (target - 1) * effectiveLineHeight());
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
            LOG.debug("CodeEditor validator for '{}' failed: {}", languageId, failure.toString());
            return List.of();
        }
    }

    public CodeEditor acceptCompletion(CompletionItem item) {
        if (item == null || item.insertText().isEmpty()) return this;
        if (item.hasReplacementRange()) {
            int start = TextEditorModel.clampToCodePointBoundary(text(), item.replaceStart());
            int end = TextEditorModel.clampToCodePointBoundary(text(), item.replaceEnd());
            editorModel().select(Math.min(start, end), Math.max(start, end));
        }
        insertText(item.insertText());
        hideCompletionPopup();
        return this;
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
        return lineNumberColor;
    }

    public MutableColor gutterColor() {
        return gutterColor;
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
        updateCompletionAnchorIfOpen();
    }

    @Override
    protected boolean handleKey(int keyCode, int modifiers) {
        if (KeyModifiers.has(modifiers, KeyModifiers.CONTROL) && keyCode == KeyCodes.SPACE) {
            showCompletionPopup();
            return true;
        }
        if (completionPopupOpened()) {
            if (keyCode == KeyCodes.DOWN) {
                selectedCompletionIndex(selectedCompletionIndex + 1);
                return true;
            }
            if (keyCode == KeyCodes.UP) {
                selectedCompletionIndex(selectedCompletionIndex - 1);
                return true;
            }
            if (keyCode == KeyCodes.ENTER || keyCode == KeyCodes.KEYPAD_ENTER || keyCode == KeyCodes.TAB) {
                acceptSelectedCompletion();
                return true;
            }
            if (keyCode == KeyCodes.ESCAPE) {
                hideCompletionPopup();
                return true;
            }
        }
        return super.handleKey(keyCode, modifiers);
    }

    @Override
    protected void insertText(String text) {
        boolean wasOpen = completionPopupOpened();
        super.insertText(text);
        if (wasOpen) {
            hideCompletionPopup();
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

    // ------------------------------------------------------------------ правила редактирования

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

    // ------------------------------------------------------------------ операции над строками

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

    /** Новый текст строки и границы её неизменного начала до и после правки. */
    private record LineChange(String text, int oldPrefix, int newPrefix) {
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

    private static int mapPosition(int line, int column, List<LineChange> changes, int[] newStarts) {
        int index = Math.max(0, Math.min(line, changes.size() - 1));
        LineChange change = changes.get(index);
        int mapped = column >= change.oldPrefix()
                ? column - change.oldPrefix() + change.newPrefix()
                : Math.min(column, change.newPrefix());
        return newStarts[index] + Math.max(0, Math.min(mapped, change.text().length()));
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

    /** Добавляет единицу отступа в начало выделенных строк (пустые строки не трогает). */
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

    /** Убирает единицу отступа (табуляцию или до {@code tabSize} пробелов) в начале выделенных строк. */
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

    /** Дублирует выделенные строки ниже; выделение переходит на копию. */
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

    private static String leadingWhitespace(String line) {
        int end = 0;
        while (end < line.length() && (line.charAt(end) == ' ' || line.charAt(end) == '\t')) end++;
        return line.substring(0, end);
    }

    // ------------------------------------------------------------------ парные скобки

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

    @Override
    protected void renderContent(RenderContext context) {
        updateCompletionAnchorIfOpen();
        super.renderContent(context);
    }

    @Override
    protected void renderTextBackground(DrawScope draw) {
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
            renderBracketMatch(draw);
            if (lineNumbersVisible) renderLineNumbers(draw);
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
        for (Diagnostic diagnostic : diagnostics) {
            if (!diagnostic.hasLocation()) continue;
            float y = lineY(diagnostic.line());
            if (!lineVisible(y)) continue;
            draw.rect(layoutBounds().x(), y, layoutBounds().width(), effectiveLineHeight(), Paint.fill(diagnosticRowColor));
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
        int firstLine = Math.max(1, (int) Math.floor(scrollY() / Math.max(1.0f, lineHeight)) + 1);
        int lastLine = Math.min(lineCount(), (int) Math.ceil((scrollY() + textViewportHeight()) / Math.max(1.0f, lineHeight)) + 1);
        float gutterRight = layoutBounds().x() + leftTextPadding() - GUTTER_PADDING;
        draw.rect(layoutBounds().x(), textViewportY(), gutterWidth(), textViewportHeight(), Paint.fill(gutterColor));
        for (int line = firstLine; line <= lastLine; line++) {
            String number = Integer.toString(line);
            float textWidth = TextEngine.measureLineWidth(number);
            float x = gutterRight - textWidth;
            draw.text(RichText.plain(number), x, lineY(line), textWidth, lineHeight, Paint.fill(lineNumberColor));
        }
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
        TextEngine.drawInline(draw, entry.richText, x, y, width, height, Paint.fill(WHITE));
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
        scheduleValidation();
    }

    /** Сдвигает диагностику ниже правки на число вставленных или удалённых строк, пока не пришла новая. */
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
        ValidationResult ready = pendingValidation.getAndSet(null);
        if (ready != null) applyValidation(ready);
        if (validationCountdown < 0.0f) return;
        float delta = frame == null ? 1.0f / 60.0f : frame.deltaSeconds();
        if (!Float.isFinite(delta) || delta <= 0.0f) delta = 1.0f / 60.0f;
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

    /** Применяет результат, только если текст и проверка не сменились с момента запуска. */
    private void applyValidation(ValidationResult result) {
        if (result.validator() != validator || result.version() != editorModel().version()) return;
        validatedVersion = result.version();
        codeDiagnostics(result.diagnostics());
    }

    private record ValidationResult(CodeValidator validator, long version, List<CodeDiagnostic> diagnostics) {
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

    /** Строит строку из фрагментов: текст между токенами цветом поля, токены — своим цветом. */
    private RichText styledLine(String lineText, CodeToken[] tokens) {
        FontFace font = fontFace();
        float size = fontSize();
        List<TextRun> runs = new ArrayList<>(tokens.length * 2 + 1);
        int position = 0;
        for (CodeToken token : tokens) {
            if (token.startIndex() > position) {
                runs.add(new TextRun(lineText.substring(position, token.startIndex()), font, size, textColor()));
            }
            ColorView color = tokenColor(token.style());
            runs.add(new TextRun(lineText.substring(token.startIndex(), token.endIndex()), font, size, color));
            position = token.endIndex();
        }
        if (position < lineText.length()) {
            runs.add(new TextRun(lineText.substring(position), font, size, textColor()));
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
        return textViewportY() + (Math.max(1, line) - 1) * effectiveLineHeight() - scrollY();
    }

    private boolean lineVisible(float y) {
        return y + effectiveLineHeight() >= textViewportY()
                && y <= textViewportY() + textViewportHeight();
    }

    private float gutterWidth() {
        int digits = Math.max(2, Integer.toString(lineCount()).length());
        return Math.max(GUTTER_MIN_WIDTH, digits * TextEngine.measureLineWidth("0") + GUTTER_PADDING * 2.0f);
    }

    private void updateDirty(String currentText) {
        dirty(!currentText.equals(cleanText));
    }

    private void rebuildCompletionList() {
        completionList.clearChildren();
        float width = completionPopupWidth();
        completionList.layout(style -> style
                .size(width, activeCompletionItems.size() * COMPLETION_ROW_HEIGHT)
                .flexGrow(0.0f)
                .flexShrink(0.0f));
        for (int i = 0; i < activeCompletionItems.size(); i++) {
            CompletionItem item = activeCompletionItems.get(i);
            Button button = new Button(completionLabel(item));
            button.textPadding(5.0f, 2.0f);
            button.backgroundVisible(true);
            button.borderVisible(false);
            if (i == selectedCompletionIndex) {
                button.background().set(0.11f, 0.24f, 0.34f, 0.96f);
            } else {
                button.background().set(0.035f, 0.040f, 0.052f, 0.94f);
            }
            button.layout(style -> style
                    .size(width, COMPLETION_ROW_HEIGHT)
                    .flexGrow(0.0f)
                    .flexShrink(0.0f));
            button.onClick(event -> acceptCompletion(item));
            completionList.addChild(button);
        }
        completionList.invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    private RichText completionLabel(CompletionItem item) {
        if (item.detail().isEmpty()) return item.label();
        return item.label()
                .append(RichText.plain("  "))
                .append(item.detail());
    }

    private float completionPopupWidth() {
        float baseWidth = Math.max(COMPLETION_POPUP_MIN_WIDTH, textViewportWidth());
        return Math.min(COMPLETION_POPUP_MAX_WIDTH, baseWidth);
    }

    private void updateCompletionAnchorIfOpen() {
        if (completionPopupOpened()) {
            updateCompletionAnchor();
        }
    }

    private void updateCompletionAnchor() {
        updateLineMetrics(null);
        int cursor = cursorIndex();
        completionAnchor.update(textIndexX(cursor), textIndexY(cursor), 1.0f, effectiveLineHeight());
        completionPopup.invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    private void syncCompletionAttachment() {
        if (activeCompletionItems.isEmpty()) {
            if (!completionPopup.opened()) {
                detachCompletionPopup();
            }
            return;
        }
        OverlayLayer targetOverlay = completionOverlayLayer();
        if (targetOverlay == null) {
            detachCompletionPopup();
            return;
        }
        if (attachedCompletionOverlayLayer != targetOverlay) {
            detachCompletionPopup();
            attachedCompletionOverlayLayer = targetOverlay;
            attachedCompletionOverlayLayer.addOverlay(completionPopup);
        }
    }

    private void detachCompletionPopup() {
        if (attachedCompletionOverlayLayer != null) {
            attachedCompletionOverlayLayer.removeOverlay(completionPopup);
            attachedCompletionOverlayLayer = null;
        }
    }

    private OverlayLayer findTopmostOverlayLayer() {
        OverlayLayer result = null;
        Widget current = this;
        while (current != null) {
            if (current instanceof OverlayLayer layer) {
                result = layer;
            }
            current = current.parent();
        }
        return result;
    }

    private void clearSyntaxCache() {
        lineTokens.invalidate();
    }

    private static List<Diagnostic> normalizeDiagnostics(List<Diagnostic> diagnostics) {
        if (diagnostics == null || diagnostics.isEmpty()) return List.of();
        List<Diagnostic> normalized = new ArrayList<>(diagnostics.size());
        for (Diagnostic diagnostic : diagnostics) {
            if (diagnostic != null) normalized.add(diagnostic);
        }
        return List.copyOf(normalized);
    }

    private static final class CompletionAnchor extends WidgetBase {
        private float desiredWidth = 1.0f;
        private float desiredHeight = TextRun.DEFAULT_PIXEL_SIZE;

        private void update(float x, float y, float width, float height) {
            desiredWidth = Math.max(1.0f, width);
            desiredHeight = Math.max(1.0f, height);
            mutableLayoutBounds().set(x, y, desiredWidth, desiredHeight);
            setDesiredSize(desiredWidth, desiredHeight);
        }

        @Override
        public void measure(LayoutContext context) {
            setDesiredSize(desiredWidth, desiredHeight);
        }

        @Override
        public void arrange(RectView bounds) {
            mutableLayoutBounds().set(bounds);
        }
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

        public boolean hasLocation() {
            return line >= 1 && column >= 1;
        }

        public boolean hasRange() {
            return hasLocation() && endLine >= line && (endLine > line || endColumn > column);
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
    }
}