package dev.sixik.unigui.demo.ui.editor;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.editor.CommandManager;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editorkit.EditorHierarchy;
import dev.sixik.unigui.editorkit.EditorLayout;
import dev.sixik.unigui.editorkit.EditorProject;
import dev.sixik.unigui.editorkit.EditorSelection;
import dev.sixik.unigui.editorkit.EditorShell;
import dev.sixik.unigui.editorkit.EditorTheme;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.editorkit.HierarchyDrag;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Checkbox;

import java.util.List;
import java.util.Set;

/** A small Editor Kit demo for adding, moving and removing widgets in a UI hierarchy. */
public final class UiLayoutDemoScreen {
    /** Command shared by the delete button and keyboard shortcut. */
    private static final String DELETE = "layout.delete";

    /** Keeps screen construction in the factory methods. */
    private UiLayoutDemoScreen() {}

    /** Opens a fresh UI layout demo. */
    public static void open() {
        createScreen().openGui();
    }

    /**
     * Creates the editor with a sample widget tree and the standard Editor Kit theme.
     *
     * @return a portable screen with its own widget tree and selection
     */
    public static UniScreen createScreen() {
        EditorSelection<Widget> selection = new EditorSelection<>();
        Preview canvas = new Preview(selection);
        EditorHierarchy<Widget> hierarchy = new EditorHierarchy<>(Widget.class, canvas, selection, "Canvas");
        hierarchy.activeState(Widget::visible,
                (widget, active) -> ((WidgetBase) widget).visibility(active ? Visibility.VISIBLE : Visibility.COLLAPSED));
        hierarchy.drag(new HierarchyDrag.Moves<>() {
            /** {@inheritDoc} */
            @Override
            public boolean canMove(Widget source, HierarchyDrag.Drop<Widget> destination) {
                return destination.parent() == null || destination.parent() instanceof LinearBox;
            }

            /** {@inheritDoc} */
            @Override
            public void move(Widget source, HierarchyDrag.Drop<Widget> destination) {
                canvas.move(source, destination, hierarchy);
            }
        });
        for (Widget item : canvas.children()) {
            if (item instanceof LinearBox) hierarchy.row(item).expanded(true);
        }
        hierarchy.clear(true);

        CommandManager commands = new CommandManager();
        commands.register(DELETE, "Delete Selected", () -> canvas.delete(hierarchy))
                .enabledWhen(() -> !selection.state().items().isEmpty());
        commands.bind(DELETE, KeyCodes.DELETE, 0);
        Button close = EditorTheme.unity().toolbarButton("Close Demo");
        EditorShell shell = EditorShell.builder().title("UI Layout Editor").commands(commands)
                .shortcutScope(widget -> !(widget instanceof EditorProject<?>))
                .menu("File", menu -> menu.action("Close Demo", close::click))
                .menu("Edit", menu -> menu.submenu("Add", items -> {
                    for (Element element : Element.values()) {
                        items.action(element.label, () -> canvas.add(element, hierarchy));
                    }
                }).separator().command(DELETE))
                .panel(new EditorShell.Panel("hierarchy", "Hierarchy", EditorWorkspace.Slot.LEFT,
                        overlay -> hierarchy.panel()))
                .panel(new EditorShell.Panel("preview", "Preview", EditorWorkspace.Slot.CENTER,
                        overlay -> previewPane(canvas)))
                .panel(new EditorShell.Panel("project", "Project", EditorWorkspace.Slot.BOTTOM,
                        overlay -> widgetLibrary(overlay, canvas, hierarchy)))
                .layout("Default", () -> new EditorLayout().center("preview").left(0.24f, "hierarchy")
                        .bottom(0.34f, "project").build())
                .menuBarTrailing(owner -> close)
                .toolbar(EditorShell.Toolbar.LEFT, owner -> {
                    Button delete = owner.theme().toolbarButton("Delete Selected");
                    delete.onClick(event -> commands.execute(DELETE));
                    selection.subscribe(state -> delete.enabled(!state.items().isEmpty()));
                    return delete;
                })
                .build();
        Button add = shell.theme().toolbarButton("+ Add");
        add.onClick(event -> {
            RectView bounds = add.layoutBounds();
            openPalette(shell, commands, canvas, hierarchy, bounds.x(), bounds.y() + bounds.height() + 2, false);
        });
        hierarchy.addToolbarWidget(add);
        hierarchy.onContextMenu((event, item) -> {
            if (item == null || !hierarchy.selected(item)) hierarchy.select(item, false);
            openPalette(shell, commands, canvas, hierarchy, event.rootX(), event.rootY(), true);
            event.cancel();
        });
        UniScreen screen = new UniScreen("UniGUI UI Layout Editor", shell.root(), new DefaultUIContext())
                .onClose(hierarchy::close);
        close.onClick(event -> screen.closeGui());
        return screen;
    }

