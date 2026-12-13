package dev.sixik.unigui.widgets.interaction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Отбирает подсказки по набранным буквам: {@code hAl} находит {@code horizontalAlignment}.
 */
final class CodeMatcher {
    private CodeMatcher() {
    }

    /**
     * @param items  подсказки
     * @param text   текст редактора
     * @param cursor каретка
     * @return подходящие подсказки, лучшие первыми; при равной точности порядок источника сохраняется
     */
    static List<Match> filter(List<CompletionItem> items, String text, int cursor) {
        List<Match> matches = new ArrayList<>(items.size());
        for (CompletionItem item : items) {
            Match match = match(item, pattern(item, text, cursor));
            if (match != null) matches.add(match);
        }
        matches.sort(Comparator.comparingInt(Match::rank));
        return matches;
    }

    /**
     * Набранная часть слова, которую заменит подсказка.
     */
    static String pattern(CompletionItem item, String text, int cursor) {
        if (!item.hasReplacementRange() || item.replaceStart() >= cursor) return "";
        return text.substring(Math.min(item.replaceStart(), text.length()), Math.min(cursor, text.length()));
    }

    static Match match(CompletionItem item, String pattern) {
        String label = item.labelPlainText();
        if (pattern.isEmpty()) return new Match(item, new int[0], 0);
        if (label.regionMatches(true, 0, pattern, 0, pattern.length())) {
            return new Match(item, range(0, pattern.length()), label.startsWith(pattern) ? 0 : 1);
        }
        int[] words = words(label, pattern);
        if (words != null) return new Match(item, words, 2);
        for (int i = 1; i + pattern.length() <= label.length(); i++) {
            if (label.regionMatches(true, i, pattern, 0, pattern.length())) {
                return new Match(item, range(i, pattern.length()), wordStart(label, i) ? 2 : 3);
            }
        }
        return null;
    }

    private static int[] range(int start, int length) {
        int[] result = new int[length];
        for (int i = 0; i < length; i++) result[i] = start + i;
        return result;
    }

    /**
     * Буквы идут подряд или перескакивают на начало следующего слова.
     */
    private static int[] words(String label, String pattern) {
        int[] result = new int[pattern.length()];
        return words(label, 0, pattern, 0, result) ? result : null;
    }

    private static boolean words(String label, int from, String pattern, int index, int[] result) {
        if (index == pattern.length()) return true;
        for (int i = from; i < label.length(); i++) {
            if (i != from && !wordStart(label, i) || i == from && index == 0 && !wordStart(label, i)) continue;
            if (Character.toLowerCase(label.charAt(i)) != Character.toLowerCase(pattern.charAt(index))) continue;
            result[index] = i;
            if (words(label, i + 1, pattern, index + 1, result)) return true;
        }
        return false;
    }

    private static boolean wordStart(String label, int index) {
        if (index == 0) return true;
        char previous = label.charAt(index - 1);
        char current = label.charAt(index);
        return !Character.isLetterOrDigit(previous) && Character.isLetterOrDigit(current)
                || Character.isUpperCase(current) && !Character.isUpperCase(previous);
    }

    /**
     * Подходящая подсказка.
     *
     * @param item      подсказка
     * @param positions индексы совпавших букв в её тексте
     * @param rank      насколько совпадение точное: чем меньше, тем лучше
     */
    record Match(CompletionItem item, int[] positions, int rank) {
    }
}
