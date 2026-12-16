package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.dnd.DragController;
import dev.sixik.unigui.widgets.dnd.DragDropEvent;
import dev.sixik.unigui.widgets.dnd.DragOverEvent;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextInput;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Exercises the portable Project panel through the model and actual routed UI input. */
class EditorProjectTest {
    /** Opens equally named folders independently and filters sorted entries in the current folder. */
    @Test
    void navigation_duplicateFolderNames_keepDistinctPathsAndSearchResults() {
        Item sky = new Item("Sky.png", null);
        Item water = new Item("Water.png", null);
        Item skyFolder = folder("Textures", sky);
        Item waterFolder = folder("Textures", water, folder("Archive"));
        Item source = folder("Source", skyFolder);
        Item output = folder("Output", waterFolder);
        Fixture view = new Fixture(folder("Assets", source, output));
        AtomicReference<Item> selection = new AtomicReference<>();
        view.project.onSelectionChanged(selection::set);

        assertTrue(view.project.openFolder(skyFolder));
        view.layout();
        assertEquals(List.of("Sky.png"), view.labels());
        assertEquals("Source", view.project.folderTreeView.selectedNode().parent().text());
        view.click(view.asset("Sky.png"));
        assertSame(sky, selection.get());

        assertTrue(view.project.openFolder(waterFolder));
        view.layout();
        assertNull(selection.get());
        assertEquals("Output", view.project.folderTreeView.selectedNode().parent().text());
        assertEquals(List.of("Archive", "Water.png"), view.labels());
        view.project.filter("pNg");
        view.layout();
        assertEquals(List.of("Water.png"), view.labels());
        view.click(view.asset("Water.png"));
        view.project.sizeSlider.value(0);
        view.layout();
        assertSame(water, view.project.selected());
        assertEquals(List.of("Water.png"), view.labels());

        view.project.filter("");
        view.layout();
        view.click(view.button(view.project.breadcrumbsBar, "Output"));
        assertSame(output, view.project.folder());
        assertEquals(List.of("Textures"), view.labels());
        view.click(view.asset("Textures"));
        view.click(view.asset("Textures"));
        assertSame(waterFolder, view.project.folder());
    }

    /** Ctrl toggles individual entries, Shift selects a visible range and both are configurable. */
    @Test
    void selection_ctrlAndShiftSelectGroupsAndCanBeDisabledIndependently() {
        Item first = new Item("A", null);
        Item second = new Item("B", null);
        Item third = new Item("C", null);
        Item fourth = new Item("D", null);
        Fixture view = new Fixture(folder("Assets", first, second, third, fourth));
        List<List<Item>> changes = new ArrayList<>();
        view.project.onSelectionChangedItems(changes::add);

        view.click(view.asset("A"));
        view.context.keyboard().press(KeyCodes.LEFT_SHIFT);
        view.click(view.asset("D"));
        view.context.keyboard().release(KeyCodes.LEFT_SHIFT);
        assertEquals(List.of(first, second, third, fourth), view.project.selectedItems());
        assertSame(fourth, view.project.selected());

        view.context.keyboard().press(KeyCodes.LEFT_CONTROL);
        view.click(view.asset("B"));
        view.context.keyboard().release(KeyCodes.LEFT_CONTROL);
        assertEquals(List.of(first, third, fourth), view.project.selectedItems());

        view.project.ctrlSelectionEnabled(false).shiftSelectionEnabled(false);
        view.context.keyboard().press(KeyCodes.LEFT_CONTROL);
        view.click(view.asset("B"));
        view.context.keyboard().release(KeyCodes.LEFT_CONTROL);
        assertEquals(List.of(second), view.project.selectedItems());

        view.project.ctrlSelectionEnabled(true).shiftSelectionEnabled(true).select(null);
        view.context.keyboard().press(KeyCodes.LEFT_CONTROL);
        view.click(view.asset("A"));
        view.click(view.asset("A"));
        view.context.keyboard().release(KeyCodes.LEFT_CONTROL);
        assertTrue(view.project.selectedItems().isEmpty());
        view.project.select(null);
        view.context.keyboard().press(KeyCodes.LEFT_SHIFT);
        view.click(view.asset("D"));
        view.context.keyboard().release(KeyCodes.LEFT_SHIFT);
        assertEquals(List.of(fourth), view.project.selectedItems());

        assertThrows(UnsupportedOperationException.class, () -> changes.get(1).add(first));
    }

