package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.editor.CommandManager;
import dev.sixik.unigui.api.editor.KeyBinding;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.docking.DockLayoutSnapshot;
import dev.sixik.unigui.widgets.docking.DockPane;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Popup;
import dev.sixik.unigui.widgets.feedback.WindowWidget;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextArea;
import dev.sixik.unigui.widgets.interaction.TextInput;
import dev.sixik.unigui.widgets.navigation.Menu;
import dev.sixik.unigui.widgets.navigation.MenuItem;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Docked editor with named layouts, command menus, a Window menu and an optional toolbar.
 *
 * <pre>{@code
 * EditorShell shell = EditorShell.builder()
 *         .panel(new EditorShell.Panel("view", "View", EditorWorkspace.Slot.CENTER, overlay -> viewport))
 *         .panel(new EditorShell.Panel("properties", "Properties", EditorWorkspace.Slot.RIGHT,
 *                 overlay -> inspector.content()))
 *         .layout("Default", () -> new EditorLayout().center("view").right(0.3f, "properties").build())
 *         .build();
 * }</pre>
 */
@AiDoc(summary = "Docked editor shell with named panes, command menus and keyboard shortcuts.",
        purpose = "Register each pane with a stable ID and a factory that gets the shared OverlayLayer. Use Builder.menu(name, menu -> ...) to add command IDs, actions, separators and cascading submenus. Register shortcuts in CommandManager. The Window menu reopens registered panes and also displays entries configured by the application. A shell retains pane content across preset changes. Mount root() in a UniScreen.",
        related = {"Menu", "MenuItem", "EditorLayout", "EditorTheme", "EditorInspector", "EditorProject", "TerrainEditorScreen"},
        examples = @AiDoc.Example(title = "Create a docked workspace", code = EditorShell.EXAMPLE))
@WikiPage(title = "EditorShell", slug = "editor-shell", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.editor-shell.summary>", order = 10)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.editor-shell.overview>", order = 10)
@WikiSection(title = "<key:editor.kit.editor-shell.menus.title>",
        markdown = "<key:editor.kit.editor-shell.menus>", order = 20)
