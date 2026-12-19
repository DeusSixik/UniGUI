package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.layout.Alignment;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.edit.Anchoring;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.edit.Inspector;
import dev.sixik.unigui.xaml.edit.NodePath;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.preview.Preview;
import dev.sixik.unigui.xaml.schema.Converters;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.SlotInfo;
import dev.sixik.unigui.xaml.schema.TypeInfo;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.GridBox;
import dev.sixik.unigui.widgets.containers.LinearLayout;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.interaction.DropDownBox;
import dev.sixik.unigui.widgets.navigation.Carousel;
import dev.sixik.unigui.widgets.navigation.ExpandablePanel;
import dev.sixik.unigui.widgets.navigation.TabControl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InspectorLayoutTest {
    private static final class Workspace extends Box {
        final VBox tools = new VBox();
        final GridBox cells = new GridBox();
        Widget item;
        boolean tiled;

        Workspace() {
            addChild(tools);
            addChild(cells);
        }

        void place(Widget child) {
            item = child;
            if (tiled) cells.addChild(child);
            else tools.addChild(child);
        }

        void tiled(boolean next) {
            if (tiled == next) return;
            tiled = next;
            if (item != null) place(item);
        }
    }

    @Test
    void liveSlotTracksThePreviewAndRevertsToItsDeclarationWhenDetached() {
        var schema = Schema.builtIns();
        schema.define("Workspace", () -> TypeInfo.of(Schema.name("Workspace"), Workspace.class, Workspace::new)
                .property("tiled", Converters.BOOLEAN, Workspace::tiled).bindable("tiled")
                .slot(SlotInfo.single("Item", Workspace::place, "Movable item"), TypeInfo.ContentLayout.FLEX)
                .liveLayout((host, slot) -> "Item".equals(slot) && host.tiled ? TypeInfo.ContentLayout.GRID : null)
                .build());
        String xml = """
                <Workspace tiled="{Binding tiles}">
                  <Workspace.Item><Label gridColumn="2" flexGrow="3"/></Workspace.Item>
                </Workspace>
                """;
        var session = EditorSession.create(xml, schema);
        var child = new NodePath(List.of(new NodePath.Step("Item", 0))).resolve(session.document()).orElseThrow();
        var data = XamlBindingContext.empty();
        var tiled = data.mutable("tiles", Boolean.class, false);
        try (var preview = new Preview(schema, LoadOptions.DEFAULT.bindingContext(data))) {
            var result = preview.show(session.document());
            assertTrue(result.shown(), result.message());
            session.layoutPreview(node -> preview.widgetOf(node).orElse(null), data);
            var root = (Workspace) preview.root().orElseThrow();
            var checks = new java.util.ArrayList<java.util.function.BooleanSupplier>();
            for (boolean grid : List.of(false, true, false, true)) {
                tiled.set(grid);
                root.measure(new LayoutContext(400, 200));
                root.arrange(new MutableRect(0, 0, 400, 200));
                assertSame(grid ? root.cells : root.tools, root.item.parent());
                if (!checks.isEmpty()) assertTrue(checks.get(0).getAsBoolean());
                checks.clear();
                var view = Inspector.inspect(session, child, checks::add);
                assertFalse(checks.get(0).getAsBoolean());
                assertEquals(grid ? "Parent slot" : "Inactive layout", view.property("gridColumn").category());
                assertEquals(grid ? "Inactive layout" : "Parent slot", view.property("flexGrow").category());
                assertEquals(grid ? Anchoring.Mode.SLOT : Anchoring.Mode.NONE, Anchoring.mode(session, child));
            }
            session.clearLayoutPreview();
            assertEquals(Anchoring.Mode.NONE, Anchoring.mode(session, child));
            assertEquals(0, session.undoCount());
            assertEquals(xml, session.text());
        }
    }

    @Test
    void customContainerDeclaresIndependentLayoutsForDirectContentAndNamedSlots() {
        var schema = Schema.builtIns();
        schema.define("Workspace", () -> TypeInfo.of(Schema.name("Workspace"), Workspace.class, Workspace::new)
                .content((host, child) -> host.tools.addChild(child))
                .contentLayout(TypeInfo.ContentLayout.FLEX)
                .slot(SlotInfo.many("Cells", (host, child) -> host.cells.addChild(child), "Grid content"),
                        TypeInfo.ContentLayout.GRID)
                .build());
        schema.alias("LegacyWorkspace", "Workspace");
        String xml = """
                <LegacyWorkspace>
                  <LegacyWorkspace.Cells><Label gridColumn="2" flexGrow="3"/></LegacyWorkspace.Cells>
                  <Label flexGrow="2"/>
                </LegacyWorkspace>
                """;
        var session = EditorSession.create(xml, schema);
        var tool = NodePath.of(0).resolve(session.document()).orElseThrow();
        var cell = new NodePath(List.of(new NodePath.Step("Cells", 0))).resolve(session.document()).orElseThrow();
        var tools = Inspector.inspect(session, tool);
        var cells = Inspector.inspect(session, cell);
        assertEquals("Parent slot", tools.property("flexGrow").category());
        assertNull(tools.property("gridColumn"));
        assertEquals("Parent slot", cells.property("gridColumn").category());
        assertEquals("Inactive layout", cells.property("flexGrow").category());
        assertEquals(Anchoring.Mode.NONE, Anchoring.mode(session, tool));
        assertEquals(Anchoring.Mode.SLOT, Anchoring.mode(session, cell));
        assertTrue(Anchoring.anchor(session, cell, "end", "center"));
        Workspace root = Xaml.load(session.text(), Workspace.class, schema, LoadOptions.DEFAULT);
        try {
            root.measure(new LayoutContext(400, 200));
            root.arrange(new MutableRect(0, 0, 400, 200));
            assertEquals(2, root.tools.children().get(0).layoutStyle().flexGrow());
            var layout = root.cells.children().get(0).layoutStyle();
            assertEquals(2, layout.gridColumnStart());
            assertEquals(Alignment.END, layout.horizontalAlignment());
        } finally {
            root.dispose();
        }
    }

    @Test
    void unresolvedStylesLeaveBothModesAvailableDuringEditing() {
        for (String declaration : List.of("BasedOn='Unknown'", "BasedOn='Cards'", "TargetType='Button'")) {
            var session = EditorSession.create("""
                    <VirtualListView xmlns:x="https://unigui.dev/xaml" Style="Cards">
                      <VirtualListView.Resources>
                        <Style x:Key="Cards" %s><Setter Property="viewMode" Value="grid"/></Style>
                      </VirtualListView.Resources>
                    </VirtualListView>
                    """.formatted(declaration));
            var view = Inspector.inspect(session, session.document().root());
            assertNotNull(view.property("itemHeight"), declaration);
            assertNotNull(view.property("gridColumns"), declaration);
        }
    }

    @Test
    void inheritedMarginAndAlignmentSurviveMovingAndUndoInStack() {
        var session = EditorSession.create("""
                <StackPanel xmlns:x="https://unigui.dev/xaml">
                  <StackPanel.Resources>
                    <x:String x:Key="Side">end</x:String>
                    <Style x:Key="Aligned">
                      <Setter Property="horizontalAlignment" Value="{StaticResource Side}"/>
                      <Setter Property="margin" Value="8"/>
                    </Style>
                  </StackPanel.Resources>
                  <Label Style="Aligned"/>
                </StackPanel>
                """);
        var child = NodePath.of(0).resolve(session.document()).orElseThrow();
        assertEquals("end", Anchoring.alignment(session, child, true));
        assertTrue(Anchoring.move(session, child, 3, 0));
        assertEquals("8 5 8 8", child.attributeText("margin", ""));
        session.undo();
        assertTrue(child.property("margin").isEmpty());
    }

    @Test
    void inheritedModeUsesNearestResourcesAndLocalOverridesWithoutCopyingSetters() {
        String xml = """
                <VBox xmlns:x="https://unigui.dev/xaml">
                  <VBox.Resources>
                    <Style x:Key="Base" TargetType="VirtualListView">
                      <Setter Property="viewMode" Value="list"/>
                      <Setter Property="position" Value="static"/>
                    </Style>
                  </VBox.Resources>
                  <HBox>
                    <HBox.Resources>
                      <Style x:Key="Cards" BasedOn="Base">
                        <Setter Property="viewMode" Value="grid"/>
                      </Style>
                    </HBox.Resources>
                    <VirtualListView Style="{StaticResource Cards}" itemHeight="25" left="3"/>
                  </HBox>
                </VBox>
                """;
        var session = EditorSession.create(xml);
        var node = NodePath.of(0, 0).resolve(session.document()).orElseThrow();
        var root = Xaml.load(xml);
        try {
            var list = (VirtualListView) root.children().get(0).children().get(0);
            assertEquals(VirtualListView.ViewMode.GRID, list.viewMode());
            var view = Inspector.inspect(session, node);
            assertEquals("Inactive layout", view.property("itemHeight").category());
            assertEquals("Inactive layout", view.property("left").category());
            assertNull(view.property("top"));
            assertNotNull(view.property("gridColumns"));
            assertTrue(node.property("viewMode").isEmpty());
            assertTrue(session.apply(Edits.setProperty(node, "viewMode", "list")));
            assertNull(Inspector.inspect(session, node).property("gridColumns"));
            session.undo();
            assertNotNull(Inspector.inspect(session, node).property("gridColumns"));
        } finally {
            root.dispose();
        }
    }

    @Test
    void styledAbsolutePositionUsesInheritedEdgesAndOnlyEditsThisInstance() {
        var session = EditorSession.create("""
                <HBox>
                  <HBox.Resources xmlns:x="https://unigui.dev/xaml">
                    <Style x:Key="Pinned" TargetType="Label">
                      <Setter Property="position" Value="absolute"/>
                      <Setter Property="right" Value="12"/>
                    </Style>
                  </HBox.Resources>
                  <Label Style="Pinned" flexGrow="1"/>
                  <Label Style="Pinned"/>
                </HBox>
                """);
        var node = NodePath.of(0).resolve(session.document()).orElseThrow();
        var sibling = NodePath.of(1).resolve(session.document()).orElseThrow();
        assertEquals("Inactive layout", Inspector.inspect(session, node).property("flexGrow").category());
        assertEquals(Anchoring.Mode.ABSOLUTE, Anchoring.mode(session, node));
        assertEquals("end", Anchoring.alignment(session, node, true));
        assertTrue(Anchoring.move(session, node, 5, 0));
        assertEquals("7", node.attributeText("right", ""));
        session.undo();
        assertTrue(node.property("right").isEmpty());
        assertTrue(Anchoring.anchor(session, node, "start", "start"));
        assertEquals("auto", node.attributeText("right", ""));
        assertEquals("start", Anchoring.alignment(session, node, true));
        assertEquals("end", Anchoring.alignment(session, sibling, true));
        var root = Xaml.load(session.text());
        try {
            assertTrue(root.children().get(0).layoutStyle().right().isAuto());
            assertFalse(root.children().get(1).layoutStyle().right().isAuto());
        } finally {
            root.dispose();
        }
        session.undo();
        assertEquals("end", Anchoring.alignment(session, node, true));
    }

    @ParameterizedTest
    @CsvSource({"TabControl,Tabs,false", "Carousel,Pages,false", "DropDownBox,Content,false",
            "ExpandablePanel,Content,true"})
    void slotFollowsTheContainerThatArrangesTheContent(String type, String slot, boolean flex) {
        for (boolean named : new boolean[]{false, true}) {
            String child = "<Label flexGrow='2'/>";
            String tag = type + "." + slot;
            String xml = "<" + type + ">" + (named ? "<" + tag + ">" + child + "</" + tag + ">" : child)
                    + "</" + type + ">";
            var session = EditorSession.create(xml);
            var node = new NodePath(List.of(new NodePath.Step(named ? slot : null, 0)))
                    .resolve(session.document()).orElseThrow();
            var view = Inspector.inspect(session, node);
            var root = Xaml.load(xml);
            var content = switch (type) {
                case "TabControl" -> ((TabControl) root).tabs().get(0).content();
                case "Carousel" -> ((Carousel) root).pages().get(0);
                case "DropDownBox" -> ((DropDownBox) root).content();
                case "ExpandablePanel" -> ((ExpandablePanel) root).contentHost().children().get(0);
                default -> throw new AssertionError(type);
            };
            assertNotNull(content.parent(), xml);
            assertEquals(flex, content.parent() instanceof LinearLayout<?>, xml);
            assertEquals(flex ? "Parent slot" : "Inactive layout", view.property("flexGrow").category(), xml);
            assertEquals(flex ? Anchoring.Mode.NONE : Anchoring.Mode.SLOT, Anchoring.mode(session, node), xml);
            assertEquals(flex, view.property("flexShrink") != null, xml);
            assertEquals("2", view.property("flexGrow").valueText());
            assertEquals("Container", Inspector.inspect(session, session.document().root())
                    .property("flexDirection").category());
        }
    }

    @Test
    void virtualListSeparatesGridFieldsFromListFieldsAndKeepsInactiveValues() {
        var session = EditorSession.create("<VirtualListView viewMode='list' gridCellWidth='84' itemHeight='22'/>");
        var node = session.document().root();
        var list = Inspector.inspect(session, node);
        assertEquals("Inactive layout", list.property("gridCellWidth").category());
        assertNull(list.property("gridCellHeight"));
        assertNull(list.property("gridColumns"));
        assertNull(list.property("columnGap"));
        assertNotNull(list.property("rowGap"));
        assertNotNull(Inspector.inspect(session.schema(), node).property("gridColumns"));
        assertTrue(session.apply(Edits.setProperty(node, "viewMode", "grid")));
        var grid = Inspector.inspect(session, node);
        assertEquals("84", grid.property("gridCellWidth").valueText());
        assertNotNull(grid.property("gridColumns"));
        assertNotNull(grid.property("columnGap"));
        assertEquals("Inactive layout", grid.property("itemHeight").category());
        session.undo();
        assertNull(Inspector.inspect(session, node).property("gridColumns"));
        assertEquals("22", node.attributeText("itemHeight", ""));
    }

    @Test
    void fixedColumnsDisableAutoFitWithoutLosingPreferredWidth() {
        var session = EditorSession.create("""
                <VirtualListView viewMode="grid" gridColumns="3" gridCellWidth="64" gridCellHeight="32"/>
                """);
        var node = session.document().root();
        var view = Inspector.inspect(session, node);
        assertEquals("Inactive layout", view.property("gridCellWidth").category());
        assertEquals("64", view.property("gridCellWidth").valueText());
        assertNotEquals("Inactive layout", view.property("gridCellHeight").category());
        assertTrue(session.apply(Edits.setProperty(node, "gridColumns", "0")));
        assertNotEquals("Inactive layout", Inspector.inspect(session, node).property("gridCellWidth").category());
        session.undo();
        assertEquals("Inactive layout", Inspector.inspect(session, node).property("gridCellWidth").category());
    }

    @Test
    void dynamicListModesKeepBothSetsOfPropertiesAvailable() {
        for (String mode : List.of("viewMode='{Binding mode}'", "style='cards'", "Style='Cards'", "class='tiles'")) {
            var session = EditorSession.create("<VirtualListView " + mode + "/>");
            var view = Inspector.inspect(session, session.document().root());
            assertNotNull(view.property("gridCellHeight"), mode);
            assertNotNull(view.property("itemHeight"), mode);
        }
    }

    @Test
    void anchoringATabContentsMovesTheWidgetInItsActualSlot() {
        var session = EditorSession.create("<TabControl><TabControl.Tabs><Label width='60' height='18'/>"
                + "</TabControl.Tabs></TabControl>");
        var node = new NodePath(List.of(new NodePath.Step("Tabs", 0))).resolve(session.document()).orElseThrow();
        assertTrue(Anchoring.anchor(session, node, "end", "center"));
        var tabs = Xaml.load(session.text(), TabControl.class);
        tabs.measure(new LayoutContext(320, 180));
        tabs.arrange(new MutableRect(0, 0, 320, 180));
        var item = tabs.tabs().get(0).content();
        var slot = item.parent().layoutBounds();
        assertTrue(slot.width() > 60 && slot.height() > 18);
        assertEquals(slot.right(), item.layoutBounds().right(), 0.01f);
        assertEquals(slot.y() + (slot.height() - 18) / 2, item.layoutBounds().y(), 0.01f);
        assertTrue(session.undo());
        assertTrue(node.attributeText("horizontalAlignment").isEmpty());
    }

    @Test
    void staticPositionDisablesOffsetsWithoutDisablingFlexSizing() {
        var session = EditorSession.create("<VBox><Label position='static' left='5'/></VBox>");
        var node = session.document().root().children().get(0);
        var view = Inspector.inspect(session, node);
        assertEquals("Inactive layout", view.property("left").category());
        assertNull(view.property("top"));
        assertEquals("Parent slot", view.property("flexGrow").category());
        assertTrue(session.apply(Edits.setProperty(node, "position", "relative")));
        assertEquals("Layout", Inspector.inspect(session, node).property("left").category());
        assertEquals("5", node.attributeText("left", ""));
    }

    @Test
    void parentSlotChangesAfterMovingAWidgetWithoutLosingItsDeclarations() {
        var session = EditorSession.create("<Box><GridBox><Label gridRow='2'/></GridBox><HBox/></Box>");
        var root = session.document().root();
        var grid = root.children().get(0);
        var flex = root.children().get(1);
        var label = grid.children().get(0);
        var before = Inspector.inspect(session, label);
        assertEquals("Parent slot", before.property("gridRow").category());
        assertNull(before.property("gridTemplateColumns"));
        assertNull(before.property("flexGrow"));
        assertTrue(session.apply(Edits.move(session.document(), label, flex, 0)));
        var after = Inspector.inspect(session, label);
        assertEquals("Parent slot", after.property("flexGrow").category());
        assertEquals("Inactive layout", after.property("gridRow").category());
        assertEquals("2", after.property("gridRow").valueText());
        assertNull(after.property("gridColumn"));
        assertTrue(after.unknown().isEmpty());
        assertTrue(session.apply(Edits.setProperty(label, "position", "absolute")));
        assertNull(Inspector.inspect(session, label).property("flexGrow"));
        assertNotNull(Inspector.inspect(session.schema(), label).property("gridColumn"));
    }

    @Test
    void nestedContainersExposeSeparateControlsForChildrenAndParent() {
        var session = EditorSession.create("<HBox><GridBox/></HBox>");
        var root = session.document().root();
        var rootView = Inspector.inspect(session, root);
        assertNull(rootView.property("flexGrow"));
        assertEquals("Container", rootView.property("flexDirection").category());
        var nested = Inspector.inspect(session, root.children().get(0));
        assertEquals("Parent slot", nested.property("flexGrow").category());
        assertEquals("Container", nested.property("gridTemplateColumns").category());
        assertEquals("Container", nested.property("rowGap").category());
        assertNull(nested.property("flexDirection"));
        assertNull(nested.property("gridRow"));
        assertEquals("Layout", nested.property("width").category());
    }
}
