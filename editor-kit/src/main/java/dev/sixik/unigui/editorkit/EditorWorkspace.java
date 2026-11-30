package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.Overflow;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.docking.DockArea;
import dev.sixik.unigui.widgets.docking.DockLayoutSnapshot;
import dev.sixik.unigui.widgets.docking.DockPane;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Hosts the panes and overlay shared by an editor shell. A registered pane retains its widget when closed
 * or switched out by a layout.
 */
@AiDoc(summary = "Register, reopen and arrange retained docking panes.",
        purpose = "Use EditorWorkspace when building custom editor chrome around a DockingRoot and an OverlayLayer. Register each pane once with its fallback slot and share. Save snapshots through the dock manager and restore them against the registered pane IDs. EditorShell already wires a workspace for the standard editor layout.",
        related = {"EditorShell", "EditorLayout"})
@WikiPage(title = "EditorWorkspace", slug = "editor-workspace", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.editor-workspace.summary>", order = 40)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.editor-workspace.overview>", order = 10)
@WikiLink(label = "EditorShell", target = "page:editor-shell")
@WikiLink(label = "EditorLayout", target = "page:editor-layout")
public final class EditorWorkspace {
    /**
     * Gap between the dock area and either edge of the editor, in UI units.
     */
    private static final float GUTTER = 4.0f;
    /**
     * Docking widget that receives layout and pane operations.
     */
    private final DockingRoot dock;
    /**
     * Overlay hosting the editor and its floating widgets.
     */
    private final OverlayLayer overlay;
    /**
     * Pane descriptors in registration order.
     */
    private final Map<String, Placement> placements = new LinkedHashMap<>();
    /**
     * Registered pane widgets used when restoring a layout.
     */
    private final Map<String, DockPane> panes = new LinkedHashMap<>();

