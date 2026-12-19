package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.MutableStyle;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.PanelWidget;
import dev.sixik.unigui.widgets.interaction.Button;
import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

/** Измеряет разрешение стиля и запись команд кнопки в дереве с восемью предками. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Fork(2)
public class WidgetStyleBenchmark {
    private final Button button = new Button("Open");
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(commands);

    @Setup
    public void setup() {
        WidgetBase child = button;
        for (int i = 0; i < 8; i++) {
            PanelWidget parent = new PanelWidget();
            parent.addChild(child);
            parent.applyQueuedMutations();
            child = parent;
        }
        child.localStyle("Button", new MutableStyle().put(StyleKeys.RADIUS, 3f));
        button.arrange(new MutableRect(0, 0, 100, 30));
        button.render(context);
        if (button.radius() != 3f) throw new IllegalStateException("Missing inherited radius");
    }

    @Benchmark
    public int drawButton() {
        commands.clear();
        button.render(context);
        return commands.size();
    }

    @Benchmark
    public int replayButton() {
        commands.clear();
        button.renderCached(context);
        return commands.size();
    }
}
