package dev.sixik.unigui.widgets.interaction;

/**
 * Описание слова под указателем.
 *
 * @param title первая строка: что это
 * @param body  пояснение; может быть пустым, абзацы разделяет перевод строки
 * @param start начало слова в тексте
 * @param end   позиция за словом
 */
public record CodeHover(String title, String body, int start, int end) {
    public CodeHover {
        title = title == null ? "" : title.trim();
        body = body == null ? "" : body.trim();
        end = Math.max(start, end);
    }
}
