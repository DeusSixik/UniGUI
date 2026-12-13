package dev.sixik.unigui.widgets.interaction;

/**
 * Правила редактирования кода, зависящие от языка: комментарии, парные скобки, автозакрытие и автоотступ.
 *
 * <p>{@link CodeEditor} применяет их к Enter, вводу скобок и кавычек, Backspace между парой, Ctrl+/ и подсветке
 * парной скобки. Встроенные наборы: {@link #DEFAULT} и {@link #XAML}.</p>
 *
 * @param lineComment       начало строчного комментария ({@code //}) или пустая строка
 * @param blockCommentStart начало блочного комментария ({@code <!--}) или пустая строка
 * @param blockCommentEnd   конец блочного комментария ({@code -->}) или пустая строка
 * @param bracketPairs      пары скобок подряд: открывающая, закрывающая ({@code "()[]{}"}); для подсветки
 *                          парной скобки и автоотступа
 * @param autoClosePairs    пары, которые закрываются автоматически при вводе открывающего символа
 * @param indentRule        дополнительное правило отступа после Enter
 */
public record CodeEditingRules(String lineComment,
                               String blockCommentStart,
                               String blockCommentEnd,
                               String bracketPairs,
                               String autoClosePairs,
                               IndentRule indentRule) {
    /**
     * Скобки {@code () [] {}}, без комментариев.
     */
    public static final CodeEditingRules DEFAULT = new CodeEditingRules("", "", "", "()[]{}", "()[]{}", IndentRule.NONE);

    /**
     * XAML/XML: блочный комментарий {@code <!-- -->}, автозакрытие кавычек, отступ после открывающего тега и
     * перенос закрывающего тега на отдельную строку при Enter между {@code <A>} и {@code </A>}.
     */
    public static final CodeEditingRules XAML = new CodeEditingRules("", "<!--", "-->", "()[]{}",
            "\"\"''()[]{}", new XmlIndentRule());

    public CodeEditingRules {
        lineComment = lineComment == null ? "" : lineComment;
        blockCommentStart = blockCommentStart == null ? "" : blockCommentStart;
        blockCommentEnd = blockCommentEnd == null ? "" : blockCommentEnd;
        bracketPairs = pairs(bracketPairs, "bracketPairs");
        autoClosePairs = pairs(autoClosePairs, "autoClosePairs");
        indentRule = indentRule == null ? IndentRule.NONE : indentRule;
    }

    private static String pairs(String value, String name) {
        String normalized = value == null ? "" : value;
        if (normalized.length() % 2 != 0) {
            throw new IllegalArgumentException(name + " must contain opening/closing pairs: " + normalized);
        }
        return normalized;
    }

    /**
     * @param pairs строка пар
     * @param open  открывающий символ
     * @return парный закрывающий символ или {@code 0}
     */
    static char closerOf(String pairs, char open) {
        for (int i = 0; i < pairs.length(); i += 2) {
            if (pairs.charAt(i) == open) return pairs.charAt(i + 1);
        }
        return 0;
    }

    /**
     * @param pairs строка пар
     * @param close закрывающий символ
     * @return парный открывающий символ или {@code 0}
     */
    static char openerOf(String pairs, char close) {
        for (int i = 1; i < pairs.length(); i += 2) {
            if (pairs.charAt(i) == close) return pairs.charAt(i - 1);
        }
        return 0;
    }

    /**
     * @return есть ли строчный комментарий
     */
    public boolean hasLineComment() {
        return !lineComment.isEmpty();
    }

    /**
     * @return есть ли блочный комментарий
     */
    public boolean hasBlockComment() {
        return !blockCommentStart.isEmpty() && !blockCommentEnd.isEmpty();
    }

    /**
     * Правило автоотступа сверх скобок.
     */
    public interface IndentRule {
        /**
         * Ничего не добавляет к правилу скобок.
         */
        IndentRule NONE = new IndentRule() {
        };

        /**
         * @param before текст строки до каретки
         * @return нужно ли увеличить отступ новой строки
         */
        default boolean increaseAfter(String before) {
            return false;
        }

        /**
         * @param before текст строки до каретки
         * @param after  текст строки после каретки
         * @return нужно ли вынести {@code after} на отдельную строку с прежним отступом
         */
        default boolean splitBetween(String before, String after) {
            return false;
        }
    }

    /**
     * Отступ после открывающего тега XML.
     */
    static final class XmlIndentRule implements IndentRule {
        @Override
        public boolean increaseAfter(String before) {
            String trimmed = before.stripTrailing();
            if (!trimmed.endsWith(">") || trimmed.endsWith("/>") || trimmed.endsWith("-->") || trimmed.endsWith("?>")) {
                return false;
            }
            int open = trimmed.lastIndexOf('<');
            if (open < 0 || open + 1 >= trimmed.length()) return false;
            char next = trimmed.charAt(open + 1);
            return next != '/' && next != '!' && next != '?';
        }

        @Override
        public boolean splitBetween(String before, String after) {
            return increaseAfter(before) && after.stripLeading().startsWith("</");
        }
    }
}
