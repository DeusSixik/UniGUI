package dev.sixik.unigui.demo.ui.editor;

import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editorkit.EditorProject;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Checkbox;
import dev.sixik.unigui.widgets.navigation.TreeView;
import dev.sixik.unigui.widgets.navigation.TreeViewNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Exercises layout editing through the preview and hierarchy widgets. */
class UiLayoutDemoScreenTest {
    /** Creates nested widgets from the palette and removes the whole container with Delete. */
    @Test
    void addAndDelete_updatesThePreviewAndHierarchyTogether() {
        Fixture editor = new Fixture(UiLayoutDemoScreen.createScreen());
        TreeView tree = editor.tree();
        LinearBox canvas = find(editor.root(), LinearBox.class).filter(widget -> "canvas".equals(widget.id()))
                .findFirst().orElseThrow();
        Button delete = editor.button("Delete Selected");
        int initialChildren = canvas.children().size();
        assertFalse(delete.enabled());
        assertTrue(canvas.layoutBounds().width() > 0);

        editor.add("Vertical Layout");
        LinearBox group = assertInstanceOf(LinearBox.class, canvas.children().get(initialChildren));
        assertEquals("Vertical Layout", tree.selectedNode().text());
        assertTrue(delete.enabled());

        editor.add("Label");
        Label label = assertInstanceOf(Label.class, group.children().get(0));
        assertSame(label, tree.selectedNode().userData(Widget.class));
        assertEquals("Vertical Layout", tree.selectedNode().parent().text());

        editor.add("Button");
        assertEquals(2, group.children().size());
        assertInstanceOf(Button.class, group.children().get(1));
        assertEquals("Vertical Layout", tree.selectedNode().parent().text());

        TreeViewNode groupRow = tree.selectedNode().parent();
        editor.click(groupRow.rowButton());
        assertSame(group, tree.selectedNode().userData(Widget.class));
        assertTrue(editor.input.keyPressed(KeyCodes.DELETE, 0, 0));
        editor.input.keyReleased(KeyCodes.DELETE, 0, 0);
        editor.layout();
        assertNull(group.parent());
        assertNull(label.parent());
        assertEquals(initialChildren, canvas.children().size());
        assertEquals(initialChildren, tree.roots().get(0).children().size());
        assertFalse(delete.enabled());
    }

    /** Switching a container's Active state hides the preview subtree while preserving selection. */
    @Test
    void activeEye_updatesPreviewWithoutRemovingTheRow() {
        Fixture editor = new Fixture(UiLayoutDemoScreen.createScreen());
        TreeView tree = editor.tree();
        TreeViewNode groupRow = tree.roots().get(0).children().stream()
                .filter(row -> row.userData(Widget.class) instanceof LinearBox).findFirst().orElseThrow();
        Widget group = groupRow.userData(Widget.class);
        editor.click(groupRow.rowButton());

        editor.clickEye(groupRow);
        assertEquals(Visibility.COLLAPSED, group.visibility());
        assertSame(groupRow, tree.selectedNode());
        assertEquals(2, groupRow.children().size());

        editor.clickEye(groupRow);
        assertEquals(Visibility.VISIBLE, group.visibility());
        assertSame(groupRow, tree.selectedNode());
    }

    /** Ctrl toggles individual rows across branches and preserves the selection on right click. */
    @Test
    void ctrlClick_togglesRows_andContextMenuDeletesTheSelection() {
        Fixture editor = new Fixture(UiLayoutDemoScreen.createScreen());
        TreeViewNode root = editor.tree().roots().get(0);
        Widget label = root.child(0).userData(Widget.class);
        Widget checkbox = root.child(1).userData(Widget.class);
        TreeViewNode groupRow = root.child(2);
        Widget group = groupRow.userData(Widget.class);
        Widget firstButton = groupRow.child(0).userData(Widget.class);
        Widget secondButton = groupRow.child(1).userData(Widget.class);
        Widget canvas = label.parent();

        editor.click(root.child(0).rowButton());
        editor.clickWithKey(groupRow.child(0), KeyCodes.LEFT_CONTROL);
        editor.clickWithKey(groupRow, KeyCodes.LEFT_CONTROL);
        assertSame(groupRow, editor.tree().selectedNode());
        assertTrue(groupRow.expanded());
        editor.clickWithKey(groupRow, KeyCodes.LEFT_CONTROL);
        assertSame(groupRow.child(0), editor.tree().selectedNode());
        assertTrue(groupRow.expanded());

        editor.click(groupRow.child(0).rowButton(), PointerButton.SECONDARY);
        editor.chooseMenuItem("Delete Selected");
        assertOrder(canvas, root, checkbox, group);
        assertOrder(group, root.child(1), secondButton);
        assertNull(label.parent());
        assertNull(firstButton.parent());
    }

