package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static dev.sixik.unigui.widgets.interaction.EditorInput.key;
import static dev.sixik.unigui.widgets.interaction.EditorInput.ready;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Поиск и замена в тексте редактора. */
class CodeEditorSearchTest {
    private static CodeEditor editor(String text, CodeSearchQuery query) {
        CodeEditor editor = ready(new CodeEditor(text));
        editor.cursorIndex(0);
        return editor.searchQuery(query);
    }

    private static CodeSearchQuery regex(String text) {
        return new CodeSearchQuery(text, false, false, true);
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "buy; false; false; false; 4",
            "buy; true; false; false; 2",
            "buy; false; true; false; 2",
            "b.y; false; false; false; 0",
            "b.y$; false; false; true; 1",
            "x*; false; false; true; 0",
            "КНОПКА; false; false; false; 1"
    })
    void optionsChangeWhatIsFound(String text, boolean matchCase, boolean wholeWord, boolean regex, int count) {
        CodeEditor editor = editor("buy Buyer\nrebuy кнопка\nBUY", new CodeSearchQuery(text, matchCase, wholeWord, regex));
        assertEquals(count, editor.matchCount());
    }

    @Test
    void stepsGoAroundTheText() {
        CodeEditor editor = editor("a-a-a", CodeSearchQuery.of("a"));
        int[] expected = {0, 2, 4, 0};
        for (int start : expected) {
            editor.findNext();
            assertEquals(start, editor.selectionStart());
            assertEquals("a", editor.selectedText());
        }
        editor.findPrevious();
        assertEquals(4, editor.selectionStart());
        editor.findPrevious();
        assertEquals(2, editor.selectionStart());
    }

    @Test
    void previousStartsFromTheCaret() {
        CodeEditor editor = editor("a-a-a", CodeSearchQuery.of("a"));
        editor.cursorIndex(3);
        editor.findPrevious();
        assertEquals(2, editor.selectionStart());
    }

    @Test
    void typingRefinesTheSamePlace() {
        CodeEditor editor = editor("ab abc abcd", CodeSearchQuery.EMPTY);
        editor.openSearch(false);
        editor.searchTyped(CodeSearchQuery.of("ab"));
        assertEquals(0, editor.selectionStart());
        editor.searchTyped(CodeSearchQuery.of("abc"));
        assertEquals(3, editor.selectionStart());
        editor.searchTyped(CodeSearchQuery.of("ab"));
        assertEquals(0, editor.selectionStart());
    }

    @Test
    void replaceGoesOneByOneAndSkipsItsOwnText() {
        CodeEditor editor = editor("a a", CodeSearchQuery.of("a"));
        assertFalse(editor.replaceCurrent("aa"), "the first press only shows the match");
        assertTrue(editor.replaceCurrent("aa"));
        assertEquals("aa a", editor.text());
        assertEquals(3, editor.selectionStart());
        assertTrue(editor.replaceCurrent("b"));
        assertEquals("aa b", editor.text());
    }

    @Test
    void replaceAllIsOneUndoStepAndKeepsTheCaret() {
        CodeEditor editor = editor("a-a-|-a", CodeSearchQuery.of("a"));
        editor.cursorIndex(4);
        assertEquals(3, editor.replaceAll("long"));
        assertEquals("long-long-|-long", editor.text());
        assertEquals(10, editor.cursorIndex());
        editor.undo();
        assertEquals("a-a-|-a", editor.text());
        assertEquals(0, editor.searchQuery(CodeSearchQuery.of("zzz")).replaceAll("x"));
    }

    @Test
    void groupsWorkOnlyInExpressions() {
        CodeEditor editor = editor("x=1\ny=2", regex("(\\w)=(?<value>\\d)"));
        editor.replaceAll("${value}:$1\\n");
        assertEquals("1:x\n\n2:y\n", editor.text());

        editor = editor("x x", CodeSearchQuery.of("x"));
        editor.replaceAll("$1\\n");
        assertEquals("$1\\n $1\\n", editor.text());
    }

    @Test
    void oneReplacementSeesTheTextAround() {
        CodeEditor editor = editor("id=a name=a", regex("(?<=name=)a"));
        editor.findNext();
        assertTrue(editor.replaceCurrent("b"));
        assertEquals("id=a name=b", editor.text());
    }

    @Test
    void wrongExpressionsAreExplained() {
        CodeEditor editor = editor("abc", regex("("));
        assertEquals("Bad expression", editor.searchProblem());
        editor.findNext();
        assertEquals(0, editor.replaceAll("x"));

        editor.searchQuery(regex("b"));
        assertEquals("", editor.searchProblem());
        assertEquals(0, editor.replaceAll("$1"));
        assertEquals("No such group", editor.searchProblem());
        assertEquals("abc", editor.text());
    }

    @Test
    void anEndlessExpressionStops() {
        CodeEditor editor = editor("a".repeat(60) + "b", regex("(a|aa)+\\1$"));
        assertEquals(0, editor.matchCount());
        assertEquals("Too slow", editor.searchProblem());
    }

    @Test
    void theBarTakesTheSelectionAndEscapeClosesIt() {
        CodeEditor editor = editor("one two one", CodeSearchQuery.EMPTY);
        editor.select(8, 11);
        float top = editor.textIndexY(0);
        key(editor, KeyCodes.F, KeyModifiers.CONTROL);
        EditorInput.layout(editor);
        assertTrue(editor.searchOpened());
        assertEquals("one", editor.searchQuery().text());
        assertEquals(2, editor.matchCount());
        assertEquals(8, editor.selectionStart(), "the selected text is the current match");
        assertTrue(editor.textIndexY(0) > top, "the bar does not cover the text");
        key(editor, KeyCodes.F3);
        assertEquals(0, editor.selectionStart());
        key(editor, KeyCodes.ESCAPE);
        assertFalse(editor.searchOpened());
        EditorInput.layout(editor);
        assertEquals(top, editor.textIndexY(0));
        assertTrue(editor.children().isEmpty());
    }

    @Test
    void readOnlyTextIsOnlySearched() {
        CodeEditor editor = editor("a a", CodeSearchQuery.of("a")).readOnly(true);
        editor.openSearch(true);
        assertEquals(2, editor.matchCount());
        assertEquals(0, editor.replaceAll("b"));
        assertFalse(editor.replaceCurrent("b"));
        assertEquals("a a", editor.text());
    }

    @Test
    void aLongTextIsSearchedQuickly() {
        String line = "  <Button id=\"buy\" text=\"Buy now\"/>\n";
        CodeEditor editor = editor(line.repeat(10_000), CodeSearchQuery.of("buy"));
        long start = System.nanoTime();
        assertEquals(20_000, editor.matchCount());
        assertEquals(20_000, editor.replaceAll("sell"));
        assertTrue(System.nanoTime() - start < 2_000_000_000L);
        assertTrue(editor.text().startsWith("  <Button id=\"sell\" text=\"sell now\"/>"));
    }
}
