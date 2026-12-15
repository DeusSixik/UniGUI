package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.Alignment;
import dev.sixik.unigui.api.layout.FlexWrap;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.text.TextOverflowMode;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.CanvasWidget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.dnd.*;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Tooltip;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.ScrollBar;
import dev.sixik.unigui.widgets.interaction.TextInput;
import dev.sixik.unigui.widgets.navigation.TreeView;
import dev.sixik.unigui.widgets.navigation.TreeViewNode;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Unity-style Project browser for application-owned folders and assets. Entry equality must
 * be stable across refreshes, even when the display name changes.
 *
 * @param <T> model entry type
 */
@AiDoc(summary = "Unity-style editor asset browser with configurable multi-selection and independent asset editing actions.",
        purpose = "Mount EditorProject in an EditorShell panel. Supply a Model with stable entry IDs, roots, children, names and folder types. Use Ctrl and Shift to select groups, then expose selectedItems to application logic. Configure Create, Rename, Delete and each selection modifier independently. Call refresh after changing the model.",
        criticalRules = {"The selected() value is the active item. Use selectedItems() for the full immutable selection.",
                "Group deletion is checked for every item and may be applied through Edits.deleteSelection(List)."},
        related = {"EditorShell", "EditorProjectPanel", "EditorHierarchy"})
@WikiPage(title = "EditorProject", slug = "editor-project", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.editor-project.summary>", order = 85)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.editor-project.overview>", order = 10)
@WikiSection(title = "<key:editor.kit.editor-project.actions.title>",
        markdown = "<key:editor.kit.editor-project.actions>", order = 20)
@WikiSection(title = "<key:editor.kit.editor-project.commands.title>",
        markdown = "<key:editor.kit.editor-project.commands>", order = 30)
@WikiLink(label = "EditorShell", target = "page:editor-shell")
@WikiExample(title = "<key:editor.kit.editor-project.example>", code = """
        .panel(new EditorShell.Panel("project", "Project", EditorWorkspace.Slot.BOTTOM, overlay ->
                new EditorProject<>(AssetId.class, assetModel, overlay)
                        .onSelectionChanged(inspector::previewAsset)
                        .onOpen(assetEditor::open)
                        .dragPayload(assets::dragPayload)))
        """)
public final class EditorProject<T> extends EditorProjectPanel {
    /**
     * Default icon for a folder tile.
     */
    private static final UiIcon FOLDER_ICON = (draw, x, y, size, tint) -> {
        draw.roundedRectFilled(x + size * 0.08f, y + size * 0.17f, size * 0.39f, size * 0.27f, 2, tint);
        draw.roundedRectFilled(x + size * 0.08f, y + size * 0.32f, size * 0.84f, size * 0.52f, 2, tint);
    };
    /**
     * Default icon for an asset tile.
     */
    private static final UiIcon ASSET_ICON = (draw, x, y, size, tint) ->
            draw.roundedRectStroke(x + size * 0.22f, y + size * 0.1f,
                    size * 0.56f, size * 0.8f, 2, tint, Math.max(1, size * 0.04f));
    /**
     * Runtime type kept in the folder tree's row data.
     */
    private final Class<T> entryType;
    /**
     * Source of folder and asset metadata.
     */
    private final Model<T> model;
    /**
     * Overlay that hosts menus for this browser.
     */
    private final OverlayLayer overlay;
    /**
     * Theme shared by the browser and its popups.
     */
    private final EditorTheme theme = EditorTheme.unity();
    /**
     * Create trigger, only displayed while a create menu is configured.
     */
    private final Button createButton = theme.toolbarButton("+");
    /**
     * Entries selected in the current folder.
     */
    private final LinkedHashSet<T> selection = new LinkedHashSet<>();
    /**
     * Root and child entries from the latest complete projection.
     */
    private Map<T, Entry<T>> entries = Map.of();
    /**
     * Folder displayed in the right pane, or null if the project is empty.
     */
    private T folder;
    /**
     * Active entry in the current selection, or null.
     */
    private T selected;
    /**
     * Anchor used to extend a range with Shift.
     */
    private T selectionAnchor;
    /**
     * Entry being renamed in the right pane, or null.
     */
    private T renaming;
    /**
     * Application message that takes precedence over the item count.
     */
    private String statusMessage;
    /**
     * Lowercase query applied only to the current folder's contents.
     */
    private String query = "";
    /**
     * Whether selection events must wait until the folder projection is installed.
     */
    private boolean refreshing;
    /**
     * Last opened create, breadcrumb or context menu.
     */
    private ContextMenu popup;
    /**
     * Shared tooltip for asset labels shortened by the current view.
     */
    private Tooltip assetTooltip;
    /**
     * Receives selection changes, including null when cleared.
     */
    private Consumer<T> onSelectionChanged = item -> {
    };
    /**
     * Receives activation of non-folder assets, or null when opening files is unavailable.
     */
    private Consumer<T> onOpen;
    /**
     * Custom creation menu for the current folder, or null.
     */
    private BiConsumer<ContextMenu, T> createMenu;
    /**
     * Optional project-specific context actions.
     */
    private BiConsumer<ContextMenu, Target<T>> contextMenu;
    /**
     * Optional model mutations for rename and delete.
     */
    private Edits<T> edits;
    /**
     * Runtime permission for creation, editing and incoming drops.
     */
    private Predicate<T> editable = item -> true;
    /**
     * Whether Ctrl-click toggles entries in the selection.
     */
    private boolean ctrlSelectionEnabled = true;
    /**
     * Whether Shift-click selects a visible range.
     */
    private boolean shiftSelectionEnabled = true;
    /**
     * Whether the configured creation menu is available.
     */
    private boolean creationEnabled = true;
    /**
     * Whether built-in rename and F2 are available.
     */
    private boolean renameEnabled = true;
    /**
     * Whether built-in delete and Delete are available.
     */
    private boolean deleteEnabled = true;
    /**
     * Receives immutable snapshots whenever the full selection changes.
     */
    private Consumer<List<T>> onSelectionChangedItems = items -> {
    };
    /**
     * Optional source of native drag payloads for visible entries.
     */
    private Function<T, DragPayload> dragPayload;
    /**
     * Optional handler for dropping external data into the open folder.
     */
    private ExternalDrop<T> externalDrop;

