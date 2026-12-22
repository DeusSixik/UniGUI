package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.editor.ui.BackgroundRows.Type;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.Edits;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Set;

/** У состояний нет собственного backgroundKind. Вид определяется по верхнему слою в порядке отрисовки. */
enum StateBackgroundRows {
    HOVER("Hover", "hover"),
    PRESSED("Pressed", "pressed"),
    OPTION_HOVER("Option hover", "optionHover");

    final String title;
    private final EnumMap<Type, String> properties = new EnumMap<>(Type.class);

    StateBackgroundRows(String title, String prefix) {
        this.title = title;
        properties.put(Type.COLOR, prefix + "Background");
        properties.put(Type.TEXTURE, prefix + "Texture");
        properties.put(Type.SHADER, prefix + "Shader");
    }

    String property(Type type) {
        return properties.get(type);
    }

    static StateBackgroundRows owner(String name) {
        for (var state : values()) {
            if (state.properties.containsValue(name)) return state;
        }
        return null;
    }

    List<Type> types(Set<String> names) {
        return properties.keySet().stream().filter(type -> names.contains(property(type))).toList();
    }

    Type of(UiNode node, List<Type> types) {
        Type result = Type.DEFAULT;
        for (Type type : types) {
            if (node.property(property(type)).isPresent()) result = type;
        }
        return result;
    }

    /** Заменяет слои только при подтверждении значения. Сброс и замена отменяются одним шагом. */
    Edit replace(UiNode node, String name, Edit value, List<Type> types) {
        List<Edit> edits = new ArrayList<>();
        for (Type type : types) {
            String other = property(type);
            if (!other.equals(name) && node.property(other).isPresent()) edits.add(Edits.removeProperty(node, other));
        }
        if (value != null) edits.add(value);
        return edits.size() == 1 ? edits.get(0) : Edits.group("Set " + title + " background", edits);
    }
}
