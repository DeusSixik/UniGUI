package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.component.Args;
import dev.sixik.unigui.xaml.component.ComponentDefinition;
import dev.sixik.unigui.xaml.component.ComponentHost;
import dev.sixik.unigui.xaml.component.ComponentInstance;
import dev.sixik.unigui.xaml.component.FunctionEdits;
import dev.sixik.unigui.xaml.component.Promotions;
import dev.sixik.unigui.xaml.component.Renames;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.GraphEdits;
import dev.sixik.unigui.xaml.logic.GraphFragments;
import dev.sixik.unigui.xaml.logic.GraphSource;
import dev.sixik.unigui.xaml.logic.NodeCatalog;
import dev.sixik.unigui.xaml.schema.LoadContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Правки, которыми редактор меняет граф целыми кусками: копирование, сворачивание в функцию, функции и их имена.
 */
final class GraphFragmentsTest {
    private static final String SOURCE = """
            <Component x:Name="Probe" xmlns:x="https://unigui.dev/xaml">
              <Component.Contract>
                <Param Name="Out" Type="string" Default="idle"/>
                <Param Name="Price" Type="int" Default="4"/>
                <Event Name="Go" Direction="In"/>
              </Component.Contract>
              <Label id="label" text="{Param Out}"/>
              <Component.Graph>
                <Node Id="go" Type="Event.Go" X="0" Y="0"/>
                <Node Id="price" Type="Param.Get" Name="Price" X="0" Y="100"/>
                <Node Id="twice" Type="Math.Multiply" b="2" X="200" Y="100"/>
                <Node Id="more" Type="Math.Add" b="1" X="400" Y="100"/>
                <Node Id="set" Type="Param.Set" Name="Out" X="600" Y="0"/>
                <Wire From="go.then" To="set.exec"/>
                <Wire From="price.value" To="twice.a"/>
                <Wire From="twice.result" To="more.a"/>
                <Wire From="more.result" To="set.value"/>
              </Component.Graph>
            </Component>""";

    private final EditorSession session = EditorSession.open(DocumentSource.memory("probe", "Probe", SOURCE));

    private UiNode root() {
        return session.document().root();
    }

    private Object out() {
        ComponentHost host = new ComponentHost(ComponentDefinition.parse("probe", session.text()), session.schema());
        host.build(LoadContext.DEFAULT);
        ComponentInstance made = host.instance();
        made.send("Go", Args.empty());
        made.flush();
        return made.get("Out");
    }

