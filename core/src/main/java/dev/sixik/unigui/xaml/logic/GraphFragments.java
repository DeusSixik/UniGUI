package dev.sixik.unigui.xaml.logic;

import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.component.*;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.XamlLoadException;

import java.util.*;

/**
 * Операции над куском графа: копирование в текст, вставка в любой граф и сворачивание выделения в функцию.
 *
 * <p>Скопированный кусок — это обычная разметка {@code <Graph>}, поэтому он вставляется и в другой виджет, и в
 * текстовый редактор.</p>
 */
public final class GraphFragments {
    private static final String FRAGMENT = "Graph";
    /**
     * Ноды, которых в функции быть не может.
     */
    private static final Set<String> EVENT_GRAPH_ONLY = Set.of("Flow.Delay", "Flow.CancelDelay", "Dispatcher.Bind");

    private GraphFragments() {
    }

    /**
     * Записывает ноды, рамки и провода между ними текстом.
     *
     * @param root  корень документа
     * @param graph имя функции или {@link GraphSource#EVENTS}
     * @param ids   идентификаторы нод и рамок
     * @return текст; пустая строка, если копировать нечего
     */
    public static String copy(UiNode root, String graph, Collection<String> ids) {
        Set<String> chosen = new HashSet<>();
        UiNode fragment = UiNode.of(FRAGMENT);
        for (UiContent item : GraphSource.items(root, graph)) {
            if (!(item instanceof UiNode node) || isWire(node) || node.type().local().equals("Var")) continue;
            String id = node.attributeText("Id", "");
            // Начало функции одно, и копировать его некуда.
            if (!ids.contains(id) || node.attributeText("Type", "").equals(FunctionDefinition.ENTRY)) continue;
            chosen.add(id);
            fragment.add(node.copy());
        }
        for (UiContent item : GraphSource.items(root, graph)) {
            if (item instanceof UiNode node && isWire(node) && chosen.contains(nodeOf(node, "From"))
                    && chosen.contains(nodeOf(node, "To"))) fragment.add(node.copy());
        }
        return chosen.isEmpty() ? "" : XamlFormat.INSTANCE.write(UiDocument.of(fragment));
    }

    /**
     * Вставляет кусок графа. Идентификаторы меняются на свободные, имена пользовательских событий — тоже, если такие
     * уже есть.
     *
     * @param session сессия документа
     * @param graph   имя функции или {@link GraphSource#EVENTS}
     * @param text    текст из {@link #copy}
     * @param x       куда поставить левый верхний угол куска
     * @param y       куда поставить левый верхний угол куска
     * @return новые идентификаторы нод и рамок; пусто, если текст не граф или правка отклонена
     */
    public static List<String> paste(EditorSession session, String graph, String text, float x, float y) {
        UiNode fragment;
        GraphDefinition parsed;
        try {
            if (text == null || text.isBlank()) return List.of();
            fragment = XamlFormat.INSTANCE.read(text).root();
            if (!fragment.type().local().equals(FRAGMENT)) return List.of();
            parsed = GraphDefinition.read(fragment.content(), fragment.location(), "Clipboard", Set.of(),
                    (at, message) -> new XamlLoadException(message, at, null));
        } catch (RuntimeException notAGraph) {
            return List.of();
        }
        if (parsed.nodes().isEmpty() && parsed.comments().isEmpty()) return List.of();
        float left = Float.MAX_VALUE;
        float top = Float.MAX_VALUE;
        for (GraphDefinition.Node node : parsed.nodes()) {
            left = Math.min(left, node.x());
            top = Math.min(top, node.y());
        }
        for (GraphDefinition.Comment comment : parsed.comments()) {
            left = Math.min(left, comment.x());
            top = Math.min(top, comment.y());
        }
        float dx = x - left;
        float dy = y - top;
        UiNode root = session.document().root();
        Map<String, String> ids = freshIds(root, graph, fragment);
        Map<String, String> events = freshEvents(root, fragment);
        boolean done = session.apply(GraphSource.edit(root, graph, "Paste", items -> {
            for (UiNode source : fragment.children()) {
                UiNode node = source.copy();
                if (isWire(node)) {
                    node.set("From", moved(node.attributeText("From", ""), ids));
                    node.set("To", moved(node.attributeText("To", ""), ids));
                } else {
                    String type = node.attributeText("Type", "");
                    node.set("Id", ids.get(node.attributeText("Id", "")));
                    node.set("X", GraphEdits.number(Math.round(coordinate(node, "X") + dx)));
                    node.set("Y", GraphEdits.number(Math.round(coordinate(node, "Y") + dy)));
                    // Отмена задержки указывает на ноду того же куска, если скопировали обе.
                    String target = ids.get(node.attributeText("Target", ""));
                    if (target != null && type.startsWith("Flow.")) node.set("Target", target);
                    String event = events.get(node.attributeText("Name", ""));
                    if (event != null && (type.equals("Event.Custom") || type.equals("Event.Call")))
                        node.set("Name", event);
                    String handler = events.get(node.attributeText("Handler", ""));
                    if (handler != null) node.set("Handler", handler);
                }
                items.add(node);
            }
        }, GraphEdits::verify, null));
        return done ? List.copyOf(ids.values()) : List.of();
    }

