package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.PointerExitedEvent;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.Overflow;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.TreeDisclosureStyle;
import dev.sixik.unigui.api.style.TreeRowStyle;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.interaction.TextInput;
import dev.sixik.unigui.widgets.navigation.TreeView;
import dev.sixik.unigui.widgets.navigation.TreeViewNode;

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * The standard Unity-style toolbar, scroll host and Active column for an editor hierarchy.
 *
 * @param <T> application model item
 */
final class HierarchyPane<T> extends LinearBox {
    /**
     * Primary and secondary row selection fill.
     */
    static final ColorView SELECTION = MutableColor.fromArgb(0xFF2C5D88);
    /**
     * Normal row and search text.
     */
    private static final ColorView TEXT = MutableColor.fromArgb(0xFFDCDCDC);
    /**
     * Inactive eye, disclosure glyph and scroll thumb.
     */
    private static final ColorView MUTED = MutableColor.fromArgb(0xFF888888);
    /**
     * Width of the eye hit area in UI units.
     */
    private static final float GUTTER_WIDTH = 16.0f;
    /**
     * Editor row height and vertical wheel step in UI units.
     */
    private static final float ROW_HEIGHT = 18.0f;
    /**
     * Color of a drop insertion line.
     */
    private static final ColorView DROP_LINE = MutableColor.rgba(0.24f, 0.51f, 0.97f, 1.0f);
    /**
     * Translucent highlight for a drop into a parent.
     */
    private static final ColorView DROP_PARENT = MutableColor.rgba(0.24f, 0.51f, 0.97f, 0.35f);

    /**
     * Projection and selection shared with the editor.
     */
    private final EditorHierarchy<T> hierarchy;
    /**
     * Actions placed before the search input.
     */
    private final HBox actions = new HBox();
    /**
     * Search input bound to the projection filter.
     */
    private final TextInput search = new TextInput("");
    /**
     * Scrollable content that handles gutter input, context menus and drops.
     */
    private final HBox content = new HBox();
    /**
     * Gate read when an eye is clicked or a drag is processed.
     */
    BooleanSupplier editable = () -> true;
    /**
     * Optional model-specific context menu.
     */
    BiConsumer<PointerPressedEvent, T> contextMenu;
    /**
     * Reads the model's Active state, or null for a hierarchy without an eye column.
     */
    private Predicate<T> readActive;
    /**
     * Applies Active state to the model.
     */
    private BiConsumer<T, Boolean> writeActive;
    /**
     * Row revealed by hovering in the eye column.
     */
    private TreeView.TreeRowButton eyeHover;

