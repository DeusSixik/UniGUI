package dev.sixik.unigui.editor;

import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editorkit.EditorShell;
import dev.sixik.unigui.editorkit.EditorTheme;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Редактор документа: общий каркас {@link EditorShell} и {@link EditorContext}, через который панели делят документ,
 * выбор и команды.
 *
 * <p>Окно, докинг, меню и клавиши целиком принадлежат каркасу. Этот класс только подключает к нему панели
 * {@link EditorPanel} и команды {@link EditorCommands}, которым нужен контекст.</p>
 *
 * <pre>{@code
 * DocumentEditor editor = DocumentEditor.builder()
 *         .panel(hierarchyPanel).panel(viewportPanel)
 *         .standardCommands()
 *         .frame(frame -> frame.title("My editor")
 *                 .layout("Default", new EditorLayout().left(0.2f, "hierarchy").center("viewport")::build))
 *         .build();
 * Widget root = editor.root();
 * }</pre>
 */
public final class DocumentEditor {
    /**
     * Начало идентификатора команды, открывающей панель: {@code window.open.<id панели>}.
     */
    public static final String OPEN_PANEL = "window.open.";

    private final EditorShell shell;
    private final EditorContext context;
    private final Map<String, EditorPanel> panels;

    private DocumentEditor(EditorShell shell, EditorContext context, Map<String, EditorPanel> panels) {
        this.shell = shell;
        this.context = context;
        this.panels = Map.copyOf(panels);
    }

    /**
     * @return новый билдер со своим контекстом
     */
    public static Builder builder() {
        return new Builder(new EditorContext());
    }

    /**
     * @param context контекст, который нужен частям окна ещё до сборки
     * @return новый билдер
     */
    public static Builder builder(EditorContext context) {
        return new Builder(Objects.requireNonNull(context, "context"));
    }

    /**
     * Кнопка панели инструментов, выполняющая команду: доступность следует за условием команды.
     *
     * @param context контекст редактора
     * @param id      идентификатор команды
     * @param icon    иконка
     * @return кнопка
     * @throws IllegalArgumentException если такой команды нет
     */
    public static ToolButton commandButton(EditorContext context, String id, UiIcon icon) {
        EditorCommand command = context.commands().find(id)
                .orElseThrow(() -> new IllegalArgumentException("Unknown command '" + id + "'"));
        ToolButton button = new ToolButton(icon, command.title());
        button.id("toolbar." + id);
        button.availableWhen(() -> command.enabled(context));
        button.onClick(event -> command.run(context));
        return button;
    }

    /**
     * @return каркас: раскладки, панели, меню, клавиши
     */
    public EditorShell shell() {
        return shell;
    }

    /**
     * @return общие службы редактора
     */
    public EditorContext context() {
        return context;
    }

    /**
     * @param id идентификатор панели
     * @return панель или пусто
     */
    public Optional<EditorPanel> panel(String id) {
        return Optional.ofNullable(panels.get(id));
    }

    /**
     * @return корневой виджет редактора: вставляется в экран
     */
    public Widget root() {
        return shell.root();
    }

    /**
     * Билдер {@link DocumentEditor}.
     */
    public static final class Builder {
        private final EditorContext context;
        private final EditorShell.Builder frame = EditorShell.builder().shortcutsInTextFields();
        private final Map<String, EditorPanel> panels = new HashMap<>();
        private EditorTheme theme = UiEditorTheme.dark();

        private Builder(EditorContext context) {
            this.context = context;
            frame.commands(context.commands().manager()).menusFrom(context.commands()::menuModels);
        }

        /**
         * @param value тема каркаса; панели получают её из контекста
         * @return этот билдер
         */
        public Builder theme(EditorTheme value) {
            this.theme = Objects.requireNonNull(value, "theme");
            return this;
        }

        /**
         * Добавляет панель и команду, открывающую её.
         *
         * @param panel панель
         * @return этот билдер
         * @throws IllegalArgumentException если идентификатор уже занят
         */
        public Builder panel(EditorPanel panel) {
            frame.panel(new EditorShell.Panel(panel.id(), panel.title(), panel.slot(), panel.share(), panel.icon(),
                    panel.closable(), overlay -> {
                // Панелям нужен слой оверлея для меню и диалогов; они берут его из контекста при создании.
                provideOnce(OverlayLayer.class, overlay);
                return panel.create(context);
            }));
            panels.put(panel.id(), panel);
            return this;
        }

        /**
         * Добавляет команду.
         *
         * @param command команда
         * @return этот билдер
         * @throws IllegalArgumentException если идентификатор уже занят
         */
        public Builder command(EditorCommand command) {
            context.commands().register(Objects.requireNonNull(command, "command"));
            return this;
        }

        /**
         * Объявляет меню верхнего уровня; порядок вызовов — порядок в строке меню. Меню без команд тоже показывается.
         *
         * @param names имена меню
         * @return этот билдер
         */
        public Builder menus(String... names) {
            for (String name : names) context.commands().declareMenu(name);
            return this;
        }

        /**
         * Добавляет стандартные команды Save, Undo, Redo, работающие с текущим документом контекста.
         *
         * @return этот билдер
         */
        public Builder standardCommands() {
            command(EditorCommand.builder("file.save").title("Save").menu("File").order(100).shortcut("Ctrl+S")
                    .enabledWhen(ctx -> ctx.commandTarget().map(doc -> doc.canSave() && doc.dirty()).orElse(false))
                    .action(ctx -> ctx.commandTarget().ifPresent(document -> {
                        document.save();
                        // Сохранение не меняет текст, а признак правок во вкладке и строке состояния обновить нужно.
                        ctx.events().post(new EditorContext.DocumentEdited(document));
                    })).build());
            command(EditorCommand.builder("edit.undo").title("Undo").menu("Edit").order(0).shortcut("Ctrl+Z")
                    .enabledWhen(ctx -> ctx.commandTarget().map(EditorDocument::canUndo).orElse(false))
                    .action(ctx -> ctx.commandTarget().ifPresent(EditorDocument::undo)).build());
            return command(EditorCommand.builder("edit.redo").title("Redo").menu("Edit").order(1).shortcut("Ctrl+Y")
                    .enabledWhen(ctx -> ctx.commandTarget().map(EditorDocument::canRedo).orElse(false))
                    .action(ctx -> ctx.commandTarget().ifPresent(EditorDocument::redo)).build());
        }

        /**
         * Настраивает само окно: заголовок, раскладки, панель инструментов, строку состояния.
         *
         * @param configure получает билдер каркаса
         * @return этот билдер
         */
        public Builder frame(Consumer<EditorShell.Builder> configure) {
            configure.accept(frame);
            return this;
        }

        /**
         * @return готовый редактор
         */
        public DocumentEditor build() {
            provideOnce(EditorTheme.class, theme);
            EditorShell shell = frame.theme(theme).build();
            provideOnce(OverlayLayer.class, shell.overlay());
            for (EditorShell.Panel panel : shell.panels()) {
                command(EditorCommand.builder(OPEN_PANEL + panel.id()).title(panel.title())
                        .action(ignored -> shell.openPanel(panel.id())).build());
            }
            return new DocumentEditor(shell, context, panels);
        }

        private <T> void provideOnce(Class<T> type, T service) {
            if (context.service(type).isEmpty()) context.provide(type, service);
        }
    }
}
