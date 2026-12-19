package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.text.TextOverflowMode;
import dev.sixik.unigui.api.widget.CheckboxState;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.CanvasWidget;
import dev.sixik.unigui.widgets.dnd.DragController;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Checkbox;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * A Unity-style inspector component with a configurable header and property body.
 * Add it directly to an {@link EditorInspector} to enable native header dragging and order callbacks.
 */
@AiDoc(summary = "Inspector component with foldout, optional activation checkbox, icon, header tools and native reordering.",
        purpose = "Configure collapsible, expanded, toggleable, toggleEditable and pinned independently. Mount through EditorInspector.component or customSection. Append controls to the right of the title with headerWidget or headerButton.",
        criticalRules = {"Pinned components and plain inspector sections bound the ranges that can be reordered.",
                "Use activeState to show mixed or model-driven values silently. The activation callback receives checkbox edits."},
        examples = @AiDoc.Example(title = "Pin a component and add a header action", code = InspectorComponent.EXAMPLE),
        related = {"EditorInspector", "EditorTheme", "ReorderController"})
@WikiPage(title = "InspectorComponent", slug = "inspector-component", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.inspector-component.summary>", order = 65)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.inspector-component.overview>", order = 10)
@WikiExample(title = "<key:editor.kit.inspector-component.example>", code = InspectorComponent.EXAMPLE)
@WikiLink(label = "EditorInspector", target = "page:editor-inspector")
public class InspectorComponent extends LinearBox {
    /**
     * Builder example showing a pinned component and a configurable header action.
     */
    static final String EXAMPLE = """
            var inspector = EditorInspector.<Object>builder()
                    .component("Transform", component -> component.pinned(true).toggleable(false),
                            body -> body.widget(() -> new Label("Local coordinates")))
                    .component("Mesh Renderer", component -> {
                        component.onActiveChanged(model::setRendererEnabled);
                        component.headerButton("Reset", model::resetRenderer);
                    }, body -> body.widget(() -> new Label("Mesh settings")))
                    .onComponentMoved(move -> saveOrder(move.component(), move.toIndex()))
                    .build();
            host.addChild(inspector.content());
            """;
    /**
     * Payload accepted by inspector component lists.
     */
    static final String DRAG_TYPE = "editor.inspector.component";
    /**
     * Height of the compact header in UI units.
     */
    private static final float HEADER_HEIGHT = 22;
    /**
     * Display title, also used by the drag preview.
     */
    private final String title;
    /**
     * Theme used for captions and header action buttons.
     */
    private final EditorTheme theme;
    /**
     * Surface that receives header clicks and native drags.
     */
    private final Box header = new Box();
    /**
     * Contains the optional component icon in front of the title.
     */
    private final Box iconHost = new Box();
    /**
     * Buttons and custom controls to the right of the title.
     */
    private final HBox actions = new HBox();
    /**
     * Optional activation toggle, including mixed state for multi-editing.
     */
    private final Checkbox activation = new Checkbox();
    /**
     * Container for the property widgets.
     */
    private final VBox body = new VBox();
    /**
     * Controller attached to the free part of the header.
     */
    private final DragController drag;
    /**
     * Inspector owning the component's current order.
     */
    private EditorInspector<?> inspector;
    /**
     * Whether pointer and keyboard foldout controls are available.
     */
    private boolean collapsible = true;
    /**
     * Whether the property body is currently open.
     */
    private boolean expanded = true;
    /**
     * Optional foldout trigger.
     */
    private final Button foldout = new Button() {
        /** {@inheritDoc} */
        @Override
        protected void renderButtonText(DrawScope draw) {
            var bounds = layoutBounds();
            float x = bounds.x() + bounds.width() * 0.5f;
            float y = bounds.y() + bounds.height() * 0.5f;

            draw.pathClear();
            if (expanded) {
                draw.pathLineTo(x - 3.5f, y - 2.5f);
                draw.pathLineTo(x + 3.5f, y - 2.5f);
                draw.pathLineTo(x, y + 2.5f);
            } else {
                draw.pathLineTo(x - 2.5f, y - 3.5f);
                draw.pathLineTo(x + 2.5f, y);
                draw.pathLineTo(x - 2.5f, y + 3.5f);
            }
            draw.pathFillConvex(textColor());
        }
    };
    /**
     * Whether the activation checkbox is displayed.
     */
    private boolean toggleable = true;
    /**
     * Whether the checkbox accepts edits when the inspector is editable.
     */
    private boolean toggleEditable = true;
    /**
     * Whether this component is fixed and divides adjacent reorder ranges.
     */
    private boolean pinned;
    /**
     * Pointer that pressed the free header, or -1.
     */
    private int headerPointer = -1;
    /**
     * Receives expansion changes.
     */
    private Consumer<Boolean> expandListener = expanded -> {
    };
    /**
     * Receives changes made through the activation control.
     */
    private Consumer<Boolean> activeListener = active -> {
    };

