package dev.sixik.unigui.widgets.graph.runtime;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiExample;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;
import dev.sixik.unigui.widgets.graph.node.RerouteModule;

import java.util.*;

/**
 * Исполнитель графа: ходит по exec-проводам и вычисляет data-входы по требованию.
 *
 * <p>Запуск начинается с ноды-события: {@link #fire(GraphModel, String)}. Каждая достигнутая нода
 * выполняется своим {@link NodeBehavior}; поведение читает входы, публикует выходы и выбирает продолжение.
 * Входы с проводом берутся у ноды-источника: чистая нода вычисляется на месте, исполняемая отдаёт выход,
 * опубликованный на предыдущих шагах. Чистые ноды перевычисляются для каждого исполняемого шага, поэтому
 * значения внутри цикла всегда свежие.</p>
 */
@AiDoc(
        summary = "Runs a GraphModel: follows exec wires from an event node and pulls data inputs on demand from pure nodes.",
        purpose = "Turns a node graph into a program for Blueprint-style scripting and data-flow evaluation.",
        useWhen = {
                "Register a NodeBehavior per node type, then `fire(graph.model(), startNodeId)`.",
                "Protect against runaway loops with `maxSteps(...)`."
        },
        criticalRules = {
                "Every node type that can run needs a registered behavior; reroutes are built in.",
                "A data cycle among pure nodes throws GraphExecutionException instead of overflowing the stack.",
                "The step limit counts exec node runs and throws when exceeded, which stops infinite loops.",
                "The executor holds no state between `fire` calls; results are returned in GraphResult."
        },
        related = {"NodeBehavior", "NodeContext", "GraphModel", "GraphValidator"},
        examples = {
                @AiDoc.Example(
                        title = "Run a start event that creates and greets an NPC",
                        order = 10,
                        code = """
                                GraphExecutor executor = new GraphExecutor()
                                        .register("event.start", NodeBehavior.exec(c -> c.continueWith("then")))
                                        .register("npc.say", NodeBehavior.exec(c -> {
                                            log.add(c.text("who") + ": " + c.text("text"));
                                            c.continueWith("then");
                                        }));
                                GraphResult result = executor.fire(graph.model(), "start");
                                """)
        })
@WikiPage(title = "GraphExecutor", slug = "graph-executor", category = "<key:graph.runtime.category>", summary = "<key:graph.executor.summary>")
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:graph.executor.overview>", order = 10)
@WikiExample(title = "<key:graph.executor.example.title>", code = "GraphExecutor executor = new GraphExecutor()\n        .register(\"event.start\", NodeBehavior.exec(context -> context.continueWith(\"next\")))\n        .register(\"value.add\", NodeBehavior.pure(context ->\n                context.output(\"sum\", context.number(\"left\") + context.number(\"right\"))));\nGraphResult result = executor.fire(graph.model(), \"start\");")
public class GraphExecutor {
    /**
     * Лимит исполняемых шагов по умолчанию.
     */
    public static final int DEFAULT_MAX_STEPS = 10_000;

    private final Map<String, NodeBehavior> behaviors = new HashMap<>();
    private Trace trace;
    private int maxSteps = DEFAULT_MAX_STEPS;

    /**
     * Создаёт исполнитель со встроенными поведениями reroute.
     */
    public GraphExecutor() {
        register(RerouteModule.DATA_TYPE_ID, NodeBehavior.pure(
                context -> context.output(RerouteModule.OUTPUT, context.input(RerouteModule.INPUT))));
        register(RerouteModule.FLOW_TYPE_ID, NodeBehavior.exec(
                context -> context.continueWith(RerouteModule.OUTPUT)));
    }

    /**
     * @param trace наблюдатель или {@code null}
     * @return этот исполнитель
     */
    public GraphExecutor trace(Trace trace) {
        this.trace = trace;
        return this;
    }

    /**
     * @param typeId   id типа ноды
     * @param behavior поведение
     * @return этот исполнитель
     */
    public GraphExecutor register(String typeId, NodeBehavior behavior) {
        if (typeId != null && behavior != null) behaviors.put(typeId, behavior);
        return this;
    }

    /**
     * @param typeId id типа ноды
     * @return зарегистрированное поведение или {@code null}
     */
    public NodeBehavior behavior(String typeId) {
        return behaviors.get(typeId);
    }

    /**
     * @return лимит исполняемых шагов за один запуск
     */
    public int maxSteps() {
        return maxSteps;
    }

