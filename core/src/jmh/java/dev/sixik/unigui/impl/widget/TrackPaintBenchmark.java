package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.feedback.*;
import dev.sixik.unigui.widgets.interaction.*;
import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

/** Re-record a frame with two range controls and two indicators, without layout or GPU work. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Fork(2)
public class TrackPaintBenchmark {
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(commands);
    private final Slider slider = new Slider().value(0.5f);
    private final ScrollBar scroll = new ScrollBar().range(0, 80).pageSize(20).value(40);
    private final ProgressBar progress = new ProgressBar().value(0.5f);
    private final LoadingIndicator spinner = new LoadingIndicator().phase(0.25f);

    @Setup
    public void setup() {
        for (WidgetBase widget : new WidgetBase[]{slider, scroll, progress, spinner}) {
            widget.measure(new LayoutContext(200, 200));
            widget.arrange(new MutableRect(0, 0, widget.desiredSize().width(), widget.desiredSize().height()));
        }
        if (recordFrame() != 15) throw new IllegalStateException("Missing track or indicator commands");
    }

    @Benchmark
    public int recordFrame() {
        commands.clear();
        slider.render(context);
        scroll.render(context);
        progress.render(context);
        spinner.render(context);
        return commands.size();
    }
}
