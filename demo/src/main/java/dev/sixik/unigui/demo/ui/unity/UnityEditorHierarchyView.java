package dev.sixik.unigui.demo.ui.unity;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.editor.CommandManager;
import dev.sixik.unigui.api.editor.EditorCommand;
import dev.sixik.unigui.api.event.PointerExitedEvent;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.Overflow;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.scene.FogVolume;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.api.scene.SceneNode;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.demo.ui.minecraft.DemoMinecraft;
import dev.sixik.unigui.demo.ui.minecraft.DemoMinecraftHost.SceneElementKind;
import dev.sixik.unigui.editorkit.EditorHierarchy;
import dev.sixik.unigui.editorkit.EditorSelection;
import dev.sixik.unigui.editorkit.HierarchyDrag;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.WindowWidget;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextInput;
import dev.sixik.unigui.widgets.navigation.TreeView;
import dev.sixik.unigui.widgets.navigation.TreeViewNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static dev.sixik.unigui.demo.ui.unity.UnityInspectorScreen.COPY;
import static dev.sixik.unigui.demo.ui.unity.UnityInspectorScreen.DELETE;
import static dev.sixik.unigui.demo.ui.unity.UnityInspectorScreen.DUPLICATE;
import static dev.sixik.unigui.demo.ui.unity.UnityInspectorScreen.PASTE;

/**
 * Unity Editor-style Hierarchy panel:
 * <ul>
 *   <li>Full-featured {@link TreeView} component with Unity styling;</li>
 *   <li>Custom row rendering and procedural vector icons for each GameObject type;</li>
 *   <li>"+ v" (Create) button with a dropdown menu to create scene objects;</li>
 *   <li>Drag-and-Drop reordering (above/below) and reparenting (into an object);</li>
 *   <li>Search bar with scene object filtering.</li>
 * </ul>
 */
public class UnityEditorHierarchyView extends LinearBox {
    /**
     * Width of the visibility eye gutter column to the left of the tree.
     */
    private static final float EYE_GUTTER_WIDTH = 16.0f;
    /**
     * Color of the insertion line between siblings.
     */
    private static final MutableColor INDICATOR_LINE = MutableColor.rgba(0.24f, 0.51f, 0.97f, 1.0f);
    /**
     * Color of the drop highlight over a parent row.
     */
    private static final MutableColor HOVER_DROP = MutableColor.rgba(0.24f, 0.51f, 0.97f, 0.35f);

    public enum GameObjectType {
        SCENE,
        EMPTY,
        CAMERA,
        LIGHT,
        /**
         * Volume of colored haze.
         */
        FOG_VOLUME,
        PLAYER,
        CUBE,
        SPHERE,
        CAPSULE,
        PLANE,
        AUDIO,
        CANVAS,
        UI_PANEL,
        UI_BUTTON,
        UI_TEXT,
        EVENT_SYSTEM,
        /**
         * Native Minecraft block.
         */
        MINECRAFT_BLOCK,
        /**
         * Native Minecraft item.
         */
        MINECRAFT_ITEM,
        /**
         * Native Minecraft entity.
         */
        MINECRAFT_ENTITY;

        /**
         * @return whether this object type carries a Minecraft registry ID
         */
        boolean isMinecraft() {
            return this == MINECRAFT_BLOCK || this == MINECRAFT_ITEM || this == MINECRAFT_ENTITY;
        }
    }

    /** Model-owned hierarchy and shared tree widget. */
    private final EditorHierarchy<UnitySceneObject> hierarchy;
    /** Tree widget styled for Unity Demo. */
    private final TreeView treeView;
    /** Drag-and-drop binding for scene objects and imported prefabs. */
    private final HierarchyDrag<UnitySceneObject> drag;
    /**
     * Input that filters the displayed hierarchy.
     */
    private final TextInput searchInput = new TextInput("");
    /**
     * Opens the scene mutation menu when edits are allowed.
     */
    private final UnityCreateButton createButton = new UnityCreateButton();
    /**
     * Scene shared with the viewport.
     */
    private final Scene scene;
    /**
     * Layer hosting the create menu.
     */
    private final OverlayLayer overlay;
    /** Selection shared with Scene and Inspector. */
    private final EditorSelection<UnitySceneObject> selection;
    /** Commands shared by the edit menu, context menu and shortcuts. */
    private final CommandManager commands;
    /**
     * Detached snapshots used for scene-object paste, empty until copied.
     */
    private List<UnitySceneObject> clipboard = List.of();
    /**
     * Most recently opened create menu.
     */
    private ContextMenu activeCreateMenu;
    /**
     * Registry dialog, or null when closed.
     */
    private WindowWidget minecraftPicker;
    /**
     * Receives changes made through the visibility column.
     */
    private Consumer<UnitySceneObject> visibilityListener;
    /**
     * Row alongside the pointer when it is over the visibility gutter.
     */
    private TreeView.TreeRowButton eyeGutterRow;
    /**
     * Next placement slot for a newly created mesh.
     */
    private int nextMeshSlot;
    /**
     * Whether the hierarchy may modify the scene.
     */
    private boolean editable = true;
    /**
     * Writes a selected object to the Project assets.
     */
    private Consumer<UnitySceneObject> savePrefab;
    /**
     * Checks whether the current editor mode allows writing assets.
     */
    private BooleanSupplier canSavePrefab;

