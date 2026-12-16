package dev.sixik.unigui.xaml.shader;

import dev.sixik.unigui.xaml.SourceLocation;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.node.NodeDescriptionException;
import dev.sixik.unigui.xaml.logic.node.NodeRegistry;
import dev.sixik.unigui.xaml.logic.node.NodeType;
import dev.sixik.unigui.xaml.logic.node.PinTypes;

import java.util.*;

/**
 * Превращает {@link ShaderGraphDocument} в GLSL.
 *
 * <ol>
 *   <li>Находит цель и проверяет версию и параметры.</li>
 *   <li>Описывает каждую ноду: пины зависят от цели, параметров и типов подключённых проводов.</li>
 *   <li>Проверяет провода: пины есть, на входе не больше одного провода, типы совместимы, циклов нет.</li>
 *   <li>Идёт от ноды {@code Output} назад по проводам: каждая нода пишет код один раз, даже если её выход нужен
 *       нескольким; ноды, от которых ничего не зависит, в шейдер не попадают.</li>
 *   <li>Отдаёт тело цели, она собирает готовый шейдер.</li>
 * </ol>
 *
 * <p>Каждая ошибка указывает ноду или провод и место в документе.</p>
 */
public final class ShaderGraphCompiler {
    /**
     * Тип ноды выхода.
     */
    public static final String OUTPUT = "Output";

    private final ShaderGraphDocument document;
    private final ShaderTarget target;
    private final Map<String, GraphDefinition.Node> nodes = new LinkedHashMap<>();
    private final Map<String, GraphDefinition.Wire> incoming = new HashMap<>();
    private final Map<String, NodeType.Resolved> resolved = new HashMap<>();
    private final Set<String> resolving = new HashSet<>();
    private final Map<String, Map<String, ShaderValue>> emitted = new HashMap<>();
    private ShaderCode code;
    /**
     * Нода последней ошибки: редактор показывает ошибку на ней.
     */
    private String failedNode;
    private SourceLocation failedAt;
    /**
     * Нода, которую компилятор сейчас описывает или переводит в код.
     */
    private String context;

    private ShaderGraphCompiler(ShaderGraphDocument document) {
        this.document = document;
        this.target = ShaderTargets.find(document.target()).orElseThrow(() -> fail(document.location(),
                "Unknown shader target '" + document.target() + "'. Targets: "
                        + ShaderTargets.all().stream().map(ShaderTarget::id).toList() + "."));
    }

    /**
     * @param document граф шейдера
     * @return шейдер
     * @throws XamlLoadException если граф нельзя превратить в шейдер
     */
    public static GeneratedShader compile(ShaderGraphDocument document) {
        return new ShaderGraphCompiler(document).compile();
    }

    /**
     * Описывает ноды графа без генерации кода: что видит редактор.
     *
     * @param document граф шейдера
     * @return пины каждой ноды по её идентификатору
     * @throws XamlLoadException если граф описан неверно
     */
    public static Map<String, List<NodeType.Pin>> pins(ShaderGraphDocument document) {
        ShaderGraphCompiler compiler = new ShaderGraphCompiler(document);
        compiler.check();
        Map<String, List<NodeType.Pin>> pins = new LinkedHashMap<>();
        for (String id : compiler.nodes.keySet()) pins.put(id, compiler.resolved.get(id).pins());
        return pins;
    }

    /**
     * Разбирает граф для редактора: ошибка одной ноды не мешает описать остальные.
     *
     * @param document граф шейдера
     * @return пины, ошибки по нодам и готовый шейдер, если граф собрался
     */
    public static Report analyze(ShaderGraphDocument document) {
        ShaderGraphCompiler compiler;
        try {
            compiler = new ShaderGraphCompiler(document);
        } catch (XamlLoadException failure) {
            return new Report(Map.of(), List.of(new Problem(null, text(failure), document.location())), null, null);
        }
        List<Problem> problems = new ArrayList<>();
        compiler.lenient(problems);
        Map<String, List<NodeType.Pin>> pins = new LinkedHashMap<>();
        for (String id : compiler.nodes.keySet()) {
            NodeType.Resolved node = compiler.resolved.get(id);
            if (node != null) pins.put(id, node.pins());
        }
        GeneratedShader shader = null;
        Problem failed = null;
        if (problems.isEmpty()) {
            ShaderGraphCompiler full = new ShaderGraphCompiler(document);
            try {
                shader = full.compile();
            } catch (XamlLoadException failure) {
                failed = new Problem(full.failedNode, text(failure), full.failedAt);
            }
        }
        return new Report(pins, problems, failed, shader);
    }

