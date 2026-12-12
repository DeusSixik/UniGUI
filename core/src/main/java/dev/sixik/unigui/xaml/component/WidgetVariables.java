package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.GraphEdits;
import dev.sixik.unigui.xaml.logic.NodeCatalog;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Виджеты, к которым граф обращается по имени: аналог флажка Is Variable в Unreal. Имя — это {@code id} виджета, на
 * него ссылаются ноды {@code Widget.*} атрибутом {@code Target}. Класс только читает документ; переименование вместе с
 * нодами делает {@link Renames#widget}.
 */
public final class WidgetVariables {
    /**
     * Свойства, которыми граф пользуется чаще всего: их предлагают палитра и меню перетаскивания.
     */
    private static final List<String> MAIN = List.of("text", "value", "checked", "selectedIndex", "visibility", "enabled");

    private WidgetVariables() {
    }

    /**
     * @param property имя свойства
     * @return {@code true}, если графы пользуются им чаще остальных
     */
    public static boolean main(String property) {
        return MAIN.contains(property);
    }

    /**
     * @param root корень документа
     * @return именованные виджеты тела в порядке документа
     */
    public static List<UiNode> all(UiNode root) {
        List<UiNode> found = new ArrayList<>();
        WidgetRoot.body(root).ifPresent(body -> collect(body, found));
        return found;
    }

    /**
     * @param node узел виджета
     * @return имя виджета; пусто, если виджет графу не виден
     */
    public static Optional<String> name(UiNode node) {
        return node.attributeText("id").map(String::trim).filter(id -> !id.isEmpty());
    }

    /**
     * @param root корень документа
     * @param name имя
     * @return виджет с этим именем
     */
    public static Optional<UiNode> find(UiNode root, String name) {
        return all(root).stream().filter(node -> name(node).filter(name::equals).isPresent()).findFirst();
    }

    /**
     * Свободное имя для виджета: {@code button1}, {@code button2}…
     *
     * @param root корень документа
     * @param node виджет
     * @return имя, которого в документе ещё нет
     */
    public static String freshName(UiNode root, UiNode node) {
        String type = node.type().local();
        return freshName(used(root), Character.toLowerCase(type.charAt(0)) + type.substring(1));
    }

    /**
     * Даёт новые имена виджетам поддерева, которое вот-вот станет частью документа: копия не должна повторять имена
     * оригинала. {@code buy} становится {@code buy1}.
     *
     * @param root корень документа
     * @param copy корень копии, ещё не вставленной в документ
     */
    public static void renameCopies(UiNode root, UiNode copy) {
        Set<String> used = used(root);
        List<UiNode> copies = new ArrayList<>();
        collect(copy, copies);
        for (UiNode node : copies) {
            String name = name(node).orElseThrow();
            if (used.contains(name)) {
                name = freshName(used, name.replaceAll("[0-9]+$", ""));
                node.set("id", name);
            }
            used.add(name);
        }
    }

    /**
     * Ноды графа, которые перестанут работать без этого поддерева.
     *
     * @param root    корень документа
     * @param subtree удаляемый узел
     * @return места использования: граф событий первым, затем функции
     */
    public static List<Usage> usages(UiNode root, UiNode subtree) {
        List<UiNode> inside = new ArrayList<>();
        collect(subtree, inside);
        Set<String> names = new HashSet<>();
        for (UiNode node : inside) names.add(name(node).orElseThrow());
        return usages(root, names);
    }

    /**
     * @param root  корень документа
     * @param names имена виджетов
     * @return ноды графа событий и функций, которые к ним обращаются
     */
    public static List<Usage> usages(UiNode root, Collection<String> names) {
        if (!WidgetRoot.isComponent(root) || names.isEmpty()) return List.of();
        List<Usage> usages = new ArrayList<>();
        for (String graph : dev.sixik.unigui.xaml.logic.GraphSource.names(root)) {
            for (GraphDefinition.Node node : GraphEdits.read(root, graph).nodes()) {
                if (references(node.type()) && names.contains(node.attributes().get("Target"))) {
                    usages.add(new Usage(graph, node));
                }
            }
        }
        return usages;
    }

    /**
     * Нода, которая обращается к виджету.
     *
     * @param graph имя функции или пустая строка для графа событий
     * @param node  нода
     */
    public record Usage(String graph, GraphDefinition.Node node) {
    }

    /**
     * @param nodeType тип ноды
     * @return {@code true}, если {@code Target} такой ноды — имя виджета
     */
    public static boolean references(String nodeType) {
        return nodeType.startsWith("Widget.");
    }

    /**
     * Описание виджетов для каталога нод: что у каждого можно прочитать, записать и можно ли добавлять ему детей.
     *
     * @param root   корень документа
     * @param schema схема документа
     * @return цели в порядке документа
     */
    public static List<NodeCatalog.Target> targets(UiNode root, Schema schema) {
        List<NodeCatalog.Target> targets = new ArrayList<>();
        for (UiNode node : all(root)) targets.add(target(node, schema));
        return targets;
    }

    /**
     * @param node   именованный виджет
     * @param schema схема документа
     * @return описание виджета для каталога нод
     */
    public static NodeCatalog.Target target(UiNode node, Schema schema) {
        String name = name(node).orElse("");
        TypeInfo<?> type = schema.type(node.type()).orElse(null);
        if (type == null) return new NodeCatalog.Target(name, List.of(), List.of(), List.of(), true);
        List<String> readable = new ArrayList<>();
        List<String> writable = new ArrayList<>();
        for (PropertyInfo<?, ?> property : type.properties()) {
            if (property.action() || property.name().equals("id") || property.name().equals("class")) continue;
            writable.add(property.name());
            if (property.readable()) readable.add(property.name());
        }
        boolean authored = Library.in(schema.library(), () -> Components.find(node.type().local())).isPresent();
        List<String> main = MAIN.stream().filter(writable::contains).toList();
        return new NodeCatalog.Target(name, main, sorted(main, readable), sorted(main, writable), type.acceptsChildren(),
                authored ? node.type().local() : "");
    }

    /**
     * Частые свойства первыми, остальные по алфавиту: в длинном списке нужное видно сразу.
     */
    private static List<String> sorted(List<String> first, List<String> names) {
        List<String> result = new ArrayList<>(first);
        result.retainAll(names);
        names.stream().filter(name -> !result.contains(name)).sorted().forEach(result::add);
        return result;
    }

    private static Set<String> used(UiNode root) {
        Set<String> used = new HashSet<>();
        for (UiNode node : all(root)) used.add(name(node).orElseThrow());
        return used;
    }

    private static String freshName(Set<String> used, String base) {
        for (int i = 1; ; i++) {
            if (!used.contains(base + i)) return base + i;
        }
    }

    /**
     * @param subtree узел дерева
     * @return виджеты с именами внутри узла, вместе с ним самим
     */
    public static List<UiNode> inside(UiNode subtree) {
        List<UiNode> found = new ArrayList<>();
        collect(subtree, found);
        return found;
    }

    private static void collect(UiNode node, List<UiNode> into) {
        if (name(node).isPresent()) into.add(node);
        for (UiProperty property : node.properties()) {
            if (!(property.value() instanceof UiValue.Elements elements)) continue;
            for (UiContent item : elements.content()) if (item instanceof UiNode nested) collect(nested, into);
        }
        for (UiNode child : node.children()) collect(child, into);
    }
}
