package dev.sixik.unigui.widgets.navigation;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.layout.Alignment;
import dev.sixik.unigui.api.layout.LayoutConstraints;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.ChildSlot;
import dev.sixik.unigui.widgets.ControlMetrics;
import dev.sixik.unigui.widgets.WidgetStyles;
import dev.sixik.unigui.widgets.containers.CompositeControl;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.interaction.ButtonBase;
import dev.sixik.unigui.widgets.interaction.TextInput;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

@AiDoc(summary = "Hierarchical tree container rendering collapsable nodes with custom icons, inline editing, and selection.")
@WikiPage(
        title = "TreeView",
        slug = "tree-view",
        category = "<key:navigation.category>",
        summary = "<key:tree.view.summary>"
)
@WikiSection(
        title = "<key:wiki.section.overview.title>",
        markdown = "<key:tree.view.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:tree.view.example.basic.title>",
        code = "TreeView tree = new TreeView();\nTreeViewNode root = tree.addRoot(\"Project\");\nroot.addChild(\"src\");\nroot.addChild(\"build.gradle\");"
)
@WikiLink(
        label = "TreeList",
        target = "page:tree-list",
        description = "<key:tree.list.summary>"
)
@XamlWidget("TreeView")
public class TreeView extends CompositeControl<TreeView> {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.TREE_VIEW;

    private static final float ROW_HEIGHT = ControlMetrics.ROW_HEIGHT;
    /**
     * Шаг глубины равен слоту шеврона: стрелка ребёнка встаёт под иконку родителя.
     */
    private static final float INDENT_WIDTH = 18.0f;
    private static final float ROW_INSET_X = 4.0f;
    private static final float ROW_INSET_Y = 1.0f;
    private static final float ROW_RADIUS = ControlMetrics.CONTROL_RADIUS;
    private static final float DISCLOSURE_SLOT = 14.0f;
    private static final float ICON_SLOT = 16.0f;
    /**
     * Размер встроенных контурных иконок: меньше слота, чтобы в плотных строках соседние иконки не слипались.
     */
    private static final float OUTLINE_GLYPH_SIZE = 12.0f;
    private static final float OUTLINE_GLYPH_INSET = (ICON_SLOT - OUTLINE_GLYPH_SIZE) * 0.5f;
    private static final float SLOT_GAP = 4.0f;
    private static final float CHEVRON_HALF = 3.5f;
    private static final float CHEVRON_RISE = 2.0f;
    private static final float CHEVRON_STROKE = 1.5f;
    private static final float ICON_STROKE = 1.25f;
    private static final float ROW_TEXT_HOVER_SCROLL_SPEED = 24.0f;
    private final VBox rowsHost = new VBox();
    private final List<TreeViewNode> roots = new ObjectArrayList<>();
    private final List<TreeViewNode> visibleNodes = new ObjectArrayList<>();
    private Consumer<TreeRowButton> onRowCreated;
    private BiConsumer<DrawScope, TreeRowButton> rowRenderer;
    private TreeViewNode selectedNode;
    private java.util.Set<TreeViewNode> alsoSelected = java.util.Set.of();
    private TreeIconMode iconMode = TreeIconMode.FOLDERS;
    private float rowTextHoverScrollSpeed = ROW_TEXT_HOVER_SCROLL_SPEED;
    private int batchDepth;
    private boolean rebuildPending;
    private TreeViewNode editingNode;
    private TextInput editingInput;

    @AiDoc(summary = "Constructs an empty TreeView container.")
    @WikiMethod(summary = "<key:tree.view.method.ctorDefault>")
    public TreeView() {
        super(Orientation.VERTICAL, StylePart.TREE_VIEW);
        spacing(1.0f);
        focusable(true);

        rowsHost.spacing(1.0f);
        rowsHost.layout(style -> style.flexGrow(0).flexShrink(0.0f));
        addPart(rowsHost);
    }

    private static boolean isDescendantOrSelf(TreeViewNode node, TreeViewNode ancestor) {
        TreeViewNode current = node;
        while (current != null) {
            if (current == ancestor) return true;
            current = current.parent();
        }
        return false;
    }

    @AiDoc(summary = "Returns the node currently being edited in-place, or null if not editing.")
    @WikiMethod(summary = "<key:tree.view.method.editingNode>")
    @WikiReturn("<key:tree.view.return.editingNode>")
    public TreeViewNode editingNode() {
        return editingNode;
    }

    @AiDoc(summary = "Returns true if an inline node label edit operation is active.")
    @WikiMethod(summary = "<key:tree.view.method.isEditing>")
    @WikiReturn("<key:tree.view.return.isEditing>")
    public boolean isEditing() {
        return editingNode != null;
    }

    @AiDoc(summary = "Starts inline text editing for the specified node with custom text input configuration and commit callback.")
    @WikiMethod(summary = "<key:tree.view.method.startEditingConfig>")
    public void startEditing(@WikiParameter(name = "node", description = "<key:tree.view.param.node>") TreeViewNode node, @WikiParameter(name = "config", description = "<key:tree.view.param.config>") java.util.function.Consumer<dev.sixik.unigui.widgets.interaction.TextInput> config, @WikiParameter(name = "onCommit", description = "<key:tree.view.param.onCommit>") java.util.function.Consumer<String> onCommit) {
        if (node == null || node.rowButton() == null) return;
        cancelEditing();

        editingNode = node;
        TreeRowButton row = node.rowButton();

        TextInput input = new TextInput(node.text());
        if (config != null) {
            config.accept(input);
        }
        editingInput = input;

        input.on(KeyPressedEvent.TYPE, e -> {
            if (e.keyCode() == KeyCodes.ENTER || e.keyCode() == KeyCodes.KEYPAD_ENTER) {
                String newText = input.text();
                stopEditing();
                if (onCommit != null) {
                    onCommit.accept(newText);
                }
                e.cancel();
            } else if (e.keyCode() == KeyCodes.ESCAPE) {
                cancelEditing();
                e.cancel();
            }
        });

        input.on(FocusLostEvent.TYPE, e -> {
            if (editingInput == input) {
                String newText = input.text();
                stopEditing();
                if (onCommit != null) {
                    onCommit.accept(newText);
                }
            }
        });

        row.editor.set(input);
        row.arrangeEditor(row.layoutBounds());

        if (uiContext() != null) {
            uiContext().focusManager().requestFocus(input);
            input.selectAll();
        }
    }

