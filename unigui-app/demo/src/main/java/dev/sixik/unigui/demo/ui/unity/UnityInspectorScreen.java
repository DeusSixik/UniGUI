package dev.sixik.unigui.demo.ui.unity;

import dev.sixik.unigui.api.core.UnityLikeUIScaleProvider;
import dev.sixik.unigui.api.editor.CommandManager;
import dev.sixik.unigui.api.editor.EditorCommand;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.UiRenderPolicy;
import dev.sixik.unigui.api.scene.AmbientLight;
import dev.sixik.unigui.api.scene.DirectionalLight;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.api.text.Fonts;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editorkit.EditorHistory;
import dev.sixik.unigui.editorkit.EditorLayout;
import dev.sixik.unigui.editorkit.EditorProject;
import dev.sixik.unigui.editorkit.EditorSelection;
import dev.sixik.unigui.editorkit.EditorShell;
import dev.sixik.unigui.editorkit.EditorWorkspace.Slot;
import dev.sixik.unigui.editorkit.scene.SceneTransformHistory;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.docking.DockLayoutSnapshot;
import dev.sixik.unigui.widgets.docking.DockNode;
import dev.sixik.unigui.widgets.docking.DockSplitOrientation;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Popup;
import dev.sixik.unigui.widgets.interaction.Button;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;

import static dev.sixik.unigui.demo.ui.unity.UnityEditorHierarchyView.GameObjectType;

/**
 * Full-featured Unity Editor demo screen with a docking system:
 * movable and detachable Hierarchy, Scene, Game, Inspector, Project, and Console panels,
 * layout preset switching (Default, 2 by 3, Reset), Play/Pause controls,
 * and a Window menu for restoring closed panels.
 *
 * <p>Builds the common {@link EditorShell} frame (menu bar, toolbar, docking, and Window menu), keeping here
 * only what is specific to Unity: the editor panels themselves and Play/Layers/Layout controls.</p>
 */
public final class UnityInspectorScreen {
    /** Shared command IDs used by the Hierarchy context menu. */
    static final String COPY = "edit.copy", PASTE = "edit.paste", DUPLICATE = "edit.duplicate", DELETE = "edit.delete";
    private static final String UNDO = "edit.undo", REDO = "edit.redo";

    private UnityInspectorScreen() {
    }

    public static void open() {
        createScreen().openGui();
    }

    public static UniScreen createScreen() {
        return createScreen(UnityPrefabStore.DEFAULT_DIRECTORY);
    }

    /**
     * Builds a demo editor using the given project asset directory.
     *
     * @param prefabDirectory backing folder for Assets/Prefabs
     * @return demo screen with its own graph and asset browser
     */
    static UniScreen createScreen(Path prefabDirectory) {
        DefaultUIContext context = new DefaultUIContext();
        context.scaleProvider(new UnityLikeUIScaleProvider()
                .referenceResolution(1920.0f, 1080.0f)
                .matchBalanced()
                .scaleRange(0.75f, 6.0f)
                .userScale(1.8f));

        UniScreen[] screen = new UniScreen[1];
        Widget root = buildRoot(prefabDirectory, () -> {
            if (screen[0] != null) screen[0].closeGui();
        });
        screen[0] = new UniScreen("Unity Inspector Demo", root, context)
                .scaleWithGameGui(false)
                .renderPolicy(UiRenderPolicy.vsync()).defaultFont(Fonts.defaultFace());
        return screen[0];
    }

