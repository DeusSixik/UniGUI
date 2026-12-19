package dev.sixik.unigui.widgets.graph;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.graph.node.NodeBuilder;
import dev.sixik.unigui.widgets.graph.node.PortType;
import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

/** Построение списка команд одного кадра графа при разных положениях камеры. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class NodeGraphBenchmark {
    @Param({"outside", "detail", "overview"})
    public String camera;

    private final NodeGraph graph = new NodeGraph();
    private final DrawList list = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(list);

    @Setup
    public void setup() {
        graph.zoomRange(0.1f, 2.0f);
        graph.portTypes().register(PortType.data("vec3", 0xFFF5D547));
        for (int i = 0; i < 120; i++) {
            var node = NodeBuilder.node("n" + i).header("Create")
                    .flowRow("in", "then").input("pos", "Position", "vec3")
                    .output("result", "Result", "vec3").build();
            node.position(20 + i % 12 * 280, 20 + i / 12 * 190 + i % 2 * 42);
            graph.addItem(node);
            if (i % 12 != 0) {
                graph.addConnection("f" + i, "n" + (i - 1), "then", "n" + i, "in");
                graph.addConnection("d" + i, "n" + (i - 1), "result", "n" + i, "pos");
            }
        }
        graph.viewport(camera.equals("outside") ? -4000 : 0, 0, camera.equals("overview") ? 0.2f : 1f);
        graph.measure(new LayoutContext(800, 600));
        graph.arrange(new MutableRect(0, 0, 800, 600));
    }

    @Benchmark
    public int drawFrame() {
        list.clear();
        graph.render(context);
        return list.size();
    }
}
