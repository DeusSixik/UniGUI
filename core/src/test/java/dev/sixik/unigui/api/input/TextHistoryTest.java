package dev.sixik.unigui.api.input;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextHistoryTest {
    private static final long MS = 1_000_000L;

    private long now;
    private final TextHistory history = new TextHistory(() -> now);

    @Test
    void typing_withinWindow_mergesIntoOneRecord() {
        type(0, "a");
        now += 200 * MS;
        type(1, "b");
        assertEquals(2, history.popUndo().edits().size());
        assertFalse(history.canUndo());
    }

    @Test
    void typing_afterPause_startsNewRecord() {
        type(0, "a");
        now += 1500 * MS;
        type(1, "b");
        assertEquals(1, history.popUndo().edits().size());
        assertTrue(history.canUndo());
    }

    @Test
    void typing_afterSeal_startsNewRecord() {
        type(0, "a");
        history.seal();
        type(1, "b");
        history.popUndo();
        assertTrue(history.canUndo());
    }

    @Test
    void typing_atDifferentPosition_startsNewRecord() {
        type(0, "a");
        type(5, "b");
        history.popUndo();
        assertTrue(history.canUndo());
    }

    @Test
    void otherEdits_neverMerge() {
        other(0, "x");
        other(1, "y");
        history.popUndo();
        assertTrue(history.canUndo());
    }

    @Test
    void newEdit_afterUndo_clearsRedo() {
        type(0, "a");
        history.popUndo();
        assertTrue(history.canRedo());
        other(0, "z");
        assertFalse(history.canRedo());
        assertNull(history.popRedo());
    }

    @Test
    void emptyAction_leavesNoRecord() {
        history.begin(TextHistory.EditKind.OTHER, 0, 0);
        history.end(0, 0);
        assertFalse(history.canUndo());
    }

    @Test
    void limit_dropsOldestRecords() {
        history.limit(2);
        other(0, "a");
        other(1, "b");
        other(2, "c");
        assertEquals("c", history.popUndo().edits().get(0).inserted());
        assertEquals("b", history.popUndo().edits().get(0).inserted());
        assertFalse(history.canUndo());
    }

    @Test
    void record_outsideAction_isIgnored() {
        assertFalse(history.record(change(0, "", "a")));
        assertFalse(history.canUndo());
    }

    private void type(int at, String text) {
        history.begin(TextHistory.EditKind.TYPING, at, at);
        history.record(change(at, "", text));
        history.end(at + text.length(), at + text.length());
    }

    private void other(int at, String text) {
        history.begin(TextHistory.EditKind.OTHER, at, at);
        history.record(change(at, "", text));
        history.end(at + text.length(), at + text.length());
    }

    private static TextChange change(int offset, String removed, String inserted) {
        return new TextChange(offset, removed, inserted, new TextLineIndex.LineSplice(0, 1, 1), 1);
    }
}