    /**
     * Creates the hierarchy projection for the editor's scene.
     *
     * @param scene   editable scene graph
     * @param overlay layer hosting the create menu
     * @param selection selection shared by the editor views
     * @param commands editor actions for the context menu
     */
    UnityEditorHierarchyView(Scene scene, OverlayLayer overlay, EditorSelection<UnitySceneObject> selection,
                             CommandManager commands) {
        super(Orientation.VERTICAL);
        this.scene = scene;
        this.overlay = overlay;
        this.selection = selection;
        this.commands = commands;
        hierarchy = new EditorHierarchy<>(UnitySceneObject.class, sceneModel(scene), selection, "SampleScene");
        treeView = hierarchy.tree();
        hierarchy.root().iconDraw((draw, node, x, y, w, h) -> UnityIcons.drawSceneIcon(draw, x, y, w));
        for (UnitySceneObject root : editableNodes(scene.roots())) {
            if (!root.children().isEmpty()) hierarchy.expand(root);
        }
        hierarchy.rebuild();
        spacing(0.0f);
        layout(style -> style.sizePercent(100.0f, 100.0f).flexGrow(1.0f).flexShrink(1.0f));

        // 1. Top bar: create button and search bar
        HBox topBar = new HBox();
        topBar.spacing(4.0f);
        topBar.layout(style -> style.widthPercent(100.0f).height(24.0f)
                .padding(4.0f, 2.0f, 4.0f, 2.0f).alignItems(Align.CENTER)
                .flexGrow(0.0f).flexShrink(0.0f));

        createButton.onClick(e -> openCreateMenu(createButton));
        topBar.addChild(createButton);

        searchInput.placeholder("Search...");
        UnityStyles.styleTextInput(searchInput);
        searchInput.layout(style -> style.flexGrow(1.0f).height(20.0f));
        searchInput.onTextChanged(event -> {
            setEyeGutterRow(null);
            hierarchy.filter(event.newText());
        });
        topBar.addChild(searchInput);

        addChild(topBar);
        addChild(UnityStyles.separatorLine());

        // 2. Configure TreeView with Unity styling
        UnityStyles.styleTreeView(treeView);
        // Tree spans the full scrollable width without shrinking so a narrow panel scrolls along X.
        // Uses widthPercent instead of flexGrow: a growing child measured with an unconstrained width
        // would resolve to 0 content width, leaving nothing to scroll.
        treeView.layout(style -> style.widthPercent(100.0f).flexGrow(0.0f).flexShrink(0.0f));

        hierarchy.secondarySelectionColor(UnityStyles.SELECTION_BLUE);
        hierarchy.rowAdornment((draw, row) -> {
            UnitySceneObject object = hierarchy.item(row.node());
            if (object != null && (!object.visible() || row.hovered() || row == eyeGutterRow)) {
                RectView b = row.layoutBounds();
                float eyeSize = 10.0f;
                float eyeX = b.x() - EYE_GUTTER_WIDTH + (EYE_GUTTER_WIDTH - eyeSize) * 0.5f;
                float eyeY = b.y() + (b.height() - eyeSize) * 0.5f;
                UnityIcons.drawEyeIcon(draw, eyeX, eyeY, eyeSize,
                        object.visible() ? UnityStyles.TEXT_PRIMARY : UnityStyles.TEXT_MUTED);
            }
        });

        // Left eye gutter column acting as content left padding: column and tree scroll together,
        // and hovering the gutter opposite a row also reveals that row's visibility eye.
        HBox scrollContent = new HBox();
        scrollContent.spacing(0.0f);
        scrollContent.layout(style -> style.widthPercent(100.0f).minHeightPercent(100.0f)
                .padding(EYE_GUTTER_WIDTH, 0.0f, 0.0f, 0.0f)
                .flexGrow(0.0f).flexShrink(0.0f));
        drag = new HierarchyDrag<>(hierarchy, scrollContent, () -> editable,
                (source, destination) -> moveObject(source, destination.parent(), destination.sibling(),
                        destination.after()), INDICATOR_LINE, HOVER_DROP);
        drag.externalDrop(new HierarchyDrag.ExternalDrop<>() {
            @Override
            public boolean accepts(DragPayload payload, HierarchyDrag.Drop<UnitySceneObject> destination) {
                return draggedPrefab(payload) != null;
            }

            @Override
            public void drop(DragPayload payload, HierarchyDrag.Drop<UnitySceneObject> destination) {
                UnityPrefab prefab = draggedPrefab(payload);
                if (prefab != null) {
                    placePrefab(prefab, null, destination.parent(), destination.sibling(), destination.after());
                }
            }
        });
        scrollContent.on(PointerMovedEvent.TYPE, e -> {
            if (e.rootX() < treeView.layoutBounds().x()) {
                updateEyeGutterRow(e.rootY());
            } else {
                setEyeGutterRow(null);
            }
        });
        scrollContent.on(PointerPressedEvent.TYPE, e -> {
            if (!editable) return;
            if (e.button() == PointerButton.SECONDARY && !e.isCancelled()) {
                openHierarchyMenu(e);
                return;
            }
            if (e.button() != PointerButton.PRIMARY || e.rootX() >= treeView.layoutBounds().x()) return;
            updateEyeGutterRow(e.rootY());
            if (eyeGutterRow == null) return;
            UnitySceneObject object = eyeGutterRow.node().userData(UnitySceneObject.class);
            if (object == null) return;
            object.setVisible(!object.visible());
            refreshObject(object);
            if (visibilityListener != null) visibilityListener.accept(object);
            e.cancel();
        });
        scrollContent.on(PointerExitedEvent.TYPE, e -> setEyeGutterRow(null));
        scrollContent.addChild(treeView);

        ScrollView scroll = new ScrollView(scrollContent);
        scroll.overlayScrollBars(false);
        scroll.scrollStep(18.0f);
        scroll.scrollbarGap(2.0f);
        scroll.scrollbarTrackColor().set(UnityStyles.BORDER_DEFAULT);
        scroll.scrollbarThumbColor().set(UnityStyles.TEXT_MUTED);
        scroll.verticalScrollBar().thumbHoverColor().set(UnityStyles.TEXT_PRIMARY);
        scroll.horizontalScrollBar().thumbHoverColor().set(UnityStyles.TEXT_PRIMARY);
        scroll.layout(style -> style.sizePercent(100.0f, 100.0f).flexGrow(1.0f).flexShrink(1.0f)
                .overflowX(Overflow.AUTO).overflowY(Overflow.AUTO));
        addChild(scroll);
    }

