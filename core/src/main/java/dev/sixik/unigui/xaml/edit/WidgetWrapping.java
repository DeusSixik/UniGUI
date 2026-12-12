package dev.sixik.unigui.xaml.edit;

import dev.sixik.unigui.xaml.UiName;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.schema.Schema;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Оборачивает виджеты в новый контейнер, как Wrap With в Unreal Engine.
 *
 * <p>Контейнер встаёт на место первого виджета и забирает его привязку к родителю ({@link Placement}), поэтому один
 * виджет после обёртки остаётся там же. Несколько виджетов в контейнере с потоком ({@code VBox}, {@code HBox}…)
 * выстраиваются по его правилам, а в контейнере со слоями ({@code StackPanel}, {@code Box}) сохраняют взаимное
 * расположение.</p>
 */
public final class WidgetWrapping {
    /**
     * Контейнеры, в которые оборачивают, в порядке меню.
     */
    public static final List<String> CONTAINERS = List.of("VBox", "HBox", "StackPanel", "Box", "GridBox", "WrapPanel",
            "ScrollView");
    /**
     * Здесь дети лежат слоями и стоят по своим якорям.
     */
    private static final Set<String> LAYERS = Set.of("StackPanel", "Box", "Panel");
    private static final String SINGLE = "ScrollView";

    private WidgetWrapping() {
    }

    /**
     * @param session   сессия
     * @param nodes     верхние из выбранных виджетов
     * @param container имя типа контейнера
     * @return {@code true}, если их можно обернуть: у всех один родитель, а контейнер вмещает столько детей
     */
    public static boolean canWrap(EditorSession session, List<UiNode> nodes, String container) {
        if (nodes.isEmpty() || nodes.size() > 1 && container.equals(SINGLE)) return false;
        Schema schema = session.schema();
        if (schema.type(UiName.of(container)).isEmpty()) return false;
        UiNode root = session.document().root();
        if (nodes.get(0) == root)
            return nodes.size() == 1 && !WidgetRoot.isComponent(root) && WidgetRoot.canHaveGraph(root);
        UiNode parent = parent(session, nodes.get(0));
        return parent != null && nodes.stream().allMatch(node -> parent(session, node) == parent);
    }

    /**
     * Оборачивает виджеты одним шагом отмены и выбирает контейнер.
     *
     * @param session   сессия
     * @param nodes     виджеты с общим родителем или корневой виджет документа
     * @param container имя типа контейнера
     * @return контейнер; пусто, если обернуть нельзя
     */
    public static Optional<UiNode> wrap(EditorSession session, List<UiNode> nodes, String container) {
        if (!canWrap(session, nodes, container)) return Optional.empty();
        UiNode root = session.document().root();
        String label = "Wrap with " + container;
        if (nodes.get(0) == root) {
            if (!session.apply(WidgetRoot.nest(root, new UiName(root.type().namespace(), container, root.type().prefix()), label))) {
                return Optional.empty();
            }
            session.select(root);
            return Optional.of(root);
        }
        UiNode parent = parent(session, nodes.get(0));
        List<UiNode> ordered = new ArrayList<>(nodes);
        ordered.sort(Comparator.comparingInt(parent.children()::indexOf));
        UiNode wrapper = new UiNode(new UiName(parent.type().namespace(), container, parent.type().prefix()));
        List<Edit> edits = new ArrayList<>();
        // Тело компонента ни к чему не привязано: его место задаёт сам компонент.
        if (!(parent == root && WidgetRoot.isComponent(root))) place(session, ordered, wrapper, edits);
        int index = parent.children().indexOf(ordered.get(0));
        for (int i = 0; i < ordered.size(); i++) edits.add(Edits.move(session.document(), ordered.get(i), wrapper, i));
        edits.add(Edits.addChild(parent, index, wrapper));
        if (!session.apply(Edits.group(label, edits))) return Optional.empty();
        session.select(wrapper);
        return Optional.of(wrapper);
    }

    private static UiNode parent(EditorSession session, UiNode node) {
        UiNode parent = Hierarchy.parentOf(session.document(), node).orElse(null);
        return parent != null && parent.children().contains(node) ? parent : null;
    }

    /**
     * Раздаёт места: что получает контейнер и что теряют виджеты.
     */
    private static void place(EditorSession session, List<UiNode> nodes, UiNode wrapper, List<Edit> edits) {
        UiNode first = nodes.get(0);
        boolean layers = LAYERS.contains(wrapper.type().local());
        if (nodes.size() == 1) {
            for (UiProperty property : Placement.of(first)) {
                wrapper.set(property);
                // Доля считалась от родителя: теперь её занимает контейнер, а виджет занимает весь контейнер.
                edits.add(Placement.set(first, property,
                        Placement.relativeSize(property) ? new UiValue.Literal("100%") : null));
            }
            return;
        }
        List<Anchoring.Mode> modes = nodes.stream().map(node -> Anchoring.mode(session, node)).toList();
        boolean absolute = modes.stream().allMatch(Anchoring.Mode.ABSOLUTE::equals);
        boolean anchored = modes.stream().allMatch(mode -> mode != Anchoring.Mode.NONE);
        if (!anchored) return; // виджеты стояли в потоке: своих мест у них нет, а отступы и доли остаются им
        if (!layers) {
            for (UiProperty property : Placement.of(first))
                if (!Placement.relativeSize(property)) wrapper.set(property);
            for (UiNode node : nodes) {
                for (UiProperty property : Placement.of(node)) {
                    if (!Placement.relativeSize(property)) edits.add(Placement.set(node, property, null));
                }
            }
        } else if (absolute) {
            // Слой во весь родитель: отступы виджетов считаются от тех же краёв, что и раньше.
            wrapper.set("position", "absolute");
            for (String side : List.of("left", "top", "right", "bottom")) wrapper.set(side, "0");
        } else {
            for (UiProperty property : Placement.of(first)) {
                if (property.displayName().startsWith("grid") || property.owner() != null) wrapper.set(property);
            }
            for (UiNode node : nodes) {
                for (UiProperty property : Placement.of(node)) {
                    if (property.displayName().startsWith("grid") || property.owner() != null) {
                        edits.add(Placement.set(node, property, null));
                    }
                }
            }
        }
    }
}
