package dev.sixik.unigui.xaml.logic;

import dev.sixik.unigui.widgets.graph.NodeGraphPortKind;
import dev.sixik.unigui.widgets.graph.runtime.GraphExecutor;
import dev.sixik.unigui.widgets.graph.runtime.GraphIssue;
import dev.sixik.unigui.widgets.graph.runtime.GraphModel;
import dev.sixik.unigui.widgets.graph.runtime.NodeBehavior;
import dev.sixik.unigui.xaml.SourceLocation;
import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.component.Library;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.component.WidgetMembers;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.node.*;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.SchemaContributions;
import dev.sixik.unigui.xaml.struct.Structs;

import java.util.*;

/**
 * Превращает {@link GraphDefinition} в проверенную {@link GraphProgram}.
 *
 * <p>Компилятор знает, какие пины у каждого типа ноды, и поэтому находит ошибки до запуска: неизвестный тип или
 * функция, провод к несуществующему пину, провод потока в данные, несовместимые типы, вход без значения. Каждая
 * ошибка указывает позицию в документе.</p>
 *
 * <h2>Типы нод</h2>
 * <p>Компилятор не знает ни одного типа ноды сам: каждый описан классом с
 * {@link dev.sixik.unigui.xaml.logic.node.GraphNode} и зарегистрирован в {@link NodeRegistry}. Встроенные —
 * {@link dev.sixik.unigui.xaml.logic.node.builtin.BuiltinNodes} и {@link DocumentNodes}.</p>
 */
public final class GraphCompiler {
    static final String EXEC = "exec";
    private static final String ANY = "any";
    /**
     * Ссылка на экземпляр компонента: результат {@code Component.Create}, цель {@code Dispatcher.Bind}.
     */
    private static final String COMPONENT = "component";
    /**
     * Ссылка на любой виджет; {@code widget:Label} уточняет, на какой.
     */
    private static final String WIDGET = "widget";
    private final String component;
    private final Contract contract;
    /**
     * {@code false} при правке: граф может быть недособран (обязательные входы без проводов), это не ошибка.
     */
    private final boolean complete;
    private final Map<String, GraphProgram.CustomEvent> customEvents = new LinkedHashMap<>();
    private final Map<String, GraphDefinition.Node> allNodes = new LinkedHashMap<>();
    /**
     * Функция, граф которой компилируется; {@code null} у графа событий.
     */
    private final FunctionDefinition function;
    /**
     * Провода по приёмнику: по ним выводятся типы нод, которые принимают что угодно.
     */
    private final Map<String, GraphDefinition.Wire> incoming = new HashMap<>();
    private final Map<String, Spec> known = new HashMap<>();
    private final Set<String> resolving = new HashSet<>();

    private GraphCompiler(String component, Contract contract, boolean complete, FunctionDefinition function) {
        this.component = component;
        this.contract = contract;
        this.complete = complete;
        this.function = function;
    }

    /**
     * @return операции ноды {@code Math.Compare} в порядке показа
     */
    public static List<String> compareOperators() {
        return dev.sixik.unigui.xaml.logic.node.builtin.MathNodes.COMPARE_OPERATORS;
    }

    /**
     * Компилирует граф.
     *
     * @param componentId идентификатор компонента для сообщений
     * @param graph       граф из документа
     * @param contract    контракт компонента: события и параметры, на которые ссылаются ноды
     * @return программа
     * @throws XamlLoadException при первой же ошибке, с позицией в документе
     */
    public static GraphProgram compile(String componentId, GraphDefinition graph, Contract contract) {
        return run(componentId, graph, contract, true);
    }

