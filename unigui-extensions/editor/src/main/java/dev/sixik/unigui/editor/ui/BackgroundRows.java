package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.Edits;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Фон виджета как одно значение с видом: у цвета одни поля, у текстуры другие. В документе это по-прежнему отдельные
 * свойства, здесь решается, какие из них показать и что записать при смене вида.
 *
 * <p>Поля прежнего вида остаются в документе: вернувшись к нему, автор найдёт всё, что настроил.</p>
 */
final class BackgroundRows {
    private static final String KIND = "backgroundKind";
    private static final String VISIBLE = "backgroundVisible";
    private static final String COLOR = "background";
    private static final String TEXTURE = "backgroundTexture";
    private static final String SHADER = "backgroundShader";
    private static final String UNIFORMS = "backgroundShaderUniforms";
    private static final String OPTIONS = "backgroundShaderOptions";
    private static final String OVERLAYS = "overlayTextures";
    private static final String SLICES = "sliceBorders";
    private static final String FIT = "backgroundTextureFit";
    private static final String NINE_SLICE = "nine_slice";
    private BackgroundRows() {
    }

    /**
     * @param names свойства виджета
     * @return {@code true}, если у виджета настраиваемый фон
     */
    static boolean supported(Set<String> names) {
        return names.contains(COLOR) && names.contains(VISIBLE) && names.contains(TEXTURE);
    }

    /**
     * @return {@code true}, если свойство относится к фону
     */
    static boolean owns(String property) {
        return property.equals(COLOR) || property.equals(KIND) || property.equals(VISIBLE) || property.equals(SHADER)
                || property.equals(UNIFORMS) || property.equals(OPTIONS) || property.equals(OVERLAYS)
                || property.startsWith(TEXTURE) || property.equals(SLICES);
    }

    /**
     * @param names свойства виджета
     * @return виды, между которыми можно выбирать
     */
    static List<Type> types(Set<String> names) {
        List<Type> types = new ArrayList<>(List.of(Type.DEFAULT, Type.NONE, Type.COLOR, Type.TEXTURE));
        if (names.contains(KIND)) types.add(Type.SHADER);
        return types;
    }

    /**
     * @param node узел документа
     * @return вид, который сейчас задан в документе
     */
    static Type of(UiNode node) {
        String kind = node.attributeText(KIND, "").trim();
        for (Type type : Type.values()) if (type.name().equalsIgnoreCase(kind)) return type;
        if (node.attributeText(VISIBLE, "").trim().equalsIgnoreCase("false")) return Type.NONE;
        if (has(node, SHADER)) return Type.SHADER;
        if (has(node, TEXTURE)) return Type.TEXTURE;
        return has(node, COLOR) ? Type.COLOR : Type.DEFAULT;
    }

    private static boolean has(UiNode node, String property) {
        return node.property(property).isPresent();
    }

    /**
     * @param property свойство фона
     * @param type     вид фона
     * @param node     узел документа
     * @return {@code true}, если строку свойства нужно показать
     */
    static boolean shows(String property, Type type, UiNode node) {
        if (property.equals(OVERLAYS)) return type != Type.NONE && (type != Type.DEFAULT || has(node, property));
        return switch (type) {
            case DEFAULT, NONE -> false;
            case COLOR -> property.equals(COLOR);
            case SHADER -> property.equals(SHADER) || property.equals(UNIFORMS) || property.equals(OPTIONS);
            // Цвет под картинкой виден сквозь её прозрачные места: пока он задан, его нужно уметь убрать.
            case TEXTURE -> property.equals(SLICES) ? nineSlice(node) || has(node, SLICES)
                    : property.equals(COLOR) ? has(node, COLOR) : property.startsWith(TEXTURE);
        };
    }

    private static boolean nineSlice(UiNode node) {
        return node.attributeText(FIT, "").trim().replace('-', '_').equalsIgnoreCase(NINE_SLICE);
    }

    /**
     * @return {@code true}, если свойство меняет набор строк фона
     */
    static boolean structural(String property) {
        return property.equals(FIT);
    }

