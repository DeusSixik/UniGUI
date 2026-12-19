package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.TextField;
import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

/** Повторная запись команд оформленной подписи и поля с неизменным текстом без GPU. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Fork(2)
public class TextPaintBenchmark {
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(commands);
    private final Label label = new Label("Open recent project");
    private final TextField field = new TextField("Open recent project");

    @Setup
    public void setup() {
        label.background(MutableColor.rgba(0.2f, 0.3f, 0.4f, 1));
        label.border(MutableColor.rgba(1, 1, 1, 1));
        for (WidgetBase widget : new WidgetBase[]{label, field}) {
            widget.measure(new LayoutContext(200, 32));
            widget.arrange(new MutableRect(0, 0, 200, 32));
            commands.clear();
            widget.render(context);
            if (commands.size() < 3) throw new IllegalStateException("Missing surface or text");
        }
    }

    @Benchmark
    public int drawLabel() {
        commands.clear();
        label.render(context);
        return commands.size();
    }

    @Benchmark
    public int drawField() {
        commands.clear();
        field.render(context);
        return commands.size();
    }
}