    /**
     * Проверяет граф так же, как {@link #compile}, но допускает недособранность: обязательный вход без провода и
     * значения не ошибка. Нужен редактору графа, где промежуточные состояния неизбежны. Типы, пины, функции,
     * структуры и циклы по данным проверяются полностью.
     *
     * @param componentId идентификатор компонента для сообщений
     * @param graph       граф из документа
     * @param contract    контракт компонента
     * @return программа (для запуска не годится, если граф не полон)
     * @throws XamlLoadException при первой же ошибке, с позицией в документе
     */
    public static GraphProgram check(String componentId, GraphDefinition graph, Contract contract) {
        return run(componentId, graph, contract, false);
    }

    private static GraphProgram run(String componentId, GraphDefinition graph, Contract contract, boolean complete) {
        return Library.in(contract.library(), () -> {
            Map<String, GraphProgram> functions = new LinkedHashMap<>();
            for (FunctionDefinition function : contract.functions()) {
                functions.put(function.name(), new GraphCompiler(componentId, contract, complete, function)
                        .run(function.graph(), Map.of()));
            }
            return new GraphCompiler(componentId, contract, complete, null).run(graph, functions);
        });
    }

    /**
     * Можно ли соединить пины с такими типами. Так редактор отбирает ноды, подходящие к протянутому проводу.
     *
     * @param from тип выхода
     * @param to   тип входа
     * @return {@code true}, если провод допустим; числа и строки при этом преобразуются сами
     */
    public static boolean connects(String from, String to) {
        return EXEC.equals(from) == EXEC.equals(to) && compatible(from, to);
    }

    /**
     * Описывает форму ноды, не компилируя весь граф. Редактор по ней рисует пины, а палитра проверяет, что нода
     * собирается. Форма зависит от атрибутов ноды (какой параметр, сколько выходов у {@code Flow.Sequence}) и от
     * соседей по графу (пользовательские события).
     *
     * @param contract контракт компонента
     * @param graph    граф, в котором стоит нода
     * @param node     нода
     * @return форма
     * @throws XamlLoadException если нода неверна: неизвестный тип, ссылка на несуществующий параметр, плохой атрибут
     */
    public static Shape shape(Contract contract, GraphDefinition graph, GraphDefinition.Node node) {
        return shape(contract, "", graph, node);
    }

    /**
     * То же, что {@link #shape(Contract, GraphDefinition, GraphDefinition.Node)}, для графа функции.
     *
     * @param contract контракт компонента
     * @param function имя функции или пустая строка для графа событий
     * @param graph    граф, в котором стоит нода
     * @param node     нода
     * @return форма
     * @throws XamlLoadException если нода неверна
     */
    public static Shape shape(Contract contract, String function, GraphDefinition graph, GraphDefinition.Node node) {
        return Library.in(contract.library(), () -> describe(contract, function, graph, node));
    }

    /**
     * Контракт виджета, на который ведёт ссылка, подключённая к входу ноды: по нему редактор предлагает параметры и
     * события.
     *
     * @param contract контракт документа
     * @param function имя функции или пустая строка для графа событий
     * @param graph    граф
     * @param node     нода
     * @param pin      вход со ссылкой
     * @return контракт; пусто, если ссылки нет или она без уточнения
     */
    public static Optional<Contract> referenced(Contract contract, String function, GraphDefinition graph,
                                                GraphDefinition.Node node, String pin) {
        return Library.in(contract.library(), () -> {
            GraphCompiler compiler = new GraphCompiler("shape", contract, false, contract.function(function).orElse(null));
            compiler.remember(graph);
            return DocumentNodes.referencedContract(compiler.wired(node, pin));
        });
    }

    /**
     * Тип, который приходит на вход ноды по проводу.
     *
     * @param contract контракт документа
     * @param function имя функции или пустая строка для графа событий
     * @param graph    граф
     * @param node     нода
     * @param pin      вход
     * @return тип или {@code any}, если провода нет
     */
    public static String incoming(Contract contract, String function, GraphDefinition graph, GraphDefinition.Node node,
                                  String pin) {
        return Library.in(contract.library(), () -> {
            GraphCompiler compiler = new GraphCompiler("shape", contract, false, contract.function(function).orElse(null));
            compiler.remember(graph);
            return compiler.wired(node, pin);
        });
    }