    /** Group Delete calls one batch hook, and the context menu exposes the selected group. */
    @Test
    void deleteSelection_usesBatchEditForShortcutAndContextMenu() {
        Item first = new Item("A", null);
        Item second = new Item("B", null);
        Item assets = folder("Assets", first, second);
        Fixture view = new Fixture(assets);
        AtomicReference<List<Item>> deleted = new AtomicReference<>();
        view.project.edits(new EditorProject.Edits<>() {
            /** {@inheritDoc} */
            @Override
            public boolean canDelete(Item item) { return true; }

            /** {@inheritDoc} */
            @Override
            public void delete(Item item) { assets.children.remove(item); }

            /** {@inheritDoc} */
            @Override
            public void deleteSelection(List<Item> items) {
                deleted.set(items);
                assets.children.removeAll(items);
            }
        });
        view.click(view.asset("A"));
        view.context.keyboard().press(KeyCodes.LEFT_CONTROL);
        view.click(view.asset("B"));
        view.context.keyboard().release(KeyCodes.LEFT_CONTROL);
        view.rightClick(view.asset("A"));
        assertTrue(view.button(view.overlay, "Delete Selected (2)").enabled());

        assertTrue(view.press(KeyCodes.DELETE));
        assertEquals(List.of(first, second), deleted.get());
        assertTrue(assets.children.isEmpty());
        assertTrue(view.project.selectedItems().isEmpty());
    }

    /** Create, rename and delete controls can be disabled independently. */
    @Test
    void editActions_canBeDisabledIndependently() {
        Item asset = new Item("Draft", null);
        Fixture view = new Fixture(folder("Assets", asset));
        AtomicBoolean created = new AtomicBoolean();
        view.project.createMenu((menu, folder) -> created.set(true))
                .edits(new EditorProject.Edits<>() {
                    /** {@inheritDoc} */
                    @Override
                    public boolean canRename(Item item) { return true; }

                    /** {@inheritDoc} */
                    @Override
                    public void rename(Item item, String label) { item.label = label; }

                    /** {@inheritDoc} */
                    @Override
                    public boolean canDelete(Item item) { return true; }

                    /** {@inheritDoc} */
                    @Override
                    public void delete(Item item) { fail("disabled delete must not call the model"); }
                }).creationEnabled(false).renameEnabled(false).deleteEnabled(false);
        view.click(view.asset("Draft"));

        assertFalse(view.button(view.project, "+").enabled());
        view.click(view.button(view.project, "+"));
        assertFalse(created.get());
        assertFalse(view.press(KeyCodes.F2));
        assertFalse(view.press(KeyCodes.DELETE));
        assertEquals("Draft", asset.label);
    }