    /**
     * Assembles and wires the panel around the existing hierarchy tree.
     *
     * @param hierarchy editor projection
     * @param query     initial text used to filter the projection
     */
    HierarchyPane(EditorHierarchy<T> hierarchy, String query) {
        super(Orientation.VERTICAL);
        this.hierarchy = hierarchy;
        spacing(0);
        layout(style -> style.sizePercent(100, 100).flexGrow(1).flexShrink(1));

        HBox toolbar = new HBox();
        toolbar.layout(style -> style.widthPercent(100).height(24).padding(4, 2).alignItems(Align.CENTER)
                .flexGrow(0).flexShrink(0));
        actions.spacing(4);
        actions.layout(style -> style.padding(0, 0, 4, 0).alignItems(Align.CENTER).flexShrink(0));
        actions.visibility(Visibility.COLLAPSED);
        toolbar.addChild(actions);
        search.themeEnabled(false).backgroundVisible(true).borderVisible(true).borderWidth(1).radius(2);
        search.background().setArgb(0xFF2A2A2A);
        search.borderColor().setArgb(0xFF202020);
        search.textColor().set(TEXT);
        search.textPaddingX(4);
        search.placeholder("Search...").text(query);
        search.layout(style -> style.height(20).flexGrow(1));
        search.onTextChanged(event -> hierarchy.filter(event.newText()));
        toolbar.addChild(search);
        addChild(toolbar);
        addChild(EditorTheme.unity().separator());

        TreeView tree = hierarchy.tree();
        tree.layout(style -> style.widthPercent(100).flexGrow(0).flexShrink(0));
        content.spacing(0);
        content.layout(style -> style.widthPercent(100).minHeightPercent(100).flexGrow(0).flexShrink(0));
        content.addChild(tree);
        content.on(PointerMovedEvent.TYPE, event -> {
            if (event.phase() == EventPhase.CAPTURE) return;
            setEyeHover(readActive != null && inGutter(event.rootX()) ? rowAt(event.rootY()) : null);
        });
        content.on(PointerExitedEvent.TYPE, event -> clearEyeHover());
        content.on(PointerPressedEvent.TYPE, this::pointerPressed);

        ScrollView scroll = new ScrollView(content);
        scroll.overlayScrollBars(false);
        scroll.scrollStep(ROW_HEIGHT);
        scroll.scrollbarGap(2);
        scroll.scrollbarTrackColor().setArgb(0xFF222222);
        scroll.scrollbarThumbColor().set(MUTED);
        scroll.verticalScrollBar().thumbHoverColor().set(TEXT);
        scroll.horizontalScrollBar().thumbHoverColor().set(TEXT);
        scroll.layout(style -> style.sizePercent(100, 100).flexGrow(1).flexShrink(1)
                .overflowX(Overflow.AUTO).overflowY(Overflow.AUTO));
        addChild(scroll);
    }

    /**
     * Applies the Unity row appearance independently of the surrounding panel.
     *
     * @param tree hierarchy tree widget
     */
    static void styleTree(TreeView tree) {
        tree.style(style -> style
                .put(StyleKeys.TREE_ROW_HEIGHT, ROW_HEIGHT)
                .put(StyleKeys.TREE_ROW_STYLE, TreeRowStyle.FULL_WIDTH)
                .put(StyleKeys.TREE_DISCLOSURE_STYLE, TreeDisclosureStyle.TRIANGLE)
                .put(StyleKeys.TREE_ROW_RADIUS, 0.0f)
                .put(StyleKeys.TREE_ROW_INSET_X, 0.0f)
                .put(StyleKeys.TREE_ROW_INSET_Y, 0.0f)
                .put(StyleKeys.TREE_INDENT_WIDTH, 14.0f)
                .put(StyleKeys.TREE_SELECTED_COLOR, SELECTION)
                .put(StyleKeys.TREE_HOVER_COLOR, MutableColor.fromArgb(0xFF484848))
                .put(StyleKeys.TREE_TEXT_COLOR, TEXT)
                .put(StyleKeys.TREE_SELECTED_TEXT_COLOR, MutableColor.fromArgb(0xFFECECEC))
                .put(StyleKeys.TREE_DISABLED_TEXT_COLOR, MUTED)
                .put(StyleKeys.TREE_DISCLOSURE_COLOR, MUTED)
                .put(StyleKeys.TREE_ICON_COLOR, TEXT));
    }

    /**
     * Mounts an application action beside search.
     *
     * @param widget button or custom toolbar control
     */
    void addToolbarWidget(Widget widget) {
        actions.visible(true);
        actions.addChild(widget);
    }

    /**
     * Synchronizes the displayed search text after a programmatic filter change.
     *
     * @param text filter text
     */
    void searchText(String text) {
        if (!search.text().equals(text)) search.text(text);
    }

    /**
     * Enables the eye gutter and binds it to model state.
     *
     * @param readActive  reads each item's current state
     * @param writeActive changes an item's state
     */
    void activeState(Predicate<T> readActive, BiConsumer<T, Boolean> writeActive) {
        Objects.requireNonNull(readActive, "readActive");
        this.writeActive = Objects.requireNonNull(writeActive, "writeActive");
        this.readActive = readActive;
        content.layout(style -> style.padding(GUTTER_WIDTH, 0, 0, 0));
    }

