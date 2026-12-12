package dev.sixik.unigui.widgets.interaction;

/**
 * Блок текста, который можно свернуть. Первая строка остаётся на экране, строки после неё до {@code endLine}
 * включительно прячутся.
 *
 * @param startLine строка, которая остаётся видна, с единицы
 * @param endLine   последняя спрятанная строка, с единицы; больше {@code startLine}
 */
public record CodeFold(int startLine, int endLine) {
    public CodeFold {
        if (startLine < 1 || endLine <= startLine) {
            throw new IllegalArgumentException("Bad fold " + startLine + ".." + endLine);
        }
    }
}