    /**
     * Creates a component using the default Unity editor theme.
     *
     * @param title visible component label
     */
    public InspectorComponent(String title) {
        this(title, EditorTheme.unity());
    }

    /**
     * Creates a component with themed captions, header and checkbox.
     *
     * @param title visible component label
     * @param theme editor appearance
     * @throws NullPointerException if the title or theme is null
     */
    public InspectorComponent(String title, EditorTheme theme) {
        super(Orientation.VERTICAL);
        this.title = Objects.requireNonNull(title, "title");
        this.theme = Objects.requireNonNull(theme, "theme");
        spacing(0);
        layout(style -> style.widthPercent(100).flexShrink(0));
        header.layout(style -> style.widthPercent(100).height(HEADER_HEIGHT).padding(8, 0, 6, 0).flexShrink(0));
        theme.styleInspectorHeader(header, activation);

        HBox row = new HBox();
        row.spacing(5);
        row.layout(style -> style.sizePercent(100, 100).alignItems(Align.CENTER));
        foldout.backgroundVisible(false).borderVisible(false);
        foldout.layout(style -> style.size(10, HEADER_HEIGHT).flexShrink(0));
        foldout.onClick(event -> expanded(!expanded));
        row.addChild(foldout);

        activation.layout(style -> style.size(14, HEADER_HEIGHT).flexShrink(0));
        activation.silentChecked(true);
        activation.onStateChanged(event -> {
            if (!toggleable || !activation.enabled()) {
                activation.silentState(event.oldState());
                return;
            }
            updateBody();
            activeListener.accept(event.newState() == CheckboxState.CHECKED);
        });
        row.addChild(activation);

        iconHost.visibility(Visibility.COLLAPSED);
        iconHost.layout(style -> style.size(14, 14).flexShrink(0));
        row.addChild(iconHost);

        var caption = theme.inspectorLabel(title, true).overflowMode(TextOverflowMode.ELLIPSIS);
        caption.backgroundVisible(false).borderVisible(false);
        caption.layout(style -> style.width(0).height(HEADER_HEIGHT).padding(0, 0).flexGrow(1));
        row.addChild(caption);
        actions.spacing(3);
        actions.layout(style -> style.height(HEADER_HEIGHT).alignItems(Align.CENTER).flexShrink(0));
        row.addChild(actions);
        header.addChild(row);

        drag = DragController.attach(header).dragged(this).lockGhostAxis(Orientation.VERTICAL)
                .payload(() -> DragPayload.of(title, DRAG_TYPE, title, this))
                .filter(event -> inspector != null && inspector.canDrag(this) && freeHeader(event.target()));
        header.on(PointerPressedEvent.TYPE, this::pressHeader);
        header.on(PointerReleasedEvent.TYPE, true, this::releaseHeader);

        body.spacing(3);
        body.layout(style -> style.widthPercent(100).padding(8, 4).flexShrink(0));
        addChild(header);
        addChild(body);
        addChild(theme.separator());
    }

    /**
     * Reads the component name.
     *
     * @return the header caption
     */
    public String title() {
        return title;
    }

    /**
     * Exposes the header for custom styling or positioning.
     *
     * @return header surface
     */
    public Box header() {
        return header;
    }

    /**
     * Exposes the component's body for custom property layouts.
     *
     * @return retained property container
     */
    public VBox contentHost() {
        return body;
    }

    /**
     * Adds any widget to the right of the component title.
     *
     * @param widget unattached header control
     * @return this component
     */
    @AiDoc(summary = "Appends a custom control after the component title and keeps it independent from folding and drag.")
    public InspectorComponent headerWidget(Widget widget) {
        actions.addChild(Objects.requireNonNull(widget, "widget"));
        return this;
    }

    /**
     * Adds a themed button to the right of the component title.
     *
     * @param label  visible action label
     * @param action callback invoked on click
     * @return created button for further configuration
     */
    @AiDoc(summary = "Appends a themed button on the right side of the component header.")
    public Button headerButton(String label, Runnable action) {
        Objects.requireNonNull(action, "action");
        Button button = theme.menuButton(label);
        button.onClick(event -> action.run());
        headerWidget(button);
        return button;
    }

