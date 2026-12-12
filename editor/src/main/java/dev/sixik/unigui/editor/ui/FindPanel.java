package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.SessionChange;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.project.ProjectSearch;
import dev.sixik.unigui.xaml.project.ProjectSearch.Hit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Find in Project: ищет виджеты, переменные, ноды и текст во всех файлах проекта, а без проекта в открытом документе.
 * Щелчок по находке открывает её документ в подходящем режиме и показывает место.
 */
final class FindPanel extends SessionPanel {
    /** Идентификатор панели в каркасе. */
    static final String ID = "find";

    /**
     * Просьба искать; панель к этому моменту открыта.
     *
     * @param query искомый текст или {@code null}, чтобы оставить прежний
     */
    private record Request(String query) {
    }

    /** Кнопки отбора. */
    private enum Group {
        WIDGETS("Widgets", ProjectSearch.Kind.WIDGET, ProjectSearch.Kind.ANIMATION),
        VARIABLES("Variables", ProjectSearch.Kind.VARIABLE),
        GRAPH("Graph", ProjectSearch.Kind.FUNCTION, ProjectSearch.Kind.NODE, ProjectSearch.Kind.COMMENT),
        TEXT("Text", ProjectSearch.Kind.TEXT);

        private final String title;
        private final List<ProjectSearch.Kind> kinds;

        Group(String title, ProjectSearch.Kind... kinds) {
            this.title = title;
            this.kinds = List.of(kinds);
        }
    }

    /**
     * Строка списка.
     *
     * @param path файл
     * @param hit  находка или {@code null} у строки самого файла
     * @param hits сколько находок в файле
     */
    private record Row(String path, Hit hit, int hits) {
    }

    private final ComponentView componentView;
    private final ProjectSearch engine = new ProjectSearch();
    private final TextField search = EditorStyles.searchField();
    private final Label summary = EditorStyles.caption("");
    private final VirtualListView list = new VirtualListView();
    private final Set<Group> shownGroups = EnumSet.allOf(Group.class);
    private List<Row> rows = List.of();
    private int selected = -1;
    private boolean stale;

    FindPanel(ComponentView componentView) {
        this.componentView = componentView;
    }

    /**
     * Открывает панель и ставит курсор в поле поиска.
     *
     * @param context контекст редактора
     * @param query   искомый текст или {@code null}, чтобы оставить прежний
     */
    static void open(EditorContext context, String query) {
        context.commands().run(DocumentEditor.OPEN_PANEL + ID, context);
        context.events().post(new Request(query));
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Find in Project";
    }

    @Override
    public UiIcon icon() {
        return EditorIcons.SEARCH;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.BOTTOM;
    }

    @Override
    public float share() {
        return 0.32f;
    }

    /** Правка документа приходит много раз за кадр: поиск повторяется один раз, в начале кадра. */
    private final class Refresher extends WidgetBase {
        private boolean focus;

        private Refresher() {
            layout(style -> style.size(0.0f, 0.0f).flexShrink(0.0f));
        }

        @Override
        public void tick(FrameContext frame) {
            super.tick(frame);
            if (focus && uiContext() != null) {
                focus = false;
                uiContext().focusManager().requestFocus(search);
                search.selectAll();
            }
            if (stale) refresh();
        }
    }