    /**
     * Creates a browser ready to mount in an editor pane.
     *
     * @param entryType runtime entry type
     * @param model     folder and asset metadata
     * @param overlay   editor overlay passed to the pane factory
     */
    public EditorProject(Class<T> entryType, Model<T> model, OverlayLayer overlay) {
        this.entryType = Objects.requireNonNull(entryType, "entryType");
        this.model = Objects.requireNonNull(model, "model");
        this.overlay = Objects.requireNonNull(overlay, "overlay");
        createButton.visibility(Visibility.COLLAPSED);
        createButton.onClick(event -> openCreateMenu());
        addToolbarWidget(createButton);
        folderTreeView.onSelectionChanged(event -> {
            if (refreshing) return;
            T item = folderItem(folderTreeView.selectedNode());
            if (item != null) openFolder(item);
        });
        folderTreeView.on(PointerPressedEvent.TYPE, this::folderPressed);
        gridScroll.on(PointerPressedEvent.TYPE, this::backgroundPressed);
        on(KeyPressedEvent.TYPE, this::handleShortcut);
        searchInput.onTextChanged(event -> {
            query = event.newText().strip().toLowerCase(Locale.ROOT);
            renaming = null;
            List<T> visibleSelection = selection.stream().filter(this::matches).toList();
            if (visibleSelection.size() != selection.size()) {
                T active = visibleSelection.contains(selected) ? selected
                        : visibleSelection.isEmpty() ? null : visibleSelection.get(visibleSelection.size() - 1);
                if (!visibleSelection.contains(selectionAnchor)) selectionAnchor = active;
                updateSelection(visibleSelection, active);
            }
            gridScroll.scrollTo(0, 0);
            rebuildItems();
        });
        sizeSlider.onValueChanged(event -> {
            renaming = null;
            rebuildItems();
        });
        on(DragOverEvent.TYPE, event -> {
            if (event.phase() != EventPhase.CAPTURE && acceptsDrop(event.payload())) event.accept(this);
        });
        on(DragDropEvent.TYPE, event -> {
            if (event.phase() == EventPhase.CAPTURE || !acceptsDrop(event.payload())) return;
            externalDrop.drop(folder, event.payload());
            refresh();
            event.cancel();
        });
        refresh();
    }

    /**
     * Returns the currently browsed folder.
     *
     * @return open folder, or null when the model has no roots
     */
    @AiDoc(summary = "Returns the folder shown in the browser.")
    public T folder() {
        return folder;
    }

    /**
     * Returns the active folder tile or asset in the current selection.
     *
     * @return selected entry, or null
     */
    @AiDoc(summary = "Returns the active entry in the open folder's selection.")
    public T selected() {
        return selected;
    }

    /**
     * Returns an immutable snapshot of all selected entries in the current folder.
     *
     * @return selected entries in their selection order
     */
    @AiDoc(summary = "Returns an immutable snapshot of every selected folder or asset entry.")
    @WikiMethod(order = 20, summary = "<key:editor.kit.editor-project.selected-items>")
    public List<T> selectedItems() {
        return List.copyOf(selection);
    }

    /**
     * Sets a message in the footer until cleared by the application.
     *
     * @param message current status or null to restore the item count
     */
    @AiDoc(summary = "Shows an application message in the footer until cleared with null.")
    public void statusMessage(String message) {
        statusMessage = message;
        updateStatus(visibleItems().size());
    }

    /**
     * Checks availability for a command outside the Project pane.
     *
     * @return whether the sole selected asset or folder can be renamed
     */
    @AiDoc(summary = "Checks whether the current single selection can be renamed by an external command.")
    public boolean canRenameSelected() {
        return selection.size() == 1 && canRename(selected);
    }

    /**
     * Starts an inline rename for the only selected asset or folder tile when allowed.
     */
    @AiDoc(summary = "Starts an inline rename for the only selected entry when permitted.")
    public void renameSelected() {
        if (canRenameSelected()) beginRename(selected);
    }

    /**
     * Checks availability for a command outside the Project pane.
     *
     * @return whether the current selection can be deleted in full
     */
    @AiDoc(summary = "Checks whether every selected entry can be deleted by an external command.")
    public boolean canDeleteSelected() {
        return canDeleteSelection(selectedItems());
    }

    /**
     * Registers a listener for the active entry, which is useful for previews and inspectors.
     *
     * @param listener receives future selection changes, or null when selection clears
     * @return this browser
     */
    @AiDoc(summary = "Receives the active entry for an Inspector or asset preview.")
    public EditorProject<T> onSelectionChanged(Consumer<T> listener) {
        onSelectionChanged = Objects.requireNonNull(listener, "listener");
        return this;
    }

    /**
     * Registers a listener for changes to the full selection.
     *
     * @param listener receives an immutable snapshot, including an empty list when cleared
     * @return this browser
     */
    @AiDoc(summary = "Receives immutable snapshots whenever the Project selection changes.")
    @WikiMethod(order = 30, summary = "<key:editor.kit.editor-project.selection-listener>")
    public EditorProject<T> onSelectionChangedItems(Consumer<List<T>> listener) {
        onSelectionChangedItems = Objects.requireNonNull(listener, "listener");
        return this;
    }

    /**
     * Registers an action for opening assets. Folders always navigate within the browser.
     *
     * @param listener receives the activated asset, or null to disable opening files
     * @return this browser
     */
    @AiDoc(summary = "Handles asset activation with Enter, Open, or a second click.")
    public EditorProject<T> onOpen(Consumer<T> listener) {
        onOpen = listener;
        return this;
    }

