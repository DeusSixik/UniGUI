package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorHierarchyTest {
    private static final class Item {
        private final String label;
        private final boolean selectable;
        private final List<Item> children = new ArrayList<>();

        private Item(String label, boolean selectable) {
            this.label = label;
            this.selectable = selectable;
        }
    }

    @Test
    void filtering_keepsAncestorsAndModelSelectionUntilItemIsRemoved() {
        Item section = new Item("Section", false);
        Item player = new Item("Player", true);
        Item camera = new Item("Camera", true);
        section.children.add(player);
        List<Item> roots = new ArrayList<>(List.of(section, camera));
        EditorSelection<Item> selection = new EditorSelection<>();
        try (var hierarchy = hierarchy(roots, selection)) {
            hierarchy.select(player, false);
            hierarchy.select(section, false);
            assertSame(player, selection.state().active());
            assertTrue(hierarchy.row(section).expanded());

            hierarchy.filter("CAMERA");
            assertNull(hierarchy.row(player));
            assertNull(hierarchy.row(section));
            assertSame(player, selection.state().active());
            hierarchy.filter("player");
            assertNotNull(hierarchy.row(section));
            assertTrue(hierarchy.row(section).expanded());
            hierarchy.filter("");
            assertSame(hierarchy.row(player), hierarchy.tree().selectedNode());

            section.children.clear();
            hierarchy.rebuild();
            assertNull(selection.state().active());
            assertFalse(hierarchy.selected(player));
        }
    }

    @Test
    void dragging_consultsMoveRulesAndRejectsCycles() {
        Item parent = new Item("Parent", true);
        Item child = new Item("Child", true);
        parent.children.add(child);
        List<Item> roots = new ArrayList<>(List.of(parent, new Item("Other", true)));
        Item other = roots.get(1);
        AtomicBoolean allow = new AtomicBoolean(false);
        try (var hierarchy = hierarchy(roots, new EditorSelection<>())) {
            hierarchy.expand(parent);
            hierarchy.rebuild();
            hierarchy.tree().layout(style -> style.sizePercent(100, 100));
            OverlayLayer overlay = new OverlayLayer();
            overlay.content(hierarchy.tree());
            overlay.applyQueuedMutations();
            DefaultUIContext context = new DefaultUIContext();
            overlay.setUiContextInternal(context);
            new HierarchyDrag<>(hierarchy, hierarchy.tree(), () -> true, new HierarchyDrag.Moves<Item>() {
                @Override
                public boolean canMove(Item source, HierarchyDrag.Drop<Item> destination) {
                    return allow.get() && destination.parent() != null && destination.sibling() == null;
                }

                @Override
                public void move(Item source, HierarchyDrag.Drop<Item> destination) {
                    roots.remove(source);
                    destination.parent().children.add(source);
                    hierarchy.expand(destination.parent());
                    hierarchy.rebuild();
                }
            }, MutableColor.rgba(0, 0, 1, 1), MutableColor.rgba(0, 0, 1, 0.35f));
            InputHandle input = new InputHandle(overlay, context);
            layout(overlay);
            drag(input, hierarchy.row(other).rowButton(), hierarchy.row(parent).rowButton());
            assertEquals(List.of(parent, other), roots);

            allow.set(true);
            drag(input, hierarchy.row(parent).rowButton(), hierarchy.row(child).rowButton());
            assertEquals(List.of(child), parent.children);
            drag(input, hierarchy.row(other).rowButton(), hierarchy.row(parent).rowButton());
            assertEquals(List.of(parent), roots);
            assertEquals(List.of(child, other), parent.children);
        }
    }

    private static EditorHierarchy<Item> hierarchy(List<Item> roots, EditorSelection<Item> selection) {
        return new EditorHierarchy<>(Item.class, new EditorHierarchy.Model<>() {
            @Override
            public List<Item> roots() {
                return roots;
            }

            @Override
            public List<Item> children(Item item) {
                return item.children;
            }

            @Override
            public String label(Item item) {
                return item.label;
            }

            @Override
            public boolean selectable(Item item) {
                return item.selectable;
            }
        }, selection, "Objects");
    }

    private static void layout(OverlayLayer overlay) {
        overlay.measure(new LayoutContext(440, 320));
        overlay.arrange(new MutableRect(0, 0, 440, 320));
    }

    private static void drag(InputHandle input, Widget source, Widget destination) {
        RectView start = source.layoutBounds();
        RectView end = destination.layoutBounds();
        float x = start.x() + 80;
        float y = start.y() + start.height() * 0.5f;
        float targetX = end.x() + 80;
        float targetY = end.y() + end.height() * 0.5f;
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerMoved(targetX, targetY, 0);
        input.pointerReleased(targetX, targetY, 0, PointerButton.PRIMARY);
    }
}
