package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.dnd.*;
import dev.sixik.unigui.widgets.navigation.TreeViewNode;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Configurable drag-and-drop for a projected hierarchy. Drop rules delegate model mutations to the application.
 *
 * @param <T> application model item
 */
@AiDoc(summary = "Reparenting and drop callbacks for editor hierarchy rows.",
        purpose = "Provide a Moves adapter to validate and apply model moves. Use enabled(boolean) for a runtime toggle and enabledWhen for an additional mode condition. Register externalDrop to accept other payloads such as assets.",
        related = {"EditorHierarchy"})
@WikiPage(title = "HierarchyDrag", slug = "hierarchy-drag", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.hierarchy-drag.summary>", order = 80)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.hierarchy-drag.overview>", order = 10)
@WikiExample(title = "<key:editor.kit.hierarchy-drag.toggle.example>", code = """
        var drag = hierarchy.drag(modelMoves);
        drag.enabledWhen(() -> !locked);
        drag.enabled(false);
        drag.enabled(true);
        """)
@WikiLink(label = "EditorHierarchy", target = "page:editor-hierarchy")
public final class HierarchyDrag<T> {
    /**
     * ID of internal row drag payloads, also checked against the originating tree.
     */
    private static final String ROW_TYPE = "editorkit.hierarchy.row";
    /**
     * Fraction of a row reserved for insertion above and below it.
     */
    private static final float EDGE = 0.28f;
    /**
     * Tree used for row targeting and source validation.
     */
    private final EditorHierarchy<T> hierarchy;
    /**
     * Whether edits are allowed in the current editor state.
     */
    private final BooleanSupplier editable;
    /**
     * Model rules for internal moves.
     */
    private final Moves<T> moves;
    /**
     * Color of the line drawn between rows.
     */
    private final ColorView lineColor;
    /**
     * Color of the rectangle drawn on the parent row.
     */
    private final ColorView parentColor;
    /**
     * Hierarchy-owned drag sessions that can be cancelled from the feature switch.
     */
    private final Set<DragSession> activeDrags = new HashSet<>();
    /**
     * Manual switch for dragging rows and accepting drops.
     */
    private boolean enabled = true;
    /**
     * Additional mode condition for the feature.
     */
    private BooleanSupplier enabledWhen = () -> true;
    /**
     * Optional handler for external payloads.
     */
    private ExternalDrop<T> external;

    /**
     * Wires drag sources and drop events for this hierarchy. Install once per projection.
     *
     * @param hierarchy   projected tree
     * @param dropHost    widget containing the tree and its drop area
     * @param editable    current editing permission
     * @param moves       application move handler
     * @param lineColor   between-row indicator color
     * @param parentColor in-row indicator color
     */
    public HierarchyDrag(EditorHierarchy<T> hierarchy, Widget dropHost, BooleanSupplier editable, Moves<T> moves,
                         ColorView lineColor, ColorView parentColor) {
        this.hierarchy = Objects.requireNonNull(hierarchy, "hierarchy");
        this.editable = Objects.requireNonNull(editable, "editable");
        this.moves = Objects.requireNonNull(moves, "moves");
        this.lineColor = Objects.requireNonNull(lineColor, "lineColor");
        this.parentColor = Objects.requireNonNull(parentColor, "parentColor");
        hierarchy.addRowCreatedListener(row -> DragController.attach(row).dragged(row)
                .filter(event -> canDrag(hierarchy.item(row.node())))
                .threshold(4.0f).payload(() -> createPayload(row.node()))
                .onDragStart(session -> {
                    activeDrags.add(session);
                    if (!enabled()) session.cancel();
                })
                .onDragMove(session -> {
                    if (!enabled()) session.cancel();
                })
                .onDragEnd(end -> activeDrags.remove(end.session()))
                .ghost(DragGhost.text()));
        dropHost.on(DragOverEvent.TYPE, this::over);
        dropHost.on(DragDropEvent.TYPE, this::drop);
        dropHost.on(DragLeaveEvent.TYPE, event -> event.session().clearIndicator());
    }

    /**
     * Returns whether this binding currently permits drag-and-drop.
     *
     * @return whether the manual switch, mode condition and hierarchy edit gate all allow it
     */
    @WikiMethod(order = 11, summary = "<key:editor.kit.hierarchy-drag.enabled>")
    @WikiReturn("<key:editor.kit.hierarchy-drag.enabled.return>")
    @AiDoc(order = 11, summary = "Returns whether the switch, mode condition and hierarchy edit gate allow dragging.")
    public boolean enabled() {
        return enabled && enabledWhen.getAsBoolean() && editable.getAsBoolean();
    }