    /**
     * Сообщение без позиции: она хранится отдельно.
     */
    static String text(XamlLoadException failure) {
        return failure.diagnostics().get(0).message();
    }

    private static java.util.Optional<NodeType.Pin> pin(NodeType.Resolved node, String id, boolean input) {
        return node.pins().stream().filter(pin -> pin.input() == input && pin.id().equals(id)).findFirst();
    }

    private static List<String> names(NodeType.Resolved node, boolean input) {
        return node.pins().stream().filter(pin -> pin.input() == input).map(NodeType.Pin::id).toList();
    }

    /**
     * Та же проверка, что {@link #check()}, но ошибки собираются, а не обрывают разбор.
     */
    private void lenient(List<Problem> problems) {
        if (document.version() < target.minVersion()) {
            problems.add(problem(fail(document.location(), "Target " + target.id() + " needs GLSL "
                    + target.minVersion() + " or newer; Version is " + document.version() + ".")));
        }
        String parameters = target.checkParameters(document.parameters());
        if (!parameters.isEmpty()) problems.add(problem(fail(document.location(), parameters)));
        for (GraphDefinition.Node node : document.graph().nodes()) nodes.put(node.id(), node);
        for (GraphDefinition.Wire wire : document.graph().wires()) {
            if (!nodes.containsKey(wire.fromNode()) || !nodes.containsKey(wire.toNode())) {
                String end = nodes.containsKey(wire.fromNode()) ? wire.toNode() : wire.fromNode();
                problems.add(problem(fail(wire.location(), "Wire refers to unknown node '" + end + "'.")));
                continue;
            }
            if (incoming.putIfAbsent(wire.toNode() + "." + wire.toPort(), wire) != null) {
                problems.add(problem(fail(wire.location(), "Input '" + wire.toNode() + "." + wire.toPort()
                        + "' has more than one wire.")));
            }
        }
        try {
            findLoops();
        } catch (XamlLoadException failure) {
            problems.add(problem(failure));
        }
        for (GraphDefinition.Node node : nodes.values()) {
            try {
                resolve(node);
            } catch (XamlLoadException failure) {
                problems.add(problem(failure));
            }
        }
        for (GraphDefinition.Wire wire : incoming.values()) {
            if (!resolved.containsKey(wire.fromNode()) || !resolved.containsKey(wire.toNode())) continue;
            try {
                checkWire(wire);
            } catch (XamlLoadException failure) {
                problems.add(problem(failure));
            }
        }
        for (GraphDefinition.Node node : nodes.values()) {
            if (!resolved.containsKey(node.id())) continue;
            try {
                checkAttributes(node);
            } catch (XamlLoadException failure) {
                problems.add(problem(failure));
            }
        }
    }

    private Problem problem(XamlLoadException failure) {
        return new Problem(failedNode, text(failure), failedAt);
    }

    private GeneratedShader compile() {
        check();
        List<GraphDefinition.Node> outputs = nodes.values().stream().filter(node -> node.type().equals(OUTPUT)).toList();
        if (outputs.size() != 1) {
            throw fail(outputs.size() > 1 ? outputs.get(1).location() : document.location(),
                    "A shader graph needs exactly one " + OUTPUT + " node, found " + outputs.size() + ".");
        }
        code = new ShaderCode(target, document.version());
        emit(outputs.get(0));
        for (ShaderTarget.Output output : target.outputs()) {
            if (!code.results().containsKey(output.id())) {
                throw fail(outputs.get(0).location(), "The " + OUTPUT + " node gave no value for '" + output.id() + "'.");
            }
        }
        return target.assemble(code, document.parameters(), document.fallback());
    }