    /** A project refresh preserves identity across rename and falls back to the closest existing folder. */
    @Test
    void edits_createRenameAndDelete_updateModelAndBrowser() {
        Item asset = new Item("Draft", null);
        Item assets = folder("Assets", asset);
        Fixture view = new Fixture(assets);
        AtomicBoolean editable = new AtomicBoolean(true);
        view.project.createMenu((menu, folder) -> menu.item("Folder", () -> {
            folder.children.add(folder("New Folder"));
            view.project.refresh();
        })).edits(new EditorProject.Edits<>() {
            /** {@inheritDoc} */
            @Override
            public boolean canRename(Item item) {
                return item == asset;
            }

            /** {@inheritDoc} */
            @Override
            public void rename(Item item, String label) {
                item.label = label;
            }

            /** {@inheritDoc} */
            @Override
            public boolean canDelete(Item item) {
                return item == asset;
            }

            /** {@inheritDoc} */
            @Override
            public void delete(Item item) {
                assets.children.remove(item);
            }
        }).editableWhen(item -> editable.get());
        view.layout();
        view.click(view.button(view.project, "+"));
        ContextMenu menu = descendants(view.overlay, ContextMenu.class)
                .filter(ContextMenu::opened).findFirst().orElseThrow();
        view.click(view.button(menu, "Folder"));
        assertEquals(List.of("New Folder", "Draft"), view.labels());

        view.click(view.asset("Draft"));
        assertTrue(view.press(KeyCodes.F2));
        view.context.dispatcher().drain();
        TextInput editor = descendants(view.project.assetContent, TextInput.class).findFirst().orElseThrow();
        editor.text("Published");
        assertTrue(view.press(KeyCodes.ENTER));
        assertEquals("Published", asset.label);
        assertSame(asset, view.project.selected());
        assertEquals(List.of("New Folder", "Published"), view.labels());

        view.click(view.asset("Published"));
        editable.set(false);
        assertFalse(view.press(KeyCodes.DELETE));
        assertTrue(assets.children.contains(asset));
        editable.set(true);
        assertTrue(view.press(KeyCodes.DELETE));
        assertNull(view.project.selected());
        assertEquals(List.of("New Folder"), view.labels());

        Item addedFolder = assets.children.get(0);
        assertTrue(view.project.openFolder(addedFolder));
        assets.children.remove(addedFolder);
        view.project.refresh();
        assertSame(assets, view.project.folder());
    }

    /** Native inbound drops obey edit permission, and assets can be dragged out with a custom payload. */
    @Test
    void dragging_deliversPayloadsThroughNativeDropTargets() {
        Item document = new Item("Document", null);
        Item assets = folder("Assets", document);
        Fixture view = new Fixture(assets);
        AtomicBoolean editable = new AtomicBoolean(false);
        AtomicReference<Item> exported = new AtomicReference<>();
        view.project.editableWhen(item -> editable.get()).dragPayload(
                item -> DragPayload.of(item.label, "project-asset", item.label, item));
        view.project.externalDrop(new EditorProject.ExternalDrop<>() {
            /** {@inheritDoc} */
            @Override
            public boolean accepts(Item folder, DragPayload payload) {
                return "import".equals(payload.type());
            }

            /** {@inheritDoc} */
            @Override
            public void drop(Item folder, DragPayload payload) {
                folder.children.add(payload.data(Item.class));
            }
        });
        Item imported = new Item("Imported", null);
        DragController.attach(view.external).payload(DragPayload.of("new", "import", imported.label, imported));
        view.external.on(DragOverEvent.TYPE, event -> {
            if ("project-asset".equals(event.payload().type())) event.accept(view.external);
        });
        view.external.on(DragDropEvent.TYPE, event -> exported.set(event.payload().data(Item.class)));

        view.layout();
        view.drag(view.external, view.asset("Document"));
        assertEquals(List.of(document), assets.children);
        editable.set(true);
        view.drag(view.external, view.asset("Document"));
        assertEquals(List.of(document, imported), assets.children);
        assertEquals(List.of("Document", "Imported"), view.labels());

        view.drag(view.asset("Document"), view.external);
        assertSame(document, exported.get());
    }

    /**
     * Creates a test folder with mutable children.
     *
     * @param label folder name
     * @param children initial direct entries
     * @return folder model item
     */
    private static Item folder(String label, Item... children) {
        return new Item(label, new ArrayList<>(List.of(children)));
    }

    /**
     * Finds widgets of a type in display order.
     *
     * @param root subtree to visit
     * @param type widget type to find
     * @param <W> type of the result
     * @return matching widgets
     */
    private static <W extends Widget> Stream<W> descendants(Widget root, Class<W> type) {
        return Stream.concat(type.isInstance(root) ? Stream.of(type.cast(root)) : Stream.empty(),
                root.children().stream().flatMap(child -> descendants(child, type)));
    }

    /** Model entry with identity independent of display name. */
    private static final class Item {
        /** Mutable display name. */
        private String label;
        /** Direct children, or null for a file. */
        private final List<Item> children;

        /**
         * Creates a file or folder entry.
         *
         * @param label display name
         * @param children folder children, or null for a file
         */
        private Item(String label, List<Item> children) {
            this.label = label;
            this.children = children;
        }
    }

