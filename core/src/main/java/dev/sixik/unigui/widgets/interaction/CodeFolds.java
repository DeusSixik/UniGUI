package dev.sixik.unigui.widgets.interaction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

/**
 * Встроенные правила {@link FoldingProvider}. Каждое проходит текст один раз.
 */
final class CodeFolds {
    private static final int TAB_WIDTH = 4;

    private CodeFolds() {
    }

    static List<CodeFold> indent(String text) {
        int[] starts = lineStarts(text);
        List<CodeFold> folds = new ArrayList<>();
        int[] stackLine = new int[16];
        int[] stackIndent = new int[16];
        int size = 0;
        int lastFilled = -1;
        for (int line = 0; line < starts.length; line++) {
            int indent = indentOf(text, starts[line], lineEnd(text, starts, line));
            if (indent < 0) continue;
            while (size > 0 && stackIndent[size - 1] >= indent) {
                size--;
                add(folds, stackLine[size], lastFilled);
            }
            if (size == stackLine.length) {
                stackLine = Arrays.copyOf(stackLine, size * 2);
                stackIndent = Arrays.copyOf(stackIndent, size * 2);
            }
            stackLine[size] = line;
            stackIndent[size++] = indent;
            lastFilled = line;
        }
        while (size > 0) add(folds, stackLine[--size], lastFilled);
        return folds;
    }

    /**
     * @return ширина отступа в колонках или {@code -1} у пустой строки
     */
    private static int indentOf(String text, int start, int end) {
        int columns = 0;
        for (int i = start; i < end; i++) {
            char c = text.charAt(i);
            if (c == ' ') {
                columns++;
            } else if (c == '\t') {
                columns += TAB_WIDTH - columns % TAB_WIDTH;
            } else if (c != '\r') {
                return columns;
            }
        }
        return -1;
    }

    static List<CodeFold> tags(String text) {
        int[] starts = lineStarts(text);
        List<CodeFold> folds = new ArrayList<>();
        Deque<int[]> open = new ArrayDeque<>(); // {начало тега, начало имени, конец имени}
        int length = text.length();
        int i = text.indexOf('<');
        while (i >= 0 && i < length) {
            int next;
            if (text.startsWith("<!--", i)) {
                next = after(text, "-->", i + 4);
                span(folds, starts, i, next - 1);
            } else if (text.startsWith("<![CDATA[", i)) {
                next = after(text, "]]>", i + 9);
                span(folds, starts, i, next - 1);
            } else if (text.startsWith("<?", i) || text.startsWith("<!", i)) {
                next = after(text, ">", i + 2);
            } else if (text.startsWith("</", i)) {
                int nameEnd = nameEnd(text, i + 2);
                next = after(text, ">", nameEnd);
                close(folds, starts, open, text, i + 2, nameEnd, i);
            } else {
                int nameEnd = nameEnd(text, i + 1);
                int tagEnd = tagEnd(text, nameEnd);
                next = tagEnd + 1;
                if (nameEnd == i + 1) {
                    next = i + 1; // одиночный '<' в тексте
                } else if (tagEnd < length && text.charAt(tagEnd - 1) == '/') {
                    span(folds, starts, i, tagEnd);
                } else {
                    open.push(new int[]{i, i + 1, nameEnd});
                }
            }
            i = next >= length ? -1 : text.indexOf('<', next);
        }
        return folds;
    }

    private static void close(List<CodeFold> folds, int[] starts, Deque<int[]> open, String text,
                              int nameStart, int nameEnd, int closeAt) {
        for (int[] tag : open) {
            if (!text.regionMatches(tag[1], text, nameStart, nameEnd - nameStart)
                    || tag[2] - tag[1] != nameEnd - nameStart) continue;
            while (open.peek() != tag) open.pop();
            open.pop();
            int startLine = lineOf(starts, tag[0]);
            int closeLine = lineOf(starts, closeAt);
            add(folds, startLine, firstOnLine(text, starts, closeAt) ? closeLine - 1 : closeLine);
            return;
        }
    }

