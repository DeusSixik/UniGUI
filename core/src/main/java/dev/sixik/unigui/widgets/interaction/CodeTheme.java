package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.math.ColorView;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Цвета подсветки по видам токенов ({@link TokenKind}). Неизменяемая: {@link #with} возвращает новую тему.
 *
 * <p>Поиск цвета идёт от уточнённого вида к общему: для {@code "keyword.control"} сначала ищется он сам, затем
 * {@code "keyword"}. Если цвета нет, токен рисуется цветом текста редактора.</p>
 *
 * <p>{@link CodeEditor} берёт тему так: явно заданная {@link CodeEditor#codeTheme(CodeTheme)}, иначе цвета из
 * стилей ({@code code.token.*}) поверх {@link #DARK}.</p>
 */
public final class CodeTheme {
    /**
     * Тёмная тема по умолчанию; цвета разметки совпадают с прежней подсветкой XAML.
     */
    public static final CodeTheme DARK = new CodeTheme(Map.of())
            .with(TokenKind.KEYWORD, rgb(0.78f, 0.56f, 1.0f))
            .with(TokenKind.STRING, rgb(0.56f, 0.86f, 0.52f))
            .with(TokenKind.NUMBER, rgb(0.96f, 0.64f, 0.46f))
            .with(TokenKind.COMMENT, rgb(0.46f, 0.52f, 0.60f))
            .with(TokenKind.CONSTANT, rgb(0.98f, 0.52f, 0.62f))
            .with(TokenKind.OPERATOR, rgb(0.72f, 0.78f, 0.88f))
            .with(TokenKind.PUNCTUATION, rgb(0.56f, 0.66f, 0.78f))
            .with(TokenKind.TAG, rgb(0.42f, 0.78f, 1.0f))
            .with(TokenKind.ATTRIBUTE, rgb(1.0f, 0.76f, 0.36f))
            .with(TokenKind.PROPERTY, rgb(0.55f, 0.80f, 1.0f))
            .with(TokenKind.ENTITY, rgb(0.86f, 0.58f, 1.0f))
            .with(TokenKind.TYPE, rgb(0.40f, 0.85f, 0.80f))
            .with(TokenKind.FUNCTION, rgb(0.95f, 0.85f, 0.50f));

    private final Map<String, ColorView> colors;

    private CodeTheme(Map<String, ColorView> colors) {
        this.colors = colors;
    }

    /**
     * @return тема без цветов: всё рисуется цветом текста
     */
    public static CodeTheme empty() {
        return new CodeTheme(Map.of());
    }

    private static ColorView rgb(float r, float g, float b) {
        return new Snapshot(r, g, b, 1.0f);
    }

    /**
     * @param kind  вид токена
     * @param color цвет; {@code null} убирает цвет вида
     * @return новая тема с изменённым цветом
     */
    public CodeTheme with(String kind, ColorView color) {
        String key = Objects.requireNonNull(kind, "kind").trim();
        Map<String, ColorView> next = new LinkedHashMap<>(colors);
        if (color == null) {
            next.remove(key);
        } else {
            next.put(key, new Snapshot(color.r(), color.g(), color.b(), color.a()));
        }
        return new CodeTheme(Map.copyOf(next));
    }

    /**
     * @param kind вид токена, допускается уточнение через точку
     * @return цвет вида или ближайшего общего вида; {@code null}, если тема его не знает
     */
    public ColorView color(String kind) {
        String current = kind;
        while (current != null && !current.isEmpty()) {
            ColorView color = colors.get(current);
            if (color != null) return color;
            int dot = current.lastIndexOf('.');
            current = dot < 0 ? null : current.substring(0, dot);
        }
        return null;
    }

    /**
     * @return заданные цвета по видам
     */
    public Map<String, ColorView> colors() {
        return colors;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof CodeTheme theme) || theme.colors.size() != colors.size()) return false;
        for (Map.Entry<String, ColorView> entry : colors.entrySet()) {
            ColorView mine = entry.getValue();
            ColorView theirs = theme.colors.get(entry.getKey());
            if (theirs == null || mine.r() != theirs.r() || mine.g() != theirs.g() || mine.b() != theirs.b()
                    || mine.a() != theirs.a()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        return colors.keySet().hashCode();
    }

    private record Snapshot(float r, float g, float b, float a) implements ColorView {
    }
}