@WikiLink(label = "EditorLayout", target = "page:editor-layout")
@WikiLink(label = "Menu", target = "page:menu")
@WikiLink(label = "EditorTheme", target = "page:editor-theme")
@WikiLink(label = "EditorInspector", target = "page:editor-inspector")
@WikiLink(label = "EditorProject", target = "page:editor-project")
@WikiLink(label = "Terrain Editor Demo", target = "page:terrain-editor-demo")
@WikiExample(title = "Create a docked workspace", code = EditorShell.EXAMPLE)
@WikiExample(title = "<key:editor.kit.editor-shell.menus.example>", code = EditorShell.MENU_EXAMPLE, order = 20)
public final class EditorShell {
    /**
     * Shared documentation example with two panes and a keyboard command.
     */
    static final String EXAMPLE = """
            CommandManager commands = new CommandManager();
            commands.register("refresh", "Refresh", this::refreshPreview);
            commands.bind("refresh", KeyCodes.R, KeyModifiers.CONTROL);
            EditorShell shell = EditorShell.builder().commands(commands)
                    .panel(new EditorShell.Panel("view", "Preview", EditorWorkspace.Slot.CENTER,
                            overlay -> preview))
                    .panel(new EditorShell.Panel("properties", "Inspector", EditorWorkspace.Slot.RIGHT,
                            overlay -> inspector.content()))
                    .layout("Default", () -> new EditorLayout().center("view").right(0.3f, "properties").build())
                    .menu("View", "refresh")
                    .build();
            Widget root = shell.root();
            """;
    /**
     * Example of grouping actions and linking commands to a menu bar.
     */
    static final String MENU_EXAMPLE = """
            EditorShell shell = EditorShell.builder().commands(commands)
                    .menu("File", menu -> menu.command("save")
                            .separator()
                            .action("Close Editor", this::closeEditor))
                    .menu("Edit", "undo", "redo")
                    .menu("Window", menu -> menu.submenu("Layouts", layouts -> layouts
                            .action("Reset Layout", this::resetLayout)))
                    .build();
            """;
    /**
     * Top-level menu that automatically lists registered panels.
     */
    private static final String WINDOW_MENU = "Window";
    /**
     * Control chords that text controls use for their own editing.
     */
    private static final Set<Integer> TEXT_EDITING_KEYS = Set.of(KeyCodes.Z, KeyCodes.Y, KeyCodes.C, KeyCodes.V,
            KeyCodes.X, KeyCodes.A);
    /**
     * Shared key and command dispatcher.
     */
    private final CommandManager commands;
    /**
     * Visual configuration for the shell and menus.
     */
    private final EditorTheme theme;
    /**
     * Retained panes in Window menu order.
     */
    private final List<Panel> panels;
    /**
     * Presets indexed by their display names.
     */
    private final Map<String, Supplier<DockLayoutSnapshot>> layouts;
    /**
     * Snapshot of the items under each top-level menu.
     */
    private final Map<String, List<MenuItem>> menus = new LinkedHashMap<>();
    private final Map<String, DockLayoutSnapshot> arrangements = new HashMap<>();
    /**
     * Menus whose entries may change after the shell is built.
     */
    private final List<Supplier<List<Menu>>> menuSources;
    /**
     * Additional scope applied to the focus path.
     */
    private final Predicate<Widget> shortcutScope;
    /**
     * Whether chords that text controls do not use also work while typing.
     */
    private final boolean shortcutsInTextFields;
    /**
     * Root to mount in the hosting screen.
     */
    private final StackPanel root = new StackPanel();
    /**
     * Dock for workspace panes.
     */
    private final DockingRoot dock = new DockingRoot();
    /**
     * Host for menus and floating widgets.
     */
    private final OverlayLayer overlay = new OverlayLayer();
    /**
     * Manages pane identities and reopens panes.
     */
    private final EditorWorkspace workspace = new EditorWorkspace(dock, overlay);
    /**
     * Most recently opened top-level menu for this shell.
     */
    private ContextMenu openedMenu;
    /**
     * Last applied preset, or empty while using an unnamed layout.
     */
    private String currentLayout = "";

    /**
     * Creates the panels and assembles the editor root.
     *
     * @param builder configuration used to assemble the editor
     */
    private EditorShell(Builder builder) {
        commands = builder.commands;
        theme = builder.theme;
        panels = List.copyOf(builder.panels.values());
        layouts = new LinkedHashMap<>(builder.layouts);
        builder.menus.forEach((name, menu) -> menus.put(name, menu.copy().items()));
        menuSources = List.copyOf(builder.menuSources);
        shortcutScope = builder.shortcutScope;
        shortcutsInTextFields = builder.shortcutsInTextFields;
        for (Panel panel : panels) {
            Widget content = panel.content.apply(overlay);
            DockPane pane = panel.slot == EditorWorkspace.Slot.CENTER
                    ? DockPane.document(panel.id, panel.title, content) : DockPane.tool(panel.id, panel.title, content);
            workspace.register(pane.icon(panel.icon).closable(panel.closable), panel.slot, panel.share);
        }
        theme.styleDock(dock);
        if (layouts.isEmpty()) panels.forEach(panel -> openPanel(panel.id));
        else applyLayout(layouts.keySet().iterator().next());

        root.focusable(true);
        root.on(KeyPressedEvent.TYPE, event -> {
            // Text controls may consume a chord, so theirs are offered before delivery; the focused pane goes first otherwise.
            if ((event.phase() == EventPhase.CAPTURE) != typing(event.target())) return;
            if (handleKey(event.keyCode(), event.modifiers(), event.target())) event.cancel();
        });
        Widget menu = menuBar(builder);
        if (builder.documentBar != null) {
            VBox top = new VBox();
            top.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
            top.addChild(menu);
            top.addChild(builder.documentBar.apply(this));
            top.applyQueuedMutations();
            menu = top;
        }
        HBox toolbar = builder.toolbar.values().stream().allMatch(List::isEmpty) ? null
                : bar(theme.toolbarHeight(), 8.0f, builder.toolbar);
        workspace.assemble(root, theme.workspaceBackground(), menu, toolbar == null ? null : theme.separator(),
                toolbar, builder.statusBar.values().stream().allMatch(List::isEmpty) ? null
                        : bar(theme.statusBarHeight(), 12.0f, builder.statusBar));
    }