    /**
     * Installs drag-and-drop behavior on the standard drop host.
     *
     * @param moves model-specific mutation callback
     * @return installed drag binding
     */
    HierarchyDrag<T> drag(HierarchyDrag.Moves<T> moves) {
        return new HierarchyDrag<>(hierarchy, content, () -> editable.getAsBoolean(), moves, DROP_LINE, DROP_PARENT);
    }

    /**
     * Handles an eye click or invokes the configured context menu.
     *
     * @param event pointer press in the scrollable content
     */
    private void pointerPressed(PointerPressedEvent event) {
        if (event.phase() == EventPhase.CAPTURE || event.isCancelled()) return;
        if (event.button() == PointerButton.SECONDARY && contextMenu != null) {
            TreeView.TreeRowButton row = rowAt(event.rootY());
            contextMenu.accept(event, row == null ? null : hierarchy.item(row.node()));
        } else if (event.button() == PointerButton.PRIMARY && readActive != null && inGutter(event.rootX())) {
            TreeView.TreeRowButton row = rowAt(event.rootY());
            T item = row == null ? null : hierarchy.item(row.node());
            if (item == null || !editable.getAsBoolean()) return;
            event.cancel();
            setEyeHover(row);
            row.invalidate(InvalidationFlags.VISUAL);
            writeActive.accept(item, !readActive.test(item));
        }
    }

    /**
     * Tests whether an X coordinate falls inside the eye column.
     *
     * @param x pointer in root UI units
     * @return whether the pointer is over the gutter
     */
    private boolean inGutter(float x) {
        float treeX = hierarchy.tree().layoutBounds().x();
        return x >= treeX - GUTTER_WIDTH && x < treeX;
    }

    /**
     * Resolves a row at the pointer's height, including the synthetic root.
     *
     * @param y pointer in root UI units
     * @return hit row or null over empty space
     */
    private TreeView.TreeRowButton rowAt(float y) {
        for (TreeViewNode node : hierarchy.tree().visibleNodes()) {
            if (node.rowButton() instanceof TreeView.TreeRowButton row) {
                RectView bounds = row.layoutBounds();
                if (y >= bounds.y() && y < bounds.y() + bounds.height()) return row;
            }
        }
        return null;
    }

    /**
     * Drops the hover reference when the pointer leaves the column or the rows are rebuilt.
     */
    void clearEyeHover() {
        setEyeHover(null);
    }

    /**
     * Invalidates the previous and next eye when the hovered row changes.
     *
     * @param row hovered row, or null outside the gutter
     */
    private void setEyeHover(TreeView.TreeRowButton row) {
        if (eyeHover == row) return;
        if (eyeHover != null) eyeHover.invalidate(InvalidationFlags.VISUAL);
        eyeHover = row;
        if (row != null) row.invalidate(InvalidationFlags.VISUAL);
    }

    /**
     * Draws the Active eye in the gutter. Inactive rows always display their muted eye.
     *
     * @param draw rendering scope for the associated row
     * @param item model item represented by the row
     * @param row  row the eye is aligned with
     */
    void renderEye(DrawScope draw, T item, TreeView.TreeRowButton row) {
        if (readActive == null) return;
        boolean active = readActive.test(item);
        if (active && !row.hovered() && eyeHover != row) return;
        RectView bounds = row.layoutBounds();
        float centerX = bounds.x() - GUTTER_WIDTH * 0.5f;
        float centerY = bounds.y() + bounds.height() * 0.5f;
        ColorView color = active ? TEXT : MUTED;
        draw.circleStroke(centerX - 4.5f, centerY - 2.5f, 9, 5, color, 1);
        draw.circleFilled(centerX - 1.5f, centerY - 1.5f, 3, 3, color);
    }
}