    /**
     * Views created by panels while building the shell; wired together after assembly.
     */
    private static final class Views {
        /**
         * Editable graph shared by the Scene and Hierarchy panels.
         */
        final Scene sceneGraph = createSampleScene();
        /** Selection shared by Hierarchy, Scene and Inspector. */
        final EditorSelection<UnitySceneObject> selection = new EditorSelection<>();
        /** Shared keyboard, menu and context menu actions. */
        final CommandManager commands = new CommandManager();
        /** Transform history for Edit mode. */
        final EditorHistory history = new EditorHistory(100);
        /** Local transforms shared by Inspector and Scene gestures, including editable Euler angles. */
        final SceneTransformHistory<UnitySceneObject> transforms = new SceneTransformHistory<>(
                sceneGraph, history, UnityRotationState::capture);
        UnityEditorSceneView scene;
        UnityEditorGameView game;
        UnityEditorHierarchyView hierarchy;
        UnityEditorProjectView project;
        UnityEditorConsoleView console;
        UnityInspectorPanel inspector;
        /**
         * Restores the graph and panels on exiting Play, or null in Edit mode.
         */
        Runnable restorePlayState;
        /**
         * Whether Play is temporarily frozen.
         */
        boolean paused;

        /** Connects transform history to the editor's Edit and Play lifecycle. */
        Views() {
            transforms.recordingWhen(() -> restorePlayState == null);
            transforms.onRestored(() -> inspector.refreshTransform(selection.state().active()));
        }

        /**
         * Applies the edit lock to every panel that can mutate the shared scene.
         *
         * @param editable whether scene changes are allowed
         */
        void setSceneEditable(boolean editable) {
            inspector.finishTransformEdit();
            scene.setEditable(editable);
            hierarchy.setEditable(editable);
            inspector.setEditable(editable);
            project.setPrefabAccess(editable && restorePlayState == null, editable);
        }

        /**
         * Captures the current scene and editor controls before applying temporary changes.
         *
         * @return action that rolls back Play mode
         */
        Runnable capturePlayState() {
            UnitySceneSnapshot snapshot = new UnitySceneSnapshot(sceneGraph);
            Runnable restoreHierarchy = hierarchy.captureEditorState();
            Runnable restoreComponents = inspector.captureComponentState();
            return () -> {
                snapshot.restore();
                restoreComponents.run();
                restoreHierarchy.run();
                inspector.setTargetObjects(selection.state().items(), selection.state().active());
            };
        }

        /** Cancels the active gesture, or undoes the latest committed transform. */
        void undo() {
            inspector.finishTransformEdit();
            if (!scene.cancelGizmo()) history.undo();
        }

        /** Reapplies the next transform in the edit history. */
        void redo() {
            history.redo();
        }
    }