    private static Map<String, String> freshIds(UiNode root, String graph, UiNode fragment) {
        Set<String> used = new HashSet<>();
        for (UiContent item : GraphSource.items(root, graph)) {
            if (item instanceof UiNode node) used.add(node.attributeText("Id", ""));
        }
        Map<String, String> ids = new LinkedHashMap<>();
        for (UiNode node : fragment.children()) {
            if (!isWire(node)) ids.put(node.attributeText("Id", ""), free(used, node.attributeText("Id", "")));
        }
        return ids;
    }

    private static Map<String, String> freshEvents(UiNode root, UiNode fragment) {
        Set<String> used = new HashSet<>();
        for (GraphDefinition.Node node : GraphEdits.read(root).nodes()) {
            if (node.type().equals("Event.Custom")) used.add(node.attributes().getOrDefault("Name", ""));
        }
        Map<String, String> events = new LinkedHashMap<>();
        for (UiNode node : fragment.children()) {
            if (!node.attributeText("Type", "").equals("Event.Custom")) continue;
            events.put(node.attributeText("Name", ""), free(used, node.attributeText("Name", "")));
        }
        return events;
    }

    private static String free(Set<String> used, String name) {
        String candidate = name;
        String base = name.replaceAll("_?[0-9]+$", "");
        for (int i = 1; !used.add(candidate); i++) candidate = base + "_" + i;
        return candidate;
    }

    /**
     * Переносит выбранные ноды в новую функцию и ставит на их место вызов. Провода, которые пересекали границу
     * выделения, становятся входами и выходами функции.
     *
     * @param session сессия документа
     * @param graph   граф, в котором сделано выделение
     * @param ids     выбранные ноды
     * @param name    имя функции
     * @return пустая строка, если получилось, иначе причина отказа
     */
    public static String collapse(EditorSession session, String graph, Collection<String> ids, String name) {
        try {
            return new Collapse(session.document().root(), graph, ids, name).apply(session);
        } catch (IllegalArgumentException | XamlLoadException refused) {
            return refused.getMessage();
        }
    }

    private static UiNode place(UiNode node, float x, float y) {
        return node.set("X", GraphEdits.number(Math.round(x))).set("Y", GraphEdits.number(Math.round(y)));
    }

    private static String from(GraphDefinition.Wire wire) {
        return wire.fromNode() + "." + wire.fromPort();
    }

    private static String to(GraphDefinition.Wire wire) {
        return wire.toNode() + "." + wire.toPort();
    }

    private static boolean isWire(UiNode node) {
        return node.type().local().equals("Wire");
    }

    private static UiNode wire(String from, String to) {
        return UiNode.of("Wire").set("From", from).set("To", to);
    }

    private static String nodeOf(UiNode wire, String end) {
        String value = wire.attributeText(end, "");
        int dot = value.indexOf('.');
        return dot < 0 ? "" : value.substring(0, dot);
    }

    private static String moved(String end, Map<String, String> ids) {
        int dot = end.indexOf('.');
        return dot < 0 ? end : ids.getOrDefault(end.substring(0, dot), end.substring(0, dot)) + end.substring(dot);
    }