    private static Shape describe(Contract contract, String function, GraphDefinition graph, GraphDefinition.Node node) {
        GraphCompiler compiler = new GraphCompiler("shape", contract, false, contract.function(function).orElse(null));
        compiler.remember(graph);
        compiler.allNodes.put(node.id(), node);
        compiler.collectCustomEvents(graph);
        Spec spec = compiler.specOf(node);
        List<Pin> pins = new ArrayList<>();
        for (Port port : spec.ports()) pins.add(new Pin(port.id(), port.input(), port.type(), port.required()));
        return new Shape(pins, spec.attributes());
    }

    /**
     * Показание реестров, от которых зависит результат компиляции: функции и зарегистрированные компоненты.
     * Скомпилированная программа устаревает, когда оно меняется.
     *
     * @return число, меняющееся при изменении любого из реестров
     */
    public static long stamp() {
        Library library = Library.current();
        return (((GraphFunctions.version() * 1_000_003L + SchemaContributions.version()) * 1_000_033L + Structs.version())
                * 1_000_037L + (library == null ? 0L : library.version() + 1L)) * 1_000_039L + NodeRegistry.version();
    }

    /**
     * Ключ поведения в исполнителе: тип плюс идентификатор ноды, чтобы две ноды одного типа не делили поведение.
     */
    private static String behaviorKey(GraphDefinition.Node node) {
        return node.type() + "#" + node.id();
    }

    /**
     * Данные совместимы, если типы совпадают, либо оба числовые, либо приёмник строка/любой (значение печатается).
     */
    private static boolean compatible(String from, String to) {
        if (from.equals(to) || ANY.equals(from) || ANY.equals(to)) return true;
        if (isReference(from) || isReference(to)) {
            // Ссылку можно хранить в object-параметре и передавать как object, но не печатать или складывать.
            // Ссылка без уточнения совместима с любой.
            if (isReference(from) && isReference(to)) {
                // Виджет автора — тоже виджет, но не наоборот: у надписи нет параметров и событий.
                if (WIDGET.equals(to)) return true;
                if (WIDGET.equals(from)) return to.startsWith(WIDGET + ":");
                return COMPONENT.equals(from) && to.startsWith(COMPONENT + ":")
                        || COMPONENT.equals(to) && from.startsWith(COMPONENT + ":");
            }
            return "object".equals(from) || "object".equals(to);
        }
        String collection = CollectionNodes.kindOf(from);
        if (!collection.isEmpty() || !CollectionNodes.kindOf(to).isEmpty()) {
            if (!collection.equals(CollectionNodes.kindOf(to))) {
                return "object".equals(from) || "object".equals(to);
            }
            return elementsFit(CollectionNodes.keyOf(from), CollectionNodes.keyOf(to))
                    && elementsFit(CollectionNodes.elementOf(from), CollectionNodes.elementOf(to));
        }
        if ("string".equals(to) || "object".equals(to) || "object".equals(from)) return true;
        return numeric(from) && numeric(to);
    }

    /**
     * Элементы коллекции сами не преобразуются, поэтому их типы должны совпасть.
     */
    private static boolean elementsFit(String given, String wanted) {
        return given.equals(wanted) || ANY.equals(given) || ANY.equals(wanted) || "object".equals(wanted)
                || isReference(given) && isReference(wanted) && compatible(given, wanted);
    }

    private static boolean isReference(String type) {
        return WidgetMembers.isReference(type);
    }

    private static boolean numeric(String type) {
        return type.equals("int") || type.equals("long") || type.equals("float") || type.equals("double");
    }

    /**
     * Множество с порядком объявления: редактор показывает поля ноды в нём, а у {@code Set.of} он случаен.
     */
    static Set<String> ordered(String... names) {
        return new LinkedHashSet<>(List.of(names));
    }