    /**
     * Replaces the icon before the title.
     *
     * @param icon icon drawn in the header, or null to remove it
     * @return this component
     */
    public InspectorComponent icon(UiIcon icon) {
        if (icon == null || icon.isNone()) return iconWidget(null);
        CanvasWidget canvas = new CanvasWidget();
        canvas.layout(style -> style.sizePercent(100, 100));
        canvas.onDraw(context -> {
            var bounds = canvas.layoutBounds();
            icon.draw(new DrawScope(context, canvas.transform(), bounds),
                    bounds.x(), bounds.y(), bounds.width(), foldout.textColor());
        });
        return iconWidget(canvas);
    }

    /**
     * Replaces the standard icon with an application widget.
     *
     * @param widget unattached icon widget, or null to remove the icon
     * @return this component
     */
    public InspectorComponent iconWidget(Widget widget) {
        iconHost.clearChildren();
        iconHost.visibility(widget == null ? Visibility.COLLAPSED : Visibility.VISIBLE);
        if (widget != null) iconHost.addChild(widget);
        return this;
    }

    /**
     * Sets whether the foldout and free header can collapse the component.
     * Disabling the foldout opens the body.
     *
     * @param allowed whether collapsing is allowed
     * @return this component
     */
    @AiDoc(summary = "Enables the foldout or keeps the body permanently open.")
    public InspectorComponent collapsible(boolean allowed) {
        collapsible = allowed;
        foldout.visibility(allowed ? Visibility.VISIBLE : Visibility.COLLAPSED);
        if (!allowed) expanded(true);
        return this;
    }

    /**
     * Reads the current foldout state.
     *
     * @return whether the property body is open
     */
    public boolean expanded() {
        return expanded;
    }

    /**
     * Opens or closes the body while preserving the existing widgets and values.
     *
     * @param value desired state. A non-collapsible component stays open
     * @return this component
     */
    @AiDoc(summary = "Changes the foldout state while preserving the body widgets.")
    public InspectorComponent expanded(boolean value) {
        if ((!value && !collapsible) || value == expanded) return this;
        expanded = value;
        foldout.invalidate(InvalidationFlags.VISUAL);
        body.visibility(value ? Visibility.VISIBLE : Visibility.COLLAPSED);
        if (!value) clearBodyFocus();
        expandListener.accept(value);
        return this;
    }

    /**
     * Registers a callback for changes to the foldout.
     *
     * @param listener receives whether the body is open
     * @return this component
     */
    public InspectorComponent onExpandChanged(Consumer<Boolean> listener) {
        expandListener = Objects.requireNonNull(listener, "listener");
        return this;
    }

    /**
     * Controls whether the activation checkbox is displayed.
     *
     * @param visible true to show the checkbox
     * @return this component
     */
    @AiDoc(summary = "Shows or hides the header's activation checkbox.")
    public InspectorComponent toggleable(boolean visible) {
        toggleable = visible;
        activation.visibility(visible ? Visibility.VISIBLE : Visibility.COLLAPSED);
        return this;
    }

    /**
     * Controls checkbox editability while it remains visible.
     *
     * @param allowed whether the user can change activation when the inspector allows editing
     * @return this component
     */
    @AiDoc(summary = "Allows edits to the visible activation checkbox or makes it read-only.")
    public InspectorComponent toggleEditable(boolean allowed) {
        toggleEditable = allowed;
        updateEditing();
        return this;
    }

    /**
     * Exposes the optional header checkbox for styling.
     *
     * @return activation checkbox, or null while hidden
     */
    public Checkbox activeCheckbox() {
        return toggleable ? activation : null;
    }

    /**
     * Reads the body activity.
     *
     * @return whether the component body is active, including a mixed selection
     */
    public boolean active() {
        return activation.state() != CheckboxState.UNCHECKED;
    }

    /**
     * Sets the component activation from the model.
     *
     * @param value whether the body is active
     * @return this component
     */
    public InspectorComponent active(boolean value) {
        return activeState(value ? CheckboxState.CHECKED : CheckboxState.UNCHECKED);
    }