    private static float coordinate(UiNode node, String name) {
        try {
            return Float.parseFloat(node.attributeText(name, "0"));
        } catch (NumberFormatException none) {
            return 0.0f;
        }
    }

    private static final class Collapse {
        private final UiNode root;
        private final String graph;
        private final String name;
        private final GraphDefinition definition;
        private final Contract contract;
        private final Set<String> inside = new HashSet<>();
        private final Map<String, GraphDefinition.Node> nodes = new LinkedHashMap<>();
        /**
         * Входы и выходы: источник провода в виде {@code нода.пин} → пин функции.
         */
        private final Map<String, Contract.Arg> inputs = new LinkedHashMap<>();
        private final Map<String, Contract.Arg> outputs = new LinkedHashMap<>();
        private String enter;
        private String leave;

        private Collapse(UiNode root, String graph, Collection<String> ids, String name) {
            this.root = root;
            this.graph = graph;
            this.name = name;
            this.contract = ComponentDefinition.parse("edit", UiDocument.of(root)).contract();
            this.definition = GraphEdits.read(root, graph);
            for (GraphDefinition.Node node : definition.nodes()) nodes.put(node.id(), node);
            for (String id : ids) if (nodes.containsKey(id)) inside.add(id);
        }

        private String apply(EditorSession session) {
            if (inside.isEmpty()) return "Select the nodes to move into a function.";
            for (String id : inside) {
                String type = nodes.get(id).type();
                boolean stays = type.startsWith("Event.") && !type.equals("Event.Call")
                        || type.equals(FunctionDefinition.ENTRY) || type.equals(FunctionDefinition.RETURN)
                        || EVENT_GRAPH_ONLY.contains(type);
                if (stays)
                    return "Node '" + id + "' (" + type + ") must stay in its graph; leave it out of the selection.";
            }
            for (GraphDefinition.Wire wire : definition.wires()) {
                if (!crosses(wire)) continue;
                boolean out = inside.contains(wire.fromNode());
                GraphCompiler.Pin pin = pin(wire.fromNode(), wire.fromPort());
                if (!pin.flow()) {
                    Map<String, Contract.Arg> side = out ? outputs : inputs;
                    if (!side.containsKey(from(wire)))
                        side.put(from(wire), argument(wire.fromPort(), pin.type(), side));
                } else if (out) {
                    if (leave != null && !leave.equals(from(wire))) {
                        return "The selection is left in two places: " + leave + " and " + from(wire) + ".";
                    }
                    leave = from(wire);
                } else {
                    if (enter != null && !enter.equals(to(wire))) {
                        return "The selection is entered in two places: " + enter + " and " + to(wire) + ".";
                    }
                    enter = to(wire);
                }
            }
            boolean pure = inside.stream().allMatch(id -> shape(id).pins().stream().noneMatch(GraphCompiler.Pin::flow));
            if (!pure && enter == null)
                return "Nothing starts the selected nodes; select the chain from its first node.";
            if (!outputs.isEmpty() && !pure && leave == null) {
                return "Nodes outside read '" + outputs.keySet().iterator().next()
                        + "'; select them too or continue the chain after the selection.";
            }
            UiNode function = function(pure);
            boolean done = session.transaction("Collapse to " + name, () ->
                    session.apply(FunctionEdits.add(root, function)) && session.apply(call()));
            if (done) return "";
            var problems = session.diagnostics(EditorSession.Channel.EDIT);
            return problems.isEmpty() ? "The selection cannot become the function '" + name + "'."
                    : problems.get(0).message();
        }

