package dev.sixik.unigui.widgets.interaction;

import java.util.List;

/**
 * Стандартные виды токенов. Токенизатор помечает ими фрагменты, а {@link CodeTheme} сопоставляет виду цвет.
 *
 * <p>Вид — строка, поэтому язык может вводить свои уточнения через точку: {@code "keyword.control"} берёт цвет
 * {@code "keyword"}, если тема не задала цвет для уточнения отдельно.</p>
 */
public final class TokenKind {
    /**
     * Ключевое слово языка.
     */
    public static final String KEYWORD = "keyword";
    /**
     * Строковый литерал, значение атрибута.
     */
    public static final String STRING = "string";
    /**
     * Числовой литерал.
     */
    public static final String NUMBER = "number";
    /**
     * Комментарий.
     */
    public static final String COMMENT = "comment";
    /**
     * Встроенная константа: {@code true}, {@code false}, {@code null}.
     */
    public static final String CONSTANT = "constant";
    /**
     * Оператор, знак {@code =}.
     */
    public static final String OPERATOR = "operator";
    /**
     * Скобки, разделители, угловые скобки тегов.
     */
    public static final String PUNCTUATION = "punctuation";
    /**
     * Имя элемента разметки.
     */
    public static final String TAG = "tag";
    /**
     * Имя атрибута разметки.
     */
    public static final String ATTRIBUTE = "attribute";
    /**
     * Ключ объекта (JSON).
     */
    public static final String PROPERTY = "property";
    /**
     * Ссылка на сущность: {@code &amp;}.
     */
    public static final String ENTITY = "entity";
    /**
     * Имя типа.
     */
    public static final String TYPE = "type";
    /**
     * Имя вызываемой функции.
     */
    public static final String FUNCTION = "function";

    /**
     * Все стандартные виды; у каждого есть ключ стиля в {@link dev.sixik.unigui.api.style.StyleKeys}.
     */
    public static final List<String> STANDARD = List.of(KEYWORD, STRING, NUMBER, COMMENT, CONSTANT, OPERATOR,
            PUNCTUATION, TAG, ATTRIBUTE, PROPERTY, ENTITY, TYPE, FUNCTION);

    private TokenKind() {
    }
}
