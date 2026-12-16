package dev.sixik.unigui.widgets.interaction;

import java.util.ArrayList;
import java.util.List;

/**
 * Построчный токенизатор с состоянием для подсветки синтаксиса в {@link CodeEditor}.
 *
 * <p>Строка разбирается отдельно от остального текста; всё, что переходит через перевод строки
 * (многострочный комментарий, незакрытая строка, открытый тег), передаётся через целое состояние.
 * Когда после правки состояние в конце строки не изменилось, следующие строки не разбираются заново,
 * поэтому правка в большом документе стоит O(число изменённых строк).</p>
 *
 * <p>Если объект реализует и {@link CodeTokenizer}, {@link CodeEditor#tokenizer(CodeTokenizer)} использует
 * построчный путь; документ целиком разбирает {@link #tokenizeDocument(CodeLineTokenizer, String)}.</p>
 */
public interface CodeLineTokenizer {
    /**
     * Состояние в начале документа.
     */
    int INITIAL_STATE = 0;

    /**
     * Разбирает документ целиком построчно. Токены не переходят через перевод строки.
     *
     * @param tokenizer построчный токенизатор
     * @param text      текст документа; {@code null} считается пустым
     * @return токены со смещениями от начала документа
     */
    static List<CodeToken> tokenizeDocument(CodeLineTokenizer tokenizer, String text) {
        String value = text == null ? "" : text;
        List<CodeToken> tokens = new ArrayList<>();
        if (value.isEmpty()) return tokens;
        int state = INITIAL_STATE;
        int lineStart = 0;
        while (true) {
            int lineEnd = value.indexOf('\n', lineStart);
            if (lineEnd < 0) lineEnd = value.length();
            int offset = lineStart;
            state = tokenizer.tokenizeLine(value.substring(lineStart, lineEnd), state, (start, end, style) -> {
                if (end > start) tokens.add(new CodeToken(offset + start, offset + end, style));
            });
            if (lineEnd >= value.length()) break;
            lineStart = lineEnd + 1;
        }
        return tokens;
    }

    /**
     * Разбирает одну строку.
     *
     * @param line       текст строки без {@code '\n'}
     * @param startState состояние в конце предыдущей строки или {@link #INITIAL_STATE} для первой
     * @param sink       получатель токенов; смещения считаются от начала строки, токены идут по возрастанию
     * @return состояние в конце строки
     */
    int tokenizeLine(String line, int startState, TokenSink sink);

    /**
     * Получатель токенов одной строки.
     */
    @FunctionalInterface
    interface TokenSink {
        /**
         * @param start начало токена в строке (char)
         * @param end   конец токена в строке, не включая
         * @param style стиль токена
         */
        void token(int start, int end, TokenStyle style);
    }
}
