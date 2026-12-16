package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.PointerEnteredEvent;
import dev.sixik.unigui.api.event.PointerExitedEvent;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.CanvasWidget;
import dev.sixik.unigui.widgets.dnd.DragController;
import dev.sixik.unigui.widgets.dnd.DragGhost;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.dnd.DragOverEvent;
import dev.sixik.unigui.widgets.dnd.DragDropEvent;
import dev.sixik.unigui.widgets.dnd.DropController;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.widgets.navigation.TreeView;
import dev.sixik.unigui.widgets.navigation.TreeViewNode;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Hierarchy;
import dev.sixik.unigui.xaml.edit.SessionChange;

import java.util.*;

/**
 * Дерево узлов документа в виде {@link TreeView}, как иерархия сцены в Unity: строки со стрелкой раскрытия, отступами
 * по глубине и подсветкой выбора. Выбор строки выбирает узел во всех панелях, а выбор в предпросмотре раскрывает путь
 * к узлу и прокручивает дерево к нему. Строки перетаскиваются и принимают перетаскиваемое (палитру и другие строки);
 * правая кнопка открывает меню действий.
 */
final class HierarchyPanel extends SessionPanel {
    private final TextField filter = EditorStyles.searchField();    private final TreeView tree = new TreeView() {
        @Override
        protected boolean toggleExpansionOnRowClick() {
            return !held(KeyCodes.LEFT_CONTROL, KeyCodes.RIGHT_CONTROL, KeyCodes.LEFT_SHIFT, KeyCodes.RIGHT_SHIFT);
        }
    };
    private final Map<UiNode, TreeViewNode> nodes = new IdentityHashMap<>();
    /**
     * Свёрнутые автором узлы; сравниваются по идентичности, потому что правка документа не создаёт узлы заново.
     */
    private final Set<UiNode> collapsed = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ComponentView componentView;
    /**
     * Строка, с которой Shift и щелчок начинает диапазон.
     */
    private UiNode rangeStart;
    /**
     * Узел, щелчок по которому уже обработан событием выбора дерева.
     */
    private UiNode handled;
    private ScrollView scroll;
    private boolean syncing;
    private boolean scrollPending;
    private UiNode revealed;
    private boolean hoverBound;
    HierarchyPanel(ComponentView componentView) {
        this.componentView = componentView;
    }

    /**
     * Подпись строки: тип обычным цветом, идентификатор приглушённым, потому что читается вторым.
     */
    private static RichText rowText(String label) {
        int mark = label.indexOf(" #");
        if (mark < 0) return RichText.plain(label);
        return RichText.builder().append(label.substring(0, mark)).color(EditorStyles.TEXT_SECONDARY)
                .append(label.substring(mark)).build();
    }

    @Override
    public String id() {
        return UiEditor.HIERARCHY;
    }

    @Override
    public String title() {
        return "Hierarchy";
    }

    @Override
    public dev.sixik.unigui.api.render.UiIcon icon() {
        return dev.sixik.unigui.editor.style.EditorIcons.HIERARCHY;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.LEFT;
    }

    @Override
    public float share() {
        return 0.22f;
    }