    /**
     * Exposes the demo's widget types in a Project browser. Opening an asset adds a fresh widget.
     *
     * @param overlay editor overlay that hosts Project menus
     * @param canvas widget preview receiving new instances
     * @param hierarchy corresponding widget hierarchy
     * @return read-only library of reusable widgets
     */
    private static EditorProject<LibraryEntry> widgetLibrary(OverlayLayer overlay, Preview canvas,
                                                            EditorHierarchy<Widget> hierarchy) {
        var layouts = new LibraryEntry("Layouts", null,
                List.of(LibraryEntry.asset(Element.VERTICAL_LAYOUT), LibraryEntry.asset(Element.HORIZONTAL_LAYOUT)));
        var controls = new LibraryEntry("Controls", null, List.of(LibraryEntry.asset(Element.LABEL),
                LibraryEntry.asset(Element.BUTTON), LibraryEntry.asset(Element.CHECKBOX)));
        var assets = new LibraryEntry("Assets", null, List.of(layouts, controls));
        return new EditorProject<>(LibraryEntry.class, new EditorProject.Model<>() {
            /** {@inheritDoc} */
            @Override
            public List<LibraryEntry> roots() {
                return List.of(assets);
            }

            /** {@inheritDoc} */
            @Override
            public List<LibraryEntry> children(LibraryEntry folder) {
                return folder.children();
            }

            /** {@inheritDoc} */
            @Override
            public String label(LibraryEntry item) {
                return item.label();
            }

            /** {@inheritDoc} */
            @Override
            public boolean isFolder(LibraryEntry item) {
                return item.element() == null;
            }
        }, overlay).onOpen(entry -> canvas.add(entry.element(), hierarchy));
    }

    /**
     * Opens the available widgets and optional row actions at the requested position.
     *
     * @param shell editor supplying the themed controls and popup layer
     * @param commands editor actions shared with the toolbar
     * @param canvas preview that receives new widgets
     * @param hierarchy tree projection updated after insertion
     * @param x horizontal menu position
     * @param y vertical menu position
     * @param includeDelete whether to include the row deletion command
     */
    private static void openPalette(EditorShell shell, CommandManager commands, Preview canvas,
                                    EditorHierarchy<Widget> hierarchy, float x, float y, boolean includeDelete) {
        EditorTheme theme = shell.theme();
        ContextMenu palette = new ContextMenu();
        theme.styleMenu(palette);
        for (Element element : Element.values()) {
            theme.addMenuItem(palette, element.label, "", true, theme.menuWidth(),
                    () -> canvas.add(element, hierarchy));
        }
        if (includeDelete) {
            var delete = commands.requireCommand(DELETE);
            theme.addMenuItem(palette, delete.label(), delete.shortcutText(), delete.enabled(), theme.menuWidth(),
                    delete::run);
        }
        shell.overlay().addOverlay(palette);
        shell.overlay().applyQueuedMutations();
        palette.openAt(x, y);
    }

    /**
     * Mounts the read-only canvas in a scrollable preview.
     *
     * @param canvas widget tree being edited
     * @return preview pane managed by the editor dock
     */
    private static Box previewPane(Preview canvas) {
        VBox stage = new VBox();
        stage.layout(style -> style.widthPercent(100).padding(20).alignItems(Align.CENTER));
        stage.addChild(canvas);

        Box pane = new Box().themeEnabled(false).backgroundVisible(true);
        pane.background().setArgb(0xFF292929);
        ScrollView scroll = new ScrollView(stage);
        scroll.layout(style -> style.sizePercent(100, 100));
        pane.addChild(scroll);
        return pane;
    }

