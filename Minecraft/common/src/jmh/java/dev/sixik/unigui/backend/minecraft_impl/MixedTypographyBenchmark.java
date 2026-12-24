package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.TextRun;
import dev.sixik.unigui.impl.text.DefaultFontRegistry;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.openjdk.jmh.annotations.*;

import java.util.List;
import java.util.concurrent.TimeUnit;

/** Подготовка трёх сегментов смешанного рендерера без растеризации и отправки на GPU. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Fork(2)
public class MixedTypographyBenchmark {
    private final DefaultFontRegistry fonts = new DefaultFontRegistry();
    private final MinecraftMixedTextRenderer renderer = new MinecraftMixedTextRenderer(null, null);
    private final ObjectArrayList<DrawCommand> pending = new ObjectArrayList<>();
    private RichText text;
    private DrawCommand command;

    @Setup
    public void setup() {
        var body = fonts.registerSystem("body", "SansSerif");
        var digits = fonts.registerSystem("digits", "Monospaced");
        text = RichText.ofSpans(List.of(new TextRun("Карта путешественника ", body, 15, null, 0.04f),
                new TextRun("150", digits, 21, null, 0.07f),
                new TextRun(" В корзину", body, 14, null, 0.04f)));
        command = DrawCommand.text(text.plainText(), new MutableRect(0, 0, 400, 40),
                Paint.fill(new MutableColor(1, 1, 1, 1))).richText(text);
        prepare();
        if (pending.size() != 3) throw new IllegalStateException("Ожидалось три сегмента");
    }

    @Benchmark
    public float prepare() {
        pending.clear();
        renderer.renderCommand(null, command, text, pending, false, 2f);
        return pending.get(2).bounds().x();
    }

    @TearDown
    public void close() {
        fonts.close();
    }
}