    private GraphDefinition.Node node(String graph, String id) {
        return GraphEdits.read(root(), graph).nodes().stream().filter(node -> node.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void aCopyKeepsTheWiresInsideItAndGetsFreeNames() {
        String text = GraphFragments.copy(root(), GraphSource.EVENTS, List.of("twice", "more"));
        List<String> ids = GraphFragments.paste(session, GraphSource.EVENTS, text, 50, 300);
        assertEquals(2, ids.size());
        assertFalse(ids.contains("twice") || ids.contains("more"), ids.toString());
        var graph = GraphEdits.read(root());
        assertEquals(7, graph.nodes().size());
        assertEquals(5, graph.wires().size(), "only the wire between the copied nodes is copied");
        assertEquals(50.0f, node("", ids.get(0)).x());
        assertEquals(250.0f, node("", ids.get(1)).x(), "the distance between the nodes stays");
        assertEquals("2", node("", ids.get(0)).attributes().get("b"));
        session.undo();
        assertEquals(5, GraphEdits.read(root()).nodes().size(), "one undo step");
    }

    @Test
    void textThatIsNotAGraphIsNotPasted() {
        String before = session.text();
        for (String text : new String[]{null, "", "hello", "<Label text=\"x\"/>", "<Graph/>", "<Graph><Node"}) {
            assertEquals(List.of(), GraphFragments.paste(session, "", text, 0, 0));
        }
        assertEquals(before, session.text());
    }

    @Test
    void collapsedCalculationGivesTheSameResult() {
        assertEquals("9", out());
        assertEquals("", GraphFragments.collapse(session, "", List.of("twice", "more"), "Cost"));
        UiNode function = FunctionEdits.find(root(), "Cost").orElseThrow();
        assertEquals("true", function.attributeText("Pure", ""));
        assertEquals("value:int", function.attributeText("Inputs", ""));
        assertEquals(4, GraphEdits.read(root()).nodes().size(), "a call stands in place of the two nodes");
        assertEquals("9", out());
        session.undo();
        assertEquals(List.of(""), GraphSource.names(root()), "one undo step");
    }

    @Test
    void collapsedActionKeepsTheFlowAround() {
        assertEquals("", GraphFragments.collapse(session, "", List.of("set", "more"), "Show"));
        assertNotEquals("true", FunctionEdits.find(root(), "Show").orElseThrow().attributeText("Pure", "false"));
        assertEquals("9", out());
    }

    @Test
    void whatCannotBecomeAFunctionIsExplained() {
        String before = session.text();
        assertTrue(GraphFragments.collapse(session, "", List.of("go", "set"), "F").contains("must stay in its graph"));
        assertFalse(GraphFragments.collapse(session, "", List.of(), "F").isEmpty());
        assertEquals(before, session.text());
    }

    @Test
    void renamingAFunctionAndItsPinsFollowsTheCalls() {
        GraphFragments.collapse(session, "", List.of("twice", "more"), "Cost");
        assertTrue(Renames.function(session, "Cost", "Total"));
        assertTrue(Renames.functionPins(session, "Total", true, "base:int", "value", "base"));
        String output = FunctionEdits.find(root(), "Total").orElseThrow().attributeText("Outputs", "");
        String old = output.substring(0, output.indexOf(':'));
        assertTrue(Renames.functionPins(session, "Total", false, "sum:" + output.substring(old.length() + 1), old, "sum"));
        assertTrue(session.allDiagnostics().isEmpty(), session.allDiagnostics().toString());
        assertEquals("9", out());
        assertFalse(session.text().contains("Cost"), session.text());
    }

    @Test
    void theFlowGoesPastACallThatBecamePure() {
        assertTrue(session.apply(FunctionEdits.add(root(), "Work")));
        assertTrue(session.apply(GraphEdits.addNode(root(), "call", "Function.Call", Map.of("Name", "Work"), 0, 0)));
        assertTrue(session.apply(GraphEdits.disconnect(root(), "go.then", "set.exec")));
        assertTrue(session.apply(GraphEdits.connect(root(), "go.then", "call.exec")));
        assertTrue(session.apply(GraphEdits.connect(root(), "call.then", "set.exec")));
        assertEquals("9", out());
        assertTrue(Renames.pure(session, "Work", true));
        assertEquals("9", out());
        assertTrue(Renames.pure(session, "Work", false));
    }

    @Test
    void aRemovedInputTakesItsWiresAway() {
        GraphFragments.collapse(session, "", List.of("twice", "more"), "Cost");
        assertTrue(Renames.functionPins(session, "Cost", true, "", null, null));
        assertTrue(session.allDiagnostics().isEmpty(), session.allDiagnostics().toString());
        assertEquals("1", out());
    }

    @Test
    void localVariablesBelongToTheirFunction() {
        assertTrue(session.apply(FunctionEdits.add(root(), "Work")));
        assertTrue(session.apply(FunctionEdits.addLocal(root(), "Work", "Step", "int")));
        assertTrue(session.apply(GraphEdits.addNode(root(), "Work", "get", "Var.Get", Map.of("Name", "Step"), 0, 0)));
        assertTrue(Renames.local(session, "Work", "Step", "Round"));
        assertEquals("Round", node("Work", "get").attributes().get("Name"));
        var contract = ComponentDefinition.parse("probe", session.text()).contract();
        assertTrue(titles(NodeCatalog.entries(contract, "Work", List.of(), List.of())).contains("Get Round"));
        assertFalse(titles(NodeCatalog.entries(contract, "", List.of(), List.of())).contains("Get Round"));
        assertFalse(session.apply(GraphEdits.addNode(root(), "get", "Var.Get", Map.of("Name", "Round"), 0, 0)),
                "the event graph does not see the local variable");
    }

    private static List<String> titles(List<NodeCatalog.Entry> entries) {
        return entries.stream().map(NodeCatalog.Entry::title).toList();
    }

    @Test
    void createFunctionKeepsTheLookOfTheProperty() {
        UiNode label = root().children().stream().filter(n -> n.type().local().equals("Label")).findFirst().orElseThrow();
        assertTrue(session.apply(dev.sixik.unigui.xaml.edit.Edits.setProperty(label, "text", "Hello")));
        String name = Promotions.function(session, label, "text").orElseThrow();
        assertEquals(Promotions.Kind.FUNCTION, Promotions.bindingKind(label, "text").orElseThrow());
        ComponentHost host = new ComponentHost(ComponentDefinition.parse("probe", session.text()), session.schema());
        host.build(LoadContext.DEFAULT);
        assertEquals("Hello", ((dev.sixik.unigui.widgets.display.Label) Xaml.find(host, "label").orElseThrow()).text());
        assertTrue(Renames.function(session, name, "Caption"));
        assertTrue(session.text().contains("{Function Caption}"), session.text());
        session.undo();
        session.undo();
        assertTrue(session.text().contains("text=\"Hello\""), "one undo step removes the function and the binding");
    }

    @Test
    void commentsAndReroutesDoNotChangeTheResult() {
        var comment = new GraphDefinition.Comment("note", "Sum", 180, 70, 300, 120);
        assertTrue(session.apply(GraphEdits.addComment(root(), "", comment)));
        assertTrue(session.apply(GraphEdits.reroute(root(), "", "bend", false, "twice.result", "more.a", 300, 90)));
        assertTrue(session.apply(GraphEdits.reroute(root(), "", "flow", true, "go.then", "set.exec", 300, 0)));
        assertEquals("9", out());
        assertTrue(session.apply(GraphEdits.arrange(root(), "", Map.of("twice", new float[]{10, 20}, "more", new float[]{30, 40}),
                List.of(new GraphDefinition.Comment("note", "Total", 1, 2, 300, 120)))));
        assertEquals(10.0f, node("", "twice").x());
        assertEquals("Total", GraphEdits.read(root()).comments().get(0).text());
        session.undo();
        assertEquals(200.0f, node("", "twice").x(), "the group moves back in one step");
        assertEquals("Sum", GraphEdits.read(root()).comments().get(0).text());
    }
}