    /** Shift selects the visible range including the branch and its expanded children. */
    @Test
    void shiftClick_selectsVisibleRange_andDeleteRemovesNestedSelection() {
        Fixture editor = new Fixture(UiLayoutDemoScreen.createScreen());
        TreeViewNode root = editor.tree().roots().get(0);
        Widget label = root.child(0).userData(Widget.class);
        Widget canvas = label.parent();
        Widget checkbox = root.child(1).userData(Widget.class);
        TreeViewNode groupRow = root.child(2);
        Widget group = groupRow.userData(Widget.class);
        List<Widget> nested = List.copyOf(group.children());

        editor.click(root.child(1).rowButton());
        editor.clickWithKey(groupRow.child(1), KeyCodes.LEFT_SHIFT);
        assertSame(groupRow.child(1), editor.tree().selectedNode());
        assertTrue(editor.input.keyPressed(KeyCodes.DELETE, 0, 0));
        editor.input.keyReleased(KeyCodes.DELETE, 0, 0);
        editor.layout();

        assertOrder(canvas, root, label);
        assertNull(checkbox.parent());
        assertNull(group.parent());
        for (Widget child : nested) assertNull(child.parent());
        assertSame(root, editor.tree().selectedNode());
    }

    /** Dragging above or below a sibling reorders the same preview widgets and hierarchy rows. */
    @Test
    void drag_betweenSiblings_updatesOrderAndSelectsMovedWidget() {
        Fixture editor = new Fixture(UiLayoutDemoScreen.createScreen());
        TreeView tree = editor.tree();
        TreeViewNode root = tree.roots().get(0);
        Widget label = root.child(0).userData(Widget.class);
        Widget checkbox = root.child(1).userData(Widget.class);
        Widget group = root.child(2).userData(Widget.class);
        Widget canvas = label.parent();

        editor.drag(root.child(0), root.child(1), 0.9f);
        assertOrder(canvas, root, checkbox, label, group);
        assertSame(label, tree.selectedNode().userData(Widget.class));

        editor.drag(root.child(1), root.child(0), 0.1f);
        assertOrder(canvas, root, label, checkbox, group);
        assertSame(label, tree.selectedNode().userData(Widget.class));
    }

    /** Moves an entire subtree into a layout and back to Canvas, rejecting leaves and cycles. */
    @Test
    void drag_intoContainerAndCanvas_preservesSubtreeAndRejectsInvalidDrops() {
        Fixture editor = new Fixture(UiLayoutDemoScreen.createScreen());
        TreeView tree = editor.tree();
        TreeViewNode root = tree.roots().get(0);
        Widget label = root.child(0).userData(Widget.class);
        Widget checkbox = root.child(1).userData(Widget.class);
        Widget group = root.child(2).userData(Widget.class);
        Widget canvas = label.parent();
        List<Widget> buttons = List.copyOf(group.children());

        editor.drag(root.child(2), root.child(0), 0.5f);
        assertOrder(canvas, root, label, checkbox, group);

        editor.add("Vertical Layout");
        Widget vertical = root.child(3).userData(Widget.class);
        editor.drag(root.child(2), root.child(3), 0.5f);
        assertOrder(canvas, root, label, checkbox, vertical);
        assertOrder(vertical, root.child(2), group);
        assertSame(group, tree.selectedNode().userData(Widget.class));

        editor.drag(root.child(2), root.child(2).child(0), 0.5f);
        assertOrder(canvas, root, label, checkbox, vertical);
        assertOrder(vertical, root.child(2), group);

        editor.drag(root.child(2).child(0), root, 0.5f);
        assertOrder(canvas, root, label, checkbox, vertical, group);
        assertOrder(group, root.child(3), buttons.get(0), buttons.get(1));
    }

