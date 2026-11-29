package dev.sixik.unigui.editorkit;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EditorSelectionTest {
    @Test
    void selectionIsOrderedWithAnExplicitActiveItem() {
        EditorSelection<String> selection = new EditorSelection<>();
        List<String> input = new ArrayList<>(List.of("a", "b", "a", "c"));
        selection.set(input, "b");
        input.clear();

        assertEquals(List.of("a", "c", "b"), selection.state().items());
        assertEquals("b", selection.state().active());
        assertThrows(UnsupportedOperationException.class, () -> selection.state().items().clear());

        selection.set(List.of("a"), "d");
        assertEquals(List.of("a", "d"), selection.state().items());
        selection.set(List.of("a", "b"), null);
        assertEquals("b", selection.state().active());
        selection.set(List.of(), null);
        assertNull(selection.state().active());
    }

    @Test
    void viewsReceiveCurrentAndChangedSelectionUntilUnsubscribed() {
        EditorSelection<String> selection = new EditorSelection<>();
        selection.set(List.of("a", "b"), null);
        List<EditorSelection.State<String>> updates = new ArrayList<>();

        try (var subscription = selection.subscribe(updates::add)) {
            selection.set(List.of("a", "b"), "b");
            selection.set(List.of("b", "a"), null);
        }
        selection.set(List.of(), null);

        assertEquals(List.of(new EditorSelection.State<>(List.of("a", "b"), "b"),
                new EditorSelection.State<>(List.of("b", "a"), "a")), updates);
    }
}
