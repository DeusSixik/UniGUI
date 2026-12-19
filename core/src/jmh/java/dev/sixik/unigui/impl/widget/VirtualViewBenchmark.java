package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.data.VirtualTableView;
import dev.sixik.unigui.widgets.display.Label;
import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

/** Запись команд одного кадра списка или таблицы. В mixed каждый десятый кадр меняет окно на строку. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Fork(2)
@Warmup(iterations = 3, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 5, time = 500, timeUnit = TimeUnit.MILLISECONDS)
public class VirtualViewBenchmark {
    public enum Mode { LIST_DIRECT, LIST_CACHED, TABLE }

    @Param
    public Mode mode;

    private final MutableRect bounds = new MutableRect(0, 0, 480, 360);
    private final LayoutContext layout = new LayoutContext(480, 360);
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(commands);
    private WidgetBase view;
    private boolean alternate;

    @Setup
    public void setup() {
        if (mode == Mode.TABLE) {
            String[] names = new String[10_000];
            for (int row = 0; row < names.length; row++) names[row] = "Item " + row;
            view = new VirtualTableView().addColumn("Name", 160).addColumn("Group", 140).addColumn("Status", 140)
                    .rowCount(names.length).rowHeight(18).headerHeight(18).overscan(1)
                    .cellTextProvider((row, column) -> switch (column) {
                        case 0 -> names[row];
                        case 1 -> "Group";
                        default -> "Ready";
                    });
        } else {
            view = new VirtualListView().itemHeight(18).overscan(1).offscreenCacheSize(4)
                    .itemFactory(i -> new Label("Item " + i).renderCachingEnabled(mode == Mode.LIST_CACHED))
                    .itemCount(10_000);
        }
        view.setUiContextInternal(new DefaultUIContext());
        view.measure(layout);
        view.arrange(bounds);
        mixed();
        mixed();
        if (commands.size() == 0) throw new IllegalStateException("No draw commands");
    }

    @Benchmark
    public int stationary() {
        commands.clear();
        view.renderCached(context);
        return commands.size();
    }

    @Benchmark
    @OperationsPerInvocation(10)
    public int mixed() {
        alternate = !alternate;
        float y = alternate ? 1818 : 1800;
        if (view instanceof VirtualListView list) list.scrollTo(y);
        else ((VirtualTableView) view).scrollTo(y);
        view.measure(layout);
        view.arrange(bounds);
        int total = 0;
        for (int i = 0; i < 10; i++) total += stationary();
        return total;
    }
}
