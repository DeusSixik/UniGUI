package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.DrawList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static dev.sixik.unigui.widgets.interaction.EditorInput.key;
import static dev.sixik.unigui.widgets.interaction.EditorInput.ready;
import static dev.sixik.unigui.widgets.interaction.EditorInput.type;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CodeEditorEditingTest {
    private static final int CTRL = KeyModifiers.CONTROL;
    private static final int SHIFT = KeyModifiers.SHIFT;
    private static final int ALT = KeyModifiers.ALT;
    private static final CodeEditingRules SLASH_COMMENTS =
            new CodeEditingRules("//", "/*", "*/", "()[]{}", "()[]{}\"\"", CodeEditingRules.IndentRule.NONE);

    /** {@code |} в строках обозначает каретку. */
    private static CodeEditor editor(String textWithCaret) {
        int caret = textWithCaret.indexOf('|');
        CodeEditor editor = ready(new CodeEditor(textWithCaret.replace("|", "")));
        editor.tabInputMode(CodeEditor.TabInputMode.INSERT_SPACES);
        editor.cursorIndex(caret);
        return editor;
    }

    private static String withCaret(CodeEditor editor) {
        return new StringBuilder(editor.text()).insert(editor.cursorIndex(), '|').toString();
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "'    a|'; '    a\n    |'",
            "'  f() {|'; '  f() {\n      |'",
            "'f(|)'; 'f(\n    |\n)'",
            "'a |  b'; 'a \n|b'"
    })
    void enter_autoIndents(String before, String after) {
        CodeEditor editor = editor(before.replace("\\n", "\n"));
        key(editor, KeyCodes.ENTER);
        assertEquals(after.replace("\\n", "\n"), withCaret(editor));
    }

    @Test
    void enter_betweenXamlTags_splitsAndIndents() {
        CodeEditor editor = editor("  <A>|</A>");
        editor.editingRules(CodeEditingRules.XAML);
        key(editor, KeyCodes.ENTER);
        assertEquals("  <A>\n      |\n  </A>", withCaret(editor));
    }

    @Test
    void enter_afterSelfClosingTag_keepsIndent() {
        CodeEditor editor = editor("  <A/>|");
        editor.editingRules(CodeEditingRules.XAML);
        key(editor, KeyCodes.ENTER);
        assertEquals("  <A/>\n  |", withCaret(editor));
    }

    @Test
    void enter_autoIndent_isOneUndoStep() {
        CodeEditor editor = editor("f(|)");
        key(editor, KeyCodes.ENTER);
        key(editor, KeyCodes.Z, CTRL);
        assertEquals("f(|)", withCaret(editor));
    }

    @Test
    void openingBracket_closesAutomatically_andCloserIsSteppedOver() {
        CodeEditor editor = editor("|");
        type(editor, "(");
        assertEquals("(|)", withCaret(editor));
        type(editor, "x)");
        assertEquals("(x)|", withCaret(editor));
    }

    @Test
    void backspace_betweenEmptyPair_removesBoth() {
        CodeEditor editor = editor("a|");
        type(editor, "[");
        key(editor, KeyCodes.BACKSPACE);
        assertEquals("a|", withCaret(editor));
    }

    @Test
    void openingBracket_beforeWord_doesNotClose() {
        CodeEditor editor = editor("|word");
        type(editor, "(");
        assertEquals("(|word", withCaret(editor));
    }

    @Test
    void quote_afterLetter_doesNotClose() {
        CodeEditor editor = editor("don|");
        editor.editingRules(CodeEditingRules.XAML);
        type(editor, "'");
        assertEquals("don'|", withCaret(editor));
    }

    @Test
    void openingBracket_withSelection_wrapsIt() {
        CodeEditor editor = editor("a value b");
        editor.select(2, 7);
        type(editor, "{");
        assertEquals("a {value} b", editor.text());
        assertEquals("value", editor.selectedText());
    }

    @Test
    void typingWithAutoClose_undoneTogether() {
        CodeEditor editor = editor("|");
        type(editor, "(ab");
        key(editor, KeyCodes.Z, CTRL);
        assertEquals("|", withCaret(editor));
    }

    @Test
    void tab_onMultiLineSelection_indentsLines_andShiftTabOutdents() {
        CodeEditor editor = editor("a\nb\n\nc");
        editor.select(0, 6);
        key(editor, KeyCodes.TAB);
        assertEquals("    a\n    b\n\n    c", editor.text());
        key(editor, KeyCodes.TAB, SHIFT);
        assertEquals("a\nb\n\nc", editor.text());
    }

    @Test
    void tab_hasTheWidthOfItsSpaces() {
        CodeEditor editor = ready(new CodeEditor("\tx\n    x\n  x"));
        float tab = editor.textIndexX(1);
        assertTrue(tab > editor.textIndexX(0));
        assertEquals(editor.textIndexX(7), tab, 0.01f);
        editor.tabSize(2);
        assertEquals(editor.textIndexX(11), editor.textIndexX(1), 0.01f);
    }

    @Test
    void shiftTab_withoutSelection_outdentsCurrentLine_keepingCaretColumn() {
        CodeEditor editor = editor("      x|y");
        key(editor, KeyCodes.TAB, SHIFT);
        assertEquals("  x|y", withCaret(editor));
    }

    @Test
    void ctrlShiftD_duplicatesLine_andMovesCaretToCopy() {
        CodeEditor editor = editor("one\nt|wo\nthree");
        key(editor, KeyCodes.D, CTRL | SHIFT);
        assertEquals("one\ntwo\nt|wo\nthree", withCaret(editor));
        key(editor, KeyCodes.Z, CTRL);
        assertEquals("one\nt|wo\nthree", withCaret(editor));
    }

    @Test
    void altArrows_moveLines_keepingCaretColumn() {
        CodeEditor editor = editor("one\nt|wo\nthree");
        key(editor, KeyCodes.UP, ALT);
        assertEquals("t|wo\none\nthree", withCaret(editor));
        key(editor, KeyCodes.UP, ALT);
        assertEquals("t|wo\none\nthree", withCaret(editor), "first line cannot move up");
        key(editor, KeyCodes.DOWN, ALT);
        key(editor, KeyCodes.DOWN, ALT);
        assertEquals("one\nthree\nt|wo", withCaret(editor));
    }

    @Test
    void altDown_movesSelectedBlock() {
        CodeEditor editor = editor("a\nb\nc\nd");
        editor.select(0, 3);
        key(editor, KeyCodes.DOWN, ALT);
        assertEquals("c\na\nb\nd", editor.text());
        assertEquals("a\nb", editor.selectedText());
    }

    @Test
    void ctrlSlash_lineComment_togglesAtMinimalIndent() {
        CodeEditor editor = editor("    a\n  b|\n\n  c");
        editor.editingRules(SLASH_COMMENTS);
        editor.select(0, editor.text().length());
        key(editor, KeyCodes.SLASH, CTRL);
        assertEquals("  //   a\n  // b\n\n  // c", editor.text());
        key(editor, KeyCodes.SLASH, CTRL);
        assertEquals("    a\n  b\n\n  c", editor.text());
    }

    @Test
    void ctrlSlash_xaml_wrapsLinesInBlockComments_andUnwraps() {
        CodeEditor editor = editor("  <A/>|");
        editor.editingRules(CodeEditingRules.XAML);
        key(editor, KeyCodes.SLASH, CTRL);
        assertEquals("  <!-- <A/> -->", editor.text());
        assertEquals("  <!-- <A/>| -->", withCaret(editor));
        key(editor, KeyCodes.SLASH, CTRL);
        assertEquals("  <A/>|", withCaret(editor));
    }

    @Test
    void matchingBracket_findsPairAroundCaret() {
        CodeEditor editor = editor("f(a[1], (b))|");
        assertArrayEquals(new int[]{11, 1}, editor.matchingBracket());
        editor.cursorIndex(3);
        assertArrayEquals(new int[]{3, 5}, editor.matchingBracket());
        editor.cursorIndex(0);
        assertNull(editor.matchingBracket());
    }

    @Test
    void render_focusedEditor_drawsCurrentLineAndBracketMatch() {
        CodeEditor editor = editor("f(x)|");
        DrawList list = EditorInput.render(editor);
        long strokes = list.commands().stream().filter(CodeEditorEditingTest::isBracketStroke).count();
        assertEquals(2, strokes, "both brackets are outlined");
        assertTrue(list.commands().stream().anyMatch(command -> command.paint() != null
                && command.paint().color() != null
                && command.paint().color().a() == editor.currentLineColor().a()));
    }

    private static boolean isBracketStroke(DrawCommand command) {
        return command.paint() != null && command.paint().strokeWidth() > 0.0f
                && command.paint().color() != null && command.paint().color().a() == 0.55f;
    }
}
