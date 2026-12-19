package dev.sixik.unigui.editorkit.scene;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.math.MutableVec2;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.api.scene.SceneNode;
import dev.sixik.unigui.api.utils.reactive.SignalSubscription;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.editorkit.EditorSelection;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.rendering.Scene3D;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Scene workspace with shared picking, transform handles and Undo/Redo. It owns the supplied
 * viewport and draws guides in a clipped screen overlay. All input and callbacks run on the UI thread.
 *
 * @param <T> scene node type inspected and selected by the editor
 */
@AiDoc(
        summary = "Reusable scene editor viewport with shared selection, transform gizmo input and screen-space guides.",
        purpose = "Connects Scene3D, EditorSelection and SceneTransformHistory so editor panels share picking and transforms.",
        useWhen = {"Building a 3D editor viewport with Move, Rotate and Scale tools.",
                "Keeping a fixed preview viewport independent from the interactive Scene view."},
        criticalRules = {"The Scene3D must be unattached when the editor viewport is constructed.",
                "Cancel a live drag before changing selection, visibility or UI context."},
        related = {"SceneTransformGizmo", "SceneTransformHistory", "EditorSelection", "Scene3D"},
        examples = @AiDoc.Example(title = "Share a scene between editor and preview", code = SceneEditorViewport.EXAMPLE))
@WikiPage(title = "SceneEditorViewport", slug = "scene-editor-viewport", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.scene-editor-viewport.summary>", order = 91)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.scene-editor-viewport.overview>", order = 10)
@WikiLink(label = "SceneTransformGizmo", target = "page:scene-transform-gizmo")
@WikiLink(label = "SceneTransformHistory", target = "page:scene-transform-history")
@WikiLink(label = "Scene3D", target = "page:scene-3d")
@WikiExample(title = "Share a scene between editor and preview", code = SceneEditorViewport.EXAMPLE)
public final class SceneEditorViewport<T extends SceneNode> extends Box {
    /**
     * Shared documentation example with an editable viewport and a second fixed camera.
     */
    static final String EXAMPLE = """
            EditorSelection<SceneNode> selection = new EditorSelection<>();
            EditorHistory history = new EditorHistory(100);
            SceneTransformHistory<SceneNode> transforms = new SceneTransformHistory<>(scene, history);
            SceneEditorViewport<SceneNode> editor = new SceneEditorViewport<>(
                    new Scene3D(scene), selection, node -> node, transforms);
            editor.tool(SceneTransformGizmo.Mode.MOVE);
            editor.axes(SceneTransformGizmo.Space.LOCAL, SceneTransformGizmo.Pivot.PIVOT);
            Scene3D game = SceneEditorViewport.fixedPreview(scene,
                    view -> view.orbit().setOrbit(new MutableVec3(), 12, 0.65, 0.45));
            """;
    /**
     * Maximum pointer displacement in widget units for an empty-space click.
     */
    private static final float CLICK_DISTANCE = 3.0f;
    /**
     * Viewport rendering the editable graph.
     */
    private final Scene3D viewport;
    /**
     * Shared selection used for picking and transform targets.
     */
    private final EditorSelection<T> selection;
    /**
     * Selection listener owned by this widget.
     */
    private final SignalSubscription selectionSubscription;
    /**
     * Maps a geometry hit to its selectable owner.
     */
    private final Function<SceneNode, T> resolve;
    /**
     * Records gestures alongside inspector edits.
     */
    private final SceneTransformHistory<T> transforms;
    /**
     * Projects and applies the active transform handles.
     */
    private final SceneTransformGizmo gizmo;
    /**
     * Reusable pointer position in logical camera canvas units.
     */
    private final MutableVec2 canvas = new MutableVec2();
    /**
     * Optional editor guides drawn behind the gizmo.
     */
    private Consumer<RenderContext> guides = draw -> {
    };
    /**
     * Optional editor icon picking in the screen guides.
     */
    private GuidePicker<T> guidePicker = (x, y) -> null;
    /**
     * Selection action for a mapped click and an additive-selection flag.
     */
    private BiConsumer<T, Boolean> picked = this::applyPick;
    /**
     * Called after changes during a live transform.
     */
    private Runnable transformed = () -> {
    };
    /**
     * Determines whether the current pointer event should snap.
     */
    private BooleanSupplier snapping = this::controlDown;
    /**
     * Active transform tool, or null for navigation and selection.
     */
    private SceneTransformGizmo.Mode mode = SceneTransformGizmo.Mode.MOVE;
    /**
     * Whether the active tool may modify the graph.
     */
    private boolean editable = true;
    /**
     * Edit pending commit on pointer release.
     */
    private SceneTransformHistory<T>.Edit drag;
    /**
     * Context that owns the pointer capture during a drag.
     */
    private UIContext captureContext;
    /**
     * Pointer ID currently dragging a handle, or -1.
     */
    private int dragPointer = -1;
    /**
     * Pointer ID pressed over empty space, or -1.
     */
    private int backgroundPointer = -1;
    /**
     * X coordinate of the background press in widget units.
     */
    private float pressX;
    /**
     * Y coordinate of the background press in widget units.
     */
    private float pressY;

