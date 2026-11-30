package dev.sixik.unigui.demo.ui.unity;

import dev.sixik.unigui.api.editor.CommandManager;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.editorkit.EditorProject;
import dev.sixik.unigui.editorkit.EditorTheme;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.interaction.TextInput;
import dev.sixik.unigui.widgets.navigation.Menu;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Connects the shared Project browser to the Unity demo's virtual assets and persisted prefabs. */
final class UnityEditorProjectView implements EditorProject.Model<UnityEditorProjectView.Entry>,
        EditorProject.Edits<UnityEditorProjectView.Entry> {
    /** Theme for application actions added to the Project menus. */
    private final EditorTheme theme = EditorTheme.unity();
    /** Prefab storage supplied by the demo screen. */
    private final UnityPrefabStore store;
    /** Folder containing real prefab assets. */
    private final Entry prefabs = new Entry(null, "Prefabs", "folder");
    /** Initial folder displayed when the demo opens. */
    private final Entry scenes = new Entry(null, "Scenes", "folder");
    /** Demo asset root and its editable virtual folders. */
    private final Entry assets = folder("Assets",
            folder("Materials", new Entry(null, "GroundGrid.mat", "material"),
                    new Entry(null, "PlayerMaterial.mat", "material")),
            prefabs, scenes,
            folder("Scripts", new Entry(null, "CameraController.cs", "script"),
                    new Entry(null, "GameManager.cs", "script"), new Entry(null, "PlayerController.cs", "script")),
            folder("Settings", new Entry(null, "ProjectSettings.asset", "script")),
            folder("Textures", new Entry(null, "GridTexture.png", "texture"),
                    new Entry(null, "SkyboxTexture.png", "texture")),
            folder("TutorialInfo", new Entry(null, "Readme.asset", "script")));
    /** Sample package root. */
    private final Entry packages = folder("Packages", new Entry(null, "UniGUI.core", "package"),
            new Entry(null, "UniGUI.docking", "package"));
    /** Standard browser mounted in the Project dock. */
    private final EditorProject<Entry> browser;
    /** Resolves the scene object for Create Prefab. */
    private Supplier<UnitySceneObject> selectedObject = () -> null;
    /** Resolves dragged scene objects from the Hierarchy. */
    private Function<DragPayload, UnitySceneObject> sourceObject = payload -> null;
    /** Sends the active prefab to the Inspector. */
    private Consumer<UnityPrefab> preview = prefab -> {};
    /** Places a prefab instance using the editor's scene actions. */
    private Consumer<UnityPrefab> place = prefab -> {};
    /** True when saving, renaming or deleting persisted assets is allowed. */
    private boolean assetWrites = true;
    /** True when prefab instances can be added to the scene. */
    private boolean sceneEditable = true;

    /**
     * Builds the reusable browser and loads the initial asset model.
     *
     * @param overlay shell overlay for Project menus
     * @param store storage used for real prefab assets
     */
    UnityEditorProjectView(OverlayLayer overlay, UnityPrefabStore store) {
        this.store = Objects.requireNonNull(store, "store");
        scenes.add(new Entry(scenes, "fwf", "folder"));
        scenes.add(new Entry(scenes, "SampleScene", "scene"));

        String loadError = loadPrefabs();
        browser = new EditorProject<>(Entry.class, this, overlay)
                .createMenu(this::populateCreateMenu)
                .contextMenu(this::populateContextMenu)
                .edits(this)
                .onSelectionChanged(item -> preview.accept(prefab(item)))
                .dragPayload(item -> {
                    UnityPrefab template = item.prefab;
                    return sceneEditable && template != null
                            ? DragPayload.of(template.id().toString(), UnityPrefab.DRAG_TYPE, template.name(), template)
                            : null;
                })
                .externalDrop(new EditorProject.ExternalDrop<>() {
                    /** {@inheritDoc} */
                    @Override
                    public boolean accepts(Entry folder, DragPayload payload) {
                        return assetWrites && sourceObject.apply(payload) != null;
                    }

                    /** {@inheritDoc} */
                    @Override
                    public void drop(Entry folder, DragPayload payload) {
                        savePrefab(sourceObject.apply(payload));
                    }
                });
        browser.openFolder(scenes);
        browser.select(scenes.children.get(0));
        browser.statusMessage(loadError);
    }

    /** @return the reusable widget mounted in the Project dock */
    EditorProject<Entry> browser() {
        return browser;
    }

    /**
     * Connects the browser to the other editor panes.
     *
     * @param selectedObject current active scene object
     * @param sourceObject validates a Hierarchy drag and resolves the source object
     * @param preview updates the Inspector's prefab preview
     * @param place adds a prefab instance to the scene
     */
    void connectPrefabs(Supplier<UnitySceneObject> selectedObject, Function<DragPayload, UnitySceneObject> sourceObject,
                        Consumer<UnityPrefab> preview, Consumer<UnityPrefab> place) {
        this.selectedObject = selectedObject;
        this.sourceObject = sourceObject;
        this.preview = preview;
        this.place = place;
    }

    /**
     * Updates editing permissions as Edit, Play and Pause change.
     *
     * @param assetWrites whether real prefab files can be changed
     * @param sceneEditable whether prefab instances can be placed
     */
    void setPrefabAccess(boolean assetWrites, boolean sceneEditable) {
        this.assetWrites = assetWrites;
        this.sceneEditable = sceneEditable;
        if (!assetWrites && browser.folder() == prefabs) browser.refresh();
    }

    /** @return whether prefab saving is available in the current mode */
    boolean canSavePrefabs() {
        return assetWrites;
    }

    /**
     * Saves the object and reveals its new entry in Assets/Prefabs.
     *
     * @param object scene subtree to capture, or null if nothing is selected
     */
    void savePrefab(UnitySceneObject object) {
        if (!assetWrites || object == null || object.scene() == null) return;
        String filename = uniqueName(prefabs, object.name() + UnityPrefabStore.EXTENSION);
        try {
            UnityPrefab prefab = UnityPrefab.capture(prefabName(filename), object);
            store.save(prefab);
            Entry entry = addPrefab(prefab, filename);
            browser.statusMessage(null);
            browser.refresh();
            browser.filter("");
            browser.select(entry);
        } catch (IOException failure) {
            reportError("Could not save prefab", failure);
        }
    }

    /** Clears a prefab selection when the scene or Hierarchy takes over the Inspector. */
    void clearPrefabSelection() {
        if (prefab(browser.selected()) != null) browser.select(null);
    }

    /**
     * Registers commands shared by the Assets menu and its Create submenu.
     *
     * @param commands shell command registry
     */
    void registerCommands(CommandManager commands) {
        for (Creation creation : Creation.values()) {
            commands.register(creation.id(), creation.label, () -> create(browser.folder(), creation))
                    .enabledWhen(() -> canCreate(creation));
        }
        commands.register("assets.place", "Add to Scene", () -> placePrefab(prefab(browser.selected())))
                .enabledWhen(() -> canPlace(prefab(browser.selected())));
        commands.register("assets.rename", "Rename", browser::renameSelected)
                .enabledWhen(browser::canRenameSelected);
        commands.register("assets.delete", "Delete", browser::deleteSelected)
                .enabledWhen(browser::canDeleteSelected);
        commands.register("assets.copyPath", "Copy Path", () -> copyPath(
                browser.selected() == null ? browser.folder() : browser.selected()));
        commands.register("assets.refresh", "Refresh", browser::refresh);
        browser.on(KeyPressedEvent.TYPE, event -> {
            if (event.phase() == EventPhase.CAPTURE || event.target() instanceof TextInput) return;
            if (event.keyCode() == KeyCodes.C && event.modifiers() == (KeyModifiers.ALT | KeyModifiers.CONTROL)) {
                commands.execute("assets.copyPath");
                event.cancel();
            } else if (event.keyCode() == KeyCodes.R && event.modifiers() == KeyModifiers.CONTROL) {
                commands.execute("assets.refresh");
                event.cancel();
            }
        });
    }

    /**
     * Adds the demo's live asset commands to the shell's top bar.
     *
     * @param menu top-level Assets definition
     */
    static void buildAssetsMenu(Menu menu) {
        menu.submenu("Create", create -> {
            for (Creation creation : Creation.values()) create.command(creation.id());
        }).separator().command("assets.place").separator().command("assets.rename").command("assets.delete")
                .command("assets.copyPath").command("assets.refresh");
    }

    /** {@inheritDoc} */
    @Override
    public List<Entry> roots() {
        return List.of(assets, packages);
    }

    /** {@inheritDoc} */
    @Override
    public List<Entry> children(Entry folder) {
        return folder.children;
    }

    /** {@inheritDoc} */
    @Override
    public String label(Entry item) {
        return item.name;
    }

    /** {@inheritDoc} */
    @Override
    public boolean isFolder(Entry item) {
        return item.children != null;
    }

    /** {@inheritDoc} */
    @Override
    public UiIcon icon(Entry item) {
        boolean empty = isFolder(item) && item.children.isEmpty();
        return (draw, x, y, size, tint) -> UnityIcons.drawProjectItemIcon(draw, item.type, empty, x, y, size, size);
    }

    /** {@inheritDoc} */
    @Override
    public boolean canRename(Entry item) {
        return item.parent != null && item != prefabs && (item.prefab == null || assetWrites);
    }

    /** {@inheritDoc} */
    @Override
    public void rename(Entry item, String label) {
        UnityPrefab prefab = item.prefab;
        String stem = prefab == null ? label : prefabName(label);
        String filename = prefab == null ? label : stem + UnityPrefabStore.EXTENSION;
        if (stem.isBlank() || item.name.equals(filename) || nameTaken(item.parent, filename, item)) return;
        if (prefab != null) {
            UnityPrefab updated = prefab.renamed(stem);
            try {
                store.save(updated);
            } catch (IOException failure) {
                reportError("Could not rename prefab", failure);
                return;
            }
            item.prefab = updated;
            browser.statusMessage(null);
        }
        item.name = filename;
        if (prefab != null && browser.selected() == item) preview.accept(item.prefab);
    }

    /** {@inheritDoc} */
    @Override
    public boolean canDelete(Entry item) {
        return canRename(item);
    }

    /** {@inheritDoc} */
    @Override
    public void delete(Entry item) {
        browser.statusMessage(null);
        remove(item);
    }

    /** {@inheritDoc} */
    @Override
    public void deleteSelection(List<Entry> items) {
        browser.statusMessage(null);
        items.forEach(this::remove);
    }

    /**
     * Deletes an entry after updating its backing file, if any.
     *
     * @param item approved entry, with fixed project roots excluded
     */
    private void remove(Entry item) {
        if (item.prefab != null) {
            try {
                store.delete(item.prefab);
            } catch (IOException failure) {
                reportError("Could not delete prefab", failure);
                return;
            }
        }
        item.parent.children.remove(item);
    }

    /**
     * Populates the shared browser's Create menu for the requested folder.
     *
     * @param menu popup receiving the actions
     * @param folder folder in which to create a virtual asset
     */
    private void populateCreateMenu(ContextMenu menu, Entry folder) {
        for (Creation creation : Creation.values()) {
            theme.addMenuItem(menu, creation.label, "", canCreate(creation), theme.menuWidth(),
                    () -> create(folder, creation));
        }
    }

    /**
     * Adds Unity actions beside the standard Open, Rename and Delete entries.
     *
     * @param menu popup receiving the actions
     * @param target entry or background that opened the menu
     */
    private void populateContextMenu(ContextMenu menu, EditorProject.Target<Entry> target) {
        Entry item = target.item();
        Entry folder = target.folder();
        float width = theme.menuWidth();
        ContextMenu create = new ContextMenu();
        theme.styleMenu(create);
        populateCreateMenu(create, folder);
        theme.addSubmenu(menu, "Create", true, width, create);
        UnityPrefab prefab = prefab(item);
        if (prefab != null) {
            theme.addMenuItem(menu, "Add to Scene", "", canPlace(prefab), width, () -> placePrefab(prefab));
        }
        Entry pathItem = item == null ? folder : item;
        theme.addMenuItem(menu, "Show in Explorer", "", true, width, () -> copyPath(pathItem));
        theme.addMenuItem(menu, "Copy Path", "Ctrl+Alt+C", true, width, () -> copyPath(pathItem));
        theme.addMenuSeparator(menu, width);
        theme.addMenuItem(menu, "Refresh", "Ctrl+R", true, width, browser::refresh);
        theme.addMenuItem(menu, "Reimport", "", true, width, browser::refresh);
        theme.addMenuItem(menu, "Reimport All", "", true, width, browser::refresh);
    }

    /**
     * Checks whether a command can create the requested asset.
     *
     * @param creation type of asset to create
     * @return whether a destination and, for a prefab, a writable source are available
     */
    private boolean canCreate(Creation creation) {
        return browser.folder() != null && (creation != Creation.PREFAB || assetWrites && selectedObject.get() != null);
    }

    /**
     * Creates a virtual asset in the folder or saves the selected object to Assets/Prefabs.
     *
     * @param folder destination for virtual assets
     * @param creation asset kind and default name
     */
    private void create(Entry folder, Creation creation) {
        if (folder == null || !canCreate(creation)) return;
        if (creation == Creation.PREFAB) {
            savePrefab(selectedObject.get());
            return;
        }
        Entry entry = new Entry(folder, uniqueName(folder, creation.filename), creation.type);
        folder.add(entry);
        browser.refresh();
        browser.select(entry);
        browser.renameSelected();
    }

    /**
     * Checks whether a prefab can be placed in the scene.
     *
     * @param prefab target template or null
     * @return whether the scene currently accepts the template
     */
    private boolean canPlace(UnityPrefab prefab) {
        return sceneEditable && prefab != null;
    }

    /**
     * Places a template if the scene accepts edits.
     *
     * @param prefab target template or null
     */
    private void placePrefab(UnityPrefab prefab) {
        if (canPlace(prefab)) place.accept(prefab);
    }

    /**
     * Copies the real prefab path or the virtual project path.
     *
     * @param item target entry
     */
    private void copyPath(Entry item) {
        var context = browser.uiContext();
        if (item == null || context == null || context.clipboard() == null) return;
        String path = item.prefab == null ? item.path() : store.path(item.prefab.id()).toString();
        context.clipboard().setText(path);
    }

    /**
     * Reads persisted prefabs into the Project model.
     *
     * @return load error to show in the footer, or null
     */
    private String loadPrefabs() {
        List<String> errors = new ArrayList<>();
        try {
            for (UnityPrefab prefab : store.load(file -> errors.add("Could not read " + file))) {
                addPrefab(prefab, uniqueName(prefabs, prefab.name() + UnityPrefabStore.EXTENSION));
            }
            return errors.isEmpty() ? null : String.join(", ", errors);
        } catch (IOException failure) {
            return "Could not open Assets/Prefabs: " + failure.getMessage();
        }
    }

    /**
     * Adds a persisted template to the model.
     *
     * @param prefab stored template
     * @param filename name displayed in the browser
     * @return new prefab entry
     */
    private Entry addPrefab(UnityPrefab prefab, String filename) {
        Entry entry = new Entry(prefabs, filename, "prefab");
        entry.prefab = prefab;
        prefabs.add(entry);
        return entry;
    }

    /**
     * Resolves the stored template from an asset entry.
     *
     * @param entry entry or null
     * @return template or null for other asset types
     */
    private static UnityPrefab prefab(Entry entry) {
        return entry == null ? null : entry.prefab;
    }

    /**
     * Removes an optional prefab suffix from a display name.
     *
     * @param filename user-supplied name with or without a suffix
     * @return logical prefab name
     */
    private static String prefabName(String filename) {
        String extension = UnityPrefabStore.EXTENSION;
        int stemLength = filename.length() - extension.length();
        return stemLength >= 0 && filename.regionMatches(true, stemLength, extension, 0, extension.length())
                ? filename.substring(0, stemLength).strip() : filename;
    }

    /**
     * Reports a failed persistence operation in the Project footer.
     *
     * @param action description of the operation
     * @param failure underlying error
     */
    private void reportError(String action, IOException failure) {
        browser.statusMessage(action + ": " + failure.getMessage());
    }

    /**
     * Generates a unique sibling name while preserving the file extension.
     *
     * @param folder destination folder
     * @param base preferred filename
     * @return available display name
     */
    private static String uniqueName(Entry folder, String base) {
        if (!nameTaken(folder, base, null)) return base;
        int dot = base.lastIndexOf('.');
        String stem = dot > 0 ? base.substring(0, dot) : base;
        String extension = dot > 0 ? base.substring(dot) : "";
        for (int index = 1; ; index++) {
            String candidate = stem + " " + index + extension;
            if (!nameTaken(folder, candidate, null)) return candidate;
        }
    }

    /**
     * Checks whether a filename is already used within a single folder.
     *
     * @param folder parent folder
     * @param name desired filename
     * @param except existing entry ignored during rename, or null
     * @return whether another entry uses the name, ignoring case
     */
    private static boolean nameTaken(Entry folder, String name, Entry except) {
        return folder.children.stream().anyMatch(entry -> entry != except && entry.name.equalsIgnoreCase(name));
    }

    /**
     * Constructs a sample folder and assigns its immediate children.
     *
     * @param name folder caption
     * @param children initial contents
     * @return unattached folder
     */
    private static Entry folder(String name, Entry... children) {
        Entry folder = new Entry(null, name, "folder");
        for (Entry child : children) folder.add(child);
        return folder;
    }

    /** Stable model entry whose identity survives a rename. */
    static final class Entry {
        /** Parent folder, or null for a root or an unmounted sample entry. */
        private Entry parent;
        /** Current display name. */
        private String name;
        /** Asset type used to choose the Unity icon. */
        private final String type;
        /** Mutable child list for folders, or null for files. */
        private final List<Entry> children;
        /** Backing template for a real prefab, or null for a virtual entry. */
        private UnityPrefab prefab;

        /**
         * Creates a browser entry.
         *
         * @param parent containing folder, or null
         * @param name display name
         * @param type asset kind
         */
        private Entry(Entry parent, String name, String type) {
            this.parent = parent;
            this.name = name;
            this.type = type;
            children = "folder".equals(type) ? new ArrayList<>() : null;
        }

        /**
         * Attaches an entry to this folder.
         *
         * @param child entry to attach
         */
        private void add(Entry child) {
            child.parent = this;
            children.add(child);
        }

        /** @return virtual path rooted at Assets or Packages */
        private String path() {
            return parent == null ? name : parent.path() + "/" + name;
        }
    }

    /** Asset creation commands shared by the Project and Assets menus. */
    private enum Creation {
        /** Empty virtual folder. */
        FOLDER("Folder", "New Folder", "folder"),
        /** Sample C# script. */
        SCRIPT("C# Script", "NewBehaviourScript.cs", "script"),
        /** Sample shader. */
        SHADER("Shader", "NewShader.shader", "script"),
        /** Sample material. */
        MATERIAL("Material", "New Material.mat", "material"),
        /** Sample scene. */
        SCENE("Scene", "New Scene.unity", "scene"),
        /** Persistent template captured from a selected object. */
        PREFAB("Prefab", null, null),
        /** Sample audio mixer. */
        AUDIO_MIXER("Audio Mixer", "NewAudioMixer.mixer", "package");

        /** Label used in creation menus. */
        private final String label;
        /** Default display name for virtual entries. */
        private final String filename;
        /** Model type for virtual entries. */
        private final String type;

        /**
         * Defines a menu action and its virtual asset metadata.
         *
         * @param label menu caption
         * @param filename filename, or null for a captured prefab
         * @param type asset kind, or null for a captured prefab
         */
        Creation(String label, String filename, String type) {
            this.label = label;
            this.filename = filename;
            this.type = type;
        }

        /** @return command ID shared by the Assets menu and the registry */
        private String id() {
            return "assets.create." + name();
        }
    }
}