    /**
     * @param type тип входа
     * @return значение, которое поле ввода на ноде показывает без записанного атрибута; {@code null}, если поля нет
     */
    static String inlineDefault(String type) {
        return switch (type) {
            case "int", "long", "float", "double" -> "0";
            case "bool" -> "false";
            case "string" -> "";
            case "color" -> "#FFFFFFFF";
            default -> null;
        };
    }

    private void remember(GraphDefinition graph) {
        for (GraphDefinition.Node node : graph.nodes()) allNodes.put(node.id(), node);
        for (GraphDefinition.Wire wire : graph.wires()) incoming.put(wire.toNode() + "." + wire.toPort(), wire);
    }

    /**
     * Тип данных, который приходит на вход по проводу. Нужен нодам без своего типа: списку, циклу, точке изгиба.
     *
     * @return тип или {@code any}, если провода нет или его источник ещё не собран
     */
    private String wired(GraphDefinition.Node node, String pin) {
        GraphDefinition.Wire wire = incoming.get(node.id() + "." + pin);
        GraphDefinition.Node source = wire == null ? null : allNodes.get(wire.fromNode());
        if (source == null || !resolving.add(source.id())) return ANY;
        try {
            Spec spec = known.get(source.id());
            if (spec == null) {
                spec = specOf(source);
                known.put(source.id(), spec);
            }
            for (Port port : spec.ports()) {
                if (!port.input() && port.id().equals(wire.fromPort())) return port.type();
            }
            return ANY;
        } catch (XamlLoadException broken) {
            return ANY; // об ошибке источника сообщит он сам
        } finally {
            resolving.remove(source.id());
        }
    }

