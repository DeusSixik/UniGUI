package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;

import static dev.sixik.unigui.widgets.interaction.EditorInput.click;
import static dev.sixik.unigui.widgets.interaction.EditorInput.key;
import static dev.sixik.unigui.widgets.interaction.EditorInput.ready;
import static dev.sixik.unigui.widgets.interaction.EditorInput.render;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сворачивание блоков: правила языков и поведение редактора со спрятанными строками. */
class CodeFoldingTest {
    private static final String XAML = String.join("\n",
            "<VBox id=\"root\">",
            "  <!-- one",
            "       two -->",
            "  <HBox>",
            "    <Label text=\"a\"/>",
            "    <Button",
            "       text=\"b\"/>",
            "  </HBox>",
            "  <Label text=\"x\">text</Label>",
            "</VBox>");

    private static List<CodeFold> sorted(List<CodeFold> folds) {
        return folds.stream().sorted(Comparator.comparingInt(CodeFold::startLine)).toList();
    }

    private static CodeEditor xaml() {
        CodeEditor editor = ready(new CodeEditor(XAML).language(CodeLanguages.XAML));
        editor.cursorIndex(0);
        return editor;
    }

    private static int start(CodeEditor editor, int line) {
        return editor.lineStartIndex(line);
    }

    private static int end(CodeEditor editor, int line) {
        return editor.lineEndIndex(line);
    }

    private static int caretLine(CodeEditor editor) {
        return editor.editorModel().lines().lineOf(editor.cursorIndex()) + 1;
    }

    @Test
    void tagsFoldElementsCommentsAndLongTags() {
        assertEquals(List.of(new CodeFold(1, 9), new CodeFold(2, 3), new CodeFold(4, 7), new CodeFold(6, 7)),
                sorted(FoldingProvider.TAGS.folds(XAML)));
        assertEquals(List.of(), FoldingProvider.TAGS.folds("<a x=\"<b>\"></a>\n<c/>\n</d>"));
    }

    @Test
    void bracketsSkipStringsAndComments() {
        String json = String.join("\n",
                "{",
                "  \"a\": [1,",
                "    2],",
                "  \"b\": {",
                "    \"c\": \"}\" // }",
                "  }",
                "}");
        assertEquals(List.of(new CodeFold(1, 6), new CodeFold(2, 3), new CodeFold(4, 5)),
                sorted(FoldingProvider.BRACKETS.folds(json)));
    }

    @Test
    void indentationFoldsDeeperLines() {
        String text = "a\n  b\n    c\n\n  d\ne\n";
        assertEquals(List.of(new CodeFold(1, 5), new CodeFold(2, 3)), sorted(FoldingProvider.INDENT.folds(text)));
    }

    @Test
    void foldedLinesLeaveTheScreen() {
        CodeEditor editor = xaml();
        float below = editor.textIndexY(start(editor, 8));
        editor.fold(4);
        assertTrue(editor.folded(4));
        for (int line = 5; line <= 7; line++) assertTrue(editor.isLineHidden(line), "line " + line);
        assertFalse(editor.isLineHidden(8));
        assertEquals(7, editor.rowCount());
        assertEquals(editor.textIndexY(start(editor, 4)) + editor.effectiveLineHeight(), editor.textIndexY(start(editor, 8)));
        assertTrue(editor.textIndexY(start(editor, 8)) < below);
        render(editor);
        editor.unfold(4);
        assertEquals(below, editor.textIndexY(start(editor, 8)));
    }

    @Test
    void arrowsGoAroundTheFold() {
        CodeEditor editor = xaml().fold(4);
        editor.cursorIndex(start(editor, 4));
        key(editor, KeyCodes.DOWN);
        assertEquals(8, caretLine(editor));
        key(editor, KeyCodes.UP);
        assertEquals(4, caretLine(editor));

        editor.cursorIndex(end(editor, 4));
        key(editor, KeyCodes.RIGHT);
        assertEquals(start(editor, 8), editor.cursorIndex());
        key(editor, KeyCodes.LEFT);
        assertEquals(end(editor, 4), editor.cursorIndex());
        key(editor, KeyCodes.RIGHT, KeyModifiers.SHIFT);
        assertEquals(start(editor, 8), editor.cursorIndex());
        assertTrue(editor.selectedText().contains("<Button"), "the selection takes the hidden lines");
        assertTrue(editor.folded(4));
    }

