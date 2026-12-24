package dev.sixik.unigui.xaml.schema.builtin;

import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.IndexedParts;
import dev.sixik.unigui.xaml.schema.ChildSink;
import dev.sixik.unigui.xaml.schema.Converters;
import dev.sixik.unigui.xaml.schema.Meta;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.SlotInfo;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.List;
import java.util.function.Supplier;

/**
 * Общие приёмы описания встроенных типов.
 */
final class Types {
    /** Для отдельных ключей составного контрола схема и Inspector используют одно описание. */
    static <T extends IndexedParts> TypeInfo.Builder<T> composite(
            TypeInfo.Builder<T> builder, List<StylePart> parts) {
        for (var part : parts) {
            for (var property : part.properties()) {
                partProperty(builder, property.attribute(), property.key());
            }
        }
        return bindableParts(builder, parts);
    }

    /** Для встроенных частей разрешаем однонаправленную привязку с типом XAML-свойства. */
    static <T extends Widget> TypeInfo.Builder<T> bindableParts(TypeInfo.Builder<T> builder, List<StylePart> parts) {
        for (var part : parts) {
            for (var property : part.properties()) {
                for (String attribute : property.attributes()) builder.bindable(attribute);
            }
        }
        return builder.styleParts(parts);
    }

    private static <T extends IndexedParts, V> void partProperty(
            TypeInfo.Builder<T> builder, String name, StyleKey<V> key) {
        var converter = Converters.forType(key.type(), false);
        if (converter == null) throw new IllegalArgumentException("Missing converter for " + key.id());
        builder.property(name, converter, (widget, value) -> widget.partValue(key, key.type().cast(value)),
                Meta.category("Appearance")).reads(name, widget -> widget.partValue(key));
    }

    private Types() {
    }

    /**
     * Начинает описание встроенного типа в {@link Schema#UI_NAMESPACE}.
     *
     * @param name    имя в документе
     * @param type    runtime-класс
     * @param factory фабрика
     * @param <T>     тип виджета
     * @return билдер
     */
    static <T extends Widget> TypeInfo.Builder<T> type(String name, Class<T> type, Supplier<T> factory) {
        return TypeInfo.of(Schema.name(name), type, factory);
    }

    /**
     * Делает тип контейнером: прямые дети и слот {@code Children} добавляются через {@code addChild}, после чего
     * применяются отложенные мутации, чтобы дети были видны сразу после загрузки.
     */
    static <T extends ChildContainer> TypeInfo.Builder<T> panel(TypeInfo.Builder<T> builder) {
        ChildSink<T> children = (parent, child) -> {
            parent.addChild(child);
            parent.applyQueuedMutations();
        };
        return builder.content(children)
                .slot(SlotInfo.many("Children", children, "Child widgets hosted by this container."));
    }

    /**
     * Единственный дочерний виджет как список: пустой, если содержимого нет. Используется как источник детей для
     * типов, у которых {@code children()} возвращает внутренние части, а содержимое лежит в {@code content()}.
     */
    static java.util.List<Widget> optional(Widget content) {
        return content == null ? java.util.List.of() : java.util.List.of(content);
    }

    /**
     * Делает тип хостом одного содержимого: прямой ребёнок и слот {@code Content} идут через один и тот же
     * {@code sink}.
     */
    static <T extends Widget> TypeInfo.Builder<T> singleContent(TypeInfo.Builder<T> builder, ChildSink<T> sink,
                                                                String description) {
        return builder.content(sink).slot(SlotInfo.single("Content", sink, description));
    }
}