    private void check() {
        if (document.version() < target.minVersion()) {
            throw fail(document.location(), "Target " + target.id() + " needs GLSL " + target.minVersion()
                    + " or newer; Version is " + document.version() + ".");
        }
        String parameters = target.checkParameters(document.parameters());
        if (!parameters.isEmpty()) throw fail(document.location(), parameters);
        for (GraphDefinition.Node node : document.graph().nodes()) nodes.put(node.id(), node);
        for (GraphDefinition.Wire wire : document.graph().wires()) {
            for (String end : List.of(wire.fromNode(), wire.toNode())) {
                if (!nodes.containsKey(end)) throw fail(wire.location(), "Wire refers to unknown node '" + end + "'.");
            }
            if (incoming.putIfAbsent(wire.toNode() + "." + wire.toPort(), wire) != null) {
                throw fail(wire.location(), "Input '" + wire.toNode() + "." + wire.toPort() + "' has more than one wire.");
            }
        }
        findLoops();
        for (GraphDefinition.Node node : nodes.values()) resolve(node);
        for (GraphDefinition.Wire wire : document.graph().wires()) checkWire(wire);
        for (GraphDefinition.Node node : nodes.values()) checkAttributes(node);
    }

    // ------------------------------------------------------------------ описание нод

    private NodeType.Resolved resolve(GraphDefinition.Node node) {
        String outer = context;
        context = node.id();
        try {
            return describe(node);
        } finally {
            context = outer;
        }
    }

    private NodeType.Resolved describe(GraphDefinition.Node node) {
        NodeType.Resolved done = resolved.get(node.id());
        if (done != null) return done;
        if (resolving.contains(node.id()))
            throw fail(node.location(), "Wires make a loop through node '" + node.id() + "'.");
        NodeType type = NodeRegistry.find(ShaderGraphNodes.class, node.type()).orElseThrow(() -> fail(node.location(),
                "Unknown node type '" + node.type() + "' on node '" + node.id() + "'."));
        ShaderNodeInfo info = type.nodeClass().getAnnotation(ShaderNodeInfo.class);
        if (info != null && info.version() > document.version()) {
            throw fail(node.location(), "Node '" + node.id() + "' (" + node.type() + ") needs GLSL " + info.version()
                    + "; this shader is " + document.version() + ". Raise Version or use another node.");
        }
        if (info != null && info.targets().length > 0 && !List.of(info.targets()).contains(target.id())) {
            throw fail(node.location(), "Node '" + node.id() + "' (" + node.type() + ") does not work in target "
                    + target.id() + ". It works in " + List.of(info.targets()) + ".");
        }
        resolving.add(node.id());
        NodeType.Resolved result;
        try {
            result = type.resolve(new Scope(node, type));
        } catch (NodeDescriptionException failure) {
            throw fail(node.location(), failure.getMessage());
        } catch (IllegalArgumentException failure) {
            throw fail(node.location(), "Node '" + node.id() + "' (" + node.type() + "): " + failure.getMessage());
        } finally {
            resolving.remove(node.id());
        }
        resolved.put(node.id(), result);
        return result;
    }

    private String wired(GraphDefinition.Node node, String pin) {
        GraphDefinition.Wire wire = incoming.get(node.id() + "." + pin);
        if (wire == null) return PinTypes.ANY;
        NodeType.Resolved source;
        try {
            source = resolve(nodes.get(wire.fromNode()));
        } catch (XamlLoadException upstream) {
            return PinTypes.ANY; // ошибка той ноды показывается на ней самой
        }
        return pin(source, wire.fromPort(), false).map(NodeType.Pin::type).orElse(PinTypes.ANY);
    }

    private void findLoops() {
        Map<String, List<String>> next = new HashMap<>();
        for (GraphDefinition.Wire wire : document.graph().wires()) {
            next.computeIfAbsent(wire.fromNode(), ignored -> new ArrayList<>()).add(wire.toNode());
        }
        Map<String, Integer> state = new HashMap<>();
        for (String start : nodes.keySet()) visit(start, next, state);
    }

    private void visit(String id, Map<String, List<String>> next, Map<String, Integer> state) {
        Integer seen = state.get(id);
        if (seen != null) {
            if (seen == 1) throw fail(nodes.get(id).location(), "Wires make a loop through node '" + id + "'.");
            return;
        }
        state.put(id, 1);
        for (String to : next.getOrDefault(id, List.of())) visit(to, next, state);
        state.put(id, 2);
    }

    private void checkWire(GraphDefinition.Wire wire) {
        context = wire.toNode();
        try {
            checkPins(wire);
        } finally {
            context = null;
        }
    }

