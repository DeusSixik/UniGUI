package dev.sixik.unigui.api.input;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextEditorModelEditTest {

    @Test
    void text_replaceWhole_reportsOnlyDifferingMiddle() {
        TextEditorModel model = new TextEditorModel();
        model.text("<A>\n<B/>\n</A>");
        List<TextChange> changes = record(model);

        model.text("<A>\n<Button/>\n</A>");

        assertEquals(1, changes.size());
        TextChange change = changes.get(0);
        assertEquals(6, change.offset());
        assertEquals(0, change.removedLength());
        assertEquals(5, change.insertedLength());
        assertEquals(new TextLineIndex.LineSplice(1, 1, 1), change.lines());
    }

    @Test
    void insertText_newlines_keepsLineIndexInSync() {
        TextEditorModel model = new TextEditorModel();
        model.text("ab");
        model.cursorIndex(1);
        model.insertText("\n\n");
        assertLinesMatchText(model);
        assertEquals(3, model.lines().lineCount());
    }

    @Test
    void backspaceAndDelete_surrogatePair_removeWholeCodePoint() {
        TextEditorModel model = new TextEditorModel();
        String emoji = new String(Character.toChars(0x1F600));
        model.text("a" + emoji + "\nb");
        model.cursorIndex(3);
        model.backspace();
        assertEquals("a\nb", model.text());
        assertLinesMatchText(model);
        model.cursorIndex(1);
        model.delete();
        assertEquals("ab", model.text());
        assertLinesMatchText(model);
    }

    @Test
    void wordEdits_acrossLines_keepLineIndexInSync() {
        TextEditorModel model = new TextEditorModel();
        model.text("one two\nthree four");
        model.cursorIndex(model.text().length());
        model.backspaceWord();
        assertLinesMatchText(model);
        model.cursorIndex(0);
        model.deleteWord();
        assertLinesMatchText(model);
        assertEquals(" two\nthree ", model.text());
    }

    @Test
    void version_growsByOnePerChange_andSilentTextStillReportsEdit() {
        TextEditorModel model = new TextEditorModel();
        List<TextChange> changes = record(model);
        List<String> notifications = new ArrayList<>();
        model.onChanged((oldText, newText) -> notifications.add(newText));

        model.text("a");
        model.silentText("ab");
        model.text("ab");

        assertEquals(2, changes.size(), "unchanged text must not produce an edit");
        assertEquals(1, changes.get(0).version());
        assertEquals(2, changes.get(1).version());
        assertEquals(List.of("a"), notifications, "silentText must not notify the change listener");
        assertLinesMatchText(model);
    }

    @Test
    void maxLength_trimsInsertion_andIndexFollows() {
        TextEditorModel model = new TextEditorModel();
        model.maxLength(4);
        model.insertText("a\nb\nc\nd");
        assertEquals("a\nb\n", model.text());
        assertLinesMatchText(model);
        assertTrue(model.lines().lineCount() == 3);
    }

    private static List<TextChange> record(TextEditorModel model) {
        List<TextChange> changes = new ArrayList<>();
        model.onEdit(changes::add);
        return changes;
    }

    private static void assertLinesMatchText(TextEditorModel model) {
        TextLineIndex expected = new TextLineIndex(model.text());
        TextLineIndex actual = model.lines();
        assertEquals(expected.lineCount(), actual.lineCount());
        for (int line = 0; line < expected.lineCount(); line++) {
            assertEquals(expected.lineStart(line), actual.lineStart(line));
            assertEquals(expected.lineEnd(line), actual.lineEnd(line));
        }
    }
}