    /**
     * Starts configuring a new editor shell.
     *
     * @return a new editor configuration
     */
    @WikiMethod(order = 10, summary = "Starts a shell builder for panels, layouts, menus and toolbar groups.")
    @WikiReturn("a new builder")
    @AiDoc(order = 10, summary = "Starts a shell builder for panels, layouts, menus and toolbar groups.")
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Checks whether the focus owner is a text control or a part of one.
     *
     * @param target focused widget
     * @return whether pressed keys edit text
     */
    private static boolean typing(Widget target) {
        for (Widget widget = target; widget != null; widget = widget.parent()) {
            if (widget instanceof TextInput || widget instanceof TextArea) return true;
        }
        return false;
    }

    /**
     * Checks whether a chord has no meaning for text controls: it has Ctrl, Alt or Super and is not an editing key.
     *
     * @param binding shortcut
     * @return whether the shortcut may run while a text control is focused
     */
    private static boolean worksInTextFields(KeyBinding binding) {
        boolean control = KeyModifiers.has(binding.modifiers(), KeyModifiers.CONTROL);
        boolean chord = control || KeyModifiers.has(binding.modifiers(), KeyModifiers.ALT)
                || KeyModifiers.has(binding.modifiers(), KeyModifiers.SUPER);
        return chord && !(control && TEXT_EDITING_KEYS.contains(binding.keyCode()));
    }

    /**
     * Checks whether this focus path allows editor shortcuts.
     *
     * @param target focused widget
     * @return whether the editor may handle the focus owner's key
     */
    private boolean allowsShortcut(Widget target) {
        for (Widget widget = target; widget != null; widget = widget.parent()) {
            if (widget instanceof ContextMenu || widget instanceof Popup
                    || widget instanceof WindowWidget window && window.modal()
                    || !shortcutScope.test(widget)) return false;
        }
        return true;
    }

    /**
     * Creates a bar with the shared toolbar padding.
     *
     * @param height  bar height in UI units
     * @param spacing gap between controls in UI units
     * @return shared horizontal bar layout
     */
    private static HBox bar(float height, float spacing) {
        HBox bar = new HBox();
        bar.spacing(spacing);
        bar.layout(style -> style.widthPercent(100.0f).height(height).padding(8.0f, 0.0f, 8.0f, 0.0f)
                .alignItems(Align.CENTER).flexGrow(0.0f).flexShrink(0.0f));
        return bar;
    }

    /**
     * Creates a flexible separator between toolbar groups.
     *
     * @return invisible flexible gap between controls
     */
    private static Box spacer() {
        Box spacer = new Box();
        spacer.themeEnabled(false);
        spacer.layout(style -> style.flexGrow(1.0f).height(1.0f));
        return spacer;
    }

    /**
     * Exposes the widget to mount in an editor screen.
     *
     * @return root widget that can be mounted in a screen
     */
    @WikiMethod(order = 20, summary = "Returns the retained root for mounting in a screen.")
    @WikiReturn("the root widget")
    @AiDoc(order = 20, summary = "Returns the retained root for mounting in a screen.")
    public Widget root() {
        return root;
    }

    /**
     * Exposes the overlay shared by the panels.
     *
     * @return per-editor overlay for popups and floating widgets
     */
    public OverlayLayer overlay() {
        return overlay;
    }

    /**
     * Exposes the current appearance for controls provided by a toolbar or panel.
     *
     * @return theme used to build this editor
     */
    @WikiMethod(summary = "Returns the theme used by this editor shell.")
    @WikiReturn("the current editor theme")
    @AiDoc(summary = "Returns the theme for creating matching toolbar and panel controls.")
    public EditorTheme theme() {
        return theme;
    }

    /**
     * Exposes the editor's docking widget.
     *
     * @return dock for this editor
     */
    public DockingRoot dock() {
        return dock;
    }

    /**
     * Exposes the shared registry for registering or invoking actions.
     *
     * @return command registry used by menus and shortcuts
     */
    public CommandManager commands() {
        return commands;
    }

