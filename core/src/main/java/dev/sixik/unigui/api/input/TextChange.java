package dev.sixik.unigui.api.input;

/**
 * Одна правка текста {@link TextEditorModel}: участок {@code [offset, offset + removedLength)} старого текста
 * заменён на {@code insertedLength} символов нового текста, начиная с того же {@code offset}.
 *
 * @param offset       начало правки в char
 * @param removedText  удалённый текст
 * @param insertedText вставленный текст
 * @param lines        затронутые строки
 * @param version      версия текста после правки; растёт на 1 с каждой правкой
 */
public record TextChange(int offset,
                         String removedText,
                         String insertedText,
                         TextLineIndex.LineSplice lines,
                         long version) {
    /**
     * @return длина удалённого участка в старом тексте
     */
    public int removedLength() {
        return removedText.length();
    }

    /**
     * @return длина вставленного участка в новом тексте
     */
    public int insertedLength() {
        return insertedText.length();
    }
}