    /**
     * Builds the docked editor and connects the scene, hierarchy, assets and Inspector.
     *
     * @param prefabDirectory backing folder for Assets/Prefabs
     * @param closeAction     closes the editor window
     * @return editor shell root
     */
    private static Widget buildRoot(Path prefabDirectory, Runnable closeAction) {
        Views views = new Views();
        registerCommands(views);
        EditorShell shell = EditorShell.builder()
                .commands(views.commands)
                .shortcutScope(widget -> !(widget instanceof EditorProject<?>))
                .title("Unity 2022.3 - SampleScene - PC, Mac & Linux Standalone <DX11>")
                .menu("File", menu -> menu.action("Close Demo", closeAction))
                .menu("Edit", menu -> menu.command(UNDO).command(REDO).separator()
                        .command(COPY).command(PASTE).command(DUPLICATE).separator().command(DELETE))
                .menu("Assets", UnityEditorProjectView::buildAssetsMenu)
                .menu("GameObject").menu("Component").menu("Window").menu("Help")
                .panel(new EditorShell.Panel("scene", "Scene", Slot.CENTER, 0.5f, UnityIcons.SCENE_TAB_ICON, true,
                        overlay -> views.scene = new UnityEditorSceneView(views.sceneGraph,
                                views.sceneGraph.roots().get(0), views.selection, views.transforms, (object, additive) -> {
                            views.project.clearPrefabSelection();
                            views.hierarchy.selectFromViewport(object, additive);
                        },
                                object -> views.inspector.refreshTransform(object))))
                .panel(new EditorShell.Panel("game", "Game", Slot.CENTER, 0.5f, UnityIcons.GAME_TAB_ICON, true,
                        overlay -> views.game = new UnityEditorGameView(views.sceneGraph)))
                .panel(new EditorShell.Panel("hierarchy", "Hierarchy", Slot.LEFT, 0.22f, UnityIcons.HIERARCHY_TAB_ICON, true,
                        overlay -> views.hierarchy = new UnityEditorHierarchyView(views.sceneGraph,
                                overlay, views.selection, views.commands)))
                .panel(new EditorShell.Panel("inspector", "Inspector", Slot.RIGHT, 0.30f, UnityIcons.INSPECTOR_TAB_ICON, true,
                        overlay -> views.inspector = new UnityInspectorPanel(overlay,
                                object -> views.hierarchy.refreshObject(object), views.transforms)))
                .panel(new EditorShell.Panel("project", "Project", Slot.BOTTOM, 0.35f, UnityIcons.PROJECT_TAB_ICON, true,
                        overlay -> {
                            views.project = new UnityEditorProjectView(overlay, new UnityPrefabStore(prefabDirectory));
                            return views.project.browser();
                        }))
                .panel(new EditorShell.Panel("console", "Console", Slot.BOTTOM, 0.35f, UnityIcons.CONSOLE_TAB_ICON, true,
                        overlay -> views.console = new UnityEditorConsoleView()))
                .layout("Default", UnityInspectorScreen::defaultLayout)
                .layout("2 by 3", UnityInspectorScreen::buildTwoByThreeLayoutSnapshot)
                .menuBarLeading(owner -> UnityIcons.gameObjectCube(14.0f))
                .menuBarTrailing(owner -> closeButton(closeAction))
                .toolbar(EditorShell.Toolbar.CENTER, owner -> playGroup(views, owner.overlay()))
                .toolbar(EditorShell.Toolbar.RIGHT, owner -> layersButton())
                .toolbar(EditorShell.Toolbar.RIGHT, UnityInspectorScreen::layoutButton)
                .build();

        views.selection.subscribe(selection -> {
            views.project.clearPrefabSelection();
            views.inspector.setTargetObjects(selection.items(), selection.active());
        });
        views.hierarchy.onVisibilityChanged(views.inspector::refreshVisibility);
        views.hierarchy.onSavePrefab(views.project::canSavePrefabs, views.project::savePrefab);
        views.scene.onPlacePrefab(views.hierarchy::placePrefab);
        views.project.connectPrefabs(views.hierarchy::selectedObject, views.hierarchy::draggedObject,
                views.inspector::showPrefab, prefab -> views.hierarchy.placePrefab(prefab, null));
        views.project.registerCommands(views.commands);
        Widget root = shell.root();
        root.on(KeyPressedEvent.TYPE, event -> handleSceneShortcut(event, views));
        return root;
    }