    /**
     * Reports the current preset name.
     *
     * @return last applied preset name, or empty for an unnamed layout
     */
    public String currentLayout() {
        return currentLayout;
    }

    /**
     * Lists the available layout presets.
     *
     * @return preset names in registration order
     */
    public List<String> layoutNames() {
        return List.copyOf(layouts.keySet());
    }

    /**
     * Shows another layout and remembers the arrangement of the one being left. Returning to it restores that
     * arrangement; {@link #applyLayout(String)} resets it to the preset.
     *
     * @param name registered preset name
     * @throws IllegalArgumentException if the name or a referenced pane is unknown
     */
    @WikiMethod(order = 35, summary = "<key:editor.kit.editor-shell.switch_layout>")
    @AiDoc(order = 35, summary = "Switches to a layout while keeping the user's arrangement of the previous one.")
    public void switchLayout(String name) {
        if (name.equals(currentLayout)) return;
        if (!layouts.containsKey(name)) throw new IllegalArgumentException("Unknown layout '" + name + "'");
        if (!currentLayout.isEmpty()) arrangements.put(currentLayout, dock.manager().snapshot());
        DockLayoutSnapshot arrangement = arrangements.get(name);
        workspace.restore(arrangement == null ? layouts.get(name).get() : arrangement);
        currentLayout = name;
    }

    /**
     * Reports the user's arrangement of every layout that was shown, including the current one, so an application can
     * save them between sessions.
     *
     * @return arrangements by preset name
     */
    public Map<String, DockLayoutSnapshot> arrangements() {
        Map<String, DockLayoutSnapshot> all = new java.util.LinkedHashMap<>(arrangements);
        if (!currentLayout.isEmpty()) all.put(currentLayout, dock.manager().snapshot());
        return all;
    }

    /**
     * Gives a preset a saved arrangement: it is shown the next time the preset is switched to (at once if the preset is
     * current). An arrangement that no longer fits the registered panels is dropped and the preset stays.
     *
     * @param name     registered preset name
     * @param snapshot saved arrangement
     * @return whether the arrangement was accepted
     */
    public boolean arrangement(String name, DockLayoutSnapshot snapshot) {
        if (!layouts.containsKey(name) || snapshot == null || snapshot.root() == null) return false;
        DockLayoutSnapshot before = dock.manager().snapshot();
        try {
            // Проверка: раскладка ссылается только на известные панели.
            workspace.restore(snapshot);
        } catch (RuntimeException unfit) {
            workspace.restore(before);
            return false;
        }
        if (!name.equals(currentLayout)) workspace.restore(before);
        arrangements.put(name, snapshot);
        return true;
    }

    /**
     * Applies the selected preset to all registered panes.
     *
     * @param name registered preset name
     * @throws IllegalArgumentException if the name or a referenced pane is unknown
     */
    @WikiMethod(order = 30, summary = "Applies a preset by its registered name.")
    @AiDoc(order = 30, summary = "Applies a preset by its registered name.")
    public void applyLayout(String name) {
        Supplier<DockLayoutSnapshot> layout = layouts.get(name);
        if (layout == null) throw new IllegalArgumentException("Unknown layout '" + name + "'");
        workspace.restore(layout.get());
        arrangements.remove(name);
        currentLayout = name;
    }

    /**
     * Restores an application-provided saved arrangement.
     *
     * @param snapshot layout referring to registered panels
     */
    @WikiMethod(order = 40, summary = "Restores an arrangement against the retained panels.")
    @AiDoc(order = 40, summary = "Restores an arrangement against the retained panels.")
    public void restoreLayout(DockLayoutSnapshot snapshot) {
        workspace.restore(snapshot);
        currentLayout = "";
    }

    /**
     * Lists the registered panels.
     *
     * @return panel descriptors in registration order
     */
    public List<Panel> panels() {
        return panels;
    }

    /**
     * Checks whether a pane is currently part of the layout.
     *
     * @param id registered pane ID
     * @return whether the pane is open
     */
    public boolean isOpen(String id) {
        return workspace.isOpen(id);
    }

