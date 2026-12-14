package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.EditorDocument;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.xaml.edit.EditorSession;

import java.util.List;

/**
 * Режимы документа. Режим меняет набор панелей, а не документ: виджет собирают в Designer, оживляют в Graph, а XAML
 * показывает текст. Выбор запоминается для каждого документа. Без документа окно показывает только список файлов
 * проекта.
 */
final class DocumentModes {
    /**
     * Раскладка окна проекта, в котором ничего не открыто.
     */
    static final String START_LAYOUT = "Project";
    private final EditorContext context;
    private final DocumentEditor editor;
    private final ComponentView componentView;
    private DocumentView shown;
    /**
     * Создаётся после панелей: к смене режима они уже показывают новый документ.
     */
    DocumentModes(DocumentEditor editor, ComponentView componentView) {
        this.editor = editor;
        this.context = editor.context();
        this.componentView = componentView;
        this.shown = view();
        context.events().on(EditorContext.DocumentChanged.class, event -> {
            shown.entry = componentView.entry().orElse(null);
            shown.animation = componentView.animation().name();
            shown.animationTime = componentView.animation().time();
            shown = view();
            componentView.entry(shown.entry);
            componentView.animation().show(shown.animation, shown.animationTime);
            refresh();
        });
    }

    /**
     * @param session сессия документа или {@code null}
     * @return режимы, которые ему подходят; первый — режим по умолчанию
     */
    static List<Mode> available(EditorSession session) {
        if (session == null) return List.of();
        if (dev.sixik.unigui.xaml.shader.ShaderGraphEdits.isShaderGraph(session.document().root())) {
            return List.of(Mode.SHADER, Mode.XAML);
        }
        return isStruct(session) ? List.of(Mode.FIELDS, Mode.XAML)
                : List.of(Mode.DESIGNER, Mode.GRAPH, Mode.STYLES, Mode.XAML);
    }

    private static boolean isStruct(EditorSession session) {
        return session.document().root().type().local().equals("Struct");
    }

    /**
     * @return состояние вида текущего документа
     */
    static DocumentView viewOf(EditorContext context) {
        EditorDocument document = context.document().orElse(null);
        return context.documents().state(document, DocumentView.class, () -> EditorState.view(context, document));
    }

    /**
     * @return режим текущего документа или {@code null}, если ничего не открыто
     */
    Mode current() {
        List<Mode> modes = available(UiEditor.sessionOf(context));
        if (modes.isEmpty()) return null;
        Mode chosen = view().mode;
        return chosen != null && modes.contains(chosen) ? chosen : modes.get(0);
    }

    /**
     * @return общий вид панелей; нужен тестам
     */
    ComponentView componentView() {
        return componentView;
    }

    /**
     * Включает режим для текущего документа.
     *
     * @param mode режим; неподходящий документу пропускается
     */
    void show(Mode mode) {
        if (!available(UiEditor.sessionOf(context)).contains(mode)) return;
        view().mode = mode;
        // Панель анимаций есть только в Designer: в других режимах запись шла бы незаметно.
        if (mode != Mode.DESIGNER) componentView.animation().recording(false);
        refresh();
    }

    /**
     * Показывает раскладку, которая положена текущему документу.
     */
    void refresh() {
        Mode mode = current();
        String layout = mode != null ? mode.title() : START_LAYOUT;
        if (editor.shell().layoutNames().contains(layout)) editor.shell().switchLayout(layout);
        context.events().post(new Changed(mode));
    }

    /**
     * Возвращает панели текущего режима на свои места.
     */
    void reset() {
        editor.shell().applyLayout(editor.shell().currentLayout());
    }

    private DocumentView view() {
        return viewOf(context);
    }

    /**
     * Режим: одна раскладка каркаса и одна кнопка переключателя.
     */
    enum Mode {
        DESIGNER("Designer", EditorIcons.VIEWPORT),
        GRAPH("Graph", EditorIcons.GRAPH),
        FIELDS("Fields", EditorIcons.STRUCT),
        STYLES("Styles (WIP)", EditorIcons.STYLE),
        SHADER("Shader", EditorIcons.SHADER),
        XAML("XAML", EditorIcons.CODE);

        private final String title;
        private final UiIcon icon;

        Mode(String title, UiIcon icon) {
            this.title = title;
            this.icon = icon;
        }

        /**
         * @return имя режима; оно же имя раскладки
         */
        String title() {
            return title;
        }

        UiIcon icon() {
            return icon;
        }

        /**
         * @return идентификатор команды, включающей режим
         */
        String command() {
            return "view." + title.toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * Окно показывает документ в другом режиме.
     *
     * @param mode режим или {@code null}, если документа нет
     */
    record Changed(Mode mode) {
    }
}