    @AiDoc(summary = "Starts inline text editing for the specified node with default input configuration.")
    @WikiMethod(summary = "<key:tree.view.method.startEditing>")
    public void startEditing(@WikiParameter(name = "node", description = "<key:tree.view.param.node>") TreeViewNode node, @WikiParameter(name = "onCommit", description = "<key:tree.view.param.onCommit>") java.util.function.Consumer<String> onCommit) {
        startEditing(node, null, onCommit);
    }

    @AiDoc(summary = "Commits and closes the active inline node edit session.")
    @WikiMethod(summary = "<key:tree.view.method.stopEditing>")
    public void stopEditing() {
        if (editingNode != null && editingInput != null) {
            TextInput previous = editingInput;
            editingNode = null;
            editingInput = null;
            if (uiContext() != null && uiContext().focusManager().isFocused(previous)) {
                uiContext().focusManager().clearFocus();
            }
            if (previous.parent() instanceof TreeRowButton row) row.editor.set(null);
            previous.dispose();
            invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        }
    }

    @AiDoc(summary = "Cancels the active inline node edit session without committing changes.")
    @WikiMethod(summary = "<key:tree.view.method.cancelEditing>")
    public void cancelEditing() {
        stopEditing();
    }

    /**
     * Возвращает режим иконок строк без собственной иконки.
     *
     * @return текущий режим
     */
    @AiDoc(summary = "Returns the current tree icon display mode.")
    @WikiMethod(summary = "<key:tree.view.method.iconModeGet>")
    @WikiReturn("<key:tree.view.return.iconMode>")
    public TreeIconMode iconMode() {
        return iconMode;
    }

