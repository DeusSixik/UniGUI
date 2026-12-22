package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.event.PointerEnteredEvent;
import dev.sixik.unigui.api.event.PointerExitedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.text.TextOverflowMode;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.EditorDocument;
import dev.sixik.unigui.editor.EditorPanel;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.SplitPanel;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.dnd.DragController;
import dev.sixik.unigui.widgets.dnd.DragGhost;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Tooltip;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.pack.AssetPack;
import dev.sixik.unigui.xaml.pack.PackFonts;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.schema.TypeInfo;
import dev.sixik.unigui.impl.text.DefaultFontRegistry;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * Обозреватель проекта и игры: слева дерево папок, справа содержимое выбранной папки сеткой или списком. Размер ячеек
 * меняет ползунок внизу; в крайнем левом положении это список. Щелчок выбирает, двойной щелчок открывает папку или
 * документ. Новый файл сразу стоит в режиме переименования.
 *
 * <p>Перетаскивать можно всё, что ставится в другое место: виджет — в предпросмотр и иерархию, структуру — на поле типа
 * ({@link TypePicker}), картинку, шейдер, предмет и сущность — на поле ассета в инспекторе, на переменные и на пины
 * графа ({@link Assets}).</p>
 *
 * <p>Ячеек на экране столько, сколько видно: у игры тысячи текстур, и виджет на каждую не создаётся.</p>
 *
 * <p>Идентификаторы {@code content.new}, {@code content.search}, {@code content.folder.<папка>},
 * {@code content.toggle.<папка>}, {@code content.open.<папка>} (папка справа), {@code content.file.<путь>},
 * {@code content.asset.<вид>.<имя>}, {@code content.name}, {@code content.size}, {@code content.check},
 * {@code content.undo}, {@code content.redo}, {@code content.save}, {@code content.export}, {@code content.settings}
 * стабильны для тестов.</p>
 *
 * <p>Файлы и папки проекта переносятся перетаскиванием на папку справа или в дереве; папку можно создать, переименовать
 * и удалить из её меню. Экран остаётся в {@code screens/}, виджет — в {@code components/}: переносить можно только внутри
 * своего вида.</p>
 */
final class ContentBrowser implements EditorPanel {
    /**
     * Идентификатор панели.
     */
    static final String ID = "content";
    /**
     * Тип перетаскивания файла или папки проекта, у которого нет другого смысла (экран, папка).
     */
    static final String MOVE_TYPE = "unigui.content.move";
    private static final long DOUBLE_CLICK_MILLIS = 400L;
    /**
     * Левее этого положения ползунка содержимое показано списком.
     */
    private static final float LIST_BELOW = 0.04f;
    private static final float SMALLEST = 32.0f;
    private static final float LARGEST = 112.0f;
    /**
     * Пустое множество раскрытых папок: без отметки ключ пропал бы, и вернулось бы раскрытие по умолчанию.
     */
    private static final String NONE = "-";
    /**
     * Плашка файла из пака мода без правок и с правками.
     */
    private static final dev.sixik.unigui.api.math.MutableColor MOD_MARK =
            dev.sixik.unigui.api.math.MutableColor.rgba255(64, 68, 78, 255);
    private static final dev.sixik.unigui.api.math.MutableColor EDITED_MARK =
            dev.sixik.unigui.api.math.MutableColor.rgba255(176, 104, 32, 255);
    private final Project project;
    private final Path folder;
    /**
     * Файл экспорта по пространству имён пака; {@code null} — экспорта нет.
     */
    private final java.util.function.Function<String, Path> exportFor;
    private final VBox folders = new VBox();
    private final VirtualListView files = new VirtualListView();
    private final Slider size = new Slider();
    private final PathBar path = new PathBar();
    private final Label count = new Label("");
    private final ContentTree tree;
    private final java.util.Set<String> expanded = new java.util.HashSet<>(List.of(ContentTree.PROJECT, ContentTree.GAME));
    private final VBox problems = new VBox();
    private final TextField search = EditorStyles.searchField();
    private final HBox fontImport = new HBox();
    private final TextField fontPath = new TextField("");
    private final Label status = new Label("");
    /**
     * Все выбранные ячейки, вместе с главной.
     */
    private final java.util.LinkedHashSet<String> chosen = new java.util.LinkedHashSet<>();
    /**
     * Время щелчков; тесты подставляют своё.
     */
    LongSupplier clock = System::currentTimeMillis;
    /**
     * Пространство имён, под которым пак экспортировали последним: после смены старый файл убирается.
     */
    private String exportedAs;
    /**
     * Что тянут сейчас: путь файла или папки проекта и его payload.
     */
    private Dragged dragged;
    /**
     * Папка, над которой держат перетаскиваемое.
     */
    private String dropHover;
    private ScrollView folderScroll;
    /**
     * Содержимое показанной папки: сначала папки, затем файлы.
     */
    private List<Cell> cells = List.of();
    private Tooltip tooltip;
    private EditorContext context;
    private String shownFolder = Project.Kind.SCREEN.folder();
    /**
     * Главный выбранный путь: последний, по которому щёлкнули.
     */
    private String selected;
    /**
     * Откуда Shift выбирает диапазон.
     */
    private String anchor;
    /**
     * Скопированные пути проекта.
     */
    private List<String> clipboard = List.of();
    private String renaming;
    private String lastClicked;
    private long lastClick;
    /**
     * Настройки игрока: размер плиток, раскрытые и показанная папки.
     */
    private EditorSettings settings = EditorSettings.memory();

    /**
     * @param project    проект
     * @param folder     папка, в которую проект сохраняется, или {@code null}
     * @param exportFile файл готового пака или {@code null}
     */
    ContentBrowser(Project project, Path folder, Path exportFile) {
        this(project, folder, exportFile == null ? null : namespace -> exportFile);
    }

    /**
     * @param project   проект
     * @param folder    папка, в которую проект сохраняется, или {@code null}
     * @param exportFor файл готового пака по его пространству имён или {@code null}
     */
    ContentBrowser(Project project, Path folder, java.util.function.Function<String, Path> exportFor) {
        this.project = project;
        this.folder = folder;
        this.exportFor = exportFor;
        this.exportedAs = project.manifest().id();
        this.tree = new ContentTree(project);
    }

    private static ToolButton tool(String id, UiIcon icon, String title, Runnable action) {
        ToolButton button = new ToolButton(icon, title);
        button.id(id);
        button.onClick(click -> action.run());
        return button;
    }

    /**
     * @return {@code true}, если это папка файлов проекта, а не ассетов игры и не корень
     */
    private static boolean projectFolder(String key) {
        return !key.equals(ContentTree.PROJECT) && !key.startsWith(ContentTree.GAME);
    }

    /**
     * Папки видов ({@code screens/}, {@code components/}…) есть всегда.
     */
    private static boolean kindRoot(String key) {
        if (PackFonts.FOLDER.equals(key)) return true;
        for (Project.Kind kind : Project.Kind.values()) if (kind.folder().equals(key)) return true;
        return false;
    }

    private static void draggable(Widget tile, java.util.function.Supplier<DragPayload> payload) {
        DragController.attach(tile).dragged(tile).threshold(4.0f).payload(payload).ghost(DragGhost.text());
    }

    static MutableColor colorOf(Project.Kind kind) {
        return switch (kind) {
            case SCREEN -> EditorStyles.INFO_BLUE;
            case COMPONENT -> EditorStyles.PLAY_GREEN;
            case STRUCT -> EditorStyles.AUDIO_GOLD;
            default -> EditorStyles.TEXT_LABEL;
        };
    }

    static UiIcon iconOf(Project.Kind kind) {
        return switch (kind) {
            case SCREEN -> EditorIcons.VIEWPORT;
            case COMPONENT -> EditorIcons.GRAPH;
            case STRUCT -> EditorIcons.STRUCT;
            default -> EditorIcons.CONTRACT;
        };
    }

    private static String last(java.util.Collection<String> keys) {
        String last = null;
        for (String key : keys) last = key;
        return last;
    }

