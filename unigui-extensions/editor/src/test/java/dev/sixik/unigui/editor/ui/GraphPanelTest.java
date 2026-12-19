package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.NodeGraphItemMoveEndedEvent;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.graph.NodeGraph;
import dev.sixik.unigui.widgets.graph.NodeGraphItem;
import dev.sixik.unigui.widgets.graph.NodeGraphPortRef;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.GraphEdits;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GraphPanelTest {
    private static final String SOURCE = """
            <Component x:Name="Card" xmlns:x="https://unigui.dev/xaml">
              <Component.Contract>
                <Param Name="Title" Type="string" Default="idle"/>
                <Event Name="Refresh" Direction="In"/>
              </Component.Contract>
              <Label id="title" text="{Param Title}"/>
              <Component.Graph>
                <Node Id="refresh" Type="Event.Refresh" X="0" Y="0"/>
                <Node Id="set" Type="Param.Set" Name="Title" X="200" Y="0"/>
                <Wire From="refresh.then" To="set.exec"/>
              </Component.Graph>
            </Component>""";

    private EditorSession session;
    private XamlEditorDocument document;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        session = EditorSession.open(DocumentSource.memory("card", "Card", SOURCE));
        document = new XamlEditorDocument("card", "Card", session);
        shell = UiEditor.shell(document);
    }

    private GraphPanel panel() {
        EditorPanes.pane(shell, UiEditor.GRAPH).content();
        return (GraphPanel) shell.panel(UiEditor.GRAPH).orElseThrow();
    }

    private NodeGraph graph() {
        return panel().view();
    }

    private UiNode root() {
        return session.document().root();
    }

    private GraphDefinition definition() {
        return GraphEdits.read(root());
    }

    /** Конец перетаскивания приходит от указателя; тест подаёт то же событие напрямую (метод защищённый). */
    private void dispatch(NodeGraphItemMoveEndedEvent event) {
        try {
            java.lang.reflect.Method method = NodeGraph.class.getDeclaredMethod("dispatch", dev.sixik.unigui.api.event.Event.class);
            method.setAccessible(true);
            method.invoke(graph(), event);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static NodeGraphPortRef ref(String item, String port) {
        return new NodeGraphPortRef(item, port);
    }

    private static Button find(Widget widget, String id) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (id.equals(widget.id()) && widget instanceof Button button) return button;
        for (Widget child : widget.children()) {
            Button found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    @Test
    void theCanvasShowsTheNodesAndWiresOfTheDocument() {
        assertEquals(Map.of("nodes", 2, "wires", 1), panel().counts());
        NodeGraphItem set = graph().item("set");
        assertNotNull(set.port("exec"));
        assertNotNull(set.port("value"));
        assertNotNull(set.port("then"));
        assertNotNull(graph().item("refresh").port("then"));
    }

    // ------------------------------------------------------------------ куски графа и функции

    private java.util.List<String> ids(String graph) {
        return GraphEdits.read(root(), graph).nodes().stream().map(GraphDefinition.Node::id).toList();
    }

    private ComponentView view() {
        try {
            var field = GraphPanel.class.getDeclaredField("componentView");
            field.setAccessible(true);
            return (ComponentView) field.get(panel());
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void choose(java.util.List<dev.sixik.unigui.editor.ContextMenus.Entry> menu, String title) {
        menu.stream().filter(entry -> title.equals(entry.title())).findFirst().orElseThrow().action().run();
    }

    @Test
    void aWireOffersOnlyNodesItCanEnter() {
        assertNotNull(graph().spawn("Param_Get_Title", 0, 200));
        var offered = panel().matches(ref("Param_Get_1", "value"));
        var titles = offered.stream().map(match -> match.entry().title()).toList();
        assertTrue(titles.contains("Concat") && titles.contains("Set Title"), titles.toString());
        assertFalse(titles.contains("For each") || titles.contains("Get Title"), titles.toString());
        var contains = offered.stream().filter(match -> match.entry().title().equals("Contains text")).findFirst().orElseThrow();
        String id = panel().addFromWire(contains, ref("Param_Get_1", "value"), 200, 200).orElseThrow();
        assertTrue(definition().wires().stream().anyMatch(wire -> wire.toNode().equals(id) && wire.toPort().equals("text")));
        document.undo();
        assertFalse(ids("").contains(id), "the node and its wire are one step");
        assertEquals(1, definition().wires().size());
        assertEquals(java.util.List.of(), panel().matches(ref("set", "value")), "an input offers nothing");
    }

    @Test
    void severalNodesAndCommentsAreSelectedCopiedAndDeletedTogether() {
        assertEquals(dev.sixik.unigui.widgets.graph.NodeGraphControls.UNREAL, graph().controls());
        assertEquals(dev.sixik.unigui.widgets.graph.NodeGraphSelectionMode.MULTIPLE, graph().selectionMode());
        graph().selectItem("set");
        panel().addComment();
        graph().selectAllItems();
        assertEquals(2, graph().selectedItemIds().size());
        assertEquals(1, graph().selectedRegions().size());
        String text = panel().selectionText();
        assertTrue(text.contains("Comment") && text.contains("Param.Set"), text);

        choose(panel().nodeMenu(), "Delete");
        assertEquals(0, definition().nodes().size());
        assertEquals(0, definition().comments().size());
        document.undo();
        assertEquals(2, definition().nodes().size());
        assertEquals(1, definition().comments().size(), "one step brings everything back");
    }

    @Test
    void theSelectionSurvivesARebuildOfTheCanvas() {
        graph().selectItem("set");
        assertTrue(session.apply(GraphEdits.setAttribute(root(), "", "set", "value", "hello")));
        assertEquals(java.util.List.of("set"), graph().selectedItemIds());
    }

    @Test
    void linksAreBrokenAndMovedInOneStep() {
        assertTrue(session.apply(GraphEdits.addNode(root(), "other", "Param.Set", Map.of("Name", "Title"), 200, 200)));
        assertTrue(graph().moveLinks(ref("set", "exec"), ref("other", "exec")));
        assertEquals("other", definition().wires().get(0).toNode());
        document.undo();
        assertEquals("set", definition().wires().get(0).toNode());

        assertTrue(graph().breakLinks(ref("refresh", "then")));
        assertEquals(0, definition().wires().size());
        document.undo();
        choose(panel().pinMenu(ref("set", "exec")), "Break Link");
        assertEquals(0, definition().wires().size());
        assertEquals(0, graph().connections().size());
    }

    @Test
    void aFlowExitKeepsOneWire() {
        assertTrue(session.apply(GraphEdits.addNode(root(), "other", "Param.Set", Map.of("Name", "Title"), 200, 200)));
        assertTrue(session.apply(GraphEdits.connect(root(), "refresh.then", "other.exec")));
        assertEquals(1, definition().wires().size(), "the new wire replaces the old one");
        assertEquals("other", definition().wires().get(0).toNode());
    }

    @Test
    void anInputOffersTheNodesThatFeedIt() {
        var offered = panel().sources(ref("set", "value"));
        var concat = offered.stream().filter(match -> match.entry().title().equals("Concat")).findFirst().orElseThrow();
        String id = panel().addToWire(concat, ref("set", "value"), 0, 200).orElseThrow();
        assertTrue(definition().wires().stream().anyMatch(wire -> wire.fromNode().equals(id) && wire.toNode().equals("set")));
        assertEquals(java.util.List.of(id), graph().selectedItemIds());
    }

    @Test
    void aPinIsPromotedToAVariable() {
        assertTrue(session.apply(GraphEdits.setAttribute(root(), "", "set", "value", "hello")));
        choose(panel().pinMenu(ref("set", "value")), "Promote to Variable");
        assertEquals("", panel().problemText());
        var variable = dev.sixik.unigui.xaml.component.WidgetRoot.contract(root()).vars().get(0);
        assertEquals("hello", variable.defaultText());
        assertTrue(definition().wires().stream().anyMatch(wire -> wire.toPort().equals("value") && wire.toNode().equals("set")));
        document.undo();
        assertEquals(0, dev.sixik.unigui.xaml.component.WidgetRoot.contract(root()).vars().size());
        assertEquals(2, definition().nodes().size());
    }

    @Test
    void pinNamesReadLikeInBlueprint() {
        assertEquals("Item Count", GraphPanel.pinName("itemCount"));
        assertEquals("True", GraphPanel.pinName("true"));
        assertEquals("A", GraphPanel.pinName("a"));
    }

    @Test
    void aBendStandsOnTheWireInTheDocument() {
        var wire = graph().connections().get(0);
        assertNotNull(graph().insertReroute(wire.id(), 120, 40));
        assertEquals(3, definition().nodes().size());
        assertEquals(2, definition().wires().size());
        assertEquals("Flow.Reroute", definition().nodes().get(2).type());
        assertTrue(session.allDiagnostics().isEmpty(), session.allDiagnostics().toString());
        document.undo();
        assertEquals(Map.of("nodes", 2, "wires", 1), panel().counts());
    }

    @Test
    void aCommentIsStoredRenamedAndRemoved() {
        graph().selectItem("set");
        panel().addComment();
        assertEquals(1, definition().comments().size());
        var region = graph().regions().get(0);
        graph().renameRegion(region, "Title");
        assertEquals("Title", definition().comments().get(0).text());
        String id = region.id();
        session.apply(GraphEdits.removeComment(root(), "", id));
        assertEquals(0, graph().regions().size(), "the canvas follows the document");
    }

    @Test
    void aCommentKeyIsShownTranslatedAndKeptInTheDocument() {
        dev.sixik.unigui.xaml.logic.GraphComments.translator(text -> text.equals("card.comment") ? "Translated" : text);
        try {
            String source = SOURCE.replace("</Component.Graph>",
                    "  <Comment Id=\"note\" Text=\"card.comment\" X=\"-20\" Y=\"-40\" Width=\"400\" Height=\"200\"/>\n"
                            + "              </Component.Graph>");
            session = EditorSession.open(DocumentSource.memory("card", "Card", source));
            document = new XamlEditorDocument("card", "Card", session);
            shell = UiEditor.shell(document);
            assertEquals("Translated", graph().regions().get(0).title(), "the canvas shows the translation");
            assertEquals("card.comment", definition().comments().get(0).text(), "the document keeps the key");

            // Moving a node rewrites positions and comments; the key must not turn into its translation.
            NodeGraphItem set = graph().item("set");
            set.position(320.0f, 40.0f);
            dispatch(new NodeGraphItemMoveEndedEvent(graph(), "set", 200.0f, 0.0f, 320.0f, 40.0f, 0));
            assertEquals("card.comment", definition().comments().get(0).text());

            graph().renameRegion(graph().regions().get(0), "Plain text");
            assertEquals("Plain text", definition().comments().get(0).text(), "a renamed comment stores the new text");
        } finally {
            dev.sixik.unigui.xaml.logic.GraphComments.translator(null);
        }
    }

    @Test
    void copiedNodesArePastedIntoAnotherGraph() {
        graph().selectItem("set");
        String text = panel().selectionText();
        assertTrue(text.contains("Param.Set"), text);
        session.apply(dev.sixik.unigui.xaml.component.FunctionEdits.add(root(), "Work"));
        view().graph("Work");
        panel().paste(text, 100, 100);
        assertEquals(java.util.List.of("entry", "result", "set"), ids("Work"));
        assertEquals(java.util.List.of("set"), graph().selectedItemIds());
        assertEquals(2, ids("").size(), "the event graph is untouched");
        view().graph("");
        assertEquals(Map.of("nodes", 2, "wires", 1), panel().counts());
    }

    @Test
    void theSelectionBecomesAFunctionAndOpensFromItsCall() {
        graph().selectItem("set");
        panel().collapse();
        assertEquals("", panel().problemText());
        assertTrue(dev.sixik.unigui.xaml.component.FunctionEdits.find(root(), "Function1").isPresent());
        assertTrue(ids("").contains("Function_Call_1"), ids("").toString());
        graph().selectItem("Function_Call_1");
        choose(panel().nodeMenu(), "Open Function");
        assertEquals("Function1", view().graph());
        assertNotNull(graph().item("set"), "the moved node is in the function");
        document.undo();
        assertEquals("", view().graph(), "the function is gone, so the event graph is shown");
        assertEquals(Map.of("nodes", 2, "wires", 1), panel().counts());

        graph().selectItem("refresh");
        panel().collapse();
        assertTrue(panel().problemText().contains("must stay"), panel().problemText());
    }

    @Test
    void deletingAWidgetUsedByAFunctionRemovesTheNodeThere() {
        session.apply(dev.sixik.unigui.xaml.component.FunctionEdits.add(root(), "Work"));
        session.apply(GraphEdits.addNode(root(), "Work", "show", "Widget.Set", Map.of("Target", "title", "Property", "text"), 0, 0));
        var usage = dev.sixik.unigui.xaml.component.WidgetVariables.usages(root(), java.util.List.of("title"));
        assertEquals(1, usage.size());
        assertEquals("Work", usage.get(0).graph());
        GraphPanel.show(shell.context(), view(), usage.get(0).graph(), usage.get(0).node().id());
        assertEquals(java.util.List.of("show"), graph().selectedItemIds());
    }

    @Test
    void theBuiltInPaletteAddsANodeToTheDocumentAndUndoRemovesIt() {
        panel();
        assertNotNull(graph().nodeTypes().get("Math_Add"), "the palette is filled from the catalog");
        assertNotNull(graph().nodeTypes().get("Param_Set_Title"), "parameter nodes carry their name");
        assertNull(graph().nodeTypes().get("reroute"), "reroute nodes are not part of the document");

        NodeGraphItem created = graph().spawn("Math_Add", 100.0f, 100.0f);
        assertNotNull(created);
        assertEquals(3, definition().nodes().size());
        assertEquals(3, graph().items().size());
        GraphDefinition.Node node = definition().nodes().stream().filter(n -> n.id().equals(created.id())).findFirst().orElseThrow();
        assertEquals("Math.Add", node.type());
        assertEquals(100.0f, node.x());

        // Провод к созданной ноде работает: её идентификатор не ломает запись «нода.пин».
        graph().addConnection("c", ref(created.id(), "result"), ref("set", "value"));
        assertEquals(2, definition().wires().size());

        document.undo();
        document.undo();
        assertEquals(2, definition().nodes().size());
        assertEquals(2, graph().items().size(), "the canvas follows the undo");
    }

    @Test
    void aParameterNodeFromThePaletteKeepsItsName() {
        panel();
        NodeGraphItem created = graph().spawn("Param_Get_Title", 10.0f, 10.0f);
        GraphDefinition.Node node = definition().nodes().stream().filter(n -> n.id().equals(created.id())).findFirst().orElseThrow();
        assertEquals("Title", node.attributes().get("Name"));
    }

    @Test
    void aWireDrawnOnTheCanvasBecomesAnEditAndUndoRemovesIt() {
        assertTrue(session.apply(GraphEdits.addNode(root(), "add", "Math.Add", Map.of(), 100, 100)));
        graph().addConnection("new", ref("add", "result"), ref("set", "value"));
        assertEquals(2, definition().wires().size());
        assertTrue(session.text().contains("From=\"add.result\""), session.text());

        document.undo();
        assertEquals(1, definition().wires().size());
        assertEquals(1, graph().connections().size(), "the canvas follows the undo");
    }

    @Test
    void aWireTheGraphWouldRejectCannotBeDrawn() {
        String before = session.text();
        // поток выполнения нельзя подать в вход данных
        assertThrows(IllegalArgumentException.class,
                () -> graph().addConnection("bad", ref("refresh", "then"), ref("set", "value")));
        assertEquals(before, session.text());
        assertEquals(1, graph().connections().size());
    }

    @Test
    void removingANodeOnTheCanvasRemovesItAndItsWiresFromTheDocument() {
        graph().removeItem("set");
        assertEquals(1, definition().nodes().size());
        assertEquals(0, definition().wires().size());
        assertNull(graph().item("set"));

        document.undo();
        document.undo();
        assertEquals(2, definition().nodes().size());
        assertEquals(2, graph().items().size());
    }

    @Test
    void movingANodeWritesItsPosition() {
        NodeGraphItem set = graph().item("set");
        set.position(320.0f, 40.0f);
        dispatch(new NodeGraphItemMoveEndedEvent(graph(), "set", 200.0f, 0.0f, 320.0f, 40.0f, 0));
        GraphDefinition.Node node = definition().nodes().stream().filter(n -> n.id().equals("set")).findFirst().orElseThrow();
        assertEquals(320.0f, node.x());
        assertEquals(40.0f, node.y());
    }

    @Test
    void aPinValueEditedOnTheNodeWritesTheAttribute() {
        graph().item("set").value("value", "hello");
        graph().item("set").notifyValueChanged("value");
        GraphDefinition.Node node = definition().nodes().stream().filter(n -> n.id().equals("set")).findFirst().orElseThrow();
        assertEquals("hello", node.attributes().get("value"));
    }

    @Test
    void aNodeThatCannotBeResolvedStaysOnTheCanvasMarkedAsAnError() {
        // Удаление параметра ломает ноду Param.Set, которая на него ссылается.
        assertTrue(session.apply(dev.sixik.unigui.xaml.component.ContractEdits.remove(root(), "Param", "Title")));
        NodeGraphItem broken = graph().item("set");
        assertNotNull(broken, "the node is still visible so it can be fixed or deleted");
        assertEquals(2, broken.issueLevel());
        assertTrue(broken.ports().isEmpty());
        assertTrue(panel().problemText().contains("Title"), panel().problemText());
    }

    // ------------------------------------------------------------------ отладка

    private void runRefresh() {
        assertTrue(session.apply(GraphEdits.setAttribute(root(), "set", "value", "done")));
        EditorPanes.pane(shell, UiEditor.VIEWPORT).content();
        dev.sixik.unigui.xaml.component.ComponentHost host =
                (dev.sixik.unigui.xaml.component.ComponentHost) ((ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow())
                        .previewRoot();
        host.instance().send("Refresh", dev.sixik.unigui.xaml.component.Args.empty());
        host.instance().flush();
    }

    @Test
    void theDebugBarWalksThroughTheLastRunAndSelectsEachNode() {
        Widget content = EditorPanes.pane(shell, UiEditor.GRAPH).content();
        assertTrue(panel().debugText().startsWith("No runs yet"), panel().debugText());

        runRefresh();
        assertTrue(panel().debugText().startsWith("Run from refresh: 2 steps"), panel().debugText());

        find(content, "graph.debug.next").click();
        assertTrue(panel().debugText().startsWith("1/2 Event.Refresh refresh"), panel().debugText());
        assertEquals(java.util.List.of("refresh"), graph().selectedItemIds());

        find(content, "graph.debug.next").click();
        assertTrue(panel().debugText().startsWith("2/2 Param.Set set"), panel().debugText());
        assertEquals(java.util.List.of("set"), graph().selectedItemIds());

        find(content, "graph.debug.next").click();
        assertTrue(panel().debugText().startsWith("2/2"), "stepping stops at the last step");

        find(content, "graph.debug.prev").click();
        assertTrue(panel().debugText().startsWith("1/2"), panel().debugText());
    }

    @Test
    void clearingTheRecordResetsTheDebugBar() {
        Widget content = EditorPanes.pane(shell, UiEditor.GRAPH).content();
        runRefresh();
        find(content, "graph.debug.clear").click();
        assertTrue(panel().debugText().startsWith("No runs yet"), panel().debugText());
    }

    // ------------------------------------------------------------------ точки останова

    private dev.sixik.unigui.xaml.logic.GraphDebugger debugger() {
        EditorPanes.pane(shell, UiEditor.VIEWPORT).content();
        var host = (dev.sixik.unigui.xaml.component.ComponentHost)
                ((ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow()).previewRoot();
        assertNotNull(host);
        return componentPreviewOf(host);
    }

    /** Отладчик предпросмотра: его держит панель Viewport через общий ComponentView; достаём его по хосту. */
    private dev.sixik.unigui.xaml.logic.GraphDebugger componentPreviewOf(dev.sixik.unigui.xaml.component.ComponentHost host) {
        try {
            var field = ViewportPanel.class.getDeclaredField("componentView");
            field.setAccessible(true);
            ComponentView view = (ComponentView) field.get(shell.panel(UiEditor.VIEWPORT).orElseThrow());
            return view.preview().orElseThrow().debugger();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    @Test
    void aBreakpointIsMarkedAndStopsTheRunBeforeItsNode() {
        Widget content = EditorPanes.pane(shell, UiEditor.GRAPH).content();
        assertTrue(session.apply(GraphEdits.setAttribute(root(), "set", "value", "done")));
        graph().selectItem("set");
        find(content, "graph.debug.break").click();
        assertEquals(1, graph().item("set").issueLevel(), "the node carries the breakpoint mark");
        assertTrue(debugger().isBreakpoint("set"));

        EditorPanes.pane(shell, UiEditor.VIEWPORT).content();
        var host = (dev.sixik.unigui.xaml.component.ComponentHost)
                ((ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow()).previewRoot();
        host.instance().send("Refresh", dev.sixik.unigui.xaml.component.Args.empty());
        host.instance().flush();

        assertEquals("idle", host.instance().get("Title"), "the node with the breakpoint has not run");
        assertTrue(panel().debugText().startsWith("Paused before Param.Set set"), panel().debugText());
        assertEquals(java.util.List.of("set"), graph().selectedItemIds());

        find(content, "graph.debug.continue").click();
        assertEquals("done", host.instance().get("Title"));
        assertTrue(panel().debugText().startsWith("Run from refresh"), panel().debugText());
    }

    @Test
    void stepNodeWalksOneNodeAtATime() {
        Widget content = EditorPanes.pane(shell, UiEditor.GRAPH).content();
        assertTrue(session.apply(GraphEdits.setAttribute(root(), "set", "value", "done")));
        graph().selectItem("refresh");
        find(content, "graph.debug.break").click();

        EditorPanes.pane(shell, UiEditor.VIEWPORT).content();
        var host = (dev.sixik.unigui.xaml.component.ComponentHost)
                ((ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow()).previewRoot();
        host.instance().send("Refresh", dev.sixik.unigui.xaml.component.Args.empty());
        host.instance().flush();
        assertTrue(panel().debugText().startsWith("Paused before Event.Refresh refresh"), panel().debugText());

        find(content, "graph.debug.stepnode").click();
        assertTrue(panel().debugText().startsWith("Paused before Param.Set set"), panel().debugText());
        assertEquals("idle", host.instance().get("Title"));
        find(content, "graph.debug.stepnode").click();
        assertEquals("done", host.instance().get("Title"));
        assertTrue(panel().debugText().startsWith("Run from refresh"), panel().debugText());
    }

    @Test
    void deletingANodeDropsItsBreakpoint() {
        Widget content = EditorPanes.pane(shell, UiEditor.GRAPH).content();
        // Без значения у обязательного входа граф не запускается и экземпляра нет: сначала делаем граф полным.
        assertTrue(session.apply(GraphEdits.setAttribute(root(), "set", "value", "done")));
        var debugger = debugger();
        graph().selectItem("set");
        find(content, "graph.debug.break").click();
        assertTrue(debugger.isBreakpoint("set"));
        graph().removeItem("set");
        assertFalse(debugger.isBreakpoint("set"));
    }

    // ------------------------------------------------------------------ типизированные значения пинов

    @Test
    void pinValuesUseEditorsOfTheirTypeAndAreWrittenCanonically() {
        assertTrue(session.apply(GraphEdits.addNode(root(), "add", "Math.Add", Map.of(), 0, 100)));
        assertTrue(session.apply(GraphEdits.addNode(root(), "not", "Logic.Not", Map.of(), 200, 100)));

        NodeGraphItem add = graph().item("add");
        add.value("a", 3.0);
        add.notifyValueChanged("a");
        assertEquals("3", definition().nodes().stream().filter(n -> n.id().equals("add")).findFirst().orElseThrow()
                .attributes().get("a"), "a float 3.0 is written as 3");
        add.value("b", 2.5);
        add.notifyValueChanged("b");
        assertEquals("2.5", definition().nodes().stream().filter(n -> n.id().equals("add")).findFirst().orElseThrow()
                .attributes().get("b"));

        NodeGraphItem not = graph().item("not");
        not.value("value", true);
        not.notifyValueChanged("value");
        assertEquals("true", definition().nodes().stream().filter(n -> n.id().equals("not")).findFirst().orElseThrow()
                .attributes().get("value"));
        assertTrue(graph().item("not").editor("value").widget() instanceof dev.sixik.unigui.widgets.interaction.Checkbox,
                "a bool pin gets a checkbox, not a text field");
    }

    @Test
    void savedValuesComeBackInTheirEditors() {
        assertTrue(session.apply(GraphEdits.addNode(root(), "add", "Math.Add", Map.of("a", "4"), 0, 100)));
        assertEquals(4.0, ((Number) graph().item("add").editor("a").value()).doubleValue());
    }

    // ------------------------------------------------------------------ атрибуты из списка

    private static dev.sixik.unigui.api.widget.Widget findId(dev.sixik.unigui.api.widget.Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (dev.sixik.unigui.api.widget.Widget child : widget.children()) {
            var found = findId(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private dev.sixik.unigui.widgets.interaction.ComboBox attribute(String node, String attribute) {
        for (var widget : graph().item(node).allWidgets()) {
            var found = findId(widget, "graph.attr." + node + "." + attribute);
            if (found != null) return (dev.sixik.unigui.widgets.interaction.ComboBox) found;
        }
        throw new AssertionError("no attribute list " + node + "." + attribute);
    }

    private TypePicker typeOf(String node, String attribute) {
        for (var widget : graph().item(node).allWidgets()) {
            if (findId(widget, "graph.attr." + node + "." + attribute) instanceof TypePicker picker) return picker;
        }
        throw new AssertionError("no type " + node + "." + attribute);
    }

    private void addNode(String id, String type, java.util.Map<String, String> attributes) {
        assertTrue(session.apply(GraphEdits.addNode(root(), id, type, attributes, 0.0f, 200.0f)));
    }

    @Test
    void aComparisonOperatorIsPickedFromAList() {
        addNode("cmp", "Math.Compare", java.util.Map.of("Op", "=="));
        var op = attribute("cmp", "Op");
        assertEquals(java.util.List.of("==", "!=", "<", "<=", ">", ">="), op.items());
        assertEquals("==", op.selectedItem());
        op.selectedIndex(op.items().indexOf(">="));
        assertTrue(session.text().contains("Op=\"&gt;=\"") || session.text().contains("Op=\">=\""), session.text());
    }

    @Test
    void aParameterNodePicksItsNameFromTheContract() {
        addNode("get", "Param.Get", java.util.Map.of("Name", "Title"));
        assertTrue(session.apply(dev.sixik.unigui.xaml.component.ContractEdits.addParam(root(), "Other", "string", null)));
        graph().selectItem("get");
        var replace = panel().nodeMenu().stream().filter(entry -> "Replace Variable".equals(entry.title())).findFirst().orElseThrow();
        assertEquals(java.util.List.of("Other"), replace.children().stream().map(entry -> entry.title()).toList());
        replace.children().get(0).action().run();
        assertTrue(definition().nodes().stream().anyMatch(node -> "Other".equals(node.attributes().get("Name"))));
    }

    private java.util.List<GraphPanel.Match> offered(String node, String pin) {
        return panel().matches(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef(node, pin));
    }

    @Test
    void propertiesAreOfferedByTheWireOfAWidget() {
        assertTrue(session.apply(GraphEdits.addNode(root(), "ref", "Widget.Reference", java.util.Map.of("Target", "title"), 0, 0)));
        assertEquals("widget:Label", graph().port(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef("ref", "value")).type());
        var titles = offered("ref", "value").stream().map(match -> match.entry().title()).toList();
        assertTrue(titles.containsAll(java.util.List.of("Get Text", "Set Text", "Get Visibility", "Set Visibility")), titles.toString());
        assertTrue(titles.stream().noneMatch(title -> title.contains(".") || title.equals("Add child")
                || title.equals("Set property of a widget")), titles.toString());

        var show = offered("ref", "value").stream().filter(match -> match.entry().title().equals("Set Visibility"))
                .findFirst().orElseThrow();
        String id = panel().addFromWire(show, new dev.sixik.unigui.widgets.graph.NodeGraphPortRef("ref", "value"), 200, 0)
                .orElseThrow();
        assertTrue(session.text().contains("To=\"" + id + ".target\""), session.text());
        assertTrue(!session.text().contains("Property=\"visibility\" Target"), session.text());
        var get = offered("ref", "value").stream().filter(match -> match.entry().title().equals("Get Text")).findFirst().orElseThrow();
        String text = panel().addFromWire(get, new dev.sixik.unigui.widgets.graph.NodeGraphPortRef("ref", "value"), 200, 90)
                .orElseThrow();
        assertEquals("string", graph().port(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef(text, "value")).type());
    }

    @Test
    void mapNodesPickTheirTypesAndShowTableAndGridPins() {
        addNode("map", "Map.Make", java.util.Map.of("KeyType", "string", "Of", "string", "Count", "1",
                "key0", "sword", "value0", "sharp"));
        typeOf("map", "Of").choose("int");
        assertTrue(session.text().contains("sword") && !session.text().contains("sharp"), session.text());
        document.undo();
        assertTrue(session.text().contains("sharp"), "the type and the dropped value come back in one step");
        typeOf("map", "KeyType").choose("int");
        var types = graph().portTypes();
        assertEquals(dev.sixik.unigui.widgets.graph.node.PortShape.TABLE, types.get("map:int:string").shape());
        assertEquals(dev.sixik.unigui.editor.style.EditorStyles.pinColor("int"), types.get("map:int:string").argb());
        addNode("unique", "Set.Make", java.util.Map.of("Of", "int", "Count", "1"));
        assertEquals(dev.sixik.unigui.widgets.graph.node.PortShape.BRACES, types.get("set:int").shape());
        assertEquals("Map of Integer to String", TypeIcons.title("map:int:string"));
    }

    @Test
    void changingTheLiteralTypeDropsAValueThatNoLongerFits() {
        addNode("lit", "Value.Literal", java.util.Map.of("ValueType", "string", "Value", "hello"));
        typeOf("lit", "ValueType").choose("int");
        assertTrue(session.text().contains("ValueType=\"int\""), session.text());
        assertTrue(!session.text().contains("hello"), session.text());
    }

    @Test
    void runsInPlayAreShownByTheDebugBar() {
        panel();
        assertTrue(session.apply(GraphEdits.setAttribute(root(), "set", "value", "x")));
        var viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        EditorPanes.pane(shell, UiEditor.VIEWPORT).content();
        viewport.playing(true);
        var host = (dev.sixik.unigui.xaml.component.ComponentHost) viewport.playRoot();
        host.instance().send("Refresh", dev.sixik.unigui.xaml.component.Args.empty());
        host.instance().flush();
        assertTrue(panel().debugText().startsWith("Run from"), panel().debugText());
    }

    // ------------------------------------------------------------------ клавиша Delete

    private static void attach(dev.sixik.unigui.api.widget.Widget widget) {
        if (widget instanceof dev.sixik.unigui.widgets.containers.ChildContainer panel) panel.applyQueuedMutations();
        for (dev.sixik.unigui.api.widget.Widget child : widget.children()) attach(child);
    }

    /** Нажатие идёт настоящим маршрутом: корень окна, затем цель, затем обратно к корню. */
    private void press(dev.sixik.unigui.api.widget.Widget target, int key) {
        shell.shell().dock().selectPane(UiEditor.GRAPH);
        attach(shell.root());
        dev.sixik.unigui.impl.event.DefaultRoutedEventDispatcher.INSTANCE.dispatch(
                new dev.sixik.unigui.api.event.KeyPressedEvent(target, key, 0, 0));
    }

    @Test
    void deleteInTheGraphRemovesTheNodeAndNotTheWidgetSelectedInTheDocument() {
        session.select(root().children().get(0));
        panel();
        graph().selectItem("set");
        press(graph(), dev.sixik.unigui.api.input.KeyCodes.DELETE);

        assertEquals(1, definition().nodes().size(), session.text());
        assertEquals("refresh", definition().nodes().get(0).id());
        assertEquals(1, graph().items().size(), "only the selected node leaves the canvas");
        assertTrue(session.text().contains("id=\"title\""), "the body widget stays: " + session.text());
    }

    @Test
    void deleteWithAListInsideANodeFocusedStillActsOnTheGraph() {
        addNode("cmp", "Math.Compare", java.util.Map.of("Op", "=="));
        session.select(root().children().get(0));
        graph().selectItem("cmp");
        press(attribute("cmp", "Op"), dev.sixik.unigui.api.input.KeyCodes.DELETE);

        assertEquals(2, definition().nodes().size(), session.text());
        assertTrue(session.text().contains("id=\"title\""), session.text());
    }

    @Test
    void aDocumentThatStopsParsingDoesNotWipeTheCanvas() {
        panel();
        int before = graph().items().size();
        session.replaceText(session.text().replace("<Label id=\"title\" text=\"{Param Title}\"/>", ""));
        assertEquals(before, graph().items().size(), "the nodes stay visible while the body is missing");
        assertTrue(!panel().problemText().isEmpty(), "the reason is shown");
    }

    @Test
    void theRootWidgetOfAComponentCannotBeDeleted() {
        session.select(root().children().get(0));
        assertTrue(!UiEdits.hasMovableSelection(session));
        assertTrue(!UiEdits.deleteSelected(session), "a component must keep its body");
        assertTrue(session.text().contains("id=\"title\""), session.text());
    }

    @Test
    void deleteStillRemovesAWidgetWhenTheGraphIsNotFocused() {
        session.replaceText(session.text().replace("<Label id=\"title\" text=\"{Param Title}\"/>",
                "<VBox id=\"body\"><Label id=\"title\" text=\"{Param Title}\"/></VBox>"));
        session.select(root().children().get(0).children().get(0));
        var inspector = EditorPanes.pane(shell, UiEditor.INSPECTOR).content();
        attach(shell.root());
        dev.sixik.unigui.impl.event.DefaultRoutedEventDispatcher.INSTANCE.dispatch(
                new dev.sixik.unigui.api.event.KeyPressedEvent(inspector, dev.sixik.unigui.api.input.KeyCodes.DELETE, 0, 0));
        assertTrue(!session.text().contains("id=\"title\""), "the shell shortcut still works elsewhere: " + session.text());
    }
}
