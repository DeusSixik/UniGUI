package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.editor.*;
import dev.sixik.unigui.editorkit.EditorLayout;
import dev.sixik.unigui.editorkit.EditorShell;
import dev.sixik.unigui.editorkit.EditorTheme;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.ResourceCatalog;
import dev.sixik.unigui.xaml.edit.SessionChange;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.pack.PackLibrary;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.project.ProjectAutosave;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Редактор интерфейса: одно окно для экранов, виджетов с графом и структур.
 *
 * <pre>{@code
 * // Проект целиком: файлы в Content Browser, открытые документы вкладками
 * Project project = Project.open(folder);
 * DocumentEditor editor = UiEditor.project(project, folder, folder.resolveSibling("shop.zip"));
 *
 * // Один файл без проекта
 * DocumentEditor single = UiEditor.shell(new XamlEditorDocument("demo", "Demo",
 *         EditorSession.open(DocumentSource.file(path))));
 * screenRoot.addChild(single.root());
 * }</pre>
 *
 * <p>Документ показывается в одном из режимов: Designer (расстановка виджетов), Graph (контракт и поведение), Styles,
 * XAML (текст), а у структуры — Fields. Режим меняет только набор панелей: все они работают с одной
 * {@link EditorSession}, поэтому правка видна везде, попадает в общую историю отмены и сохраняется командой
 * File → Save.</p>
 */
public final class UiEditor {
    /**
     * Идентификатор панели иерархии.
     */
    public static final String HIERARCHY = "hierarchy";
    /**
     * Идентификатор панели палитры.
     */
    public static final String PALETTE = "palette";
    /**
     * Идентификатор панели свойств.
     */
    public static final String INSPECTOR = "inspector";
    /**
     * Идентификатор панели предпросмотра.
     */
    public static final String VIEWPORT = "viewport";
    /**
     * Идентификатор панели текста.
     */
    public static final String CODE = "code";
    /**
     * Идентификатор панели диагностики.
     */
    public static final String DIAGNOSTICS = "diagnostics";
    /**
     * Идентификатор панели контракта: параметры, переменные и события виджета.
     */
    public static final String CONTRACT = ContractPanel.ID;
    /**
     * Идентификатор панели графа поведения.
     */
    public static final String GRAPH = GraphPanel.ID;
    /**
     * Идентификатор панели запуска: примерные значения и отправка событий.
     */
    public static final String RUN = RunPanel.ID;
    /**
     * Идентификатор журнала: события, Print и ошибки графа.
     */
    public static final String LOG = OutputLogPanel.ID;
    /**
     * Поиск по проекту.
     */
    public static final String FIND = FindPanel.ID;
    /**
     * Идентификатор панели полей структуры.
     */
    public static final String STRUCT = StructPanel.ID;
    /**
     * Идентификатор панели стилей.
     */
    public static final String STYLES = StylePanel.ID;
    /**
     * Идентификатор панели анимаций.
     */
    public static final String ANIMATIONS = AnimationsPanel.ID;
    /**
     * Идентификатор полотна графа шейдера.
     */
    public static final String SHADER_GRAPH = ShaderGraphPanel.ID;
    /**
     * Идентификатор настроек и параметров графа шейдера.
     */
    public static final String SHADER_SETTINGS = ShaderSettingsPanel.ID;
    /**
     * Идентификатор предпросмотра шейдера.
     */
    public static final String SHADER_PREVIEW = ShaderPreviewPanel.ID;
    /**
     * Идентификатор обозревателя файлов; есть только в редакторе проекта.
     */
    public static final String CONTENT = ContentBrowser.ID;

    /**
     * Имя раскладки режима Designer: предпросмотр в центре.
     */
    public static final String DESIGNER_LAYOUT = DocumentModes.Mode.DESIGNER.title();
    /**
     * Имя раскладки режима Graph: граф в центре, контракт слева.
     */
    public static final String GRAPH_LAYOUT = DocumentModes.Mode.GRAPH.title();
    /**
     * Имя раскладки режима Styles: предпросмотр и стили.
     */
    public static final String STYLES_LAYOUT = DocumentModes.Mode.STYLES.title();
    /**
     * Имя раскладки режима Fields: поля структуры.
     */
    public static final String FIELDS_LAYOUT = DocumentModes.Mode.FIELDS.title();
    /**
     * Имя раскладки режима XAML: текст в центре.
     */
    public static final String XAML_LAYOUT = DocumentModes.Mode.XAML.title();
    /**
     * Имя раскладки графа шейдера: полотно в центре, настройки слева, предпросмотр справа.
     */
    public static final String SHADER_LAYOUT = DocumentModes.Mode.SHADER.title();