    /**
     * Wires the editor's actions to the core command registry and the shell's Edit menu.
     *
     * @param views coordinated editor panels
     */
    private static void registerCommands(Views views) {
        CommandManager commands = views.commands;
        commands.register(UNDO, "Undo", views::undo).enabledWhen(() -> views.restorePlayState == null
                && (views.scene.draggingTransform() || views.inspector.hasPendingTransformEdit()
                || views.history.canUndo()));
        commands.register(REDO, "Redo", views::redo).enabledWhen(() -> views.restorePlayState == null
                && !views.scene.draggingTransform() && !views.inspector.hasPendingTransformEdit()
                && views.history.canRedo());
        objectCommand(views, COPY, "Copy", () -> views.hierarchy.selectedObject() != null,
                () -> views.hierarchy.copySelected());
        objectCommand(views, PASTE, "Paste", () -> views.hierarchy.canPaste(), () -> views.hierarchy.paste());
        objectCommand(views, DUPLICATE, "Duplicate", () -> views.hierarchy.canEditSelection(),
                () -> views.hierarchy.duplicateSelected());
        objectCommand(views, DELETE, "Delete Selected", () -> views.hierarchy.canEditSelection(),
                () -> views.hierarchy.deleteSelected());
        commands.bind(UNDO, KeyCodes.Z, KeyModifiers.CONTROL)
                .bind(REDO, KeyCodes.Y, KeyModifiers.CONTROL)
                .bind(REDO, KeyCodes.Z, KeyModifiers.CONTROL | KeyModifiers.SHIFT)
                .bind(COPY, KeyCodes.C, KeyModifiers.CONTROL)
                .bind(PASTE, KeyCodes.V, KeyModifiers.CONTROL)
                .bind(DUPLICATE, KeyCodes.D, KeyModifiers.CONTROL)
                .bind(DELETE, KeyCodes.DELETE, 0);
        commands.register("tool.rotate", "Rotate", () -> views.scene.selectTool(UnitySceneToolbar.Tool.ROTATE));
        commands.register("tool.scale", "Scale", () -> views.scene.selectTool(UnitySceneToolbar.Tool.SCALE));
        commands.register("tool.move", "Move", () -> views.scene.selectTool(UnitySceneToolbar.Tool.MOVE));
        commands.bind("tool.rotate", KeyCodes.R, 0).bind("tool.scale", KeyCodes.S, 0).bind("tool.move", 'T', 0);
    }

    /**
     * @param views coordinated editor panels
     * @param id command registry identifier
     * @param label display label
     * @param enabled condition checked before execution
     * @param action operation acting on the selection or clipboard
     */
    private static void objectCommand(Views views, String id, String label, BooleanSupplier enabled, Runnable action) {
        views.commands.register(id, label, () -> {
            views.scene.cancelGizmo();
            action.run();
        }).enabledWhen(enabled);
    }

    /**
     * Handles shortcuts specific to scene gestures and focused transform inputs.
     *
     * @param event routed keyboard input
     * @param views coordinated editor panels
     */
    private static void handleSceneShortcut(KeyPressedEvent event, Views views) {
        if (event.keyCode() == KeyCodes.ESCAPE && views.scene.cancelGizmo()) {
            event.cancel();
            return;
        }
        if (event.phase() == EventPhase.CAPTURE && views.inspector.isTransformField(event.target())) {
            EditorCommand command = views.commands.commandForKey(event.keyCode(), event.modifiers()).orElse(null);
            if (command != null && (command.id().equals(UNDO) || command.id().equals(REDO)) && command.run()) {
                event.cancel();
            }
        }
    }

    /**
     * Creates an editable sample with nested props and a ground plane.
     *
     * @return the initial scene shown by a new editor window
     */
    private static Scene createSampleScene() {
        // Minecraft blocks, items and entities follow the scene lights like the other objects, so a scene without
        // a sun is dark for them too instead of keeping vanilla full-bright lighting.
        Scene scene = new Scene().setMinecraftBlockLighting(true);
        scene.addRoot(new UnitySceneObject("Ground", GameObjectType.PLANE).setScale(10, 1, 9));
        UnitySceneObject props = new UnitySceneObject("Props", GameObjectType.EMPTY);
        UnitySceneObject cube = new UnitySceneObject("Cube", GameObjectType.CUBE);
        cube.setPosition(-1.35f, 0.5f, 0.3f);
        cube.setAngles(0, 20, 0);
        props.addChild(cube);
        props.addChild(new UnitySceneObject("Sphere", GameObjectType.SPHERE).setPosition(0.1f, 0.5f, 0));
        props.addChild(new UnitySceneObject("Capsule", GameObjectType.CAPSULE).setPosition(1.55f, 1, -0.4f));
        scene.addRoot(props);
        // The sun is an ordinary Hierarchy object, as in Unity: deleting or hiding it leaves the scene dark.
        UnitySceneObject sun = UnitySceneObject.light("Directional Light", UnityLight.Kind.DIRECTIONAL);
        sun.setPosition(0, 3, 0);
        sun.setLight(sun.light().withShadows(true));
        scene.addRoot(sun);
        UnitySceneOverlay.syncSceneLighting(scene);
        return scene;
    }