    /**
     * Имя файла виджета и структуры начинается со строчной буквы, а имя самого виджета — с прописной.
     */
    private static String nameOf(Project.Entry entry) {
        return entry.kind() == Project.Kind.SCREEN || entry.kind() == Project.Kind.SHADER ? entry.name()
                : Character.toUpperCase(entry.name().charAt(0)) + entry.name().substring(1);
    }

    /**
     * Берёт вид браузера из настроек игрока и с этих пор запоминает его там.
     *
     * @param next  настройки
     * @param owner владелец сборщика (контекст окна)
     */
    void remember(EditorSettings next, Object owner) {
        settings = next;
        String namespace = project.manifest().id();
        size.value(Math.max(0.0f, Math.min(1.0f, next.getFloat("editor.content.size", size.value()))));
        String open = next.get("editor.content.expanded." + namespace, null);
        if (open != null) {
            expanded.clear();
            if (!open.equals(NONE)) expanded.addAll(List.of(open.split("\\|", -1)));
        }
        String shown = next.get("editor.content.folder." + namespace, null);
        if (shown != null && (tree.exists(shown) || shown.startsWith(ContentTree.GAME))) shownFolder = shown;
        if (context != null) {
            applySize();
            refresh();
        }
        next.onCollect(owner, () -> {
            next.set("editor.content.size", Float.toString(size.value()));
            next.set("editor.content.expanded." + namespace,
                    expanded.isEmpty() ? NONE : String.join("|", new java.util.TreeSet<>(expanded)));
            next.set("editor.content.folder." + namespace, shownFolder);
        });
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Content Browser";
    }

    @Override
    public UiIcon icon() {
        return EditorIcons.PROJECT;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.BOTTOM;
    }

    // ------------------------------------------------------------------ списки

    @Override
    public float share() {
        return 0.26f;
    }

