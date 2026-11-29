package dev.sixik.unigui.editorkit;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorHistoryTest {
    @Test
    void replaysAppliedEditsAndDiscardsRedoAfterAnIndependentEdit() {
        EditorHistory history = new EditorHistory(2);
        AtomicInteger value = new AtomicInteger(1);
        history.recordApplied(() -> value.set(0), () -> value.set(1));

        assertEquals(1, value.get());
        assertTrue(history.undo());
        assertEquals(0, value.get());
        assertTrue(history.redo());
        assertEquals(1, value.get());
        assertTrue(history.undo());

        value.set(2);
        history.recordApplied(() -> value.set(0), () -> value.set(2));
        assertFalse(history.redo());
        assertTrue(history.undo());
        assertEquals(0, value.get());
        assertFalse(history.undo());
    }

    @Test
    void skipsDeletedTargetsAndEvictsOldEditsAtCapacity() {
        EditorHistory history = new EditorHistory(2);
        AtomicBoolean available = new AtomicBoolean(true);
        AtomicInteger value = new AtomicInteger(2);
        history.recordApplied(() -> { throw new AssertionError("Oldest edit was retained"); }, () -> {});
        history.recordApplied(() -> value.set(1), () -> value.set(2));
        history.recordApplied(() -> { throw new AssertionError("Target was deleted"); }, () -> {}, available::get);
        available.set(false);

        assertTrue(history.undo());
        assertEquals(1, value.get());
        assertFalse(history.canUndo());
        assertTrue(history.redo());
        assertEquals(2, value.get());
        assertFalse(history.canRedo());
    }

    @Test
    void failedActionLeavesTheCursorAtTheOriginalEntry() {
        EditorHistory history = new EditorHistory(1);
        history.recordApplied(() -> history.recordApplied(() -> {}, () -> {}), () -> {});

        assertThrows(IllegalStateException.class, history::undo);
        assertTrue(history.canUndo());
        assertFalse(history.canRedo());
    }
}
