package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.utils.reactive.SignalSubscription;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.widgets.navigation.TreeView;
import dev.sixik.unigui.widgets.navigation.TreeViewNode;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Projects an application tree into a UniGUI TreeView and synchronizes it with a shared selection.
 * Model items must have stable equality and appear at most once in an acyclic tree.
 *
 * @param <T> application model item
 */
@AiDoc(summary = "TreeView adapter for application-owned editor objects.",
        purpose = "Implement EditorHierarchy.Model to expose top-level items, children and row labels. Mount tree(), use the same EditorSelection as the other panels, and call rebuild() after structural model changes. refresh(item) updates a row after a property edit. Call close() to release the selection subscription.",
        related = {"HierarchyDrag", "EditorSelection"})
@WikiPage(title = "EditorHierarchy", slug = "editor-hierarchy", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.editor-hierarchy.summary>", order = 70)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.editor-hierarchy.overview>", order = 10)
@WikiLink(label = "HierarchyDrag", target = "page:hierarchy-drag")
@WikiLink(label = "EditorSelection", target = "page:editor-selection")
public final class EditorHierarchy<T> implements AutoCloseable {
    /**
     * Application value represented by a row.
     */
    private final Class<T> itemType;
    /**
     * Tree data and presentation supplied by the editor.
     */
    private final Model<T> model;
    /**
     * Selection shared with panels outside the tree.
     */
    private final EditorSelection<T> selection;
    /**
     * Subscription retained for the lifetime of this tree.
     */
    private final SignalSubscription selectionSubscription;
    /**
     * Widget holding the projected model.
     */
    private final TreeView tree = new TreeView();
    /**
     * Persistent synthetic row above the model roots.
     */
    private final TreeViewNode root;
    /**
     * Rows surviving the current filter.
     */
    private final Map<T, TreeViewNode> rows = new HashMap<>();
    /**
     * All model items in the latest projection, including filtered nodes.
     */
    private final Set<T> members = new HashSet<>();
    /**
     * Expanded items saved when displaying the full tree.
     */
    private final Set<T> expanded = new HashSet<>();
    /**
     * Set used for drawing secondary selected rows.
     */
    private Set<T> selected = Set.of();
    /**
     * True when Shift and Ctrl can select multiple items.
     */
    private boolean multiple = true;
    /**
     * True while replacing tree nodes.
     */
    private boolean rebuilding;
    /**
     * Unfiltered anchor for range selection.
     */
    private T rangeAnchor;
    /**
     * Row whose click already triggered the TreeView selection event.
     */
    private TreeViewNode selectionEventRow;
    /**
     * Case-insensitive filter or empty for the full tree.
     */
    private String query = "";
    /**
     * Hook for optional row widgets, such as drag sources.
     */
    private Consumer<TreeView.TreeRowButton> onRowCreated = row -> {
    };
    /**
     * Color drawn underneath secondary selected rows.
     */
    private ColorView selectedColor = MutableColor.rgba(0.23f, 0.39f, 0.65f, 1.0f);
    /**
     * Optional custom visuals drawn after the standard row.
     */
    private BiConsumer<DrawScope, TreeView.TreeRowButton> rowAdornment = (draw, row) -> {
    };
    /**
     * Projects the initial model and connects its selection.
     *
     * @param itemType  runtime type kept in each node's user data
     * @param model     application adapter
     * @param selection shared selection
     * @param rootLabel synthetic root caption
     */
    public EditorHierarchy(Class<T> itemType, Model<T> model, EditorSelection<T> selection, String rootLabel) {
        this.itemType = Objects.requireNonNull(itemType, "itemType");
        this.model = Objects.requireNonNull(model, "model");
        this.selection = Objects.requireNonNull(selection, "selection");
        root = new TreeViewNode(rootLabel).expanded(true);
        tree.renderer(WidgetRender.of(TreeView.TreeRowButton.class, this::renderRow));
        tree.onRowCreated(this::wireRow);
        tree.onSelectionChanged(event -> {
            if (rebuilding) return;
            TreeViewNode row = tree.selectedNode();
            selectionEventRow = row;
            T item = item(row);
            if (item == null) selection.set(List.of(), null);
            else click(item, controlDown(), shiftDown());
        });
        selectionSubscription = selection.subscribe(this::projectSelection);
        rebuild();
    }