    private UiEditor() {
    }

    /**
     * Собирает редактор одного документа.
     *
     * @param document документ XAML
     * @return редактор; его {@link DocumentEditor#root()} вставляется в экран
     */
    public static DocumentEditor shell(XamlEditorDocument document) {
        return shell(document, LoadOptions.DEFAULT, UiEditorTheme.dark(), builder -> builder);
    }

    /**
     * Собирает редактор одного документа с настройками предпросмотра и темой.
     *
     * @param document       документ XAML
     * @param previewOptions настройки загрузки предпросмотра: резолвер текстур, команды, источники привязок
     * @param theme          тема окна
     * @param customize      позволяет добавить панели, команды и раскладки до сборки
     * @return редактор
     */
    public static DocumentEditor shell(XamlEditorDocument document, LoadOptions previewOptions, EditorTheme theme,
                                       Function<DocumentEditor.Builder, DocumentEditor.Builder> customize) {
        ComponentView view = new ComponentView();
        DocumentEditor.Builder builder = common(new EditorContext(), document.title(), previewOptions, theme, view);
        DocumentEditor editor = finish(customize.apply(layouts(builder, DIAGNOSTICS)).build(), view);
        editor.context().document(document);
        return editor;
    }

    /**
     * Собирает редактор проекта, который сохраняется в папку проектов библиотеки, а экспортируется в её папку паков:
     * экспортированный пак игра подхватывает сама.
     *
     * @param project проект
     * @param library библиотека с папками {@code projects/} и {@code packs/}
     * @return редактор
     */
    public static DocumentEditor project(Project project, PackLibrary library) {
        return project(project, library, LoadOptions.DEFAULT, UiEditorTheme.dark(), builder -> builder);
    }

    /**
     * Собирает редактор проекта библиотеки с настройками предпросмотра и темой. Проект лежит в
     * {@code projects/<пространство имён>}, а экспортируется в {@code packs/<пространство имён>.zip}; если в настройках
     * пака сменить пространство имён, проект остаётся в своей папке, а пак экспортируется под новым именем.
     *
     * @param project        проект
     * @param library        библиотека с папками {@code projects/} и {@code packs/}
     * @param previewOptions настройки загрузки предпросмотра
     * @param theme          тема окна
     * @param customize      позволяет добавить панели, команды и раскладки до сборки
     * @return редактор
     */
    public static DocumentEditor project(Project project, PackLibrary library, LoadOptions previewOptions,
                                         EditorTheme theme,
                                         Function<DocumentEditor.Builder, DocumentEditor.Builder> customize) {
        return project(project, library.projects().resolve(project.manifest().id()), library, previewOptions, theme,
                customize, null);
    }

    /**
     * Собирает редактор проекта библиотеки, который умеет переходить к другим её проектам: в меню File появляются
     * New Project, Open Project (с импортом готовых паков из {@code packs/}).
     *
     * @param project        проект
     * @param folder         его папка; после смены пространства имён она не совпадает с ним
     * @param library        библиотека
     * @param previewOptions настройки загрузки предпросмотра
     * @param theme          тема окна
     * @param customize      позволяет добавить панели, команды и раскладки до сборки
     * @param opener         показывает другой проект или {@code null}, если переходить нельзя
     * @return редактор
     */
    public static DocumentEditor project(Project project, Path folder, PackLibrary library, LoadOptions previewOptions,
                                         EditorTheme theme,
                                         Function<DocumentEditor.Builder, DocumentEditor.Builder> customize,
                                         ProjectOpener opener) {
        Function<DocumentEditor.Builder, DocumentEditor.Builder> withProjects = opener == null ? customize
                : builder -> customize.apply(builder
                .command(EditorCommand.builder("file.newProject").title("New Project").menu("File").order(1)
                        .action(ctx -> switcher(ctx, library, folder, opener).showCreate(ctx)).build())
                .command(EditorCommand.builder("file.openProject").title("Open Project").menu("File").order(2)
                        .action(ctx -> switcher(ctx, library, folder, opener).showOpen(ctx)).build()));
        DocumentEditor editor = build(project, folder, namespace -> library.packs().resolve(namespace + ".zip"), previewOptions, theme,
                withProjects);
        // Окно проекта библиотеки помнит вид между запусками: настройки игрока лежат рядом с библиотекой.
        EditorState.attach(editor, EditorSettings.open(library.settingsFile()));
        return editor;
    }

