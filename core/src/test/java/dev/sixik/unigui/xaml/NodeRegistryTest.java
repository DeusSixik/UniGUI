package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.component.Args;
import dev.sixik.unigui.xaml.component.ComponentDefinition;
import dev.sixik.unigui.xaml.component.ComponentHost;
import dev.sixik.unigui.xaml.component.ComponentInstance;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.GraphCompiler;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.NodeCatalog;
import dev.sixik.unigui.xaml.logic.node.BlueprintNodes;
import dev.sixik.unigui.xaml.logic.node.Exec;
import dev.sixik.unigui.xaml.logic.node.FlowNode;
import dev.sixik.unigui.xaml.logic.node.GraphNode;
import dev.sixik.unigui.xaml.logic.node.InputPort;
import dev.sixik.unigui.xaml.logic.node.NodeAttribute;
import dev.sixik.unigui.xaml.logic.node.NodePalette;
import dev.sixik.unigui.xaml.logic.node.NodeScope;
import dev.sixik.unigui.xaml.logic.node.NodePorts;
import dev.sixik.unigui.xaml.logic.node.NodeProvider;
import dev.sixik.unigui.xaml.logic.node.NodeRegistry;
import dev.sixik.unigui.xaml.logic.node.NodeType;
import dev.sixik.unigui.xaml.logic.node.OutputPort;
import dev.sixik.unigui.xaml.logic.node.PinTypes;
import dev.sixik.unigui.xaml.logic.node.PureNode;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Ноды, которые мод описывает классом с аннотациями и регистрирует одним вызовом. */
final class NodeRegistryTest {
    @GraphNode(id = "Test.Clamp", title = "Clamp", category = "Math", sign = "CLAMP")
    public static final class Clamp extends PureNode {
        @InputPort
        public double value;
        @InputPort(initial = "0")
        public double min;
        @InputPort(initial = "1")
        public double max;
        @OutputPort
        public double result;

        @Override
        protected void compute() {
            result = Math.max(min, Math.min(max, value));
        }
    }

    /** Тип выхода — тип элемента подключённого списка. */
    @GraphNode(id = "Test.First", title = "First item", category = "Lists")
    public static final class First extends PureNode {
        @InputPort(type = "list:T")
        public List<?> list;
        @OutputPort(type = "T")
        public Object first;
        @OutputPort
        public boolean found;

        @Override
        protected void compute() {
            found = !list.isEmpty();
            first = found ? list.get(0) : null;
        }
    }

    /** Число выходов потока задаёт настройка. */
    @GraphNode(id = "Test.Times", title = "Times", category = "Flow")
    public static final class Times extends FlowNode {
        @NodeAttribute(min = 1, max = 4, initial = "2")
        public int count = 1;
        @OutputPort
        public Exec then;

        @Override
        protected void ports(NodePorts ports) {
            ports.output("extra", PinTypes.EXEC);
        }

        @Override
        protected void run() {
            for (int i = 0; i < count; i++) then.fire();
        }
    }

    /** Семейство нод, зависящих от документа: {@code Probe.Out} читает параметр {@code Out}. */
    @GraphNode(id = "Probe.*", title = "Probe", category = "Parameters")
    public static final class Probe extends PureNode {
        @OutputPort
        public Object value;
        private String param;

        @Override
        protected void ports(NodePorts ports) {
            NodeScope scope = scope();
            param = scope.suffix();
            var found = scope.contract().param(param).orElseThrow(() -> scope.fail("Probe '" + scope.nodeId()
                    + "' looks for parameter '" + param + "' which is not there."));
            ports.type("value", found.type().name());
        }

        @Override
        protected void compute() {
            value = runtime().instance().get(param);
        }

        @Override
        protected void palette(NodePalette palette) {
            for (var declared : palette.contract().params()) palette.add("Probe." + declared.name(), "Probe " + declared.name(), "Parameters");
        }
    }

    @BeforeAll
    static void register() {
        NodeRegistry.register(Clamp.class, First.class, Times.class, Probe.class);
    }

    @AfterAll
    static void unregister() {
        for (String id : List.of("Test.Clamp", "Test.First", "Test.Times", "Probe.*")) NodeRegistry.unregister(id);
    }

