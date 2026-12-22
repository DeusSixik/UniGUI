package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.xaml.Xaml;
import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

/** Построение команд одного кадра для обычного Slider и двух шаблонов из тестов. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 3, time = 400, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 5, time = 400, timeUnit = TimeUnit.MILLISECONDS)
@Fork(1)
public class SliderTemplateBenchmark {
    @Param({"plain", "ember", "mint"})
    public String theme;

    private Slider slider;
    private final DrawList list = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(list);
    private int value;

    @Setup
    public void setup() {
        slider = new Slider().range(0, 100).value(65);
        var pack = theme.equals("plain") ? StylePack.create("plain")
                : StylePack.from(Xaml.readResource("templates/" + theme + ".xml"));
        slider.setUiContextInternal(new DefaultUIContext().theme(pack));
        slider.arrange(new MutableRect(0, 0, 320, 36));
    }

    @Benchmark
    public int steady() {
        list.clear();
        slider.renderCached(context);
        return list.size();
    }

    @Benchmark
    public int moving() {
        slider.value(value++ % 101);
        return steady();
    }
}
