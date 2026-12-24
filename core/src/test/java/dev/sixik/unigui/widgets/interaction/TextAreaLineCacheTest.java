package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.render.RenderBackend;
import dev.sixik.unigui.api.render.RenderTarget;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.text.TextEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextAreaLineCacheTest {
    /**
     * Допуск сравнения ширин. Новая и прежняя схемы складывают одни и те же ширины глифов в одном порядке,
     * поэтому результаты совпадают точно; запас на случай, если JIT переставит сложения float.
     */
    private static final float EPSILON = 1e-3f;
    private static final float WIDTH = 300.0f;
    private static final float HEIGHT = 200.0f;

    @Test
    void singleLineFieldRespectsCustomBackendWidths() {
        var backend = new VariableWidthBackend();
        var field = new TextField("Wi😀щ");
        field.measure(new LayoutContext(WIDTH, HEIGHT));
        field.arrange(new MutableRect(0, 0, WIDTH, HEIGHT));
        field.render(new DefaultRenderContext(new DrawList()).backend(backend));
        for (int i : new int[]{0, 1, 2, 4, 5}) {
            assertEquals(backend.measureTextWidth(field.text().substring(0, i)), field.prefixWidth(i), EPSILON);
        }
    }

    @Test
    void prefixWidths_matchLegacySubstringMeasurement() {
        TextArea area = new TextArea("ab\tc\n\nlonger line " + new String(Character.toChars(0x1F600)) + "!\nx");
        DefaultRenderContext context = render(area);
        for (int line = 0; line < area.displayLineCount(); line++) {
            String text = area.lineText(line);
            for (int i = 0; i <= text.length(); i++) {
                // Прежняя схема: ширина префикса — измерение подстроки до границы code point включительно; табуляция — 4 пробела.
                int boundary = i;
                if (i > 0 && i < text.length() && Character.isLowSurrogate(text.charAt(i))) boundary = i + 1;
                float legacy = TextEngine.measureLineWidth(context, RichText.of(text.substring(0, boundary).replace("\t", "    "), area.fontFace(), area.fontSize()));
                assertEquals(legacy, area.prefixWidth(line, i), EPSILON, "line " + line + " index " + i);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {3L, 11L, 99L})
    void incrementalEdits_matchFreshArea(long seed) {
        Random random = new Random(seed);
        TextArea area = new TextArea(sampleText(40));
        render(area);
        String alphabet = "ab xy\n\tW";
        for (int step = 0; step < 200; step++) {
            int length = area.text().length();
            int start = random.nextInt(length + 1);
            int end = Math.min(length, start + random.nextInt(8));
            area.select(start, end);
            StringBuilder inserted = new StringBuilder();
            for (int i = random.nextInt(4); i > 0; i--) inserted.append(alphabet.charAt(random.nextInt(alphabet.length())));
            if (inserted.isEmpty()) {
                area.backspace();
            } else {
                area.insertText(inserted.toString());
            }
            if (step % 20 == 0) render(area);
        }
        TextArea fresh = new TextArea(area.text());
        render(fresh);
        render(area);
        assertEquals(fresh.displayLineCount(), area.displayLineCount());
        assertEquals(fresh.maxScrollX() + fresh.textViewportWidth(), area.maxScrollX() + area.textViewportWidth(), EPSILON);
        for (int line = 0; line < fresh.displayLineCount(); line++) {
            assertEquals(fresh.lineText(line), area.lineText(line));
            int length = fresh.lineText(line).length();
            assertEquals(fresh.prefixWidth(line, length), area.prefixWidth(line, length), EPSILON, "width of line " + line);
        }
    }

    @Test
    void deletingWidestLine_shrinksHorizontalScrollRange() {
        TextArea area = new TextArea("short\n" + "w".repeat(200) + "\nshort");
        render(area);
        assertTrue(area.maxScrollX() > 0.0f);
        area.select(6, 207);
        area.backspace();
        render(area);
        assertEquals(0.0f, area.maxScrollX(), EPSILON);
    }

    @Test
    void render_largeDocument_drawsOnlyVisibleLines() {
        TextArea area = new TextArea(sampleText(10_000));
        DrawList list = new DrawList();
        DefaultRenderContext context = new DefaultRenderContext(list).backend(new VariableWidthBackend());
        layout(area);
        area.scrollTo(0.0f, 5_000.0f * area.effectiveLineHeight());
        list.clear();
        area.render(context);
        long textCommands = list.commands().stream().filter(command -> command.type() == DrawCommandType.TEXT).count();
        int visible = (int) Math.ceil(area.textViewportHeight() / area.effectiveLineHeight()) + 2;
        assertTrue(textCommands > 0 && textCommands <= visible,
                "expected at most " + visible + " text commands, got " + textCommands);
    }

    @Test
    void placeholder_showsWhenEmpty_andTextReplacesIt() {
        TextArea area = new TextArea();
        area.placeholder("Type\nhere");
        render(area);
        assertEquals(2, area.displayLineCount());
        area.insertText("x");
        render(area);
        assertEquals(1, area.displayLineCount());
        assertEquals("x", area.lineText(0));
        area.backspace();
        render(area);
        assertEquals("Type", area.lineText(0));
    }

    @Test
    void textIndexX_afterEdit_usesUpdatedLine() {
        TextArea area = new TextArea("abc\ndef");
        render(area);
        float before = area.textIndexX(7);
        area.cursorIndex(4);
        area.insertText("WW");
        float after = area.textIndexX(9);
        assertEquals(before + 2 * new VariableWidthBackend().measureTextWidth("W"), after, EPSILON);
    }

    private static String sampleText(int lines) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < lines; i++) {
            if (i > 0) builder.append('\n');
            builder.append("  <Item id=\"").append(i).append("\"/>");
        }
        return builder.toString();
    }

    private static void layout(TextArea area) {
        area.measure(new LayoutContext(WIDTH, HEIGHT));
        area.arrange(new MutableRect(0.0f, 0.0f, WIDTH, HEIGHT));
    }

    private static DefaultRenderContext render(TextArea area) {
        layout(area);
        DefaultRenderContext context = new DefaultRenderContext(new DrawList()).backend(SHARED_BACKEND);
        area.render(context);
        return context;
    }

    private static final VariableWidthBackend SHARED_BACKEND = new VariableWidthBackend();

    /** Бэкенд с разной шириной символов, чтобы ошибка в смещениях меняла результат. */
    static final class VariableWidthBackend implements RenderBackend {
        @Override
        public float measureTextWidth(String text) {
            float width = 0.0f;
            if (text == null) return width;
            for (int i = 0; i < text.length(); ) {
                int codePoint = text.codePointAt(i);
                width += 3.0f + codePoint % 7 + (codePoint > 0xFFFF ? 5.0f : 0.0f);
                i += Character.charCount(codePoint);
            }
            return width;
        }

        @Override
        public void beginFrame(FrameContext frame) {
        }

        @Override
        public void render(DrawList drawList, RenderTarget target) {
        }

        @Override
        public void endFrame() {
        }
    }
}