    /**
     * Row opposite the pointer when hovering over the eye gutter column so its visibility eye is shown too.
     */
    private void updateEyeGutterRow(float rootY) {
        TreeView.TreeRowButton found = null;
        for (TreeViewNode node : treeView.visibleNodes()) {
            if (node.rowButton() instanceof TreeView.TreeRowButton row) {
                RectView b = row.layoutBounds();
                if (rootY >= b.y() && rootY < b.y() + b.height()) {
                    found = row;
                    break;
                }
            }
        }
        setEyeGutterRow(found);
    }

    private void setEyeGutterRow(TreeView.TreeRowButton row) {
        if (eyeGutterRow == row) return;
        TreeView.TreeRowButton previous = eyeGutterRow;
        eyeGutterRow = row;
        if (previous != null) previous.invalidate(InvalidationFlags.VISUAL);
        if (row != null) row.invalidate(InvalidationFlags.VISUAL);
    }

    /**
     * Saves expansion state before replacing the unfiltered projection.
     */
    private void saveExpansion() {
        hierarchy.rememberExpansion();
    }

    /** Rebuilds the model projection and discards the previous gutter hover. */
    private void rebuildTree() {
        setEyeGutterRow(null);
        hierarchy.rebuild();
    }

    /**
     * @param scene demo scene to expose through the hierarchy
     * @return adapter including Unity icons
     */
    private static EditorHierarchy.Model<UnitySceneObject> sceneModel(Scene scene) {
        return new EditorHierarchy.Model<>() {
            @Override
            public List<UnitySceneObject> roots() {
                return editableNodes(scene.roots());
            }

            @Override
            public List<UnitySceneObject> children(UnitySceneObject object) {
                return editableNodes(object.children());
            }

            @Override
            public String label(UnitySceneObject object) {
                return object.name();
            }

            @Override
            public void decorate(UnitySceneObject object, TreeViewNode row) {
                row.iconDraw((draw, node, x, y, w, h) ->
                        UnityIcons.drawGameObjectIcon(draw, object.type(), x, y, w));
            }
        };
    }