    /**
     * @param maxSteps лимит исполняемых шагов за один запуск, не меньше 1
     * @return этот исполнитель
     */
    public GraphExecutor maxSteps(int maxSteps) {
        this.maxSteps = Math.max(1, maxSteps);
        return this;
    }

    /**
     * Запускает граф с ноды-события.
     *
     * @param model       модель графа
     * @param startNodeId id ноды, с которой начинается поток
     * @return итог запуска
     * @throws GraphExecutionException если ноды нет, нет поведения, найден цикл данных, превышен лимит шагов
     *                                 или поведение ноды выбросило исключение
     */
    public GraphResult fire(GraphModel model, String startNodeId) {
        Run run = begin(model, startNodeId);
        run.resume(node -> false, false);
        return run.result();
    }

    /**
     * Начинает запуск, который можно останавливать между нодами. Исполнение идёт нодами из явного стека, а не
     * рекурсией, поэтому его можно приостановить перед любой нодой потока и продолжить позже, хоть в другом кадре.
     * Чистые ноды вычисляются по запросу данных внутри шага ноды потока и отдельно не останавливаются.
     *
     * @param model       модель графа
     * @param startNodeId нода-вход
     * @return запуск, который ещё ничего не исполнил
     * @throws GraphExecutionException если такой ноды нет
     */
    public Run begin(GraphModel model, String startNodeId) {
        GraphModel.Node start = model.node(startNodeId);
        if (start == null) throw new GraphExecutionException("No such node: " + startNodeId);
        return new Run(new Execution(model), start);
    }

    /**
     * Проверяет граф: правила {@link GraphValidator} плюс поведения для всех типов нод.
     *
     * @param model модель графа
     * @return проблемы
     */
    public List<GraphIssue> validate(GraphModel model) {
        List<GraphIssue> issues = new ArrayList<>(GraphValidator.validate(model, node -> {
            NodeBehavior behavior = behaviors.get(node.typeId());
            return behavior != null && behavior.pure();
        }));
        for (GraphModel.Node node : model.nodes()) {
            if (node.typeId().isEmpty()) {
                issues.add(new GraphIssue(GraphIssue.Severity.WARNING, node.id(), "",
                        "The node has no type, so it cannot run"));
            } else if (!behaviors.containsKey(node.typeId())) {
                issues.add(new GraphIssue(GraphIssue.Severity.ERROR, node.id(), "",
                        "No behavior registered for node type '" + node.typeId() + "'"));
            }
        }
        return issues;
    }

    /**
     * Наблюдатель за ходом исполнения: отладчик записывает по нему, какие ноды отработали и что они выдали.
     */
    public interface Trace {
        /**
         * Нода отработала.
         *
         * @param node          нода
         * @param pure          {@code true}, если это вычисление чистой ноды по запросу данных
         * @param outputs       значения, которые нода выдала на выходы данных
         * @param continuations выходы потока, по которым исполнение пошло дальше
         */
        void step(GraphModel.Node node, boolean pure, Map<String, Object> outputs, List<String> continuations);

        /**
         * Нода завершилась ошибкой.
         *
         * @param node    нода
         * @param failure причина
         */
        default void failed(GraphModel.Node node, RuntimeException failure) {
        }
    }

    /**
     * Нода в очереди запуска.
     *
     * @param state состояние, с которым нода вернула себе управление, или {@code null} при входе снаружи
     */
    private record Frame(GraphModel.Node node, Object state) {
    }

    /**
     * Запуск графа по нодам потока: можно исполнить одну ноду, продолжить до остановки или до конца.
     */
    public final class Run {
        private final Execution execution;
        private final java.util.ArrayDeque<Frame> stack = new java.util.ArrayDeque<>();
        private boolean failed;

        private Run(Execution execution, GraphModel.Node start) {
            this.execution = execution;
            stack.push(new Frame(start, null));
        }

        /**
         * Отдаёт запуску значения, которые ноды потока выдали раньше: цепочка, продолженная после задержки, видит те
         * же данные, что и до неё.
         *
         * @param outputs значения {@link GraphResult} или {@link #outputs()} прежнего запуска
         * @return этот запуск
         */
        public Run restore(Map<String, Map<String, Object>> outputs) {
            outputs.forEach((id, values) -> execution.execOutputs.put(id, new LinkedHashMap<>(values)));
            return this;
        }

        /**
         * @return копия значений, которые ноды потока выдали к этому моменту
         */
        public Map<String, Map<String, Object>> outputs() {
            return execution.copyOutputs();
        }

        /**
         * @return {@code true}, когда исполнять больше нечего или запуск завершился ошибкой
         */
        public boolean finished() {
            return failed || stack.isEmpty();
        }

