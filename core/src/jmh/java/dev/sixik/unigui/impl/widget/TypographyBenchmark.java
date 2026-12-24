package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.text.*;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.text.DefaultFontRegistry;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.display.TextBlock;
import dev.sixik.unigui.widgets.interaction.TextField;
import org.openjdk.jmh.annotations.*;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static dev.sixik.unigui.api.style.StyleKeys.TEXT_TRACKING;

/** Измерения в логических пикселях без GPU. Шрифты подготовлены до начала замера. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Fork(2)
public class TypographyBenchmark {
    private final DefaultFontRegistry fonts = new DefaultFontRegistry();
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(commands);
    private final TextField field = new TextField();
    private final TextBlock block = new TextBlock();
    private final String first = "Магазин WWW iii ".repeat(16);
    private final String second = first.substring(0, first.length() - 1) + "1";
    private RichText mixed;
    private boolean alternate;

    @Setup
    public void setup() {
        var body = fonts.registerSystem("body", "SansSerif");
        var price = fonts.registerSystem("price", "Monospaced");
        mixed = RichText.ofSpans(List.of(
                new TextRun("Карта путешественника ", body, 15, null, 0.04f),
                new TextRun("150", price, 21, null, 0.07f),
                InlineContentSpan.of("coin", 16, 16, InlineContentRenderer.NOOP),
                new TextRun(" В корзину", body, 14, null, 0.04f)));
        block.richText(mixed);
        field.font(body, 15);
        field.style(style -> style.put(TEXT_TRACKING, 0.04f));
        field.text(first);
        for (var widget : List.<WidgetBase>of(field, block)) {
            widget.measure(new LayoutContext(210, 88));
            widget.arrange(new MutableRect(0, 0, 210, 88));
            commands.clear();
            widget.render(context);
            if (commands.size() == 0) throw new IllegalStateException("Нет команд отрисовки");
        }
    }

    @Benchmark
    public List<RichText> wrapMixed() {
        return TextEngine.wrapLines(mixed, 210);
    }

    @Benchmark
    public int drawMixed() {
        commands.clear();
        block.render(context);
        return commands.size();
    }

    @Benchmark
    public int editField() {
        alternate = !alternate;
        field.text(alternate ? second : first);
        commands.clear();
        field.render(context);
        return commands.size();
    }

    @TearDown
    public void close() {
        fonts.close();
    }
}
