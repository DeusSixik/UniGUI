package dev.sixik.unigui.api.input;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TextLineIndexTest {

    @Test
    void reset_emptyText_hasSingleEmptyLine() {
        TextLineIndex index = new TextLineIndex("");
        assertEquals(1, index.lineCount());
        assertEquals(0, index.lineStart(0));
        assertEquals(0, index.lineEnd(0));
        assertEquals(0, index.lineOf(0));
    }

    @Test
    void reset_trailingNewline_endsWithEmptyLine() {
        TextLineIndex index = new TextLineIndex("ab\ncd\n");
        assertEquals(3, index.lineCount());
        assertEquals(3, index.lineStart(1));
        assertEquals(5, index.lineEnd(1));
        assertEquals(6, index.lineStart(2));
        assertEquals(6, index.lineEnd(2));
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0", "2, 0", "3, 1", "5, 1", "6, 2", "99, 2", "-4, 0"
    })
    void lineOf_offsets_mapToContainingLine(int offset, int expectedLine) {
        // Перевод строки относится к строке, которую он завершает; смещения вне текста приводятся к краям.
        TextLineIndex index = new TextLineIndex("ab\ncd\n");
        assertEquals(expectedLine, index.lineOf(offset));
    }

    @Test
    void apply_insertNewlineInMiddle_splitsLine() {
        TextLineIndex index = new TextLineIndex("abcd\nef");
        TextLineIndex.LineSplice splice = index.apply(2, 0, "\n");
        assertEquals(new TextLineIndex.LineSplice(0, 1, 2), splice);
        assertSameAs("ab\ncd\nef", index);
    }

    @Test
    void apply_deleteAcrossLines_joinsLines() {
        TextLineIndex index = new TextLineIndex("ab\ncd\nef\ngh");
        // Удаляем "b\ncd\ne": строки 0..2 сливаются в одну.
        TextLineIndex.LineSplice splice = index.apply(1, 6, "");
        assertEquals(new TextLineIndex.LineSplice(0, 3, 1), splice);
        assertSameAs("af\ngh", index);
    }

    @Test
    void apply_replaceAtEnd_updatesLength() {
        TextLineIndex index = new TextLineIndex("ab\ncd");
        index.apply(5, 0, "\n\nx");
        assertSameAs("ab\ncd\n\nx", index);
    }

    @Test
    void apply_rangeOutsideText_throws() {
        TextLineIndex index = new TextLineIndex("ab");
        assertThrows(IndexOutOfBoundsException.class, () -> index.apply(1, 5, ""));
    }

    @ParameterizedTest
    @ValueSource(longs = {1L, 7L, 42L, 2026L})
    void apply_randomEdits_matchesFullReset(long seed) {
        Random random = new Random(seed);
        StringBuilder text = new StringBuilder("line one\nline two\n\nlast");
        TextLineIndex index = new TextLineIndex(text);
        String alphabet = "ab\n\nc ";
        for (int step = 0; step < 500; step++) {
            int offset = random.nextInt(text.length() + 1);
            int removed = random.nextInt(Math.min(6, text.length() - offset) + 1);
            StringBuilder inserted = new StringBuilder();
            for (int i = random.nextInt(5); i > 0; i--) inserted.append(alphabet.charAt(random.nextInt(alphabet.length())));
            text.replace(offset, offset + removed, inserted.toString());
            index.apply(offset, removed, inserted);
            assertSameAs(text.toString(), index);
        }
    }

    private static void assertSameAs(String text, TextLineIndex index) {
        TextLineIndex expected = new TextLineIndex(text);
        assertEquals(expected.lineCount(), index.lineCount(), "line count of " + text.replace("\n", "\\n"));
        assertEquals(text.length(), index.textLength());
        for (int line = 0; line < expected.lineCount(); line++) {
            assertEquals(expected.lineStart(line), index.lineStart(line), "start of line " + line);
            assertEquals(expected.lineEnd(line), index.lineEnd(line), "end of line " + line);
        }
    }
}
