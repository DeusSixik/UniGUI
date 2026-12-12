package dev.sixik.unigui.xaml.logic.node.builtin;

import dev.sixik.unigui.xaml.logic.node.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Управление потоком: ветвление, последовательность и циклы.
 */
public final class FlowNodes {
    /**
     * Предел кругов {@code Flow.While}: ошибка в условии останавливает граф, а не игру.
     */
    public static final int MAX_ROUNDS = 10_000;

    private FlowNodes() {
    }

    @GraphNode(id = "Flow.Branch", title = "Branch", category = "Flow")
    public static final class Branch extends FlowNode {
        @InputPort
        public boolean condition;
        @OutputPort(id = "true")
        public Exec whenTrue;
        @OutputPort(id = "false")
        public Exec whenFalse;

        @Override
        protected void run() {
            (condition ? whenTrue : whenFalse).fire();
        }
    }

    @GraphNode(id = "Flow.Sequence", title = "Sequence", category = "Flow")
    public static final class Sequence extends FlowNode {
        @NodeAttribute(min = 1, max = 16, initial = "2")
        public int count = 2;

        @Override
        protected void ports(NodePorts ports) {
            for (int i = 0; i < count; i++) ports.output("then" + i, PinTypes.EXEC);
        }

        @Override
        protected void run() {
            for (int i = 0; i < count; i++) fire("then" + i);
        }
    }

    /**
     * Обход: элементы берутся один раз, на входе, поэтому тело может менять переменную, из которой они пришли.
     */
    private record Walk(List<?> items, int index) {
        Walk next() {
            return new Walk(items, index + 1);
        }
    }

    @GraphNode(id = "Flow.ForEach", title = "For each", category = "Flow")
    public static final class ForEach extends FlowNode {
        @InputPort(type = "list:T", required = true)
        public List<?> list;
        @OutputPort
        public Exec body;
        @OutputPort(type = "T")
        public Object item;
        @OutputPort
        public int index;
        @OutputPort
        public Exec completed;

        @Override
        protected void run() {
            Walk walk = resumed() instanceof Walk current ? current.next() : new Walk(list, 0);
            if (walk.index() >= walk.items().size()) {
                if (walk.index() > 0) { // после конца на выходах остаётся последний элемент
                    index = walk.index() - 1;
                    item = walk.items().get(index);
                }
                completed.fire();
                return;
            }
            item = walk.items().get(walk.index());
            index = walk.index();
            body.runThenReturn(walk);
        }
    }

    @GraphNode(id = "Flow.ForEachSet", title = "For each (Set)", category = "Flow")
    public static final class ForEachSet extends FlowNode {
        @InputPort(type = "set:T", required = true)
        public Collection<?> set;
        @OutputPort
        public Exec body;
        @OutputPort(type = "T")
        public Object item;
        @OutputPort
        public int index;
        @OutputPort
        public Exec completed;

        @Override
        protected void run() {
            Walk walk = resumed() instanceof Walk current ? current.next() : new Walk(new ArrayList<>(set), 0);
            if (walk.index() >= walk.items().size()) {
                if (walk.index() > 0) {
                    index = walk.index() - 1;
                    item = walk.items().get(index);
                }
                completed.fire();
                return;
            }
            item = walk.items().get(walk.index());
            index = walk.index();
            body.runThenReturn(walk);
        }
    }

    @GraphNode(id = "Flow.ForEachMap", title = "For each (Map)", category = "Flow")
    public static final class ForEachMap extends FlowNode {
        @InputPort(type = "map:K:V", required = true)
        public Map<?, ?> map;
        @OutputPort
        public Exec body;
        @OutputPort(type = "K")
        public Object key;
        @OutputPort(type = "V")
        public Object value;
        @OutputPort
        public int index;
        @OutputPort
        public Exec completed;

        @Override
        protected void run() {
            Walk walk = resumed() instanceof Walk current ? current.next()
                    : new Walk(new ArrayList<>(CollectionValues.entries(map).entrySet()), 0);
            boolean done = walk.index() >= walk.items().size();
            int at = done ? walk.index() - 1 : walk.index();
            if (at >= 0) {
                Map.Entry<?, ?> entry = (Map.Entry<?, ?>) walk.items().get(at);
                key = entry.getKey();
                value = entry.getValue();
                index = at;
            }
            if (done) completed.fire();
            else body.runThenReturn(walk);
        }
    }

    @GraphNode(id = "Flow.Repeat", title = "Repeat", category = "Flow")
    public static final class Repeat extends FlowNode {
        @InputPort
        public int count;
        @OutputPort
        public Exec body;
        @OutputPort
        public int index;
        @OutputPort
        public Exec completed;

        @Override
        protected void run() {
            int[] state = resumed() instanceof int[] current ? new int[]{current[0] + 1, current[1]} : new int[]{0, count};
            if (state[0] >= state[1]) {
                index = Math.max(0, state[1] - 1);
                completed.fire();
                return;
            }
            index = state[0];
            body.runThenReturn(state);
        }
    }

    @GraphNode(id = "Flow.While", title = "While", category = "Flow")
    public static final class While extends FlowNode {
        @InputPort(required = true)
        public boolean condition;
        @OutputPort
        public Exec body;
        @OutputPort
        public Exec completed;

        @Override
        protected void run() {
            int round = resumed() instanceof Integer current ? current + 1 : 1;
            if (!condition) {
                completed.fire();
                return;
            }
            if (round > MAX_ROUNDS) {
                throw new IllegalStateException("the loop made more than " + MAX_ROUNDS
                        + " rounds; does its body ever make the condition false?");
            }
            body.runThenReturn(round);
        }
    }

    @GraphNode(id = "Debug.Print", title = "Print", category = "Debug")
    public static final class Print extends FlowNode {
        @InputPort(initial = "Hello")
        public Object value;
        @OutputPort
        public Exec then;

        @Override
        protected void run() {
            if (runtime() != null) runtime().print(value);
            then.fire();
        }
    }
}