    private void checkPins(GraphDefinition.Wire wire) {
        NodeType.Resolved from = resolved.get(wire.fromNode());
        NodeType.Resolved to = resolved.get(wire.toNode());
        NodeType.Pin out = pin(from, wire.fromPort(), false).orElseThrow(() -> fail(wire.location(), "Node '"
                + wire.fromNode() + "' has no output '" + wire.fromPort() + "'. Outputs: " + names(from, false) + "."));
        NodeType.Pin in = pin(to, wire.toPort(), true).orElseThrow(() -> fail(wire.location(), "Node '"
                + wire.toNode() + "' has no input '" + wire.toPort() + "'. Inputs: " + names(to, true) + "."));
        if (!ShaderTypes.assignable(out.type(), in.type())) {
            throw fail(wire.location(), "Wire " + wire.fromNode() + "." + wire.fromPort() + " -> " + wire.toNode() + "."
                    + wire.toPort() + ": " + out.type() + " cannot go into " + in.type()
                    + (ShaderTypes.size(out.type()) > 0 && ShaderTypes.size(in.type()) > 0
                    ? " (a shorter vector does not grow by itself: use Combine)." : "."));
        }
    }

    private void checkAttributes(GraphDefinition.Node node) {
        context = node.id();
        try {
            checkValues(node);
        } finally {
            context = null;
        }
    }

    private void checkValues(GraphDefinition.Node node) {
        NodeType.Resolved type = resolved.get(node.id());
        for (Map.Entry<String, String> attribute : node.attributes().entrySet()) {
            String key = attribute.getKey();
            NodeType.Pin input = pin(type, key, true).orElse(null);
            if (input == null) {
                if (type.attributes().contains(key)) continue;
                throw fail(node.location(), "Unknown attribute '" + key + "' on node '" + node.id() + "' ("
                        + node.type() + ").");
            }
            if (incoming.containsKey(node.id() + "." + key)) continue;
            try {
                ShaderTypes.literal(input.type(), attribute.getValue());
            } catch (IllegalArgumentException failure) {
                throw fail(node.location(), "Node '" + node.id() + "', input '" + key + "': " + failure.getMessage());
            }
        }
    }

    private Map<String, ShaderValue> emit(GraphDefinition.Node node) {
        String outer = context;
        context = node.id();
        try {
            return generate(node);
        } finally {
            context = outer;
        }
    }

    private Map<String, ShaderValue> generate(GraphDefinition.Node node) {
        Map<String, ShaderValue> done = emitted.get(node.id());
        if (done != null) return done;
        NodeType.Resolved description = resolved.get(node.id());
        Map<String, String> types = new HashMap<>();
        for (NodeType.Pin pin : description.pins()) types.putIfAbsent(pin.id(), pin.type());
        ShaderNode instance = (ShaderNode) description.instance();
        Map<String, ShaderValue> inputs = new LinkedHashMap<>();
        for (NodeType.Pin pin : description.pins()) {
            if (pin.input()) inputs.put(pin.id(), input(node, description, instance, pin));
        }
        description.inject(instance, inputs);
        instance.bind(inputs, types);
        code.at(node.id());
        try {
            instance.emit(code);
        } catch (IllegalArgumentException failure) {
            throw fail(node.location(), "Node '" + node.id() + "' (" + node.type() + "): " + failure.getMessage());
        }
        Map<String, ShaderValue> outputs = new HashMap<>();
        Map<String, Object> written = new HashMap<>(description.outputs(instance));
        written.putAll(instance.written());
        for (NodeType.Pin pin : description.pins()) {
            if (pin.input() || !(written.get(pin.id()) instanceof ShaderValue matchedShaderValue1)) continue;
            if (!ShaderTypes.assignable(matchedShaderValue1.type(), pin.type())) {
                throw new IllegalStateException("Node " + node.type() + " wrote " + matchedShaderValue1.type() + " into "
                        + pin.type() + " output '" + pin.id() + "'");
            }
            outputs.put(pin.id(), new ShaderValue(ShaderTypes.convert(matchedShaderValue1.code(), matchedShaderValue1.type(), pin.type()), pin.type()));
        }
        emitted.put(node.id(), outputs);
        return outputs;
    }

    // ------------------------------------------------------------------ код