    /** @return Unity Demo's initial layout preset */
    private static DockLayoutSnapshot defaultLayout() {
        return new EditorLayout()
                .left(0.18f, "hierarchy")
                .right(0.30f, "inspector")
                .bottom(0.35f, "project", "console")
                .center("scene", "game")
                .active("scene")
                .build();
    }

    private static DockLayoutSnapshot buildTwoByThreeLayoutSnapshot() {
        DockLayoutSnapshot.Node col1 = new DockLayoutSnapshot.Node(
                DockNode.Kind.SPLIT, DockSplitOrientation.VERTICAL, 0.50f, List.of(), "",
                new DockLayoutSnapshot.Node(DockNode.Kind.LEAF, null, 1.0f, List.of("scene"), "scene", null, null),
                new DockLayoutSnapshot.Node(DockNode.Kind.LEAF, null, 1.0f, List.of("game"), "game", null, null));
        DockLayoutSnapshot.Node col2 = new DockLayoutSnapshot.Node(
                DockNode.Kind.SPLIT, DockSplitOrientation.VERTICAL, 0.50f, List.of(), "",
                new DockLayoutSnapshot.Node(DockNode.Kind.LEAF, null, 1.0f, List.of("hierarchy"), "hierarchy", null, null),
                new DockLayoutSnapshot.Node(DockNode.Kind.LEAF, null, 1.0f, List.of("project", "console"), "project", null, null));
        DockLayoutSnapshot.Node col1And2 = new DockLayoutSnapshot.Node(
                DockNode.Kind.SPLIT, DockSplitOrientation.HORIZONTAL, 0.52f, List.of(), "", col1, col2);
        DockLayoutSnapshot.Node rootNode = new DockLayoutSnapshot.Node(
                DockNode.Kind.SPLIT, DockSplitOrientation.HORIZONTAL, 0.72f, List.of(), "", col1And2,
                new DockLayoutSnapshot.Node(DockNode.Kind.LEAF, null, 1.0f, List.of("inspector"), "inspector", null, null));
        return new DockLayoutSnapshot(rootNode, "scene");
    }

    private static Button closeButton(Runnable closeAction) {
        Button closeBtn = new Button("✕ Close Demo");
        closeBtn.themeEnabled(false);
        closeBtn.backgroundVisible(true);
        closeBtn.background().set(UnityStyles.BG_BUTTON);
        closeBtn.borderVisible(true);
        closeBtn.borderColor().set(UnityStyles.BORDER_BUTTON);
        closeBtn.radius(2.0f);
        closeBtn.focusRingVisible(false);
        closeBtn.focusable(false);
        closeBtn.textColor().set(UnityStyles.TEXT_BOLD);
        closeBtn.layout(style -> style.size(90.0f, 18.0f));
        closeBtn.onClick(e -> closeAction.run());
        return closeBtn;
    }

