package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.widget.PanelChildren;
import dev.sixik.unigui.xaml.Xaml;
import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

/** Один кадр поверхности при дробном масштабе или отсечение 128 невидимых карточек. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class SurfaceEffectsBenchmark {
    @Param({"staticFx", "pulse", "culled"})
    public String mode;

    private Box box;
    private final DrawList list = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(list).pixelScale(1.5f);
    private final FrameContext frame = new FrameContext(1, 1f / 60, 0, FramePhase.ANIMATION);
    private RectView previous;

    @Setup
    public void setup() {
        String xml = "<Box radius='8' backgroundGradient='horizontal #2177FA #11FFCC' shadow='0 3 6 #00000088' glow='8 #22FFBB99"
                + (mode.equals("pulse") ? " 1.5" : "") + "'/>";
        if (mode.equals("culled")) {
            box = new Box();
            for (int i = 0; i < 128; i++) box.addChild(new Box());
            previous = PanelChildren.pushRenderCullBounds(new MutableRect(0, 400, 240, 80));
        } else box = Xaml.load(xml, Box.class);
        box.setUiContextInternal(new DefaultUIContext().theme(StylePack.create("test")));
        box.arrange(new MutableRect(0, 0, 240, 40));
    }

    @TearDown
    public void close() {
        if (mode.equals("culled")) PanelChildren.restoreRenderCullBounds(previous);
        box.dispose();
    }

    @Benchmark
    public int drawFrame() {
        list.clear();
        if (!mode.equals("culled")) box.tick(frame);
        box.renderCached(context);
        return list.size();
    }
}
