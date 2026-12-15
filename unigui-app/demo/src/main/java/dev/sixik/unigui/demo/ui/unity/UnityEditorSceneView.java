package dev.sixik.unigui.demo.ui.unity;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.debug.ProfileScope;
import dev.sixik.unigui.api.debug.UiProfiler;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.MutableMat4;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.math.Ray;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.scene.Camera3D;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.api.scene.SceneNode;
import dev.sixik.unigui.api.scene.SceneWireframe;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.utils.reactive.SignalSubscription;
import dev.sixik.unigui.editorkit.EditorHistory;
import dev.sixik.unigui.editorkit.EditorSelection;
import dev.sixik.unigui.editorkit.scene.SceneEditorViewport;
import dev.sixik.unigui.editorkit.scene.SceneTransformGizmo;
import dev.sixik.unigui.editorkit.scene.SceneTransformHistory;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.dnd.DragDropEvent;
import dev.sixik.unigui.widgets.dnd.DragOverEvent;
import dev.sixik.unigui.widgets.dnd.DragSession;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.rendering.Scene3D;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Scene workspace with orbit controls, mesh picking and camera framing.
 */
public final class UnityEditorSceneView extends LinearBox {
    /**
     * Default vertical field of view in degrees.
     */
    private static final float FIELD_OF_VIEW = 48.0f;
    /**
     * Origin of the default XZ work plane, in scene units.
     */
    private static final MutableVec3 PLANE_ORIGIN = new MutableVec3();
    /**
     * Upward normal of the XZ work plane.
     */
    private static final MutableVec3 PLANE_NORMAL = new MutableVec3(0, 1, 0);

    /**
     * Viewport rendering the shared scene graph.
     */
    private final Scene3D viewport;
    /** Reusable scene editing tools, picking and screen-space guides. */
    private final SceneEditorViewport<UnitySceneObject> editor;
    /** Selection shared with the scene hierarchy and inspector. */
    private final EditorSelection<UnitySceneObject> selection;
    /** Keeps the demo's outlines and frame button synchronized with the scene selection. */
    private final SignalSubscription selectionSubscription;
    /**
     * Tracks the shared tool selection for buttons and keyboard shortcuts.
     */
    private final UnityToolsOverlay tools;
    /**
     * Refreshes Inspector fields after dragging a handle.
     */
    private final Consumer<UnitySceneObject> onTransform;
    /**
     * Camera action enabled when an object is selected.
     */
    private final Button frameButton;
    /**
     * Active scene object, or null.
     */
    private UnitySceneObject selected;
    /**
     * Every selected scene object, including the active one.
     */
    private List<UnitySceneObject> selectedObjects = List.of();
    /**
     * Top bar settings: handle space and pivot, snapping, draw mode and lighting.
     */
    private final UnitySceneViewOptions options = new UnitySceneViewOptions();
    /**
     * Outlines and light and fog guides drawn over the scene.
     */
    private final UnitySceneOverlay overlay;
    /**
     * Wire color in Wireframe mode, light over the dark background.
     */
    private static final int WIRE_LIGHT = 0xD9D1D9E6;
    /**
     * Wire color over shaded surfaces.
     */
    private static final int WIRE_DARK = 0xB305080D;
    /**
     * Wires of selected objects and their content, Unity's selection orange.
     */
    private static final int WIRE_SELECTED = 0xFFFFA028;
    /**
     * Wireframe mode: every edge, no surfaces.
     */
    private final SceneWireframe edgesOnly;
    /**
     * Shaded Wireframe mode: surfaces with their visible edges.
     */
    private final SceneWireframe shadedEdges;
    /**
     * Top bar built from {@link #options}; rebuilt when the options change from code.
     */
    private Widget topBar;
    /**
     * Position of the top bar among this view's children.
     */
    private final int topBarIndex;
    /**
     * Whether scene transformations are allowed in the current play state.
     */
    private boolean editable = true;
    /**
     * Places the dragged template at its projected world point.
     */
    private BiConsumer<UnityPrefab, MutableVec3> onPlacePrefab;
    /**
     * Scratch ray used to locate a drop point.
     */
    private final Ray dropRay = new Ray();
    /**
     * Scratch world-space point on the work plane, in scene units.
     */
    private final MutableVec3 dropPoint = new MutableVec3();