    /**
     * Opens a pane or selects its current tab.
     *
     * @param id registered pane ID to open or select
     */
    public void openPanel(String id) {
        workspace.open(id);
    }

    /**
     * Closes a pane if it allows closing.
     *
     * @param id pane ID to close if closable
     */
    public void closePanel(String id) {
        workspace.close(id);
    }

    /**
     * Builds a menu using the current command labels, shortcuts, availability and check state.
     *
     * @param name top-level menu label
     * @return unattached popup menu
     */
    @WikiMethod(order = 50, summary = "<key:editor.kit.editor-shell.menus.build>")
    @WikiReturn("<key:editor.kit.editor-shell.menus.popup>")
    @AiDoc(order = 50, summary = "Builds the requested editor menu from its configuration and current commands.")
    public ContextMenu buildMenu(@WikiParameter(description = "<key:editor.kit.editor-shell.menus.name>") String name) {
        ContextMenu menu = newPopupMenu();
        float width = theme.menuWidth();
        if (WINDOW_MENU.equals(name)) {
            for (Panel panel : panels) {
                theme.addMenuItem(menu, panel.title, "", true, width, () -> openPanel(panel.id));
            }
        }
        addMenuItems(menu, menuItems(name), width);
        return menu;
    }

    /**
     * Collects the entries declared for a menu and the current entries of the menu sources.
     *
     * @param name top-level menu label
     * @return entries in display order
     */
    private List<MenuItem> menuItems(String name) {
        List<MenuItem> items = new ArrayList<>(menus.getOrDefault(name, List.of()));
        for (Supplier<List<Menu>> source : menuSources) {
            for (Menu menu : source.get()) if (menu.label().equals(name)) items.addAll(menu.items());
        }
        return items;
    }

    /**
     * Lists the menu bar labels: declared menus, then menus of the sources, then Window unless it was placed earlier.
     *
     * @return labels in display order
     */
    private Set<String> menuNames() {
        Set<String> names = new LinkedHashSet<>(menus.keySet());
        for (Supplier<List<Menu>> source : menuSources) for (Menu menu : source.get()) names.add(menu.label());
        names.add(WINDOW_MENU);
        return names;
    }

    /**
     * Runs the command bound to a chord if the focus owner leaves this chord to the editor.
     *
     * @param keyCode   pressed key
     * @param modifiers pressed modifiers
     * @param target    focused widget or {@code null}
     * @return whether an enabled command ran
     */
    public boolean handleKey(int keyCode, int modifiers, Widget target) {
        if (!allowsShortcut(target)) return false;
        if (typing(target) && !(shortcutsInTextFields && worksInTextFields(KeyBinding.of(keyCode, modifiers)))) {
            return false;
        }
        return commands.handleKey(keyCode, modifiers);
    }

    /**
     * Creates a fresh popup styled by the active editor theme.
     *
     * @return empty popup
     */
    private ContextMenu newPopupMenu() {
        ContextMenu menu = new ContextMenu();
        theme.styleMenu(menu);
        return menu;
    }

    /**
     * Builds the configured rows and separates consecutive groups of available entries.
     *
     * @param popup popup receiving the rows
     * @param items menu item definitions in display order
     * @param width row width in UI units
     */
    private void addMenuItems(ContextMenu popup, List<MenuItem> items, float width) {
        boolean separatorPending = popup.itemCount() > 0;
        for (MenuItem item : items) {
            if (item.kind() == MenuItem.Kind.SEPARATOR) {
                separatorPending = popup.itemCount() > 0;
                continue;
            }
            if (item.kind() == MenuItem.Kind.COMMAND
                    && (item.commandId().isEmpty() || commands.command(item.commandId()).isEmpty())) continue;
            if (separatorPending) {
                theme.addMenuSeparator(popup, width);
                separatorPending = false;
            }
            String label = item.resolvedLabel(commands);
            boolean enabled = item.resolvedEnabled(commands);
            if (item.kind() == MenuItem.Kind.SUBMENU) {
                ContextMenu submenu = newPopupMenu();
                if (item.submenu() != null) addMenuItems(submenu, item.submenu().items(), width);
                theme.addSubmenu(popup, label, enabled && submenu.itemCount() > 0, width, submenu);
            } else {
                if (item.resolvedChecked(commands)) label = "✓ " + label;
                theme.addMenuItem(popup, label, item.resolvedShortcutText(commands), enabled, width,
                        () -> item.activate(commands));
            }
        }
    }

