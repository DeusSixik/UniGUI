package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.editor.style.EditorStyles;

/**
 * Как тип данных выглядит в редакторе: название и значок. Одно значение — пилюля, список — сетка, множество — фигурные
 * скобки, словарь — таблица; цвет говорит о типе, как в Unreal. Имя типа в записи документа ({@code map:string:int})
 * автор видит только в тексте XAML.
 */
final class TypeIcons {
    private static final String LIST = "list";
    private static final String SET = "set";
    private static final String MAP = "map";

    private TypeIcons() {
    }

    /**
     * @param type тип в записи документа
     * @return название для автора: {@code Integer}, {@code Item}, {@code List of Integer}, {@code Map of String to Item}
     */
    static String title(String type) {
        Parts parts = Parts.of(type);
        return switch (parts.kind()) {
            case LIST -> "List of " + title(parts.element());
            case SET -> "Set of " + title(parts.element());
            case MAP -> "Map of " + title(parts.key()) + " to " + title(parts.element());
            default -> single(type);
        };
    }

    /**
     * Короткая подпись для строки, где вид коллекции уже показан значком.
     *
     * @param type тип в записи документа
     * @return название элемента; у словаря — ключа и значения
     */
    static String shortTitle(String type) {
        Parts parts = Parts.of(type);
        return parts.kind().equals(MAP) ? title(parts.key()) + " : " + title(parts.element()) : title(parts.element());
    }

    private static String single(String type) {
        return switch (type) {
            case "bool" -> "Boolean";
            case "int" -> "Integer";
            case "long" -> "Long";
            case "float" -> "Float";
            case "double" -> "Double";
            case "string" -> "String";
            case "color" -> "Color";
            case "texture" -> "Texture";
            case "shader" -> "Shader";
            case "object" -> "Object";
            case "component" -> "User Widget";
            case "widget" -> "Widget";
            case "any" -> "Wildcard";
            default -> type.substring(type.indexOf(':') + 1);
        };
    }

    /**
     * @return вид коллекции для автора
     */
    static String kindTitle(String kind) {
        return switch (kind) {
            case LIST -> "List";
            case SET -> "Set";
            case MAP -> "Map";
            default -> "Single";
        };
    }

    /**
     * @param type тип в записи документа
     * @return значок типа; он рисует своими цветами и переданный цвет не использует
     */
    static UiIcon icon(String type) {
        Parts parts = Parts.of(type);
        MutableColor color = color(type);
        return switch (parts.kind()) {
            case LIST -> (draw, x, y, size, tint) -> grid(draw, x, y, size, color);
            case SET -> (draw, x, y, size, tint) -> braces(draw, x, y, size, color);
            case MAP -> {
                MutableColor value = color(parts.element());
                yield (draw, x, y, size, tint) -> table(draw, x, y, size, color, value);
            }
            default -> (draw, x, y, size, tint) ->
                    draw.roundedRectFilled(x, y + size * 0.27f, size, size * 0.46f, size * 0.23f, color);
        };
    }

    private static MutableColor color(String type) {
        MutableColor color = new MutableColor();
        color.setArgb(EditorStyles.pinColor(type));
        return color;
    }

    private static void grid(DrawScope draw, float x, float y, float size, MutableColor color) {
        float cell = size * 0.24f;
        float pitch = size * 0.36f;
        for (int i = 0; i < 9; i++) {
            draw.rect(x + size * 0.02f + i % 3 * pitch, y + size * 0.02f + i / 3 * pitch, cell, cell, Paint.fill(color));
        }
    }

    private static void braces(DrawScope draw, float x, float y, float size, MutableColor color) {
        float middle = x + size * 0.5f;
        for (int side = -1; side <= 1; side += 2) {
            draw.pathClear();
            draw.pathLineTo(middle + side * size * 0.2f, y + size * 0.04f);
            draw.pathLineTo(middle + side * size * 0.35f, y + size * 0.16f);
            draw.pathLineTo(middle + side * size * 0.35f, y + size * 0.38f);
            draw.pathLineTo(middle + side * size * 0.5f, y + size * 0.5f);
            draw.pathLineTo(middle + side * size * 0.35f, y + size * 0.62f);
            draw.pathLineTo(middle + side * size * 0.35f, y + size * 0.84f);
            draw.pathLineTo(middle + side * size * 0.2f, y + size * 0.96f);
            draw.pathStroke(color, false, Math.max(1.0f, size * 0.11f));
        }
        draw.addCircleFilled(middle, y + size * 0.5f, size * 0.13f, color, 12);
    }

    private static void table(DrawScope draw, float x, float y, float size, MutableColor key, MutableColor value) {
        for (int row = 0; row < 3; row++) {
            float top = y + size * (0.04f + row * 0.35f);
            draw.rect(x, top, size * 0.3f, size * 0.22f, Paint.fill(key));
            draw.rect(x + size * 0.4f, top, size * 0.6f, size * 0.22f, Paint.fill(value));
        }
    }

    /**
     * Запись типа, разобранная на части.
     *
     * @param kind    {@code list}, {@code set}, {@code map} или пустая строка для одного значения
     * @param key     тип ключа словаря, иначе пустая строка
     * @param element тип элемента, значения словаря или сам тип
     */
    record Parts(String kind, String key, String element) {
        static Parts of(String type) {
            for (String kind : new String[]{LIST, SET, MAP}) {
                if (type.equals(kind)) return new Parts(kind, kind.equals(MAP) ? "any" : "", "any");
                if (!type.startsWith(kind + ":")) continue;
                String rest = type.substring(kind.length() + 1);
                int colon = rest.indexOf(':');
                return kind.equals(MAP) && colon > 0
                        ? new Parts(kind, rest.substring(0, colon), rest.substring(colon + 1)) : new Parts(kind, "", rest);
            }
            return new Parts("", "", type);
        }

        /**
         * @return запись для документа
         */
        String text() {
            return kind.isEmpty() ? element : kind.equals(MAP) ? MAP + ":" + key + ":" + element : kind + ":" + element;
        }
    }
}