    /**
     * @param nodes scene siblings, including renderer-owned nodes
     * @return editable Unity objects in scene order
     */
    private static List<UnitySceneObject> editableNodes(List<SceneNode> nodes) {
        return nodes.stream().filter(UnitySceneObject.class::isInstance).map(UnitySceneObject.class::cast).toList();
    }

    /**
     * Gets the object being dragged to Project.
     *
     * @param payload drag data, possibly null
     * @return a live scene object, or null
     */
    UnitySceneObject draggedObject(DragPayload payload) {
        UnitySceneObject object = drag.draggedItem(payload);
        return object != null && object.scene() == scene ? object : null;
    }

    /**
     * Checks whether the gesture carries a prefab from Project.
     *
     * @param payload drag data, possibly null
     * @return the asset, or null
     */
    private static UnityPrefab draggedPrefab(DragPayload payload) {
        return payload != null && UnityPrefab.DRAG_TYPE.equals(payload.type()) ? payload.data(UnityPrefab.class) : null;
    }

    /**
     * Places a new or existing node, preserving its local transform and ordering it relative to a sibling.
     *
     * @param object  node to move
     * @param parent  destination parent, or null for a scene root
     * @param sibling insertion reference, or null to append
     * @param after   whether to place the node after the sibling
     */
    private void moveObject(UnitySceneObject object, SceneNode parent, SceneNode sibling, boolean after) {
        if (insertObject(object, parent, sibling, after)) selectObject(object);
    }

    /**
     * Places a node like {@link #moveObject} without changing the selection.
     *
     * @param object  node to move
     * @param parent  destination parent, or null for a scene root
     * @param sibling insertion reference, or null to append
     * @param after   whether to place the node after the sibling
     * @return whether the node was placed
     */
    private boolean insertObject(UnitySceneObject object, SceneNode parent, SceneNode sibling, boolean after) {
        if ((object.scene() != null && object.scene() != scene) || (parent != null && parent.scene() != scene))
            return false;
        for (SceneNode ancestor = parent; ancestor != null; ancestor = ancestor.parent()) {
            if (ancestor == object) return false;
        }
        List<SceneNode> siblings = new ArrayList<>(parent == null ? scene.roots() : parent.children());
        siblings.remove(object);
        int index = sibling == null ? siblings.size() : siblings.indexOf(sibling);
        if (index < 0) return false;
        if (sibling != null && after) index++;

        saveExpansion();
        // Scene adds at the end. Reattach the suffix so tree order matches scene traversal order.
        List<SceneNode> suffix = siblings.subList(index, siblings.size());
        object.detach();
        for (SceneNode node : suffix) node.detach();
        attach(object, parent);
        for (SceneNode node : suffix) attach(node, parent);
        if (parent instanceof UnitySceneObject editableParent) hierarchy.expand(editableParent);
        rebuildTree();
        return true;
    }

    /**
     * Adds a prefab as a scene root.
     *
     * @param prefab      template to instantiate
     * @param groundPoint drop position on the work plane, or null to use the captured position
     */
    void placePrefab(UnityPrefab prefab, MutableVec3 groundPoint) {
        placePrefab(prefab, groundPoint, null, null, false);
    }

    /**
     * Instantiates a fresh subtree at the requested position in the scene and hierarchy.
     *
     * @param prefab      template to instantiate
     * @param groundPoint drop point in world units, or null to use the captured local position
     * @param parent      destination node, or null for a root
     * @param sibling     optional row used as an insertion reference
     * @param after       whether to insert after the reference row
     */
    private void placePrefab(UnityPrefab prefab, MutableVec3 groundPoint, SceneNode parent, SceneNode sibling, boolean after) {
        if (!editable) return;
        UnitySceneObject object = prefab.instantiate();
        object.rename(uniqueObjectName(object.name()));
        if (groundPoint != null) {
            object.setPosition(groundPoint.x(), groundPoint.y(), groundPoint.z());
            var bounds = UnityScenePreview.subtreeBounds(object);
            if (bounds != null) {
                float y = (float) (2.0 * groundPoint.y() - bounds.minY());
                if (Float.isFinite(y)) object.setPosition(groundPoint.x(), y, groundPoint.z());
            }
        }
        moveObject(object, parent, sibling, after);
    }