    /**
     * Shows a command menu below the anchor.
     *
     * @param name   top-level menu label
     * @param anchor trigger bounds in root UI units
     */
    public void openMenu(String name, RectView anchor) {
        ContextMenu menu = buildMenu(name);
        if (openedMenu != null) openedMenu.close();
        openedMenu = menu;
        overlay.addOverlay(menu);
        overlay.applyQueuedMutations();
        menu.openAt(anchor.x(), anchor.y() + anchor.height() + 2.0f);
    }

    /**
     * Assembles the editor's top-level command menus.
     *
     * @param builder leading and trailing widgets plus editor title
     * @return top bar in menu registration order
     */
    private HBox menuBar(Builder builder) {
        HBox bar = bar(theme.menuBarHeight(), 8.0f);
        builder.leading.forEach(factory -> bar.addChild(factory.apply(this)));
        for (String name : menuNames()) {
            Button button = theme.menuButton(name);
            button.onClick(event -> openMenu(name, button.layoutBounds()));
            bar.addChild(button);
        }
        if (!builder.title.isEmpty()) bar.addChild(theme.title(builder.title));
        bar.addChild(spacer());
        builder.trailing.forEach(factory -> bar.addChild(factory.apply(this)));
        bar.applyQueuedMutations();
        return bar;
    }

    /**
     * Places widgets within their configured groups.
     *
     * @param height  bar height in UI units
     * @param spacing gap between controls in UI units
     * @param groups  widget factories by position
     * @return bar with flexible gaps between groups
     */
    private HBox bar(float height, float spacing, Map<Toolbar, List<Function<EditorShell, Widget>>> groups) {
        HBox bar = bar(height, spacing);
        for (Toolbar group : Toolbar.values()) {
            if (group != Toolbar.LEFT) bar.addChild(spacer());
            groups.get(group).forEach(factory -> bar.addChild(factory.apply(this)));
        }
        bar.applyQueuedMutations();
        return bar;
    }

    /**
     * Toolbar and status bar groups from the left edge to the right edge.
     */
    public enum Toolbar {
        /**
         * Leading controls.
         */
        LEFT,
        /**
         * Controls between the two flexible spaces.
         */
        CENTER,
        /**
         * Trailing controls.
         */
        RIGHT
    }

    /**
     * Describes a panel that the shell creates once and retains across layouts.
     *
     * @param id       unique persistent pane ID used in snapshots
     * @param title    text shown in the tab and Window menu
     * @param slot     preferred area when reopened
     * @param share    preferred fraction of the split when reopened
     * @param icon     tab icon
     * @param closable whether the pane can be closed individually
     * @param content  creates the pane once with access to the editor overlay
     */
    public record Panel(String id, String title, EditorWorkspace.Slot slot, float share, UiIcon icon,
                        boolean closable, Function<OverlayLayer, ? extends Widget> content) {
        /**
         * Validates the panel descriptor.
         *
         * @param id       unique persistent pane ID
         * @param title    pane label
         * @param slot     reopening region
         * @param share    finite preferred split share
         * @param icon     tab icon
         * @param closable whether the pane can be closed
         * @param content  factory for the retained widget
         */
        public Panel {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("Panel ID must not be blank");
            id = id.trim();
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(slot, "slot");
            Objects.requireNonNull(icon, "icon");
            Objects.requireNonNull(content, "content");
            if (!Float.isFinite(share)) throw new IllegalArgumentException("Panel share must be finite");
        }

        /**
         * Creates a closable pane without a tab icon.
         *
         * @param id      unique pane ID
         * @param title   pane label
         * @param slot    reopening region
         * @param content factory for the retained pane content
         */
        public Panel(String id, String title, EditorWorkspace.Slot slot, Function<OverlayLayer, ? extends Widget> content) {
            this(id, title, slot, 0.25f, UiIcon.NONE, true, content);
        }
    }