    /** Widget types shown in the Add menu, in display order. */
    private enum Element {
        /** A vertical layout that accepts child widgets. */
        VERTICAL_LAYOUT("Vertical Layout"),
        /** A horizontal layout that accepts child widgets. */
        HORIZONTAL_LAYOUT("Horizontal Layout"),
        /** A single line of text. */
        LABEL("Label"),
        /** A button displayed on the canvas. */
        BUTTON("Button"),
        /** A checkbox displayed on the canvas. */
        CHECKBOX("Checkbox");

        /** Display name shared by the menu and hierarchy rows. */
        private final String label;

        /**
         * Defines the user-facing name of a widget type.
         *
         * @param label display name
         */
        Element(String label) {
            this.label = label;
        }

        /**
         * Builds a widget suitable for the read-only preview.
         *
         * @param caption visible text for a leaf widget, or null for the type name
         * @return new widget with a stable hierarchy label
         */
        private Widget create(String caption) {
            String text = caption == null ? label : caption;
            Widget widget = switch (this) {
                case VERTICAL_LAYOUT -> layout(Orientation.VERTICAL);
                case HORIZONTAL_LAYOUT -> layout(Orientation.HORIZONTAL);
                case LABEL -> EditorTheme.unity().inspectorLabel(text, false);
                case BUTTON -> EditorTheme.unity().toolbarButton(text).focusable(false);
                case CHECKBOX -> new Checkbox(text).focusable(false);
            };
            return widget.id(label);
        }

        /**
         * Creates a visible layout container with space for children.
         *
         * @param orientation stacking direction of the children
         * @return empty preview container
         */
        private static LinearBox layout(Orientation orientation) {
            LinearBox panel = new LinearBox(orientation);
            panel.themeEnabled(false).backgroundVisible(true).borderVisible(true).borderWidth(1).radius(3);
            panel.background().setArgb(0xFF343434);
            panel.borderColor().setArgb(0xFF252525);
            panel.spacing(6);
            panel.layout(style -> style.widthPercent(100).minHeight(32).padding(8).flexShrink(1));
            return panel;
        }
    }

    /**
     * Entry in the demo's immutable Project library.
     *
     * @param label display name
     * @param element widget kind, or null for a folder
     * @param children direct entries of a folder
     */
    private record LibraryEntry(String label, Element element, List<LibraryEntry> children) {
        /**
         * Creates a leaf asset representing a widget type.
         *
         * @param element reusable widget type
         * @return library asset
         */
        private static LibraryEntry asset(Element element) {
            return new LibraryEntry(element.label, element, List.of());
        }
    }

    /** Owns the preview widget tree and exposes the same widgets as the hierarchy model. */
    private static final class Preview extends LinearBox implements EditorHierarchy.Model<Widget> {
        /** Blue outline drawn around widgets selected in the hierarchy. */
        private static final MutableColor OUTLINE = MutableColor.fromArgb(0xFF5692E3);
        /** Selection shared with the hierarchy. */
        private final EditorSelection<Widget> selection;

        /**
         * Creates the canvas and seeds a small example form.
         *
         * @param selection selection that drives the outline and edit target
         */
        Preview(EditorSelection<Widget> selection) {
            super(Orientation.VERTICAL);
            this.selection = selection;
            id("canvas");
            enabled(false);
            themeEnabled(false).backgroundVisible(true).borderVisible(true).borderWidth(1).radius(4);
            background().setArgb(0xFF3A3A3A);
            borderColor().setArgb(0xFF232323);
            spacing(10);
            layout(style -> style.widthPercent(100).maxWidth(440).minHeight(210).padding(18));

            addChild(Element.LABEL.create("Profile settings"));
            addChild(Element.CHECKBOX.create("Show notifications"));
            LinearBox actions = (LinearBox) Element.HORIZONTAL_LAYOUT.create(null);
            actions.addChild(Element.BUTTON.create("Save"));
            actions.addChild(Element.BUTTON.create("Cancel"));
            actions.applyQueuedMutations();
            addChild(actions);
            applyQueuedMutations();
            selection.subscribe(state -> invalidate(InvalidationFlags.VISUAL));
        }

