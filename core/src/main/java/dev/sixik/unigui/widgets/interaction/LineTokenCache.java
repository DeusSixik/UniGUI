package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.input.TextEditorModel;
import dev.sixik.unigui.api.input.TextLineIndex;
import dev.sixik.unigui.api.text.RichText;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Построчный кэш токенов {@link CodeEditor}.
 *
 * <p>Для каждой строки хранятся состояние токенизатора в её начале и конце и её токены. Строки до
 * {@link #frontier} проверены: их начальное состояние совпадает с конечным состоянием предыдущей строки.
 * Правка заменяет записи затронутых строк и отодвигает границу назад; дальше строки проверяются лениво,
 * только до последней видимой. Строка, у которой не изменились ни текст, ни начальное состояние, заново
 * не разбирается.</p>
 *
 * <p>Токенизатор документа целиком ({@link CodeTokenizer}) раскладывается по строкам через
 * {@link #fillFromDocument}; такой кэш перестраивается после каждой правки.</p>
 */
final class LineTokenCache {
    static final CodeToken[] NO_TOKENS = new CodeToken[0];
    private final ArrayList<Line> lines = new ArrayList<>();
    private int frontier;
    private boolean valid;

    /**
     * Сортирует токены строки, обрезает пересечения и выравнивает границы по code point.
     */
    static CodeToken[] normalize(List<CodeToken> tokens, String line) {
        if (tokens.isEmpty()) return NO_TOKENS;
        CodeToken[] sorted = tokens.toArray(NO_TOKENS);
        Arrays.sort(sorted, (a, b) -> Integer.compare(a.startIndex(), b.startIndex()));
        List<CodeToken> result = new ArrayList<>(sorted.length);
        int lastEnd = 0;
        for (CodeToken token : sorted) {
            int start = TextEditorModel.clampToCodePointBoundary(line, Math.max(token.startIndex(), lastEnd));
            int end = TextEditorModel.clampToCodePointBoundary(line, token.endIndex());
            if (start < lastEnd) start = lastEnd;
            if (end <= start) continue;
            result.add(new CodeToken(start, end, token.style()));
            lastEnd = end;
        }
        return result.toArray(NO_TOKENS);
    }

    /**
     * @return {@code true}, если число записей соответствует тексту
     */
    boolean valid() {
        return valid;
    }

    /**
     * Помечает кэш недействительным; следующий доступ создаст записи заново.
     */
    void invalidate() {
        valid = false;
    }

    /**
     * Создаёт по неразобранной записи на каждую строку.
     *
     * @param lineCount число строк текста
     */
    void reset(int lineCount) {
        lines.clear();
        lines.ensureCapacity(lineCount);
        for (int i = 0; i < lineCount; i++) lines.add(new Line());
        frontier = 0;
        valid = true;
    }

    /**
     * Заменяет записи строк, затронутых правкой.
     *
     * @param splice   затронутые строки
     * @param newCount число строк после правки
     */
    void splice(TextLineIndex.LineSplice splice, int newCount) {
        if (!valid || lines.size() != newCount - splice.newLineCount() + splice.oldLineCount()) {
            valid = false;
            return;
        }
        int first = splice.firstLine();
        lines.subList(first, first + splice.oldLineCount()).clear();
        Line[] added = new Line[splice.newLineCount()];
        for (int i = 0; i < added.length; i++) added[i] = new Line();
        lines.addAll(first, Arrays.asList(added));
        frontier = Math.min(frontier, first);
    }

    /**
     * Сбрасывает раскрашенные строки, сохраняя токены (например, после смены цвета текста).
     */
    void clearStyledText() {
        for (int i = 0, size = lines.size(); i < size; i++) lines.get(i).richText = null;
    }

    /**
     * @return число записей
     */
    int size() {
        return lines.size();
    }

    /**
     * Возвращает токены строки, при необходимости разобрав строки от границы проверки до неё.
     *
     * @param line      номер строки с нуля
     * @param tokenizer построчный токенизатор
     * @param index     индекс строк текста
     * @param text      текст
     * @return запись строки
     */
    Line ensure(int line, CodeLineTokenizer tokenizer, TextLineIndex index, String text) {
        if (line < frontier) return lines.get(line);
        Collector collector = new Collector();
        for (int i = frontier; i <= line; i++) {
            int startState = i == 0 ? CodeLineTokenizer.INITIAL_STATE : lines.get(i - 1).endState;
            Line entry = lines.get(i);
            if (!entry.dirty && entry.startState == startState) continue;
            String lineText = text.substring(index.lineStart(i), index.lineEnd(i));
            collector.clear();
            int endState;
            try {
                endState = tokenizer.tokenizeLine(lineText, startState, collector);
            } catch (RuntimeException ignored) {
                collector.clear();
                endState = startState;
            }
            entry.tokens = collector.normalized(lineText);
            entry.startState = startState;
            entry.endState = endState;
            entry.dirty = false;
            entry.richText = null;
        }
        frontier = line + 1;
        return lines.get(line);
    }

    /**
     * Раскладывает токены документа по строкам.
     *
     * @param tokens токены со смещениями от начала документа
     * @param index  индекс строк текста
     * @param text   текст
     */
    void fillFromDocument(List<CodeToken> tokens, TextLineIndex index, String text) {
        reset(index.lineCount());
        List<List<CodeToken>> perLine = new ArrayList<>(lines.size());
        for (int i = 0; i < lines.size(); i++) perLine.add(null);
        for (CodeToken token : tokens) {
            if (token == null || token.isEmpty()) continue;
            int start = Math.max(0, Math.min(token.startIndex(), text.length()));
            int end = Math.max(start, Math.min(token.endIndex(), text.length()));
            int line = index.lineOf(start);
            while (start < end && line < lines.size()) {
                int lineStart = index.lineStart(line);
                int lineEnd = index.lineEnd(line);
                int segmentEnd = Math.min(end, lineEnd);
                if (segmentEnd > start) {
                    List<CodeToken> bucket = perLine.get(line);
                    if (bucket == null) perLine.set(line, bucket = new ArrayList<>());
                    bucket.add(new CodeToken(start - lineStart, segmentEnd - lineStart, token.style()));
                }
                line++;
                start = Math.max(start, lineEnd + 1);
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            Line entry = lines.get(i);
            List<CodeToken> bucket = perLine.get(i);
            entry.tokens = bucket == null
                    ? NO_TOKENS
                    : normalize(bucket, text.substring(index.lineStart(i), index.lineEnd(i)));
            entry.dirty = false;
            entry.startState = CodeLineTokenizer.INITIAL_STATE;
        }
        frontier = lines.size();
    }

    /**
     * Токены и производные данные одной строки. Смещения токенов — от начала строки.
     */
    static final class Line {
        int startState = Integer.MIN_VALUE;
        int endState;
        boolean dirty = true;
        CodeToken[] tokens = NO_TOKENS;
        /**
         * Раскрашенная строка; строится и сбрасывается владельцем кэша.
         */
        RichText richText;
    }

    /**
     * Собирает токены строки в порядке поступления.
     */
    private static final class Collector implements CodeLineTokenizer.TokenSink {
        private final List<CodeToken> tokens = new ArrayList<>();

        @Override
        public void token(int start, int end, TokenStyle style) {
            if (end > start) tokens.add(new CodeToken(start, end, style));
        }

        void clear() {
            tokens.clear();
        }

        CodeToken[] normalized(String line) {
            return normalize(tokens, line);
        }
    }
}