    /**
     * Builds Play and Pause controls for the shared scene and its Game preview.
     *
     * @param views   editor panels affected by a play state change
     * @param overlay host for menus that may contain pending scene actions
     * @return transport controls in toolbar order
     */
    private static HBox playGroup(Views views, OverlayLayer overlay) {
        HBox playGroup = new HBox();
        playGroup.spacing(2.0f);
        playGroup.layout(style -> style.height(22.0f).alignItems(Align.CENTER));

        Button playBtn = transportButton("▶");
        Button pauseBtn = transportButton("❚❚");
        pauseBtn.enabled(false);

        playBtn.onClick(e -> {
            finishEditorInput(overlay);
            views.setSceneEditable(false);
            boolean enteringPlay = views.restorePlayState == null;
            if (enteringPlay) {
                views.restorePlayState = views.capturePlayState();
            } else {
                views.restorePlayState.run();
                views.restorePlayState = null;
                views.paused = false;
            }
            views.setSceneEditable(true);
            playBtn.background().set(enteringPlay ? UnityStyles.PLAY_GREEN : UnityStyles.BG_INPUT);
            pauseBtn.enabled(enteringPlay);
            pauseBtn.background().set(UnityStyles.BG_INPUT);
            views.game.setPlaying(enteringPlay);
            views.console.onPlayModeChanged(enteringPlay);
        });

        pauseBtn.onClick(e -> {
            if (views.restorePlayState == null) return;
            finishEditorInput(overlay);
            views.paused = !views.paused;
            views.setSceneEditable(!views.paused);
            pauseBtn.background().set(views.paused ? UnityStyles.BG_BUTTON_ACTIVE : UnityStyles.BG_INPUT);
            views.game.setPaused(views.paused);
        });

        Button stepBtn = transportButton("⏭");

        playGroup.addChild(playBtn);
        playGroup.addChild(pauseBtn);
        playGroup.addChild(stepBtn);
        return playGroup;
    }

    /**
     * Commits focused input and closes popups before the edit state changes.
     *
     * @param overlay host containing the editor input context and open menus
     */
    private static void finishEditorInput(OverlayLayer overlay) {
        if (overlay.uiContext() != null) overlay.uiContext().focusManager().clearFocus();
        overlay.applyQueuedMutations();
        for (Widget child : List.copyOf(overlay.children())) {
            if (child instanceof ContextMenu menu && menu.opened()) menu.close();
            if (child instanceof Popup popup && popup.opened()) popup.close();
        }
    }

    private static Button transportButton(String text) {
        Button button = new Button(text);
        button.themeEnabled(false);
        button.backgroundVisible(true);
        button.background().set(UnityStyles.BG_INPUT);
        button.borderVisible(true);
        button.borderColor().set(UnityStyles.BORDER_INPUT);
        button.radius(2.0f);
        button.focusRingVisible(false);
        button.focusable(false);
        button.textColor().set(UnityStyles.TEXT_PRIMARY);
        button.layout(style -> style.size(28.0f, 22.0f));
        return button;
    }

    private static Button layersButton() {
        Button layersBtn = new Button("Layers v");
        UnityStyles.styleButton(layersBtn);
        layersBtn.focusRingVisible(false);
        layersBtn.focusable(false);
        layersBtn.layout(style -> style.height(22.0f).padding(8.0f, 0.0f));
        return layersBtn;
    }

    /**
     * Layout preset button: Default, 2 by 3, and Reset Layout.
     */
    private static Button layoutButton(EditorShell shell) {
        Button layoutBtn = new Button("Default v");
        UnityStyles.styleButton(layoutBtn);
        layoutBtn.focusRingVisible(false);
        layoutBtn.focusable(false);
        layoutBtn.layout(style -> style.height(22.0f).padding(8.0f, 0.0f));

        layoutBtn.onClick(e -> {
            ContextMenu menu = new ContextMenu();
            UnityStyles.styleContextMenu(menu);
            float menuWidth = 130.0f;
            UnityStyles.addContextMenuItem(menu, "Default", true, menuWidth, () -> {
                shell.applyLayout("Default");
                layoutBtn.text("Default v");
            });
            UnityStyles.addContextMenuItem(menu, "2 by 3", true, menuWidth, () -> {
                shell.applyLayout("2 by 3");
                layoutBtn.text("2 by 3 v");
            });
            UnityStyles.addContextMenuSeparator(menu, menuWidth);
            UnityStyles.addContextMenuItem(menu, "Reset Layout", true, menuWidth, () -> {
                shell.applyLayout("Default");
                layoutBtn.text("Default v");
            });
            shell.overlay().addOverlay(menu);
            RectView b = layoutBtn.layoutBounds();
            menu.openAt(b.x() + b.width() - menuWidth, b.y() + b.height() + 2.0f);
        });
        return layoutBtn;
    }
}