    private static ProjectSwitcher switcher(dev.sixik.unigui.editor.EditorContext context, PackLibrary library,
                                            Path folder, ProjectOpener opener) {
        ContentBrowser content = context.require(ContentBrowser.class);
        return new ProjectSwitcher(library, folder, opener, content::saveAll, content::failed);
    }

    /**
     * Собирает редактор проекта.
     *
     * @param project    проект
     * @param saveFolder папка проекта на диске или {@code null}, если проект живёт только в памяти
     * @param exportFile файл для экспорта пака или {@code null}
     * @return редактор
     */
    public static DocumentEditor project(Project project, Path saveFolder, Path exportFile) {
        return project(project, saveFolder, exportFile, LoadOptions.DEFAULT, UiEditorTheme.dark(), builder -> builder);
    }

    /**
     * Собирает редактор проекта с настройками предпросмотра и темой.
     *
     * @param project        проект
     * @param saveFolder     папка проекта на диске или {@code null}, если проект живёт только в памяти
     * @param exportFile     файл для экспорта пака или {@code null}
     * @param previewOptions настройки загрузки предпросмотра
     * @param theme          тема окна
     * @param customize      позволяет добавить панели, команды и раскладки до сборки
     * @return редактор
     */
    public static DocumentEditor project(Project project, Path saveFolder, Path exportFile, LoadOptions previewOptions,
                                         EditorTheme theme,
                                         Function<DocumentEditor.Builder, DocumentEditor.Builder> customize) {
        return build(project, saveFolder, exportFile == null ? null : namespace -> exportFile, previewOptions, theme,
                customize);
    }

    private static DocumentEditor build(Project project, Path saveFolder, Function<String, Path> exportFor,
                                        LoadOptions previewOptions, EditorTheme theme,
                                        Function<DocumentEditor.Builder, DocumentEditor.Builder> customize) {
        ComponentView view = new ComponentView();
        Assets assets = new Assets(project);
        assets.shareShaders();
        // Пак проекта ещё не собран, поэтому картинки для предпросмотра берутся прямо из его файлов.
        LoadOptions options = previewOptions.textureResolver(assets.resolver(previewOptions.textureResolver()))
                .fontResolver(id -> {
                    var face = project.font(id);
                    return face == null && previewOptions.fontResolver() != null ? previewOptions.fontResolver().apply(id) : face;
                });
        ContentBrowser content = new ContentBrowser(project, saveFolder, exportFor);
        EditorContext context = new EditorContext();
        // Панели ищут эти службы уже при создании.
        context.provide(Project.class, project);
        context.provide(ContentBrowser.class, content);
        DocumentEditor.Builder builder = common(context, project.manifest().name(), options, theme, view)
                .panel(content)
                .command(EditorCommand.builder("file.saveAll").title("Save All").menu("File").order(101)
                        .shortcut("Ctrl+Shift+S").enabledWhen(ctx -> saveFolder != null)
                        .action(ctx -> content.saveAll()).build())
                .command(EditorCommand.builder("file.packSettings").title("Pack Settings").menu("File").order(105)
                        .action(ctx -> PackSettings.open(ctx, project)).build())
                .frame(frame -> frame.layout(DocumentModes.START_LAYOUT,
                        new EditorLayout().center(CONTENT).active(CONTENT)::build));
        if (saveFolder != null) {
            ProjectAutosave autosave = new ProjectAutosave(project, saveFolder);
            builder.frame(frame -> frame.statusBar(EditorShell.Toolbar.RIGHT,
                    shell -> new AutosaveStatus(context, autosave, content::restored)));
        }
        DocumentEditor editor = customize.apply(layouts(builder, CONTENT)).build();
        // Инспектор предлагает текстуры, шрифты и шейдеры проекта списком.
        editor.context().provide(ResourceCatalog.class, project.resources());
        editor.context().provide(Assets.class, assets);
        return finish(editor, view);
    }

    /**
     * Открывает первый документ проекта, если ничего не открыто: окно не стартует пустым.
     *
     * @param editor редактор проекта
     */
    public static void openFirst(DocumentEditor editor) {
        if (editor.context().document().isPresent()) return;
        editor.panel(CONTENT).filter(ContentBrowser.class::isInstance).map(ContentBrowser.class::cast)
                .ifPresent(ContentBrowser::openFirst);
    }