    /**
     * Updates activation from the model without calling the activation listener.
     *
     * @param state checked, unchecked or mixed. Mixed keeps the body editable
     * @return this component
     */
    @AiDoc(summary = "Updates the activation display silently, including mixed state.")
    public InspectorComponent activeState(CheckboxState state) {
        activation.silentState(Objects.requireNonNull(state, "state"));
        updateBody();
        return this;
    }

    /**
     * Registers a callback for checkbox edits.
     *
     * @param listener receives true when the component is switched on
     * @return this component
     */
    public InspectorComponent onActiveChanged(Consumer<Boolean> listener) {
        activeListener = Objects.requireNonNull(listener, "listener");
        return this;
    }

    /**
     * Checks whether the component is fixed in place.
     *
     * @return whether the component divides the reorderable list into separate ranges
     */
    public boolean pinned() {
        return pinned;
    }

    /**
     * Fixes the position of this component and blocks other components from crossing it.
     *
     * @param value true to pin the component
     * @return this component
     */
    @AiDoc(summary = "Fixes the component and prevents other components from moving across it.")
    public InspectorComponent pinned(boolean value) {
        pinned = value;
        if (value) cancelDrag();
        return this;
    }

    /**
     * Checks whether the adjacent visible component can exchange order with this one.
     *
     * @param direction -1 for up or 1 for down
     * @return whether an eligible neighbor exists in this component's reorder range
     */
    public boolean canMove(int direction) {
        return inspector != null && inspector.componentDestination(this, direction) >= 0;
    }

    /**
     * Moves the component by one visible position in its reorder range.
     *
     * @param direction -1 for up or 1 for down
     * @return whether the move was applied
     */
    public boolean move(int direction) {
        return inspector != null && inspector.moveComponent(this, direction);
    }

    /**
     * Connects order and activation permissions to the inspector.
     *
     * @param owner inspector receiving the component
     */
    void attach(EditorInspector<?> owner) {
        inspector = owner;
        updateEditing();
    }

    /**
     * Refreshes edit permissions and cancels any disallowed drag.
     */
    void updateEditing() {
        boolean allowed = inspector == null || inspector.componentEditing();
        activation.enabled(toggleEditable && allowed);
        updateBody();
        if (inspector != null && !inspector.componentReordering()) cancelDrag();
    }

    /**
     * Releases active drag state before disposing of the sections and their controls.
     */
    @Override
    public void dispose() {
        cancelDrag();
        inspector = null;
        super.dispose();
    }

    /**
     * Cancels the gesture and clears the click associated with it.
     */
    private void cancelDrag() {
        headerPointer = -1;
        drag.cancel();
    }

    /**
     * Applies the activation state and editor permissions to the property body.
     */
    private void updateBody() {
        boolean active = active();
        body.enabled(active && (inspector == null || inspector.componentEditing()));
        body.opacity(active ? 1 : 0.5f);
        if (!body.enabled()) clearBodyFocus();
    }

    /**
     * Clears focus within a body that has just been disabled or collapsed.
     */
    private void clearBodyFocus() {
        var context = uiContext();
        if (context == null) return;
        var focus = context.focusManager();
        for (Widget widget = focus.focusedWidget(); widget != null && widget != this; widget = widget.parent()) {
            if (widget == body) {
                focus.clearFocus();
                return;
            }
        }
    }

    /**
     * Tests whether a pointer came from the free header surface.
     *
     * @param target routed pointer target
     * @return whether the target is outside the header controls
     */
    private boolean freeHeader(Widget target) {
        for (Widget widget = target; widget != null && widget != header; widget = widget.parent()) {
            if (widget == activation || widget == foldout || widget == actions) return false;
        }
        return true;
    }

    /**
     * Remembers presses on the free header so a release alone cannot toggle it.
     *
     * @param event routed pointer press
     */
    private void pressHeader(PointerPressedEvent event) {
        if (event.phase() != EventPhase.CAPTURE && event.button() == PointerButton.PRIMARY && freeHeader(event.target())) {
            headerPointer = event.pointerId();
        }
    }

    /**
     * Toggles the foldout on a free-header click. A completed drag consumes the release.
     *
     * @param event routed pointer release
     */
    private void releaseHeader(PointerReleasedEvent event) {
        if (event.phase() == EventPhase.CAPTURE || event.button() != PointerButton.PRIMARY
                || event.pointerId() != headerPointer) return;
        headerPointer = -1;
        if (!event.isCancelled() && collapsible && freeHeader(event.target())
                && header.layoutBounds().contains(event.rootX(), event.rootY())) {
            expanded(!expanded);
            event.cancel();
        }
    }
}
