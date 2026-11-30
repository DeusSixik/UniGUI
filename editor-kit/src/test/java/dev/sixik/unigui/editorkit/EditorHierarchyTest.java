package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.dnd.DragController;
import dev.sixik.unigui.widgets.dnd.DragOverEvent;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.dnd.DragSession;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextInput;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class EditorHierarchyTest {
    /**
     * Attaches a widget to an input and layout root.
     *
     * @param content hierarchy tree or panel
     * @return attached test root
     */
    private static OverlayLayer overlay(Widget content) {
        OverlayLayer overlay = new OverlayLayer();
        overlay.content(content);
        overlay.applyQueuedMutations();
        overlay.setUiContextInternal(new DefaultUIContext());
        return overlay;
    }

    /**
     * Routes a click relative to the leading edge of a row.
     *
     * @param input  screen input dispatcher
     * @param row    laid-out row
     * @param offset horizontal displacement from its leading edge
     * @param button pointer button
     */
    private static void click(InputHandle input, Widget row, float offset, PointerButton button) {
        RectView bounds = row.layoutBounds();
        float x = bounds.x() + offset;
        float y = bounds.y() + bounds.height() * 0.5f;
        input.pointerPressed(x, y, 0, button);
        input.pointerReleased(x, y, 0, button);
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

    /**
     * The Active eye binds to the model and leaves the row selected through filters and read-only periods.
     */
    @Test
    void panel_bindsSearchActiveAndContextMenusToTheModel() {
        Item player = new Item("Player", true);
        Item camera = new Item("Camera", true);
        EditorSelection<Item> selection = new EditorSelection<>();
        AtomicBoolean active = new AtomicBoolean(true);
        AtomicBoolean editable = new AtomicBoolean(true);
        AtomicReference<Item> menuItem = new AtomicReference<>();
        try (var hierarchy = hierarchy(List.of(player, camera), selection)) {
            hierarchy.activeState(item -> item != player || active.get(), (item, value) -> {
                assertSame(player, item);
                active.set(value);
            });
            hierarchy.editableWhen(editable::get);
            hierarchy.onContextMenu((event, item) -> {
                menuItem.set(item);
                event.cancel();
            });
            OverlayLayer overlay = overlay(hierarchy.panel());
            InputHandle input = new InputHandle(overlay, overlay.uiContext());
            hierarchy.select(player, false);
            layout(overlay);
            Widget row = hierarchy.row(player).rowButton();

            click(input, row, -8, PointerButton.PRIMARY);
            assertFalse(active.get());
            assertSame(player, selection.state().active());
            assertSame(hierarchy.row(player), hierarchy.tree().selectedNode());
            editable.set(false);
            click(input, row, -8, PointerButton.PRIMARY);
            assertFalse(active.get());
            click(input, row, 50, PointerButton.SECONDARY);
            assertSame(player, menuItem.get());

            TextInput search = (TextInput) hierarchy.panel().children().get(0).children().get(1);
            hierarchy.root().expanded(false);
            hierarchy.replaceSelection(List.of(player), player);
            search.text("Camera");
            assertNull(hierarchy.row(player));
            assertNotNull(hierarchy.row(camera));
            assertTrue(hierarchy.root().expanded());
            assertSame(player, selection.state().active());
            hierarchy.filter("");
            assertEquals("", search.text());
            assertFalse(hierarchy.root().expanded());
            editable.set(true);
            hierarchy.root().expanded(true);
            layout(overlay);
            click(input, hierarchy.row(player).rowButton(), -8, PointerButton.PRIMARY);
            assertTrue(active.get());
            assertSame(player, selection.state().active());
        }
    }

    /**
     * A custom renderer receives the model item while the standard Active eye keeps drawing.
     */
    @Test
    void panel_customRowRendererKeepsTheActiveEye() {
        Item player = new Item("Player", true);
        MutableColor marker = MutableColor.fromArgb(0xFFFF00FF);
        try (var hierarchy = hierarchy(List.of(player), new EditorSelection<>())) {
            hierarchy.activeState(item -> false, (item, active) -> {
            });
            hierarchy.rowRenderer((draw, item, row) -> {
                assertSame(player, item);
                RectView bounds = row.layoutBounds();
                draw.rectFilled(bounds.x() + 30, bounds.y() + 2, 5, 5, marker);
            });
            OverlayLayer overlay = overlay(hierarchy.panel());
            layout(overlay);
            RectView row = hierarchy.row(player).rowButton().layoutBounds();
            DefaultRenderContext context = new DefaultRenderContext(new DrawList());
            overlay.render(context);
            assertTrue(context.drawList().commands().stream().anyMatch(command ->
                    command.bounds().x() == row.x() + 30 && command.bounds().y() == row.y() + 2
                            && command.bounds().width() == 5));
            assertTrue(context.drawList().commands().stream().anyMatch(command ->
                    command.type() == DrawCommandType.CIRCLE && command.bounds().x() < row.x()
                            && command.bounds().y() >= row.y() && command.bounds().y() < row.y() + row.height()));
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
            OverlayLayer overlay = overlay(hierarchy.panel());
            hierarchy.drag(new HierarchyDrag.Moves<>() {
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
            });
            hierarchy.onRowCreated(row -> row.id("custom-row"));
            InputHandle input = new InputHandle(overlay, overlay.uiContext());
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

    /** Toggles row drags at runtime without blocking selection or the Active eye. */
    @Test
    void dragging_toggledAtRuntime_cancelsTheGestureAndUsesTheExistingBinding() {
        Item source = new Item("Source", true);
        Item destination = new Item("Destination", true);
        EditorSelection<Item> selection = new EditorSelection<>();
        AtomicInteger moves = new AtomicInteger();
        AtomicBoolean active = new AtomicBoolean(true);
        AtomicReference<DragSession> probed = new AtomicReference<>();
        try (var hierarchy = hierarchy(List.of(source, destination), selection)) {
            hierarchy.activeState(item -> active.get(), (item, value) -> active.set(value));
            var binding = hierarchy.drag((item, drop) -> moves.incrementAndGet());
            hierarchy.tree().on(DragOverEvent.TYPE, event -> probed.set(event.session()));
            OverlayLayer root = overlay(hierarchy.panel());
            InputHandle input = new InputHandle(root, root.uiContext());
            layout(root);
            Widget sourceRow = hierarchy.row(source).rowButton();
            Widget destinationRow = hierarchy.row(destination).rowButton();

            binding.enabled(false);
            drag(input, sourceRow, destinationRow);
            assertNull(probed.get());
            click(input, sourceRow, 80, PointerButton.PRIMARY);
            click(input, sourceRow, -8, PointerButton.PRIMARY);
            assertSame(source, selection.state().active());
            assertFalse(active.get());

            binding.enabled(true);
            RectView from = sourceRow.layoutBounds();
            RectView to = destinationRow.layoutBounds();
            float x = from.x() + 80;
            float targetY = to.y() + to.height() * 0.5f;
            input.pointerPressed(x, from.y() + from.height() * 0.5f, 0, PointerButton.PRIMARY);
            input.pointerMoved(x, targetY, 0);
            DragSession session = probed.get();
            assertNotNull(session);
            assertTrue(session.active());
            assertTrue(session.indicatorVisible());

            binding.enabled(false);
            assertFalse(session.active());
            assertFalse(session.indicatorVisible());
            binding.enabled(true);
            input.pointerReleased(x, targetY, 0, PointerButton.PRIMARY);
            assertEquals(0, moves.get());

            drag(input, sourceRow, destinationRow);
            assertEquals(1, moves.get());
        }
    }

    /** Gates incoming drops using both the feature condition and the shared editing permission. */
    @Test
    void dragging_whenModeOrEditorIsLocked_rejectsIncomingDrops() {
        Item destination = new Item("Destination", true);
        AtomicBoolean modeAllowsDrag = new AtomicBoolean(false);
        AtomicBoolean editable = new AtomicBoolean(true);
        AtomicInteger drops = new AtomicInteger();
        try (var hierarchy = hierarchy(List.of(destination), new EditorSelection<>())) {
            hierarchy.editableWhen(editable::get);
            var binding = hierarchy.drag((item, drop) -> fail("Expected an external payload"))
                    .enabledWhen(modeAllowsDrag::get);
            binding.externalDrop(new HierarchyDrag.ExternalDrop<>() {
                /** {@inheritDoc} */
                @Override
                public boolean accepts(DragPayload payload, HierarchyDrag.Drop<Item> drop) {
                    return "asset".equals(payload.type()) && drop.parent() == destination;
                }

                /** {@inheritDoc} */
                @Override
                public void drop(DragPayload payload, HierarchyDrag.Drop<Item> drop) {
                    drops.incrementAndGet();
                }
            });
            Button asset = new Button("Asset");
            asset.layout(style -> style.widthPercent(100).height(24));
            DragController.attach(asset).payload(DragPayload.of("asset", "asset", "Asset", "Asset"));
            VBox panes = new VBox();
            panes.addChild(asset);
            panes.addChild(hierarchy.panel());
            OverlayLayer root = overlay(panes);
            InputHandle input = new InputHandle(root, root.uiContext());
            layout(root);
            Widget row = hierarchy.row(destination).rowButton();

            assertFalse(binding.enabled());
            drag(input, asset, row);
            assertEquals(0, drops.get());
            modeAllowsDrag.set(true);
            editable.set(false);
            assertFalse(binding.enabled());
            drag(input, asset, row);
            assertEquals(0, drops.get());
            editable.set(true);
            binding.enabled(false);
            drag(input, asset, row);
            assertEquals(0, drops.get());

            binding.enabled(true);
            assertTrue(binding.enabled());
            drag(input, asset, row);
            assertEquals(1, drops.get());
        }
    }

    private static final class Item {
        private final String label;
        private final boolean selectable;
        private final List<Item> children = new ArrayList<>();

        private Item(String label, boolean selectable) {
            this.label = label;
            this.selectable = selectable;
        }
    }
}