    /**
     * Connects the Hierarchy's save action to the Project assets.
     *
     * @param canSave whether asset writes are currently allowed
     * @param save    receives the selected scene object
     */
    void onSavePrefab(BooleanSupplier canSave, Consumer<UnitySceneObject> save) {
        canSavePrefab = canSave;
        savePrefab = save;
    }

    /**
     * Appends a node to the graph.
     *
     * @param object node to attach
     * @param parent destination parent, or null for a scene root
     */
    private void attach(SceneNode object, SceneNode parent) {
        if (parent == null) scene.addRoot(object);
        else parent.addChild(object);
    }

    /**
     * Opens the creation menu below the plus button.
     *
     * @param triggerBtn button anchoring the menu
     */
    private void openCreateMenu(Button triggerBtn) {
        RectView b = triggerBtn.layoutBounds();
        openObjectMenu(b.x(), b.y() + b.height() + 2.0f);
    }

    /**
     * Selects the row under the pointer before opening its actions. Empty space targets the scene root.
     *
     * @param event secondary press in the tree
     */
    private void openHierarchyMenu(PointerPressedEvent event) {
        Widget target = event.target();
        while (target != null && !(target instanceof TreeView.TreeRowButton)) target = target.parent();
        TreeView.TreeRowButton row = (TreeView.TreeRowButton) target;
        UnitySceneObject object = row == null ? null : row.node().userData(UnitySceneObject.class);
        if (object == null || !hierarchy.selected(object)) selectObject(object);
        openObjectMenu(event.rootX(), event.rootY());
        event.cancel();
    }

    /**
     * Shows the common creation and removal menu.
     *
     * @param x horizontal position in root UI units
     * @param y vertical position in root UI units
     */
    private void openObjectMenu(float x, float y) {
        if (!editable) return;
        if (activeCreateMenu != null) activeCreateMenu.close();

        float menuWidth = 176.0f;
        ContextMenu menu = new ContextMenu();
        UnityStyles.styleContextMenu(menu);
        UnitySceneObject selected = selectedObject();

        UnityStyles.addContextMenuItem(menu, "Create Empty", true, menuWidth,
                () -> addObject("GameObject", GameObjectType.EMPTY, false));
        UnityStyles.addContextMenuItem(menu, "Create Empty Child", selected != null, menuWidth,
                () -> addObject("GameObject", GameObjectType.EMPTY, true));
        UnityStyles.addContextMenuItem(menu, "Create Minecraft Element", true, menuWidth, this::openMinecraftPicker);
        UnityStyles.addContextMenuSeparator(menu, menuWidth);

        UnityStyles.addContextMenuItem(menu, "Cube", true, menuWidth, () -> addObject("Cube", GameObjectType.CUBE, false));
        UnityStyles.addContextMenuItem(menu, "Sphere", true, menuWidth, () -> addObject("Sphere", GameObjectType.SPHERE, false));
        UnityStyles.addContextMenuItem(menu, "Capsule", true, menuWidth, () -> addObject("Capsule", GameObjectType.CAPSULE, false));
        UnityStyles.addContextMenuItem(menu, "Plane", true, menuWidth, () -> addObject("Plane", GameObjectType.PLANE, false));
        UnityStyles.addContextMenuSeparator(menu, menuWidth);

        UnityStyles.addContextMenuItem(menu, "Light > Directional Light", true, menuWidth,
                () -> addLight("Directional Light", UnityLight.Kind.DIRECTIONAL));
        UnityStyles.addContextMenuItem(menu, "Light > Point Light", true, menuWidth,
                () -> addLight("Point Light", UnityLight.Kind.POINT));
        UnityStyles.addContextMenuItem(menu, "Light > Spot Light", true, menuWidth,
                () -> addLight("Spot Light", UnityLight.Kind.SPOT));
        UnityStyles.addContextMenuItem(menu, "Effects > Fog Volume (Box)", true, menuWidth,
                () -> addFog("Fog Volume", FogVolume.Shape.BOX));
        UnityStyles.addContextMenuItem(menu, "Effects > Fog Volume (Sphere)", true, menuWidth,
                () -> addFog("Fog Sphere", FogVolume.Shape.SPHERE));
        addCreateItem(menu, menuWidth, "Audio > Audio Source", "Audio Source", GameObjectType.AUDIO);
        addCreateItem(menu, menuWidth, "Camera", "Camera", GameObjectType.CAMERA);
        UnityStyles.addContextMenuSeparator(menu, menuWidth);

        addCreateItem(menu, menuWidth, "UI > Canvas", "Canvas", GameObjectType.CANVAS);
        addCreateItem(menu, menuWidth, "UI > Panel", "Panel", GameObjectType.UI_PANEL);
        addCreateItem(menu, menuWidth, "UI > Button", "Button", GameObjectType.UI_BUTTON);
        addCreateItem(menu, menuWidth, "UI > Text (TMP)", "Text (TMP)", GameObjectType.UI_TEXT);
        addCreateItem(menu, menuWidth, "UI > EventSystem", "EventSystem", GameObjectType.EVENT_SYSTEM);
        UnityStyles.addContextMenuSeparator(menu, menuWidth);
        boolean canSave = editable && selected != null && savePrefab != null && canSavePrefab.getAsBoolean();
        UnityStyles.addContextMenuItem(menu, "Save as Prefab", canSave, menuWidth, () -> {
            UnitySceneObject active = selectedObject();
            if (editable && active != null && savePrefab != null && canSavePrefab.getAsBoolean())
                savePrefab.accept(active);
        });
        addCommandItem(menu, menuWidth, COPY);
        addCommandItem(menu, menuWidth, PASTE);
        addCommandItem(menu, menuWidth, DUPLICATE);
        addCommandItem(menu, menuWidth, DELETE);

        activeCreateMenu = menu;
        overlay.addOverlay(menu);
        menu.openAt(x, y);
    }