    /**
     * Adds a Create button that populates a themed popup for the open folder.
     * Call {@link #refresh()} after changing the model from a creation action.
     *
     * @param configure adds actions to the popup, or null to hide Create
     * @return this browser
     */
    @AiDoc(summary = "Adds a Create menu populated by the application for the open folder.")
    public EditorProject<T> createMenu(BiConsumer<ContextMenu, T> configure) {
        createMenu = configure;
        createButton.visibility(configure == null ? Visibility.COLLAPSED : Visibility.VISIBLE);
        updateCreateButton();
        return this;
    }

    /**
     * Enables or disables the configured creation menu independently of other edit actions.
     *
     * @param enabled whether Create is available
     * @return this browser
     */
    @AiDoc(summary = "Enables or disables the built-in Create menu independently of Rename and Delete.")
    @WikiMethod(order = 40, summary = "<key:editor.kit.editor-project.creation-enabled>")
    public EditorProject<T> creationEnabled(boolean enabled) {
        creationEnabled = enabled;
        updateCreateButton();
        return this;
    }

    /**
     * Enables or disables Ctrl-click selection toggling.
     *
     * @param enabled whether Ctrl-click toggles an entry in the selection
     * @return this browser
     */
    @AiDoc(summary = "Controls whether Ctrl-click toggles an entry in the selection.")
    @WikiMethod(order = 50, summary = "<key:editor.kit.editor-project.ctrl-selection>")
    public EditorProject<T> ctrlSelectionEnabled(boolean enabled) {
        ctrlSelectionEnabled = enabled;
        return this;
    }

    /**
     * Enables or disables Shift-click range selection.
     *
     * @param enabled whether Shift-click selects the visible range from the anchor
     * @return this browser
     */
    @AiDoc(summary = "Controls whether Shift-click selects a visible range from the selection anchor.")
    @WikiMethod(order = 60, summary = "<key:editor.kit.editor-project.shift-selection>")
    public EditorProject<T> shiftSelectionEnabled(boolean enabled) {
        shiftSelectionEnabled = enabled;
        return this;
    }

    /**
     * Adds application actions to the context menu after the standard actions.
     *
     * @param configure receives the popup and clicked target, or null to clear the hook
     * @return this browser
     */
    @AiDoc(summary = "Adds custom context actions for the folder tree, assets and empty space.")
    public EditorProject<T> contextMenu(BiConsumer<ContextMenu, Target<T>> configure) {
        contextMenu = configure;
        return this;
    }

    /**
     * Enables built-in editable actions and their keyboard shortcuts.
     *
     * @param handlers application mutations, or null to remove Rename and Delete
     * @return this browser
     */
    @AiDoc(summary = "Connects inline rename and delete to the application model.")
    public EditorProject<T> edits(Edits<T> handlers) {
        edits = handlers;
        return this;
    }

    /**
     * Enables or disables inline rename and the F2 shortcut independently of other edit actions.
     *
     * @param enabled whether built-in rename is available
     * @return this browser
     */
    @AiDoc(summary = "Enables or disables Rename and F2 independently of Create and Delete.")
    @WikiMethod(order = 70, summary = "<key:editor.kit.editor-project.rename-enabled>")
    public EditorProject<T> renameEnabled(boolean enabled) {
        renameEnabled = enabled;
        return this;
    }

    /**
     * Enables or disables built-in deletion and the Delete shortcut independently of other edit actions.
     *
     * @param enabled whether built-in deletion is available
     * @return this browser
     */
    @AiDoc(summary = "Enables or disables Delete independently of Create and Rename.")
    @WikiMethod(order = 80, summary = "<key:editor.kit.editor-project.delete-enabled>")
    public EditorProject<T> deleteEnabled(boolean enabled) {
        deleteEnabled = enabled;
        return this;
    }

    /**
     * Sets an extra permission check for Create, Rename, Delete and incoming drops.
     *
     * @param rule receives the destination folder or the item being edited
     * @return this browser
     */
    @AiDoc(summary = "Restricts built-in asset editing in the current editor mode.")
    public EditorProject<T> editableWhen(Predicate<T> rule) {
        editable = Objects.requireNonNull(rule, "rule");
        updateCreateButton();
        return this;
    }

    /**
     * Connects native drag sources in the right pane.
     *
     * @param factory creates a payload at drag start, or null to remove drag sources
     * @return this browser
     */
    @AiDoc(summary = "Enables native asset dragging with caller-supplied payloads.")
    public EditorProject<T> dragPayload(Function<T, DragPayload> factory) {
        dragPayload = factory;
        renaming = null;
        rebuildItems();
        return this;
    }

    /**
     * Accepts native payloads into this browser's open folder.
     *
     * @param handler drop rules and action, or null to disable the target
     * @return this browser
     */
    @AiDoc(summary = "Adds optional native drop handling for the current folder.")
    public EditorProject<T> externalDrop(ExternalDrop<T> handler) {
        externalDrop = handler;
        return this;
    }

    /**
     * Changes the search text for the open folder.
     *
     * @param text case-insensitive substring or an empty string
     */
    @AiDoc(summary = "Filters the current folder case-insensitively by display name.")
    public void filter(String text) {
        searchInput.text(Objects.requireNonNull(text, "text"));
    }

    /**
     * Opens a folder and reveals its position in the tree.
     *
     * @param item folder entry in the current model
     * @return whether the entry was a known folder
     */
    @AiDoc(summary = "Opens a known folder and reveals its path in the folder tree.")
    public boolean openFolder(T item) {
        Entry<T> entry = item == null ? null : entries.get(item);
        if (entry == null || entry.row == null) return false;
        if (Objects.equals(folder, item)) return true;
        folder = item;
        renaming = null;
        updateSelection(List.of(), null);
        selectionAnchor = null;
        updateCreateButton();
        gridScroll.scrollTo(0, 0);
        revealFolder();
        rebuildBreadcrumbs();
        rebuildItems();
        return true;
    }