    /**
     * @param property свойство фона
     * @param title    название из схемы
     * @return короткое название: слово «фон» уже стоит в заголовке группы
     */
    static String title(String property, String title) {
        return switch (property) {
            case COLOR -> "Color";
            case TEXTURE -> "Texture";
            case SHADER -> "Shader";
            case UNIFORMS -> "Uniforms";
            case OPTIONS -> "Shader options";
            case OVERLAYS -> "Overlays";
            default ->
                    title.startsWith("Background Texture ") ? title.substring("Background Texture ".length()) : title;
        };
    }

    /**
     * Правка, которая ставит ассет фоном и выбирает подходящий вид.
     *
     * @param node  узел документа
     * @param names свойства виджета
     * @param type  {@link Type#TEXTURE} или {@link Type#SHADER}
     * @param set   правка самого значения
     * @return правка одним шагом отмены
     */
    static Edit place(UiNode node, Set<String> names, Type type, Edit set) {
        return Edits.group(set.label(), of(node) == type && !node.attributeText(VISIBLE, "").equals("false")
                ? List.of(set) : List.of(choose(node, names, type), set));
    }

    /**
     * @return свойство, в котором лежит ассет этого вида фона
     */
    static String property(Type type) {
        return type == Type.SHADER ? SHADER : TEXTURE;
    }

    /**
     * Порядок строк: сначала сам ассет, затем то, что правят чаще.
     *
     * @param property свойство фона
     * @return место строки
     */
    static int rank(String property) {
        int index = List.of(TEXTURE, SHADER, FIT, "backgroundTextureTint", SLICES, COLOR,
                TEXTURE + "Width", TEXTURE + "Height").indexOf(property);
        return index < 0 ? 100 : index;
    }

    /**
     * Правка, которая задаёт вид фона.
     *
     * @param node  узел документа
     * @param names свойства виджета
     * @param type  новый вид
     * @return правка; у одного шага отмены возвращается всё прежнее
     */
    static Edit choose(UiNode node, Set<String> names, Type type) {
        List<Edit> edits = new ArrayList<>();
        if (type == Type.DEFAULT) {
            for (UiProperty property : node.properties()) {
                if (property.owner() == null && owns(property.name().local())
                        && !(property.value() instanceof UiValue.Extension use
                        && Set.of("Binding", "Param", "Var", "Function", "StaticResource").contains(use.name().local()))) {
                    edits.add(Edits.removeProperty(node, property.name().local()));
                }
            }
        } else if (names.contains(KIND)) {
            if (has(node, VISIBLE)) edits.add(Edits.removeProperty(node, VISIBLE));
            edits.add(Edits.setProperty(node, KIND, type.name().toLowerCase(java.util.Locale.ROOT)));
            if (type == Type.COLOR && !has(node, COLOR)) edits.add(Edits.setProperty(node, COLOR, "#FFFFFF"));
        } else {
            // Свойства применяются по порядку, а картинка и цвет сами включают фон, поэтому выключение стоит последним.
            if (has(node, VISIBLE)) edits.add(Edits.removeProperty(node, VISIBLE));
            if (type == Type.NONE) edits.add(Edits.setProperty(node, VISIBLE, "false"));
            if (type == Type.COLOR) {
                if (has(node, TEXTURE)) edits.add(Edits.removeProperty(node, TEXTURE));
                if (!has(node, COLOR)) edits.add(Edits.setProperty(node, COLOR, "#FFFFFF"));
            }
        }
        return Edits.group("Background: " + type.title(), edits);
    }

    /**
     * Вид фона.
     */
    enum Type {
        /**
         * Не задан: фон рисует тема.
         */
        DEFAULT("Default"),
        /**
         * Фона нет.
         */
        NONE("None"),
        /**
         * Заливка цветом.
         */
        COLOR("Color"),
        /**
         * Картинка.
         */
        TEXTURE("Texture"),
        /**
         * Шейдер.
         */
        SHADER("Shader");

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