    /**
     * Creates an isolated empty scene view for callers that only need the widget shell.
     */
    public UnityEditorSceneView() {
        this(new Scene(), null, node -> {
        }, node -> {
        });
    }

    /**
     * Creates a view for the editor's graph.
     *
     * @param scene       editable scene
     * @param ground      ground plane treated as background when clicked
     * @param onPick      callback for object and background clicks
     * @param onTransform callback for changes through the gizmo
     */
    UnityEditorSceneView(Scene scene, SceneNode ground, Consumer<SceneNode> onPick,
                         Consumer<UnitySceneObject> onTransform) {
        this(scene, ground, new EditorSelection<>(), new SceneTransformHistory<>(scene, new EditorHistory(100),
                UnityRotationState::capture), (object, additive) -> onPick.accept(object), onTransform);
    }

    /**
     * Connects the viewport to the editor's shared selection and history.
     *
     * @param scene editable scene graph
     * @param ground floor treated as background
     * @param selection selection shared with Hierarchy and Inspector
     * @param transforms transform history shared by the editor panels
     * @param onPick handles the selected editor object or a background click with additive modifiers
     * @param onTransform refreshes live transform fields
     */
    UnityEditorSceneView(Scene scene, SceneNode ground, EditorSelection<UnitySceneObject> selection,
                         SceneTransformHistory<UnitySceneObject> transforms,
                         BiConsumer<UnitySceneObject, Boolean> onPick, Consumer<UnitySceneObject> onTransform) {
        super(Orientation.VERTICAL);
        this.selection = selection;
        this.onTransform = onTransform;
        spacing(0.0f);
        focusable(true);
        layout(style -> style.sizePercent(100.0f, 100.0f).flexGrow(1.0f).flexShrink(1.0f));

        // No frame on hover: selected objects get an orange outline and the hovered one a faint outline instead.
        viewport = new Scene3D(scene).highlightObjects(false).highlightBlocks(false).maxZoomDistance(64.0f);
        viewport.clearColor().set(0.09f, 0.105f, 0.135f, 1.0f);
        viewport.camera().setPerspective((float) Math.toRadians(FIELD_OF_VIEW), 0.05f, 128.0f);
        overlay = new UnitySceneOverlay(viewport);
        editor = new SceneEditorViewport<>(viewport, selection, node -> resolveItem(node, ground), transforms);
        editor.onPick(onPick);
        editor.onTransform(this::notifyTransform);
        editor.snappingWhen(() -> options.snap || editor.controlDown());
        editor.guides(this::paintGuides, overlay::pickLight);
        // Wireframes are drawn by the scene renderer from the geometry it renders, Minecraft content included.
        Predicate<SceneNode> wireSelected = node -> UnitySceneOverlay.isSelected(node, selectedObjects);
        edgesOnly = new SceneWireframe(WIRE_LIGHT, WIRE_SELECTED, false, wireSelected);
        shadedEdges = new SceneWireframe(WIRE_DARK, WIRE_SELECTED, true, wireSelected);
        viewport.on(DragOverEvent.TYPE, event -> {
            if (event.phase() != EventPhase.CAPTURE && prefabDropPoint(event.session()) != null) event.accept(viewport);
        });
        viewport.on(DragDropEvent.TYPE, event -> {
            UnityPrefab prefab = prefabDropPoint(event.session());
            if (prefab == null) return;
            onPlacePrefab.accept(prefab, dropPoint);
            event.cancel();
        });
        resetView();

        HBox toolbar = new HBox();
        toolbar.themeEnabled(false);
        toolbar.background(UnityStyles.BG_TOOLBAR);
        toolbar.spacing(4.0f);
        toolbar.layout(style -> style.widthPercent(100.0f).height(26.0f).padding(4.0f, 0.0f)
                .alignItems(Align.CENTER).flexShrink(0.0f));
        toolbar.addChild(viewButton("Reset View", this::resetView));
        frameButton = viewButton("Frame Selected", this::frameSelected);
        frameButton.enabled(false);
        toolbar.addChild(frameButton);
        Button projection = viewButton("Perspective", null);
        projection.onClick(event -> toggleProjection(projection));
        toolbar.addChild(projection);

        topBarIndex = children().size();
        topBar = UnitySceneToolbar.createTopBar(options, this::applyOptions);
        addChild(topBar);
        applyOptions();
        addChild(UnityStyles.separatorLine());
        addChild(toolbar);
        addChild(UnityStyles.separatorLine());
        StackPanel host = new StackPanel();
        host.layout(style -> style.widthPercent(100.0f).height(0.0f).flexGrow(1.0f).flexShrink(1.0f));
        host.addChild(editor);
        tools = new UnityToolsOverlay(host, UnitySceneToolbar.Tool.MOVE, tool -> editor.tool(switch (tool) {
            case MOVE, TRANSFORM -> SceneTransformGizmo.Mode.MOVE;
            case ROTATE -> SceneTransformGizmo.Mode.ROTATE;
            case SCALE -> SceneTransformGizmo.Mode.SCALE;
            default -> null;
        }));
        addChild(host);
        selectionSubscription = selection.subscribe(this::updateSelection);
    }

