package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

/**
 * Стоимость правки и кадра {@link CodeEditor} с подсветкой XAML на большом документе.
 *
 * <p>Документ из {@code lines} строк XAML (около 40 символов в строке), поле 600x400. Каждая операция
 * правки вставляет символ в середину документа, рисует кадр, удаляет символ и снова рисует кадр, так что
 * размер документа не меняется между операциями. Кадр прокрутки сдвигает видимую область без правок.</p>
 *
 * <p>Замеры до и после построчного кэша (этап 1 плана {@code docs/code-editor-plan.md}), оба прогона этим
 * классом, мкс/оп и байт/оп:</p>
 * <pre>
 *                    строк    до                         после
 * typeAndRender      1000     598 865 мкс,  74.5 МБ      27.6 мкс,  244 КБ
 * typeAndRender     10000     60.7 с,       904 МБ       145.8 мкс, 1.68 МБ
 * scrollAndRender    1000     299 673 мкс,  14.3 МБ      5.8 мкс,   40 КБ
 * scrollAndRender   10000     22.7 с,       214 МБ       5.7 мкс,   40 КБ
 * idleFrame          1000     241 075 мкс,  14.7 МБ      5.6 мкс,   39 КБ
 * idleFrame         10000     27.5 с,       214 МБ       5.7 мкс,   39 КБ
 * </pre>
 * <p>После этапов 2–3 (история правок, подсветка строки и скобок, цвета из темы по виду токена), отдельный
 * прогон: typeAndRender 29.2 / 159.0 мкс, scrollAndRender 6.2 / 6.3 мкс, idleFrame 6.4 / 6.3 мкс
 * (1000 / 10 000 строк) — на 5–10 % выше прогона этапа 1.</p>
 * <p>Остаток стоимости правки линеен по размеру документа: {@code TextEditorModel} хранит текст одной
 * строкой и пересобирает её при каждой правке (две правки на операцию — около 1.6 МБ на 10 000 строк).</p>
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Thread)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class CodeEditorBenchmark {
    private static final float WIDTH = 600.0f;
    private static final float HEIGHT = 400.0f;

    /**
     * Число строк документа: 1 000 — типичный экран UI, 10 000 — большой файл.
     */
    @Param({"1000", "10000"})
    public int lines;

    private CodeEditor editor;
    private DrawList list;
    private DefaultRenderContext context;
    private int middle;
    private float scrollDirection = 1.0f;

    @Setup
    public void setup() {
        StringBuilder builder = new StringBuilder(lines * 44);
        builder.append("<Panel>\n");
        for (int i = 0; i < lines - 2; i++) {
            builder.append("  <Button id=\"b").append(i).append("\" text=\"Item ").append(i).append("\"/>\n");
        }
        builder.append("</Panel>");
        editor = new CodeEditor(builder.toString());
        editor.languagePreset(CodeLanguagePreset.XAML);
        list = new DrawList();
        context = new DefaultRenderContext(list);
        editor.measure(new LayoutContext(WIDTH, HEIGHT));
        editor.arrange(new MutableRect(0.0f, 0.0f, WIDTH, HEIGHT));
        middle = editor.text().length() / 2;
        editor.cursorIndex(middle);
        editor.scrollTo(0.0f, 0.0f);
        frame();
    }

    private int frame() {
        list.clear();
        editor.render(context);
        return list.commands().size();
    }

    /**
     * Вставка символа и кадр, затем удаление символа и кадр.
     */
    @Benchmark
    public int typeAndRender() {
        editor.cursorIndex(middle);
        editor.insertText("x");
        int commands = frame();
        editor.backspace();
        return commands + frame();
    }

    /**
     * Кадр после прокрутки на одну строку без изменения текста.
     */
    @Benchmark
    public int scrollAndRender() {
        editor.scrollBy(0.0f, 14.0f * scrollDirection);
        scrollDirection = -scrollDirection;
        return frame();
    }

    /**
     * Кадр без изменений: текст, прокрутка и размер прежние.
     */
    @Benchmark
    public int idleFrame() {
        return frame();
    }
}