    /**
     * Панели, команды и части окна, общие для одного файла и проекта.
     */
    private static DocumentEditor.Builder common(EditorContext context, String title, LoadOptions previewOptions,
                                                 EditorTheme theme, ComponentView view) {
        context.provide(LoadOptions.class, previewOptions);
        var viewport = new ViewportPanel(previewOptions, view);
        DocumentEditor.Builder builder = DocumentEditor.builder(context)
                .theme(theme)
                .menus("File", "Edit", "View", "Window")
                .standardCommands()
                .command(EditorCommand.builder("file.close").title("Close").menu("File").order(110).shortcut("Ctrl+W")
                        .enabledWhen(ctx -> ctx.document().isPresent())
                        .action(ctx -> ctx.document().ifPresent(document -> DocumentTabs.close(ctx, document, 8.0f, 48.0f)))
                        .build())
                .command(EditorCommand.builder("edit.delete").title("Delete").menu("Edit").order(10).shortcut("Delete")
                        .enabledWhen(ctx -> sessionOf(ctx) != null && UiEdits.hasMovableSelection(sessionOf(ctx)))
                        .action(ctx -> WidgetDeletion.request(ctx, view, sessionOf(ctx))).build())
                .command(editCommand("edit.cut", "Cut", "Ctrl+X", 2, UiEdits::hasMovableSelection,
                        (ctx, session) -> WidgetMenu.cut(ctx, view, session)))
                .command(editCommand("edit.copy", "Copy", "Ctrl+C", 3, UiEdits::canCopy, WidgetMenu::copy))
                .command(editCommand("edit.paste", "Paste", "Ctrl+V", 4, session -> true, WidgetMenu::paste))
                .command(editCommand("edit.duplicate", "Duplicate", "Ctrl+D", 11, UiEdits::duplicateSelected))
                .command(EditorCommand.builder("edit.find").title("Find in Project").menu("Edit").order(20)
                        .shortcut("Ctrl+Shift+F").action(ctx -> FindPanel.open(ctx, null)).build())
                .command(editCommand("edit.moveUp", "Move Up", "", 12, session -> UiEdits.moveSelected(session, -1)))
                .command(editCommand("edit.moveDown", "Move Down", "", 13, session -> UiEdits.moveSelected(session, 1)));
        for (DocumentModes.Mode mode : DocumentModes.Mode.values()) {
            builder.command(EditorCommand.builder(mode.command()).title(mode.title()).menu("View").order(mode.ordinal())
                    .enabledWhen(ctx -> DocumentModes.available(sessionOf(ctx)).contains(mode))
                    .action(ctx -> ctx.service(DocumentModes.class).ifPresent(modes -> modes.show(mode))).build());
        }
        return builder
                .command(EditorCommand.builder("view.reset").title("Reset Layout").menu("View").order(100)
                        .action(ctx -> ctx.service(DocumentModes.class).ifPresent(DocumentModes::reset)).build())
                .frame(frame -> frame.title(title)
                        .shortcutScope(viewport::allowsEditorShortcuts)
                        .menuBarLeading(shell -> EditorChrome.logo())
                        .documentBar(shell -> new DocumentTabs(context))
                        .toolbar(EditorShell.Toolbar.LEFT, shell -> EditorChrome.documentActions(context))
                        .toolbar(EditorShell.Toolbar.CENTER, shell -> EditorChrome.modeSwitch(context))
                        .statusBar(EditorShell.Toolbar.LEFT, shell -> EditorChrome.selectionStatus(context))
                        .statusBar(EditorShell.Toolbar.RIGHT, shell -> EditorChrome.documentStatus(context)))
                .panel(new HierarchyPanel(view))
                .panel(new PalettePanel())
                .panel(new InspectorPanel(view))
                .panel(viewport)
                .panel(new CodePanel())
                .panel(new DiagnosticsPanel())
                .panel(new ContractPanel(view))
                .panel(new GraphPanel(view))
                .panel(new RunPanel(view))
                .panel(new OutputLogPanel(view))
                .panel(new FindPanel(view))
                .panel(new AnimationsPanel(view))
                .panel(new StructPanel())
                .panel(new StylePanel())
                .panel(new ShaderGraphPanel(view))
                .panel(new ShaderSettingsPanel())
                .panel(new ShaderPreviewPanel());
    }