        /**
         * @return нода, которая исполнится следующей, или {@code null}, если запуск завершён
         */
        public GraphModel.Node next() {
            return failed || stack.isEmpty() ? null : stack.peek().node();
        }

        /**
         * Исполняет одну ноду потока и ставит в очередь те, в которые она направила поток.
         *
         * @throws GraphExecutionException если нода упала или превышен лимит шагов; запуск при этом завершён
         */
        public void step() {
            if (finished()) return;
            try {
                execution.advance(stack);
            } catch (RuntimeException failure) {
                failed = true;
                stack.clear();
                throw failure;
            }
        }

        /**
         * Исполняет ноды, пока запуск не кончится или очередная нода не потребует остановки.
         *
         * @param pauseBefore {@code true} для ноды, перед которой нужно остановиться
         * @param checkFirst  проверять ли первую ноду; при продолжении после остановки её проверять нельзя, иначе
         *                    запуск остановился бы на той же ноде снова
         */
        public void resume(java.util.function.Predicate<GraphModel.Node> pauseBefore, boolean checkFirst) {
            boolean first = true;
            while (!finished()) {
                // На круги цикла остановка не действует: нода цикла останавливает запуск один раз, на входе.
                if ((checkFirst || !first) && stack.peek().state() == null && pauseBefore.test(next())) return;
                first = false;
                step();
            }
        }

        /**
         * @return итог запуска; значения выходов нод потока на данный момент
         */
        public GraphResult result() {
            return new GraphResult(execution.steps, execution.copyOutputs());
        }
    }

    /**
     * Состояние одного запуска.
     */
    private final class Execution {
        private final GraphModel model;
        private final Map<String, Map<String, Object>> execOutputs = new LinkedHashMap<>();
        private final Map<String, Map<String, Object>> pureCache = new HashMap<>();
        private final Set<String> evaluating = new HashSet<>();
        private int steps;
        private boolean stopped;

        private Execution(GraphModel model) {
            this.model = model;
        }

        Map<String, Map<String, Object>> copyOutputs() {
            Map<String, Map<String, Object>> copy = new LinkedHashMap<>();
            execOutputs.forEach((id, outputs) -> copy.put(id, new LinkedHashMap<>(outputs)));
            return copy;
        }

        /**
         * Исполняет цепочку нод по потоку до конца. Очередь явная, поэтому длинные цепочки не переполняют стек.
         */
        void runChain(GraphModel.Node start) {
            java.util.ArrayDeque<Frame> stack = new java.util.ArrayDeque<>();
            stack.push(new Frame(start, null));
            while (!stack.isEmpty()) advance(stack);
        }

        /**
         * Исполняет верхнюю ноду очереди и кладёт на её место те, в которые она направила поток.
         */
        void advance(java.util.ArrayDeque<Frame> stack) {
            if (stopped) {
                stack.clear();
                return;
            }
            Frame frame = stack.pop();
            GraphModel.Node node = frame.node();
            Context context = step(node, frame.state());
            if (stopped) {
                stack.clear();
                return;
            }
            List<GraphModel.Node> targets = new ArrayList<>();
            for (String port : context.continuations) {
                for (GraphModel.Wire wire : model.outgoing(node.id(), port)) targets.add(requireNode(wire.toNode()));
            }
            if (context.returnState != null) stack.push(new Frame(node, context.returnState));
            // Цель за целью, каждая цепочка до конца, поэтому первая цель кладётся сверху.
            for (int i = targets.size() - 1; i >= 0; i--) stack.push(new Frame(targets.get(i), null));
        }

        private Context step(GraphModel.Node node, Object state) {
            if (++steps > maxSteps) {
                throw new GraphExecutionException("Step limit of " + maxSteps + " exceeded at node '" + node.id()
                        + "'; is there an infinite loop?");
            }
            NodeBehavior behavior = behaviorOf(node);
            pureCache.clear();
            Context context = new Context(node, behavior.pure()
                    ? new HashMap<>() : execOutputs.computeIfAbsent(node.id(), id -> new LinkedHashMap<>()));
            context.returned = state;
            invoke(behavior, context, node);
            pureCache.clear();
            if (trace != null)
                trace.step(node, false, new LinkedHashMap<>(context.outputs), List.copyOf(context.continuations));
            return context;
        }

        Object pull(GraphModel.Node node, String portId) {
            GraphModel.Wire wire = model.incoming(node.id(), portId);
            if (wire == null) return node.values().get(portId);
            return outputOf(requireNode(wire.fromNode()), wire.fromPort());
        }

