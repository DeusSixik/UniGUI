package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.api.style.WidgetState;
import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

/** Один кадр кнопки со штатным оформлением или с привязками фона, подписи и её цвета. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 3, time = 400, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 5, time = 400, timeUnit = TimeUnit.MILLISECONDS)
@Fork(1)
public class ButtonTemplateBenchmark {
    @Param({"plain", "template"})
    public String theme;

    private final Button button = new Button("Add to cart");
    private final DrawList list = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(list);
    private boolean hovered;

    @Setup
    public void setup() {
        var pack = theme.equals("plain") ? StylePack.create("plain") : StylePack.from("""
                <StylePack id="shop">
                  <ControlTemplate Target="Button">
                    <StackPanel>
                      <Box background="{TemplateBinding background}" radius="6"/>
                      <Label text="{TemplateBinding text}" color="{TemplateBinding textColor}"
                             horizontalAlignment="center" verticalAlignment="center"/>
                    </StackPanel>
                  </ControlTemplate>
                </StylePack>""");
        button.setUiContextInternal(new DefaultUIContext().theme(pack));
        button.hoverBackground().set(0, 1, 1, 1);
        button.arrange(new MutableRect(0, 0, 180, 40));
    }

    @Benchmark
    public int steady() {
        list.clear();
        button.renderCached(context);
        return list.size();
    }

    @Benchmark
    public int changeState() {
        hovered = !hovered;
        button.previewStyleState(hovered ? WidgetState.HOVERED : WidgetState.NORMAL);
        return steady();
    }
}