    private static int nameEnd(String text, int from) {
        int i = from;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != ':' && c != '.' && c != '_' && c != '-') break;
            i++;
        }
        return i;
    }

    /**
     * @return индекс {@code >} конца тега с учётом кавычек или длина текста
     */
    private static int tagEnd(String text, int from) {
        char quote = 0;
        for (int i = from; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '>') {
                return i;
            } else if (c == '<') {
                return i - 1; // незакрытый тег: дальше начинается следующий
            }
        }
        return text.length();
    }

    private static int after(String text, String end, int from) {
        int at = text.indexOf(end, from);
        return at < 0 ? text.length() : at + end.length();
    }

    static List<CodeFold> brackets(String text) {
        int[] starts = lineStarts(text);
        List<CodeFold> folds = new ArrayList<>();
        int[] stack = new int[16];
        int size = 0;
        int length = text.length();
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c == '"' || c == '\'') {
                i = stringEnd(text, i, c);
            } else if (c == '/' && i + 1 < length && text.charAt(i + 1) == '/') {
                int end = text.indexOf('\n', i);
                i = end < 0 ? length : end;
            } else if (c == '/' && i + 1 < length && text.charAt(i + 1) == '*') {
                int end = after(text, "*/", i + 2);
                span(folds, starts, i, end - 1);
                i = end - 1;
            } else if (c == '{' || c == '[') {
                if (size == stack.length) stack = Arrays.copyOf(stack, size * 2);
                stack[size++] = i;
            } else if ((c == '}' || c == ']') && size > 0) {
                int open = stack[--size];
                int closeLine = lineOf(starts, i);
                add(folds, lineOf(starts, open), firstOnLine(text, starts, i) ? closeLine - 1 : closeLine);
            }
        }
        return folds;
    }

    private static int stringEnd(String text, int from, char quote) {
        for (int i = from + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == quote || c == '\n') {
                return i;
            }
        }
        return text.length();
    }

    /**
     * Убирает неверные блоки и повторы: у блоков с одной первой строкой остаётся больший.
     *
     * @param folds     блоки от правила, строки с единицы
     * @param lineCount строк в тексте
     * @return последний спрятанный индекс строки (с нуля) для каждой строки текста или {@code -1}
     */
    static int[] ends(List<CodeFold> folds, int lineCount) {
        int[] ends = new int[Math.max(0, lineCount)];
        Arrays.fill(ends, -1);
        if (folds == null) return ends;
        for (CodeFold fold : folds) {
            int start = fold.startLine() - 1;
            int end = Math.min(fold.endLine(), lineCount) - 1;
            if (start < 0 || start >= lineCount || end <= start) continue;
            ends[start] = Math.max(ends[start], end);
        }
        return ends;
    }

    private static void span(List<CodeFold> folds, int[] starts, int from, int to) {
        add(folds, lineOf(starts, from), lineOf(starts, Math.max(from, to)));
    }

    /**
     * @param start строка с нуля; @param end последняя спрятанная строка с нуля
     */
    private static void add(List<CodeFold> folds, int start, int end) {
        if (end > start) folds.add(new CodeFold(start + 1, end + 1));
    }

    private static boolean firstOnLine(String text, int[] starts, int index) {
        for (int i = starts[lineOf(starts, index)]; i < index; i++) {
            char c = text.charAt(i);
            if (c != ' ' && c != '\t' && c != '\r') return false;
        }
        return true;
    }

    static int[] lineStarts(String text) {
        int count = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') count++;
        int[] starts = new int[count];
        int line = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') starts[line++] = i + 1;
        return starts;
    }

    private static int lineEnd(String text, int[] starts, int line) {
        return line + 1 < starts.length ? starts[line + 1] - 1 : text.length();
    }

    private static int lineOf(int[] starts, int index) {
        int found = Arrays.binarySearch(starts, index);
        return found >= 0 ? found : -found - 2;
    }
}