    /**
     * Configures a shell before mounting it in a screen.
     */
    public static final class Builder {
        /**
         * Registered panes by stable ID.
         */
        private final Map<String, Panel> panels = new LinkedHashMap<>();
        /**
         * Layout presets in registration order.
         */
        private final Map<String, Supplier<DockLayoutSnapshot>> layouts = new LinkedHashMap<>();
        /**
         * Mutable menu definitions in display order.
         */
        private final Map<String, Menu> menus = new LinkedHashMap<>();
        /**
         * Widgets before the first menu.
         */
        private final List<Function<EditorShell, Widget>> leading = new ArrayList<>();
        /**
         * Widgets after the title and spacer.
         */
        private final List<Function<EditorShell, Widget>> trailing = new ArrayList<>();
        /**
         * Widget factories for each toolbar group.
         */
        private final Map<Toolbar, List<Function<EditorShell, Widget>>> toolbar = new EnumMap<>(Toolbar.class);
        /**
         * Widget factories for each status bar group.
         */
        private final Map<Toolbar, List<Function<EditorShell, Widget>>> statusBar = new EnumMap<>(Toolbar.class);
        /**
         * Suppliers of menus that follow the application's state.
         */
        private final List<Supplier<List<Menu>>> menuSources = new ArrayList<>();
        /**
         * Commands shared by this editor's panels.
         */
        private CommandManager commands = new CommandManager();
        /**
         * Styles used to assemble the editor.
         */
        private EditorTheme theme = EditorTheme.unity();
        /**
         * Optional top-bar title.
         */
        private String title = "";
        /**
         * Additional scope applied to the event target and its ancestors.
         */
        private Predicate<Widget> shortcutScope = widget -> true;
        /**
         * Whether chords unused by text controls also work while typing.
         */
        private boolean shortcutsInTextFields;
        private Function<EditorShell, Widget> documentBar;

        /**
         * Initializes an empty configuration with default styling.
         */
        private Builder() {
            for (Toolbar group : Toolbar.values()) {
                toolbar.put(group, new ArrayList<>());
                statusBar.put(group, new ArrayList<>());
            }
        }

        /**
         * Sets the command registry used by this shell.
         *
         * @param value command registry for menu entries and shortcuts
         * @return this builder
         */
        public Builder commands(CommandManager value) {
            commands = Objects.requireNonNull(value, "commands");
            return this;
        }

        /**
         * Sets the shell's appearance.
         *
         * @param value visual appearance of the shell
         * @return this builder
         */
        public Builder theme(EditorTheme value) {
            theme = Objects.requireNonNull(value, "theme");
            return this;
        }

        /**
         * Sets the title shown in the menu bar.
         *
         * @param value title shown next to the menus
         * @return this builder
         */
        public Builder title(String value) {
            title = Objects.requireNonNull(value, "title");
            return this;
        }

        /**
         * Registers a panel for use in layouts and the Window menu.
         *
         * @param panel descriptor for one pane
         * @return this builder
         * @throws IllegalArgumentException if the pane ID is already registered
         */
        public Builder panel(Panel panel) {
            if (panels.putIfAbsent(panel.id, panel) != null) {
                throw new IllegalArgumentException("Duplicate panel id: " + panel.id);
            }
            return this;
        }

        /**
         * Registers a named layout preset.
         *
         * @param name     unique layout label
         * @param snapshot supplier used every time the preset is applied
         * @return this builder
         * @throws IllegalArgumentException if the name is blank or already registered
         */
        public Builder layout(String name, Supplier<DockLayoutSnapshot> snapshot) {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("Layout name must not be blank");
            if (layouts.putIfAbsent(name, Objects.requireNonNull(snapshot, "snapshot")) != null) {
                throw new IllegalArgumentException("Duplicate layout: " + name);
            }
            return this;
        }

        /**
         * Adds a top-level menu or appends commands to it. Declare Window with no IDs to place it in the menu order.
         *
         * @param name displayed menu label
         * @param ids  command IDs in menu order
         * @return this builder
         * @throws IllegalArgumentException if the name is blank
         */
        public Builder menu(String name, String... ids) {
            List<String> commands = List.of(ids);
            return menu(name, menu -> commands.forEach(menu::command));
        }

