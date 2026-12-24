package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.edit.NodePath;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.ArrayList;
import java.util.List;

/** Дерево декларации ControlTemplate. Путь остаётся действительным после повторного разбора пакета. */
final class TemplateTree {
    static final NodePath ROOT = NodePath.of(0);
    static final String CONTENT = "Children";
    record Item(NodePath path, UiNode node) {
        String title() {
            String slot = last(path).slot();
            return (slot == null ? "" : slot + " / ")
                    + node.type().local() + node.attributeText("Part").map(p -> "   ·   " + p).orElse("")
                    + node.attributeText("id").map(id -> "  #" + id).orElse("");
        }
    }

    private final UiDocument document;
    final List<Item> items = new ArrayList<>();

    TemplateTree(UiNode declaration) {
        document = UiDocument.of(declaration);
        collect(ROOT, declaration.children().get(0));
    }

    UiNode declaration() { return document.root(); }
    UiNode node(NodePath path) { return path.resolve(document).orElseThrow(); }

    private void collect(NodePath path, UiNode node) {
        items.add(new Item(path, node));
        for (var property : node.properties()) {
            if (property.name().local().equals("Resources") || property.name().local().equals("Template")
                    || !(property.value() instanceof UiValue.Elements elements)) continue;
            int index = 0;
            for (var item : elements.content()) {
                if (item instanceof UiNode child) collect(child(path, property.name().local(), index++), child);
            }
        }
        int index = 0;
        for (UiNode child : node.children()) collect(child(path, null, index++), child);
    }

    private static NodePath child(NodePath parent, String slot, int index) {
        var path = new ArrayList<>(parent.steps());
        path.add(new NodePath.Step(slot, index));
        return new NodePath(path);
    }

    private static NodePath.Step last(NodePath path) {
        return path.steps().get(path.steps().size() - 1);
    }

    static TemplateTree read(String xml) {
        return new TemplateTree(XamlFormat.INSTANCE.read(xml).root());
    }

    /** Повторный разбор даёт добавленным узлам координаты для перехода к первой ошибке. */
    TemplateTree located() {
        return read(XamlFormat.INSTANCE.write(document));
    }

    Item at(SourceLocation location) {
        return items.stream().filter(item -> item.node().location().equals(location)
                || item.node().properties().stream().anyMatch(p -> p.location().equals(location)))
                .findFirst().orElse(null);
    }

    void assign(NodePath path, String part) {
        if (!path.parent().equals(ROOT)) throw new IllegalArgumentException("Only direct children can be parts");
        var selected = node(path);
        String previous = selected.attributeText("Part", "");
        for (var other : node(ROOT).children()) {
            if (other != selected && part.equals(other.attributeText("Part", ""))) {
                if (previous.isEmpty()) other.remove(null, UiName.of("Part"));
                else other.set("Part", previous);
            }
        }
        if (part.equals("Decoration")) selected.remove(null, UiName.of("Part"));
        else selected.set("Part", part);
    }

    void set(NodePath path, String name, String value) {
        var node = node(path);
        if (value == null) node.remove(null, UiName.of(name));
        else node.set(UiProperty.attribute(UiName.of(name), MarkupExtensions.parse(value, null)));
    }

    static List<String> slots(TypeInfo<?> type) {
        List<String> names = new ArrayList<>();
        if (type.acceptsChildren()) names.add(CONTENT);
        for (var slot : type.slots()) if (slot.template() == null) names.add(slot.name());
        return names;
    }

    private static UiProperty slot(UiNode node, String name) {
        return node.properties().stream().filter(p -> p.name().local().equals(name)
                && p.value() instanceof UiValue.Elements).findFirst().orElse(null);
    }

    private static List<UiContent> contents(UiNode node, String name) {
        var property = slot(node, name);
        return property == null ? new ArrayList<>() : new ArrayList<>(((UiValue.Elements) property.value()).content());
    }

    private static void writeSlot(UiNode parent, String name, List<UiContent> items) {
        var previous = slot(parent, name);
        if (items.isEmpty()) {
            if (previous != null) parent.remove(previous.owner(), previous.name());
            return;
        }
        parent.set(new UiProperty(UiName.of(name), previous == null ? parent.type() : previous.owner(),
                new UiValue.Elements(items), UiProperty.Form.ELEMENT, null));
    }

    NodePath add(NodePath path, String slot, TypeInfo<?> childType) {
        var parent = node(path);
        var added = new UiNode(childType.name());
        if (childType.name().local().equals("Label")) added.set("text", "Label");
        if (slot.equals(CONTENT)) {
            parent.add(added);
            return child(path, null, parent.children().size() - 1);
        }
        var items = contents(parent, slot);
        int index = (int) items.stream().filter(UiNode.class::isInstance).count();
        items.add(added);
        writeSlot(parent, slot, items);
        return child(path, slot, index);
    }

    /** Заменяет содержимое одной ветви с сохранением её назначения и геометрии. */
    void replace(NodePath path, TypeInfo<?> type) {
        var old = node(path);
        var replacement = new UiNode(type.name());
        for (var p : old.properties()) {
            if (p.owner() != null || p.value() instanceof UiValue.Elements) continue;
            String name = p.name().local();
            if (name.equals("Part") || type.property(name).isPresent()) replacement.set(p);
        }
        if (type.name().local().equals("Label") && replacement.property("text").isEmpty()) replacement.set("text", "Label");
        splice(path, replacement);
    }

    /** Меняет порядок отрисовки, оставляя комментарии между соседями на месте. */
    NodePath move(NodePath path, int delta) {
        var step = last(path);
        var dest = child(path.parent(), step.slot(), step.index() + delta);
        var first = node(path);
        var second = node(dest);
        var parent = node(path.parent());
        if (step.slot() == null) {
            int a = parent.content().indexOf(first);
            int b = parent.content().indexOf(second);
            parent.remove(first);
            parent.remove(second);
            parent.add(Math.min(a, b), a < b ? second : first);
            parent.add(Math.max(a, b), a < b ? first : second);
        } else {
            var items = contents(parent, step.slot());
            java.util.Collections.swap(items, items.indexOf(first), items.indexOf(second));
            writeSlot(parent, step.slot(), items);
        }
        return dest;
    }

    boolean canMove(NodePath path, int delta) {
        var step = last(path);
        return child(path.parent(), step.slot(), step.index() + delta).resolve(document).isPresent();
    }

    void remove(NodePath path) {
        splice(path, null);
    }

    private void splice(NodePath path, UiNode replacement) {
        if (path.equals(ROOT)) throw new IllegalArgumentException("The root must be a StackPanel");
        var parent = node(path.parent());
        var old = node(path);
        String slot = last(path).slot();
        if (slot == null) {
            int index = parent.content().indexOf(old);
            parent.remove(old);
            if (replacement != null) parent.add(index, replacement);
        } else {
            var items = contents(parent, slot);
            int index = items.indexOf(old);
            if (replacement == null) items.remove(index);
            else items.set(index, replacement);
            writeSlot(parent, slot, items);
        }
    }
}