    @Override
    public Widget create(EditorContext editorContext) {
        this.context = editorContext;
        VBox root = new VBox();
        root.layout(style -> style.sizePercent(100.0f, 100.0f));
        root.addChild(toolbar());

        // Дерево шире панели прокручивается вбок: строки тянутся на всю ширину содержимого, а не только видимой части.
        folders.layout(style -> style.alignItems(Align.STRETCH));
        folderScroll = new ScrollView(folders);
        EditorStyles.styleScroll(folderScroll);
        folderScroll.id("content.tree");
        folderScroll.layout(style -> style.sizePercent(100.0f, 100.0f)
                .overflowX(dev.sixik.unigui.api.layout.Overflow.AUTO));

        files.id("content.grid");
        files.renderer(ContentTile.NO_SELECTION);
        files.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f).height(10.0f).minHeight(0.0f)
                .padding(5.0f).columnGap(4.0f).rowGap(4.0f));
        files.verticalScrollBar().trackColor().set(EditorStyles.SCROLLBAR_TRACK);
        files.verticalScrollBar().thumbColor().set(EditorStyles.SCROLLBAR_THUMB);
        files.verticalScrollBar().thumbHoverColor().set(EditorStyles.TEXT_MUTED);
        files.on(dev.sixik.unigui.api.event.PointerPressedEvent.TYPE, event -> {
            if (event.phase() == dev.sixik.unigui.api.event.EventPhase.CAPTURE) return;
            focusFiles();
            // Щелчок мимо ячеек снимает выбор, правый ещё и открывает меню показанной папки.
            if (event.target() != files) return;
            if (event.button() == dev.sixik.unigui.api.input.PointerButton.PRIMARY) {
                chosen.clear();
                selected = null;
                repaintTiles();
            } else if (event.button() == dev.sixik.unigui.api.input.PointerButton.SECONDARY) {
                List<ContextMenus.Entry> entries = areaMenu();
                if (!entries.isEmpty()) ContextMenus.open(context, event.rootX(), event.rootY(), entries);
                event.cancel();
            }
        });
        files.on(dev.sixik.unigui.api.event.KeyPressedEvent.TYPE, event -> {
            if (event.phase() == dev.sixik.unigui.api.event.EventPhase.CAPTURE || renaming != null) return;
            if (key(event.keyCode(), dev.sixik.unigui.api.input.KeyModifiers.has(event.modifiers(),
                    dev.sixik.unigui.api.input.KeyModifiers.CONTROL))) event.cancel();
        });
        problems.spacing(1.0f);
        problems.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        VBox right = new VBox();
        right.layout(style -> style.sizePercent(100.0f, 100.0f));
        fontPath.id("content.font.path");
        fontPath.placeholder("Paste a .ttf or .otf file path");
        fontPath.layout(s -> s.width(10).minWidth(0).flexGrow(1));
        fontPath.on(dev.sixik.unigui.api.event.KeyPressedEvent.TYPE, event -> {
            if (event.keyCode() == KeyCodes.ENTER || event.keyCode() == KeyCodes.KEYPAD_ENTER) {
                importFont();
                event.cancel();
            }
        });
        fontImport.spacing(4);
        fontImport.layout(s -> s.widthPercent(100).flexShrink(0).padding(4));
        fontImport.addChild(fontPath);
        if (!java.awt.GraphicsEnvironment.isHeadless()) {
            var browse = new ToolButton(EditorIcons.FOLDER, "Browse…", ToolButton.Variant.SOLID);
            browse.id("content.font.browse");
            browse.onClick(click -> browseFont(browse));
            fontImport.addChild(browse);
        }
        var addFont = new ToolButton(EditorIcons.PLUS, "Import", ToolButton.Variant.SOLID);
        addFont.id("content.font.import");
        addFont.onClick(click -> importFont());
        fontImport.addChild(addFont);
        fontImport.applyQueuedMutations();
        fontImport.visibility(Visibility.COLLAPSED);
        right.addChild(fontImport);
        right.addChild(problems);
        right.addChild(files);
        right.applyQueuedMutations();

        SplitPanel body = new SplitPanel(folderScroll, right);
        body.orientation(Orientation.HORIZONTAL);
        body.splitRatio(0.2f);
        body.minFirstSize(90.0f);
        body.minSecondSize(140.0f);
        body.splitterThickness(3.0f);
        body.splitter().themeEnabled(false);
        body.splitter().backgroundVisible(true);
        body.splitter().background().set(EditorStyles.BORDER_DEFAULT);
        body.splitter().handleColor().set(EditorStyles.BORDER_DEFAULT);
        body.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f).height(10.0f).minHeight(0.0f));
        root.addChild(body);
        root.addChild(footer());
        root.applyQueuedMutations();
        applySize();

        project.onChanged(() -> {
            keepFolderColors();
            refresh();
            context.events().post(new PalettePanel.TypesChanged());
        });
        context.events().on(EditorContext.DocumentEdited.class, event -> refreshFiles());
        context.events().on(EditorContext.DocumentChanged.class, event -> {
            if (event.current() instanceof ProjectDocument document && !chosen.contains(document.path()))
                choose(document.path());
            refreshFiles();
        });
        refresh();
        return root;
    }

    /** Системное окно работает в потоке AWT, редактирование поля остаётся в потоке UniGUI. */
    private void browseFont(ToolButton browse) {
        var dispatcher = browse.uiContext().dispatcher();
        browse.enabled(false);
        java.awt.EventQueue.invokeLater(() -> {
            try {
                var dialog = new java.awt.FileDialog((java.awt.Frame) null, "Choose a font", java.awt.FileDialog.LOAD);
                try {
                    dialog.setFilenameFilter((dir, name) -> PackFonts.supported(name));
                    dialog.setVisible(true);
                    if (dialog.getFile() != null) {
                        String chosen = Path.of(dialog.getDirectory(), dialog.getFile()).toString();
                        dispatcher.execute(() -> fontPath.text(chosen));
                    }
                } finally {
                    dialog.dispose();
                }
            } catch (RuntimeException | java.awt.AWTError error) {
                dispatcher.execute(() -> fail("Cannot open the file picker. Paste the font path instead."));
            } finally {
                dispatcher.execute(() -> browse.enabled(true));
            }
        });
    }

    /** Файл копируется в проект. Абсолютный путь остаётся только в поле ввода. */
    private void importFont() {
        try {
            String text = fontPath.text().trim();
            if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) text = text.substring(1, text.length() - 1);
            Path path = Path.of(text);
            if (!PackFonts.supported(text) || !Files.isRegularFile(path))
                throw new IllegalArgumentException("Choose a .ttf or .otf file.");
            String into = shownFolder.startsWith(PackFonts.FOLDER) ? shownFolder : PackFonts.FOLDER;
            String target = into + path.getFileName();
            if (project.has(target)) throw new IllegalArgumentException("Already in project: " + target);
            if (Files.size(path) > AssetPack.MAX_ENTRY_BYTES) throw new IllegalArgumentException("Font exceeds the pack file limit.");
            byte[] data = Files.readAllBytes(path);
            try (var check = new DefaultFontRegistry()) {
                check.register(target, data);
            }
            project.addResource(target, data);
            fontPath.text("");
            search.text("");
            show(into);
            select(target);
            say("Imported " + target + ". Drag it onto a label, button or text field.");
        } catch (IOException | IllegalArgumentException | SecurityException error) {
            fail("Cannot import font. " + error.getMessage());
        }
    }

    private Widget toolbar() {
        HBox bar = new HBox();
        bar.spacing(3.0f);
        bar.layout(style -> style.widthPercent(100.0f).height(26.0f).flexShrink(0.0f).padding(5.0f, 3.0f, 5.0f, 3.0f)
                .alignItems(Align.CENTER));
        ToolButton create = new ToolButton(EditorIcons.PLUS, "New", ToolButton.Variant.SOLID);
        create.id("content.new");
        create.iconColor(EditorStyles.PLAY_GREEN);
        create.onClick(click -> {
            var bounds = create.layoutBounds();
            ContextMenus.open(context, bounds.x(), bounds.y() + bounds.height() + 2.0f, newMenu());
        });
        search.id("content.search");
        search.layout(style -> style.width(160.0f).flexShrink(1.0f).minWidth(40.0f));
        search.onTextChanged(event -> refreshFiles());
        path.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(4.0f).margin(0.0f, 0.0f, 3.0f, 0.0f));
        bar.addChild(create);
        bar.addChild(path);
        bar.addChild(search);
        bar.addChild(tool("content.check", EditorIcons.CHECK, "Check the project", this::check));
        bar.addChild(EditorChrome.divider());
        bar.addChild(tool("content.undo", EditorIcons.UNDO, "Undo file change", () -> step(true)));
        bar.addChild(tool("content.redo", EditorIcons.REDO, "Redo file change", () -> step(false)));
        bar.addChild(EditorChrome.divider());
        bar.addChild(tool("content.save", EditorIcons.SAVE, "Save all", this::saveAll));
        bar.addChild(tool("content.export", EditorIcons.EXPORT, "Export the pack", this::export));
        bar.addChild(tool("content.settings", EditorIcons.INFO, "Pack settings: namespace, name, version",
                () -> PackSettings.open(context, project)));
        bar.applyQueuedMutations();
        return bar;
    }

    /**
     * Нижняя строка: что произошло, сколько показано и размер ячеек.
     */
    private Widget footer() {
        HBox bar = new HBox();
        bar.spacing(8.0f);
        bar.layout(style -> style.widthPercent(100.0f).height(18.0f).flexShrink(0.0f).padding(6.0f, 0.0f)
                .alignItems(Align.CENTER));
        status.color(EditorStyles.TEXT_MUTED);
        status.id("content.status");
        status.wrap(false);
        status.overflowMode(TextOverflowMode.ELLIPSIS);
        status.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f).height(16.0f));
        count.color(EditorStyles.TEXT_MUTED);
        count.id("content.count");
        count.layout(style -> style.height(16.0f).flexShrink(0.0f));
        size.id("content.size");
        size.themeEnabled(false);
        size.range(0.0f, 1.0f);
        size.value(0.35f);
        size.trackColor().set(EditorStyles.BORDER_SUBTLE);
        size.fillColor().set(EditorStyles.BORDER_BUTTON);
        size.knobColor().set(EditorStyles.TEXT_LABEL);
        size.layout(style -> style.width(84.0f).height(14.0f).flexShrink(0.0f));
        size.onValueChanged(event -> {
            applySize();
            settings.touch();
        });
        bar.addChild(status);
        bar.addChild(count);
        bar.addChild(size);
        bar.applyQueuedMutations();
        return bar;
    }

    private boolean listed() {
        return size.value() <= LIST_BELOW;
    }

    /**
     * @return сторона картинки в сетке
     */
    private float iconSize() {
        return SMALLEST + (LARGEST - SMALLEST) * size.value();
    }

    /**
     * Размер ячеек сетки или высота строк списка по ползунку.
     */
    private void applySize() {
        float icon = iconSize();
        files.grid(!listed());
        files.itemHeight(EditorStyles.ROW_HEIGHT);
        // Узкой ячейке не хватает места даже на короткое имя, поэтому у мелких картинок поля шире.
        files.gridCellWidth(Math.max(58.0f, icon + ContentTile.INSET * 2.0f));
        files.gridCellHeight(icon + ContentTile.INSET * 2.0f + ContentTile.LABEL);
        files.layout(style -> style.rowGap(listed() ? 0.0f : 4.0f));
        rebuildCells();
    }

    private void refresh() {
        tree.refresh();
        while (!tree.exists(shownFolder)) shownFolder = ContentTree.parent(shownFolder).orElse(ContentTree.PROJECT);
        folders.clearChildren();
        addFolders(ContentTree.PROJECT, 0);
        addFolders(ContentTree.GAME, 0);
        folders.applyQueuedMutations();
        refreshPath();
        refreshFiles();
    }

    private void addFolders(String key, int depth) {
        List<String> nested = tree.folders(key);
        folders.addChild(folderRow(key, depth, !nested.isEmpty()));
        if (expanded.contains(key)) for (String child : nested) addFolders(child, depth + 1);
    }

    private Widget folderRow(String key, int depth, boolean nested) {
        FolderRow row = new FolderRow(key, depth, nested ? expanded.contains(key) : null,
                () -> key.equals(shownFolder) || key.equals(dropHover), tint(key));
        if (projectFolder(key)) {
            dropTarget(row, key);
            ContextMenus.onSecondaryClick(row, context, () -> folderMenu(key));
        } else if (key.equals(ContentTree.PROJECT)) {
            ContextMenus.onSecondaryClick(row, context, () -> newMenu(key));
        }
        row.id("content.folder." + key);
        row.onClick(click -> {
            if (click.target() != row) return; // щелчок по стрелке проходит и через строку
            // Щелчок по показанной папке раскрывает и сворачивает её, как стрелка.
            if (nested && key.equals(shownFolder)) toggle(key);
            else show(key);
        });
        if (nested) {
            row.toggle().id("content.toggle." + key);
            row.toggle().onClick(click -> toggle(key));
        }
        return row;
    }

    private void toggle(String key) {
        if (!expanded.remove(key)) expanded.add(key);
        refresh();
        settings.touch();
    }

    /**
     * Показывает папку; в дереве раскрываются папки над ней.
     *
     * @param key ключ папки
     */
    void show(String key) {
        shownFolder = key;
        for (var parent = ContentTree.parent(key); parent.isPresent(); parent = ContentTree.parent(parent.get())) {
            expanded.add(parent.get());
        }
        if (key.startsWith(ContentTree.GAME)) expanded.add(key); // вложенные папки игры видны сразу
        files.scrollTo(0.0f);
        refresh();
        settings.touch();
    }

    // ------------------------------------------------------------------ папки и перенос

    /**
     * @return показанная папка; нужна тестам
     */
    String shownFolder() {
        return shownFolder;
    }

    /**
     * Путь показанной папки: щелчок по любой его части ведёт в неё.
     */
    private void refreshPath() {
        List<String> keys = new java.util.ArrayList<>(List.of(shownFolder));
        for (var parent = ContentTree.parent(shownFolder); parent.isPresent(); parent = ContentTree.parent(parent.get())) {
            keys.add(0, parent.get());
        }
        path.show(keys, ContentTree::title, this::show, tint(shownFolder));
    }

    /**
     * @return путь показанной папки; нужен тестам
     */
    PathBar path() {
        return path;
    }

    private void refreshFiles() {
        fontImport.visibility(shownFolder.startsWith(PackFonts.FOLDER) ? Visibility.VISIBLE : Visibility.COLLAPSED);
        String query = search.text().trim().toLowerCase(Locale.ROOT);
        List<Cell> next = new java.util.ArrayList<>();
        if (query.isEmpty()) for (String key : tree.folders(shownFolder)) next.add(new Cell(key, null));
        for (ContentTree.Item item : tree.items(shownFolder, query)) next.add(new Cell(null, item));
        cells = List.copyOf(next);
        count.text(cells.isEmpty() ? query.isEmpty() ? "Empty" : "Nothing found"
                : cells.size() + (cells.size() == 1 ? " item" : " items"));
        rebuildCells();
    }

    private void rebuildCells() {
        hideTooltip();
        files.itemFactory(index -> index < cells.size() ? cell(cells.get(index)) : null);
        files.itemCount(cells.size());
    }

    private Widget cell(Cell cell) {
        if (cell.item() == null) return folderCell(cell.folder());
        ContentTree.Item item = cell.item();
        Project.Entry entry = item.file();
        if (entry == null) return assetCell(item);
        String file = entry.path();
        boolean unsaved = (entry.document() || Project.isStylePack(file))
                && (folder == null ? project.dirty(file) : project.unsaved(file));
        boolean font = file.startsWith(PackFonts.FOLDER) && PackFonts.supported(file);
        Widget picture = font ? fontSample(file) : item.asset() != null ? assets().preview(item.asset(), pictureSize())
                : Picture.icon(iconOf(entry.kind()), colorOf(entry.kind()), listed() ? 0.9f : 0.62f);
        ContentTile tile = tile((unsaved ? "• " : "") + item.title(), picture,
                file.equals(renaming) ? renameField(entry) : null, file);
        tile.id("content.file." + file);
        Project.Origin origin = project.origin(file);
        if (origin == Project.Origin.DEFAULT) tile.mark("MOD", MOD_MARK);
        else if (origin == Project.Origin.MODIFIED) tile.mark("EDITED", EDITED_MARK);
        tile.onClick(click -> clicked(file, () -> open(file)));
        ContextMenus.onSecondaryClick(tile, context, () -> {
            if (!chosen.contains(file)) select(file);
            return menu(entry);
        });
        java.util.function.Supplier<DragPayload> payload = font ? () -> DragPayload.of(file, DropActions.FONT_TYPE,
                item.title(), file.substring(PackFonts.FOLDER.length())) : item.asset() != null ? item.asset()::payload
                : entry.kind() == Project.Kind.COMPONENT ? () -> widgetType(file).map(type -> DragPayload.of(
                type.name().local(), PalettePanel.PAYLOAD_TYPE, type.name().local(), type)).orElse(null)
                : entry.kind() == Project.Kind.STRUCT ? () -> project.declaredStruct(file).map(name -> DragPayload.of(
                name, TypePicker.PAYLOAD_TYPE, name, "struct:" + name)).orElse(null) : null;
        draggable(tile, movable(file, item.title(), payload));
        return tile;
    }

    private Widget fontSample(String file) {
        try {
            var label = new Label("Aa");
            label.font(project.font(file.substring(PackFonts.FOLDER.length())), pictureSize() * 0.58f);
            label.wrap(false);
            label.color(EditorStyles.TEXT_PRIMARY);
            return label;
        } catch (IllegalArgumentException invalid) {
            return Picture.icon(EditorIcons.forWidget("Text"), EditorStyles.ERROR_RED, 0.7f);
        }
    }

    private Widget folderCell(String key) {
        ContentTile tile = tile(ContentTree.title(key), Picture.icon(EditorIcons.FOLDER,
                tint(key), listed() ? 1.0f : 0.8f), key.equals(renaming) ? folderRenameField(key) : null, key);
        tile.id("content.open." + key);
        tile.onClick(click -> clicked(key, () -> show(key)));
        if (projectFolder(key)) {
            dropTarget(tile, key);
            ContextMenus.onSecondaryClick(tile, context, () -> {
                if (!chosen.contains(key)) select(key);
                return folderMenu(key);
            });
            if (!kindRoot(key)) draggable(tile, movable(key, ContentTree.title(key), null));
        }
        return tile;
    }

    /**
     * @return цвет значка папки: выбранный автором или обычный
     */
    private ColorView tint(String key) {
        if (!projectFolder(key)) return EditorStyles.FOLDER;
        return project.folderColor(key).<ColorView>map(FolderColors::color).orElse(EditorStyles.FOLDER);
    }

    /**
     * Открывает окно цвета для папок.
     *
     * @param keys папки проекта
     */
    void colorFolders(List<String> keys) {
        if (keys.isEmpty()) return;
        String current = project.folderColor(keys.get(0)).orElse(null);
        String title = keys.size() == 1 ? "Color of " + ContentTree.title(keys.get(0)) : "Color of " + keys.size() + " folders";
        FolderColors.open(context, title, current, color -> colorFolders(keys, color));
    }

    /**
     * Красит папки одной правкой; {@code null} возвращает обычный цвет.
     *
     * @param keys  папки проекта
     * @param color {@code #RRGGBB} или {@code null}
     */
    void colorFolders(List<String> keys, String color) {
        if (!project.folderColor(keys, color)) return;
        say(color == null ? "Cleared the folder color." : "Colored " + (keys.size() == 1 ? keys.get(0) : keys.size() + " folders"));
        refresh();
    }

    /**
     * Цвета папок — настройка редактора: на диск они уходят сразу, а не с сохранением проекта.
     */
    private void keepFolderColors() {
        if (folder == null) return;
        try {
            project.saveFolderColors(folder);
        } catch (IOException failure) {
            fail("Cannot save the folder colors: " + failure.getMessage());
        }
    }

    /**
     * Перетаскивание файла или папки: payload тот же, что ставит файл в другое место, а без него — свой, для переноса.
     * Перетаскиваемый путь запоминается, по нему папка понимает, что ей принесли.
     */
    private java.util.function.Supplier<DragPayload> movable(String path, String title,
                                                             java.util.function.Supplier<DragPayload> own) {
        return () -> {
            // Тянут одну из выбранных ячеек — едут все выбранные файлы и папки проекта.
            List<String> paths = chosen.contains(path) ? chosenPaths() : List.of(path);
            if (paths.isEmpty()) paths = List.of(path);
            DragPayload payload = paths.size() > 1 || own == null ? null : own.get();
            if (payload == null) {
                payload = DragPayload.of(path, MOVE_TYPE, paths.size() > 1 ? paths.size() + " items" : title, path);
            }
            dragged = new Dragged(payload, paths);
            return payload;
        };
    }

    private void dropTarget(Widget zone, String key) {
        dev.sixik.unigui.widgets.dnd.DropController.attach(zone)
                .accepts(payload -> dragged != null && dragged.payload() == payload && !dragged.paths().contains(key))
                .onDragEnter(event -> {
                    dropHover = key;
                    zone.invalidate(InvalidationFlags.VISUAL);
                })
                .onDragLeave(event -> {
                    if (key.equals(dropHover)) dropHover = null;
                    zone.invalidate(InvalidationFlags.VISUAL);
                })
                .onDrop(event -> {
                    dropHover = null;
                    if (dragged != null) move(dragged.paths(), key);
                });
    }

    /**
     * Переносит несколько файлов и папок одной правкой; открытые вкладки едут вместе с файлами.
     */
    void move(List<String> paths, String target) {
        if (paths.size() == 1) {
            move(paths.get(0), target);
            return;
        }
        dragged = null;
        String reason = project.move(paths, target);
        if (!reason.isEmpty()) {
            fail(reason);
            refresh();
            return;
        }
        Map<String, String> moved = new java.util.LinkedHashMap<>();
        for (String path : paths) {
            moved.put(path, target + path.substring(path.lastIndexOf('/', path.length() - 2) + 1));
        }
        chosen.clear();
        chosen.addAll(moved.values());
        selected = last(chosen);
        say("Moved " + paths.size() + " items to " + target);
        reconcile(open -> {
            for (Map.Entry<String, String> move : moved.entrySet()) {
                if (open.startsWith(move.getKey())) return move.getValue() + open.substring(move.getKey().length());
            }
            return open;
        });
        refresh();
    }

    /**
     * Переносит файл или папку в папку; открытые вкладки едут вместе с файлами.
     */
    void move(String path, String target) {
        dragged = null;
        String reason = project.move(path, target);
        if (!reason.isEmpty()) {
            fail(reason);
            refresh();
            return;
        }
        String parent = path.substring(0, path.lastIndexOf('/', path.length() - 2) + 1);
        String moved = target + path.substring(parent.length());
        choose(moved);
        say("Moved to " + target);
        reconcile(open -> open.startsWith(path) ? moved + open.substring(path.length()) : open);
        refresh();
    }

    /**
     * @param key папка проекта
     * @return меню папки
     */
    List<ContextMenus.Entry> folderMenu(String key) {
        boolean fixed = kindRoot(key);
        List<ContextMenus.Entry> entries = new java.util.ArrayList<>();
        entries.add(ContextMenus.Entry.of("Open", () -> show(key)));
        entries.add(ContextMenus.Entry.separator());
        entries.addAll(newMenu(key));
        entries.add(ContextMenus.Entry.separator());
        List<String> subject = fixed ? List.of() : subject(key);
        entries.addAll(clipboardEntries(key, subject));
        entries.add(ContextMenus.Entry.separator());
        List<String> painted = chosen.contains(key) && chosen.size() > 1
                ? chosen.stream().filter(folder -> folder.endsWith("/") && projectFolder(folder)).toList() : List.of(key);
        entries.add(ContextMenus.Entry.of("Set Color...", () -> colorFolders(painted)));
        entries.add(ContextMenus.Entry.of("Clear Color", painted.stream().anyMatch(folder -> project.folderColor(folder).isPresent()),
                () -> colorFolders(painted, null)));
        entries.add(ContextMenus.Entry.separator());
        entries.add(ContextMenus.Entry.of("Rename", "F2", subject.size() == 1, () -> startRenaming(key)));
        entries.add(ContextMenus.Entry.of("Delete", "Del", !subject.isEmpty()
                && subject.stream().noneMatch(project::protectedFromDeletion), () -> delete(subject)));
        return entries;
    }

    /**
     * Меню пустого места справа: создать в показанной папке и вставить. В ассетах игры его нет.
     */
    List<ContextMenus.Entry> areaMenu() {
        if (shownFolder.startsWith(ContentTree.GAME)) return List.of();
        List<ContextMenus.Entry> entries = new java.util.ArrayList<>(newMenu(shownFolder));
        if (!shownFolder.equals(ContentTree.PROJECT)) {
            entries.add(ContextMenus.Entry.separator());
            entries.add(ContextMenus.Entry.of("Paste", "Ctrl+V", !clipboard.isEmpty(), () -> paste(shownFolder)));
        }
        return entries;
    }

    /**
     * Над чем работает меню ячейки: над всем выбранным, если ячейка среди выбранных, иначе над ней одной.
     *
     * @param key файл или папка проекта
     */
    private List<String> subject(String key) {
        return chosen.contains(key) && chosen.size() > 1 ? chosenPaths() : List.of(key);
    }

    /**
     * Копировать и дублировать {@code subject}, вставить в папку {@code into}.
     */
    private List<ContextMenus.Entry> clipboardEntries(String into, List<String> subject) {
        boolean any = !subject.isEmpty();
        return List.of(ContextMenus.Entry.of("Copy", "Ctrl+C", any, () -> copy(subject)),
                ContextMenus.Entry.of("Duplicate", "Ctrl+D", any, () -> duplicate(subject)),
                ContextMenus.Entry.of("Paste", "Ctrl+V", !clipboard.isEmpty() && !into.equals(ContentTree.PROJECT),
                        () -> paste(into)));
    }

    /**
     * Поле имени у ячейки: если её не видно, показывается её папка.
     */
    private void startRenaming(String key) {
        renaming = key;
        String parent = key.endsWith("/") ? ContentTree.parent(key).orElse(ContentTree.PROJECT)
                : key.substring(0, key.lastIndexOf('/') + 1);
        if (cells.stream().noneMatch(cell -> cell.key().equals(key))) show(parent);
        else refreshFiles();
    }

    /**
     * Новая папка в {@code parent}; сразу стоит в режиме переименования.
     */
    void createFolder(String parent) {
        String base = parent.equals(ContentTree.PROJECT) ? "folder" : "NewFolder";
        int number = 1;
        while (project.hasFolder(parent + base + (number == 1 ? "" : number) + "/")) number++;
        String created = project.createFolder(parent, base + (number == 1 ? "" : number));
        shownFolder = parent;
        expanded.add(parent);
        search.text("");
        choose(created);
        renaming = created;
        say("Created " + created);
        refresh();
        reveal(created);
    }

    private Widget folderRenameField(String key) {
        String name = ContentTree.title(key);
        FlatField field = new FlatField(name, next -> renameFolder(key, name, next)).boxed().reportUnchanged();
        field.id("content.name");
        field.layout(style -> style.sizePercent(100.0f, 100.0f));
        field.beginEdit();
        return field;
    }

    private void renameFolder(String key, String before, String next) {
        if (!key.equals(renaming)) return;
        renaming = null;
        if (next.equals(before)) {
            refreshFiles();
            return;
        }
        String reason = project.renameFolder(key, next);
        if (!reason.isEmpty()) {
            fail(reason);
            refreshFiles();
            return;
        }
        String target = ContentTree.parent(key).orElse(ContentTree.PROJECT) + next + "/";
        if (expanded.remove(key)) expanded.add(target);
        choose(target);
        say("Renamed to " + next);
        reconcile(open -> open.startsWith(key) ? target + open.substring(key.length()) : open);
        refresh();
    }

    private void deleteFolder(String key) {
        if (project.protectedFromDeletion(key)) {
            fail("'" + key + "' contains content required by the mod and cannot be deleted.");
            return;
        }
        if (!project.deleteFolder(key)) {
            fail("'" + key + "' cannot be deleted.");
            return;
        }
        say("Deleted " + key + " with everything in it. Undo brings it back.");
        reconcile(open -> open);
        refresh();
    }

    private Widget assetCell(ContentTree.Item item) {
        ContentTile tile = tile(item.title(), assets().preview(item.asset(), pictureSize()), null, item.key());
        tile.id("content." + item.key());
        tile.onClick(click -> {
            select(item.key());
            say(item.asset().id());
        });
        draggable(tile, item.asset()::payload);
        return tile;
    }

    private ContentTile tile(String title, Widget picture, Widget caption, String key) {
        ContentTile tile = new ContentTile(title, picture, caption, listed(),
                () -> chosen.contains(key) || key.equals(dropHover));
        tile.on(PointerEnteredEvent.TYPE, event -> {
            if (tile.shortened()) showTooltip(tile, title);
        });
        tile.on(PointerExitedEvent.TYPE, event -> hideTooltip());
        return tile;
    }

    private float pictureSize() {
        return listed() ? ContentTile.LIST_ICON : iconSize();
    }

    private Assets assets() {
        return Assets.of(context);
    }

    /**
     * Полное имя для подписи, которая не поместилась. Подсказка одна на панель и переезжает к нужной ячейке.
     */
    private void showTooltip(Widget tile, String text) {
        OverlayLayer overlay = context.service(OverlayLayer.class).orElse(null);
        if (overlay == null) return;
        if (tooltip == null) {
            tooltip = new Tooltip();
            EditorStyles.styleTooltip(tooltip);
            overlay.addOverlay(tooltip);
        }
        tooltip.anchor(tile).text(text);
        tooltip.visible(true);
    }

    // ------------------------------------------------------------------ выбор и открытие

    private void hideTooltip() {
        if (tooltip == null) return;
        tooltip.visible(false);
        tooltip.anchor(null);
    }

    /**
     * Тип, который виджет проекта получил в схеме; пусто, если его документ не читается.
     */
    Optional<TypeInfo<?>> widgetType(String path) {
        return WidgetRoot.name(project.session(path).document().root()).flatMap(name -> project.schema().type(name));
    }

    private void clicked(String key, Runnable open) {
        focusFiles();
        boolean toggle = held(KeyCodes.LEFT_CONTROL, KeyCodes.RIGHT_CONTROL);
        boolean range = held(KeyCodes.LEFT_SHIFT, KeyCodes.RIGHT_SHIFT);
        if (toggle || range) {
            lastClicked = null;
            pick(key, toggle, range);
            return;
        }
        long now = clock.getAsLong();
        boolean twice = key.equals(lastClicked) && now - lastClick <= DOUBLE_CLICK_MILLIS;
        lastClicked = twice ? null : key;
        lastClick = now;
        if (twice) open.run();
        else select(key);
    }

    private boolean held(int... keys) {
        return files.uiContext() != null && files.uiContext().keyboard().isAnyDown(keys);
    }

    /**
     * Выбор щелчком с клавишами: с Ctrl ячейка добавляется к выбору или уходит из него, с Shift выбираются все ячейки от
     * прошлого щелчка; Ctrl+Shift добавляет диапазон к уже выбранному.
     */
    void pick(String key, boolean toggle, boolean range) {
        List<String> keys = cells.stream().map(Cell::key).toList();
        int from = keys.indexOf(anchor);
        int to = keys.indexOf(key);
        if (range && from >= 0 && to >= 0) {
            if (!toggle) chosen.clear();
            chosen.addAll(keys.subList(Math.min(from, to), Math.max(from, to) + 1));
            chosen.remove(key);
            chosen.add(key); // главной остаётся ячейка под указателем
            selected = key;
        } else if (toggle) {
            if (!chosen.remove(key)) chosen.add(key);
            selected = chosen.isEmpty() ? null : chosen.contains(key) ? key : last(chosen);
            anchor = key;
        } else {
            choose(key);
        }
        repaintTiles();
    }

    /**
     * Выбор меняет только вид ячеек: пересобирать их нельзя, иначе оборвалось бы начатое перетаскивание.
     */
    private void select(String key) {
        choose(key);
        repaintTiles();
    }

    /**
     * Выбрана одна ячейка; {@code null} снимает выбор.
     */
    private void choose(String key) {
        selected = key;
        anchor = key;
        chosen.clear();
        if (key != null) chosen.add(key);
    }

    private void repaintTiles() {
        for (Widget cell : files.children()) {
            if (cell instanceof ContentTile tile) tile.invalidate(InvalidationFlags.VISUAL);
        }
    }

    /**
     * @return выбранные файлы и папки проекта, которые можно переносить и копировать; ассеты игры сюда не входят
     */
    List<String> chosenPaths() {
        return chosen.stream().filter(key -> project.has(key)
                || key.endsWith("/") && projectFolder(key) && !kindRoot(key) && project.hasFolder(key)).toList();
    }

    /**
     * @return все выбранные ячейки; нужно тестам
     */
    java.util.Set<String> chosen() {
        return java.util.Collections.unmodifiableSet(chosen);
    }

    private void focusFiles() {
        if (files.uiContext() != null) files.uiContext().focusManager().requestFocus(files);
    }

    // ------------------------------------------------------------------ копирование и удаление нескольких

    /**
     * Клавиши обозревателя: Ctrl+A, C, V, D — выбрать всё, копировать, вставить и дублировать; Delete — удалить,
     * F2 — переименовать.
     *
     * @return {@code true}, если клавиша обработана
     */
    boolean key(int keyCode, boolean control) {
        if (control) {
            switch (keyCode) {
                case KeyCodes.A -> {
                    chosen.clear();
                    for (Cell cell : cells) chosen.add(cell.key());
                    selected = chosen.isEmpty() ? null : last(chosen);
                    repaintTiles();
                }
                case KeyCodes.C -> copyChosen();
                case KeyCodes.V -> paste(shownFolder);
                case KeyCodes.D -> duplicateChosen();
                default -> {
                    return false;
                }
            }
            return true;
        }
        switch (keyCode) {
            case KeyCodes.DELETE -> deleteChosen();
            case KeyCodes.F2 -> {
                if (selected == null || chosen.size() != 1) return false;
                if (selected.endsWith("/") ? !projectFolder(selected) || kindRoot(selected) : !project.has(selected))
                    return false;
                startRenaming(selected);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * Запоминает выбранные файлы и папки проекта для вставки.
     */
    void copyChosen() {
        copy(chosenPaths());
    }

    void copy(List<String> paths) {
        if (paths.isEmpty()) {
            fail("Select project files or folders to copy.");
            return;
        }
        clipboard = paths;
        say("Copied " + (paths.size() == 1 ? paths.get(0) : paths.size() + " items") + ". Paste them into a folder.");
    }

    /**
     * Вставляет скопированное в папку. Копии получают новые имена: {@code cardCopy}, {@code cardCopy2}…
     *
     * @param target папка проекта
     */
    void paste(String target) {
        if (clipboard.isEmpty()) {
            fail("Nothing to paste: copy files first.");
            return;
        }
        if (!projectFolder(target)) {
            fail("Files can only be pasted into a project folder.");
            return;
        }
        copied(project.copy(clipboard, target), "Pasted");
    }

    /**
     * Копирует выбранное рядом с оригиналом.
     */
    void duplicateChosen() {
        duplicate(chosenPaths());
    }

    /**
     * Копирует файлы и папки рядом с оригиналами.
     *
     * @param paths файлы и папки одной папки
     */
    void duplicate(List<String> paths) {
        if (paths.isEmpty()) {
            fail("Select project files or folders to duplicate.");
            return;
        }
        Map<String, List<String>> byFolder = new java.util.LinkedHashMap<>();
        for (String path : paths) {
            byFolder.computeIfAbsent(path.substring(0, path.lastIndexOf('/', path.length() - 2) + 1),
                    folder -> new java.util.ArrayList<>()).add(path);
        }
        if (byFolder.size() > 1) {
            fail("Duplicate items from one folder at a time.");
            return;
        }
        var entry = byFolder.entrySet().iterator().next();
        copied(project.copy(entry.getValue(), entry.getKey()), "Duplicated");
    }

    private void copied(Project.Copied copied, String verb) {
        if (!copied.ok()) {
            fail(copied.reason());
            return;
        }
        List<String> created = copied.created();
        String first = created.get(0);
        shownFolder = first.substring(0, first.lastIndexOf('/', first.length() - 2) + 1);
        search.text("");
        chosen.clear();
        chosen.addAll(created);
        selected = last(created);
        anchor = selected;
        say(verb + " " + (created.size() == 1 ? created.get(0) : created.size() + " items"));
        refresh();
        reveal(first);
    }

    /**
     * Удаляет выбранное одной правкой; то, чем пользуются оставшиеся файлы, не удаляется.
     */
    void deleteChosen() {
        delete(chosenPaths());
    }

    /**
     * Удаляет файлы и папки одной правкой.
     *
     * @param paths файлы и папки проекта
     */
    void delete(List<String> paths) {
        if (paths.isEmpty()) return;
        if (paths.size() == 1) {
            String path = paths.get(0);
            if (path.endsWith("/")) deleteFolder(path);
            else delete(path);
            return;
        }
        String reason = project.deleteIfUnused(paths);
        if (!reason.isEmpty()) {
            fail(reason);
            return;
        }
        say("Deleted " + paths.size() + " items. Undo brings them back.");
        reconcile(open -> open);
        refresh();
    }

    /**
     * Открывает документ вкладкой; уже открытый становится текущим, а ресурс только выбирается.
     *
     * @param path путь в проекте
     */
    void open(String path) {
        choose(path);
        Project.Entry entry = entry(path);
        if (entry != null && entry.document()) {
            context.document(opened(path).orElseGet(() -> new ProjectDocument(project, path, folder, this::fail)));
        } else if (entry != null && Project.isStylePack(path)) {
            if (!DocumentModes.available(UiEditor.sessionOf(context)).contains(DocumentModes.Mode.STYLES)) {
                var screen = project.entries().stream().filter(file -> file.kind() == Project.Kind.SCREEN
                        || file.kind() == Project.Kind.COMPONENT).findFirst();
                if (screen.isEmpty()) {
                    fail("Create a screen or component to preview this style pack.");
                    return;
                }
                open(screen.get().path());
                choose(path);
            }
            context.require(DocumentModes.class).show(DocumentModes.Mode.STYLES);
            context.require(StylePackPanel.class).open(path);
        }
        refreshFiles();
    }

    /**
     * Показывает файл в его папке и выбирает его.
     *
     * @param path путь в проекте
     */
    void locate(String path) {
        shownFolder = path.substring(0, path.lastIndexOf('/') + 1);
        search.text("");
        choose(path);
        refresh();
        reveal(path);
    }

    /**
     * Открывает первый документ проекта; в пустом проекте ничего не происходит.
     */
    void openFirst() {
        if (EditorState.reopen(context, path -> entry(path) != null, this::open)) return;
        // Сначала экран: с него начинается UI, особенно у проекта поверх пака мода.
        project.entries().stream().filter(entry -> entry.kind().document())
                .min(java.util.Comparator.comparing(entry -> entry.kind() != Project.Kind.SCREEN))
                .ifPresent(entry -> open(entry.path()));
    }

    private Optional<ProjectDocument> opened(String path) {
        for (EditorDocument document : context.documents().open()) {
            if (document instanceof ProjectDocument found && found.path().equals(path)) return Optional.of(found);
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------ меню

    private Project.Entry entry(String path) {
        return project.entries().stream().filter(entry -> entry.path().equals(path)).findFirst().orElse(null);
    }

    /**
     * @return виды файлов, которые можно создать
     */
    List<ContextMenus.Entry> newMenu() {
        boolean inProject = !shownFolder.startsWith(ContentTree.GAME);
        return List.of(ContextMenus.Entry.of("Folder", inProject, () -> createFolder(shownFolder)),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Screen", () -> create(Project.Kind.SCREEN)),
                ContextMenus.Entry.of("Reusable widget", () -> create(Project.Kind.COMPONENT)),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Struct", () -> create(Project.Kind.STRUCT)),
                ContextMenus.Entry.of("Import font…", () -> show(PackFonts.FOLDER)),
                ContextMenus.Entry.submenu("Shader Graph", shaderTargets(Project.Kind.SHADER.folder())));
    }

    /**
     * Что можно создать в папке проекта: папку и файлы её вида. В корне проекта — всё, файлы ложатся в папки видов.
     *
     * @param folder папка проекта
     * @return пункты меню
     */
    List<ContextMenus.Entry> newMenu(String folder) {
        List<ContextMenus.Entry> entries = new java.util.ArrayList<>();
        entries.add(ContextMenus.Entry.of("New folder", () -> createFolder(folder)));
        boolean root = folder.equals(ContentTree.PROJECT);
        for (Project.Kind kind : List.of(Project.Kind.SCREEN, Project.Kind.COMPONENT, Project.Kind.STRUCT)) {
            if (!root && !folder.startsWith(kind.folder())) continue;
            String into = root ? kind.folder() : folder;
            entries.add(ContextMenus.Entry.of("New " + switch (kind) {
                case SCREEN -> "screen";
                case COMPONENT -> "reusable widget";
                default -> "struct";
            }, () -> create(kind, into)));
        }
        if (root || folder.startsWith(Project.Kind.SHADER.folder())) {
            entries.add(ContextMenus.Entry.submenu("New Shader Graph", shaderTargets(root ? Project.Kind.SHADER.folder() : folder)));
        }
        return entries;
    }

    private List<ContextMenus.Entry> shaderTargets(String folder) {
        return dev.sixik.unigui.xaml.shader.ShaderTargets.all().stream()
                .map(target -> ContextMenus.Entry.of(target.title(), () -> createShaderGraph(target, folder))).toList();
    }

    /**
     * @param entry файл
     * @return меню файла
     */
    List<ContextMenus.Entry> menu(Project.Entry entry) {
        boolean document = entry.document();
        boolean widget = document && entry.kind() != Project.Kind.STRUCT && entry.kind() != Project.Kind.SHADER;
        boolean many = chosen.size() > 1;
        String folder = entry.path().substring(0, entry.path().lastIndexOf('/') + 1);
        List<ContextMenus.Entry> entries = new java.util.ArrayList<>();
        entries.add(ContextMenus.Entry.of("Open", (document || Project.isStylePack(entry.path())) && !many, () -> open(entry.path())));
        entries.add(ContextMenus.Entry.of("Edit styles", widget && !many, () -> {
            open(entry.path());
            context.service(DocumentModes.class).ifPresent(modes -> modes.show(DocumentModes.Mode.STYLES));
        }));
        entries.add(ContextMenus.Entry.separator());
        List<String> subject = subject(entry.path());
        entries.addAll(clipboardEntries(folder, subject));
        entries.add(ContextMenus.Entry.separator());
        entries.add(ContextMenus.Entry.of("Rename", "F2", document && !many, () -> startRenaming(entry.path())));
        entries.add(ContextMenus.Entry.of("Delete", "Del", subject.stream().noneMatch(project::protectedFromDeletion),
                () -> delete(subject)));
        if (project.defaults().isPresent()) {
            boolean edited = subject.stream().anyMatch(path -> project.origin(path) == Project.Origin.MODIFIED);
            entries.add(ContextMenus.Entry.separator());
            entries.add(ContextMenus.Entry.of("Reset to Default", edited, () -> resetToDefault(subject)));
        }
        return entries;
    }

    /**
     * Возвращает изменённые файлы мода к виду из мода; отменяется как структурная правка.
     */
    private void resetToDefault(List<String> paths) {
        int count = project.resetToDefault(paths);
        if (count > 0)
            say(count == 1 ? "Reset to the mod's version" : "Reset " + count + " files to the mod's version");
    }

    private void create(Project.Kind kind) {
        // Новый файл ложится в показанную папку, если она того же вида, иначе в корень вида.
        create(kind, shownFolder.startsWith(kind.folder()) ? shownFolder : kind.folder());
    }

    // ------------------------------------------------------------------ файлы

    private void create(Project.Kind kind, String parent) {
        String base = switch (kind) {
            case SCREEN -> "Screen";
            case COMPONENT -> "Widget";
            default -> "Struct";
        };
        int number = 1;
        while (project.has(parent + Project.pathOf(kind, base + number).substring(kind.folder().length()))) number++;
        Project.Entry created = switch (kind) {
            case SCREEN -> project.createScreenIn(parent, base + number);
            case COMPONENT -> project.createComponentIn(parent, base + number);
            default -> project.createStructIn(parent, base + number);
        };
        shownFolder = parent;
        search.text("");
        choose(created.path());
        renaming = created.path();
        say("Created " + created.path());
        refresh();
        reveal(created.path());
    }

    /**
     * Создаёт граф шейдера в показанной папке шейдеров или в {@code shaders/} и открывает его.
     *
     * @param target цель шейдера
     */
    void createShaderGraph(dev.sixik.unigui.xaml.shader.ShaderTarget target) {
        createShaderGraph(target, shownFolder.startsWith(Project.Kind.SHADER.folder()) ? shownFolder : Project.Kind.SHADER.folder());
    }

    private void createShaderGraph(dev.sixik.unigui.xaml.shader.ShaderTarget target, String parent) {
        int number = 1;
        while (project.has(parent + "Shader" + number + Project.SHADER_GRAPH)) number++;
        Project.Entry created = project.createShaderGraphIn(parent, "Shader" + number, target);
        shownFolder = parent;
        search.text("");
        choose(created.path());
        say("Created " + created.path());
        refresh();
        reveal(created.path());
        open(created.path());
    }

    /**
     * Прокручивает к ячейке: новый файл может оказаться ниже видимой части.
     */
    private void reveal(String key) {
        for (int i = 0; i < cells.size(); i++) {
            if (!cells.get(i).key().equals(key)) continue;
            files.scrollTo(listed() ? i * files.itemHeight()
                    : i / Math.max(1, files.gridColumns()) * (files.gridCellHeight() + 4.0f));
            return;
        }
    }

    private Widget renameField(Project.Entry entry) {
        String name = nameOf(entry);
        FlatField field = new FlatField(name, next -> rename(entry.path(), name, next)).boxed().reportUnchanged();
        field.id("content.name");
        field.layout(style -> style.sizePercent(100.0f, 100.0f));
        field.beginEdit();
        return field;
    }

    private void rename(String path, String before, String next) {
        if (!path.equals(renaming)) return; // поле уже убрано: потеря фокуса сообщает о том же вводе второй раз
        renaming = null;
        Project.Entry entry = entry(path);
        if (next.equals(before) || entry == null) {
            refreshFiles();
            return;
        }
        String reason = project.rename(path, next);
        if (!reason.isEmpty()) {
            fail(reason);
            refreshFiles();
            return;
        }
        String target = path.substring(0, path.lastIndexOf('/') + 1)
                + Project.pathOf(entry.kind(), next).substring(entry.kind().folder().length());
        choose(target);
        say("Renamed to " + next);
        reconcile(path, target);
        refresh();
    }

    private void delete(String path) {
        String reason = project.deleteIfUnused(path);
        if (!reason.isEmpty()) {
            fail(reason);
            return;
        }
        say("Deleted " + path);
        reconcile(path, path);
        refresh();
    }

    /**
     * Отменяет или повторяет создание, удаление и переименование файлов; правки внутри документов сюда не входят.
     */
    private void step(boolean undo) {
        String label = (undo ? project.undoLabel() : project.redoLabel()).orElse("");
        if (!(undo ? project.undo() : project.redo())) {
            fail(undo ? "Nothing to undo." : "Nothing to redo.");
            return;
        }
        say((undo ? "Undid " : "Redid ") + label);
        reconcile("", "");
        refresh();
    }

    /**
     * Содержимое проекта заменили целиком: вкладки получают новые сессии.
     */
    void restored() {
        say("Restored the unsaved changes.");
        reconcile("", "");
        refresh();
    }

    /**
     * Приводит вкладки в соответствие с проектом. Структурная правка пересоздаёт сессии затронутых файлов: их вкладки
     * получают новую сессию, а вкладки исчезнувших файлов закрываются.
     */
    private void reconcile(String from, String to) {
        reconcile(open -> open.equals(from) ? to : open);
    }

    /**
     * То же для правки, которая переносит много файлов: {@code moved} даёт новый путь по старому.
     */
    private void reconcile(java.util.function.UnaryOperator<String> moved) {
        for (EditorDocument document : context.documents().open()) {
            if (!(document instanceof ProjectDocument open)) continue;
            String path = moved.apply(open.path());
            if (!project.has(path)) {
                context.documents().close(open);
            } else if (!path.equals(open.path()) || project.session(path) != open.session()) {
                context.documents().replace(open, new ProjectDocument(project, path, folder, this::fail));
            }
        }
        chosen.removeIf(key -> !key.startsWith(ContentTree.GAME) && !project.has(key) && !project.hasFolder(key));
        if (selected != null && !chosen.contains(selected)) selected = chosen.isEmpty() ? null : last(chosen);
    }

    private void check() {
        problems.clearChildren();
        List<Project.Problem> found = project.check();
        if (found.isEmpty()) say("No problems.");
        else fail(found.size() + " problem(s).");
        for (Project.Problem problem : found) {
            ToolButton row = new ToolButton(EditorIcons.ERROR, problem.path() + ": " + problem.message(),
                    ToolButton.Variant.GHOST).alignStart().iconColor(EditorStyles.ERROR_RED);
            row.layout(style -> style.widthPercent(100.0f));
            row.onClick(click -> {
                if (project.has(problem.path())) open(problem.path());
            });
            problems.addChild(row);
        }
        problems.visibility(found.isEmpty() ? Visibility.COLLAPSED : Visibility.VISIBLE);
        problems.applyQueuedMutations();
    }

    boolean hasFolder() {
        return folder != null;
    }

    boolean saveStylePack(String path) {
        try {
            project.save(folder, path);
            say("Saved " + path);
            refreshFiles();
            return true;
        } catch (IOException failure) {
            fail("Cannot save " + path + ": " + failure.getMessage());
            return false;
        }
    }

    /** Записывает весь проект, включая документы, ресурсы и паспорт. */
    void saveAll() {
        if (folder == null) {
            fail("This project has no folder to save to.");
            return;
        }
        try {
            project.save(folder);
            say("Saved to " + folder);
        } catch (IOException failure) {
            fail("Cannot save: " + failure.getMessage());
        }
        context.document().ifPresent(document -> context.events().post(new EditorContext.DocumentEdited(document)));
        refreshFiles();
    }

    // ------------------------------------------------------------------ проверка, сохранение, экспорт

    private void export() {
        String namespace = project.manifest().id();
        Path exportFile = exportFor == null ? null : exportFor.apply(namespace);
        if (exportFile == null) {
            fail("This project has no export file.");
            return;
        }
        try {
            if (exportFile.getParent() != null) Files.createDirectories(exportFile.getParent());
            Files.write(exportFile, project.toArchive());
            String removed = removeOldExport(exportFile);
            exportedAs = namespace;
            say("Exported to " + exportFile + removed);
        } catch (IOException failure) {
            fail("Cannot export: " + failure.getMessage());
        }
    }

    /**
     * После смены пространства имён прежний пак этого проекта иначе остался бы в папке паков, и игра поставила бы оба.
     * Удаляется только файл, который сам этот проект и экспортировал: пак с прежним пространством имён.
     */
    private String removeOldExport(Path exportFile) {
        if (exportedAs.equals(project.manifest().id())) return "";
        Path old = exportFor.apply(exportedAs);
        if (old == null || old.equals(exportFile) || !Files.isRegularFile(old)) return "";
        try {
            if (!dev.sixik.unigui.xaml.pack.AssetPack.open(old).manifest().id().equals(exportedAs)) return "";
            Files.delete(old);
            return "; removed the old " + old.getFileName();
        } catch (IOException | RuntimeException failure) {
            return "; the old " + old.getFileName() + " is still there";
        }
    }

    private void say(String text) {
        status.text(text);
        status.color(MutableColor.rgba255(163, 167, 176, 255));
    }

    private void fail(String text) {
        status.text(text);
        status.color(EditorStyles.ERROR_RED);
    }

    /**
     * Показывает ошибку в строке состояния; нужна переходу к другому проекту.
     */
    void failed(String text) {
        fail(text);
    }

    /**
     * @return текст строки состояния; нужен тестам
     */
    String statusText() {
        return status.text();
    }

    /**
     * @return путь выбранного файла, ключ папки или ассета, либо {@code null}; нужен тестам
     */
    String selectedPath() {
        return selected;
    }

    /**
     * Перетаскиваемый файл или папка проекта.
     */
    private record Dragged(DragPayload payload, List<String> paths) {
    }

    /**
     * Ячейка правой части: вложенная папка или файл.
     */
    private record Cell(String folder, ContentTree.Item item) {
        String key() {
            return item == null ? folder : item.key();
        }
    }
}
