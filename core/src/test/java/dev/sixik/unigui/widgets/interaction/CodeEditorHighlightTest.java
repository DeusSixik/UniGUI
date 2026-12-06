package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.RichTextSpan;
import dev.sixik.unigui.api.text.TextRun;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CodeEditorHighlightTest {
    private static final float WIDTH = 400.0f;
    private static final float HEIGHT = 200.0f;
    private static final TokenStyle KEYWORD = TokenStyle.color(MutableColor.rgba(1.0f, 0.0f, 0.0f, 1.0f));
    private static final TokenStyle COMMENT = TokenStyle.color(MutableColor.rgba(0.0f, 1.0f, 0.0f, 1.0f));

    @Test
    void render_highlightedLine_drawsOneTextCommandWithColoredRuns() {
        CodeEditor editor = new CodeEditor("key value");
        editor.tokenizer(context -> List.of(new CodeToken(0, 3, KEYWORD)));
        DrawList list = render(editor);

        List<DrawCommand> texts = textCommands(list);
        assertEquals(1, texts.size(), "line text must be drawn once, not text plus token overlay");
        List<TextRun> runs = runs(texts.get(0).richText());
        assertEquals("key", runs.get(0).text());
        assertColor(KEYWORD.color(), runs.get(0).color());
        assertEquals(" value", runs.get(1).text());
        assertColor(editor.textColor(), runs.get(1).color());
    }

    @Test
    void edit_middleOfLargeDocument_retokenizesOnlyChangedVisibleLines() {
        CountingTokenizer tokenizer = new CountingTokenizer();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 2_000; i++) text.append("key line ").append(i).append('\n');
        CodeEditor editor = new CodeEditor(text.toString());
        editor.tokenizer(tokenizer);
        int middle = editor.editorModel().lines().lineStart(1_000);
        editor.cursorIndex(middle);
        render(editor);
        int afterFirstFrame = tokenizer.calls;

        editor.insertText("x");
        render(editor);

        assertEquals(1, tokenizer.calls - afterFirstFrame, "only the edited line should be tokenized again");
    }

    @Test
    void openingBlockComment_restylesFollowingVisibleLines() {
        CodeEditor editor = new CodeEditor("a\nkey b\nkey c");
        editor.tokenizer(new CountingTokenizer());
        render(editor);
        editor.cursorIndex(0);
        editor.insertText("/*");

        List<DrawCommand> texts = textCommands(render(editor));
        assertEquals(3, texts.size());
        for (DrawCommand command : texts) {
            for (TextRun run : runs(command.richText())) {
                assertColor(COMMENT.color(), run.color());
            }
        }
    }

    @Test
    void documentTokenizer_tokenSpanningLines_isSplitPerLine() {
        CodeEditor editor = new CodeEditor("ab\ncd");
        editor.tokenizer(context -> List.of(new CodeToken(1, 4, KEYWORD)));
        List<DrawCommand> texts = textCommands(render(editor));
        assertEquals(2, texts.size());
        assertEquals("b", coloredText(texts.get(0).richText(), KEYWORD.color()));
        assertEquals("c", coloredText(texts.get(1).richText(), KEYWORD.color()));
    }

    @Test
    void lineCount_followsEditsWithoutScanning() {
        CodeEditor editor = new CodeEditor("a\nb");
        assertEquals(2, editor.lineCount());
        editor.cursorIndex(3);
        editor.insertText("\n\n");
        assertEquals(4, editor.lineCount());
    }

    @Test
    void xamlPreset_highlightsElementName() {
        CodeEditor editor = new CodeEditor("<Panel/>");
        editor.languagePreset(CodeLanguagePreset.XAML);
        List<DrawCommand> texts = textCommands(render(editor));
        assertEquals(1, texts.size());
        assertNotNull(coloredText(texts.get(0).richText(), CodeTheme.DARK.color(TokenKind.TAG)));
        assertEquals("Panel", coloredText(texts.get(0).richText(), CodeTheme.DARK.color(TokenKind.TAG)));
    }

    private static DrawList render(CodeEditor editor) {
        editor.measure(new LayoutContext(WIDTH, HEIGHT));
        editor.arrange(new MutableRect(0.0f, 0.0f, WIDTH, HEIGHT));
        DrawList list = new DrawList();
        editor.render(new DefaultRenderContext(list).backend(new TextAreaLineCacheTest.VariableWidthBackend()));
        return list;
    }

    private static List<DrawCommand> textCommands(DrawList list) {
        List<DrawCommand> result = new ArrayList<>();
        for (DrawCommand command : list.commands()) {
            if (command.type() != DrawCommandType.TEXT || command.richText() == null) continue;
            // Номера строк в gutter рисуются тем же типом команд; отличаем их по тексту из цифр.
            if (command.richText().plainText().matches("\\d+")) continue;
            result.add(command);
        }
        return result;
    }

    private static List<TextRun> runs(RichText text) {
        List<TextRun> runs = new ArrayList<>();
        for (RichTextSpan span : text.spans()) {
            if (span instanceof TextRun run) runs.add(run);
        }
        return runs;
    }

    private static String coloredText(RichText text, ColorView color) {
        StringBuilder builder = new StringBuilder();
        for (TextRun run : runs(text)) {
            if (sameColor(run.color(), color)) builder.append(run.text());
        }
        return builder.toString();
    }

    @Test
    void textColorChange_restylesCachedLines() {
        CodeEditor editor = new CodeEditor("key value");
        editor.tokenizer(new CountingTokenizer());
        render(editor);
        editor.textColor().set(0.2f, 0.3f, 0.4f, 1.0f);
        List<TextRun> runs = runs(textCommands(render(editor)).get(0).richText());
        assertColor(editor.textColor(), runs.get(1).color());
    }

    /** TextRun хранит снимок цвета, поэтому цвета сравниваются по значениям каналов. */
    private static boolean sameColor(ColorView a, ColorView b) {
        if (a == null || b == null) return a == b;
        return a.r() == b.r() && a.g() == b.g() && a.b() == b.b() && a.a() == b.a();
    }

    private static void assertColor(ColorView expected, ColorView actual) {
        assertTrue(sameColor(expected, actual), "expected " + expected + " but was " + actual);
    }

    /**
     * Строчный токенизатор: слово {@code key} в начале строки — ключевое слово, {@code /*} открывает
     * комментарий до конца документа. Считает вызовы.
     */
    private static final class CountingTokenizer implements CodeTokenizer, CodeLineTokenizer {
        int calls;

        @Override
        public List<CodeToken> tokenize(CodeTokenizationContext context) {
            return CodeLineTokenizer.tokenizeDocument(this, context.text());
        }

        @Override
        public int tokenizeLine(String line, int startState, TokenSink sink) {
            calls++;
            if (startState == 1) {
                sink.token(0, line.length(), COMMENT);
                return 1;
            }
            int comment = line.indexOf("/*");
            if (comment >= 0) {
                sink.token(comment, line.length(), COMMENT);
                return 1;
            }
            if (line.startsWith("key")) sink.token(0, 3, KEYWORD);
            return 0;
        }
    }
}