    /**
     * Exposes the tree to embed in the editor UI.
     *
     * @return tree widget to mount in a panel
     */
    @WikiMethod(order = 10, summary = "Returns the tree projection to mount in a pane.")
    @WikiReturn("the tree widget")
    @AiDoc(order = 10, summary = "Returns the tree projection to mount in a pane.")
    public TreeView tree() {
        return tree;
    }

    /**
     * Exposes the synthetic header above model items.
     *
     * @return synthetic root for styling and background selection
     */
    public TreeViewNode root() {
        return root;
    }

    /**
     * Looks up an item in the current projection.
     *
     * @param item model item
     * @return current row, or null if filtered out or missing
     */
    public TreeViewNode row(T item) {
        return rows.get(item);
    }

    /**
     * Reads the model item represented by a row.
     *
     * @param row projected row, synthetic root, or null
     * @return model item, or null for a synthetic or absent row
     */
    public T item(TreeViewNode row) {
        return row == null ? null : row.userData(itemType);
    }

    /**
     * Checks for the item's membership in the shared selection.
     *
     * @param item item to check
     * @return whether the shared selection contains it
     */
    public boolean selected(T item) {
        return selected.contains(item);
    }

    /**
     * Controls whether tree interactions permit multi-selection.
     *
     * @param allowed whether tree interactions can select a range or toggle items
     */
    public void multiSelection(boolean allowed) {
        multiple = allowed;
    }

    /**
     * Replaces the creation hook and applies it to existing model row buttons.
     *
     * @param listener hook invoked for model rows
     */
    public void onRowCreated(Consumer<TreeView.TreeRowButton> listener) {
        onRowCreated = Objects.requireNonNull(listener, "listener");
        for (TreeViewNode node : tree.visibleNodes()) {
            if (node != root && node.rowButton() instanceof TreeView.TreeRowButton row) listener.accept(row);
        }
    }

    /**
     * Sets the appearance of secondary selected rows.
     *
     * @param color fill drawn behind selected rows other than the active row
     */
    public void secondarySelectionColor(ColorView color) {
        selectedColor = Objects.requireNonNull(color, "color");
        invalidateRows();
    }

    /**
     * Sets the application-provided row adornment.
     *
     * @param renderer draws additional visuals after the built-in row and selection
     */
    public void rowAdornment(BiConsumer<DrawScope, TreeView.TreeRowButton> renderer) {
        rowAdornment = Objects.requireNonNull(renderer, "renderer");
        invalidateRows();
    }

    /**
     * Captures expansion from the unfiltered rows before a structural edit or filter change.
     */
    public void rememberExpansion() {
        if (!query.isEmpty()) return;
        expanded.clear();
        for (var entry : rows.entrySet()) {
            if (entry.getValue().expanded()) expanded.add(entry.getKey());
        }
    }

    /**
     * Remembers an item as expanded for the next rebuild.
     *
     * @param item branch to expand on the next rebuild
     */
    public void expand(T item) {
        expanded.add(Objects.requireNonNull(item, "item"));
    }

    /**
     * Captures the expansion state of the full tree.
     *
     * @return saved expansion of the unfiltered tree
     */
    public Set<T> expansion() {
        return Set.copyOf(expanded);
    }

    /**
     * Replaces the saved expansion and rebuilds the tree.
     *
     * @param items expanded branches in the full tree
     */
    public void restoreExpansion(Set<T> items) {
        expanded.clear();
        expanded.addAll(items);
        rebuild();
    }

    /**
     * Keeps matching rows and their ancestors. Selection stays on the underlying model items.
     *
     * @param text case-insensitive search text, or empty to display all nodes
     */
    public void filter(String text) {
        String next = text.strip().toLowerCase(Locale.ROOT);
        if (next.equals(query)) return;
        rememberExpansion();
        query = next;
        rebuild();
    }

