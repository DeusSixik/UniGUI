package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.widgets.docking.DockLayoutSnapshot;
import dev.sixik.unigui.widgets.docking.DockNode;
import dev.sixik.unigui.widgets.docking.DockSplitOrientation;

import java.util.List;

/**
 * Builder for the common editor layout with sidebars, a central tab strip, and a lower tab strip.
 */
@AiDoc(summary = "Builder for reusable docking presets.",
        purpose = "Describe a layout using the exact pane IDs registered with EditorShell. center, left, right and bottom take pane IDs in tab order. Split shares are fractions of the corresponding region. Pass build() to a shell preset and use the docking manager's snapshot when persisting the user's current arrangement.",
        related = {"EditorShell", "EditorWorkspace"})
@WikiPage(title = "EditorLayout", slug = "editor-layout", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.editor-layout.summary>", order = 20)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.editor-layout.overview>", order = 10)
@WikiLink(label = "EditorShell", target = "page:editor-shell")
@WikiLink(label = "EditorWorkspace", target = "page:editor-workspace")
public final class EditorLayout {
    /**
     * Central pane IDs in tab order.
     */
    private List<String> center = List.of();
    /**
     * Upper left sidebar pane IDs.
     */
    private List<String> left = List.of();
    /**
     * Optional lower left sidebar pane IDs.
     */
    private List<String> leftLower = List.of();
    /**
     * Right sidebar pane IDs.
     */
    private List<String> right = List.of();
    /**
     * Lower central pane IDs.
     */
    private List<String> bottom = List.of();
    /**
     * Upper left fraction of sidebar height.
     */
    private float leftUpperShare = 0.55f;
    /**
     * Left fraction of workspace width.
     */
    private float leftShare = 0.2f;
    /**
     * Right fraction of the width remaining after the left column.
     */
    private float rightShare = 0.25f;
    /**
     * Lower fraction of the center column height.
     */
    private float bottomShare = 0.3f;
    /**
     * Selected pane ID, or empty to select the first center pane.
     */
    private String active = "";

    /**
     * Creates a layout builder with no registered regions.
     */
    public EditorLayout() {
    }

    /**
     * Checks that the docking share can be represented.
     *
     * @param share split share
     * @return share passed through for normalization by the docking snapshot
     * @throws IllegalArgumentException if the share is non-finite
     */
    private static float requireFinite(float share) {
        if (!Float.isFinite(share)) throw new IllegalArgumentException("Layout share must be finite");
        return share;
    }

    /**
     * Builds the node for a tab strip.
     *
     * @param ids pane IDs in tab order
     * @return leaf selecting its first pane when present
     */
    private static DockLayoutSnapshot.Node leaf(List<String> ids) {
        return new DockLayoutSnapshot.Node(DockNode.Kind.LEAF, null, 1.0f, ids,
                ids.isEmpty() ? "" : ids.get(0), null, null);
    }

    /**
     * Builds a split with two child regions.
     *
     * @param orientation split direction
     * @param ratio       fraction occupied by the first branch
     * @param first       first branch
     * @param second      second branch
     * @return split node containing both branches
     */
    private static DockLayoutSnapshot.Node split(DockSplitOrientation orientation, float ratio,
                                                 DockLayoutSnapshot.Node first, DockLayoutSnapshot.Node second) {
        return new DockLayoutSnapshot.Node(DockNode.Kind.SPLIT, orientation, ratio, List.of(), "", first, second);
    }

    /**
     * Sets the center tab strip.
     *
     * @param ids central pane IDs in tab order
     * @return this builder
     */
    @WikiMethod(order = 10, summary = "Sets the central pane IDs in tab order.")
    @WikiReturn("this builder")
    @AiDoc(order = 10, summary = "Sets the central pane IDs in tab order.")
    public EditorLayout center(String... ids) {
        center = List.of(ids);
        return this;
    }

    /**
     * Sets the left sidebar.
     *
     * @param share fraction of workspace width occupied by the left sidebar
     * @param ids   upper left pane IDs in tab order
     * @return this builder
     */
    public EditorLayout left(float share, String... ids) {
        leftShare = requireFinite(share);
        left = List.of(ids);
        return this;
    }

    /**
     * Divides the left sidebar into upper and lower tab strips.
     *
     * @param upperShare fraction of the left sidebar height occupied by its upper panes
     * @param ids        lower left pane IDs in tab order
     * @return this builder
     */
    public EditorLayout leftLower(float upperShare, String... ids) {
        leftUpperShare = requireFinite(upperShare);
        leftLower = List.of(ids);
        return this;
    }

    /**
     * Sets the right sidebar.
     *
     * @param share fraction of the remaining width occupied by the right sidebar
     * @param ids   right pane IDs in tab order
     * @return this builder
     */
    public EditorLayout right(float share, String... ids) {
        rightShare = requireFinite(share);
        right = List.of(ids);
        return this;
    }

    /**
     * Sets the lower tab strip.
     *
     * @param share fraction of the center height occupied by the lower tabs
     * @param ids   bottom pane IDs in tab order
     * @return this builder
     */
    public EditorLayout bottom(float share, String... ids) {
        bottomShare = requireFinite(share);
        bottom = List.of(ids);
        return this;
    }

    /**
     * Sets the initial active panel.
     *
     * @param id selected pane ID, or null to select the first center pane
     * @return this builder
     */
    public EditorLayout active(String id) {
        active = id == null ? "" : id;
        return this;
    }

    /**
     * Captures the current arrangement.
     *
     * @return immutable docking snapshot independent of subsequent builder changes
     */
    @WikiMethod(order = 20, summary = "Builds an immutable snapshot of the pane layout.")
    @WikiReturn("the docking snapshot")
    @AiDoc(order = 20, summary = "Builds an immutable snapshot of the pane layout.")
    public DockLayoutSnapshot build() {
        DockLayoutSnapshot.Node core = leaf(center);
        if (!bottom.isEmpty()) {
            core = split(DockSplitOrientation.VERTICAL, EditorWorkspace.complement(bottomShare), core, leaf(bottom));
        }
        if (!right.isEmpty()) {
            core = split(DockSplitOrientation.HORIZONTAL, EditorWorkspace.complement(rightShare), core, leaf(right));
        }
        if (!left.isEmpty()) {
            DockLayoutSnapshot.Node column = leftLower.isEmpty() ? leaf(left)
                    : split(DockSplitOrientation.VERTICAL, leftUpperShare, leaf(left), leaf(leftLower));
            core = split(DockSplitOrientation.HORIZONTAL, leftShare, column, core);
        }
        String activeId = active.isEmpty() && !center.isEmpty() ? center.get(0) : active;
        return new DockLayoutSnapshot(core, activeId);
    }
}
