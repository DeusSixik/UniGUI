package dev.sixik.unigui.api.input;

import java.util.Arrays;

/**
 * Индекс начал строк текста, обновляемый по правкам без полного прохода по документу.
 *
 * <p>Строка — участок между символами {@code '\n'}. В тексте из {@code k} переводов строк ровно {@code k + 1}
 * строк; пустой текст состоит из одной пустой строки. Номера строк в этом классе начинаются с нуля, смещения
 * считаются в UTF-16 char.</p>
 *
 * <p>Правка {@link #apply(int, int, CharSequence)} стоит O(L + m), где L — число строк после места правки
 * (сдвиг их начал на разницу длин), m — длина вставки. Поиск строки по смещению — двоичный, O(log L).</p>
 */
public final class TextLineIndex {
    /**
     * Начала строк по возрастанию; {@code starts[0] == 0}. Действительны первые {@link #count} элементов.
     */
    private int[] starts = new int[16];
    private int count = 1;
    private int textLength;

    /**
     * Создаёт индекс пустого текста: одна пустая строка.
     */
    public TextLineIndex() {
    }

    /**
     * Создаёт индекс по готовому тексту.
     *
     * @param text текст; {@code null} считается пустым
     */
    public TextLineIndex(CharSequence text) {
        reset(text);
    }

    /**
     * Перестраивает индекс по тексту целиком.
     *
     * @param text текст; {@code null} считается пустым
     */
    public void reset(CharSequence text) {
        count = 1;
        starts[0] = 0;
        textLength = text == null ? 0 : text.length();
        for (int i = 0; i < textLength; i++) {
            if (text.charAt(i) == '\n') push(i + 1);
        }
    }

    /**
     * @return число строк, не меньше 1
     */
    public int lineCount() {
        return count;
    }

    /**
     * @return длина проиндексированного текста в char
     */
    public int textLength() {
        return textLength;
    }

    /**
     * @param line номер строки с нуля; приводится к допустимому диапазону
     * @return смещение первого символа строки
     */
    public int lineStart(int line) {
        return starts[clampLine(line)];
    }

    /**
     * @param line номер строки с нуля; приводится к допустимому диапазону
     * @return смещение после последнего символа строки (позиция её {@code '\n'} или конец текста)
     */
    public int lineEnd(int line) {
        int clamped = clampLine(line);
        return clamped + 1 < count ? starts[clamped + 1] - 1 : textLength;
    }

    /**
     * Находит строку, содержащую смещение. Смещение перевода строки относится к строке, которую он завершает.
     *
     * @param offset смещение в char; приводится к {@code [0, textLength]}
     * @return номер строки с нуля
     */
    public int lineOf(int offset) {
        int clamped = Math.max(0, Math.min(offset, textLength));
        int low = 0;
        int high = count - 1;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (starts[mid] <= clamped) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    /**
     * Применяет правку: участок {@code [offset, offset + removedLength)} старого текста заменён на {@code inserted}.
     *
     * @param offset        начало заменённого участка в старом тексте
     * @param removedLength длина удалённого участка
     * @param inserted      вставленный текст; {@code null} считается пустым
     * @return описание затронутых строк
     * @throws IndexOutOfBoundsException если участок выходит за пределы текста
     */
    public LineSplice apply(int offset, int removedLength, CharSequence inserted) {
        if (offset < 0 || removedLength < 0 || offset + removedLength > textLength) {
            throw new IndexOutOfBoundsException("edit [" + offset + ", " + (offset + removedLength)
                    + ") outside text of length " + textLength);
        }
        int insertedLength = inserted == null ? 0 : inserted.length();
        int removedEnd = offset + removedLength;
        int firstLine = lineOf(offset);
        // Начала строк в (offset, removedEnd] пропадают вместе с удалёнными переводами строк.
        int firstRemoved = firstLine + 1;
        int afterRemoved = firstRemoved;
        while (afterRemoved < count && starts[afterRemoved] <= removedEnd) afterRemoved++;
        int removedStarts = afterRemoved - firstRemoved;

        int insertedStarts = 0;
        for (int i = 0; i < insertedLength; i++) {
            if (inserted.charAt(i) == '\n') insertedStarts++;
        }

        int delta = insertedLength - removedLength;
        int tail = count - afterRemoved;
        int newCount = count - removedStarts + insertedStarts;
        ensureCapacity(newCount);
        System.arraycopy(starts, afterRemoved, starts, firstRemoved + insertedStarts, tail);
        for (int i = firstRemoved + insertedStarts, end = i + tail; i < end; i++) {
            starts[i] += delta;
        }
        int write = firstRemoved;
        for (int i = 0; i < insertedLength; i++) {
            if (inserted.charAt(i) == '\n') starts[write++] = offset + i + 1;
        }
        count = newCount;
        textLength += delta;
        return new LineSplice(firstLine, removedStarts + 1, insertedStarts + 1);
    }

    private void push(int start) {
        ensureCapacity(count + 1);
        starts[count++] = start;
    }

    private void ensureCapacity(int capacity) {
        if (capacity > starts.length) {
            starts = Arrays.copyOf(starts, Math.max(capacity, starts.length + (starts.length >> 1)));
        }
    }

    private int clampLine(int line) {
        return Math.max(0, Math.min(line, count - 1));
    }

    /**
     * Строки, затронутые правкой: {@code oldLineCount} строк начиная с {@code firstLine} заменены на
     * {@code newLineCount} строк. Строки до {@code firstLine} не изменились; строки после замены сохранили
     * содержимое, но сдвинулись.
     *
     * @param firstLine    первая затронутая строка (с нуля)
     * @param oldLineCount сколько строк было в заменённом участке, не меньше 1
     * @param newLineCount сколько строк стало, не меньше 1
     */
    public record LineSplice(int firstLine, int oldLineCount, int newLineCount) {
    }
}
