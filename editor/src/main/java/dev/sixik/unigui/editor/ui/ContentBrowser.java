package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.event.PointerEnteredEvent;
import dev.sixik.unigui.api.event.PointerExitedEvent;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.api.text.TextOverflowMode;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.UiIcon;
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
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.containers.SplitPanel;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Tooltip;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.dnd.DragController;
import dev.sixik.unigui.widgets.dnd.DragGhost;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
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
    /** Идентификатор панели. */
    static final String ID = "content";

    private static final long DOUBLE_CLICK_MILLIS = 400L;
    /** Левее этого положения ползунка содержимое показано списком. */
    private static final float LIST_BELOW = 0.04f;
    private static final float SMALLEST = 32.0f;
    private static final float LARGEST = 112.0f;

    /** Тип перетаскивания файла или папки проекта, у которого нет другого смысла (экран, папка). */
    static final String MOVE_TYPE = "unigui.content.move";

    private final Project project;
    private final Path folder;
    /** Файл экспорта по пространству имён пака; {@code null} — экспорта нет. */
    private final java.util.function.Function<String, Path> exportFor;
    /** Пространство имён, под которым пак экспортировали последним: после смены старый файл убирается. */
    private String exportedAs;
    /** Что тянут сейчас: путь файла или папки проекта и его payload. */
    private Dragged dragged;
    /** Папка, над которой держат перетаскиваемое. */
    private String dropHover;
    private final VBox folders = new VBox();
    private final VirtualListView files = new VirtualListView();
    private final Slider size = new Slider();
    private final HBox path = new HBox();
    private final Label count = new Label("");
    private final ContentTree tree;
    private final java.util.Set<String> expanded = new java.util.HashSet<>(List.of(ContentTree.PROJECT, ContentTree.GAME));
    /** Содержимое показанной папки: сначала папки, затем файлы. */
    private List<Cell> cells = List.of();
    private Tooltip tooltip;
    private final VBox problems = new VBox();
    private final TextField search = EditorStyles.searchField();
    private final Label status = new Label("");
    /** Время щелчков; тесты подставляют своё. */
    LongSupplier clock = System::currentTimeMillis;
    private EditorContext context;
    private String shownFolder = Project.Kind.SCREEN.folder();
    private String selected;
    private String renaming;
    private String lastClicked;
    private long lastClick;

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

    /** Перетаскиваемый файл или папка проекта. */
    private record Dragged(DragPayload payload, String path) {
    }

    /** Ячейка правой части: вложенная папка или файл. */
    private record Cell(String folder, ContentTree.Item item) {
        String key() {
            return item == null ? folder : item.key();
        }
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

        folders.layout(style -> style.widthPercent(100.0f));
        ScrollView folderScroll = new ScrollView(folders);
        EditorStyles.styleScroll(folderScroll);
        folderScroll.layout(style -> style.sizePercent(100.0f, 100.0f));

        files.id("content.grid");
        files.renderer(ContentTile.NO_SELECTION);
        files.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f).height(10.0f).minHeight(0.0f)
                .padding(5.0f).columnGap(4.0f).rowGap(4.0f));
        files.verticalScrollBar().trackColor().set(EditorStyles.SCROLLBAR_TRACK);
        files.verticalScrollBar().thumbColor().set(EditorStyles.SCROLLBAR_THUMB);
        files.verticalScrollBar().thumbHoverColor().set(EditorStyles.TEXT_MUTED);
        problems.spacing(1.0f);
        problems.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        VBox right = new VBox();
        right.layout(style -> style.sizePercent(100.0f, 100.0f));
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
            refresh();
            context.events().post(new PalettePanel.TypesChanged());
        });
        context.events().on(EditorContext.DocumentEdited.class, event -> refreshFiles());
        context.events().on(EditorContext.DocumentChanged.class, event -> {
            if (event.current() instanceof ProjectDocument document) selected = document.path();
            refreshFiles();
        });
        refresh();
        return root;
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
        path.layout(style -> style.overflow(dev.sixik.unigui.api.layout.Overflow.HIDDEN).flexGrow(1.0f).flexShrink(1.0f).width(4.0f).minWidth(0.0f).height(18.0f)
                .alignItems(Align.CENTER));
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

    /** Нижняя строка: что произошло, сколько показано и размер ячеек. */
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
        size.onValueChanged(event -> applySize());
        bar.addChild(status);
        bar.addChild(count);
        bar.addChild(size);
        bar.applyQueuedMutations();
        return bar;
    }

    private boolean listed() {
        return size.value() <= LIST_BELOW;
    }

    /** @return сторона картинки в сетке */
    private float iconSize() {
        return SMALLEST + (LARGEST - SMALLEST) * size.value();
    }

    /** Размер ячеек сетки или высота строк списка по ползунку. */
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

    private static ToolButton tool(String id, UiIcon icon, String title, Runnable action) {
        ToolButton button = new ToolButton(icon, title);
        button.id(id);
        button.onClick(click -> action.run());
        return button;
    }

    // ------------------------------------------------------------------ списки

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
                () -> key.equals(shownFolder) || key.equals(dropHover));
        if (projectFolder(key)) {
            dropTarget(row, key);
            ContextMenus.onSecondaryClick(row, context, () -> folderMenu(key));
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
    }

    /** @return показанная папка; нужна тестам */
    String shownFolder() {
        return shownFolder;
    }

    /** Путь показанной папки: щелчок по любой его части ведёт в неё. */
    private void refreshPath() {
        path.clearChildren();
        List<String> keys = new java.util.ArrayList<>(List.of(shownFolder));
        for (var parent = ContentTree.parent(shownFolder); parent.isPresent(); parent = ContentTree.parent(parent.get())) {
            keys.add(0, parent.get());
        }
        for (String key : keys) {
            if (!key.equals(keys.get(0))) path.addChild(EditorStyles.caption("›"));
            ToolButton part = new ToolButton(null, ContentTree.title(key), ToolButton.Variant.GHOST);
            part.id("content.path." + key);
            part.textPaddingX(4.0f);
            part.layout(style -> style.height(16.0f));
            part.onClick(click -> show(key));
            path.addChild(part);
        }
        path.applyQueuedMutations();
    }

    private void refreshFiles() {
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
        boolean unsaved = entry.kind().document() && (folder == null ? project.dirty(file) : project.unsaved(file));
        Widget picture = item.asset() != null ? assets().preview(item.asset(), pictureSize())
                : Picture.icon(iconOf(entry.kind()), colorOf(entry.kind()), listed() ? 0.9f : 0.62f);
        ContentTile tile = tile((unsaved ? "• " : "") + item.title(), picture,
                file.equals(renaming) ? renameField(entry) : null, file);
        tile.id("content.file." + file);
        tile.onClick(click -> clicked(file, () -> open(file)));
        ContextMenus.onSecondaryClick(tile, context, () -> {
            select(file);
            return menu(entry);
        });
        java.util.function.Supplier<DragPayload> payload = item.asset() != null ? item.asset()::payload
                : entry.kind() == Project.Kind.COMPONENT ? () -> widgetType(file).map(type -> DragPayload.of(
                        type.name().local(), PalettePanel.PAYLOAD_TYPE, type.name().local(), type)).orElse(null)
                : entry.kind() == Project.Kind.STRUCT ? () -> project.declaredStruct(file).map(name -> DragPayload.of(
                        name, TypePicker.PAYLOAD_TYPE, name, "struct:" + name)).orElse(null) : null;
        draggable(tile, movable(file, item.title(), payload));
        return tile;
    }

    private Widget folderCell(String key) {
        ContentTile tile = tile(ContentTree.title(key), Picture.icon(EditorIcons.FOLDER,
                EditorStyles.FOLDER, listed() ? 1.0f : 0.8f), key.equals(renaming) ? folderRenameField(key) : null, key);
        tile.id("content.open." + key);
        tile.onClick(click -> clicked(key, () -> show(key)));
        if (projectFolder(key)) {
            dropTarget(tile, key);
            ContextMenus.onSecondaryClick(tile, context, () -> {
                select(key);
                return folderMenu(key);
            });
            if (!kindRoot(key)) draggable(tile, movable(key, ContentTree.title(key), null));
        }
        return tile;
    }

    // ------------------------------------------------------------------ папки и перенос

    /** @return {@code true}, если это папка файлов проекта, а не ассетов игры и не корень */
    private static boolean projectFolder(String key) {
        return !key.equals(ContentTree.PROJECT) && !key.startsWith(ContentTree.GAME);
    }

    /** Папки видов ({@code screens/}, {@code components/}…) есть всегда. */
    private static boolean kindRoot(String key) {
        for (Project.Kind kind : Project.Kind.values()) if (kind.folder().equals(key)) return true;
        return false;
    }

    /**
     * Перетаскивание файла или папки: payload тот же, что ставит файл в другое место, а без него — свой, для переноса.
     * Перетаскиваемый путь запоминается, по нему папка понимает, что ей принесли.
     */
    private java.util.function.Supplier<DragPayload> movable(String path, String title,
                                                            java.util.function.Supplier<DragPayload> own) {
        return () -> {
            DragPayload payload = own == null ? null : own.get();
            if (payload == null) payload = DragPayload.of(path, MOVE_TYPE, title, path);
            dragged = new Dragged(payload, path);
            return payload;
        };
    }

    private void dropTarget(Widget zone, String key) {
        dev.sixik.unigui.widgets.dnd.DropController.attach(zone)
                .accepts(payload -> dragged != null && dragged.payload() == payload && !dragged.path().equals(key))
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
                    if (dragged != null) move(dragged.path(), key);
                });
    }

    /** Переносит файл или папку в папку; открытые вкладки едут вместе с файлами. */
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
        selected = moved;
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
        return List.of(
                ContextMenus.Entry.of("Open", () -> show(key)),
                ContextMenus.Entry.of("New folder", () -> createFolder(key)),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Rename", !fixed, () -> {
                    renaming = key;
                    String parent = ContentTree.parent(key).orElse(ContentTree.PROJECT);
                    if (cells.stream().noneMatch(cell -> cell.key().equals(key))) show(parent);
                    else refreshFiles();
                }),
                ContextMenus.Entry.of("Delete", !fixed, () -> deleteFolder(key)));
    }

    /** Новая папка в {@code parent}; сразу стоит в режиме переименования. */
    void createFolder(String parent) {
        String base = parent.equals(ContentTree.PROJECT) ? "folder" : "NewFolder";
        int number = 1;
        while (project.hasFolder(parent + base + (number == 1 ? "" : number) + "/")) number++;
        String created = project.createFolder(parent, base + (number == 1 ? "" : number));
        shownFolder = parent;
        expanded.add(parent);
        search.text("");
        selected = created;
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
        selected = target;
        say("Renamed to " + next);
        reconcile(open -> open.startsWith(key) ? target + open.substring(key.length()) : open);
        refresh();
    }

    private void deleteFolder(String key) {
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
                () -> key.equals(selected) || key.equals(dropHover));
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

    private static void draggable(Widget tile, java.util.function.Supplier<DragPayload> payload) {
        DragController.attach(tile).dragged(tile).threshold(4.0f).payload(payload).ghost(DragGhost.text());
    }

    /** Полное имя для подписи, которая не поместилась. Подсказка одна на панель и переезжает к нужной ячейке. */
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

    private void hideTooltip() {
        if (tooltip == null) return;
        tooltip.visible(false);
        tooltip.anchor(null);
    }

    static MutableColor colorOf(Project.Kind kind) {
        return switch (kind) {
            case SCREEN -> EditorStyles.INFO_BLUE;
            case COMPONENT -> EditorStyles.PLAY_GREEN;
            case STRUCT -> EditorStyles.AUDIO_GOLD;
            default -> EditorStyles.TEXT_LABEL;
        };
    }

    /** Тип, который виджет проекта получил в схеме; пусто, если его документ не читается. */
    Optional<TypeInfo<?>> widgetType(String path) {
        return WidgetRoot.name(project.session(path).document().root()).flatMap(name -> project.schema().type(name));
    }

    static UiIcon iconOf(Project.Kind kind) {
        return switch (kind) {
            case SCREEN -> EditorIcons.VIEWPORT;
            case COMPONENT -> EditorIcons.GRAPH;
            case STRUCT -> EditorIcons.STRUCT;
            default -> EditorIcons.CONTRACT;
        };
    }

    // ------------------------------------------------------------------ выбор и открытие

    private void clicked(String key, Runnable open) {
        long now = clock.getAsLong();
        boolean twice = key.equals(lastClicked) && now - lastClick <= DOUBLE_CLICK_MILLIS;
        lastClicked = twice ? null : key;
        lastClick = now;
        if (twice) open.run();
        else select(key);
    }

    /** Выбор меняет только вид ячеек: пересобирать их нельзя, иначе оборвалось бы начатое перетаскивание. */
    private void select(String key) {
        selected = key;
        for (Widget cell : files.children()) {
            if (cell instanceof ContentTile tile) tile.invalidate(InvalidationFlags.VISUAL);
        }
    }

    /**
     * Открывает документ вкладкой; уже открытый становится текущим, а ресурс только выбирается.
     *
     * @param path путь в проекте
     */
    void open(String path) {
        selected = path;
        Project.Entry entry = entry(path);
        if (entry != null && entry.kind().document()) {
            context.document(opened(path).orElseGet(() -> new ProjectDocument(project, path, folder, this::fail)));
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
        selected = path;
        refresh();
        reveal(path);
    }

    /** Открывает первый документ проекта; в пустом проекте ничего не происходит. */
    void openFirst() {
        project.entries().stream().filter(entry -> entry.kind().document()).findFirst()
                .ifPresent(entry -> open(entry.path()));
    }

    private Optional<ProjectDocument> opened(String path) {
        for (EditorDocument document : context.documents().open()) {
            if (document instanceof ProjectDocument found && found.path().equals(path)) return Optional.of(found);
        }
        return Optional.empty();
    }

    private Project.Entry entry(String path) {
        return project.entries().stream().filter(entry -> entry.path().equals(path)).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ меню

    /** @return виды файлов, которые можно создать */
    List<ContextMenus.Entry> newMenu() {
        boolean inProject = !shownFolder.startsWith(ContentTree.GAME);
        return List.of(ContextMenus.Entry.of("Folder", inProject, () -> createFolder(shownFolder)),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Screen", () -> create(Project.Kind.SCREEN)),
                ContextMenus.Entry.of("Reusable widget", () -> create(Project.Kind.COMPONENT)),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Struct", () -> create(Project.Kind.STRUCT)));
    }

    /**
     * @param entry файл
     * @return меню файла
     */
    List<ContextMenus.Entry> menu(Project.Entry entry) {
        boolean document = entry.kind().document();
        boolean widget = document && entry.kind() != Project.Kind.STRUCT;
        return List.of(
                ContextMenus.Entry.of("Open", document, () -> open(entry.path())),
                ContextMenus.Entry.of("Edit styles", widget, () -> {
                    open(entry.path());
                    context.service(DocumentModes.class).ifPresent(modes -> modes.show(DocumentModes.Mode.STYLES));
                }),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Rename", document, () -> {
                    renaming = entry.path();
                    String file = entry.path();
                    if (cells.stream().noneMatch(cell -> cell.key().equals(file))) show(file.substring(0, file.lastIndexOf('/') + 1));
                    else refreshFiles();
                }),
                ContextMenus.Entry.of("Delete", () -> delete(entry.path())));
    }

    // ------------------------------------------------------------------ файлы

    private void create(Project.Kind kind) {
        String base = switch (kind) {
            case SCREEN -> "Screen";
            case COMPONENT -> "Widget";
            default -> "Struct";
        };
        // Новый файл ложится в показанную папку, если она того же вида, иначе в корень вида.
        String parent = shownFolder.startsWith(kind.folder()) ? shownFolder : kind.folder();
        int number = 1;
        while (project.has(parent + Project.pathOf(kind, base + number).substring(kind.folder().length()))) number++;
        Project.Entry created = switch (kind) {
            case SCREEN -> project.createScreenIn(parent, base + number);
            case COMPONENT -> project.createComponentIn(parent, base + number);
            default -> project.createStructIn(parent, base + number);
        };
        shownFolder = parent;
        search.text("");
        selected = created.path();
        renaming = created.path();
        say("Created " + created.path());
        refresh();
        reveal(created.path());
    }

    /** Прокручивает к ячейке: новый файл может оказаться ниже видимой части. */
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

    /** Имя файла виджета и структуры начинается со строчной буквы, а имя самого виджета — с прописной. */
    private static String nameOf(Project.Entry entry) {
        return entry.kind() == Project.Kind.SCREEN ? entry.name()
                : Character.toUpperCase(entry.name().charAt(0)) + entry.name().substring(1);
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
        selected = target;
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

    /** Отменяет или повторяет создание, удаление и переименование файлов; правки внутри документов сюда не входят. */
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

    /** Содержимое проекта заменили целиком: вкладки получают новые сессии. */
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

    /** То же для правки, которая переносит много файлов: {@code moved} даёт новый путь по старому. */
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
        if (selected != null && !project.has(selected)) selected = null;
    }

    // ------------------------------------------------------------------ проверка, сохранение, экспорт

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

    /** Записывает весь проект: документы, ресурсы и паспорт. */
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

    /** Показывает ошибку в строке состояния; нужна переходу к другому проекту. */
    void failed(String text) {
        fail(text);
    }

    /** @return текст строки состояния; нужен тестам */
    String statusText() {
        return status.text();
    }

    /** @return путь выбранного файла, ключ папки или ассета, либо {@code null}; нужен тестам */
    String selectedPath() {
        return selected;
    }
}