    /** Opening an asset from the Project browser inserts that widget into the preview and hierarchy. */
    @Test
    void project_openWidgetAsset_addsAnInstanceToTheCanvas() {
        Fixture editor = new Fixture(UiLayoutDemoScreen.createScreen());
        var project = assertInstanceOf(EditorProject.class, editor.dock().findPane("project").content());
        TreeView folders = find(project, TreeView.class).findFirst().orElseThrow();
        folders.select(folders.roots().get(0).child(0));
        editor.layout();

        editor.click(find(project, Label.class).filter(label -> "Label".equals(label.text())).findFirst().orElseThrow());
        editor.click(find(project, Label.class).filter(label -> "Label".equals(label.text())).findFirst().orElseThrow());
        TreeViewNode row = editor.tree().selectedNode();
        assertEquals("Label", row.text());
        assertInstanceOf(Label.class, row.userData(Widget.class));
        assertSame(editor.tree().roots().get(0), row.parent());
    }

    /**
     * Compares preview and hierarchy children in their displayed order.
     *
     * @param parent preview container
     * @param row projected container row
     * @param expected children in model order
     */
    private static void assertOrder(Widget parent, TreeViewNode row, Widget... expected) {
        assertEquals(List.of(expected), parent.children());
        assertEquals(List.of(expected), row.children().stream().map(child -> child.userData(Widget.class)).toList());
        for (Widget child : expected) assertSame(parent, child.parent());
    }

    /** Preview controls display their original state while the toolbar deletes the selected row. */
    @Test
    void previewIsReadOnly_deleteButtonRemovesSelectedLeaf() {
        Fixture editor = new Fixture(UiLayoutDemoScreen.createScreen());
        TreeView tree = editor.tree();
        Checkbox checkbox = find(editor.root(), Checkbox.class).findFirst().orElseThrow();
        assertTrue(checkbox.layoutBounds().width() > 0);
        assertFalse(checkbox.checked());
        editor.click(checkbox);
        assertFalse(checkbox.checked());

        TreeViewNode checkboxRow = tree.roots().get(0).children().stream()
                .filter(row -> row.userData(Widget.class) == checkbox).findFirst().orElseThrow();
        editor.click(checkboxRow.rowButton());
        editor.click(editor.button("Delete Selected"));

        assertNull(checkbox.parent());
        assertTrue(find(editor.root(), Checkbox.class).findAny().isEmpty());
        assertFalse(editor.button("Delete Selected").enabled());
    }

    /**
     * Finds components in the laid-out screen.
     *
     * @param root widget subtree to search
     * @param type expected widget type
     * @param <T> expected widget type
     * @return matching widgets in tree order
     */
    private static <T extends Widget> Stream<T> find(Widget root, Class<T> type) {
        Stream<T> own = type.isInstance(root) ? Stream.of(type.cast(root)) : Stream.empty();
        return Stream.concat(own, root.children().stream().flatMap(child -> find(child, type)));
    }

    /** Holds a laid-out demo and routes its real input events without Minecraft. */
    private static final class Fixture {
        /** Root receiving layout passes and input. */
        private final Widget root;
        /** Pointer and keyboard dispatcher for the screen. */
        private final InputHandle input;

        /**
         * Attaches and lays out the editor.
         *
         * @param screen fresh layout editor screen
         */
        Fixture(UniScreen screen) {
            root = screen.root();
            ((WidgetBase) root).setUiContextInternal(screen.context());
            input = new InputHandle(root, screen.context());
            layout();
        }

        /**
         * Returns the laid-out screen tree.
         *
         * @return editor root widget
         */
        Widget root() {
            return root;
        }

