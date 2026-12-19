package dev.sixik.unigui.xaml.logic;

import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Перевод текста комментариев графа ({@code <Comment Text="..."/>}) для показа в редакторе.
 *
 * <p>В документе хранится исходный текст, например ключ перевода {@code mymod.graph.comment.open}; редактор
 * показывает результат {@link #display(String)}. Ядро не знает, откуда брать переводы, поэтому их подключает
 * приложение или мод: в Minecraft это {@code I18n}. По умолчанию текст показывается как есть.</p>
 *
 * <p>Переводчик получает весь текст комментария и возвращает его, если перевода нет, — так обычные комментарии не
 * меняются.</p>
 */
public final class GraphComments {
    private static volatile UnaryOperator<String> translator = UnaryOperator.identity();

    private GraphComments() {
    }

    /**
     * Задаёт переводчик комментариев.
     *
     * @param value функция «текст из документа → текст для показа»; {@code null} возвращает показ как есть
     */
    public static void translator(UnaryOperator<String> value) {
        translator = value == null ? UnaryOperator.identity() : value;
    }

    /**
     * @param text текст комментария из документа
     * @return текст для показа; при ошибке переводчика — исходный
     */
    public static String display(String text) {
        if (text == null || text.isEmpty()) return text == null ? "" : text;
        try {
            return Objects.requireNonNullElse(translator.apply(text), text);
        } catch (RuntimeException failure) {
            return text;
        }
    }

    /**
     * Что записать в документ после правки в редакторе: если показанный текст не меняли, остаётся исходный (ключ не
     * заменяется переводом).
     *
     * @param stored текст в документе
     * @param shown  текст в редакторе
     * @return текст для документа
     */
    public static String stored(String stored, String shown) {
        return Objects.equals(display(stored), shown) ? stored : shown;
    }
}
