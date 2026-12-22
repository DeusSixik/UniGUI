package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.FocusLostEvent;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.widgets.feedback.Popup;
import dev.sixik.unigui.widgets.interaction.CodeDiagnostic;
import dev.sixik.unigui.widgets.interaction.CodeEditor;
import dev.sixik.unigui.widgets.interaction.XmlCodeEditor;
import dev.sixik.unigui.xaml.UiDiagnostic;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.NodePath;
import dev.sixik.unigui.xaml.edit.ResourceCatalog;
import dev.sixik.unigui.xaml.edit.SessionChange;
import dev.sixik.unigui.xaml.text.XamlAssist;
import dev.sixik.unigui.xaml.text.XamlText;

import java.util.ArrayList;
import java.util.List;

/**
 * Текст документа. Набранный текст сессия разбирает после паузы: пока он корректен, документ и все остальные панели
 * следуют за ним; если нет, ошибка попадает в диагностику, а документ остаётся прежним.
 *
 * <p>Каретка и выбор связаны: виджет, в теге которого она стоит, выбран во всех панелях, а выбранный в другой панели
 * виджет показывается в тексте.</p>
 */
final class CodePanel extends SessionPanel {
    private final XmlCodeEditor editor = new XmlCodeEditor();
    private final XamlAssist assist = new XamlAssist(
            () -> session().map(EditorSession::schema).orElseGet(Xaml::defaultSchema),
            () -> session().map(EditorSession::document).orElse(null),
            () -> context().service(ResourceCatalog.class).orElse(ResourceCatalog.NONE));
    private boolean syncing;
    /**
     * Текст, который сессия уже разобрала по просьбе этой панели.
     */
    private String checked = "";

    @Override
    public String id() {
        return UiEditor.CODE;
    }

    @Override
    public String title() {
        return "XAML";
    }

    @Override
    public dev.sixik.unigui.api.render.UiIcon icon() {
        return dev.sixik.unigui.editor.style.EditorIcons.CODE;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.CENTER;
    }

    @Override
    protected Widget build(EditorContext context) {
        editor.layout(style -> style.sizePercent(100.0f, 100.0f));
        // Поле рисует свой фон поверх номеров строк и подсветки ошибок; подложкой служит фон панели.
        editor.themeEnabled(false);
        editor.borderVisible(false);
        editor.overlayScrollBars(false);
        editor.tabInputMode(CodeEditor.TabInputMode.INSERT_SPACES);
        editor.background().set(dev.sixik.unigui.api.math.MutableColor.rgba255(0, 0, 0, 0));
        editor.borderColor().set(dev.sixik.unigui.api.math.MutableColor.rgba255(0, 0, 0, 0));
        editor.textColor().set(EditorStyles.TEXT_PRIMARY);
        editor.gutterColor().set(EditorStyles.BG_PANEL);
        editor.lineNumberColor().set(EditorStyles.TEXT_LABEL);
        editor.codeTheme(EditorStyles.CODE_THEME);
        editor.onTextChanged(event -> {
            if (syncing) return;
            session().ifPresent(session -> session.deferText(editor.text()));
        });
        editor.searchPanelColor().set(EditorStyles.BG_HEADER);
        editor.popupSelectionColor().set(EditorStyles.BG_DROPDOWN_ITEM_HOVER);
        for (Popup popup : List.of(editor.completionPopup(), editor.hintPopup())) {
            popup.background().set(EditorStyles.BG_DROPDOWN_HOST);
            popup.borderColor().set(EditorStyles.BORDER_DROPDOWN_HOST);
        }
        editor.assist(assist);
        // Разбор и проверка — одно действие: сессия и так проверяет документ, повторять это в поле незачем.
        editor.validator(text -> session().map(this::check).orElse(List.of()));
        editor.onCaretMoved(this::selectAt);
        editor.on(FocusLostEvent.TYPE, event -> flush());
        context.events().on(DocumentModes.Changed.class, event -> flush());
        context.events().on(Reveal.class, event -> reveal(event.line(), event.column()));
        context.events().on(Declaration.class, event -> {
            var session = session().orElse(null);
            if (session == null || !shows(session)) return;
            var attribute = assist.scan(editor.text()).find(event.node())
                    .flatMap(element -> element.attribute(event.attribute())).orElse(null);
            if (attribute == null) return;
            editor.revealIndex(attribute.start());
            if (editor.uiContext() != null) editor.uiContext().focusManager().requestFocus(editor);
        });
        return editor;
    }