    private GraphProgram run(GraphDefinition graph, Map<String, GraphProgram> functions) {
        remember(graph);
        if (function != null) requireEntry(graph);
        collectCustomEvents(graph);
        Map<String, Spec> specs = new LinkedHashMap<>();
        Map<String, GraphProgram.BehaviorFactory> factories = new LinkedHashMap<>();
        List<GraphModel.Node> nodes = new ArrayList<>();
        List<GraphProgram.Entry> entries = new ArrayList<>();
        Map<String, GraphDefinition.Node> definitions = new LinkedHashMap<>();

        for (GraphDefinition.Node node : graph.nodes()) {
            Spec spec = specOf(node);
            specs.put(node.id(), spec);
            definitions.put(node.id(), node);
            // Поведение зависит от параметров ноды (Name, Target…), поэтому у каждой ноды своя запись в исполнителе.
            factories.put(behaviorKey(node), spec.factory());
            nodes.add(modelNode(node, spec));
            if (spec.entryEvent() != null) entries.add(new GraphProgram.Entry(node.id(), spec.entryEvent()));
        }

        // Аргументы события доступны не только пока выполняется нода-вход: после задержки цепочка продолжается с
        // середины, а данные должны остаться читаемыми. Поэтому каждый аргумент отдаёт скрытая чистая нода.
        Set<String> argumentPins = new LinkedHashSet<>();
        for (Map.Entry<String, Spec> entry : specs.entrySet()) {
            Spec spec = entry.getValue();
            String entryType = definitions.get(entry.getKey()).type();
            boolean entryNode = spec.entryEvent() != null || entryType.equals("Event.Custom")
                    || entryType.equals(FunctionDefinition.ENTRY);
            if (!entryNode) continue;
            for (Port port : spec.ports()) {
                if (port.input() || EXEC.equals(port.type())) continue;
                String hiddenId = entry.getKey() + "$" + port.id();
                String key = "Event.Argument#" + hiddenId;
                String name = port.id();
                factories.put(key, runtime -> NodeBehavior.pure(context -> context.output("value",
                        "sender".equals(name) ? runtime.sender() : runtime.eventArgs().get(name))));
                nodes.add(new GraphModel.Node(hiddenId, key, Map.of(),
                        List.of(new GraphModel.Port("value", NodeGraphPortKind.OUTPUT, port.type(), false, false))));
                argumentPins.add(entry.getKey() + "." + port.id());
            }
        }

        List<GraphModel.Wire> wires = new ArrayList<>();
        Set<String> wiredData = new LinkedHashSet<>();
        int index = 0;
        for (GraphDefinition.Wire wire : graph.wires()) {
            Spec from = specs.get(wire.fromNode());
            Spec to = specs.get(wire.toNode());
            if (from == null) throw fail(wire.location(), "Wire starts at unknown node '" + wire.fromNode() + "'.");
            if (to == null) throw fail(wire.location(), "Wire ends at unknown node '" + wire.toNode() + "'.");
            Port source = port(from, wire.fromNode(), wire.fromPort(), false, wire.location());
            Port target = port(to, wire.toNode(), wire.toPort(), true, wire.location());
            String problem = describeProblem(wire, definitions, source, target);
            if (problem != null) throw fail(wire.location(), problem);
            if (!EXEC.equals(target.type()) && !wiredData.add(wire.toNode() + "." + wire.toPort())) {
                throw fail(wire.location(), "Pin " + wire.toNode() + "." + wire.toPort()
                        + " already has a wire; a data input takes only one.");
            }
            boolean fromArgument = argumentPins.contains(wire.fromNode() + "." + wire.fromPort());
            wires.add(new GraphModel.Wire("w" + index++,
                    fromArgument ? wire.fromNode() + "$" + wire.fromPort() : wire.fromNode(),
                    fromArgument ? "value" : wire.fromPort(), wire.toNode(), wire.toPort()));
        }

        GraphModel model = GraphModel.of(nodes, wires);
        GraphExecutor probe = new GraphExecutor();
        factories.forEach((typeId, factory) -> probe.register(typeId, factory.create(null)));
        List<GraphIssue> warnings = new ArrayList<>();
        for (GraphIssue issue : probe.validate(model)) {
            boolean incomplete = !complete && issue.message().startsWith("Required input");
            if (issue.severity() == GraphIssue.Severity.ERROR && !incomplete) {
                GraphDefinition.Node node = definitions.get(issue.itemId());
                throw fail(node == null ? SourceLocation.UNKNOWN : node.location(),
                        "Node '" + issue.itemId() + "': " + issue.message());
            }
            warnings.add(issue);
        }
        return new GraphProgram(model, entries, factories, warnings, stamp(), customEvents, functions);
    }

    private String describeProblem(GraphDefinition.Wire wire, Map<String, GraphDefinition.Node> nodes,
                                   Port source, Port target) {
        boolean sourceExec = EXEC.equals(source.type());
        boolean targetExec = EXEC.equals(target.type());
        String label = wire.fromNode() + "." + wire.fromPort() + " -> " + wire.toNode() + "." + wire.toPort();
        if (sourceExec != targetExec) {
            return "Wire " + label + " joins an execution pin with a data pin.";
        }
        if (!sourceExec && !compatible(source.type(), target.type())) {
            return "Wire " + label + " joins " + source.type() + " to " + target.type() + ".";
        }
        return null;
    }

    private Port port(Spec spec, String node, String id, boolean input, SourceLocation at) {
        for (Port port : spec.ports()) {
            if (port.id().equals(id) && port.input() == input) return port;
        }
        List<String> available = new ArrayList<>();
        for (Port port : spec.ports()) if (port.input() == input) available.add(port.id());
        throw fail(at, "Node '" + node + "' has no " + (input ? "input" : "output") + " pin '" + id
                + "'. Available: " + (available.isEmpty() ? "none" : String.join(", ", available)) + ".");
    }