    @Test
    void aNodeFamilyReadsTheDocument() {
        ComponentInstance made = run(component("""
                <Node Id="probe" Type="Probe.Out"/>
                <Node Id="add" Type="Math.Add" b="2"/>
                <Node Id="set" Type="Param.Set" Name="Out"/>
                <Wire From="go.then" To="set.exec"/>
                <Wire From="probe.value" To="add.a"/>
                <Wire From="add.result" To="set.value"/>"""));
        assertEquals(2.0, ((Number) made.get("Out")).doubleValue());

        ComponentDefinition definition = ComponentDefinition.parse("probe", component("<Node Id=\"p\" Type=\"Probe.Out\"/>"));
        assertEquals("float", pin(definition, definition.graph(), "p", "value").type());
        assertTrue(NodeCatalog.entries(definition.contract()).stream().anyMatch(entry -> entry.type().equals("Probe.Out")
                && entry.title().equals("Probe Out")));
        String missing = assertThrows(XamlLoadException.class, () -> ComponentDefinition.parse("probe",
                component("<Node Id=\"p\" Type=\"Probe.Gone\"/>")).program()).getMessage();
        assertTrue(missing.contains("Probe 'p' looks for parameter 'Gone' which is not there."), missing);
    }

    private static String component(String graph) {
        return """
                <Component x:Name="Probe" xmlns:x="https://unigui.dev/xaml">
                  <Component.Contract>
                    <Param Name="Out" Type="float" Default="0"/>
                    <Event Name="Go" Direction="In"/>
                  </Component.Contract>
                  <Label id="label" text="x"/>
                  <Component.Graph>
                    <Node Id="go" Type="Event.Go"/>
                """ + graph + "\n  </Component.Graph>\n</Component>";
    }

    private static ComponentInstance run(String source) {
        ComponentHost host = new ComponentHost(ComponentDefinition.parse("probe", source), Schema.builtIns());
        host.build(LoadContext.DEFAULT);
        ComponentInstance made = host.instance();
        made.send("Go", Args.empty());
        made.flush();
        return made;
    }

    @Test
    void registeredNodesRunInTheGraph() {
        ComponentInstance made = run(component("""
                <Node Id="make" Type="List.Make" Of="float" Count="2" item0="7" item1="3"/>
                <Node Id="first" Type="Test.First"/>
                <Node Id="clamp" Type="Test.Clamp" max="5"/>
                <Node Id="set" Type="Param.Set" Name="Out"/>
                <Wire From="go.then" To="set.exec"/>
                <Wire From="make.list" To="first.list"/>
                <Wire From="first.first" To="clamp.value"/>
                <Wire From="clamp.result" To="set.value"/>"""));
        assertEquals(5.0, ((Number) made.get("Out")).doubleValue());
    }

    @Test
    void settingsAndExtraPinsComeFromTheClass() {
        ComponentInstance made = run(component("""
                <Node Id="times" Type="Test.Times" Count="3"/>
                <Node Id="get" Type="Param.Get" Name="Out"/>
                <Node Id="add" Type="Math.Add" b="1"/>
                <Node Id="set" Type="Param.Set" Name="Out"/>
                <Wire From="go.then" To="times.exec"/>
                <Wire From="times.then" To="set.exec"/>
                <Wire From="get.value" To="add.a"/>
                <Wire From="add.result" To="set.value"/>"""));
        assertEquals(3.0, ((Number) made.get("Out")).doubleValue());

        String tooMany = assertThrows(XamlLoadException.class, () -> ComponentDefinition.parse("probe",
                component("<Node Id=\"times\" Type=\"Test.Times\" Count=\"9\"/>")).program()).getMessage();
        assertTrue(tooMany.contains("Node 'times': Count must be 1 to 4."), tooMany);
        String unknown = assertThrows(XamlLoadException.class, () -> ComponentDefinition.parse("probe",
                component("<Node Id=\"c\" Type=\"Test.Clamp\" Speed=\"2\"/>")).program()).getMessage();
        assertTrue(unknown.contains("Unknown attribute 'Speed'"), unknown);
    }