        /**
         * Creates or extends a top-level menu in the order of its first declaration.
         * Window includes the registered panels before the configured items.
         *
         * @param name      displayed menu label
         * @param configure adds actions, command IDs, separators or submenus
         * @return this builder
         * @throws IllegalArgumentException if the name is blank
         * @throws NullPointerException     if the configuration callback is null
         */
        @AiDoc(summary = "Configures a top-level editor menu and appends to an existing menu of the same name.")
        public Builder menu(String name, Consumer<Menu> configure) {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("Invalid editor menu: " + name);
            Objects.requireNonNull(configure, "configure").accept(menus.computeIfAbsent(name, Menu::new));
            return this;
        }

        /**
         * Appends the entries of an existing menu definition under its label.
         * The shell copies the menu when built.
         *
         * @param menu menu model to include
         * @return this builder
         * @throws NullPointerException if the menu is null
         */
        @AiDoc(summary = "Includes an existing Menu definition in the editor menu bar.")
        public Builder menu(Menu menu) {
            List<MenuItem> entries = List.copyOf(Objects.requireNonNull(menu, "menu").items());
            return menu(menu.label(), target -> entries.forEach(target::item));
        }

        /**
         * Adds menus read again each time a popup opens. The menu bar lists the labels known when the shell is built,
         * after the panels are created, so panels can contribute commands to them.
         *
         * @param source supplies menus in display order
         * @return this builder
         */
        public Builder menusFrom(Supplier<List<Menu>> source) {
            menuSources.add(Objects.requireNonNull(source, "source"));
            return this;
        }

        /**
         * Runs shortcuts while a text control is focused if the control has no use for them. Chords such as Ctrl+S
         * work there, while plain keys and Ctrl+Z, Y, C, V, X and A stay with the text.
         *
         * @return this builder
         */
        public Builder shortcutsInTextFields() {
            shortcutsInTextFields = true;
            return this;
        }

        /**
         * Filters shortcuts by the focused widget's ancestry.
         *
         * @param filter additional shortcut scope applied to each focus ancestor
         * @return this builder
         */
        public Builder shortcutScope(Predicate<Widget> filter) {
            shortcutScope = Objects.requireNonNull(filter, "filter");
            return this;
        }

        /**
         * Appends an accessory before the menu buttons.
         *
         * @param factory creates a widget before the menus
         * @return this builder
         */
        public Builder menuBarLeading(Function<EditorShell, Widget> factory) {
            leading.add(Objects.requireNonNull(factory, "factory"));
            return this;
        }

        /**
         * Appends an accessory after the menu bar spacer.
         *
         * @param factory creates a widget at the end of the menu bar
         * @return this builder
         */
        public Builder menuBarTrailing(Function<EditorShell, Widget> factory) {
            trailing.add(Objects.requireNonNull(factory, "factory"));
            return this;
        }

        /**
         * Appends a widget to the selected toolbar group.
         *
         * @param group   toolbar position
         * @param factory creates a widget for that group
         * @return this builder
         */
        public Builder toolbar(Toolbar group, Function<EditorShell, Widget> factory) {
            toolbar.get(group).add(Objects.requireNonNull(factory, "factory"));
            return this;
        }

        /**
         * Places a full-width widget between the menu bar and the toolbar, usually the tabs of open documents.
         *
         * @param factory creates the widget
         * @return this builder
         */
        public Builder documentBar(Function<EditorShell, Widget> factory) {
            documentBar = Objects.requireNonNull(factory, "factory");
            return this;
        }

        /**
         * Appends a widget to the status bar below the workspace. The bar appears when it has at least one widget.
         *
         * @param group   status bar position
         * @param factory creates a widget for that group
         * @return this builder
         */
        public Builder statusBar(Toolbar group, Function<EditorShell, Widget> factory) {
            statusBar.get(group).add(Objects.requireNonNull(factory, "factory"));
            return this;
        }

        /**
         * Creates the configured editor shell.
         *
         * @return assembled editor with its first layout applied
         */
        public EditorShell build() {
            return new EditorShell(this);
        }
    }
}
