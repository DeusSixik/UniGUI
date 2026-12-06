package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.editor.KeyBinding;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import org.junit.jupiter.api.Test;

import static dev.sixik.unigui.widgets.interaction.EditorInput.click;
import static dev.sixik.unigui.widgets.interaction.EditorInput.key;
import static dev.sixik.unigui.widgets.interaction.EditorInput.move;
import static dev.sixik.unigui.widgets.interaction.EditorInput.pointAt;
import static dev.sixik.unigui.widgets.interaction.EditorInput.press;
import static dev.sixik.unigui.widgets.interaction.EditorInput.ready;
import static dev.sixik.unigui.widgets.interaction.EditorInput.type;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextAreaEditingTest {
    private static final int CTRL = KeyModifiers.CONTROL;
    private static final int SHIFT = KeyModifiers.SHIFT;

    @Test
    void ctrlZ_typedWord_undoneInOneStep_andCtrlYRedoes() {
        TextArea area = ready(new TextArea("x"));
        area.cursorIndex(1);
        type(area, "hello");
        key(area, KeyCodes.Z, CTRL);
        assertEquals("x", area.text());
        assertEquals(1, area.cursorIndex());
        key(area, KeyCodes.Y, CTRL);
        assertEquals("xhello", area.text());
        assertEquals(6, area.cursorIndex());
    }

    @Test
    void undo_restoresReplacedSelection() {
        TextArea area = ready(new TextArea("one two"));
        area.select(4, 7);
        type(area, "X");
        assertEquals("one X", area.text());
        key(area, KeyCodes.Z, CTRL);
        assertEquals("one two", area.text());
        assertEquals(4, area.selectionStart());
        assertEquals(7, area.selectionEnd());
    }

    @Test
    void ctrlShiftZ_redoes() {
        TextArea area = ready(new TextArea(""));
        type(area, "a");
        key(area, KeyCodes.Z, CTRL);
        key(area, KeyCodes.Z, CTRL | SHIFT);
        assertEquals("a", area.text());
    }

    @Test
    void enterAndBackspace_areSeparateSteps() {
        TextArea area = ready(new TextArea(""));
        type(area, "ab");
        key(area, KeyCodes.ENTER);
        type(area, "c");
        key(area, KeyCodes.BACKSPACE);
        key(area, KeyCodes.Z, CTRL);
        assertEquals("ab\nc", area.text());
        key(area, KeyCodes.Z, CTRL);
        assertEquals("ab\n", area.text());
        key(area, KeyCodes.Z, CTRL);
        assertEquals("ab", area.text());
    }

    @Test
    void programmaticText_clearsHistory() {
        TextArea area = ready(new TextArea(""));
        type(area, "a");
        area.text("loaded");
        assertFalse(area.canUndo());
        key(area, KeyCodes.Z, CTRL);
        assertEquals("loaded", area.text());
    }

    @Test
    void readOnly_ignoresUndo() {
        TextArea area = ready(new TextArea(""));
        type(area, "a");
        area.readOnly(true);
        key(area, KeyCodes.Z, CTRL);
        assertEquals("a", area.text());
    }

    @Test
    void ctrlArrows_moveByWords_andCtrlDeleteRemovesWord() {
        TextArea area = ready(new TextArea("alpha beta gamma"));
        area.cursorIndex(0);
        key(area, KeyCodes.RIGHT, CTRL);
        assertEquals(5, area.cursorIndex());
        key(area, KeyCodes.RIGHT, CTRL);
        assertEquals(10, area.cursorIndex());
        key(area, KeyCodes.LEFT, CTRL | SHIFT);
        assertEquals("beta", area.selectedText());
        area.cursorIndex(6);
        key(area, KeyCodes.DELETE, CTRL);
        assertEquals("alpha  gamma", area.text());
    }

    @Test
    void home_togglesBetweenIndentAndLineStart() {
        TextArea area = ready(new TextArea("x\n    code"));
        area.cursorIndex(10);
        key(area, KeyCodes.HOME);
        assertEquals(6, area.cursorIndex());
        key(area, KeyCodes.HOME);
        assertEquals(2, area.cursorIndex());
        key(area, KeyCodes.HOME);
        assertEquals(6, area.cursorIndex());
    }

    @Test
    void doubleClick_selectsWord_andTripleClickSelectsLine() {
        TextArea area = ready(new TextArea("first line\nsecond word here"));
        float[] point = pointAt(area, 14);
        click(area, point[0], point[1]);
        click(area, point[0], point[1]);
        assertEquals("second", area.selectedText());
        click(area, point[0], point[1]);
        assertEquals("second word here", area.selectedText());
        float[] firstLine = pointAt(area, 2);
        // Пауза в тройном щелчке не наступила, но точка другая: снова одиночный щелчок.
        click(area, firstLine[0], firstLine[1]);
        assertFalse(area.hasSelection());
    }

    @Test
    void tripleClick_includesLineBreak() {
        TextArea area = ready(new TextArea("ab\ncd"));
        float[] point = pointAt(area, 1);
        click(area, point[0], point[1]);
        click(area, point[0], point[1]);
        click(area, point[0], point[1]);
        assertEquals("ab\n", area.selectedText());
    }

    @Test
    void caret_blinksWhileFocused_andMovementShowsIt() {
        TextArea area = ready(new TextArea("abc"));
        assertTrue(area.caretVisible());
        for (int i = 0; i < 40; i++) area.tick(null);
        assertFalse(area.caretVisible(), "caret hides in the second half of the period");
        key(area, KeyCodes.LEFT);
        assertTrue(area.caretVisible(), "moving the caret shows it again");
    }

    @Test
    void dragBelowViewport_autoScrollsAndExtendsSelection() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 200; i++) text.append("line ").append(i).append('\n');
        TextArea area = ready(new TextArea(text.toString()));
        area.cursorIndex(0);
        EditorInput.render(area); // кадр применяет следование за кареткой: прокрутка возвращается в начало
        assertEquals(0.0f, area.scrollY(), 0.0f);
        float[] start = pointAt(area, 0);
        press(area, start[0], start[1]);
        move(area, start[0], EditorInput.HEIGHT + 40.0f);
        float before = area.scrollY();
        for (int i = 0; i < 30; i++) area.tick(null);
        assertTrue(area.scrollY() > before, "scrolls while the pointer stays below the field");
        assertTrue(area.selectionEnd() > 0);
        assertEquals(0, area.selectionStart());
    }

    @Test
    void undoBinding_canBeRebound() {
        TextArea area = ready(new TextArea(""));
        area.editorCommands().bind(TextArea.COMMAND_UNDO, KeyBinding.of(KeyCodes.U, CTRL));
        type(area, "a");
        key(area, KeyCodes.U, CTRL);
        assertEquals("", area.text());
    }
}