    private ShaderValue input(GraphDefinition.Node node, NodeType.Resolved description, ShaderNode instance,
                              NodeType.Pin pin) {
        GraphDefinition.Wire wire = incoming.get(node.id() + "." + pin.id());
        if (wire != null) {
            ShaderValue value = emit(nodes.get(wire.fromNode())).get(wire.fromPort());
            if (value == null) {
                throw fail(wire.location(), "Node '" + wire.fromNode() + "' gives no value for '" + wire.fromPort() + "'.");
            }
            return new ShaderValue(ShaderTypes.convert(value.code(), value.type(), pin.type()), pin.type());
        }
        String text = node.attributes().get(pin.id());
        String builtin = instance.fromInput(pin.id());
        if (text == null && builtin != null && target.input(builtin).isPresent()) {
            return code.convert(code.builtin(builtin), pin.type());
        }
        if (text == null) text = instance.initial(pin.id());
        if (text == null) text = description.type().initialInputs().get(pin.id());
        if (text == null || text.isBlank()) {
            if (pin.required() || pin.type().equals(ShaderTypes.TEXTURE)) {
                throw fail(node.location(), "Node '" + node.id() + "' (" + node.type() + ") needs a wire into '"
                        + pin.id() + "'.");
            }
            return new ShaderValue(ShaderTypes.zero(pin.type()), pin.type());
        }
        try {
            return new ShaderValue(ShaderTypes.literal(pin.type(), text), pin.type());
        } catch (IllegalArgumentException failure) {
            throw fail(node.location(), "Node '" + node.id() + "', input '" + pin.id() + "': " + failure.getMessage());
        }
    }

    private XamlLoadException fail(SourceLocation at, String message) {
        failedAt = at;
        failedNode = context != null ? context : nodeAt(at);
        return new XamlLoadException("Shader graph '" + document.id() + "': " + message, at, null);
    }

    /**
     * Нода, которой принадлежит место в документе; у провода — нода, в которую он входит.
     */
    private String nodeAt(SourceLocation at) {
        if (at == null || at.equals(SourceLocation.UNKNOWN) || at.equals(document.location())) return null;
        for (GraphDefinition.Node node : document.graph().nodes()) if (at.equals(node.location())) return node.id();
        for (GraphDefinition.Wire wire : document.graph().wires()) if (at.equals(wire.location())) return wire.toNode();
        return null;
    }

    /**
     * Ошибка графа.
     *
     * @param nodeId  нода, к которой она относится, или {@code null} для всего графа
     * @param message сообщение
     * @param at      место в документе
     */
    public record Problem(String nodeId, String message, SourceLocation at) {
    }

    /**
     * Что редактор знает о графе.
     *
     * @param pins     пины каждой описанной ноды
     * @param problems ошибки описания: неизвестные ноды, провода не тех типов, неверные значения
     * @param failed   ошибка сборки шейдера (нет выхода, не подключён обязательный вход) или {@code null}
     * @param shader   шейдер или {@code null}, если граф не собрался
     */
    public record Report(Map<String, List<NodeType.Pin>> pins, List<Problem> problems, Problem failed,
                         GeneratedShader shader) {
        /**
         * @return все ошибки: описания и сборки
         */
        public List<Problem> all() {
            List<Problem> all = new ArrayList<>(problems);
            if (failed != null) all.add(failed);
            return all;
        }

        /**
         * @param nodeId нода
         * @return первая ошибка этой ноды
         */
        public java.util.Optional<Problem> problem(String nodeId) {
            return all().stream().filter(problem -> nodeId.equals(problem.nodeId())).findFirst();
        }
    }

    /**
     * Документ, который видит нода, пока описывает себя.
     */
    private final class Scope implements ShaderScope {
        private final GraphDefinition.Node node;
        private final String suffix;

        Scope(GraphDefinition.Node node, NodeType type) {
            this.node = node;
            this.suffix = type.family() ? node.type().substring(node.type().indexOf('.') + 1) : "";
        }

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
        public boolean complete() {
            return true;
        }

        @Override
        public String wired(String pin) {
            return ShaderGraphCompiler.this.wired(node, pin);
        }

        @Override
        public ShaderTarget target() {
            return target;
        }

        @Override
        public int version() {
            return document.version();
        }

        @Override
        public List<ShaderParameter> parameters() {
            return document.parameters();
        }
    }
}
