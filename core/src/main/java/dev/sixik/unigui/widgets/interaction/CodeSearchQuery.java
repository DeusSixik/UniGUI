package dev.sixik.unigui.widgets.interaction;

/**
 * Что искать в тексте {@link CodeEditor}.
 *
 * @param text      искомый текст или регулярное выражение
 * @param matchCase учитывать регистр букв
 * @param wholeWord находить только целые слова
 * @param regex     {@code text} — регулярное выражение Java; {@code ^} и {@code $} относятся к строкам
 */
public record CodeSearchQuery(String text, boolean matchCase, boolean wholeWord, boolean regex) {
    /**
     * Пустой запрос: ничего не находит.
     */
    public static final CodeSearchQuery EMPTY = new CodeSearchQuery("", false, false, false);

    public CodeSearchQuery {
        text = text == null ? "" : text;
    }

    /**
     * @param text искомый текст
     * @return обычный поиск без учёта регистра
     */
    public static CodeSearchQuery of(String text) {
        return new CodeSearchQuery(text, false, false, false);
    }
}