    /**
     * Задаёт режим иконок для узлов без собственной текстуры или отрисовки.
     *
     * <p>{@link TreeIconMode#FOLDERS} рисует папку у ветки и файл у листа.
     * {@link TreeIconMode#NONE} оставляет только шеврон и текст — иерархия
     * без глифов, как дерево сцены.</p>
     *
     * @param iconMode режим или {@code null} (трактуется как {@link TreeIconMode#NONE})
     * @return это дерево
     */
    @AiDoc(summary = "Sets the tree icon display mode.")
    @WikiMethod(summary = "<key:tree.view.method.iconModeSet>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView iconMode(@WikiParameter(name = "iconMode", description = "<key:tree.view.param.iconMode>") TreeIconMode iconMode) {
        TreeIconMode normalized = iconMode == null ? TreeIconMode.NONE : iconMode;
        if (this.iconMode == normalized) return this;
        this.iconMode = normalized;
        for (int i = 0, size = visibleNodes.size(); i < size; i++) {
            TreeRowButton row = visibleNodes.get(i).rowButton();
            if (row != null) {
                row.invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
            }
        }
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    public int partCount(StylePart part) {
        return StylePart.TREE_VIEW.contains(part) ? visibleNodes.size() : 0;
    }

    @Override
    public TreeRowButton partWidget(StylePart part, int index) {
        return index >= 0 && index < partCount(part) ? visibleNodes.get(index).rowButton() : null;
    }

    @Override
    protected Style defaultStyle() {
        return WidgetStyles.Navigation.TREE_VIEW;
    }

    @Override
    public TreeView style(String declarations) {
        super.style(declarations);
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    public TreeView style(Consumer<MutableStyle> update) {
        super.style(update);
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    public TreeView styleClear() {
        super.styleClear();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    private float styledRowHeight() {
        return Math.max(14.0f, styleValue(StyleKeys.TREE_ROW_HEIGHT, ROW_HEIGHT));
    }

    private float styledIndentWidth() {
        return Math.max(0.0f, styleValue(StyleKeys.TREE_INDENT_WIDTH, INDENT_WIDTH));
    }

    /**
     * Цвет текста строки узла. Наследник может переопределить, чтобы красить, например, заголовки групп иначе.
     *
     * @param node узел строки
     * @return цвет текста по состоянию узла
     */
    protected ColorView styledTextColor(TreeViewNode node) {
        WidgetState state = node.rowButton() != null ? node.rowButton().activeState() : styleState();
        if (!node.selectable() || state.contains(WidgetState.DISABLED)) {
            return styleValue(StyleKeys.TREE_DISABLED_TEXT_COLOR, state.and(WidgetState.DISABLED), null);
        }
        return state.contains(WidgetState.SELECTED)
                ? styleValue(StyleKeys.TREE_SELECTED_TEXT_COLOR, state.and(WidgetState.SELECTED), null)
                : styleValue(StyleKeys.TREE_TEXT_COLOR, state, null);
    }

    private ColorView styledRowColor(boolean selected, WidgetState state) {
        return selected
                ? styleValue(StyleKeys.TREE_SELECTED_COLOR, state, null)
                : styleValue(StyleKeys.TREE_HOVER_COLOR, state, null);
    }

    @AiDoc(summary = "Registers a listener invoked whenever a row button is instantiated or re-bound.")
    @WikiMethod(summary = "<key:tree.view.method.onRowCreatedSet>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView onRowCreated(@WikiParameter(name = "listener", description = "<key:tree.view.param.listener>") java.util.function.Consumer<TreeRowButton> listener) {
        this.onRowCreated = listener;
        return this;
    }

    @AiDoc(summary = "Returns the row creation callback listener.")
    @WikiMethod(summary = "<key:tree.view.method.onRowCreatedGet>")
    @WikiReturn("<key:tree.view.return.listener>")
    public java.util.function.Consumer<TreeRowButton> onRowCreated() {
        return onRowCreated;
    }

    @AiDoc(summary = "Returns an unmodifiable list of top-level root nodes.")
    @WikiMethod(summary = "<key:tree.view.method.roots>")
    @WikiReturn("<key:tree.view.return.roots>")
    public List<TreeViewNode> roots() {
        return Collections.unmodifiableList(roots);
    }

    @AiDoc(summary = "Returns the root node at the specified index.")
    @WikiMethod(summary = "<key:tree.view.method.rootIndex>")
    @WikiReturn("<key:tree.view.return.rootNode>")
    public TreeViewNode root(@WikiParameter(name = "index", description = "<key:tree.view.param.index>") int index) {
        return roots.get(index);
    }

    @AiDoc(summary = "Returns the total number of root nodes.")
    @WikiMethod(summary = "<key:tree.view.method.rootCount>")
    @WikiReturn("<key:tree.view.return.rootCount>")
    public int rootCount() {
        return roots.size();
    }

    @AiDoc(summary = "Returns an unmodifiable list of currently visible (flattened) tree nodes.")
    @WikiMethod(summary = "<key:tree.view.method.visibleNodes>")
    @WikiReturn("<key:tree.view.return.visibleNodes>")
    public List<TreeViewNode> visibleNodes() {
        return Collections.unmodifiableList(visibleNodes);
    }

    @AiDoc(summary = "Creates and appends a new root node with plain text label.")
    @WikiMethod(summary = "<key:tree.view.method.addRootText>")
    @WikiReturn("<key:tree.view.return.node>")
    public TreeViewNode addRoot(@WikiParameter(name = "text", description = "<key:tree.view.param.text>") String text) {
        TreeViewNode node = new TreeViewNode(text);
        addRoot(node);
        return node;
    }

    @AiDoc(summary = "Creates and appends a new root node with RichText label.")
    @WikiMethod(summary = "<key:tree.view.method.addRootRich>")
    @WikiReturn("<key:tree.view.return.node>")
    public TreeViewNode addRoot(@WikiParameter(name = "text", description = "<key:tree.view.param.richText>") dev.sixik.unigui.api.text.RichText text) {
        TreeViewNode node = new TreeViewNode(text);
        addRoot(node);
        return node;
    }

    @AiDoc(summary = "Inserts a root node at the specified index.")
    @WikiMethod(summary = "<key:tree.view.method.insertRoot>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView insertRoot(@WikiParameter(name = "index", description = "<key:tree.view.param.index>") int index, @WikiParameter(name = "node", description = "<key:tree.view.param.node>") TreeViewNode node) {
        if (node == null) return this;
        if (node.parentInternal() != null) {
            node.parentInternal().removeChild(node);
        } else if (node.ownerInternal() != null && node.ownerInternal() != this) {
            node.ownerInternal().removeRoot(node);
        } else roots.remove(node);
        int clamped = Math.max(0, Math.min(roots.size(), index));
        roots.add(clamped, node);
        node.attach(this, null);
        requestRowsRebuild();
        return this;
    }

    @AiDoc(summary = "Appends an existing node as a root.")
    @WikiMethod(summary = "<key:tree.view.method.addRootNode>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView addRoot(@WikiParameter(name = "node", description = "<key:tree.view.param.node>") TreeViewNode node) {
        if (node == null || roots.contains(node)) return this;
        if (node.parentInternal() != null) {
            node.parentInternal().removeChild(node);
        } else if (node.ownerInternal() != null && node.ownerInternal() != this) {
            node.ownerInternal().removeRoot(node);
        }
        roots.add(node);
        node.attach(this, null);
        requestRowsRebuild();
        return this;
    }

    @AiDoc(summary = "Removes the specified root node from the tree.")
    @WikiMethod(summary = "<key:tree.view.method.removeRoot>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView removeRoot(@WikiParameter(name = "node", description = "<key:tree.view.param.node>") TreeViewNode node) {
        if (node == null || !roots.remove(node)) return this;
        onNodeRemoved(node);
        node.attach(null, null);
        requestRowsRebuild();
        return this;
    }

    @AiDoc(summary = "Removes all root nodes from the tree.")
    @WikiMethod(summary = "<key:tree.view.method.clearRoots>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView clearRoots() {
        if (roots.isEmpty()) return this;
        for (TreeViewNode root : List.copyOf(roots)) {
            onNodeRemoved(root);
            root.attach(null, null);
        }
        roots.clear();
        requestRowsRebuild();
        return this;
    }

    @AiDoc(summary = "Begins a batch update session, suppressing layout recalculations until endBatch is called.")
    @WikiMethod(summary = "<key:tree.view.method.beginBatch>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView beginBatch() {
        batchDepth++;
        return this;
    }

    @AiDoc(summary = "Ends a batch update session, triggering row rebuilding if mutations occurred.")
    @WikiMethod(summary = "<key:tree.view.method.endBatch>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView endBatch() {
        if (batchDepth <= 0) return this;
        batchDepth--;
        if (batchDepth == 0 && rebuildPending) {
            rebuildPending = false;
            rebuildRows();
        }
        return this;
    }

    @AiDoc(summary = "Returns true if batch mode is currently active.")
    @WikiMethod(summary = "<key:tree.view.method.isBatching>")
    @WikiReturn("<key:tree.view.return.isBatching>")
    public boolean isBatching() {
        return batchDepth > 0;
    }

    @AiDoc(summary = "Returns the currently selected tree node, or null if none.")
    @WikiMethod(summary = "<key:tree.view.method.selectedNode>")
    @WikiReturn("<key:tree.view.return.selectedNode>")
    public TreeViewNode selectedNode() {
        return selectedNode;
    }

    @AiDoc(summary = "Returns the visible index of the currently selected node.")
    @WikiMethod(summary = "<key:tree.view.method.selectedIndexGet>")
    @WikiReturn("<key:tree.view.return.selectedIndex>")
    public int selectedIndex() {
        return visibleNodes.indexOf(selectedNode);
    }

    @AiDoc(summary = "Returns the hierarchical index path of the currently selected node.")
    @WikiMethod(summary = "<key:tree.view.method.selectedPath>")
    @WikiReturn("<key:tree.view.return.selectedPath>")
    public List<Integer> selectedPath() {
        return pathOf(selectedNode);
    }

    @AiDoc(summary = "Selects the specified node and fires a selection change event.")
    @WikiMethod(summary = "<key:tree.view.method.select>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView select(@WikiParameter(name = "node", description = "<key:tree.view.param.node>") TreeViewNode node) {
        setSelectedNode(node, true);
        return this;
    }

    @AiDoc(summary = "Selects the specified node without emitting a selection change event.")
    @WikiMethod(summary = "<key:tree.view.method.silentSelect>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView silentSelect(@WikiParameter(name = "node", description = "<key:tree.view.param.node>") TreeViewNode node) {
        setSelectedNode(node, false);
        return this;
    }

    /**
     * Подсвечивает строки вместе с {@link #selectedNode()}: так приложение показывает выбор нескольких узлов. Сам список
     * выбранного ведёт приложение, клавиатура и события по-прежнему работают с одним узлом.
     *
     * @param nodes узлы; пустой набор убирает подсветку
     * @return это дерево
     */
    @AiDoc(summary = "Highlights extra rows as selected; the application owns the multi-selection.")
    public TreeView alsoSelected(java.util.Collection<TreeViewNode> nodes) {
        alsoSelected = nodes == null || nodes.isEmpty() ? java.util.Set.of() : java.util.Set.copyOf(nodes);
        syncRowStates();
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * @return {@code true}, если строка узла показана выбранной
     */
    private boolean shownSelected(TreeViewNode node) {
        return node == selectedNode || alsoSelected.contains(node);
    }

    @AiDoc(summary = "Clears any current node selection.")
    @WikiMethod(summary = "<key:tree.view.method.clearSelection>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView clearSelection() {
        setSelectedNode(null, true);
        return this;
    }

    @AiDoc(summary = "Returns the vertical container hosting row button widgets.")
    @WikiMethod(summary = "<key:tree.view.method.rowsHost>")
    @WikiReturn("<key:tree.view.return.rowsHost>")
    public dev.sixik.unigui.widgets.containers.VBox rowsHost() {
        return rowsHost;
    }

    @AiDoc(summary = "Returns the text hover scrolling speed in pixels per second for overflowing node labels.")
    @WikiMethod(summary = "<key:tree.view.method.rowTextHoverScrollSpeedGet>")
    @WikiReturn("<key:tree.view.return.hoverScrollSpeed>")
    public float rowTextHoverScrollSpeed() {
        return rowTextHoverScrollSpeed;
    }

    @XamlProperty(value = "rowTextHoverScrollSpeed", category = "Behavior", defaultValue = "24", description = "Text marquee speed for overflowing hovered tree rows.")
    @AiDoc(summary = "Sets the text hover scrolling speed in pixels per second.")
    @WikiMethod(summary = "<key:tree.view.method.rowTextHoverScrollSpeedSet>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView rowTextHoverScrollSpeed(@WikiParameter(name = "pixelsPerSecond", description = "<key:tree.view.param.speed>") float pixelsPerSecond) {
        float normalized = Float.isFinite(pixelsPerSecond) ? Math.max(0.0f, pixelsPerSecond) : ROW_TEXT_HOVER_SCROLL_SPEED;
        if (rowTextHoverScrollSpeed == normalized) return this;
        rowTextHoverScrollSpeed = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Returns the text hover scrolling speed.")
    @WikiMethod(summary = "<key:tree.view.method.hoverScrollSpeedGet>")
    @WikiReturn("<key:tree.view.return.hoverScrollSpeed>")
    public float hoverScrollSpeed() {
        return rowTextHoverScrollSpeed();
    }

    @XamlProperty(value = "hoverScrollSpeed", category = "Behavior", defaultValue = "24", description = "Alias for rowTextHoverScrollSpeed.")
    @AiDoc(summary = "Sets the text hover scrolling speed.")
    @WikiMethod(summary = "<key:tree.view.method.hoverScrollSpeedSet>")
    @WikiReturn("<key:tree.view.return.self>")
    public TreeView hoverScrollSpeed(@WikiParameter(name = "pixelsPerSecond", description = "<key:tree.view.param.speed>") float pixelsPerSecond) {
        return rowTextHoverScrollSpeed(pixelsPerSecond);
    }

    @AiDoc(summary = "Registers a listener called when node selection changes.")
    @WikiMethod(summary = "<key:tree.view.method.onSelectionChanged>")
    @WikiReturn("<key:tree.view.return.subscription>")
    public EventSubscription onSelectionChanged(@WikiParameter(name = "listener", description = "<key:tree.view.param.listener>") EventListener<? super dev.sixik.unigui.api.event.SelectionChangedEvent> listener) {
        return on(SelectionChangedEvent.TYPE, listener);
    }

    @Override
    public void handle(Event event) {
        super.handle(event);
        if (event.isCancelled()) return;
        if (event instanceof KeyPressedEvent key && key.phase() == EventPhase.TARGET && uiContext() != null && uiContext().focusManager().isFocused(this) && handleKey(key.keyCode())) {
            event.cancel();
        }
    }

    @Override
    public void measure(LayoutContext context) {
        flushPendingRowsRebuild();
        super.measure(context);
    }

    @Override
    public void arrange(RectView bounds) {
        flushPendingRowsRebuild();
        super.arrange(bounds);
    }

    void requestRowsRebuild() {
        if (isBatching()) {
            rebuildPending = true;
            return;
        }
        rebuildRows();
    }

    void requestRowsRebuildDeferred() {
        rebuildPending = true;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    void rebuildRows() {
        cancelEditing();
        rebuildPending = false;
        for (TreeViewNode node : visibleNodes) {
            node.rowButtonInternal(null);
        }
        visibleNodes.clear();
        rowsHost.clearChildren();
        for (TreeViewNode root : roots) {
            appendVisible(root, 0);
        }
        syncRowStates();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    void onNodeRemoved(TreeViewNode node) {
        if (isDescendantOrSelf(editingNode, node)) cancelEditing();
        if (isDescendantOrSelf(selectedNode, node)) {
            setSelectedNode(null, true);
        }
    }

    void onNodeVisualChanged(TreeViewNode node) {
        TreeRowButton row = node == null ? null : node.rowButton();
        if (row != null) {
            row.syncVisualState();
            row.invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        }
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    void onNodeExpansionChanged(TreeViewNode node) {
        if (!node.expanded() && selectedNode != node && isDescendantOrSelf(selectedNode, node)
                && !keepSelectionWhenCollapsed()) {
            setSelectedNode(node.selectable() ? node : null, true);
        }
        if (isBatching()) {
            requestRowsRebuild();
            return;
        }
        patchExpansionRows(node);
    }

    /**
     * Что делать с выбранным узлом, когда его предка свернули.
     *
     * <p>По умолчанию выбор переходит на свёрнутого предка (или сбрасывается, если предок не выбираем), чтобы
     * подсветка не оставалась на скрытой строке. Навигации нужно обратное: страница остаётся открытой, значит
     * выбранный пункт остаётся выбранным, даже когда его группа свёрнута.</p>
     *
     * @return {@code true}, если выбор нужно сохранить
     */
    protected boolean keepSelectionWhenCollapsed() {
        return false;
    }

    private void flushPendingRowsRebuild() {
        if (rebuildPending && !isBatching()) {
            rebuildRows();
        }
    }

    private boolean handleKey(int keyCode) {
        if (visibleNodes.isEmpty()) return false;
        if (selectedNode == null) {
            if (keyCode == KeyCodes.DOWN || keyCode == KeyCodes.HOME || keyCode == KeyCodes.RIGHT || keyCode == KeyCodes.SPACE || keyCode == KeyCodes.ENTER || keyCode == KeyCodes.KEYPAD_ENTER) {
                selectFirstVisible();
                return true;
            }
            return false;
        }

        return switch (keyCode) {
            case KeyCodes.UP -> {
                selectRelative(-1);
                yield true;
            }
            case KeyCodes.DOWN -> {
                selectRelative(1);
                yield true;
            }
            case KeyCodes.HOME -> {
                selectFirstVisible();
                yield true;
            }
            case KeyCodes.END -> {
                selectLastVisible();
                yield true;
            }
            case KeyCodes.LEFT -> {
                navigateLeft();
                yield true;
            }
            case KeyCodes.RIGHT -> {
                navigateRight();
                yield true;
            }
            case KeyCodes.SPACE, KeyCodes.ENTER, KeyCodes.KEYPAD_ENTER -> {
                toggleSelected();
                yield true;
            }
            default -> false;
        };
    }

    private void appendVisible(TreeViewNode node, int depth) {
        visibleNodes.add(node);
        TreeRowButton row = new TreeRowButton(this, node, depth);
        node.rowButtonInternal(row);
        rowsHost.addChild(row);
        if (onRowCreated != null) {
            onRowCreated.accept(row);
        }
        if (node.expanded()) {
            for (TreeViewNode child : node.children()) {
                appendVisible(child, depth + 1);
            }
        }
    }

    private void patchExpansionRows(TreeViewNode node) {
        int nodeIndex = visibleNodes.indexOf(node);
        if (nodeIndex < 0) {
            requestRowsRebuild();
            return;
        }

        TreeRowButton parentRow = node.rowButton();
        if (parentRow != null) {
            parentRow.syncVisualState();
            parentRow.invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        }

        if (node.expanded()) {
            List<VisibleEntry> entries = new ObjectArrayList<>();
            for (TreeViewNode child : node.children()) {
                collectVisible(child, node.depth() + 1, entries);
            }
            int insertAt = nodeIndex + 1;
            for (int i = 0; i < entries.size(); i++) {
                VisibleEntry entry = entries.get(i);
                TreeRowButton row = new TreeRowButton(this, entry.node(), entry.depth());
                entry.node().rowButtonInternal(row);
                visibleNodes.add(insertAt + i, entry.node());
                rowsHost.insertChild(insertAt + i, row);
                if (onRowCreated != null) {
                    onRowCreated.accept(row);
                }
            }
        } else {
            int removeFrom = nodeIndex + 1;
            int removeTo = removeFrom;
            while (removeTo < visibleNodes.size() && isDescendantOrSelf(visibleNodes.get(removeTo), node)) {
                removeTo++;
            }
            for (int i = removeFrom; i < removeTo; i++) {
                TreeViewNode removed = visibleNodes.get(i);
                if (removed == editingNode) cancelEditing();
                if (removed.rowButton() != null) {
                    rowsHost.removeChild(removed.rowButton());
                }
                removed.rowButtonInternal(null);
            }
            if (removeTo > removeFrom) {
                visibleNodes.subList(removeFrom, removeTo).clear();
            }
        }

        syncRowStates();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    private void collectVisible(TreeViewNode node, int depth, List<VisibleEntry> entries) {
        entries.add(new VisibleEntry(node, depth));
        if (node.expanded()) {
            for (TreeViewNode child : node.children()) {
                collectVisible(child, depth + 1, entries);
            }
        }
    }

    private void setSelectedNode(TreeViewNode node, boolean emitChange) {
        TreeViewNode normalized = node != null && node.ownerInternal() == this && node.selectable() ? node : null;
        if (selectedNode == normalized) {
            syncRowStates();
            return;
        }
        List<Integer> oldPath = pathOf(selectedNode);
        selectedNode = normalized;
        syncRowStates();
        invalidate(InvalidationFlags.VISUAL);
        if (emitChange) {
            emit(new SelectionChangedEvent(this, oldPath, pathOf(selectedNode)));
        }
    }

    private void syncRowStates() {
        for (TreeViewNode node : visibleNodes) {
            TreeRowButton row = node.rowButton();
            if (row != null) {
                row.syncVisualState();
            }
        }
    }

    private void selectFirstVisible() {
        for (TreeViewNode node : visibleNodes) {
            if (node.selectable()) {
                select(node);
                return;
            }
        }
    }

    private void selectLastVisible() {
        for (int i = visibleNodes.size() - 1; i >= 0; i--) {
            TreeViewNode node = visibleNodes.get(i);
            if (node.selectable()) {
                select(node);
                return;
            }
        }
    }

    private void selectRelative(int delta) {
        int start = selectedNode == null ? -1 : visibleNodes.indexOf(selectedNode);
        int index = Math.max(0, Math.min(visibleNodes.size() - 1, start + delta));
        while (index >= 0 && index < visibleNodes.size()) {
            TreeViewNode candidate = visibleNodes.get(index);
            if (candidate.selectable()) {
                select(candidate);
                return;
            }
            index += delta < 0 ? -1 : 1;
        }
    }

    private void navigateLeft() {
        if (selectedNode == null) return;
        if (selectedNode.hasChildren() && selectedNode.expanded()) {
            selectedNode.expanded(false);
        } else if (selectedNode.parent() != null) {
            if (selectedNode.parent().selectable()) select(selectedNode.parent());
        }
    }

    private void navigateRight() {
        if (selectedNode == null) return;
        if (selectedNode.hasChildren() && !selectedNode.expanded()) {
            selectedNode.expanded(true);
        } else if (selectedNode.expanded() && selectedNode.childCount() > 0) {
            TreeViewNode firstChild = selectedNode.child(0);
            if (firstChild.selectable()) {
                select(firstChild);
            }
        }
    }

    private void toggleSelected() {
        if (selectedNode != null && selectedNode.hasChildren()) {
            selectedNode.toggleExpanded();
        }
    }

    private List<Integer> pathOf(TreeViewNode node) {
        if (node == null || node.ownerInternal() != this) return List.of();
        LinkedList<Integer> path = new LinkedList<>();
        TreeViewNode current = node;
        while (current != null) {
            TreeViewNode parent = current.parent();
            if (parent == null) {
                path.addFirst(roots.indexOf(current));
            } else {
                path.addFirst(parent.children().indexOf(current));
            }
            current = parent;
        }
        return List.copyOf(path);
    }

    /** Overrides row content only. Pass null to restore the built-in renderer. */
    public TreeView rowRenderer(BiConsumer<DrawScope, TreeRowButton> renderer) {
        if (rowRenderer == renderer) return this;
        rowRenderer = renderer;
        for (TreeViewNode node : visibleNodes) {
            if (node.rowButton() != null) node.rowButton().invalidate(InvalidationFlags.VISUAL);
        }
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    protected void renderRow(DrawScope draw, TreeRowButton row) {
        if (rowRenderer != null) rowRenderer.accept(draw, row);
        else row.renderRowVisual(draw);
    }

    /**
     * Controls whether clicking a branch row toggles its expansion.
     *
     * @return whether to toggle the branch in addition to selecting it
     */
    protected boolean toggleExpansionOnRowClick() {
        return true;
    }

    /**
     * Режим иконок для узлов без собственной текстуры или отрисовки.
     */
    @AiDoc(summary = "Defines how icons are rendered in tree view rows.")
    public enum TreeIconMode {
        /**
         * Папка у ветки, файл у листа.
         */
        FOLDERS,
        /**
         * Только шеврон и текст, без слота иконки.
         */
        NONE
    }

    private record VisibleEntry(TreeViewNode node, int depth) {
    }

    @AiDoc(summary = "Row button component rendering an individual tree node line.")
    public static final class TreeRowButton extends ButtonBase<TreeRowButton> implements StylePart.Preview {
        private final ChildSlot editor = new ChildSlot(this);
        private final TreeView tree;
        private final TreeViewNode node;
        private final int depth;
        private float hoverScrollOffset;

        private TreeRowButton(TreeView tree, TreeViewNode node, int depth) {
            super();
            this.tree = tree;
            this.node = node;
            this.depth = depth;
            textPaddingY(0);
            focusable(false);
            applyComponentStyleDefaults(WidgetStyles.Surface.UNSURFACED);
            layout(style -> style.size(LayoutConstraints.AUTO, LayoutConstraints.AUTO).flexGrow(0).flexShrink(0.0f));
            onClick(event -> {
                // Клик по неселектабельному узлу (заголовок группы) не должен сбрасывать текущий выбор.
                if (node.selectable()) tree.select(node);
                if (node.hasChildren() && tree.toggleExpansionOnRowClick()) {
                    node.toggleExpanded();
                }
            });
            syncVisualState();
        }

        @Override
        public void previewStyleState(WidgetState state) {
            previewState(state, StylePart.ROW_STATES);
        }

        @Override
        public long currentRenderStyleVersion() {
            long version = super.currentRenderStyleVersion();
            return tree == null ? version : version * 31 + tree.currentRenderStyleVersion();
        }

        @Override
        protected WidgetState styleState() {
            WidgetState state = super.styleState();
            if (tree == null || previewingState()) return state;
            if (!tree.enabled()) state = state.and(WidgetState.DISABLED);
            if (tree.shownSelected(node)) state = state.and(WidgetState.SELECTED);
            if (tree.selectedNode == node && tree.activeState().contains(WidgetState.FOCUSED)) {
                state = state.and(WidgetState.FOCUSED);
            }
            return state;
        }

        private void syncVisualState() {
            invalidateStyleState();
            textColor(tree.styledTextColor(node));
            richText(node.richText());
        }

        @AiDoc(summary = "Returns the owning TreeView container.")
        public TreeView tree() {
            return tree;
        }

        @AiDoc(summary = "Returns the associated TreeViewNode.")
        public TreeViewNode node() {
            return node;
        }

        @AiDoc(summary = "Returns the indent depth level of this row.")
        public int depth() {
            return depth;
        }

        @Override
        public void measure(LayoutContext context) {
            RichText label = rowText();
            float textWidth = TextEngine.measureLineWidth(label);
            float minWidth = leadingWidth() + textWidth + textPaddingX();
            float availWidth = context == null ? minWidth : context.availableWidth();
            float targetWidth = (tree.styleValue(StyleKeys.TREE_ROW_STYLE, TreeRowStyle.PILL)
                    == TreeRowStyle.FULL_WIDTH
                    && Float.isFinite(availWidth))
                    ? Math.max(minWidth, availWidth)
                    : minWidth;
            float height = Math.max(tree.styledRowHeight(), TextEngine.measureTextHeight(label) + 2 * textPaddingY());
            setDesiredSize(resolveDesiredSize(context, targetWidth, height));
        }

        @Override
        public List<Widget> children() {
            return editor.children();
        }

        @Override
        public void setUiContextInternal(UIContext context) {
            super.setUiContextInternal(context);
            editor.updateContext(context);
        }

        @Override
        public void arrange(RectView bounds) {
            super.arrange(bounds);
            arrangeEditor(bounds);
        }

        private void arrangeEditor(RectView bounds) {
            Widget input = editor.get();
            if (input == null) return;
            float indent = leadingWidth();
            float width = Math.max(0, bounds.width() - indent - 4);
            float height = Math.max(0, bounds.height() - 2);
            input.measure(new LayoutContext(width, height));
            input.arrange(new MutableRect(bounds.x() + indent, bounds.y() + 1, width, height));
        }

        @Override
        protected void paintChildren(DrawScope draw, boolean custom) {
            editor.render(draw.context());
        }

        @Override
        public void dispose() {
            if (editor.get() != null) tree.cancelEditing();
            super.dispose();
        }

        @Override
        public void tick(FrameContext frame) {
            super.tick(frame);
            editor.tick(frame);
            float overflow = textOverflowAmount();
            if (hovered() && overflow > 0.0f) {
                float delta = frame == null || frame.deltaSeconds() <= 0.0f ? 1.0f / 60.0f : frame.deltaSeconds();
                hoverScrollOffset += tree.rowTextHoverScrollSpeed * delta;
                invalidate(InvalidationFlags.VISUAL);
            } else if (hoverScrollOffset != 0.0f) {
                hoverScrollOffset = 0.0f;
                invalidate(InvalidationFlags.VISUAL);
            }
        }

        @Override
        protected void paintContent(DrawScope draw) {
            tree.renderRow(draw, this);
        }

        public void renderRowVisual(DrawScope draw) {
            float x = layoutBounds().x();
            float y = layoutBounds().y();
            float width = layoutBounds().width();
            float height = layoutBounds().height();
            renderRowPill(draw, x, y, width, height);
            float cursor = x + textPaddingX() + depth * tree.styledIndentWidth();
            cursor = renderDisclosure(draw, cursor, y, height);
            cursor = renderRowIcon(draw, cursor, y, height);
            if (node != tree.editingNode()) {
                renderRowText(draw, preparedLabel(), cursor, y, width, height);
            }
        }

        /**
         * Рисует пилюлю строки с горизонтальным и вертикальным инсетом.
         *
         * <p>Selected перекрывает hover. Обычная строка без hover не рисуется:
         * фон дерева остаётся виден. Радиус — {@code --radius-sm} (4px).</p>
         *
         * @param draw   draw scope строки
         * @param x      X границ строки в пикселях
         * @param y      Y границ строки в пикселях
         * @param width  ширина строки в пикселях
         * @param height высота строки в пикселях
         */
        private void renderRowPill(DrawScope draw, float x, float y, float width, float height) {
            WidgetState state = styleState();
            boolean selected = state.contains(WidgetState.SELECTED);
            if (!selected && !state.contains(WidgetState.HOVERED) && !state.contains(WidgetState.PRESSED)) return;
            if (tree.styleValue(StyleKeys.TREE_ROW_STYLE, TreeRowStyle.PILL) == TreeRowStyle.FULL_WIDTH) {
                draw.rectFilled(x, y, width, height, tree.styledRowColor(selected, state));
                return;
            }
            float insetX = Math.max(0.0f, tree.styleValue(StyleKeys.TREE_ROW_INSET_X, ROW_INSET_X));
            float insetY = Math.max(0.0f, tree.styleValue(StyleKeys.TREE_ROW_INSET_Y, ROW_INSET_Y));
            float pillX = x + insetX;
            float pillY = y + insetY;
            float pillWidth = Math.max(0.0f, width - insetX * 2.0f);
            float pillHeight = Math.max(0.0f, height - insetY * 2.0f);
            if (pillWidth <= 0.0f || pillHeight <= 0.0f) return;
            float radius = Math.max(0.0f, tree.styleValue(StyleKeys.TREE_ROW_RADIUS, state, ROW_RADIUS));
            draw.roundedRectFilled(pillX, pillY, pillWidth, pillHeight, radius, tree.styledRowColor(selected, state));
        }

        /**
         * Рисует disclosure-шеврон двумя stroke-отрезками.
         *
         * <p>Слот резервируется у каждой строки, включая лист. Иначе лист без
         * шеврона сдвигает иконку и текст влево и встаёт вровень с родителем.
         * Глиф рисуется только у узла с детьми: вниз если раскрыт, вправо если свёрнут.</p>
         *
         * <p>Раскрытый (центр слота {@code (cx, cy)}, полуширина {@code h}, подъём {@code r}):
         * <pre>
         *   (cx - h, cy - r) → (cx, cy + r) → (cx + h, cy - r)
         * </pre>
         * Свёрнутый:
         * <pre>
         *   (cx - r, cy - h) → (cx + r, cy) → (cx - r, cy + h)
         * </pre>
         *
         * @param draw   draw scope строки
         * @param cursor X начала слота в пикселях
         * @param y      Y границ строки в пикселях
         * @param height высота строки в пикселях
         * @return X следующего слота
         */
        private float renderDisclosure(DrawScope draw, float cursor, float y, float height) {
            if (node.hasChildren()) {
                renderDisclosureGlyph(draw, cursor, y, height);
            }
            return cursor + DISCLOSURE_SLOT + SLOT_GAP;
        }

        private void renderDisclosureGlyph(DrawScope draw, float cursor, float y, float height) {
            float centerX = cursor + DISCLOSURE_SLOT * 0.5f;
            float centerY = y + height * 0.5f;
            ColorView disclosureColor = tree.styleValue(StyleKeys.TREE_DISCLOSURE_COLOR, styleState(), null);
            if (tree.styleValue(StyleKeys.TREE_DISCLOSURE_STYLE, styleState(), TreeDisclosureStyle.CHEVRON)
                    == TreeDisclosureStyle.TRIANGLE) {
                float half = 3.5f;
                draw.pathClear();
                if (node.expanded()) {
                    draw.pathLineTo(centerX - half, centerY - 2.0f);
                    draw.pathLineTo(centerX + half, centerY - 2.0f);
                    draw.pathLineTo(centerX, centerY + 2.5f);
                } else {
                    draw.pathLineTo(centerX - 2.0f, centerY - half);
                    draw.pathLineTo(centerX + 2.5f, centerY);
                    draw.pathLineTo(centerX - 2.0f, centerY + half);
                }
                draw.pathFillConvex(disclosureColor);
                return;
            }
            Paint paint = Paint.stroke(disclosureColor, CHEVRON_STROKE);
            if (node.expanded()) {
                draw.line(centerX - CHEVRON_HALF, centerY - CHEVRON_RISE, centerX, centerY + CHEVRON_RISE, paint);
                draw.line(centerX, centerY + CHEVRON_RISE, centerX + CHEVRON_HALF, centerY - CHEVRON_RISE, paint);
            } else {
                draw.line(centerX - CHEVRON_RISE, centerY - CHEVRON_HALF, centerX + CHEVRON_RISE, centerY, paint);
                draw.line(centerX + CHEVRON_RISE, centerY, centerX - CHEVRON_RISE, centerY + CHEVRON_HALF, paint);
            }
        }

        /**
         * Рисует иконку строки, если у узла она есть.
         *
         * <p>Приоритет: собственная отрисовка узла, затем текстура, затем глиф
         * режима {@link TreeIconMode#FOLDERS}. {@link TreeViewNode#noIcon()} и
         * {@link TreeIconMode#NONE} слот не занимают — текст начинается сразу
         * после шеврона.</p>
         *
         * @param draw   draw scope строки
         * @param cursor X начала слота в пикселях
         * @param y      Y границ строки в пикселях
         * @param height высота строки в пикселях
         * @return X начала текста
         */
        private float renderRowIcon(DrawScope draw, float cursor, float y, float height) {
            if (!hasRowIcon()) return cursor;
            float iconY = y + (height - ICON_SLOT) * 0.5f;
            TreeViewNode.IconDraw iconDraw = node.iconDraw();
            if (iconDraw != null) {
                iconDraw.draw(draw, node, cursor, iconY, ICON_SLOT, ICON_SLOT);
            } else {
                TextureHandle icon = node.icon();
                if (icon != null) {
                    draw.texture(icon, cursor, iconY, ICON_SLOT, ICON_SLOT, Paint.fill(tree.styleValue(StyleKeys.TREE_ICON_COLOR, styleState(), null)));
                } else if (node.folder()) {
                    renderFolderGlyph(draw, cursor, iconY);
                } else {
                    renderFileGlyph(draw, cursor, iconY);
                }
            }
            return cursor + ICON_SLOT + SLOT_GAP;
        }

        private boolean hasRowIcon() {
            if (node.iconSuppressed()) return false;
            if (node.iconDraw() != null || node.icon() != null) return true;
            return tree.iconMode == TreeIconMode.FOLDERS;
        }

        /**
         * Рисует папку двумя stroke-контурами: клапан и корпус.
         *
         * @param draw draw scope строки
         * @param x    X слота в пикселях
         * @param y    Y слота в пикселях
         */
        private void renderFolderGlyph(DrawScope draw, float x, float y) {
            if (tree.styleValue(StyleKeys.TREE_FOLDER_FILL_ENABLED, false)) {
                float tabWidth = ICON_SLOT * 0.45f;
                float tabHeight = ICON_SLOT * 0.28f;
                ColorView tint = tree.styledTextColor(node);
                if (!node.emptyFolder()) {
                    draw.roundedRectFilled(x + 1.0f, y + 1.0f, tabWidth, tabHeight, 1.0f, tint);
                    draw.roundedRectFilled(x + 1.0f, y + tabHeight, ICON_SLOT - 2.0f, ICON_SLOT - tabHeight - 1.0f, 1.5f, tint);
                } else {
                    float x0 = x + 1.0f;
                    float y0 = y + 1.0f;
                    float w = ICON_SLOT - 2.0f;
                    float h = ICON_SLOT - 2.0f;
                    float tabW = tabWidth;
                    float tabH = tabHeight;

                    draw.pathClear();
                    draw.pathLineTo(x0 + 1.0f, y0);
                    draw.pathLineTo(x0 + tabW, y0);
                    draw.pathLineTo(x0 + tabW + 1.5f, y0 + tabH);
                    draw.pathLineTo(x0 + w - 1.0f, y0 + tabH);
                    draw.pathLineTo(x0 + w, y0 + tabH + 1.0f);
                    draw.pathLineTo(x0 + w, y0 + h - 1.0f);
                    draw.pathLineTo(x0 + w - 1.0f, y0 + h);
                    draw.pathLineTo(x0 + 1.0f, y0 + h);
                    draw.pathLineTo(x0, y0 + h - 1.0f);
                    draw.pathLineTo(x0, y0 + 1.0f);
                    draw.pathStroke(tint, true, 1.1f);
                }
                return;
            }
            Paint paint = Paint.stroke(tree.styleValue(StyleKeys.TREE_ICON_COLOR, styleState(), null), ICON_STROKE);
            x += OUTLINE_GLYPH_INSET;
            y += OUTLINE_GLYPH_INSET;
            float tabWidth = OUTLINE_GLYPH_SIZE * 0.45f;
            float tabHeight = OUTLINE_GLYPH_SIZE * 0.22f;
            draw.line(x + 1.0f, y + tabHeight, x + 1.0f, y + 1.0f, paint);
            draw.line(x + 1.0f, y + 1.0f, x + tabWidth, y + 1.0f, paint);
            draw.line(x + tabWidth, y + 1.0f, x + tabWidth + 1.5f, y + tabHeight, paint);
            float bodyTop = y + tabHeight + 1.0f;
            float bodyBottom = y + OUTLINE_GLYPH_SIZE - 1.0f;
            float bodyRight = x + OUTLINE_GLYPH_SIZE - 1.0f;
            draw.line(x + 1.0f, bodyTop, bodyRight, bodyTop, paint);
            draw.line(bodyRight, bodyTop, bodyRight, bodyBottom, paint);
            draw.line(bodyRight, bodyBottom, x + 1.0f, bodyBottom, paint);
            draw.line(x + 1.0f, bodyBottom, x + 1.0f, bodyTop, paint);
        }

        /**
         * Рисует файл stroke-контуром с загнутым углом.
         *
         * @param draw draw scope строки
         * @param x    X слота в пикселях
         * @param y    Y слота в пикселях
         */
        private void renderFileGlyph(DrawScope draw, float x, float y) {
            Paint paint = Paint.stroke(tree.styleValue(StyleKeys.TREE_ICON_COLOR, styleState(), null), ICON_STROKE);
            x += OUTLINE_GLYPH_INSET;
            y += OUTLINE_GLYPH_INSET;
            float left = x + 1.5f;
            float right = x + OUTLINE_GLYPH_SIZE - 1.5f;
            float top = y + 1.0f;
            float bottom = y + OUTLINE_GLYPH_SIZE - 1.0f;
            float fold = 3.0f;
            draw.line(left, top, right - fold, top, paint);
            draw.line(right - fold, top, right, top + fold, paint);
            draw.line(right, top + fold, right, bottom, paint);
            draw.line(right, bottom, left, bottom, paint);
            draw.line(left, bottom, left, top, paint);
            draw.line(right - fold, top, right - fold, top + fold, paint);
            draw.line(right - fold, top + fold, right, top + fold, paint);
        }

        /**
         * Рисует текст строки с клипом и hover-прокруткой длинных подписей.
         *
         * @param draw      draw scope строки
         * @param text      текст узла без disclosure-маркера
         * @param textStart X начала текста в пикселях
         * @param y         Y границ строки в пикселях
         * @param width     ширина строки в пикселях
         * @param height    высота строки в пикселях
         */
        private void renderRowText(DrawScope draw, RichText text, float textStart, float y, float width, float height) {
            if (text == null || text.isEmpty()) return;
            float x = layoutBounds().x();
            float clipRight = x + width - textPaddingX();
            float availableWidth = Math.max(0.0f, clipRight - textStart);
            float textWidth = TextEngine.measureLineWidth(draw.context(), text);
            float textHeight = Math.min(height, TextEngine.measureTextHeight(draw.context(), text));
            float textX = textStart - hoverTextScrollOffset(textWidth, availableWidth);
            float textY = TextEngine.alignedStart(y, height, textHeight, Alignment.CENTER);
            draw.pushTextClip(textStart, y, availableWidth, height);
            try {
                TextEngine.drawInline(draw, text, textX, textY, Math.max(0.0f, textWidth), textHeight,
                        Paint.fill(tree.styledTextColor(node)));
            } finally {
                draw.popClip();
            }
        }

        private RichText rowText() {
            return renderedRichText();
        }

        /**
         * Возвращает ширину отступа, disclosure и иконки до текста.
         *
         * <p>Формула:
         * <pre>
         *   leading = padX + depth * indent + disclosure + icon
         * </pre>
         * Слот шеврона резервируется всегда. Слот иконки — только если строка
         * её рисует.</p>
         *
         * @return ширина ведущей части строки в пикселях
         */
        private float leadingWidth() {
            float icon = hasRowIcon() ? ICON_SLOT + SLOT_GAP : 0.0f;
            return textPaddingX() + depth * tree.styledIndentWidth() + DISCLOSURE_SLOT + SLOT_GAP + icon;
        }

        private float textOverflowAmount() {
            return Math.max(0.0f, TextEngine.measureLineWidth(rowText()) - availableTextWidth());
        }

        private float availableTextWidth() {
            return Math.max(0.0f, layoutBounds().width() - leadingWidth() - textPaddingX());
        }

        private float hoverTextScrollOffset(float textWidth, float availableWidth) {
            if (!hovered()) return 0.0f;
            float overflow = Math.max(0.0f, textWidth - availableWidth);
            if (overflow <= 0.0f) return 0.0f;
            float period = Math.max(1.0f, overflow * 2.0f);
            float phase = hoverScrollOffset % period;
            return phase <= overflow ? phase : period - phase;
        }
    }

}