    /**
     * Rebuilds the projection after model edits, pruning removed items from the selection.
     */
    @WikiMethod(order = 20, summary = "Reprojects the current model tree.")
    @AiDoc(order = 20, summary = "Reprojects the current model tree.")
    public void rebuild() {
        boolean rootSelected = tree.selectedNode() == root;
        rebuilding = true;
        tree.beginBatch();
        try {
            rows.clear();
            members.clear();
            tree.clearRoots();
            for (TreeViewNode child : List.copyOf(root.children())) root.removeChild(child);
            tree.addRoot(root);
            for (T item : model.roots()) {
                TreeViewNode row = buildRow(item);
                if (row != null) root.addChild(row);
            }
        } finally {
            tree.endBatch();
            rebuilding = false;
        }
        selectionEventRow = null;
        expanded.retainAll(members);
        if (rangeAnchor != null && !members.contains(rangeAnchor)) rangeAnchor = null;
        if (rootSelected) tree.silentSelect(root);
        EditorSelection.State<T> state = selection.state();
        replaceSelection(state.items(), state.active());
        projectSelection(selection.state());
    }

    /**
     * Refreshes one item's label and row visual after a property change.
     *
     * @param item changed model item
     */
    @WikiMethod(order = 30, summary = "Updates the presentation of an existing model row.")
    @AiDoc(order = 30, summary = "Updates the presentation of an existing model row.")
    public void refresh(T item) {
        if (!query.isEmpty()) {
            rebuild();
            return;
        }
        TreeViewNode row = rows.get(item);
        if (row == null) return;
        String label = model.label(item);
        if (!row.text().equals(label)) row.text(label);
        if (row.rowButton() != null) row.rowButton().invalidate(InvalidationFlags.VISUAL);
    }

    /**
     * Replaces the selection with valid items from the current model.
     *
     * @param items  selected items in order
     * @param active preferred active item or null
     */
    public void replaceSelection(List<T> items, T active) {
        List<T> valid = new ArrayList<>();
        for (T item : items) if (canSelect(item)) valid.add(item);
        selection.set(valid, canSelect(active) ? active : null);
    }

    /**
     * Reveals the item's row and selects it. A filtered item remains hidden until the filter changes.
     *
     * @param item   item to select, or null to select the synthetic root
     * @param toggle whether to add or remove the item from the selection
     */
    public void select(T item, boolean toggle) {
        if (item == null) {
            if (!toggle) clear(true);
            return;
        }
        TreeViewNode row = rows.get(item);
        if (row == null || !canSelect(item)) return;
        for (TreeViewNode ancestor = row.parent(); ancestor != null; ancestor = ancestor.parent()) {
            ancestor.expanded(true);
        }
        click(item, toggle, false);
    }

    /**
     * Clears the model selection and updates its visual representation.
     *
     * @param selectRoot whether to highlight the synthetic root after clearing the selection
     */
    public void clear(boolean selectRoot) {
        rangeAnchor = null;
        tree.silentSelect(selectRoot ? root : null);
        selection.set(List.of(), null);
    }

    /**
     * Stops synchronization with the editor's shared selection.
     */
    @Override
    @WikiMethod(order = 40, summary = "Releases the shared selection subscription.")
    @AiDoc(order = 40, summary = "Releases the shared selection subscription.")
    public void close() {
        selectionSubscription.close();
    }

    /**
     * Projects one item and its visible descendants.
     *
     * @param item node in the model
     * @return projected row including matching children, or null when excluded
     */
    private TreeViewNode buildRow(T item) {
        if (!members.add(item)) throw new IllegalArgumentException("Repeated hierarchy item: " + item);
        String label = model.label(item);
        TreeViewNode row = new TreeViewNode(label).userData(item).selectable(model.selectable(item));
        for (T child : model.children(item)) {
            TreeViewNode childRow = buildRow(child);
            if (childRow != null) row.addChild(childRow);
        }
        if (!row.hasChildren() && !label.toLowerCase(Locale.ROOT).contains(query)) return null;
        row.silentExpanded(expanded.contains(item) || !query.isEmpty() && row.hasChildren());
        model.decorate(item, row);
        rows.put(item, row);
        return row;
    }

    /**
     * Validates that a model item may participate in selection.
     *
     * @param item candidate for selection
     * @return whether the item exists and is selectable
     */
    private boolean canSelect(T item) {
        return item != null && members.contains(item) && model.selectable(item);
    }

    /**
     * Connects row clicks and optional accessories.
     *
     * @param row newly instantiated row button
     */
    private void wireRow(TreeView.TreeRowButton row) {
        TreeViewNode node = row.node();
        if (node == root) return;
        row.onClick(event -> {
            boolean handled = selectionEventRow == node;
            selectionEventRow = null;
            if (!handled && !rebuilding && node.selectable()) click(item(node), controlDown(), shiftDown());
        });
        onRowCreated.accept(row);
    }

