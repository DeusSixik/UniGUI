package dev.sixik.unigui.xaml.edit;

import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.UiValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Свойства, которые относятся не к самому виджету, а к его месту у родителя: якорь, отступы, доля свободного места,
 * ячейка сетки. Если между виджетом и родителем встаёт новый узел, эти свойства должны перейти к нему, иначе виджет
 * сдвинется.
 */
public final class Placement {
    private static final Set<String> NAMES = Set.of("position", "left", "top", "right", "bottom", "margin", "marginAuto",
            "horizontalAlignment", "verticalAlignment", "align", "alignSelf", "flexGrow", "flexShrink", "flexBasis",
            "order", "zIndex", "gridColumn", "gridColumnSpan", "gridRow", "gridRowSpan");
    private static final Set<String> SIZES = Set.of("width", "height", "minWidth", "minHeight", "maxWidth", "maxHeight");

    private Placement() {
    }

    /**
     * @param node узел
     * @return его свойства места в порядке документа; размер входит сюда, только если он задан долей родителя
     */
    public static List<UiProperty> of(UiNode node) {
        List<UiProperty> found = new ArrayList<>();
        for (UiProperty property : node.properties()) if (placement(node, property)) found.add(property);
        return found;
    }

    /**
     * @param property свойство
     * @return {@code true} для размера, заданного долей родителя
     */
    public static boolean relativeSize(UiProperty property) {
        return property.owner() == null && SIZES.contains(property.name().local())
                && property.value() instanceof UiValue.Literal matchedLiteral1 && matchedLiteral1.text().trim().endsWith("%");
    }

    private static boolean placement(UiNode node, UiProperty property) {
        if (property.value() instanceof UiValue.Elements) return false;
        // Grid.Row и подобные: свойство принадлежит типу родителя.
        if (property.owner() != null) return !property.owner().sameAs(node.type());
        if (!property.name().namespace().isEmpty()) return false;
        return NAMES.contains(property.name().local()) || relativeSize(property);
    }

    /**
     * Правка, которая задаёт свойство места или снимает его, если значения нет.
     */
    static Edit set(UiNode node, UiProperty property, UiValue value) {
        return value == null ? Edits.removeProperty(node, property.owner(), property.name())
                : Edits.setProperty(node, property.owner(), property.name(), value);
    }
}