    /**
     * Opens the registry picker for creating an object in the shared scene.
     */
    private void openMinecraftPicker() {
        if (!editable || minecraftPicker != null) return;
        minecraftPicker = UnityMinecraftPicker.open(overlay, DemoMinecraft.host(), this::addMinecraftElement, () -> {
            minecraftPicker = null;
            if (treeView.uiContext() != null) treeView.uiContext().focusManager().requestFocus(treeView);
        });
    }

    /**
     * Adds a root object backed by the selected Minecraft registry entry.
     *
     * @param kind  registry category
     * @param entry ID and display label selected in the dialog
     */
    private void addMinecraftElement(SceneElementKind kind, UnityMinecraftPicker.Entry entry) {
        if (!editable) return;
        UnitySceneObject object = UnitySceneObject.minecraft(kind, uniqueObjectName(entry.label()), entry.id());
        positionNewRoot(object, kind == SceneElementKind.ENTITY ? 0.002f : 0.502f);
        moveObject(object, null, null, false);
    }

    /**
     * Adds a creation command for a root scene object.
     *
     * @param menu  creation menu
     * @param width menu item width in UI units
     * @param label command text
     * @param name  base name of the new object
     * @param type  type displayed in the hierarchy
     */
    private void addCreateItem(ContextMenu menu, float width, String label, String name, GameObjectType type) {
        UnityStyles.addContextMenuItem(menu, label, true, width, () -> addObject(name, type, false));
    }

    /**
     * Creates and selects an object in the actual scene.
     *
     * @param baseName preferred display label
     * @param type     content to create
     * @param asChild  whether to create under the selected object
     */
    private void addObject(String baseName, GameObjectType type, boolean asChild) {
        if (!editable) return;
        saveExpansion();
        UnitySceneObject object = new UnitySceneObject(uniqueObjectName(baseName), type);
        SceneNode parent = asChild ? selectedObject() : null;
        if (parent == null && object.mesh() != null) {
            positionNewRoot(object, -object.bounds().minY() + 0.002f);
        }
        attach(object, parent);
        if (parent instanceof UnitySceneObject editableParent) hierarchy.expand(editableParent);
        rebuildTree();
        selectObject(object);
    }

    /**
     * Creates and selects a light. A directional light starts above the scene, local lights start one block
     * above the next free ground slot.
     *
     * @param baseName preferred display label
     * @param kind     light type
     */
    private void addLight(String baseName, UnityLight.Kind kind) {
        if (!editable) return;
        saveExpansion();
        UnitySceneObject object = UnitySceneObject.light(uniqueObjectName(baseName), kind);
        if (kind == UnityLight.Kind.DIRECTIONAL) object.setPosition(0, 3, 0);
        else positionNewRoot(object, kind == UnityLight.Kind.SPOT ? 2.5f : 1.5f);
        attach(object, null);
        rebuildTree();
        selectObject(object);
    }

    /**
     * Creates and selects a fog volume resting on the ground in the next free slot. The volume is two blocks wide
     * and deep and one block high, so it reads as a layer of ground haze.
     *
     * @param baseName preferred display label
     * @param shape    volume shape
     */
    private void addFog(String baseName, FogVolume.Shape shape) {
        if (!editable) return;
        saveExpansion();
        UnitySceneObject object = UnitySceneObject.fog(uniqueObjectName(baseName), shape);
        positionNewRoot(object, 0.5f);
        attach(object, null);
        rebuildTree();
        selectObject(object);
    }