    /**
     * Applies the top bar settings to the handles and the viewport. Only this view changes.
     */
    private void applyOptions() {
        editor.axes(options.space, options.pivot);
        editor.snapSteps(options.moveStep, options.rotateStep, options.scaleStep);
        viewport.sceneLighting(options.lighting);
        viewport.wireframe(switch (options.drawMode) {
            case SHADED -> null;
            case WIREFRAME -> edgesOnly;
            case SHADED_WIREFRAME -> shadedEdges;
        });
    }

    /**
     * Draws editor guides and handles with the viewport camera.
     *
     * @param draw canvas with its origin at the viewport's top-left corner
     */
    void paintViewportOverlay(RenderContext draw) {
        editor.paintOverlay(draw);
    }

    /**
     * Paints the scene-specific outlines, fog volumes and light icons.
     *
     * @param draw camera-aligned overlay context
     */
    private void paintGuides(RenderContext draw) {
        try (ProfileScope ignored = UiProfiler.active(uiContext()).scope("UnityScene.outline")) {
            overlay.paintOutlines(draw, selectedObjects, editor.hoveredItem());
        }
        overlay.paintFog(draw, selectedObjects);
        overlay.paintLights(draw, selectedObjects);
    }

    /**
     * Finds the owning Hierarchy object for a hit.
     *
     * @param node geometric hit
     * @param ground object treated as background
     * @return Unity scene object, or null for background
     */
    private static UnitySceneObject resolveItem(SceneNode node, SceneNode ground) {
        for (SceneNode current = node; current != null && current != ground; current = current.parent()) {
            if (current instanceof UnitySceneObject object) return object;
        }
        return null;
    }

    /**
     * @return the Scene view top bar settings
     */
    UnitySceneViewOptions options() {
        return options;
    }

    /**
     * Changes the top bar settings from code and refreshes the view.
     *
     * @param change edits the settings
     */
    void updateOptions(java.util.function.Consumer<UnitySceneViewOptions> change) {
        change.accept(options);
        applyOptions();
        // The bar only reads the options when it is built or clicked, so rebuild it to show the new state.
        removeChild(topBar);
        topBar = UnitySceneToolbar.createTopBar(options, this::applyOptions);
        insertChild(topBarIndex, topBar);
    }

    /**
     * @return the viewport, for tests and snapshots
     */
    Scene3D viewport() {
        return viewport;
    }

    /**
     * Selects a tool and updates the gizmo and the active toolbar button together.
     *
     * @param tool tool selected by a keyboard shortcut
     */
    void selectTool(UnitySceneToolbar.Tool tool) {
        tools.selectTool(tool);
    }

    /**
     * Connects the viewport to scene placement.
     *
     * @param onPlacePrefab receives the dragged template and its placement point
     */
    void onPlacePrefab(BiConsumer<UnityPrefab, MutableVec3> onPlacePrefab) {
        this.onPlacePrefab = onPlacePrefab;
    }

    /**
     * Projects the pointer ray onto the horizontal work plane at Y = 0.
     *
     * @param session active drag with pointer position in root UI units
     * @return the asset if the work plane intersects the view ray, or null
     */
    private UnityPrefab prefabDropPoint(DragSession session) {
        if (!editable || onPlacePrefab == null || !UnityPrefab.DRAG_TYPE.equals(session.payload().type())) return null;
        UnityPrefab prefab = session.payload().data(UnityPrefab.class);
        if (prefab == null) return null;
        var area = viewport.layoutBounds();
        Camera3D camera = viewport.camera();
        if (!camera.screenRay(session.pointerX() - area.x(), session.pointerY() - area.y(), dropRay)) return null;
        double distance = dropRay.intersectPlane(PLANE_ORIGIN, PLANE_NORMAL);
        if (!Double.isFinite(distance) || distance > camera.far()) return null;
        dropRay.pointAt(distance, dropPoint);
        return prefab;
    }