    /**
     * Installs editor interaction on an unattached viewport. The widget takes ownership of the
     * viewport's canvas overlay and uses its existing camera controls and render configuration.
     *
     * @param viewport   scene viewport to mount inside this widget
     * @param selection  selection shared with other panels
     * @param resolve    maps a picked scene node to a selectable item, or null for background
     * @param transforms history for this exact scene
     * @throws IllegalArgumentException if the viewport already has a parent or the history uses another scene
     */
    public SceneEditorViewport(Scene3D viewport, EditorSelection<T> selection, Function<SceneNode, T> resolve,
                               SceneTransformHistory<T> transforms) {
        this.viewport = Objects.requireNonNull(viewport, "viewport");
        this.selection = Objects.requireNonNull(selection, "selection");
        this.resolve = Objects.requireNonNull(resolve, "resolve");
        this.transforms = Objects.requireNonNull(transforms, "transforms");
        if (viewport.parent() != null || viewport.scene() != transforms.scene()) {
            throw new IllegalArgumentException("Expected an unattached viewport for the transform history's scene");
        }
        themeEnabled(false);
        backgroundVisible(false).borderVisible(false);
        viewport.layout(style -> style.sizePercent(100.0f, 100.0f));
        viewport.focusable(true);
        gizmo = new SceneTransformGizmo(viewport, this::redrawGuides);
        viewport.canvasOverlay((draw, width, height) -> paintOverlay(draw));
        viewport.onNodeHover(event -> redrawGuides());
        viewport.onNodeClick(event -> dispatchPick(resolve.apply(event.node())));
        viewport.on(PointerPressedEvent.TYPE, this::press);
        viewport.on(PointerMovedEvent.TYPE, this::move);
        viewport.on(PointerReleasedEvent.TYPE, this::release);
        viewport.on(PointerExitedEvent.TYPE, event -> {
            if (atViewport(event)) {
                backgroundPointer = -1;
                gizmo.clearHover();
            }
        });
        viewport.on(ScrollEvent.TYPE, event -> {
            if (event.target() == viewport && event.phase() == EventPhase.TARGET && dragging()) event.cancel();
        });
        viewport.on(FocusLostEvent.TYPE, event -> {
            if (event.target() == viewport) cancelDrag();
        });
        viewport.on(KeyPressedEvent.TYPE, event -> {
            if (event.target() == viewport && event.phase() == EventPhase.TARGET
                    && event.keyCode() == KeyCodes.ESCAPE && cancelDrag()) event.cancel();
        });
        addChild(viewport);
        selectionSubscription = selection.subscribe(this::selectionChanged);
    }

    /**
     * Creates a fixed-camera preview of a shared scene. Its camera and pointer gestures are independent
     * from the editing viewport. Configure its camera through the supplied callback.
     *
     * @param scene     graph to display and keep in sync with edits
     * @param configure sets camera pose, projection and appearance on the new viewport
     * @return viewport with camera input disabled
     */
    @WikiMethod(order = 10, summary = "Creates an independent fixed camera view of the same scene.")
    @WikiReturn("a Scene3D in FIXED camera mode")
    @AiDoc(order = 10, summary = "Creates an independent fixed camera view of the same scene.")
    public static Scene3D fixedPreview(Scene scene, Consumer<Scene3D> configure) {
        Scene3D preview = new Scene3D(scene);
        configure.accept(preview);
        return preview.cameraMode(Scene3D.CameraMode.FIXED);
    }

    /**
     * Exposes the underlying scene widget for camera, rendering and appearance configuration.
     *
     * @return editable viewport
     */
    public Scene3D viewport() {
        return viewport;
    }