        /**
         * Вместо выбранных нод встаёт вызов, к нему переходят провода, пересекавшие границу.
         */
        private dev.sixik.unigui.xaml.edit.Edit call() {
            String call = GraphEdits.freshId(root, graph, "Function.Call");
            return GraphSource.edit(root, graph, "Replace with a call", items -> {
                items.removeIf(item -> item instanceof UiNode node && (isWire(node)
                        ? inside.contains(nodeOf(node, "From")) || inside.contains(nodeOf(node, "To"))
                        : node.type().local().equals("Node") && inside.contains(node.attributeText("Id", ""))));
                items.add(place(UiNode.of("Node").set("Id", call).set("Type", "Function.Call").set("Name", name),
                        centerX(), centerY()));
                inputs.forEach((source, input) -> items.add(wire(source, call + "." + input.name())));
                for (GraphDefinition.Wire wire : definition.wires()) {
                    if (!crosses(wire)) continue;
                    if (outputs.containsKey(from(wire))) {
                        items.add(wire(call + "." + outputs.get(from(wire)).name(), to(wire)));
                    } else if (from(wire).equals(leave)) {
                        items.add(wire(call + ".then", to(wire)));
                    } else if (to(wire).equals(enter)) {
                        items.add(wire(from(wire), call + ".exec"));
                    }
                }
            }, GraphEdits::verify, null);
        }

        private UiNode function(boolean pure) {
            UiNode function = UiNode.of("Function").set("Name", name);
            if (!inputs.isEmpty()) function.set("Inputs", FunctionEdits.write(List.copyOf(inputs.values())));
            if (!outputs.isEmpty()) function.set("Outputs", FunctionEdits.write(List.copyOf(outputs.values())));
            if (pure) function.set("Pure", "true");
            float left = Float.MAX_VALUE;
            float right = -Float.MAX_VALUE;
            for (String id : inside) {
                left = Math.min(left, nodes.get(id).x());
                right = Math.max(right, nodes.get(id).x());
            }
            Set<String> used = new HashSet<>(inside);
            String entry = free(used, "entry");
            String result = free(used, "result");
            function.add(place(UiNode.of("Node").set("Id", entry).set("Type", FunctionDefinition.ENTRY),
                    left - 220.0f, centerY()));
            if (pure || leave != null) {
                function.add(place(UiNode.of("Node").set("Id", result).set("Type", FunctionDefinition.RETURN),
                        right + 240.0f, centerY()));
            }
            for (UiContent item : GraphSource.items(root, graph)) {
                if (!(item instanceof UiNode node)) continue;
                boolean moves = isWire(node) ? inside.contains(nodeOf(node, "From")) && inside.contains(nodeOf(node, "To"))
                        : node.type().local().equals("Node") && inside.contains(node.attributeText("Id", ""));
                if (moves) function.add(node.copy());
            }
            if (pure) function.add(wire(entry + ".then", result + ".exec"));
            if (enter != null) function.add(wire(entry + ".then", enter));
            if (leave != null) function.add(wire(leave, result + ".exec"));
            for (GraphDefinition.Wire wire : definition.wires()) {
                Contract.Arg input = inputs.get(from(wire));
                if (input != null && inside.contains(wire.toNode())) {
                    function.add(wire(entry + "." + input.name(), to(wire)));
                }
            }
            outputs.forEach((source, output) -> function.add(wire(source, result + "." + output.name())));
            return function;
        }

        private boolean crosses(GraphDefinition.Wire wire) {
            return inside.contains(wire.fromNode()) != inside.contains(wire.toNode());
        }

        private float centerX() {
            return (float) inside.stream().mapToDouble(id -> nodes.get(id).x()).average().orElse(0.0);
        }

        private float centerY() {
            return (float) inside.stream().mapToDouble(id -> nodes.get(id).y()).average().orElse(0.0);
        }

        private Contract.Arg argument(String port, String type, Map<String, Contract.Arg> existing) {
            // Имена атрибутов ноды заняты: значение такого пина негде было бы записать.
            Set<String> used = new HashSet<>(Set.of("exec", "then", "Name", "Type", "Id", "X", "Y", "Comment"));
            for (Contract.Arg arg : existing.values()) used.add(arg.name());
            String known = CollectionNodes.declared(type);
            return new Contract.Arg(free(used, port), Library.in(contract.library(), () -> ParamType.parse(known)));
        }

        private GraphCompiler.Shape shape(String id) {
            return GraphCompiler.shape(contract, graph, definition, nodes.get(id));
        }

        private GraphCompiler.Pin pin(String node, String port) {
            return shape(node).pins().stream().filter(pin -> !pin.input() && pin.id().equals(port)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Node '" + node + "' has no pin '" + port + "'."));
        }
    }
}