    @Test
    void reachingHiddenTextUnfolds() {
        CodeEditor editor = xaml().fold(4);
        editor.searchQuery(CodeSearchQuery.of("Button"));
        editor.findNext();
        render(editor);
        assertFalse(editor.folded(4));
        assertEquals("Button", editor.selectedText());

        editor.fold(4).fold(1);
        editor.scrollToLine(6);
        assertFalse(editor.folded(1));
        assertFalse(editor.folded(4));
    }

    @Test
    void foldingMovesTheCaretOut() {
        CodeEditor editor = xaml();
        editor.cursorIndex(start(editor, 6) + 3);
        editor.foldAll();
        assertEquals(end(editor, 1), editor.cursorIndex());
        assertEquals(List.of(1, 2, 4, 6), editor.foldedLines());
        assertEquals(1, editor.rowCount() - 1);
        editor.unfoldAll();
        assertEquals(10, editor.rowCount());
    }

    @Test
    void shortcutsFoldTheBlockAroundTheCaret() {
        CodeEditor editor = xaml();
        editor.cursorIndex(start(editor, 5));
        int fold = KeyModifiers.CONTROL | KeyModifiers.SHIFT;
        key(editor, KeyCodes.LEFT_BRACKET, fold);
        assertEquals(List.of(4), editor.foldedLines());
        assertEquals(4, caretLine(editor));
        key(editor, KeyCodes.LEFT_BRACKET, fold);
        assertEquals(List.of(1, 4), editor.foldedLines());
        key(editor, KeyCodes.RIGHT_BRACKET, fold);
        assertEquals(List.of(4), editor.foldedLines());
        key(editor, KeyCodes.RIGHT_BRACKET, KeyModifiers.CONTROL | KeyModifiers.ALT);
        assertEquals(List.of(), editor.foldedLines());
    }

    @Test
    void editsKeepFoldsInPlace() {
        CodeEditor editor = xaml().fold(4);
        editor.cursorIndex(end(editor, 1));
        key(editor, KeyCodes.ENTER);
        assertEquals(List.of(5), editor.foldedLines());
        editor.undo();
        assertEquals(List.of(4), editor.foldedLines());

        editor.cursorIndex(end(editor, 4) - 1);
        EditorInput.type(editor, " id=\"row\"");
        assertEquals(List.of(4), editor.foldedLines(), "typing on the first line keeps the fold");

        editor.text("<!-- new -->\n" + editor.text().replace("text=\"a\"", "text=\"A\""));
        assertEquals(List.of(5), editor.foldedLines(), "a whole new text keeps the fold where it moved");

        editor.searchQuery(CodeSearchQuery.of("Label"));
        editor.replaceAll("Text");
        assertEquals(List.of(5), editor.foldedLines());
    }

    @Test
    void deletingTheBlockDropsItsFold() {
        CodeEditor editor = xaml().fold(4);
        editor.select(start(editor, 4), start(editor, 9));
        key(editor, KeyCodes.DELETE);
        assertEquals(List.of(), editor.foldedLines());
        assertEquals(editor.lineCount(), editor.rowCount());
        render(editor);
    }

    @Test
    void arrowAndDotsAreClickable() {
        CodeEditor editor = xaml();
        float y = editor.textIndexY(start(editor, 4)) + editor.effectiveLineHeight() * 0.5f;
        float arrow = editor.leftTextPadding() - 6.0f - 4.0f;
        click(editor, arrow, y);
        assertTrue(editor.folded(4));
        assertEquals(0, editor.cursorIndex(), "the arrow does not move the caret");
        click(editor, editor.textIndexX(end(editor, 4)) + 8.0f, y);
        assertFalse(editor.folded(4));
    }

    @Test
    void withoutRulesThereIsNoArrowColumn() {
        CodeEditor editor = xaml();
        float x = editor.textIndexX(0);
        editor.foldingProvider(FoldingProvider.NONE);
        EditorInput.layout(editor);
        assertEquals(x - 10.0f, editor.textIndexX(0));
        assertEquals(List.of(), editor.folds());
    }

    @Test
    void aLongTextFoldsQuickly() {
        String block = "  <HBox>\n    <Label text=\"a\"/>\n  </HBox>\n";
        CodeEditor editor = ready(new CodeEditor("<VBox>\n" + block.repeat(5_000) + "</VBox>").language(CodeLanguages.XAML));
        long started = System.nanoTime();
        editor.foldAll();
        assertEquals(5_001, editor.folds().size());
        editor.unfold(1);
        assertEquals(1 + 2 * 5_000 + 1, editor.rowCount(), "inner blocks stay folded");
        render(editor);
        assertTrue(System.nanoTime() - started < 1_000_000_000L);
    }
}
