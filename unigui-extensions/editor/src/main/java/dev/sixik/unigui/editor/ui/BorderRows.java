package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.Edits;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Рамка виджета как одно значение с видом, по образцу {@link BackgroundRows}. В схеме цвет рамки есть дважды:
 * {@code border} задаёт его и включает рамку, {@code borderColor} только задаёт. Автор видит один цвет; второй
 * показывается, лишь если он уже записан в документе.
 */
final class BorderRows {
    private static final String BORDER = "border";
    private static final String COLOR = "borderColor";
    private static final String VISIBLE = "borderVisible";
    private static final String WIDTH = "borderWidth";
    private static final String RADIUS = "radius";
    private static final List<String> ORDER = List.of(BORDER, COLOR, VISIBLE, WIDTH, RADIUS);
    private BorderRows() {
    }

    /**
     * @param names свойства виджета
     * @return {@code true}, если у виджета настраиваемая рамка
     */
    static boolean supported(Set<String> names) {
        return names.contains(BORDER) && names.contains(VISIBLE);
    }

    /**
     * @return {@code true}, если свойство относится к рамке
     */
    static boolean owns(String property) {
        return ORDER.contains(property);
    }

    /**
     * @param node узел документа
     * @return вид, который сейчас задан в документе
     */
    static Type of(UiNode node) {
        // Свойства применяются по порядку: border после borderVisible="false" снова включает рамку.
        Type type = Type.DEFAULT;
        for (UiProperty property : node.properties()) {
            if (property.owner() != null) continue;
            String name = property.name().local();
            if (name.equals(BORDER)) type = Type.COLOR;
            if (name.equals(VISIBLE)) {
                String value = visible(node);
                if (value.equals("true")) type = Type.COLOR;
                if (value.equals("false")) type = Type.NONE;
            }
        }
        return type;
    }

    private static String visible(UiNode node) {
        return node.attributeText(VISIBLE, "").trim().toLowerCase(Locale.ROOT);
    }

    private static boolean has(UiNode node, String property) {
        return node.property(property).isPresent();
    }

    /**
     * @param property свойство рамки
     * @param type     вид рамки
     * @param node     узел документа
     * @return {@code true}, если строку свойства нужно показать
     */
    static boolean shows(String property, Type type, UiNode node) {
        return switch (property) {
            case RADIUS -> true; // скругляет и фон, поэтому нужен и без рамки
            case VISIBLE ->
                    has(node, VISIBLE) && !visible(node).equals("true") && !visible(node).equals("false"); // привязка
            case COLOR -> type != Type.NONE && has(node, COLOR);
            case BORDER -> type == Type.COLOR && (has(node, BORDER) || !has(node, COLOR));
            default -> type == Type.COLOR || type == Type.DEFAULT && has(node, property);
        };
    }

    /**
     * @param property свойство рамки
     * @param title    название из схемы
     * @param node     узел документа
     * @return короткое название: слово «рамка» уже стоит в заголовке группы
     */
    static String title(String property, String title, UiNode node) {
        return switch (property) {
            case BORDER -> "Color";
            case COLOR -> has(node, BORDER) ? title : "Color";
            case VISIBLE -> "Visible";
            case WIDTH -> "Width";
            default -> title;
        };
    }

    /**
     * @param property свойство рамки
     * @return место строки
     */
    static int rank(String property) {
        return ORDER.indexOf(property);
    }

    /**
     * Правка, которая задаёт вид рамки. Скругление остаётся: оно относится и к фону.
     *
     * @param node узел документа
     * @param type новый вид
     * @return правка; у одного шага отмены возвращается всё прежнее
     */
    static Edit choose(UiNode node, Type type) {
        List<Edit> edits = new ArrayList<>();
        if (has(node, VISIBLE)) edits.add(Edits.removeProperty(node, VISIBLE));
        switch (type) {
            case DEFAULT -> {
                for (String name : List.of(BORDER, COLOR, WIDTH)) {
                    if (has(node, name)) edits.add(Edits.removeProperty(node, name));
                }
            }
            case NONE -> edits.add(Edits.setProperty(node, VISIBLE, "false")); // последним: border сам включает рамку
            case COLOR -> {
                String color = node.attributeText(COLOR, "").trim();
                if (has(node, BORDER)) break;
                if (has(node, COLOR) && !color.startsWith("#")) {
                    edits.add(Edits.setProperty(node, VISIBLE, "true")); // привязанный цвет остаётся на своём месте
                } else {
                    if (has(node, COLOR)) edits.add(Edits.removeProperty(node, COLOR));
                    edits.add(Edits.setProperty(node, BORDER, color.isEmpty() ? "#FFFFFF" : color));
                }
            }
        }
        return Edits.group("Border: " + type.title(), edits);
    }

    /**
     * Вид рамки.
     */
    enum Type {
        /**
         * Не задана: рамку рисует тема.
         */
        DEFAULT("Default"),
        /**
         * Рамки нет.
         */
        NONE("None"),
        /**
         * Линия одного цвета.
         */
        COLOR("Color");

        private final String title;

        Type(String title) {
            this.title = title;
        }

        /**
         * @return название для автора
         */
        String title() {
            return title;
        }
    }
}