        private Object outputOf(GraphModel.Node source, String portId) {
            NodeBehavior behavior = behaviorOf(source);
            if (!behavior.pure()) {
                Map<String, Object> published = execOutputs.get(source.id());
                return published == null ? null : published.get(portId);
            }
            Map<String, Object> cached = pureCache.get(source.id());
            if (cached == null) {
                if (!evaluating.add(source.id())) {
                    throw new GraphExecutionException("Data cycle through node '" + source.id() + "'");
                }
                try {
                    Context context = new Context(source, new HashMap<>());
                    invoke(behavior, context, source);
                    cached = context.outputs;
                    pureCache.put(source.id(), cached);
                    if (trace != null) trace.step(source, true, new LinkedHashMap<>(cached), List.of());
                } finally {
                    evaluating.remove(source.id());
                }
            }
            return cached.get(portId);
        }

        private void invoke(NodeBehavior behavior, Context context, GraphModel.Node node) {
            try {
                behavior.run(context);
            } catch (GraphExecutionException failure) {
                if (trace != null) trace.failed(node, failure);
                throw failure;
            } catch (RuntimeException failure) {
                GraphExecutionException wrapped = new GraphExecutionException("Node '" + node.id() + "' ("
                        + node.typeId() + ") failed: " + failure.getMessage(), failure);
                if (trace != null) trace.failed(node, wrapped);
                throw wrapped;
            }
        }

        private NodeBehavior behaviorOf(GraphModel.Node node) {
            NodeBehavior behavior = behaviors.get(node.typeId());
            if (behavior == null) {
                throw new GraphExecutionException("No behavior registered for node type '" + node.typeId()
                        + "' (node '" + node.id() + "')");
            }
            return behavior;
        }

        private GraphModel.Node requireNode(String id) {
            GraphModel.Node node = model.node(id);
            if (node == null) throw new GraphExecutionException("A wire leads to a missing node: " + id);
            return node;
        }

        /**
         * Окружение одной ноды.
         */
        private final class Context implements NodeContext {
            private final GraphModel.Node node;
            private final Map<String, Object> outputs;
            private final List<String> continuations = new ArrayList<>();
            private Object returned;
            private Object returnState;

            private Context(GraphModel.Node node, Map<String, Object> outputs) {
                this.node = node;
                this.outputs = outputs;
            }

            @Override
            public GraphModel.Node node() {
                return node;
            }

            @Override
            public Object input(String portId) {
                GraphModel.Port port = requirePort(portId);
                if (port.flow() || !port.input()) {
                    throw new GraphExecutionException("Port " + node.id() + "." + portId + " is not a data input");
                }
                return pull(node, portId);
            }

            @Override
            public boolean connected(String portId) {
                GraphModel.Port port = requirePort(portId);
                return port.input()
                        ? model.incoming(node.id(), portId) != null
                        : !model.outgoing(node.id(), portId).isEmpty();
            }

            @Override
            public void output(String portId, Object value) {
                GraphModel.Port port = requirePort(portId);
                if (port.flow() || !port.output()) {
                    throw new GraphExecutionException("Port " + node.id() + "." + portId + " is not a data output");
                }
                outputs.put(portId, value);
            }

            @Override
            public void continueWith(String flowOutputId) {
                requireFlowOutput(flowOutputId);
                continuations.add(flowOutputId);
            }

            @Override
            public void runThenReturn(String flowOutputId, Object state) {
                if (state == null) throw new IllegalArgumentException("state must not be null");
                continueWith(flowOutputId);
                returnState = state;
            }

            @Override
            public Object returned() {
                return returned;
            }

            @Override
            public void stop() {
                stopped = true;
            }

            @Override
            public void runFlow(String flowOutputId) {
                requireFlowOutput(flowOutputId);
                for (GraphModel.Wire wire : model.outgoing(node.id(), flowOutputId)) {
                    runChain(requireNode(wire.toNode()));
                }
            }

            private GraphModel.Port requirePort(String portId) {
                GraphModel.Port port = node.port(portId);
                if (port == null) {
                    throw new GraphExecutionException("Node '" + node.id() + "' has no port '" + portId + "'");
                }
                return port;
            }

            private void requireFlowOutput(String portId) {
                GraphModel.Port port = requirePort(portId);
                if (!port.flow() || !port.output()) {
                    throw new GraphExecutionException("Port " + node.id() + "." + portId + " is not a flow output");
                }
            }
        }
    }
}