    /**
     * Prepares a dock and overlay for the editor.
     *
     * @param dock    dock to manage
     * @param overlay editor overlay used when assembling the workspace
     */
    public EditorWorkspace(DockingRoot dock, OverlayLayer overlay) {
        this.dock = Objects.requireNonNull(dock, "dock");
        this.overlay = Objects.requireNonNull(overlay, "overlay");
        dock.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f));
    }

    /**
     * Subtracts a decimal split share from 1, avoiding a second float rounding after conversion.
     *
     * @param share fraction occupied by the second branch
     * @return fraction occupied by the first branch
     */
    static float complement(float share) {
        return BigDecimal.ONE.subtract(new BigDecimal(Float.toString(share))).floatValue();
    }

    /**
     * Registers a pane for use by layouts and the Window menu.
     *
     * @param pane  pane instance whose content will be retained
     * @param slot  preferred region
     * @param share preferred share of its split, clamped to [0.05, 0.95] on open
     * @throws IllegalArgumentException if the pane ID is already registered or the share is non-finite
     */
    @WikiMethod(order = 10, summary = "Registers a pane with its default reopening region and split share.")
    @AiDoc(order = 10, summary = "Registers a pane with its default reopening region and split share.")
    public void register(DockPane pane, Slot slot, float share) {
        Objects.requireNonNull(slot, "slot");
        if (!Float.isFinite(share)) throw new IllegalArgumentException("Pane share must be finite");
        if (panes.putIfAbsent(pane.id(), pane) != null) {
            throw new IllegalArgumentException("Duplicate panel id: " + pane.id());
        }
        placements.put(pane.id(), new Placement(slot, share));
    }

    /**
     * Replaces the docking layout after validating all referenced pane IDs.
     *
     * @param snapshot saved or preset layout
     * @throws IllegalArgumentException if a referenced pane is unknown
     */
    @WikiMethod(order = 20, summary = "Applies a snapshot using the registered panes.")
    @AiDoc(order = 20, summary = "Applies a snapshot using the registered panes.")
    public void restore(DockLayoutSnapshot snapshot) {
        validate(snapshot.root());
        dock.restoreLayout(snapshot, panes);
    }

    /**
     * Checks whether the dock currently hosts a pane.
     *
     * @param id pane ID
     * @return whether the pane is open
     */
    public boolean isOpen(String id) {
        return dock.findPane(id) != null;
    }

    /**
     * Opens a pane in its registered region or selects its existing tab.
     *
     * @param id registered pane ID
     * @throws IllegalArgumentException if the pane is unknown
     */
    public void open(String id) {
        Placement placement = placements.get(id);
        if (placement == null) throw new IllegalArgumentException("Unknown panel '" + id + "'");
        if (!isOpen(id)) {
            DockPane pane = panes.get(id);
            String sibling = firstOpen(placement.slot);
            String anchor = firstOpen(Slot.CENTER);
            if (anchor == null) anchor = firstOpen(null);
            if (sibling != null) {
                dock.tabPane(sibling, pane);
            } else if (anchor == null) {
                dock.addPane(pane);
            } else {
                float share = Math.max(0.05f, Math.min(0.95f, placement.share));
                switch (placement.slot) {
                    case LEFT -> dock.splitPane(anchor, DockArea.LEFT, pane, share);
                    case RIGHT -> dock.splitPane(anchor, DockArea.RIGHT, pane, complement(share));
                    case BOTTOM -> dock.splitPane(anchor, DockArea.BOTTOM, pane, complement(share));
                    case CENTER -> dock.tabPane(anchor, pane);
                }
            }
        }
        dock.selectPane(id);
    }

    /**
     * Closes an open pane whose descriptor allows closing.
     *
     * @param id pane ID
     */
    public void close(String id) {
        DockPane pane = panes.get(id);
        if (pane != null && pane.closable() && isOpen(id)) dock.manager().closePane(id);
    }

    /**
     * Installs the workspace into an editor root. Call once after configuring the dock and overlay.
     *
     * @param viewport  root receiving the workspace
     * @param color     editor backdrop
     * @param menuBar   menu bar widget
     * @param separator divider before the toolbar, used when the toolbar is present
     * @param toolbar   optional toolbar
     * @param statusBar optional status bar
     */
    public void assemble(StackPanel viewport, ColorView color, Widget menuBar, Widget separator,
                         Widget toolbar, Widget statusBar) {
        viewport.layout(style -> style.sizePercent(100.0f, 100.0f).overflow(Overflow.HIDDEN));
        Box background = new Box();
        background.themeEnabled(false);
        background.backgroundVisible(true);
        background.background().set(color);
        background.borderVisible(false);
        background.layout(style -> style.sizePercent(100.0f, 100.0f));
        viewport.addChild(background);

        overlay.layout(style -> style.sizePercent(100.0f, 100.0f));
        VBox column = new VBox();
        column.spacing(0.0f);
        column.layout(style -> style.sizePercent(100.0f, 100.0f));
        column.addChild(menuBar);
        if (toolbar != null) {
            column.addChild(separator);
            column.addChild(toolbar);
        }
        HBox gutter = new HBox();
        gutter.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f).minHeight(0.0f)
                .padding(GUTTER, 0.0f, GUTTER, 0.0f));
        gutter.addChild(dock);
        gutter.applyQueuedMutations();
        column.addChild(gutter);
        if (statusBar != null) column.addChild(statusBar);
        column.applyQueuedMutations();
        overlay.content(column);
        overlay.applyQueuedMutations();
        viewport.addChild(overlay);
        viewport.applyQueuedMutations();
    }

    /**
     * Finds an anchor for reopening a pane.
     *
     * @param slot region to find, or null to search all regions
     * @return first open pane ID in registration order, or null
     */
    private String firstOpen(Slot slot) {
        for (var entry : placements.entrySet()) {
            if ((slot == null || entry.getValue().slot == slot) && isOpen(entry.getKey())) return entry.getKey();
        }
        return null;
    }

    /**
     * Validates both branches of a saved docking tree.
     *
     * @param node snapshot node to validate, or null for a missing branch
     * @throws IllegalArgumentException if any referenced pane is unknown
     */
    private void validate(DockLayoutSnapshot.Node node) {
        if (node == null) return;
        for (String id : node.paneIds()) {
            if (!panes.containsKey(id))
                throw new IllegalArgumentException("Layout refers to unknown panel '" + id + "'");
        }
        validate(node.first());
        validate(node.second());
    }

    /**
     * Preferred region when reopening a pane.
     */
    public enum Slot {
        /**
         * Central documents and viewports.
         */
        CENTER,
        /**
         * Left sidebar.
         */
        LEFT,
        /**
         * Right sidebar.
         */
        RIGHT,
        /**
         * Lower tools and status panels.
         */
        BOTTOM
    }

    /**
     * Describes how to place a pane when it is reopened.
     *
     * @param slot  preferred reopening region
     * @param share fraction of the split occupied by the reopened pane
     */
    private record Placement(Slot slot, float share) {
    }
}
