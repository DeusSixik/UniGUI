package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.schema.Schema;

import java.util.List;
import java.util.Set;

/** Декларация оформления ползунка с отдельными экземплярами для каждого владельца. */
public final class SliderTemplate extends ControlTemplate {
    private static final List<String> TEXT = List.of("value", "min", "max", "step", "enabled");
    private static final List<String> COLORS = List.of("trackColor", "fillColor", "knobColor");
    private static final List<String> ALL = List.of("value", "min", "max", "step", "enabled", "trackColor", "fillColor", "knobColor");
    public static final List<String> PARTS = List.of("Track", "Fill", "Thumb");

    /** Разбирает самостоятельный ControlTemplate со встроенными типами. */
    public static SliderTemplate parse(String xml) {
        return compile(XamlFormat.INSTANCE.read(xml).root());
    }

    /** Проверяет дерево и свойства до установки пакета. */
    public static SliderTemplate compile(UiNode node) {
        return compile(node, ResourceScope.EMPTY);
    }

    /** Проверяет шаблон в словаре пакета, сохраняя ссылки в исходной разметке. */
    public static SliderTemplate compile(UiNode node, ResourceScope resources) {
        Schema schema = Xaml.defaultSchema();
        var template = new SliderTemplate(node, schema, resources);
        template.validate(schema);
        return template;
    }

    SliderTemplate(UiNode node, Schema schema) {
        this(node, schema, ResourceScope.EMPTY);
    }

    private SliderTemplate(UiNode node, Schema schema, ResourceScope resources) {
        super(node, schema, resources, "Slider", Set.copyOf(PARTS), List.of("Track", "Thumb"));
    }

    /** Свойства владельца, которые можно привязать к атрибуту заданного типа. */
    public static List<String> bindingProperties(Class<?> target) {
        if (target == String.class) return TEXT;
        if (target == Boolean.class) return List.of("enabled");
        if (target == Float.class) return List.of("value", "min", "max", "step");
        if (ColorView.class.isAssignableFrom(target)) return COLORS;
        return List.of();
    }

    /** Проверяет доступность свойства и совместимость с принимающим атрибутом. */
    public static String binding(UiValue.Extension use, Class<?> target) {
        return bindingName(use, "Slider", ALL, bindingProperties(target), target);
    }

    @Override
    String checkBinding(UiValue.Extension use, Class<?> type) {
        return binding(use, type);
    }
}