    /** Portable Project mounted alongside an external drop target. */
    private static final class Fixture {
        /** UI context shared by layout, focus and input. */
        private final DefaultUIContext context = new DefaultUIContext();
        /** Screen overlay responsible for popup and drag placement. */
        private final OverlayLayer overlay = new OverlayLayer();
        /** Button outside the browser for import and export tests. */
        private final Button external = new Button("External");
        /** Project panel under test. */
        private final EditorProject<Item> project;
        /** Dispatcher sending events to the widget tree. */
        private final InputHandle input;

        /**
         * Creates the browser around one project root.
         *
         * @param root root folder to browse
         */
        private Fixture(Item root) {
            project = new EditorProject<>(Item.class, new EditorProject.Model<>() {
                /** {@inheritDoc} */
                @Override
                public List<Item> roots() { return List.of(root); }

                /** {@inheritDoc} */
                @Override
                public List<Item> children(Item folder) { return folder.children; }

                /** {@inheritDoc} */
                @Override
                public String label(Item item) { return item.label; }

                /** {@inheritDoc} */
                @Override
                public boolean isFolder(Item item) { return item.children != null; }
            }, overlay);
            VBox host = new VBox();
            external.layout(style -> style.width(100).height(26).flexShrink(0));
            host.addChild(external);
            host.addChild(project);
            overlay.content(host);
            overlay.setUiContextInternal(context);
            input = new InputHandle(overlay, context);
            layout();
        }

        /** Applies queued mutations and computes hit regions. */
        private void layout() {
            overlay.measure(new LayoutContext(700, 400));
            overlay.arrange(new MutableRect(0, 0, 700, 400));
        }

        /** @return visible asset labels in display order */
        private List<String> labels() {
            return descendants(project.assetContent, Label.class).map(Label::text).toList();
        }

        /**
         * Looks up an asset caption.
         *
         * @param label expected name
         * @return the asset label in the right pane
         */
        private Widget asset(String label) {
            return descendants(project.assetContent, Label.class)
                    .filter(widget -> label.equals(widget.text())).findFirst().orElseThrow();
        }

        /**
         * Looks up a button in a mounted subtree.
         *
         * @param root subtree to search
         * @param label button caption
         * @return matching button
         */
        private Button button(Widget root, String label) {
            return descendants(root, Button.class).filter(widget -> label.equals(widget.text())).findFirst().orElseThrow();
        }

        /**
         * Clicks a laid-out widget and rearranges the overlay.
         *
         * @param widget click target
         */
        private void click(Widget widget) {
            var bounds = widget.layoutBounds();
            float x = bounds.x() + bounds.width() * 0.5f;
            float y = bounds.y() + bounds.height() * 0.5f;
            input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
            input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
            layout();
        }

        /**
         * Sends a secondary-button click and rearranges the overlay.
         *
         * @param widget click target
         */
        private void rightClick(Widget widget) {
            var bounds = widget.layoutBounds();
            float x = bounds.x() + bounds.width() * 0.5f;
            float y = bounds.y() + bounds.height() * 0.5f;
            input.pointerPressed(x, y, 0, PointerButton.SECONDARY);
            input.pointerReleased(x, y, 0, PointerButton.SECONDARY);
            layout();
        }

        /**
         * Dispatches a key press and release.
         *
         * @param key key code
         * @return whether the press was consumed
         */
        private boolean press(int key) {
            boolean handled = input.keyPressed(key, 0, 0);
            input.keyReleased(key, 0, 0);
            layout();
            return handled;
        }

        /**
         * Drags one mounted widget onto another.
         *
         * @param source drag source
         * @param target drop target
         */
        private void drag(Widget source, Widget target) {
            var from = source.layoutBounds();
            var to = target.layoutBounds();
            float x = to.x() + to.width() * 0.5f;
            float y = to.y() + to.height() * 0.5f;
            input.pointerPressed(from.x() + from.width() * 0.5f, from.y() + from.height() * 0.5f,
                    0, PointerButton.PRIMARY);
            input.pointerMoved(x, y, 0);
            input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
            layout();
        }
    }
}
