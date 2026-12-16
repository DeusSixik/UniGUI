package dev.sixik.unigui.widgets.interaction;

import java.util.Comparator;
import java.util.List;

/**
 * Исправление: именованный набор замен текста, который {@link CodeEditor} применяет одной записью отмены.
 *
 * @param title что произойдёт, повелительной фразой: {@code Change to 'Button'}
 * @param edits замены в координатах исходного текста; не пересекаются, хранятся по возрастанию позиции
 */
public record CodeAction(String title, List<Edit> edits) {
    public CodeAction {
        title = title == null ? "" : title.trim();
        edits = edits.stream().sorted(Comparator.comparingInt(Edit::start)).toList();
        for (int i = 1; i < edits.size(); i++) {
            if (edits.get(i).start() < edits.get(i - 1).end()) {
                throw new IllegalArgumentException("Edits of '" + title + "' overlap");
            }
        }
    }

    /**
     * Исправление из одной замены.
     *
     * @param title что произойдёт
     * @param start начало заменяемого диапазона
     * @param end   позиция за ним
     * @param text  новый текст
     * @return исправление
     */
    public static CodeAction replace(String title, int start, int end, String text) {
        return new CodeAction(title, List.of(new Edit(start, end, text)));
    }

    /**
     * @param source текст
     * @return текст после всех замен
     */
    public String applyTo(String source) {
        StringBuilder result = new StringBuilder(source);
        for (int i = edits.size() - 1; i >= 0; i--) {
            result.replace(edits.get(i).start(), edits.get(i).end(), edits.get(i).text());
        }
        return result.toString();
    }

    /**
     * Одна замена.
     *
     * @param start начало диапазона
     * @param end   позиция за диапазоном
     * @param text  новый текст
     */
    public record Edit(int start, int end, String text) {
        public Edit {
            if (start < 0 || end < start) throw new IllegalArgumentException("Invalid range " + start + ".." + end);
            text = text == null ? "" : text;
        }
    }
}