        /**
         * Adds a widget inside the selected container or alongside the selected leaf.
         *
         * @param element palette entry to instantiate
         * @param hierarchy tree projection to rebuild and select the new widget in
         */
        private void add(Element element, EditorHierarchy<Widget> hierarchy) {
            Widget active = selection.state().active();
            LinearBox parent = active == null ? this
                    : active instanceof LinearBox panel ? panel : (LinearBox) active.parent();
            Widget widget = element.create(null);
            hierarchy.rememberExpansion();
            parent.addChild(widget);
            parent.applyQueuedMutations();
            hierarchy.rebuild();
            hierarchy.select(widget, false);
        }

        /**
         * Moves the existing preview subtree and reveals its new location in the hierarchy.
         *
         * @param source widget being moved
         * @param destination validated drop relative to a sibling or a layout container
         * @param hierarchy tree projection to rebuild after the move
         */
        private void move(Widget source, HierarchyDrag.Drop<Widget> destination, EditorHierarchy<Widget> hierarchy) {
            LinearBox oldParent = (LinearBox) source.parent();
            LinearBox parent = destination.parent() == null ? this : (LinearBox) destination.parent();
            List<Widget> siblings = parent.children();
            int index = destination.sibling() == null ? siblings.size() : siblings.indexOf(destination.sibling());
            if (destination.sibling() != null && destination.after()) index++;
            if (oldParent == parent) {
                // Resolve the insertion index in the list that remains after removing the source.
                int oldIndex = siblings.indexOf(source);
                if (oldIndex < index) index--;
                if (oldIndex == index) return;
            }

            hierarchy.rememberExpansion();
            oldParent.removeChild(source);
            if (oldParent != parent) oldParent.applyQueuedMutations();
            parent.insertChild(index, source);
            parent.applyQueuedMutations();
            if (parent != this) hierarchy.expand(parent);
            hierarchy.rebuild();
            hierarchy.select(source, false);
        }

        /**
         * Removes each selected subtree once and selects the nearest surviving parent of the active widget.
         *
         * @param hierarchy tree projection to rebuild after removal
         */
        private void delete(EditorHierarchy<Widget> hierarchy) {
            EditorSelection.State<Widget> state = selection.state();
            if (state.items().isEmpty()) return;
            Set<Widget> selected = Set.copyOf(state.items());
            List<Widget> targets = state.items().stream()
                    .filter(item -> topSelectedAncestor(item, selected) == item).toList();
            Widget next = topSelectedAncestor(state.active(), selected).parent();
            hierarchy.rememberExpansion();
            for (Widget target : targets) {
                LinearBox parent = (LinearBox) target.parent();
                parent.removeChild(target);
                parent.applyQueuedMutations();
                target.dispose();
            }
            hierarchy.rebuild();
            hierarchy.select(next == this ? null : next, false);
        }

        /**
         * Finds the highest selected widget on the path from an item to the canvas.
         *
         * @param item selected widget in the preview
         * @param selected current selection membership
         * @return outermost selected widget whose subtree contains the item
         */
        private Widget topSelectedAncestor(Widget item, Set<Widget> selected) {
            Widget top = item;
            for (Widget ancestor = item.parent(); ancestor != this; ancestor = ancestor.parent()) {
                if (selected.contains(ancestor)) top = ancestor;
            }
            return top;
        }

        /** {@inheritDoc} */
        @Override
        public List<Widget> roots() {
            return children();
        }

        /** {@inheritDoc} */
        @Override
        public List<Widget> children(Widget item) {
            return item instanceof LinearBox panel ? panel.children() : List.of();
        }

        /** {@inheritDoc} */
        @Override
        public String label(Widget item) {
            return item.id();
        }

        /** {@inheritDoc} */
        @Override
        protected void paintForeground(DrawScope draw, boolean custom) {
            super.paintForeground(draw, custom);
            for (Widget selected : selection.state().items()) {
                if (!visibleInPreview(selected)) continue;
                RectView bounds = selected.layoutBounds();
                draw.rectStroke(bounds.x(), bounds.y(), bounds.width(), bounds.height(), OUTLINE, 1);
            }
        }

        /**
         * Checks whether a selected widget and its ancestors are visible in the canvas.
         *
         * @param item selected widget
         * @return whether its outline should be drawn
         */
        private boolean visibleInPreview(Widget item) {
            for (Widget ancestor = item; ancestor != this; ancestor = ancestor.parent()) {
                if (ancestor == null || !ancestor.visible()) return false;
            }
            return true;
        }
    }
}
