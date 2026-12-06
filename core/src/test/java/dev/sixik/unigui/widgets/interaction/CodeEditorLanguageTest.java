package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.RichTextSpan;
import dev.sixik.unigui.api.text.TextRun;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CodeEditorLanguageTest {
    /** Тиков по 1/60 с до срабатывания задержки 300 мс с запасом на округление. */
    private static final int TICKS_PAST_DELAY = 20;
    private static final int TICKS_BEFORE_DELAY = 15;

    private static void ticks(CodeEditor editor, int count) {
        for (int i = 0; i < count; i++) editor.tick(null);
    }

    private static String colored(CodeEditor editor, ColorView color) {
        EditorInput.layout(editor);
        DrawList list = EditorInput.render(editor);
        StringBuilder builder = new StringBuilder();
        for (DrawCommand command : list.commands()) {
            if (command.type() != DrawCommandType.TEXT || command.richText() == null) continue;
            RichText text = command.richText();
            if (text.plainText().matches("\\d+")) continue; // номера строк
            for (RichTextSpan span : text.spans()) {
                // Строка без подсветки рисуется одним фрагментом без своего цвета: её цвет задаёт заливка.
                ColorView runColor = span instanceof TextRun run && run.color() != null ? run.color() : editor.textColor();
                if (span instanceof TextRun run && same(runColor, color)) builder.append(run.text());
            }
        }
        return builder.toString();
    }

    private static boolean same(ColorView a, ColorView b) {
        return a.r() == b.r() && a.g() == b.g() && a.b() == b.b() && a.a() == b.a();
    }

    // ------------------------------------------------------------------ язык

    @Test
    void language_installsTokenizerRulesAndValidator() {
        CodeEditor editor = new CodeEditor("{}");
        editor.language(CodeLanguages.JSON);
        assertSame(CodeLanguages.JSON, editor.language());
        assertEquals("json", editor.languageId());
        assertEquals("//", editor.editingRules().lineComment());
        assertSame(CodeLanguages.JSON.tokenizer(), editor.tokenizer());
        editor.language(null);
        assertSame(CodeLanguages.PLAIN, editor.language());
        assertSame(CodeValidator.NONE, editor.validator());
    }

    @Test
    void languageName_resolvesRegisteredLanguage() {
        CodeEditor editor = new CodeEditor("");
        editor.languageName("XAML");
        assertSame(CodeLanguages.XAML, editor.language());
        assertEquals("xaml", editor.languageName());
        editor.languageName("unknown");
        assertSame(CodeLanguages.PLAIN, editor.language());
    }

    @Test
    void preset_mapsToRegisteredLanguages() {
        CodeEditor editor = new CodeEditor("");
        editor.languagePreset(CodeLanguagePreset.XAML);
        assertSame(CodeLanguages.XAML, editor.language());
        editor.languagePreset(CodeLanguagePreset.NONE);
        assertSame(CodeLanguages.PLAIN, editor.language());
        assertEquals("", editor.languageId(), "NONE keeps the historical empty id");
        assertSame(CodeTokenizer.NONE, editor.tokenizer());
    }

    @Test
    void lineTokenizerOnlyLanguage_isWrappedForDocumentTokenizing() {
        CodeLanguage language = new CodeLanguage() {
            @Override
            public String id() {
                return "words-only";
            }

            @Override
            public CodeLineTokenizer tokenizer() {
                return (line, state, sink) -> {
                    if (!line.isEmpty()) sink.token(0, 1, TokenStyle.KEYWORD);
                    return state;
                };
            }
        };
        CodeEditor editor = new CodeEditor("ab\ncd");
        editor.language(language);
        assertEquals(2, editor.tokenizer().tokenize(new CodeTokenizationContext("ab\ncd", "")).size());
        assertEquals("ac", colored(editor, CodeTheme.DARK.color(TokenKind.KEYWORD)));
    }

    // ------------------------------------------------------------------ тема

    @Test
    void codeTheme_changesColorsWithoutTouchingTokenizer() {
        CodeEditor editor = new CodeEditor("{\"key\": 1}");
        editor.language(CodeLanguages.JSON);
        assertEquals("\"key\"", colored(editor, CodeTheme.DARK.color(TokenKind.PROPERTY)));
        ColorView red = MutableColor.rgba(1.0f, 0.0f, 0.0f, 1.0f);
        CodeLineTokenizer tokenizer = CodeLanguages.JSON.tokenizer();
        editor.codeTheme(CodeTheme.DARK.with(TokenKind.PROPERTY, red));
        assertEquals("\"key\"", colored(editor, red), "cached lines are restyled with the new theme");
        assertSame(tokenizer, editor.tokenizer());
        editor.codeTheme(null);
        assertEquals("\"key\"", colored(editor, CodeTheme.DARK.color(TokenKind.PROPERTY)));
    }

    @Test
    void styleKey_overridesTokenColor() {
        CodeEditor editor = new CodeEditor("<Panel/>");
        editor.language(CodeLanguages.XAML);
        editor.style("code.token.tag: #FF0000");
        assertEquals("Panel", colored(editor, MutableColor.rgba(1.0f, 0.0f, 0.0f, 1.0f)));
    }

    @Test
    void explicitTokenColor_winsOverTheme() {
        ColorView green = MutableColor.rgba(0.0f, 1.0f, 0.0f, 1.0f);
        CodeEditor editor = new CodeEditor("abc");
        assertTrue(same(green, editor.tokenColor(new TokenStyle(TokenKind.KEYWORD, green))));
        assertTrue(same(editor.textColor(), editor.tokenColor(TokenStyle.of("unknown-kind"))));
        assertTrue(same(editor.textColor(), editor.tokenColor(TokenStyle.NONE)));
    }

    @Test
    void failingTokenizer_drawsPlainLineInsteadOfFailingFrame() {
        CodeEditor editor = new CodeEditor("boom");
        editor.tokenizer(new LineTokenizerAdapter((line, state, sink) -> {
            throw new IllegalStateException("broken tokenizer");
        }));
        assertEquals("boom", colored(editor, editor.textColor()));
    }

    // ------------------------------------------------------------------ автопроверка

    @Test
    void autoValidation_runsAfterPause_andFollowsEdits() {
        CodeEditor editor = new CodeEditor("{\"a\": 1,}");
        editor.language(CodeLanguages.JSON);
        ticks(editor, TICKS_BEFORE_DELAY);
        assertTrue(editor.diagnostics().isEmpty(), "not before the delay");
        ticks(editor, TICKS_PAST_DELAY - TICKS_BEFORE_DELAY);
        assertEquals(1, editor.diagnostics().size());
        assertEquals(editor.editorModel().version(), editor.validatedVersion());

        editor.cursorIndex(editor.text().indexOf(",}"));
        editor.delete();
        ticks(editor, TICKS_BEFORE_DELAY);
        assertEquals(1, editor.diagnostics().size(), "old result stays during typing");
        ticks(editor, TICKS_PAST_DELAY);
        assertTrue(editor.diagnostics().isEmpty(), "fixed text clears the error by itself");
    }

    @Test
    void autoValidation_disabled_keepsManualDiagnostics() {
        CodeEditor editor = new CodeEditor("[1 2]");
        editor.autoValidate(false);
        editor.language(CodeLanguages.JSON);
        ticks(editor, TICKS_PAST_DELAY);
        assertTrue(editor.diagnostics().isEmpty());
        assertEquals(1, editor.validateCode().size());
    }

    @Test
    void backgroundValidation_staleResultIsDiscarded() {
        Queue<Runnable> queue = new ArrayDeque<>();
        CodeEditor editor = new CodeEditor("[1 2]");
        editor.validationExecutor(queue::add);
        editor.language(CodeLanguages.JSON);
        ticks(editor, TICKS_PAST_DELAY);
        assertEquals(1, queue.size(), "validation went to the executor");
        editor.cursorIndex(2);
        editor.insertText(",");                  // теперь "[1, 2]": прежний результат устарел
        queue.poll().run();
        editor.tick(null);
        assertTrue(editor.diagnostics().isEmpty(), "a result for an older version is dropped");
        assertEquals(-1L, editor.validatedVersion());

        ticks(editor, TICKS_PAST_DELAY);
        queue.poll().run();
        editor.tick(null);
        assertTrue(editor.diagnostics().isEmpty());
        assertEquals(editor.editorModel().version(), editor.validatedVersion());
    }

    @Test
    void failingValidator_reportsNothingAndKeepsEditorWorking() {
        CodeEditor editor = new CodeEditor("x");
        editor.validator(context -> {
            throw new IllegalStateException("broken validator");
        });
        ticks(editor, TICKS_PAST_DELAY);
        assertTrue(editor.diagnostics().isEmpty());
    }

    @Test
    void edit_shiftsDiagnosticsBelowIt_untilRevalidation() {
        CodeEditor editor = new CodeEditor("a\nb\nc");
        editor.autoValidate(false);
        editor.diagnostic(CodeEditor.Severity.ERROR, 3, 1, "at c");
        editor.diagnostic(CodeEditor.Severity.WARNING, 1, 1, "at a");
        editor.cursorIndex(2);
        editor.insertText("new\n");
        assertEquals(4, editor.diagnostics().get(0).line(), "line below the edit moves down");
        assertEquals(1, editor.diagnostics().get(1).line(), "line above stays");
        editor.select(0, 2);
        editor.delete();
        assertEquals(3, editor.diagnostics().get(0).line());
    }

    @Test
    void xmlCodeEditor_validatesAgainstSchemaAutomatically() {
        XmlCodeEditor editor = new XmlCodeEditor("<VBox><Label text=\"ok\"/></VBox>");
        ticks(editor, TICKS_PAST_DELAY);
        assertTrue(editor.diagnostics().isEmpty(), editor.diagnostics()::toString);
        editor.text("<VBox><NoSuchWidget/></VBox>");
        ticks(editor, TICKS_PAST_DELAY);
        assertFalse(editor.diagnostics().isEmpty());
        assertSame(editor.schemaValidator(), editor.validator());
    }
}