    private GraphModel.Node modelNode(GraphDefinition.Node node, Spec spec) {
        List<GraphModel.Port> ports = new ArrayList<>();
        for (Port port : spec.ports()) {
            ports.add(new GraphModel.Port(port.id(), port.input() ? NodeGraphPortKind.INPUT : NodeGraphPortKind.OUTPUT,
                    port.type(), EXEC.equals(port.type()), port.required()));
        }
        Map<String, Object> values = new LinkedHashMap<>(spec.constants());
        // Атрибуты, совпавшие с входными пинами, становятся значениями по умолчанию этих пинов.
        for (Map.Entry<String, String> attribute : node.attributes().entrySet()) {
            Port input = null;
            for (Port port : spec.ports()) if (port.input() && port.id().equals(attribute.getKey())) input = port;
            if (input != null) values.put(input.id(), parseValue(node, input.type(), attribute.getValue()));
        }
        // Обязательный вход с полем на ноде считается заданным: поле показывает значение, которое и будет взято,
        // даже если автор его не трогал. Без провода остаётся ошибкой только вход без поля (виджет, список, any).
        for (Port port : spec.ports()) {
            if (!port.input() || !port.required() || values.containsKey(port.id())) continue;
            String shown = inlineDefault(port.type());
            if (shown != null) values.put(port.id(), parseValue(node, port.type(), shown));
        }
        return new GraphModel.Node(node.id(), behaviorKey(node), values, ports);
    }

    private Object parseValue(GraphDefinition.Node node, String type, String text) {
        String collection = CollectionNodes.kindOf(type);
        if (!collection.isEmpty()) {
            throw fail(node.location(), "Node '" + node.id() + "': a " + collection + " cannot be written as text; use "
                    + Character.toUpperCase(collection.charAt(0)) + collection.substring(1) + ".Make.");
        }
        if (isReference(type)) {
            throw fail(node.location(), "Node '" + node.id() + "': a widget reference cannot be written as text.");
        }
        if (ANY.equals(type) || EXEC.equals(type)) return text;
        try {
            return ParamType.parse(type).parse(type.equals("string") ? text : text.trim(), LoadContext.DEFAULT);
        } catch (RuntimeException failure) {
            throw fail(node.location(), "Node '" + node.id() + "': '" + text + "' is not a valid " + type
                    + ": " + failure.getMessage());
        }
    }

    private Spec specOf(GraphDefinition.Node node) {
        String type = node.type();
        NodeType found = NodeRegistry.find(BlueprintNodes.class, type).orElse(null);
        if (found == null) throw fail(node.location(), "Unknown node type '" + type + "' on node '" + node.id() + "'.");
        if (function != null && found.eventGraphOnly()) {
            throw fail(node.location(), "Node '" + node.id() + "' (" + type + ") belongs to the event graph: a function "
                    + "runs at once and has no events or delays.");
        }
        NodeType.Resolved resolved;
        try {
            resolved = found.resolve(scope(node, found));
        } catch (NodeDescriptionException failure) {
            throw fail(node.location(), failure.getMessage());
        } catch (IllegalArgumentException failure) {
            throw fail(node.location(), "Node '" + node.id() + "': " + failure.getMessage());
        }
        List<Port> ports = new ArrayList<>();
        for (NodeType.Pin pin : resolved.pins()) ports.add(new Port(pin.id(), pin.input(), pin.type(), pin.required()));
        Spec spec = new Spec(ports, new LinkedHashSet<>(resolved.attributes()), resolved::behavior, Map.of(),
                resolved.entryEvent());
        for (String attribute : node.attributes().keySet()) {
            boolean pin = spec.ports().stream().anyMatch(port -> port.input() && port.id().equals(attribute));
            if (!pin && !spec.attributes().contains(attribute)) {
                throw fail(node.location(), "Unknown attribute '" + attribute + "' on node '" + node.id() + "' ("
                        + type + ").");
            }
        }
        return spec;
    }