    private List<CodeDiagnostic> check(EditorSession session) {
        boolean pending = !session.text().equals(checked);
        session.flushText();
        checked = session.text();
        if (pending && editor.focused()) selectAt(editor.cursorIndex());
        List<UiDiagnostic> problems = new ArrayList<>(session.diagnostics(EditorSession.Channel.PARSE));
        problems.addAll(session.diagnostics(EditorSession.Channel.VALIDATION));
        return XamlAssist.locate(editor.text(), problems);
    }

    /**
     * Текст должен стать документом прежде, чем автор продолжит в другом месте.
     */
    private void flush() {
        session().ifPresent(EditorSession::flushText);
    }

    @Override
    protected void leaving(DocumentView previous) {
        flush();
        previous.foldedLines = editor.foldedLines();
    }

    private void reveal(int line, int column) {
        editor.revealPosition(line, column);
        if (editor.uiContext() != null) editor.uiContext().focusManager().requestFocus(editor);
        selectAt(editor.cursorIndex());
    }

    /**
     * Поле хранит переводы строк как {@code \n}, а в файле с Windows они другие.
     */
    private boolean shows(EditorSession session) {
        return editor.text().equals(session.text().replace("\r\n", "\n"));
    }

    /**
     * Выбирает виджет, внутри которого стоит каретка.
     */
    private void selectAt(int caret) {
        EditorSession session = session().orElse(null);
        // Незаконченный текст с деревом не сопоставить: выбор обновится после разбора.
        if (session == null || !shows(session) || !session.flushText()) return;
        XamlText.Element element = assist.scan(editor.text()).elementAt(caret).orElse(null);
        while (element != null && !element.widget()) element = element.parent();
        if (element != null) session.select(element.path());
    }

    /**
     * Показывает в тексте виджет, выбранный в другой панели.
     */
    private void showSelected(EditorSession session) {
        // Во время поиска фокус в полосе поиска, а каретка стоит на совпадении и не должна с него уходить.
        if (editor.focused() || editor.searchFocused() || editor.goToLineFocused() || !shows(session)) return;
        NodePath path = session.selectedPath().orElse(null);
        if (path == null) return;
        XamlText scan = assist.scan(editor.text());
        XamlText.Element element = scan.find(path).orElse(null);
        if (element == null || scan.elementAt(editor.cursorIndex()).orElse(null) == element) return;
        editor.revealIndex(element.start() + 1);
    }

    @Override
    protected void bound(EditorSession next) {
        if (next != null) editor.schema(next.schema());
        editor.unfoldAll();
        pull(next);
        DocumentView view = documentView();
        if (view != null) view.foldedLines.forEach(editor::fold);
        if (next != null) showSelected(next);
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case DOCUMENT_CHANGED, REVERTED -> {
                pull(current);
                showSelected(current);
            }
            case SELECTION_CHANGED -> showSelected(current);
            default -> {
            }
        }
    }

    /**
     * Копирует текст сессии в редактор, если он отличается (правка пришла из инспектора, палитры или отмены).
     */
    private void pull(EditorSession session) {
        String text = session == null ? "" : session.text();
        if (editor.text().equals(text)) return;
        // Отступ как в самом файле; новые файлы пишутся с пробелами.
        editor.tabInputMode(text.contains("\n\t") ? CodeEditor.TabInputMode.INSERT_TAB : CodeEditor.TabInputMode.INSERT_SPACES);
        syncing = true;
        try {
            editor.text(text);
        } finally {
            syncing = false;
        }
    }

    /** Переход к атрибуту в текущем тексте, в том числе после структурных правок. */
    record Declaration(NodePath node, String attribute) {}

    /**
     * Просьба показать место в тексте; отправляется, когда открыт режим XAML.
     *
     * @param line   строка с единицы
     * @param column колонка с единицы
     */
    record Reveal(int line, int column) {
    }
}