    /**
     * Enables or disables row drags and incoming drops without reinstalling the binding.
     * Disabling cancels active row drags from this hierarchy.
     *
     * @param enabled whether drag-and-drop is enabled by the caller
     * @return this binding for further configuration
     */
    @WikiMethod(order = 12, summary = "<key:editor.kit.hierarchy-drag.toggle>")
    @WikiReturn("<key:editor.kit.hierarchy-drag.return.self>")
    @AiDoc(order = 12, summary = "Toggles drag-and-drop independently of Active, cancelling active row drags when disabled.")
    public HierarchyDrag<T> enabled(
            @WikiParameter(name = "enabled", description = "<key:editor.kit.hierarchy-drag.toggle.value>")
            boolean enabled) {
        this.enabled = enabled;
        if (!enabled) cancelActiveDrags();
        return this;
    }

    /**
     * Adds a live permission check specific to drag-and-drop.
     * The condition is checked as gestures start, update and resolve their destination.
     *
     * @param condition returns true when drag-and-drop is allowed by the editor mode
     * @return this binding for further configuration
     * @throws NullPointerException if the condition is null
     */
    @WikiMethod(order = 13, summary = "<key:editor.kit.hierarchy-drag.condition>")
    @WikiReturn("<key:editor.kit.hierarchy-drag.return.self>")
    @AiDoc(order = 13, summary = "Adds a live drag-and-drop condition, independent of Active.")
    public HierarchyDrag<T> enabledWhen(
            @WikiParameter(name = "condition", description = "<key:editor.kit.hierarchy-drag.condition.value>")
            BooleanSupplier condition) {
        enabledWhen = Objects.requireNonNull(condition, "condition");
        if (!enabled()) cancelActiveDrags();
        return this;
    }

    /**
     * Cancels the current row drags, whose completion removes them from the set.
     */
    private void cancelActiveDrags() {
        for (DragSession session : List.copyOf(activeDrags)) session.cancel();
    }

    /**
     * Checks both hierarchy permission and the item's source rule.
     *
     * @param item candidate source item, or null for an invalid row
     * @return whether the item may be dragged currently
     */
    private boolean canDrag(T item) {
        return item != null && enabled() && moves.canDrag(item);
    }

    /**
     * Resolves a payload after the drag threshold, when permissions may have changed since the press.
     *
     * @param row pressed row
     * @return row's drag payload, or null when the row can no longer be dragged
     */
    private DragPayload createPayload(TreeViewNode row) {
        T item = hierarchy.item(row);
        return canDrag(item) && hierarchy.row(item) == row
                ? DragPayload.of(row.text(), ROW_TYPE, row.text(), row) : null;
    }

    /**
     * Registers drops originating in another panel.
     *
     * @param handler external payload handler, or null to disable
     */
    @WikiMethod(order = 10, summary = "Handles payloads dragged from outside the assigned hierarchy.")
    @AiDoc(order = 10, summary = "Handles payloads dragged from outside the assigned hierarchy.")
    public void externalDrop(ExternalDrop<T> handler) {
        external = handler;
    }

    /**
     * Looks up a local row payload for use by another panel.
     *
     * @param payload drag data
     * @return draggable item, or null if the row is no longer owned by this hierarchy or dragging is disabled
     */
    public T draggedItem(DragPayload payload) {
        T item = hierarchy.item(sourceRow(payload));
        return canDrag(item) ? item : null;
    }

    /**
     * Updates the drop indicator for an accepted destination.
     *
     * @param event drag probing this drop host
     */
    private void over(DragOverEvent event) {
        if (event.phase() == EventPhase.CAPTURE) return;
        Target<T> target = resolve(event.session());
        if (target == null) return;
        RectView bounds = hierarchy.tree().layoutBounds();
        event.session().showIndicator(bounds.x() + 2.0f, target.y, Math.max(0.0f, bounds.width() - 4.0f),
                target.height, target.inside ? parentColor : lineColor);
        event.accept(event.currentTarget());
    }

    /**
     * Applies the model change at the final pointer position.
     *
     * @param event release at an accepted drag destination
     */
    private void drop(DragDropEvent event) {
        if (event.phase() == EventPhase.CAPTURE) return;
        Target<T> target = resolve(event.session());
        if (target == null) return;
        if (target.source == null) external.drop(event.payload(), target.drop);
        else moves.move(target.source, target.drop);
        event.cancel();
    }