    /**
     * Applies the selection gesture to an item.
     *
     * @param item    interacted model item
     * @param control whether to toggle or extend the current selection
     * @param shift   whether to select the visible range
     */
    private void click(T item, boolean control, boolean shift) {
        if (!canSelect(item)) return;
        List<T> next = new ArrayList<>();
        T active = item;
        List<TreeViewNode> visible = multiple && shift && rangeAnchor != null ? tree.visibleNodes() : List.of();
        TreeViewNode anchor = rows.get(rangeAnchor);
        int from = anchor == null ? -1 : visible.indexOf(anchor);
        int to = from < 0 ? -1 : visible.indexOf(rows.get(item));
        if (from >= 0 && to >= 0) {
            if (control) next.addAll(selection.state().items());
            int step = from <= to ? 1 : -1;
            for (int i = from; ; i += step) {
                T candidate = item(visible.get(i));
                if (canSelect(candidate)) {
                    next.remove(candidate);
                    next.add(candidate);
                }
                if (i == to) break;
            }
        } else {
            rangeAnchor = item;
            if (multiple && control) next.addAll(selection.state().items());
            if (next.remove(item)) active = next.isEmpty() ? null : next.get(next.size() - 1);
            else next.add(item);
        }
        tree.silentSelect(rows.get(active));
        replaceSelection(next, active);
    }

    /**
     * Updates row selection visuals from the shared editor state.
     *
     * @param state current shared selection
     */
    private void projectSelection(EditorSelection.State<T> state) {
        selected = Set.copyOf(state.items());
        if (state.active() != null || tree.selectedNode() != root) tree.silentSelect(rows.get(state.active()));
        invalidateRows();
    }

    /**
     * Invalidates cached visuals after editing selection or row styling.
     */
    private void invalidateRows() {
        tree.invalidate(InvalidationFlags.VISUAL);
        for (TreeViewNode row : tree.visibleNodes()) {
            if (row.rowButton() != null) row.rowButton().invalidate(InvalidationFlags.VISUAL);
        }
    }

    /**
     * Renders a tree row with editor selection and custom adornments.
     *
     * @param draw draw scope in tree UI units
     * @param row  visible row button
     */
    private void renderRow(DrawScope draw, TreeView.TreeRowButton row) {
        T item = item(row.node());
        if (item != null && row.node() != tree.selectedNode() && selected(item)) {
            RectView bounds = row.layoutBounds();
            draw.rectFilled(bounds.x(), bounds.y(), bounds.width(), bounds.height(), selectedColor);
        }
        row.renderRowVisual(draw);
        rowAdornment.accept(draw, row);
    }

    /**
     * Checks the platform's additive-selection modifier.
     *
     * @return whether the tree's context has Ctrl or a platform command key pressed
     */
    public boolean controlDown() {
        return tree.uiContext() != null && tree.uiContext().keyboard().isAnyDown(KeyCodes.LEFT_CONTROL,
                KeyCodes.RIGHT_CONTROL, KeyCodes.LEFT_SUPER, KeyCodes.RIGHT_SUPER);
    }

    /**
     * Checks the range-selection modifier.
     *
     * @return whether the tree's context has Shift pressed
     */
    public boolean shiftDown() {
        return tree.uiContext() != null && tree.uiContext().keyboard().isAnyDown(KeyCodes.LEFT_SHIFT, KeyCodes.RIGHT_SHIFT);
    }

    /**
     * Describes the tree owned by the application.
     *
     * @param <T> application model item
     */
    public interface Model<T> {
        /**
         * Provides the top-level model items.
         *
         * @return root items in display order
         */
        List<? extends T> roots();

        /**
         * Provides the items directly nested under a parent.
         *
         * @param item parent item
         * @return children in display order
         */
        List<? extends T> children(T item);

        /**
         * Provides a row label for display and filtering.
         *
         * @param item model item
         * @return display and search label
         */
        String label(T item);

        /**
         * Checks whether the item may be selected.
         *
         * @param item model item
         * @return whether the item participates in selection
         */
        default boolean selectable(T item) {
            return true;
        }

        /**
         * Applies custom row presentation.
         *
         * @param item model item
         * @param row  new tree node, already bound to the item
         */
        default void decorate(T item, TreeViewNode row) {
        }
    }
}