    @Test
    void typesFollowTheWiresAndThePaletteListsTheNodes() {
        ComponentDefinition definition = ComponentDefinition.parse("probe", component("""
                <Node Id="make" Type="List.Make" Of="int" Count="1"/>
                <Node Id="first" Type="Test.First"/>
                <Node Id="loose" Type="Test.First"/>
                <Node Id="times" Type="Test.Times"/>
                <Wire From="make.list" To="first.list"/>"""));
        GraphDefinition graph = definition.graph();
        assertEquals("int", pin(definition, graph, "first", "first").type());
        assertEquals("list:int", pin(definition, graph, "first", "list").type());
        assertEquals("any", pin(definition, graph, "loose", "first").type(), "nothing wired: the type stays open");
        List<String> times = GraphCompiler.shape(definition.contract(), graph, node(graph, "times")).pins().stream()
                .map(pin -> (pin.input() ? "in:" : "out:") + pin.id()).toList();
        assertEquals(List.of("in:exec", "out:then", "out:extra"), times);

        List<NodeCatalog.Entry> entries = NodeCatalog.entries(definition.contract());
        NodeCatalog.Entry clamp = entries.stream().filter(entry -> entry.type().equals("Test.Clamp")).findFirst().orElseThrow();
        assertEquals("Clamp", clamp.title());
        assertEquals("Math", clamp.category());
        assertEquals(Map.of("min", "0", "max", "1"), clamp.attributes());
        assertEquals(Map.of("Count", "2"), entries.stream().filter(entry -> entry.type().equals("Test.Times"))
                .findFirst().orElseThrow().attributes());
        assertEquals("CLAMP", NodeRegistry.find("Test.Clamp").map(NodeType::sign).orElseThrow());
        assertTrue(NodeRegistry.types(BlueprintNodes.class).stream().anyMatch(type -> type.id().equals("Math.Add")),
                "the built-in nodes are registered the same way");
    }

    private static GraphDefinition.Node node(GraphDefinition graph, String id) {
        return graph.nodes().stream().filter(node -> node.id().equals(id)).findFirst().orElseThrow();
    }

    private static GraphCompiler.Pin pin(ComponentDefinition definition, GraphDefinition graph, String node, String id) {
        return GraphCompiler.shape(definition.contract(), graph, node(graph, node)).pins().stream()
                .filter(pin -> pin.id().equals(id)).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------ ошибки описания

    public static final class NotAnnotated extends PureNode {
        @Override
        protected void compute() {
        }
    }

    @GraphNode(id = "Test.Bad", title = "Bad", category = "Test")
    public static final class ExecOnPure extends PureNode {
        @OutputPort
        public Exec then;

        @Override
        protected void compute() {
        }
    }

    @GraphNode(id = "Math.Add", title = "Again", category = "Math")
    public static final class Duplicate extends PureNode {
        @Override
        protected void compute() {
        }
    }

    /** Редактор, который принимает только свои ноды (как будущий граф шейдера). */
    public static final class Picky implements NodeProvider {
        @Override
        public String reject(NodeType type) {
            return "only shader nodes";
        }
    }

    @GraphNode(id = "Test.Picky", title = "Picky", category = "Test", providers = {BlueprintNodes.class, Picky.class})
    public static final class ForPicky extends PureNode {
        @Override
        protected void compute() {
        }
    }

    @Test
    void wrongDescriptionsAreExplainedAtRegistration() {
        assertTrue(assertThrows(IllegalArgumentException.class, () -> NodeRegistry.register(NotAnnotated.class))
                .getMessage().contains("has no @GraphNode"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> NodeRegistry.register(ExecOnPure.class))
                .getMessage().contains("only a FlowNode has execution outputs"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> NodeRegistry.register(Duplicate.class))
                .getMessage().contains("'Math.Add' is already registered"));
        String picky = assertThrows(IllegalArgumentException.class, () -> NodeRegistry.register(ForPicky.class)).getMessage();
        assertTrue(picky.contains("does not fit Picky: only shader nodes"), picky);
        assertTrue(NodeRegistry.find("Test.Picky").isEmpty(), "nothing is registered after a failure");
    }
}