    /**
     * Places a new root in the next slot of the foreground grid.
     *
     * @param object newly created scene node
     * @param y      height of the object's pivot in scene units
     */
    private void positionNewRoot(UnitySceneObject object, float y) {
        int slot = nextMeshSlot++;
        object.setPosition(1.5f * ((slot + 2) % 5 - 2), y, 1.4f - 1.6f * (slot / 5));
    }

    /**
     * Chooses a label that is not already used by an object in the scene.
     *
     * @param baseName requested label
     * @return original label or a suffixed copy
     */
    private String uniqueObjectName(String baseName) {
        Set<String> names = new HashSet<>();
        for (SceneNode root : scene.roots()) collectNames(root, names);
        String name = baseName;
        for (int suffix = 1; names.contains(name); suffix++) name = baseName + " (" + suffix + ")";
        return name;
    }

    /**
     * Adds the names of an entire subtree, including filtered-out rows.
     *
     * @param node  subtree root
     * @param names output collection
     */
    private static void collectNames(SceneNode node, Set<String> names) {
        if (node instanceof UnitySceneObject object) {
            names.add(object.name());
            for (SceneNode child : object.children()) collectNames(child, names);
        }
    }

    /**
     * Removes every selected subtree and selects the active object's former parent, unless it was removed too.
     *
     * @return whether a scene object was removed
     */
    boolean deleteSelected() {
        UnitySceneObject selected = selectedObject();
        if (!editable || selected == null) return false;
        saveExpansion();
        List<UnitySceneObject> removed = topLevelSelection();
        SceneNode parent = selected.parent();
        for (UnitySceneObject object : removed) object.detach();
        UnitySceneObject next = parent instanceof UnitySceneObject object && object.scene() == scene ? object : null;
        setSelection(next == null ? List.of() : List.of(next), next);
        rebuildTree();
        selectObject(next);
        return true;
    }

    /**
     * Saves snapshots of the selected subtrees in the editor's object clipboard.
     *
     * @return whether an object was copied
     */
    boolean copySelected() {
        if (selectedObject() == null) return false;
        List<UnitySceneObject> copies = new ArrayList<>();
        for (UnitySceneObject object : topLevelSelection()) copies.add(object.copySubtree());
        clipboard = List.copyOf(copies);
        return true;
    }

    /**
     * Inserts a copy of each selected subtree immediately after its original and selects the copies.
     *
     * @return whether an object was duplicated
     */
    boolean duplicateSelected() {
        UnitySceneObject selected = selectedObject();
        if (!editable || selected == null) return false;
        List<UnitySceneObject> copies = new ArrayList<>();
        UnitySceneObject activeCopy = null;
        for (UnitySceneObject source : topLevelSelection()) {
            UnitySceneObject copy = source.copySubtree();
            copy.rename(uniqueObjectName(source.name()));
            if (!insertObject(copy, source.parent(), source, true)) continue;
            copies.add(copy);
            if (source == selected || activeCopy == null) activeCopy = copy;
        }
        return selectCopies(copies, activeCopy);
    }

    /**
     * Inserts independent copies from the clipboard after the active object, or as roots.
     *
     * @return whether an object was pasted
     */
    boolean paste() {
        if (!canPaste()) return false;
        List<UnitySceneObject> copies = new ArrayList<>();
        UnitySceneObject selected = selectedObject();
        SceneNode parent = selected == null ? null : selected.parent();
        SceneNode sibling = selected;
        for (UnitySceneObject source : clipboard) {
            UnitySceneObject copy = source.copySubtree();
            copy.rename(uniqueObjectName(source.name()));
            if (!insertObject(copy, parent, sibling, true)) continue;
            copies.add(copy);
            sibling = copy;
        }
        return selectCopies(copies, copies.isEmpty() ? null : copies.get(copies.size() - 1));
    }

    /**
     * Selects newly inserted copies and reveals the active one.
     *
     * @param copies copies in the scene
     * @param active copy to make active
     * @return whether any copy was inserted
     */
    private boolean selectCopies(List<UnitySceneObject> copies, UnitySceneObject active) {
        if (copies.isEmpty()) return false;
        selectObject(active);
        List<UnitySceneObject> ordered = new ArrayList<>(copies);
        ordered.remove(active);
        ordered.add(active);
        setSelection(ordered, active);
        return true;
    }

    /**
     * @return selected objects without those whose ancestor is selected, in hierarchy order
     */
    private List<UnitySceneObject> topLevelSelection() {
        List<UnitySceneObject> result = new ArrayList<>();
        for (SceneNode root : scene.roots()) collectTopLevel(root, result);
        return result;
    }

