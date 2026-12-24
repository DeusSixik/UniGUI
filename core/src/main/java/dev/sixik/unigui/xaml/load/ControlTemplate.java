package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.schema.Schema;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static dev.sixik.unigui.xaml.load.XamlLoader.fail;

/** Общие правила декларации. Каждый владелец получает отдельное декоративное дерево. */
public abstract sealed class ControlTemplate permits SliderTemplate, ButtonTemplate {
    private final UiNode declaration;
    private final ResourceScope resources;
    private final UiNode visual;
    private final String owner;

    ControlTemplate(UiNode node, Schema schema, ResourceScope resources, String owner,
                    Set<String> allowed, List<String> required) {
        this.owner = owner;
        this.resources = resources;
        if (!node.type().local().equals("ControlTemplate")
                || !node.type().namespace().isEmpty() && !node.type().namespace().equals(Schema.UI_NAMESPACE)
                || !owner.equals(node.attributeText("Target", ""))) {
            throw fail(node.location(), "Expected <ControlTemplate Target=\"" + owner + "\">.");
        }
        var children = node.children();
        if (node.properties().size() != 1 || !node.text().isBlank() || children.size() != 1) {
            throw fail(node.location(), owner + " ControlTemplate requires exactly one StackPanel root and only Target.");
        }
        UiNode root = children.get(0);
        if (schema.type(root.type()).map(t -> t.javaType() != StackPanel.class).orElse(true)) {
            throw fail(root.location(), owner + " ControlTemplate root must be a StackPanel.");
        }
        Set<String> parts = new HashSet<>();
        check(root, schema, allowed, parts, 0);
        for (String part : required) {
            if (!parts.contains(part)) throw fail(node.location(), "Missing " + owner + " part '" + part + "'.");
        }
        declaration = node.copy();
        visual = root.copy();
        for (var child : visual.children()) child.remove(null, UiName.of("Part"));
    }

    private void check(UiNode node, Schema schema, Set<String> allowed, Set<String> parts, int depth) {
        if (depth > 128) throw fail(node.location(), owner + " template is cyclic or too deep.");
        var type = schema.type(node.type()).orElse(null);
        if (type != null && !allowsChild(owner, type.javaType())) {
            throw fail(node.location(), owner + " template cannot contain " + node.type().local() + ".");
        }
        for (var property : node.properties()) {
            if (property.name().local().equals("Part") && property.owner() == null) {
                String name = node.attributeText("Part", "");
                if (depth != 1 || !allowed.contains(name)) {
                    throw fail(property.location(), "Invalid " + owner + " part '" + name + "' directly under StackPanel.");
                }
                if (!parts.add(name)) throw fail(property.location(), "Duplicate " + owner + " part '" + name + "'.");
            }
            // У вложенного Button.Template собственные роли и владелец привязок.
            if (type != null && type.javaType() == Button.class && property.name().local().equals("Template")) continue;
            if (property.value() instanceof UiValue.Elements elements) {
                for (var item : elements.content()) if (item instanceof UiNode child) check(child, schema, allowed, parts, depth + 2);
            }
        }
        for (var child : node.children()) check(child, schema, allowed, parts, depth + 1);
    }

    /** Slider может содержать кнопку. Обратная ссылка и рекурсия владельца запрещены. */
    public static boolean allowsChild(String owner, Class<?> type) {
        return !Slider.class.isAssignableFrom(type) && !(owner.equals("Button") && Button.class.isAssignableFrom(type));
    }

    /** Исходное дерево для сериализации с Part и TemplateBinding. */
    public final UiNode declaration() { return declaration.copy(); }
    final UiNode visual() { return visual; }
    final ResourceScope resources() { return resources; }

    final void validate(Schema schema) {
        var errors = new DocumentValidator(schema).validateTemplate(this, resources);
        if (!errors.isEmpty()) throw new XamlLoadException(errors);
    }

    abstract String checkBinding(UiValue.Extension use, Class<?> type);

    static String bindingName(UiValue.Extension use, String owner, List<String> all, List<String> allowed, Class<?> target) {
        if (!(use.argument("Path", 0) instanceof UiValue.Literal path)
                || use.named().size() + use.positional().size() != 1) {
            throw new IllegalArgumentException("TemplateBinding requires one property of " + owner + ".");
        }
        String name = path.text().trim();
        if (!all.contains(name)) throw new IllegalArgumentException("Unknown " + owner + " TemplateBinding '" + name + "'.");
        if (!allowed.contains(name)) throw new IllegalArgumentException("Cannot bind " + owner + "." + name + " to " + target.getSimpleName());
        return name;
    }
}
