package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.schema.Schema;

import java.util.List;
import java.util.Set;

/** Декларация оформления кнопки с отдельными экземплярами для каждого владельца. */
public final class ButtonTemplate extends ControlTemplate {
    private static final List<String> TEXT = List.of("text", "enabled");
    private static final List<String> COLORS = List.of("background", "borderColor", "textColor");
    private static final List<String> ALL = List.of("text", "enabled", "background", "borderColor", "textColor");
    public static final List<String> PARTS = List.of("Background", "Label");

    /** Разбирает самостоятельный ControlTemplate со встроенными типами. */
    public static ButtonTemplate parse(String xml) {
        return compile(XamlFormat.INSTANCE.read(xml).root());
    }

    /** Проверяет дерево и свойства до установки пакета. */
    public static ButtonTemplate compile(UiNode node) {
        return compile(node, ResourceScope.EMPTY);
    }

    /** Проверяет шаблон в словаре пакета, сохраняя ссылки в исходной разметке. */
    public static ButtonTemplate compile(UiNode node, ResourceScope resources) {
        Schema schema = Xaml.defaultSchema();
        var template = new ButtonTemplate(node, schema, resources);
        template.validate(schema);
        return template;
    }

    ButtonTemplate(UiNode node, Schema schema) {
        this(node, schema, ResourceScope.EMPTY);
    }

    private ButtonTemplate(UiNode node, Schema schema, ResourceScope resources) {
        super(node, schema, resources, "Button", Set.copyOf(PARTS), List.of());
    }

    /** Свойства владельца, которые можно привязать к атрибуту заданного типа. */
    public static List<String> bindingProperties(Class<?> target) {
        if (target == String.class) return TEXT;
        if (target == Boolean.class) return List.of("enabled");
        if (ColorView.class.isAssignableFrom(target)) return COLORS;
        return List.of();
    }

    /** Проверяет доступность свойства и совместимость с принимающим атрибутом. */
    public static String binding(UiValue.Extension use, Class<?> target) {
        return bindingName(use, "Button", ALL, bindingProperties(target), target);
    }

    @Override
    String checkBinding(UiValue.Extension use, Class<?> type) {
        return binding(use, type);
    }
}