    /**
     * Places the editor's handles on the selected object.
     *
     * @param object newly selected object, or null
     */
    void selectObject(UnitySceneObject object) {
        selection.set(object == null ? List.of() : List.of(object), object);
    }

    /**
     * Updates Unity-specific selection visuals and camera actions from the shared selection.
     *
     * @param state active item and selected items in order
     */
    private void updateSelection(EditorSelection.State<UnitySceneObject> state) {
        selected = state.active();
        selectedObjects = state.items();
        frameButton.enabled(selected != null);
    }

    /**
     * Enables or disables scene edits while leaving navigation available.
     *
     * @param editable whether transform handles and prefab placement may edit the scene
     */
    void setEditable(boolean editable) {
        editor.editable(editable);
        this.editable = editable;
    }

    /** Refreshes the Inspector's shared transform fields after moving the selection. */
    private void notifyTransform() {
        if (selected != null) onTransform.accept(selected);
    }

    /**
     * Checks whether a gizmo gesture is active.
     *
     * @return whether a transform gesture can be canceled
     */
    boolean draggingTransform() {
        return editor.dragging();
    }

    /**
     * Rolls back a live gizmo gesture.
     *
     * @return whether a gesture was canceled
     */
    boolean cancelGizmo() {
        return editor.cancelDrag();
    }

    /** {@inheritDoc} */
    @Override
    public void tick(FrameContext frame) {
        UnityPlayMode.tick(viewport.scene(), frame);
        UnitySceneOverlay.syncSceneLighting(viewport.scene());
        super.tick(frame);
    }

    /** {@inheritDoc} */
    @Override
    public void dispose() {
        selectionSubscription.close();
        super.dispose();
    }

    /**
     * Restores the starting orbit pose.
     */
    private void resetView() {
        if (viewport.camera().orthographic()) {
            Camera3D camera = viewport.camera();
            camera.setOrthographic(6.5f, camera.near(), camera.far());
        }
        viewport.orbit().setOrbit(new MutableVec3(0, 0.5f, 0), 8.0f, 0.55, 0.48);
        viewport.requestRender();
    }

    /**
     * Moves the camera target to the selected object's pivot in world space.
     */
    private void frameSelected() {
        if (selected == null) return;
        MutableVec3 target = new MutableVec3();
        MutableVec3 pivot = new MutableVec3();
        int count = 0;
        for (UnitySceneObject object : selectedObjects) {
            object.origin(pivot);
            if (!object.worldMatrix(new MutableMat4()).transformPoint(pivot, pivot)) continue;
            target.add(pivot.x(), pivot.y(), pivot.z());
            count++;
        }
        if (count == 0) return;
        target.set(target.x() / count, target.y() / count, target.z() / count);
        viewport.orbit().setOrbit(target, viewport.orbit().distance(), viewport.orbit().yaw(), viewport.orbit().pitch());
        viewport.requestRender();
    }

    /**
     * Switches between perspective and orthographic projection.
     *
     * @param button control whose label indicates the current projection
     */
    private void toggleProjection(Button button) {
        Camera3D camera = viewport.camera();
        if (camera.orthographic()) {
            camera.setPerspective((float) Math.toRadians(FIELD_OF_VIEW), camera.near(), camera.far());
            button.text("Perspective");
        } else {
            camera.setOrthographic(6.5f, camera.near(), camera.far());
            button.text("Orthographic");
        }
        viewport.requestRender();
    }

    /**
     * Creates a styled toolbar control.
     *
     * @param label  control text
     * @param action click handler, or null when wired by the caller
     * @return toolbar button
     */
    private static Button viewButton(String label, Runnable action) {
        Button button = new Button(label);
        UnityStyles.styleButton(button);
        button.layout(style -> style.height(20.0f).padding(6.0f, 0.0f).flexShrink(0.0f));
        if (action != null) button.onClick(event -> action.run());
        return button;
    }
}
