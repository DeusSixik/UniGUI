package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.*;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.*;
import dev.sixik.unigui.widgets.interaction.*;
import dev.sixik.unigui.widgets.navigation.ToolBar;
import dev.sixik.unigui.widgets.navigation.TreeView;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.edit.Inspector;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ChildOwnershipTest {
    private final DefaultUIContext ui = new DefaultUIContext();
    private final LayoutContext layout = new LayoutContext(300, 120);
    private final MutableRect bounds = new MutableRect(10, 20, 300, 120);
    private final DefaultRenderContext render = new DefaultRenderContext(new DrawList());

    @Test
    void identityAndStyleMethodsCannotSilentlyIgnoreWrites() {
        for (var method : Widget.class.getDeclaredMethods()) {
            if (method.getReturnType() != Widget.class || method.getName().equals("styleClasses")) continue;
            assertFalse(method.isDefault(), method::toString);
        }
    }

    @Test
    void removingAPressedButtonReleasesCaptureBeforeChangingContext() {
        var parent = new Box();
        parent.setUiContextInternal(ui);
        var button = new Button("OK");
        parent.addChild(button);
        parent.applyQueuedMutations();
        button.handle(new PointerPressedEvent(button, 1, 1, 1, 1, 9, PointerButton.PRIMARY));
        assertSame(button, ui.capturedPointer(9));
        parent.removeChild(button);
        parent.applyQueuedMutations();
        assertFalse(button.pressed());
        assertNull(ui.capturedPointer(9));
    }

    @Test
    void leavesAndNamedSlotsHaveNoPublicListMutators() {
        var names = Set.of("addChild", "insertChild", "removeChild", "clearChildren", "applyQueuedMutations");
        for (Class<?> type : List.of(Button.class, ToggleButton.class, RadioButton.class, Checkbox.class,
                ToggleSwitch.class, HoldButton.class, ToolButton.class, Slider.class, ScrollBar.class,
                ProgressBar.class, LoadingIndicator.class, Tooltip.class, TextField.class, TextArea.class,
                CodeEditor.class, SplitPanel.class, Splitter.class, ScrollView.class, TreeView.TreeRowButton.class)) {
            assertFalse(ChildContainer.class.isAssignableFrom(type), type.getName());
            for (var method : type.getMethods()) assertFalse(names.contains(method.getName()), method::toString);
        }
        var schema = Schema.empty().defineAnnotated(Button.class).defineAnnotated(Box.class);
        assertFalse(schema.type("Button").orElseThrow().acceptsChildren());
        assertTrue(schema.type("Box").orElseThrow().acceptsChildren());
        assertThrows(XamlLoadException.class, () -> Xaml.load("<Button><Label/></Button>"));
    }

    @Test
    void builtInsNeverExposeFreeChildMutationWhenTheSchemaForbidsIt() {
        var mutators = Set.of("addChild", "insertChild", "removeChild", "clearChildren");
        for (var type : Schema.builtIns().types()) {
            if (type.acceptsChildren()) continue;
            assertFalse(ChildContainer.class.isAssignableFrom(type.javaType()), type.javaType().getName());
            for (var method : type.javaType().getMethods()) {
                assertFalse(mutators.contains(method.getName()), method::toString);
            }
        }
    }

    @Test
    void toolbarKeepsDirectChildrenInOrderAcrossXmlAndBaml() {
        var bar = Xaml.load("""
                <ToolBar><ToolButton id="open" label="Open"/><Label id="status"/></ToolBar>
                """, ToolBar.class);
        for (Widget copy : List.of(bar, Xaml.load(Xaml.save(bar)), Xaml.load(Xaml.saveBaml(bar)))) {
            assertInstanceOf(ToolBar.class, copy);
            assertEquals(2, copy.children().size());
            var first = assertInstanceOf(ToolButton.class, copy.children().get(0));
            assertEquals("Open", first.label());
            assertEquals("open", first.id());
            assertSame(copy, first.parent());
            assertEquals("status", copy.children().get(1).id());
        }
    }

    @Test
    void toolbarCommandsFollowTheCurrentParentAfterLoadingAndMoving() {
        var source = Xaml.load("<ToolBar><ToolButton command='open'/></ToolBar>", ToolBar.class);
        for (Widget copy : List.of(source, Xaml.load(Xaml.save(source)), Xaml.load(Xaml.saveBaml(source)))) {
            var bar = assertInstanceOf(ToolBar.class, copy);
            var button = assertInstanceOf(ToolButton.class, bar.children().get(0));
            assertEquals("open", button.commandId());
            assertFalse(button.enabled());
            int[] calls = new int[2];
            var old = bar.commandManager().register("open", "Open", () -> calls[0]++);
            button.click();
            assertEquals(1, calls[0]);
            var next = new ToolBar();
            next.commandManager().register("open", "New", () -> calls[1]++);
            next.addChild(button);
            next.applyQueuedMutations();
            old.label("Old");
            assertEquals("New", button.label());
            button.click();
            assertArrayEquals(new int[]{1, 1}, calls);
            next.removeChild(button);
            next.applyQueuedMutations();
            button.click();
            assertArrayEquals(new int[]{1, 1}, calls);
        }
    }

    @Test
    void settingRowExportsOnlyItsControlAndForwardsLabelFocus() {
        var row = Xaml.load("""
                <SettingRow labelText="Volume" controlWidth="72" rowHeight="30">
                  <SettingRow.Control><Button id="edit">Edit</Button></SettingRow.Control>
                </SettingRow>
                """, SettingRow.class);
        var removed = Set.of("left", "right", "clearLeft", "clearRight", "addLeft", "addRight", "leftGap", "rightGap");
        for (var method : SettingRow.class.getMethods()) assertFalse(removed.contains(method.getName()), method::toString);
        String xml = Xaml.save(row);
        assertFalse(xml.contains("<Label"));
        for (Widget copy : List.of(row, Xaml.load(xml), Xaml.load(Xaml.saveBaml(row)))) {
            var restored = assertInstanceOf(SettingRow.class, copy);
            assertEquals("Volume", restored.labelText());
            assertEquals(30, restored.rowHeight());
            assertSame(restored.control(), restored.label().focusTarget());
            assertEquals("edit", restored.control().id());
            assertEquals(List.of(restored.label(), restored.control()), restored.children());
            restored.measure(layout);
            restored.arrange(bounds);
            assertEquals(72, restored.control().layoutBounds().width());
        }
        row.setUiContextInternal(ui);
        var original = row.control();
        ui.focusManager().requestFocus(original);
        assertSame(original, ui.focusManager().focusedWidget());
        assertThrows(IllegalArgumentException.class, () -> row.control(row.label()));
        assertSame(original, row.control());
        assertSame(original, row.label().focusTarget());
        assertSame(original, ui.focusManager().focusedWidget());
        row.control(null);
        assertNull(ui.focusManager().focusedWidget());
        assertNull(original.parent());
        assertNull(row.label().focusTarget());
        assertEquals(List.of(row.label()), row.children());
        assertFalse(Xaml.save(row).contains("SettingRow.Control"));
    }

    @Test
    void invalidRowReplacementPreservesBothGroups() {
        var row = new PanelRowWidget(new Label("Name"), new Button("Edit"));
        var before = List.copyOf(row.children());
        var other = new SettingRow();
        assertThrows(IllegalArgumentException.class, () -> row.left(other.label()));
        assertThrows(IllegalArgumentException.class, () -> row.addRight(row));
        assertEquals(before, row.children());
        assertEquals(List.of(before.get(0)), row.leftWidgets());
        assertEquals(List.of(before.get(1)), row.rightWidgets());
        row.right(before.get(0));
        assertTrue(row.leftWidgets().isEmpty());
        assertEquals(row.children(), row.rightWidgets());
        assertNull(before.get(1).parent());
    }

    @Test
    void compositeRendererKeepsPartsAndReplacementsKeepPaintOrder() {
        class Parts extends CompositeButton {
            Parts() { super("Parts"); }
            void set(Widget old, Widget next) { replacePart(old, next); }
        }
        var button = new Parts();
        var first = new Label("1");
        var last = new Label("2");
        button.set(null, first);
        button.set(null, last);
        assertThrows(IllegalArgumentException.class, () -> button.set(first, last));
        assertSame(button, first.parent());
        var replacement = new Label("3");
        button.set(first, replacement);
        assertEquals(List.of(replacement, last), button.children());
        assertNull(first.parent());
        var calls = new java.util.ArrayList<Widget>();
        button.renderer((draw, widget) -> calls.add(widget));
        replacement.renderer((draw, widget) -> calls.add(widget));
        last.renderer((draw, widget) -> calls.add(widget));
        button.setUiContextInternal(ui);
        button.measure(layout);
        button.arrange(bounds);
        button.render(render);
        assertEquals(List.of(button, replacement, last), calls);
    }

    @Test
    void movingChildrenUpdatesTreeContextAndKeepsMovedChildAlive() {
        var panel = new PanelWidget();
        var box = new Box();
        box.setUiContextInternal(ui);
        var child = new Probe();
        var sibling = new Probe();
        panel.addChild(child);
        panel.addChild(sibling);
        assertTrue(panel.children().isEmpty());
        panel.applyQueuedMutations();
        box.addChild(child);
        box.insertChild(0, new Label("First"));
        box.addChild(child);
        box.applyQueuedMutations();
        assertEquals(List.of(sibling), panel.children());
        assertSame(child, box.children().get(1));
        assertSame(box, child.parent());
        assertSame(ui, child.uiContext());
        assertThrows(UnsupportedOperationException.class, () -> box.children().clear());
        panel.dispose();
        assertEquals(1, sibling.disposals);
        assertEquals(0, child.disposals);
        box.tick(new FrameContext(1, 0.016f, 0, FramePhase.ANIMATION));
        assertEquals(1, child.ticks);
        box.removeChild(child);
        box.applyQueuedMutations();
        assertNull(child.parent());
        assertNull(child.uiContext());
        assertEquals(0, child.disposals);
    }

    @Test
    void panelCanMoveToAnotherScrollViewWithoutBeingDisposedTwice() {
        var content = new Probe();
        var before = new ScrollView(content);
        var after = new ScrollView();
        after.setUiContextInternal(ui);
        after.content(content);
        assertNull(before.content());
        assertFalse(before.children().contains(content));
        assertSame(after, content.parent());
        assertSame(ui, content.uiContext());
        before.dispose();
        assertEquals(0, content.disposals);
        assertThrows(IllegalArgumentException.class, () -> after.content(after.verticalScrollBar()));
        assertSame(content, after.content());
        after.dispose();
        assertEquals(1, content.disposals);
        assertNull(content.parent());
        assertNull(content.uiContext());
    }

    @Test
    void splitKeepsSlotsInPaintOrderAndReleasesDragOnDetach() {
        var left = new Probe();
        var right = new Probe();
        var panel = new SplitPanel().second(right).first(left);
        panel.setUiContextInternal(ui);
        var divider = panel.splitter();
        assertEquals(List.of(left, right, divider), panel.children());
        assertThrows(IllegalArgumentException.class, () -> panel.second(left));
        assertThrows(IllegalArgumentException.class, () -> panel.first(panel));
        assertSame(right, panel.second());
        panel.measure(layout);
        panel.arrange(bounds);
        divider.handle(new PointerPressedEvent(divider, 150, 25, 2, 5, 7, PointerButton.PRIMARY));
        assertSame(divider, ui.capturedPointer(7));
        divider.handle(new PointerMovedEvent(divider, 180, 25, 2, 5, 8));
        divider.handle(new PointerReleasedEvent(divider, 180, 25, 2, 5, 8, PointerButton.PRIMARY));
        assertEquals(0.5f, panel.splitRatio());
        assertTrue(panel.dragging());
        panel.first(null);
        assertNull(left.parent());
        assertNull(left.uiContext());
        assertEquals(List.of(right, divider), panel.children());
        panel.dispose();
        assertNull(ui.capturedPointer(7));
        assertFalse(panel.dragging());
        assertEquals(0, left.disposals);
        assertEquals(1, right.disposals);
        assertNull(right.parent());
        assertNull(divider.parent());
    }

    @Test
    void splitSlotsSurviveSparseXmlAndBamlWithoutExportingDivider() {
        var split = Xaml.load("""
                <SplitPanel orientation="vertical" splitRatio="0.35">
                  <SplitPanel.Second><Button id="ok">OK</Button></SplitPanel.Second>
                </SplitPanel>
                """, SplitPanel.class);
        var snapshot = Xaml.snapshot(split);
        assertTrue(snapshot.clean(), snapshot.diagnostics().toString());
        var inspection = Inspector.inspect(Xaml.defaultSchema(), snapshot.document().root());
        assertEquals(2, inspection.slots().size());
        assertTrue(inspection.slots().stream().allMatch(Inspector.SlotView::single));
        assertTrue(inspection.slots().stream().anyMatch(s -> s.name().equals("Second") && s.count() == 1));
        String xml = Xaml.save(split);
        assertFalse(xml.contains("<Splitter"));
        assertFalse(xml.contains("SplitPanel.First"));
        for (Widget copy : List.of(Xaml.load(xml), Xaml.load(Xaml.saveBaml(split)))) {
            var restored = assertInstanceOf(SplitPanel.class, copy);
            assertEquals(Orientation.VERTICAL, restored.orientation());
            assertEquals(0.35f, restored.splitRatio(), 0.001f);
            assertNull(restored.first());
            assertEquals("ok", restored.second().id());
            assertSame(restored, restored.second().parent());
        }
        split.first(new Label("First"));
        assertInstanceOf(Label.class, Xaml.load(Xaml.save(split), SplitPanel.class).first());
    }

    @Test
    void loaderAndValidatorRejectAmbiguousSplitChildren() {
        var validator = new DocumentValidator(Xaml.defaultSchema());
        for (String invalid : List.of("<SplitPanel><Button/></SplitPanel>",
                "<SplitPanel><SplitPanel.First><Label/></SplitPanel.First><SplitPanel.First><Button/></SplitPanel.First></SplitPanel>",
                "<SplitPanel><SplitPanel.First><Button/><Label/></SplitPanel.First></SplitPanel>")) {
            assertFalse(validator.validate(invalid).valid());
            assertThrows(XamlLoadException.class, () -> Xaml.load(invalid));
        }
    }

    @Test
    void editorSwitchesBetweenExclusiveBarsAndDoesNotSerializeThem() {
        var editor = new CodeEditor("hello");
        editor.setUiContextInternal(ui);
        editor.openSearch(false);
        Widget search = editor.children().get(0);
        assertSame(editor, search.parent());
        assertSame(ui, search.uiContext());
        editor.openGoToLine();
        Widget goTo = editor.children().get(0);
        assertEquals(1, editor.children().size());
        assertNull(search.parent());
        assertNull(search.uiContext());
        assertSame(editor, goTo.parent());
        editor.measure(layout);
        editor.arrange(bounds);
        assertTrue(goTo.layoutBounds().height() > 0);
        assertTrue(Xaml.snapshot(editor).document().root().children().isEmpty());
        editor.closeGoToLine(false);
        assertNull(goTo.parent());
        assertTrue(editor.children().isEmpty());
        editor.openSearch(false);
        assertSame(search, editor.children().get(0));
        editor.dispose();
        assertNull(search.parent());
    }

    @Test
    void inlineTreeEditorFollowsRowResizeAndDetachesWhenCollapsed() {
        var tree = new TreeView();
        tree.setUiContextInternal(ui);
        var folder = tree.addRoot("folder").expanded(true);
        var file = folder.addChild("file");
        tree.measure(layout);
        tree.arrange(bounds);
        tree.startEditing(file, value -> fail("Collapsing the parent should cancel editing"));
        var row = file.rowButton();
        var input = assertInstanceOf(TextInput.class, row.children().get(0));
        assertSame(row, input.parent());
        assertSame(ui, input.uiContext());
        assertTrue(ui.focusManager().isFocused(input));
        row.arrange(bounds);
        float width = input.layoutBounds().width();
        row.arrange(new MutableRect(10, 20, 240, 120));
        assertEquals(width - 60, input.layoutBounds().width(), 0.001f);
        int[] calls = {0};
        input.renderer((draw, widget) -> calls[0]++);
        row.render(render);
        assertEquals(1, calls[0]);
        folder.expanded(false);
        assertFalse(tree.isEditing());
        assertFalse(ui.focusManager().isFocused(input));
        assertNull(input.parent());
        assertNull(input.uiContext());
    }

    private static final class Probe extends WidgetBase {
        int ticks;
        int disposals;
        @Override public void tick(FrameContext frame) { ticks++; }
        @Override public void dispose() { disposals++; super.dispose(); }
    }
}