        /**
         * Looks up the demo's hierarchy tree.
         *
         * @return laid-out hierarchy tree
         */
        TreeView tree() {
            return find(dock().findPane("hierarchy").content(), TreeView.class).findFirst().orElseThrow();
        }

        /**
         * Looks up the root dock that owns the editor panels.
         *
         * @return editor dock
         */
        DockingRoot dock() {
            return find(root, DockingRoot.class).findFirst().orElseThrow();
        }

        /** Applies queued mutations and positions the widgets in a 1000 by 640 UI unit window. */
        void layout() {
            root.measure(new LayoutContext(1000, 640));
            root.arrange(new MutableRect(0, 0, 1000, 640));
        }

        /**
         * Looks up a visible toolbar button by its displayed caption.
         *
         * @param caption button caption
         * @return matching button
         */
        Button button(String caption) {
            return find(root, Button.class).filter(button -> caption.equals(button.text())).findFirst().orElseThrow();
        }

        /**
         * Clicks a widget at its center and applies the resulting mutations.
         *
         * @param widget laid-out click target
         */
        void click(Widget widget) {
            click(widget, PointerButton.PRIMARY);
        }

        /**
         * Clicks a laid-out widget with the requested pointer button.
         *
         * @param widget laid-out click target
         * @param button pointer button to press and release
         */
        void click(Widget widget, PointerButton button) {
            var bounds = widget.layoutBounds();
            click(bounds.x() + bounds.width() * 0.5f, bounds.y() + bounds.height() * 0.5f, button);
        }

        /**
         * Clicks a hierarchy row while a keyboard modifier is held.
         *
         * @param row laid-out hierarchy row
         * @param key modifier key code
         */
        void clickWithKey(TreeViewNode row, int key) {
            input.keyPressed(key, 0, 0);
            try {
                click(row.rowButton());
            } finally {
                input.keyReleased(key, 0, 0);
            }
        }

        /**
         * Clicks the Active eye aligned with a hierarchy row.
         *
         * @param row row whose Active state should change
         */
        void clickEye(TreeViewNode row) {
            var bounds = row.rowButton().layoutBounds();
            click(bounds.x() - 8, bounds.y() + bounds.height() * 0.5f, PointerButton.PRIMARY);
        }

        /**
         * Drags a row and releases the pointer at the supplied fraction of another row's height.
         *
         * @param source row being moved
         * @param target drop target
         * @param fraction normalized drop height within the target row
         */
        void drag(TreeViewNode source, TreeViewNode target, float fraction) {
            var from = source.rowButton().layoutBounds();
            var to = target.rowButton().layoutBounds();
            float x = from.x() + from.width() * 0.5f;
            float startY = from.y() + from.height() * 0.5f;
            float endY = to.y() + to.height() * fraction;
            input.pointerPressed(x, startY, 0, PointerButton.PRIMARY);
            input.pointerMoved(x, endY, 0);
            input.pointerReleased(x, endY, 0, PointerButton.PRIMARY);
            layout();
        }

        /**
         * Sends a click and applies its layout changes.
         *
         * @param x click X in root UI units
         * @param y click Y in root UI units
         * @param button pointer button to press and release
         */
        private void click(float x, float y, PointerButton button) {
            input.pointerPressed(x, y, 0, button);
            input.pointerReleased(x, y, 0, button);
            layout();
        }

        /**
         * Opens the palette and clicks the named menu row.
         *
         * @param caption widget type to add
         */
        void add(String caption) {
            click(button("+ Add"));
            chooseMenuItem(caption);
        }

        /**
         * Activates the named action in the currently open context menu.
         *
         * @param caption text of the menu item
         */
        void chooseMenuItem(String caption) {
            ContextMenu menu = find(root, ContextMenu.class).filter(ContextMenu::opened).findFirst().orElseThrow();
            Button item = find(menu, Button.class).filter(button -> caption.equals(button.text()))
                    .findFirst().orElseThrow();
            click(item);
        }
    }
}