    @Override
    protected Widget build(EditorContext context) {
        VBox root = new VBox();
        root.layout(style -> style.sizePercent(100.0f, 100.0f));
        Refresher refresher = new Refresher();
        list.id("find.results");
        list.itemHeight(FindRow.HEIGHT);
        list.renderer(ContentTile.NO_SELECTION);
        list.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f).height(10.0f).minHeight(0.0f));
        list.verticalScrollBar().trackColor().set(EditorStyles.SCROLLBAR_TRACK);
        list.verticalScrollBar().thumbColor().set(EditorStyles.SCROLLBAR_THUMB);
        list.verticalScrollBar().thumbHoverColor().set(EditorStyles.TEXT_MUTED);
        root.addChild(toolbar());
        root.addChild(list);
        root.addChild(refresher);
        root.applyQueuedMutations();
        root.on(KeyPressedEvent.TYPE, event -> {
            // Поле само забирает стрелки, поэтому список получает их раньше.
            if (event.phase() == EventPhase.CAPTURE && search.focused() && key(event.keyCode())) event.cancel();
        });
        context.events().on(Request.class, request -> {
            if (request.query() != null) search.text(request.query());
            refresher.focus = true;
            refresh();
        });
        context.service(Project.class).ifPresent(project -> project.onChanged(() -> stale = true));
        refresh();
        return root;
    }

    private Widget toolbar() {
        HBox bar = new HBox();
        bar.spacing(3.0f);
        bar.layout(style -> style.widthPercent(100.0f).height(25.0f).flexShrink(0.0f).padding(4.0f, 3.0f)
                .alignItems(Align.CENTER));
        search.id("find.search");
        search.placeholder("Widget, variable, node or text");
        search.layout(style -> style.width(220.0f).flexGrow(0.0f).flexShrink(1.0f).minWidth(0.0f));
        search.onTextChanged(event -> {
            selected = -1;
            list.scrollTo(0.0f);
            refresh();
        });
        bar.addChild(search);
        for (Group group : Group.values()) {
            ToolButton filter = new ToolButton(null, group.title, ToolButton.Variant.GHOST);
            filter.id("find.filter." + group.title);
            filter.active(true);
            filter.onClick(click -> {
                boolean shown = !shownGroups.remove(group);
                if (shown) shownGroups.add(group);
                filter.active(shown);
                refresh();
            });
            bar.addChild(filter);
        }
        summary.id("find.summary");
        summary.layout(style -> style.flexShrink(1.0f).minWidth(0.0f).margin(6.0f, 0.0f));
        bar.addChild(summary);
        bar.applyQueuedMutations();
        return bar;
    }

    @Override
    protected void bound(EditorSession next) {
        // В проекте находки не зависят от открытого документа.
        if (context().service(Project.class).isEmpty()) stale = true;
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case DOCUMENT_CHANGED, REVERTED -> stale = true;
            default -> { }
        }
    }

    // ------------------------------------------------------------------ поиск

    private List<ProjectSearch.Source> sources() {
        Project project = context().service(Project.class).orElse(null);
        if (project != null) return ProjectSearch.sources(project);
        EditorSession session = session().orElse(null);
        return session == null ? List.of()
                : List.of(new ProjectSearch.Source(context().document().orElseThrow().title(), session.text()));
    }

    /** Повторяет поиск и показывает находки. */
    void refresh() {
        stale = false;
        Set<ProjectSearch.Kind> kinds = EnumSet.of(ProjectSearch.Kind.FILE);
        shownGroups.forEach(group -> kinds.addAll(group.kinds));
        boolean asked = !search.text().isBlank();
        ProjectSearch.Result result = asked ? engine.search(sources(), search.text(), kinds)
                : new ProjectSearch.Result(List.of(), false);
        Map<String, List<Hit>> files = new LinkedHashMap<>();
        for (Hit hit : result.hits()) {
            List<Hit> inside = files.computeIfAbsent(hit.path(), path -> new ArrayList<>());
            if (hit.kind() != ProjectSearch.Kind.FILE) inside.add(hit);
        }
        List<Row> next = new ArrayList<>();
        files.forEach((path, hits) -> {
            next.add(new Row(path, null, hits.size()));
            hits.forEach(hit -> next.add(new Row(path, hit, 0)));
        });
        rows = next;
        if (selected >= rows.size()) selected = -1;
        list.itemFactory(index -> index < rows.size() ? row(index) : null);
        list.itemCount(rows.size());
        int places = files.values().stream().mapToInt(List::size).sum();
        summary.text(!asked ? "" : rows.isEmpty() ? "Nothing found"
                : (result.truncated() ? "First " : "") + count(places, "match", "matches") + " in "
                + count(files.size(), "file", "files"));
        summary.visibility(asked ? Visibility.VISIBLE : Visibility.COLLAPSED);
    }

    private static String count(int number, String one, String many) {
        return number + " " + (number == 1 ? one : many);
    }

    // ------------------------------------------------------------------ строки

    private Widget row(int index) {
        Row row = rows.get(index);
        String query = search.text().trim().toLowerCase(Locale.ROOT);
        FindRow widget;
        if (row.hit() == null) {
            int slash = row.path().lastIndexOf('/') + 1;
            Project.Kind kind = kindOf(row.path());
            widget = new FindRow(row.path().substring(slash), ContentBrowser.iconOf(kind), ContentBrowser.colorOf(kind),
                    row.path().substring(0, Math.max(0, slash - 1)), row.hits() == 0 ? "" : String.valueOf(row.hits()),
                    query, true, () -> selected == index);
        } else {
            widget = new FindRow(row.hit().title(), icon(row.hit()), tint(row.hit()), row.hit().match(), where(row.hit()),
                    query, false, () -> selected == index);
        }
        widget.id("find.row." + index);
        widget.onClick(click -> choose(index));
        return widget;
    }

    private Project.Kind kindOf(String path) {
        return context().service(Project.class).flatMap(project -> project.entries().stream()
                .filter(entry -> entry.path().equals(path)).findFirst()).map(Project.Entry::kind).orElse(Project.Kind.SCREEN);
    }

    private static UiIcon icon(Hit hit) {
        return switch (hit.kind()) {
            case WIDGET -> EditorIcons.HIERARCHY;
            case VARIABLE -> hit.element().equals("Event") ? EditorIcons.BOLT : EditorIcons.CONTRACT;
            case FUNCTION, NODE -> EditorIcons.GRAPH;
            case ANIMATION -> EditorIcons.ANIMATION;
            case COMMENT -> EditorIcons.INFO;
            default -> EditorIcons.CODE;
        };
    }

    private static ColorView tint(Hit hit) {
        return hit.kind() == ProjectSearch.Kind.TEXT ? EditorStyles.TEXT_MUTED : EditorStyles.TEXT_LABEL;
    }

    private static String where(Hit hit) {
        return switch (hit.kind()) {
            case VARIABLE -> switch (hit.element()) {
                case "Param" -> "Parameter";
                case "Var" -> hit.graph().isEmpty() ? "Variable" : "Variable in " + hit.graph();
                default -> hit.element();
            };
            case FUNCTION -> "Function";
            case ANIMATION -> "Animation";
            case WIDGET -> "Widget";
            case NODE, COMMENT -> hit.graph().isEmpty() ? "EventGraph" : hit.graph();
            default -> "Line " + hit.line();
        };
    }

    // ------------------------------------------------------------------ выбор и переход

    private boolean key(int code) {
        if (rows.isEmpty()) return false;
        switch (code) {
            case KeyCodes.DOWN -> select(Math.min(rows.size() - 1, selected + 1));
            case KeyCodes.UP -> select(Math.max(0, selected - 1));
            case KeyCodes.ENTER, KeyCodes.KEYPAD_ENTER -> {
                // Без выбора Enter открывает первую находку, а не файл над ней.
                int first = rows.get(0).hit() == null && rows.size() > 1 && rows.get(1).hit() != null ? 1 : 0;
                choose(selected < 0 ? first : selected);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void select(int index) {
        selected = index;
        float top = index * FindRow.HEIGHT;
        float shown = list.layoutBounds().height();
        if (top < list.scrollY()) list.scrollTo(top);
        else if (top + FindRow.HEIGHT > list.scrollY() + shown) list.scrollTo(top + FindRow.HEIGHT - shown);
        list.invalidate(dev.sixik.unigui.api.core.InvalidationFlags.VISUAL);
        for (Widget child : list.children()) child.invalidate(dev.sixik.unigui.api.core.InvalidationFlags.VISUAL);
    }

    /** Открывает строку списка. */
    private void choose(int index) {
        select(index);
        Row row = rows.get(index);
        ContentBrowser files = context().service(ContentBrowser.class).orElse(null);
        if (files != null && !kindOf(row.path()).document()) {
            run(DocumentEditor.OPEN_PANEL + ContentBrowser.ID);
            files.locate(row.path());
            return;
        }
        if (files != null) files.open(row.path());
        if (row.hit() == null) {
            run(DocumentEditor.OPEN_PANEL + ID);
            return;
        }
        EditorSession session = UiEditor.sessionOf(context());
        if (session == null) return;
        if (!show(session, row.hit())) showText(row.hit());
        // У каждого режима своя раскладка: без этого после перехода список находок пропадал бы.
        run(DocumentEditor.OPEN_PANEL + ID);
        if (row.hit().kind() == ProjectSearch.Kind.ANIMATION) run(DocumentEditor.OPEN_PANEL + AnimationsPanel.ID);
    }

    /** @return {@code false}, если место видно только в тексте */
    private boolean show(EditorSession session, Hit hit) {
        switch (hit.kind()) {
            case WIDGET -> {
                UiNode node = hit.widget().resolve(session.document()).orElse(null);
                // Текст с ошибкой не совпадает с деревом, оставшимся от прежнего разбора.
                if (node == null || !session.diagnostics(EditorSession.Channel.PARSE).isEmpty()
                        || !node.type().local().equals(hit.element())) return false;
                run(DocumentModes.Mode.DESIGNER.command());
                session.select(node);
            }
            case VARIABLE -> {
                if (hit.element().equals("Field")) {
                    run(DocumentModes.Mode.FIELDS.command());
                    return true;
                }
                showEntry(session, !hit.graph().isEmpty() ? ComponentView.LOCAL : hit.element(), hit);
            }
            case FUNCTION -> showEntry(session, ComponentView.FUNCTION, hit);
            case NODE, COMMENT -> GraphPanel.show(context(), componentView, hit.graph(), hit.name());
            case ANIMATION -> {
                run(DocumentModes.Mode.DESIGNER.command());
                componentView.animation().select(hit.name());
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void showEntry(EditorSession session, String kind, Hit hit) {
        run(DocumentModes.Mode.GRAPH.command());
        if (kind.equals(ComponentView.FUNCTION)) componentView.graph(hit.name());
        else if (kind.equals(ComponentView.LOCAL)) componentView.graph(hit.graph());
        session.select((UiNode) null);
        componentView.entry(new ComponentView.Entry(kind, hit.name()));
    }

    private void showText(Hit hit) {
        run(DocumentModes.Mode.XAML.command());
        context().events().post(new CodePanel.Reveal(hit.line(), hit.column()));
    }

    private void run(String command) {
        context().commands().run(command, context());
    }

    /** @return строки списка: файлы и находки под ними; нужны тестам */
    List<String> shown() {
        return rows.stream().map(row -> row.hit() == null ? row.path() : "  " + row.hit().title()).toList();
    }
}