    /**
     * Раскладки режимов. В каждой не больше пяти панелей: остальные открываются из меню Window.
     *
     * @param bottom панель нижнего края: файлы проекта, а без проекта список проблем
     */
    private static DocumentEditor.Builder layouts(DocumentEditor.Builder builder, String bottom) {
        return builder.frame(frame -> frame
                .layout(DESIGNER_LAYOUT, new EditorLayout().left(0.2f, HIERARCHY).leftLower(0.52f, PALETTE)
                        .right(0.26f, INSPECTOR).bottom(0.36f, bottom, LOG, ANIMATIONS).center(VIEWPORT).active(VIEWPORT)::build)
                .layout(GRAPH_LAYOUT, new EditorLayout().left(0.2f, CONTRACT)
                        .right(0.26f, INSPECTOR).bottom(0.32f, bottom, LOG).center(GRAPH).active(GRAPH)::build)
                .layout(STYLES_LAYOUT, new EditorLayout().right(0.34f, STYLES)
                        .bottom(0.32f, bottom).center(VIEWPORT).active(VIEWPORT)::build)
                .layout(FIELDS_LAYOUT, new EditorLayout().bottom(0.36f, bottom).center(STRUCT).active(STRUCT)::build)
                .layout(SHADER_LAYOUT, new EditorLayout().left(0.2f, SHADER_SETTINGS).right(0.26f, SHADER_PREVIEW)
                        .bottom(0.28f, bottom, LOG).center(SHADER_GRAPH).active(SHADER_GRAPH)::build)
                .layout(XAML_LAYOUT, new EditorLayout().right(0.28f, INSPECTOR)
                        .bottom(0.22f, DIAGNOSTICS).center(CODE).active(CODE)::build));
    }

    private static DocumentEditor finish(DocumentEditor editor, ComponentView view) {
        EditorContext context = editor.context();
        installSelectionBridge(context);
        context.provide(DocumentModes.class, new DocumentModes(editor, view));
        return editor;
    }

    /**
     * Команда меню Edit, действующая на выбранный узел текущей сессии.
     */
    private static EditorCommand editCommand(String id, String title, String shortcut, int order,
                                             java.util.function.Predicate<EditorSession> action) {
        return editCommand(id, title, shortcut, order, UiEdits::hasMovableSelection, (context, session) -> action.test(session));
    }

    private static EditorCommand editCommand(String id, String title, String shortcut, int order,
                                             java.util.function.Predicate<EditorSession> enabled,
                                             java.util.function.BiConsumer<EditorContext, EditorSession> action) {
        return EditorCommand.builder(id).title(title).menu("Edit").order(order).shortcut(shortcut)
                .enabledWhen(context -> sessionOf(context) != null && enabled.test(sessionOf(context)))
                .action(context -> action.accept(context, sessionOf(context)))
                .build();
    }

    /**
     * @return сессия текущего документа или {@code null}, если открыт документ другого вида
     */
    static EditorSession sessionOf(EditorContext context) {
        return context.document().filter(XamlEditorDocument.class::isInstance)
                .map(document -> ((XamlEditorDocument) document).session()).orElse(null);
    }

    /**
     * Дублирует выбор сессии в выбор документа, чтобы панели сторонних авторов видели выбранный узел, не зная о
     * сессиях.
     */
    private static void installSelectionBridge(EditorContext context) {
        List<EventSubscription> current = new ArrayList<>();
        context.events().on(EditorContext.DocumentChanged.class, event -> {
            current.forEach(EventSubscription::unsubscribe);
            current.clear();
            EditorSession session = sessionOf(context);
            if (session == null) return;
            mirrorSelection(context, session); // у вернувшегося документа уже может быть выбранный узел
            current.add(session.onChanged(change -> {
                if (change.kind() == SessionChange.Kind.SELECTION_CHANGED) mirrorSelection(context, session);
            }));
        });
    }

    private static void mirrorSelection(EditorContext context, EditorSession session) {
        context.selection().set(List.copyOf(session.selection()), session.selected().orElse(null));
    }

    /**
     * Показывает другой проект библиотеки: тот, кто показал редактор, собирает новый
     * ({@link #project(Project, Path, PackLibrary, LoadOptions, EditorTheme, Function, ProjectOpener)}) и ставит его на
     * место прежнего.
     */
    @FunctionalInterface
    public interface ProjectOpener {
        /**
         * @param project проект
         * @param folder  его папка в {@code projects/}
         */
        void open(Project project, Path folder);
    }
}