    /**
     * Adds the highest selected objects of one subtree in depth-first order.
     *
     * @param node   subtree root
     * @param result output list
     */
    private void collectTopLevel(SceneNode node, List<UnitySceneObject> result) {
        if (node instanceof UnitySceneObject object && hierarchy.selected(object)) {
            result.add(object);
            return;
        }
        for (SceneNode child : node.children()) collectTopLevel(child, result);
    }

    /**
     * Controls graph edits while leaving the tree available for browsing and selection.
     *
     * @param editable whether adding, removing, reparenting and visibility changes are allowed
     */
    void setEditable(boolean editable) {
        this.editable = editable;
        createButton.enabled(editable);
        if (!editable) {
            if (activeCreateMenu != null) activeCreateMenu.close();
            if (minecraftPicker != null) minecraftPicker.close();
        }
    }

    /**
     * Records hierarchy presentation and placement state before entering Play.
     *
     * @return action that rebuilds the original hierarchy after the graph is restored
     */
    Runnable captureEditorState() {
        saveExpansion();
        Set<UnitySceneObject> savedExpansion = hierarchy.expansion();
        EditorSelection.State<UnitySceneObject> saved = selection.state();
        boolean sceneSelected = treeView.selectedNode() == hierarchy.root();
        int savedMeshSlot = nextMeshSlot;
        return () -> {
            nextMeshSlot = savedMeshSlot;
            setEyeGutterRow(null);
            hierarchy.restoreExpansion(savedExpansion);
            hierarchy.replaceSelection(saved.items(), saved.active());
            if (saved.active() == null) hierarchy.clear(sceneSelected);
        };
    }

    /**
     * @return the selected object, or null when no scene object is selected
     */
    UnitySceneObject selectedObject() {
        return selection.state().active();
    }

    /**
     * @return every selected object in selection order, with the active object last
     */
    List<UnitySceneObject> selectedObjects() {
        return selection.state().items();
    }

    /**
     * Synchronizes selection with a viewport hit. Ctrl or Shift adds or removes the hit object, a plain
     * background click clears the tree selection.
     *
     * @param node hit object, or null for a background click
     */
    void selectFromViewport(SceneNode node) {
        while (node != null && !(node instanceof UnitySceneObject)) node = node.parent();
        selectFromViewport((UnitySceneObject) node, hierarchy.controlDown() || hierarchy.shiftDown());
    }

    /**
     * Reveals the picked item in the tree or clears the visible selection after a background click.
     *
     * @param object selected scene object, or null over the background
     * @param additive whether the pick toggles an item in the existing selection
     */
    void selectFromViewport(UnitySceneObject object, boolean additive) {
        if (object != null) {
            if (hierarchy.row(object) == null) searchInput.text("");
            hierarchy.select(object, additive);
        } else if (!additive) {
            hierarchy.clear(false);
        }
    }

    /**
     * Reveals and selects a node created by the editor.
     *
     * @param node scene object to select, or null to select the scene
     */
    void selectObject(SceneNode node) {
        if (node != null && (!(node instanceof UnitySceneObject) || node.scene() != scene)) return;
        UnitySceneObject object = (UnitySceneObject) node;
        if (object != null && hierarchy.row(object) == null) searchInput.text("");
        hierarchy.select(object, false);
    }

    /**
     * @param object model item whose row label or visibility changed
     */
    void refreshObject(UnitySceneObject object) {
        hierarchy.refresh(object);
    }

    /**
     * Binds visibility updates initiated in the hierarchy.
     *
     * @param listener receives the node whose visibility changed
     */
    void onVisibilityChanged(Consumer<UnitySceneObject> listener) {
        visibilityListener = listener;
    }

    /**
     * Changes the selection and notifies other panels when it differs.
     *
     * @param objects every selected object
     * @param active  active object, or null when nothing is selected
     */
    private void setSelection(List<UnitySceneObject> objects, UnitySceneObject active) {
        hierarchy.replaceSelection(objects, active);
    }

    /** @return whether the current selection can be modified by object commands */
    boolean canEditSelection() {
        return editable && selectedObject() != null;
    }

    /** @return whether the clipboard can be pasted into the current scene */
    boolean canPaste() {
        return editable && !clipboard.isEmpty();
    }

    /**
     * @param menu target context menu
     * @param width menu width in UI units
     * @param id shared editor command ID
     */
    private void addCommandItem(ContextMenu menu, float width, String id) {
        EditorCommand command = commands.requireCommand(id);
        UnityStyles.addContextMenuItem(menu, command.label(), command.shortcutText(), command.enabled(), width,
                command::run);
    }
}