    /**
     * Reveals an entry in its containing folder and selects its tile.
     *
     * @param item entry to reveal, or null to clear selection
     * @return whether the request referred to a known entry or cleared selection
     */
    @AiDoc(summary = "Reveals and selects an asset or folder tile, clearing the search if necessary.")
    public boolean select(T item) {
        if (item != null) {
            Entry<T> entry = entries.get(item);
            if (entry == null) return false;
            if (entry.parent == null) {
                if (!openFolder(item)) return false;
                item = null;
            } else {
                openFolder(entry.parent);
                if (!matches(item)) filter("");
            }
        }
        selectionAnchor = item;
        if (selection.size() == (item == null ? 0 : 1)
                && (item == null || selection.contains(item)) && renaming == null) return true;
        renaming = null;
        updateSelection(item == null ? List.of() : List.of(item), item);
        rebuildItems();
        return true;
    }

    /**
     * Rebuilds the projection after a model edit, retaining the open folder and asset if possible.
     *
     * @throws IllegalArgumentException if a root is a file or a model entry occurs more than once
     */
    @WikiMethod(order = 10, summary = "<key:editor.kit.editor-project.refresh>")
    @AiDoc(order = 10, summary = "Refreshes after structural changes, preserving navigation and valid selection.")
    public void refresh() {
        List<T> roots = ordered(model.roots());
        Map<T, Entry<T>> next = new HashMap<>();
        for (T root : roots) {
            if (!model.isFolder(root)) throw new IllegalArgumentException("Project root must be a folder: " + root);
            project(root, null, next);
        }
        T nextFolder = folder;
        while (nextFolder != null && (!next.containsKey(nextFolder) || next.get(nextFolder).row == null)) {
            nextFolder = entries.get(nextFolder).parent;
        }
        if (nextFolder == null && !roots.isEmpty()) nextFolder = roots.get(0);
        folder = nextFolder;
        entries = next;
        renaming = null;
        updateCreateButton();
        refreshing = true;
        folderTreeView.beginBatch();
        try {
            folderTreeView.clearRoots();
            for (T root : roots) folderTreeView.addRoot(entries.get(root).row);
        } finally {
            folderTreeView.endBatch();
            refreshing = false;
        }
        List<T> validSelection = selection.stream()
                .filter(item -> entries.containsKey(item) && Objects.equals(entries.get(item).parent, folder)
                        && matches(item))
                .toList();
        T nextSelected = validSelection.contains(selected) ? selected
                : validSelection.isEmpty() ? null : validSelection.get(validSelection.size() - 1);
        if (!entries.containsKey(selectionAnchor) || !Objects.equals(entries.get(selectionAnchor).parent, folder)
                || !matches(selectionAnchor)) selectionAnchor = nextSelected;
        updateSelection(validSelection, nextSelected);
        revealFolder();
        rebuildBreadcrumbs();
        rebuildItems();
    }

    /**
     * Projects one folder and its assets into the next model snapshot.
     *
     * @param item   current model entry
     * @param parent containing folder, or null for a root
     * @param next   index under construction
     * @throws IllegalArgumentException if the item has already been projected
     */
    private void project(T item, T parent, Map<T, Entry<T>> next) {
        if (next.containsKey(item)) throw new IllegalArgumentException("Repeated project entry: " + item);
        if (!model.isFolder(item)) {
            next.put(item, new Entry<>(parent, null, List.of()));
            return;
        }
        List<T> children = ordered(model.children(item));
        TreeViewNode row = new TreeViewNode(model.label(item)).folder(true).emptyFolder(children.isEmpty())
                .userData(item);
        Entry<T> previous = entries.get(item);
        row.silentExpanded(previous == null || previous.row == null ? parent == null : previous.row.expanded());
        next.put(item, new Entry<>(parent, row, children));
        for (T child : children) {
            project(child, item, next);
            TreeViewNode childRow = next.get(child).row;
            if (childRow != null) row.addChild(childRow);
        }
    }