    @Override
    protected Widget build(EditorContext editorContext) {
        VBox root = new VBox();
        root.layout(style -> style.sizePercent(100.0f, 100.0f));
        filter.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        filter.onTextChanged(event -> refresh());

        EditorStyles.styleTreeView(tree);
        tree.iconMode(TreeView.TreeIconMode.NONE);
        tree.layout(style -> style.widthPercent(100.0f));
        tree.onRowCreated(this::rowCreated);
        tree.onSelectionChanged(event -> {
            if (syncing) return;
            TreeViewNode selected = tree.selectedNode();
            EditorSession session = session().orElse(null);
            if (session != null && selected != null && selected.userData() instanceof UiNode node) {
                handled = node;
                click(session, node);
            }
        });
        scroll = new ScrollView(tree);
        EditorStyles.styleScroll(scroll);
        scroll.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f));

        // Раскладка строк известна только при отрисовке: прокрутка к выбранной строке откладывается до неё.
        CanvasWidget probe = new CanvasWidget();
        probe.layout(style -> style.size(0.0f, 0.0f).flexShrink(0.0f));
        probe.onDraw(draw -> revealSelected());
        root.addChild(EditorStyles.searchBar(filter));
        root.addChild(scroll);
        root.addChild(probe);
        root.applyQueuedMutations();
        return root;
    }

    @Override
    protected void bound(EditorSession next) {
        refresh();
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case DOCUMENT_CHANGED, REVERTED -> refresh();
            case SELECTION_CHANGED -> showSelection();
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ построение дерева

    private void refresh() {
        if (!hoverBound) hoverBound = true;
        syncing = true;
        try {
            tree.beginBatch();
            tree.clearRoots();
            nodes.clear();
            EditorSession session = session().orElse(null);
            if (session != null) build(session);
            tree.endBatch();
        } finally {
            syncing = false;
        }
        showSelection();
    }

    private void build(EditorSession session) {
        boolean filtering = !filter.text().isBlank();
        List<Hierarchy.Row> rows = Hierarchy.filter(Hierarchy.rows(session.document(), session.schema()), filter.text());
        List<TreeViewNode> stack = new ArrayList<>(); // последний узел на каждой глубине
        for (Hierarchy.Row row : rows) {
            TreeViewNode node = new TreeViewNode(rowText(row.label()));
            node.userData(row.node());
            UiIcon icon = EditorIcons.forWidget(row.node().type().local());
            node.iconDraw((draw, owner, x, y, width, height) -> icon.draw(draw, x + 2.0f, y + 2.0f, width - 4.0f,
                    row.node() == session.document().root() ? EditorStyles.INFO_BLUE : EditorStyles.TEXT_LABEL));
            nodes.put(row.node(), node);
            int depth = filtering ? 0 : row.depth();
            while (stack.size() > depth) stack.remove(stack.size() - 1);
            if (depth == 0 || stack.isEmpty()) {
                tree.addRoot(node);
                if (!filtering) stack.clear();
            } else {
                stack.get(stack.size() - 1).addChild(node);
            }
            stack.add(node);
        }
        for (Map.Entry<UiNode, TreeViewNode> entry : nodes.entrySet()) {
            entry.getValue().silentExpanded(!collapsed.contains(entry.getKey()));
        }
    }

    /**
     * Подсвечивает выбранный узел сессии; путь к нему раскрывается, чтобы строка была видна.
     */
    private void showSelection() {
        EditorSession session = session().orElse(null);
        UiNode selected = session == null ? null : session.selected().orElse(null);
        syncing = true;
        try {
            if (selected == null) {
                tree.clearSelection();
            } else {
                TreeViewNode node = nodes.get(selected);
                if (node != null) {
                    if (selected != revealed) {
                        for (TreeViewNode up = node.parent(); up != null; up = up.parent()) {
                            if (up.userData() instanceof UiNode parentNode) collapsed.remove(parentNode);
                            up.expanded(true);
                        }
                        scrollPending = true;
                    }
                    tree.silentSelect(node);
                }
            }
            tree.alsoSelected(session == null ? List.of() : session.selection().stream().map(nodes::get)
                    .filter(java.util.Objects::nonNull).toList());
            revealed = selected;
        } finally {
            syncing = false;
        }
    }

    private void rowCreated(TreeView.TreeRowButton row) {
        TreeViewNode treeNode = row.node();
        if (!(treeNode.userData() instanceof UiNode uiNode)) return;
        EditorSession session = session().orElse(null);
        if (session == null) return;

        // Щелчок по другой строке дерево сообщает само, а по уже главной — нет: с Ctrl и Shift он тоже что-то меняет.
        row.on(dev.sixik.unigui.api.event.PointerPressedEvent.TYPE, event -> handled = null);
        row.onClick(event -> {
            if (handled != uiNode) click(session, uiNode);
            handled = null;
        });
        row.on(PointerEnteredEvent.TYPE, event -> hover().set(uiNode));
        row.on(PointerExitedEvent.TYPE, event -> {
            if (hover().node() == uiNode) hover().set(null);
        });
        DropController.attach(row).accepts(PalettePanel.PAYLOAD_TYPE)
                .onDrop(event -> DropActions.drop(session, event.payload(), uiNode));
        row.on(DragOverEvent.TYPE, event -> dragOver(session, row, uiNode, event));
        row.on(DragDropEvent.TYPE, event -> dropAt(session, row, uiNode, event));
        if (uiNode != session.document().root()) {
            String label = treeNode.text();
            DragController.attach(row).dragged(row).threshold(4.0f)
                    .payload(() -> DragPayload.of(label, DropActions.NODE_TYPE, label, uiNode))
                    .ghost(DragGhost.text());
        }
        ContextMenus.onSecondaryClick(row, context(), () -> {
            if (!session.selection().contains(uiNode)) session.select(uiNode);
            return WidgetMenu.entries(context(), componentView, session);
        });
    }

    private void dragOver(EditorSession session, TreeView.TreeRowButton row, UiNode target, DragOverEvent event) {
        if (event.phase() == EventPhase.CAPTURE || event.isCancelled()
                || !event.payload().matchesType(DropActions.NODE_TYPE)) return;
        UiNode dragged = event.payload().data(UiNode.class);
        if (dragged == null || !filter.text().isBlank()) {
            event.cancel();
            return;
        }
        var bounds = row.layoutBounds();
        UiEdits.DropPosition position = UiEdits.dropPosition(session, target, bounds.y(), bounds.height(), event.rootY());
        if (!UiEdits.canMoveAt(session, dragged, target, position)) {
            event.cancel();
            return;
        }
        float x = bounds.x() + 5.0f;
        float width = Math.max(0.0f, bounds.width() - 10.0f);
        switch (position) {
            case BEFORE -> event.session().showIndicator(x, bounds.y() + 1.0f, width, 2.5f, EditorStyles.TAB_ACCENT);
            case INSIDE -> event.session().showIndicator(x, bounds.y() + 1.0f, width,
                    Math.max(0.0f, bounds.height() - 2.0f), EditorStyles.ACCENT_SOFT);
            case AFTER -> event.session().showIndicator(x, bounds.bottom() - 3.5f, width, 2.5f, EditorStyles.TAB_ACCENT);
        }
        event.accept(row);
    }

    private void dropAt(EditorSession session, TreeView.TreeRowButton row, UiNode target, DragDropEvent event) {
        if (event.phase() == EventPhase.CAPTURE || !event.payload().matchesType(DropActions.NODE_TYPE)) return;
        event.cancel();
        UiNode dragged = event.payload().data(UiNode.class);
        if (dragged == null || !filter.text().isBlank()) return;
        var bounds = row.layoutBounds();
        UiEdits.DropPosition position = UiEdits.dropPosition(session, target, bounds.y(), bounds.height(), event.rootY());
        UiEdits.moveAt(session, dragged, target, position);
    }

    // ------------------------------------------------------------------ строки

    private boolean held(int... keys) {
        return tree.uiContext() != null && tree.uiContext().keyboard().isAnyDown(keys);
    }

    private void click(EditorSession session, UiNode node) {
        click(session, node, held(KeyCodes.LEFT_CONTROL, KeyCodes.RIGHT_CONTROL), held(KeyCodes.LEFT_SHIFT, KeyCodes.RIGHT_SHIFT));
    }

    /**
     * Выбор щелчком: с Ctrl узел добавляется или убирается, с Shift выбираются все видимые строки от прошлого щелчка.
     */
    void click(EditorSession session, UiNode node, boolean toggle, boolean range) {
        List<UiNode> rows = tree.visibleNodes().stream().map(TreeViewNode::userData).filter(UiNode.class::isInstance)
                .map(UiNode.class::cast).toList();
        int from = rows.indexOf(rangeStart);
        int to = rows.indexOf(node);
        if (range && from >= 0 && to >= 0) {
            List<UiNode> chosen = new ArrayList<>(rows.subList(Math.min(from, to), Math.max(from, to) + 1));
            chosen.remove(node);
            chosen.add(node); // главным остаётся узел под указателем
            session.selectAll(chosen);
            return;
        }
        rangeStart = node;
        if (toggle) session.toggleSelection(node);
        else session.select(node);
    }

    /**
     * Прокручивает дерево так, чтобы выбранная строка была видна: строка уже в видимой части остаётся на месте, иначе
     * ставится в середину. Вызывается при отрисовке, когда раскладка строк известна.
     *
     * @return {@code true}, если прокрутка выполнялась
     */
    boolean revealSelected() {
        if (!scrollPending || scroll == null) return false;
        TreeViewNode selected = tree.selectedNode();
        if (selected == null || selected.rowButton() == null) return false;
        var row = selected.rowButton().layoutBounds();
        var content = tree.layoutBounds();
        var view = scroll.layoutBounds();
        if (view.height() <= 0.0f || row.height() <= 0.0f) return false; // раскладки ещё нет
        scrollPending = false;
        float top = row.y() - content.y();
        float visibleTop = scroll.scrollY();
        if (top >= visibleTop && top + row.height() <= visibleTop + view.height()) return true;
        scroll.scrollTo(0.0f, Math.max(0.0f, top - view.height() / 2.0f));
        return true;
    }

    // ------------------------------------------------------------------ прокрутка

    /**
     * Сворачивает или разворачивает узел; нужно тестам и командам.
     */
    void toggle(UiNode node) {
        TreeViewNode treeNode = nodes.get(node);
        if (treeNode == null) return;
        boolean expand = !treeNode.expanded();
        if (expand) collapsed.remove(node);
        else collapsed.add(node);
        treeNode.expanded(expand);
    }

    /**
     * @return число строк, которые сейчас видны (развёрнутые ветки считаются, свёрнутые нет)
     */
    int visibleRows() {
        return tree.visibleNodes().size();
    }

    /**
     * @return дерево; нужно тестам
     */
    TreeView tree() {
        return tree;
    }

    /**
     * @return узел дерева для узла документа; нужно тестам
     */
    TreeViewNode treeNodeOf(UiNode node) {
        return nodes.get(node);
    }


}