    /**
     * Resolves the pointer position to a safe model insertion.
     *
     * @param session active drag and pointer position
     * @return approved destination and overlay geometry, or null when rejected
     */
    private Target<T> resolve(DragSession session) {
        if (!enabled()) return null;
        DragPayload payload = session.payload();
        TreeViewNode sourceRow = sourceRow(payload);
        T source = hierarchy.item(sourceRow);
        if (source == null && external == null || source != null && !moves.canDrag(source)) return null;

        float pointerY = session.pointerY();
        List<TreeViewNode> rows = hierarchy.tree().visibleNodes();
        float endY = hierarchy.tree().layoutBounds().y() + 4.0f;
        for (TreeViewNode node : rows) {
            if (node.rowButton() == null) continue;
            RectView bounds = node.rowButton().layoutBounds();
            endY = bounds.y() + bounds.height();
            if (pointerY < bounds.y() || pointerY > endY) continue;
            if (sourceRow != null && node.isAncestor(sourceRow)) return null;
            T item = hierarchy.item(node);
            float relativeY = pointerY - bounds.y();
            if (item != null && relativeY < bounds.height() * EDGE) {
                return approve(payload, source, new Drop<>(hierarchy.item(node.parent()), item, false),
                        bounds.y() - 1.0f, 2.0f, false);
            }
            if (item != null && relativeY > bounds.height() * (1.0f - EDGE)) {
                return approve(payload, source, new Drop<>(hierarchy.item(node.parent()), item, true),
                        endY - 1.0f, 2.0f, false);
            }
            return approve(payload, source, new Drop<>(item, null, false), bounds.y() + 1.0f,
                    Math.max(0.0f, bounds.height() - 2.0f), true);
        }
        return approve(payload, source, new Drop<>(null, null, false), endY - 1.0f, 2.0f, false);
    }

    /**
     * Applies the current model rules to a tentative drop.
     *
     * @param payload     active drag data
     * @param source      local item or null for an external payload
     * @param destination requested model destination
     * @param y           indicator top in root UI units
     * @param height      indicator height in UI units
     * @param inside      whether the indicator highlights a parent
     * @return accepted target, or null
     */
    private Target<T> approve(DragPayload payload, T source, Drop<T> destination, float y, float height, boolean inside) {
        boolean allowed = source == null ? external.accepts(payload, destination) : moves.canMove(source, destination);
        return allowed ? new Target<>(destination, source, y, height, inside) : null;
    }

    /**
     * Validates that this tree still owns the dragged row.
     *
     * @param payload candidate row payload
     * @return owned row in the current projection, or null
     */
    private TreeViewNode sourceRow(DragPayload payload) {
        if (payload == null || !ROW_TYPE.equals(payload.type())) return null;
        TreeViewNode row = payload.data(TreeViewNode.class);
        T item = hierarchy.item(row);
        return item != null && row.owner() == hierarchy.tree() && hierarchy.row(item) == row ? row : null;
    }

    /**
     * Applies model-specific rules to internal drags.
     *
     * @param <T> application model item
     */
    public interface Moves<T> {
        /**
         * Checks a potential drag source.
         *
         * @param source candidate to drag
         * @return whether a drag can start from this item
         */
        default boolean canDrag(T source) {
            return true;
        }

        /**
         * Checks a potential destination for a local item.
         *
         * @param source      dragged item
         * @param destination resolved parent and sibling
         * @return whether this destination accepts the item
         */
        default boolean canMove(T source, Drop<T> destination) {
            return true;
        }

        /**
         * Moves the item. Refresh the projection after changing the model.
         *
         * @param source      dragged item
         * @param destination approved destination
         */
        void move(T source, Drop<T> destination);
    }

    /**
     * Handles payloads from outside this hierarchy, such as assets.
     *
     * @param <T> application model item
     */
    public interface ExternalDrop<T> {
        /**
         * Checks whether an external payload can be placed here.
         *
         * @param payload     external drag data
         * @param destination resolved parent and sibling
         * @return whether the handler accepts this drop
         */
        boolean accepts(DragPayload payload, Drop<T> destination);

        /**
         * Applies an accepted external drop to the model.
         *
         * @param payload     accepted external drag data
         * @param destination approved destination
         */
        void drop(DragPayload payload, Drop<T> destination);
    }

    /**
     * Describes an insertion into the model tree.
     *
     * @param parent  destination parent, or null for the root list
     * @param sibling destination sibling, or null to append to the destination
     * @param after   whether to insert after the sibling, ignored when appending
     * @param <T>     application model item
     */
    public record Drop<T>(T parent, T sibling, boolean after) {
    }

    /**
     * Combines the accepted destination with its indicator geometry.
     *
     * @param drop   approved model destination
     * @param source dragged model item, or null for external payloads
     * @param y      indicator top in root UI units
     * @param height indicator height in UI units
     * @param inside whether to draw the parent highlight
     * @param <T>    application model item
     */
    private record Target<T>(Drop<T> drop, T source, float y, float height, boolean inside) {
    }
}