    /**
     * Sorts the supplied model entries without modifying the application's collection.
     *
     * @param children roots or folder children
     * @return folders first, then each group sorted by label
     */
    private List<T> ordered(List<? extends T> children) {
        List<T> result = new ArrayList<>(children);
        result.sort(Comparator.<T, Boolean>comparing(item -> !model.isFolder(item))
                .thenComparing(model::label, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    /**
     * Expands ancestors of the open folder and synchronizes the tree selection.
     */
    private void revealFolder() {
        TreeViewNode row = folder == null ? null : entries.get(folder).row;
        for (TreeViewNode parent = row == null ? null : row.parent(); parent != null; parent = parent.parent()) {
            parent.expanded(true);
        }
        folderTreeView.silentSelect(row);
    }

    /**
     * Builds the clickable path using stable entries rather than display names.
     */
    private void rebuildBreadcrumbs() {
        breadcrumbsBar.clearChildren();
        List<T> path = new ArrayList<>();
        for (T item = folder; item != null; item = entries.get(item).parent) path.add(item);
        for (int i = path.size() - 1; i >= 0; i--) {
            T item = path.get(i);
            Button segment = theme.menuButton(model.label(item));
            segment.textColor().set(i == 0 ? BRIGHT_TEXT : TEXT);
            segment.onClick(event -> openFolder(item));
            breadcrumbsBar.addChild(segment);
            if (i != 0 || entries.get(item).children.stream().anyMatch(model::isFolder)) {
                Button next = theme.menuButton("›");
                next.onClick(event -> openChildFolders(item, next));
                breadcrumbsBar.addChild(next);
            }
        }
    }

    /**
     * Opens the folder choices for a breadcrumb segment.
     *
     * @param parent folder whose children are shown
     * @param anchor breadcrumb chevron
     */
    private void openChildFolders(T parent, Button anchor) {
        ContextMenu menu = newMenu();
        for (T item : entries.get(parent).children) {
            if (model.isFolder(item)) action(menu, model.label(item), true, () -> openFolder(item));
        }
        showBelow(menu, anchor);
    }

    /**
     * Refreshes the visible rows or tiles and the item count.
     */
    private void rebuildItems() {
        hideAssetTooltip();
        assetContent.clearChildren();
        List<T> items = visibleItems();
        updateStatus(items.size());
        if (listMode()) {
            for (T item : items) assetContent.addChild(itemWidget(item, true, 14));
        } else {
            HBox grid = new HBox();
            grid.spacing(8);
            grid.layout(style -> style.widthPercent(100).flexWrap(FlexWrap.WRAP).padding(8, 6));
            float size = iconSize();
            for (T item : items) grid.addChild(itemWidget(item, false, size));
            if (renaming != null) grid.applyQueuedMutations();
            assetContent.addChild(grid);
        }
        if (renaming != null) assetContent.applyQueuedMutations();
    }

    /**
     * Shows the application message or current count.
     *
     * @param itemCount number of entries matching the current filter
     */
    private void updateStatus(int itemCount) {
        statusLabel.text(statusMessage == null ? itemCount + (itemCount == 1 ? " item" : " items") : statusMessage);
    }

    /**
     * Checks the current filter against the label of an entry.
     *
     * @param item entry to test
     * @return whether to show it in the open folder
     */
    private boolean matches(T item) {
        return query.isEmpty() || model.label(item).toLowerCase(Locale.ROOT).contains(query);
    }

    /**
     * Creates an item in list or grid mode with interchangeable artwork.
     *
     * @param item represented entry
     * @param list whether the widget is a horizontal list row
     * @param size icon extent in UI units
     * @return selectable row or tile
     */
    private LinearBox itemWidget(T item, boolean list, float size) {
        LinearBox tile = new LinearBox(list ? Orientation.HORIZONTAL : Orientation.VERTICAL);
        boolean active = selection.contains(item);
        tile.themeEnabled(false).borderVisible(false).backgroundVisible(list && active);
        tile.background().set(HierarchyPane.SELECTION);
        tile.spacing(list ? 6 : 4);
        float width = Math.max(56, size + 12);
        if (list) {
            tile.layout(style -> style.widthPercent(100).height(18).padding(6, 1).alignItems(Align.CENTER));
        } else {
            tile.layout(style -> style.size(width, size + 32).padding(4).alignItems(Align.CENTER).flexShrink(0));
        }
        CanvasWidget canvas = new CanvasWidget();
        canvas.layout(style -> style.size(size, size).flexShrink(0));
        UiIcon custom = model.icon(item);
        UiIcon icon = custom != null ? custom : model.isFolder(item) ? FOLDER_ICON : ASSET_ICON;
        canvas.onDraw(context -> {
            RectView bounds = canvas.layoutBounds();
            icon.draw(new DrawScope(context, canvas.transform(), bounds), bounds.x(), bounds.y(), size, TEXT);
        });
        tile.addChild(canvas);
        if (Objects.equals(renaming, item)) {
            tile.addChild(renameField(item, list ? 180 : width));
            tile.applyQueuedMutations();
        } else {
            Label label = new Label(model.label(item)).overflowMode(TextOverflowMode.ELLIPSIS);
            label.color(active ? BRIGHT_TEXT : TEXT);
            if (list) label.layout(style -> style.flexGrow(1).height(18));
            else {
                label.textAlignment(Alignment.CENTER).backgroundVisible(active);
                label.background().set(HierarchyPane.SELECTION);
                label.radius(3);
                label.layout(style -> style.padding(5, 1).maxWidth(width - 4).alignSelf(Align.CENTER));
            }
            label.on(PointerEnteredEvent.TYPE, event -> {
                if (label.isTextTruncated()) showAssetTooltip(tile, label.text());
            });
            label.on(PointerExitedEvent.TYPE, event -> hideAssetTooltip());
            tile.addChild(label);
            wireItem(tile, item);
        }
        return tile;
    }

    /**
     * Displays the full caption beside a tile whose label is truncated.
     *
     * @param tile    widget that positions the tooltip
     * @param caption complete entry name
     */
    private void showAssetTooltip(Widget tile, String caption) {
        if (assetTooltip == null) {
            assetTooltip = new Tooltip();
            assetTooltip.offset(0, 4);
            overlay.addOverlay(assetTooltip);
        }
        assetTooltip.anchor(tile).text(caption);
        assetTooltip.visible(true);
    }

    /**
     * Hides the tooltip and releases the previous tile reference.
     */
    private void hideAssetTooltip() {
        if (assetTooltip == null) return;
        assetTooltip.visible(false);
        assetTooltip.anchor(null);
    }

    /**
     * Connects pointer input and drag-and-drop to an item tile.
     *
     * @param tile mounted asset row or grid item
     * @param item associated entry
     */
    private void wireItem(LinearBox tile, T item) {
        if (dragPayload != null) {
            DragController.attach(tile).threshold(4)
                    .payload(() -> dragPayload == null ? null : dragPayload.apply(item)).ghost(DragGhost.text());
        }
        tile.on(PointerPressedEvent.TYPE, event -> {
            if (event.phase() == EventPhase.CAPTURE || event.isCancelled()) return;
            if (uiContext() != null) uiContext().focusManager().requestFocus(this);
            if (event.button() == PointerButton.PRIMARY) {
                if (uiContext() != null) uiContext().capturePointer(event.pointerId(), tile);
                event.cancel();
            } else if (event.button() == PointerButton.SECONDARY) {
                if (!selection.contains(item)) select(item);
                openContextMenu(new Target<>(folder, item), event);
            }
        });
        tile.on(PointerReleasedEvent.TYPE, event -> {
            if (event.phase() == EventPhase.CAPTURE || event.button() != PointerButton.PRIMARY || event.isCancelled()
                    || !tile.layoutBounds().contains(event.rootX(), event.rootY())) return;
            boolean control = ctrlSelectionEnabled && controlDown();
            boolean shift = shiftSelectionEnabled && shiftDown();
            if (shift) {
                selectRange(item);
            } else if (control) {
                toggleSelection(item);
            } else if (selection.size() == 1 && selection.contains(item) && Objects.equals(selected, item)) {
                activate(item);
            } else {
                select(item);
            }
            event.cancel();
        });
    }

    /**
     * Handles right-click actions on a row of the folder tree.
     *
     * @param event pointer press routed through the tree
     */
    private void folderPressed(PointerPressedEvent event) {
        if (event.phase() == EventPhase.CAPTURE || event.button() != PointerButton.SECONDARY) return;
        for (Widget target = event.target(); target != null && target != folderTreeView; target = target.parent()) {
            if (target instanceof TreeView.TreeRowButton row) {
                T item = folderItem(row.node());
                openFolder(item);
                openContextMenu(new Target<>(folder, item), event);
                return;
            }
        }
    }

    /**
     * Clears selection on the asset background and exposes project-level actions there.
     *
     * @param event pointer press that reached the scroll area
     */
    private void backgroundPressed(PointerPressedEvent event) {
        if (event.phase() == EventPhase.CAPTURE || event.isCancelled() || event.target() instanceof ScrollBar) return;
        if (event.button() == PointerButton.PRIMARY) select(null);
        else if (event.button() == PointerButton.SECONDARY) {
            select(null);
            openContextMenu(new Target<>(folder, null), event);
        }
    }

    /**
     * Opens a folder or invokes the application action for a file.
     *
     * @param item item to activate
     */
    private void activate(T item) {
        if (model.isFolder(item)) openFolder(item);
        else if (onOpen != null) onOpen.accept(item);
    }

    /**
     * Resolves a folder node and keeps synthetic or missing targets out of the model.
     *
     * @param row tree node or null
     * @return folder entry or null
     */
    private T folderItem(TreeViewNode row) {
        return row == null ? null : row.userData(entryType);
    }

    /**
     * Replaces the selection and notifies legacy and group listeners.
     */
    private void updateSelection(List<T> items, T active) {
        List<T> previous = List.copyOf(selection);
        boolean activeChanged = !Objects.equals(selected, active);
        if (previous.equals(items) && !activeChanged) return;
        selection.clear();
        selection.addAll(items);
        selected = active;
        List<T> snapshot = List.copyOf(selection);
        if (activeChanged) onSelectionChanged.accept(active);
        onSelectionChangedItems.accept(snapshot);
    }

    /**
     * Toggles one item while retaining other selected entries.
     */
    private void toggleSelection(T item) {
        List<T> next = new ArrayList<>(selection);
        if (next.remove(item)) {
            if (Objects.equals(selected, item)) selected = next.isEmpty() ? null : next.get(next.size() - 1);
        } else {
            next.add(item);
            selected = item;
        }
        selectionAnchor = item;
        updateSelection(next, selected);
        rebuildItems();
    }

    /**
     * Selects the contiguous range between the anchor and target in the current view.
     */
    private void selectRange(T item) {
        List<T> visible = visibleItems();
        int end = visible.indexOf(item);
        if (end < 0) return;
        int start = visible.indexOf(selectionAnchor);
        if (start < 0) {
            selectionAnchor = selected != null && visible.contains(selected) ? selected : item;
            start = visible.indexOf(selectionAnchor);
        }
        int first = Math.min(start, end);
        int last = Math.max(start, end);
        updateSelection(new ArrayList<>(visible.subList(first, last + 1)), item);
        rebuildItems();
    }

    /**
     * Returns the current folder's filtered entries in display order.
     */
    private List<T> visibleItems() {
        return folder == null ? List.of()
                : entries.get(folder).children.stream().filter(this::matches).toList();
    }

    /**
     * Checks the current UI context for either Ctrl or platform command key.
     */
    private boolean controlDown() {
        return uiContext() != null && uiContext().keyboard().isAnyDown(
                KeyCodes.LEFT_CONTROL, KeyCodes.RIGHT_CONTROL, KeyCodes.LEFT_SUPER, KeyCodes.RIGHT_SUPER);
    }

    /**
     * Checks the current UI context for either Shift key.
     */
    private boolean shiftDown() {
        return uiContext() != null && uiContext().keyboard().isAnyDown(KeyCodes.LEFT_SHIFT, KeyCodes.RIGHT_SHIFT);
    }

    /**
     * Checks whether the incoming payload may be dropped into the current folder.
     *
     * @param payload native drag payload
     * @return whether a handler accepts it
     */
    private boolean acceptsDrop(DragPayload payload) {
        return folder != null && externalDrop != null && editable.test(folder) && externalDrop.accepts(folder, payload);
    }

    /**
     * Opens the configured creation menu when creation is available.
     */
    private void openCreateMenu() {
        if (!canCreate()) return;
        ContextMenu menu = newMenu();
        createMenu.accept(menu, folder);
        showBelow(menu, createButton);
    }

    /**
     * Updates the Create button state after a model or configuration change.
     */
    private void updateCreateButton() {
        createButton.enabled(canCreate());
    }

    /**
     * Checks built-in and application-specific creation availability.
     */
    private boolean canCreate() {
        return creationEnabled && createMenu != null && folder != null && editable.test(folder);
    }

    /**
     * Builds context actions for the clicked entry or browser background.
     *
     * @param target entry and containing view
     * @param event  event giving the popup coordinates
     */
    private void openContextMenu(Target<T> target, PointerPressedEvent event) {
        ContextMenu menu = newMenu();
        T item = target.item;
        if (item != null) {
            if (model.isFolder(item) || onOpen != null) action(menu, "Open", true, () -> activate(item));
            if (edits != null) {
                boolean group = selection.size() > 1 && selection.contains(item);
                if (!group) action(menu, "Rename", canRename(item), () -> beginRename(item));
                if (group) {
                    List<T> selectedItems = selectedItems();
                    action(menu, "Delete Selected (" + selectedItems.size() + ")", canDeleteSelection(selectedItems),
                            () -> deleteItems(selectedItems));
                } else {
                    action(menu, "Delete", canDelete(item), () -> delete(item));
                }
            }
        }
        if (contextMenu != null) contextMenu.accept(menu, target);
        if (showMenu(menu, event.rootX(), event.rootY())) event.cancel();
    }

    /**
     * Creates a popup using the browser theme.
     *
     * @return newly themed popup
     */
    private ContextMenu newMenu() {
        ContextMenu menu = new ContextMenu();
        theme.styleMenu(menu);
        return menu;
    }

    /**
     * Adds a themed action to the popup.
     *
     * @param menu     target popup
     * @param label    display label
     * @param enabled  availability
     * @param callback action invoked on click
     */
    private void action(ContextMenu menu, String label, boolean enabled, Runnable callback) {
        theme.addMenuItem(menu, label, "", enabled, theme.menuWidth(), callback);
    }

    /**
     * Opens a popup immediately below a trigger.
     *
     * @param menu   popup to show
     * @param anchor trigger widget
     */
    private void showBelow(ContextMenu menu, Widget anchor) {
        RectView bounds = anchor.layoutBounds();
        showMenu(menu, bounds.x(), bounds.bottom() + 2);
    }

    /**
     * Mounts a populated menu in the shared overlay.
     *
     * @param menu popup to show
     * @param x    horizontal position in root UI units
     * @param y    vertical position in root UI units
     * @return whether the popup has items and was opened
     */
    private boolean showMenu(ContextMenu menu, float x, float y) {
        if (menu.itemCount() == 0) return false;
        if (popup != null) popup.close();
        popup = menu;
        overlay.addOverlay(menu);
        overlay.applyQueuedMutations();
        menu.openAt(x, y);
        return true;
    }

    /**
     * Handles editing shortcuts while keyboard focus is in the Project pane.
     *
     * @param event routed key press
     */
    private void handleShortcut(KeyPressedEvent event) {
        if (event.phase() == EventPhase.CAPTURE || event.target() instanceof TextInput || event.isCancelled()) return;
        T item = selected;
        for (Widget target = event.target(); target != null && target != this; target = target.parent()) {
            if (target == folderTreeView) {
                item = folder;
                break;
            }
        }
        if (item == null) return;
        if (event.keyCode() == KeyCodes.F2 && (targetIsFolderTree(event) || selection.size() <= 1)
                && canRename(item)) {
            beginRename(item);
        } else if (event.keyCode() == KeyCodes.DELETE) {
            if (targetIsFolderTree(event)) {
                if (!canDelete(item)) return;
                delete(item);
            } else {
                if (!canDeleteSelection(selectedItems())) return;
                deleteSelected();
            }
        } else if ((event.keyCode() == KeyCodes.ENTER || event.keyCode() == KeyCodes.KEYPAD_ENTER)
                && selected != null && (model.isFolder(selected) || onOpen != null)) {
            activate(selected);
        } else {
            return;
        }
        event.cancel();
    }

    /**
     * Checks whether the application allows renaming an entry.
     *
     * @param item target entry
     * @return whether the rename action is available
     */
    private boolean canRename(T item) {
        return renameEnabled && edits != null && entries.containsKey(item)
                && editable.test(item) && edits.canRename(item);
    }

    /**
     * Checks whether the application allows deleting an entry.
     *
     * @param item target entry
     * @return whether the delete action is available
     */
    private boolean canDelete(T item) {
        return deleteEnabled && edits != null && entries.containsKey(item)
                && editable.test(item) && edits.canDelete(item);
    }

    /**
     * Checks whether all entries in a selection may be deleted together.
     */
    private boolean canDeleteSelection(List<T> items) {
        if (items.size() == 1) return canDelete(items.get(0));
        return deleteEnabled && edits != null && !items.isEmpty()
                && items.stream().allMatch(this::canDelete) && edits.canDeleteSelection(List.copyOf(items));
    }

    /**
     * Checks whether keyboard focus is inside the folder tree.
     */
    private boolean targetIsFolderTree(KeyPressedEvent event) {
        for (Widget target = event.target(); target != null && target != this; target = target.parent()) {
            if (target == folderTreeView) return true;
        }
        return false;
    }

    /**
     * Starts an inline edit in the tree or in the asset tile.
     *
     * @param item entry being renamed
     */
    private void beginRename(T item) {
        if (!canRename(item) || Objects.equals(renaming, item)) return;
        if (Objects.equals(folder, item)) {
            var context = uiContext();
            if (context != null) context.dispatcher().executeNextFrame(() -> {
                if (uiContext() == context && canRename(item) && Objects.equals(folder, item)) {
                    folderTreeView.startEditing(entries.get(item).row, EditorProjectPanel::styleProjectInput,
                            name -> commitRename(item, name));
                }
            });
        } else {
            renaming = item;
            rebuildItems();
        }
    }

    /**
     * Builds the rename input and focuses it after a popup action has finished.
     *
     * @param item  entry being edited
     * @param width field width in UI units
     * @return inline editor
     */
    private TextInput renameField(T item, float width) {
        TextInput input = new TextInput(model.label(item));
        styleProjectInput(input);
        input.layout(style -> style.size(width, 18));
        input.on(KeyPressedEvent.TYPE, event -> {
            if (!Objects.equals(renaming, item)) return;
            if (event.keyCode() == KeyCodes.ENTER || event.keyCode() == KeyCodes.KEYPAD_ENTER) {
                commitRename(item, input.text());
                if (uiContext() != null) uiContext().focusManager().requestFocus(this);
                event.cancel();
            } else if (event.keyCode() == KeyCodes.ESCAPE) {
                renaming = null;
                rebuildItems();
                if (uiContext() != null) uiContext().focusManager().requestFocus(this);
                event.cancel();
            }
        });
        input.on(FocusLostEvent.TYPE, event -> {
            if (Objects.equals(renaming, item)) commitRename(item, input.text());
        });
        var context = uiContext();
        if (context != null) context.dispatcher().executeNextFrame(() -> {
            if (input.uiContext() == context && Objects.equals(renaming, item)) {
                context.focusManager().requestFocus(input);
                input.selectAll();
            }
        });
        return input;
    }

    /**
     * Applies an inline edit and reprojects the model after the callback.
     *
     * @param item entry being renamed
     * @param text proposed display name
     */
    private void commitRename(T item, String text) {
        renaming = null;
        String name = text.strip();
        if (canRename(item) && !name.isEmpty() && !name.equals(model.label(item))) edits.rename(item, name);
        refresh();
    }

    /**
     * Deletes a model entry and refreshes the affected navigation and selection.
     *
     * @param item entry the application is asked to delete
     */
    private void delete(T item) {
        if (!canDelete(item)) return;
        edits.delete(item);
        refresh();
    }

    /**
     * Deletes the current asset selection when every entry permits deletion.
     */
    @AiDoc(summary = "Deletes the current selection using the configured edits after checking availability.")
    public void deleteSelected() {
        deleteItems(selectedItems());
    }

    /**
     * Deletes an approved snapshot through the single-entry or batch callback.
     *
     * @param items immutable list of entries to delete
     */
    private void deleteItems(List<T> items) {
        if (items.size() == 1) {
            delete(items.get(0));
            return;
        }
        if (!canDeleteSelection(items)) return;
        edits.deleteSelection(items);
        refresh();
    }

    /**
     * Releases the browser's currently open popup and tooltip.
     */
    @Override
    public void dispose() {
        if (popup != null) popup.close();
        if (assetTooltip != null) {
            hideAssetTooltip();
            overlay.removeOverlay(assetTooltip);
            assetTooltip = null;
        }
        super.dispose();
    }

    /**
     * Describes an application-owned asset tree. Each entry must occur only once.
     *
     * @param <T> stable entry type
     */
    public interface Model<T> {
        /**
         * Lists the top-level folders of the project.
         *
         * @return root folders, such as Assets and Packages
         */
        List<? extends T> roots();

        /**
         * Lists the direct contents of a folder.
         *
         * @param folder folder to enumerate
         * @return its direct assets and subfolders
         */
        List<? extends T> children(T folder);

        /**
         * Supplies the entry's display name independently of its identity.
         *
         * @param item folder or asset
         * @return non-null display name used for sorting and search
         */
        String label(T item);

        /**
         * Identifies entries that can be opened in the folder browser.
         *
         * @param item entry to inspect
         * @return whether the entry can contain children
         */
        boolean isFolder(T item);

        /**
         * Replaces the artwork used for an entry in the list and grid.
         *
         * @param item folder or asset
         * @return custom icon or thumbnail, or null for the standard icon
         */
        default UiIcon icon(T item) {
            return null;
        }
    }

    /**
     * Supplies optional model mutations for built-in Project actions.
     *
     * @param <T> stable entry type
     */
    public interface Edits<T> {
        /**
         * Applies item-specific permission checks for Rename.
         *
         * @param item entry considered for rename
         * @return whether rename is available
         */
        default boolean canRename(T item) {
            return false;
        }

        /**
         * Applies the submitted label to the model if it is valid.
         *
         * @param item  entry to rename
         * @param label proposed nonblank display name
         */
        default void rename(T item, String label) {
        }

        /**
         * Applies item-specific permission checks for Delete.
         *
         * @param item entry considered for removal
         * @return whether deletion is available
         */
        default boolean canDelete(T item) {
            return false;
        }

        /**
         * Removes an entry from the application model.
         *
         * @param item entry to remove
         */
        default void delete(T item) {
        }

        /**
         * Applies a group-level permission check for deleting the current selection.
         *
         * @param items selected entries
         * @return whether the complete selection may be deleted
         */
        @AiDoc(summary = "Checks whether the complete selected group may be removed.")
        @WikiMethod(summary = "<key:editor.kit.editor-project.can-delete-selection>")
        default boolean canDeleteSelection(List<T> items) {
            return items.stream().allMatch(this::canDelete);
        }

        /**
         * Removes a selection from the application model.
         *
         * <p>The default implementation calls {@link #delete(Object)} for every entry. Override
         * this method when the model can apply a group deletion as one operation.</p>
         *
         * @param items immutable snapshot of entries to remove
         */
        @AiDoc(summary = "Removes the selected group, with a default that calls delete for each entry.")
        @WikiMethod(summary = "<key:editor.kit.editor-project.delete-selection>")
        default void deleteSelection(List<T> items) {
            items.forEach(this::delete);
        }
    }

    /**
     * Handles native drops into this browser.
     *
     * @param <T> model folder type
     */
    public interface ExternalDrop<T> {
        /**
         * Checks whether a payload is supported by the destination folder.
         *
         * @param folder  currently open folder
         * @param payload candidate data
         * @return whether the drop is allowed in this folder
         */
        boolean accepts(T folder, DragPayload payload);

        /**
         * Applies an approved drop to the application model.
         *
         * @param folder  currently open folder
         * @param payload accepted data
         */
        void drop(T folder, DragPayload payload);
    }

    /**
     * Context passed to an application menu callback.
     *
     * @param folder current folder, or null if the project is empty
     * @param item   clicked folder or asset, or null on the background
     * @param <T>    model entry type
     */
    public record Target<T>(T folder, T item) {
    }

    /**
     * Internal index entry linking model objects to their presentation.
     *
     * @param parent   containing folder, or null for a root
     * @param row      tree row for a folder, or null for an asset
     * @param children ordered direct children, empty for an asset
     * @param <T>      model entry type
     */
    private record Entry<T>(T parent, TreeViewNode row, List<T> children) {
    }
}