    /**
     * Документ, который видит нода, пока описывает себя.
     */
    private NodeScope scope(GraphDefinition.Node node, NodeType type) {
        String suffix = type.family() ? node.type().substring(node.type().indexOf('.') + 1) : "";
        return new NodeScope() {
            @Override
            public String nodeId() {
                return node.id();
            }

            @Override
            public String type() {
                return node.type();
            }

            @Override
            public String suffix() {
                return suffix;
            }

            @Override
            public Map<String, String> attributes() {
                return node.attributes();
            }

            @Override
            public Contract contract() {
                return contract;
            }

            @Override
            public FunctionDefinition function() {
                return function;
            }

            @Override
            public boolean complete() {
                return complete;
            }

            @Override
            public String wired(String pin) {
                return GraphCompiler.this.wired(node, pin);
            }

            @Override
            public Map<String, GraphProgram.CustomEvent> customEvents() {
                return Collections.unmodifiableMap(customEvents);
            }

            @Override
            public Optional<GraphDefinition.Node> node(String id) {
                return Optional.ofNullable(allNodes.get(id));
            }
        };
    }

    private void collectCustomEvents(GraphDefinition graph) {
        for (GraphDefinition.Node node : graph.nodes()) {
            if (!node.type().equals("Event.Custom")) continue;
            String name = node.attributes().get("Name");
            if (name == null || name.isEmpty()) throw fail(node.location(), "Node '" + node.id() + "' requires Name.");
            if (contract.event(name).isPresent()) {
                throw fail(node.location(), "Custom event '" + name + "' clashes with an event of the contract.");
            }
            List<Contract.Arg> args;
            try {
                args = DocumentNodes.parseArgs(node.id(), node.attributes().get("Args"));
            } catch (NodeDescriptionException failure) {
                throw fail(node.location(), failure.getMessage());
            }
            GraphProgram.CustomEvent event = new GraphProgram.CustomEvent(node.id(), name, args);
            if (customEvents.putIfAbsent(name, event) != null) {
                throw fail(node.location(), "Custom event '" + name + "' is declared twice.");
            }
        }
    }

    private void requireEntry(GraphDefinition graph) {
        long entries = graph.nodes().stream().filter(node -> node.type().equals(FunctionDefinition.ENTRY)).count();
        if (entries != 1) {
            throw fail(function.location(), "Function '" + function.name() + "' must have exactly one "
                    + FunctionDefinition.ENTRY + " node, found " + entries + ".");
        }
    }

    private XamlLoadException fail(SourceLocation at, String message) {
        return new XamlLoadException("Component '" + component + "' " + (function == null ? "graph: "
                : "function '" + function.name() + "': ") + message, at, null);
    }

    record Port(String id, boolean input, String type, boolean required) {
    }

    record Spec(List<Port> ports, Set<String> attributes, GraphProgram.BehaviorFactory factory,
                Map<String, Object> constants, String entryEvent) {
    }

    /**
     * Пин ноды.
     *
     * @param id       имя пина
     * @param input    {@code true} для входа, {@code false} для выхода
     * @param type     тип данных ({@code string}, {@code int}…) или {@code exec} для пина потока
     * @param required {@code true}, если без значения или провода нода не запустится
     */
    public record Pin(String id, boolean input, String type, boolean required) {
        /**
         * @return {@code true} для пина потока выполнения
         */
        public boolean flow() {
            return EXEC.equals(type);
        }
    }

    /**
     * Форма ноды: какие у неё пины и какие атрибуты, кроме значений пинов, она принимает.
     *
     * @param pins       пины в порядке показа
     * @param attributes имена собственных атрибутов ({@code Name}, {@code Op}, {@code Count}…)
     */
    public record Shape(List<Pin> pins, Set<String> attributes) {
        public Shape {
            pins = List.copyOf(pins);
            attributes = Collections.unmodifiableSet(new LinkedHashSet<>(attributes)); // порядок полей ноды
        }
    }
}
