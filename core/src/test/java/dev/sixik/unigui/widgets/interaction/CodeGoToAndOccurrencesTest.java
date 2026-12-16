package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.widget.Widget;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static dev.sixik.unigui.widgets.interaction.EditorInput.key;
import static dev.sixik.unigui.widgets.interaction.EditorInput.ready;
import static dev.sixik.unigui.widgets.interaction.EditorInput.render;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Переход к строке, подсветка вхождений слова и отметки на полосе прокрутки. */
class CodeGoToAndOccurrencesTest {
    private static String lines(int count) {
        StringBuilder text = new StringBuilder();
        for (int line = 1; line <= count; line++) text.append("line ").append(line).append(line < count ? "\n" : "");
        return text.toString();
    }

    private static TextField goToField(CodeEditor editor) {
        TextField field = find(editor, "code.goto.line");
        assertNotNull(field, "the go to bar is open");
        return field;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Widget> T find(Widget root, String id) {
        if (id.equals(root.id())) return (T) root;
        for (Widget child : root.children()) {
            T found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static CodeEditor atTop(String text) {
        CodeEditor editor = ready(new CodeEditor(text));
        editor.cursorIndex(0);
        render(editor);
        return editor;
    }

    private static int caretLine(CodeEditor editor) {
        return editor.editorModel().lines().lineOf(editor.cursorIndex()) + 1;
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "12; 12; 1",
            "12:5; 12; 5",
            " 7 , 2 ; 7; 2",
            "999; 50; 1",
            "+2; 5; 1",
            "-10; 1; 1",
            ":4; 3; 4"
    })
    void lineNumbersAreRead(String text, int line, int column) {
        assertArrayEquals(new int[]{line, column}, CodeGoToBar.parse(text, 3, 50));
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {"abc", "''", "3:0", "1.5"})
    void otherInputIsNotALine(String text) {
        assertNull(CodeGoToBar.parse(text, 3, 50));
    }

    @Test
    void ctrlGMovesTheCaret() {
        CodeEditor editor = atTop(lines(100));
        float top = editor.textIndexY(0);
        key(editor, KeyCodes.G, KeyModifiers.CONTROL);
        EditorInput.layout(editor);
        assertTrue(editor.goToLineOpened());
        assertTrue(editor.textIndexY(0) > top, "the bar does not cover the text");
        goToField(editor).text("70:3");
        assertTrue(editor.scrollY() > 0.0f, "typing shows the line");
        assertEquals(1, caretLine(editor), "but does not move the caret yet");
        editor.closeGoToLine(true);
        assertFalse(editor.goToLineOpened());
        assertEquals(70, caretLine(editor));
        assertEquals(editor.lineStartIndex(70) + 2, editor.cursorIndex());
        EditorInput.layout(editor);
        assertTrue(editor.children().isEmpty());
    }

    @Test
    void escapeGoesBack() {
        CodeEditor editor = atTop(lines(100));
        editor.openGoToLine();
        goToField(editor).text("80");
        assertTrue(editor.scrollY() > 0.0f);
        key(editor, KeyCodes.ESCAPE);
        assertFalse(editor.goToLineOpened());
        assertEquals(0.0f, editor.scrollY());
        assertEquals(1, caretLine(editor));
    }

    @Test
    void goingIntoAFoldOpensIt() {
        CodeEditor editor = ready(new CodeEditor("a\n  b\n  c\nd").language(CodeLanguages.PLAIN));
        editor.fold(1);
        editor.openGoToLine();
        goToField(editor).text("3");
        assertFalse(editor.folded(1));
        editor.closeGoToLine(true);
        assertEquals(3, caretLine(editor));
    }

    @Test
    void onlyOneBarAtATime() {
        CodeEditor editor = ready(new CodeEditor(lines(5)));
        editor.openGoToLine();
        editor.openSearch(false);
        assertFalse(editor.goToLineOpened());
        assertTrue(editor.searchOpened());
        editor.openGoToLine();
        assertFalse(editor.searchOpened());
        EditorInput.layout(editor);
        assertEquals(1, editor.children().size());
    }

    @Test
    void theWordUnderTheCaretIsCounted() {
        CodeEditor editor = ready(new CodeEditor("id x id y idx\n_id id"));
        editor.cursorIndex(1);
        assertEquals(3, editor.occurrenceCount(), "whole words only");
        editor.cursorIndex(9);
        assertEquals(0, editor.occurrenceCount(), "a word met once is not shown");
        editor.select(0, 2);
        assertEquals(3, editor.occurrenceCount(), "a selected whole word");
        editor.select(0, 1);
        assertEquals(0, editor.occurrenceCount(), "part of a word is not");
        editor.cursorIndex(2);
        assertEquals(3, editor.occurrenceCount(), "the caret right after the word");
        editor.highlightOccurrences(false);
        assertEquals(0, editor.occurrenceCount());
    }

    @Test
    void occurrencesFollowEdits() {
        CodeEditor editor = ready(new CodeEditor("buy buy"));
        editor.cursorIndex(1);
        assertEquals(2, editor.occurrenceCount());
        editor.cursorIndex(7);
        EditorInput.type(editor, "s");
        editor.cursorIndex(1);
        assertEquals(0, editor.occurrenceCount());
    }

    @Test
    void marksAreDrawnForALongText() {
        String text = "  <Button id=\"buy\" text=\"Buy\"/>\n".repeat(10_000);
        CodeEditor editor = ready(new CodeEditor(text));
        editor.cursorIndex(15);
        int before = render(editor).size();
        editor.searchQuery(CodeSearchQuery.of("Buy")).openSearch(false);
        long started = System.nanoTime();
        int withMarks = render(editor).size();
        assertTrue(System.nanoTime() - started < 1_000_000_000L);
        assertTrue(withMarks > before, before + " -> " + withMarks);
        assertTrue(withMarks < before + 400, "marks are merged by pixel: " + withMarks);
    }
}