    /**
     * Overrides click behavior, for example to reveal an item in a filtered hierarchy.
     *
     * @param listener receives the item or null for background, and whether an additive modifier was held
     */
    @WikiMethod(order = 20, summary = "Overrides selection behavior for picked items and empty space.")
    @AiDoc(order = 20, summary = "Overrides selection behavior for picked items and empty space.")
    public void onPick(BiConsumer<T, Boolean> listener) {
        picked = Objects.requireNonNull(listener, "listener");
    }

    /**
     * Sets guide painting and optional hit testing for editor-owned icons.
     *
     * @param painter draws in logical camera canvas coordinates behind transform handles
     * @param picker  picks editor icons in those same coordinates
     */
    @WikiMethod(order = 30, summary = "Adds editor guides and their hit test in logical canvas coordinates.")
    @AiDoc(order = 30, summary = "Adds editor guides and their hit test in logical canvas coordinates.")
    public void guides(Consumer<RenderContext> painter, GuidePicker<T> picker) {
        guides = Objects.requireNonNull(painter, "painter");
        guidePicker = Objects.requireNonNull(picker, "picker");
        redrawGuides();
    }

    /**
     * Paints the editor's guides and handles in logical camera canvas coordinates.
     *
     * @param draw canvas context for the screen overlay
     */
    public void paintOverlay(RenderContext draw) {
        guides.accept(draw);
        gizmo.paint(draw);
    }

    /**
     * Resolves the current hover through the same mapping as picking.
     *
     * @return item under the pointer, or null over background or during a drag
     */
    public T hoveredItem() {
        SceneNode hovered = viewport.hoveredNode();
        return hovered == null || dragging() ? null : resolve.apply(hovered);
    }

    /**
     * Registers live transform updates for inspectors or other dependent panels.
     *
     * @param listener receives updates after geometry changes during a drag
     */
    public void onTransform(Runnable listener) {
        transformed = Objects.requireNonNull(listener, "listener");
    }

    /**
     * Selects the active transform tool and cancels an unfinished gesture.
     *
     * @param tool transform mode, or null to hide the handles
     */
    @WikiMethod(order = 40, summary = "Sets Move, Rotate or Scale. Pass null to hide transform handles.")
    @AiDoc(order = 40, summary = "Sets Move, Rotate or Scale. Pass null to hide transform handles.")
    public void tool(SceneTransformGizmo.Mode tool) {
        if (mode == tool) return;
        cancelDrag();
        mode = tool;
        if (tool != null) gizmo.mode(tool);
        updateHandles(selection.state());
    }

    /**
     * Sets the transform axes and pivot used by subsequent gestures.
     *
     * @param space local or global axes
     * @param pivot center of the selection or active item pivot
     */
    @WikiMethod(order = 50, summary = "Sets the handle axes and pivot for subsequent gestures.")
    @AiDoc(order = 50, summary = "Sets the handle axes and pivot for subsequent gestures.")
    public void axes(SceneTransformGizmo.Space space, SceneTransformGizmo.Pivot pivot) {
        Objects.requireNonNull(space, "space");
        Objects.requireNonNull(pivot, "pivot");
        cancelDrag();
        gizmo.space(space);
        gizmo.pivot(pivot);
    }

    /**
     * Configures increments for snapped transforms.
     *
     * @param move   translation increment in scene units
     * @param rotate angle increment in degrees
     * @param scale  increment of scale relative to the starting scale
     */
    public void snapSteps(float move, float rotate, float scale) {
        gizmo.snapSteps(move, rotate, scale);
    }

    /**
     * Sets the condition for snapping a drag.
     *
     * @param condition checked after every pointer displacement
     */
    public void snappingWhen(BooleanSupplier condition) {
        snapping = Objects.requireNonNull(condition, "condition");
    }

    /**
     * Checks the modifier used for temporary snapping and additive picking.
     *
     * @return true while Ctrl or the platform command key is held
     */
    public boolean controlDown() {
        UIContext context = viewport.uiContext();
        return context != null && context.keyboard().isAnyDown(KeyCodes.LEFT_CONTROL, KeyCodes.RIGHT_CONTROL,
                KeyCodes.LEFT_SUPER, KeyCodes.RIGHT_SUPER);
    }

    /**
     * Changes editing permission while leaving picking and navigation available.
     *
     * @param allowed whether transform handles may be used
     */
    public void editable(boolean allowed) {
        if (editable == allowed) return;
        cancelDrag();
        editable = allowed;
        updateHandles(selection.state());
    }

    /**
     * Checks whether a transform is awaiting commit or rollback.
     *
     * @return true while a gizmo gesture is active
     */
    public boolean dragging() {
        return drag != null;
    }

    /**
     * Rolls back the current gizmo gesture and releases its pointer.
     *
     * @return whether an edit was canceled
     */
    @WikiMethod(order = 60, summary = "Rolls back a live gesture and releases its pointer capture.")
    @WikiReturn("whether a drag was canceled")
    @AiDoc(order = 60, summary = "Rolls back a live gesture and releases its pointer capture.")
    public boolean cancelDrag() {
        return finishDrag(false);
    }

    /**
     * Refreshes the 2D overlay while retaining the 3D render target.
     */
    public void redrawGuides() {
        viewport.invalidate(InvalidationFlags.VISUAL);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void tick(FrameContext frame) {
        if (dragging() && (!ownsPointer() || !viewport.visible() || !viewport.displayed() || !viewport.enabled()
                || layoutBounds().width() <= 0 || layoutBounds().height() <= 0)) {
            cancelDrag();
        }
        super.tick(frame);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void setUiContextInternal(UIContext context) {
        if (context != uiContext()) {
            cancelDrag();
            backgroundPointer = -1;
        }
        super.setUiContextInternal(context);
    }

    /**
     * Hides the workspace and cancels any live transform when it becomes non-visible.
     *
     * @param visibility target visibility
     * @return this editor workspace
     */
    @Override
    public SceneEditorViewport<T> visibility(Visibility visibility) {
        if (visibility != Visibility.VISIBLE) {
            cancelDrag();
            backgroundPointer = -1;
        }
        super.visibility(visibility);
        return this;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void dispose() {
        cancelDrag();
        selectionSubscription.close();
        super.dispose();
    }

    /**
     * Updates handle targets after a selection change from any panel.
     *
     * @param state new selection
     */
    private void selectionChanged(EditorSelection.State<T> state) {
        cancelDrag();
        updateHandles(state);
        if (viewport.wireframe() != null) viewport.requestRender();
    }

    /**
     * Updates the gizmo according to the current tool and editing permission.
     *
     * @param state selected node targets and active item
     */
    private void updateHandles(EditorSelection.State<T> state) {
        T active = state.active();
        if (editable && mode != null && active != null && active.scene() == viewport.scene()) {
            gizmo.select(active, state.items().stream().filter(node -> node.scene() == viewport.scene()).toList());
        } else {
            gizmo.select(null);
        }
    }

    /**
     * Applies default viewport selection to the shared model.
     *
     * @param hit      clicked item or null for background
     * @param additive whether to toggle the clicked item
     */
    private void applyPick(T hit, boolean additive) {
        if (!additive) {
            selection.set(hit == null ? List.of() : List.of(hit), hit);
        } else if (hit != null) {
            List<T> next = new ArrayList<>(selection.state().items());
            if (next.remove(hit)) selection.set(next, null);
            else {
                next.add(hit);
                selection.set(next, hit);
            }
        }
    }

    /**
     * Dispatches a click with the current selection modifiers.
     *
     * @param hit item hit by the pointer, or null for background
     */
    private void dispatchPick(T hit) {
        UIContext context = viewport.uiContext();
        boolean additive = controlDown() || context != null && context.keyboard().isAnyDown(
                KeyCodes.LEFT_SHIFT, KeyCodes.RIGHT_SHIFT);
        picked.accept(hit != null && hit.scene() == viewport.scene() ? hit : null, additive);
    }

    /**
     * Starts a handle drag or tracks a background click.
     *
     * @param event widget-local pointer press
     */
    private void press(PointerPressedEvent event) {
        if (!atViewport(event) || event.isCancelled()) return;
        UIContext context = viewport.uiContext();
        if (dragging()) {
            event.cancel();
            return;
        }
        if (event.button() != PointerButton.PRIMARY || context == null || context.capturedPointer(event.pointerId()) != null
                || !viewport.canvasPoint(event.localX(), event.localY(), canvas, false)) return;
        backgroundPointer = -1;
        if (gizmo.begin(canvas.x(), canvas.y())) {
            drag = transforms.begin(selection.state().items());
            dragPointer = event.pointerId();
            captureContext = context;
            context.capturePointer(dragPointer, viewport);
            event.cancel();
        } else {
            T icon = guidePicker.pick(canvas.x(), canvas.y());
            if (icon != null) {
                dispatchPick(icon);
                event.cancel();
            } else if (viewport.pickNode(event.localX(), event.localY()) == null) {
                backgroundPointer = event.pointerId();
                pressX = event.localX();
                pressY = event.localY();
            }
        }
    }

    /**
     * Updates the active drag or handle hover.
     *
     * @param event widget-local pointer move
     */
    private void move(PointerMovedEvent event) {
        if (!atViewport(event)) return;
        if (dragPointer == event.pointerId()) {
            if (!ownsPointer()) cancelDrag();
            else {
                applyDrag(event);
                event.cancel();
            }
            return;
        }
        if (backgroundPointer == event.pointerId() && !withinClickDistance(event)) backgroundPointer = -1;
        UIContext context = viewport.uiContext();
        if (context == null || context.capturedPointer(event.pointerId()) != null) return;
        if (viewport.canvasPoint(event.localX(), event.localY(), canvas, false)) gizmo.hover(canvas.x(), canvas.y());
        else gizmo.clearHover();
    }

    /**
     * Commits a drag or reports a background click.
     *
     * @param event widget-local pointer release
     */
    private void release(PointerReleasedEvent event) {
        if (!atViewport(event) || event.button() != PointerButton.PRIMARY) return;
        if (dragPointer == event.pointerId()) {
            if (event.isCancelled() || !ownsPointer()) {
                cancelDrag();
                return;
            }
            applyDrag(event);
            finishDrag(true);
            event.cancel();
        } else if (backgroundPointer == event.pointerId()) {
            backgroundPointer = -1;
            if (!event.isCancelled() && withinClickDistance(event)
                    && viewport.canvasPoint(event.localX(), event.localY(), canvas, false)
                    && viewport.pickNode(event.localX(), event.localY()) == null) dispatchPick(null);
        }
    }

    /**
     * Maps a captured pointer to the drag plane and updates dependent editor panels.
     *
     * @param event pointer event in widget units
     */
    private void applyDrag(PointerEvent event) {
        if (!viewport.canvasPoint(event.localX(), event.localY(), canvas, true)) return;
        gizmo.drag(canvas.x(), canvas.y(), snapping.getAsBoolean());
        transformed.run();
    }

    /**
     * Checks capture ownership before mutating a transform.
     *
     * @return true if the viewport still owns the active pointer
     */
    private boolean ownsPointer() {
        return captureContext != null && viewport.uiContext() == captureContext
                && captureContext.capturedPointer(dragPointer) == viewport;
    }

    /**
     * Clears the pointer and finishes the pending edit once.
     *
     * @param commit true to keep the applied transform
     * @return whether a gesture was finished
     */
    private boolean finishDrag(boolean commit) {
        SceneTransformHistory<T>.Edit edit = drag;
        if (edit == null) return false;
        captureContext.releasePointer(dragPointer, viewport);
        captureContext = null;
        dragPointer = -1;
        drag = null;
        gizmo.end();
        if (commit) edit.commit();
        else edit.cancel();
        return true;
    }

    /**
     * Checks whether the viewport itself received the event.
     *
     * @param event routed pointer event
     * @return true at the scene widget's target phase
     */
    private boolean atViewport(PointerEvent event) {
        return event.target() == viewport && event.phase() == EventPhase.TARGET;
    }

    /**
     * Compares the squared pointer displacement {@code dx^2 + dy^2} in widget units to the squared click radius.
     *
     * @param event pointer position in widget units
     * @return true when the pointer is still inside the click radius
     */
    private boolean withinClickDistance(PointerEvent event) {
        float dx = event.localX() - pressX;
        float dy = event.localY() - pressY;
        return dx * dx + dy * dy < CLICK_DISTANCE * CLICK_DISTANCE;
    }

    /**
     * Supplies a selectable editor icon that takes priority over scene geometry.
     *
     * @param <T> scene node type selected by this editor
     */
    @FunctionalInterface
    public interface GuidePicker<T extends SceneNode> {
        /**
         * Resolves an icon under the pointer.
         *
         * @param canvasX horizontal position in logical camera canvas units
         * @param canvasY vertical position in logical camera canvas units
         * @return selected item, or null to continue with scene picking
         */
        T pick(float canvasX, float canvasY);
    }
}
