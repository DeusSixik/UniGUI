package dev.sixik.unigui.xaml.snapshot;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.component.ComponentHost;
import dev.sixik.unigui.xaml.load.XamlSources;
import dev.sixik.unigui.xaml.schema.*;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;

import java.util.*;

/**
 * Записывает живое дерево виджетов обратно в {@link UiDocument}.
 *
 * <p>Это обратная операция к {@link dev.sixik.unigui.xaml.load.XamlLoader}: {@code load(snapshot(w))} даёт
 * эквивалентное дерево. Никаких таблиц значений по умолчанию не нужно — свойство записывается, только если его
 * текст отличается от того же свойства у свежесозданного виджета этого типа, поэтому результат минимален и
 * всегда согласован с реальным поведением класса.</p>
 *
 * <p>Что не записывается и почему: состояние без геттера или без обратного конвертера (обработчики событий,
 * привязки данных, содержимое, заданное из кода), а также свойства-сокращения ({@code align}, {@code overflow}).
 * О потерях, которые снимок может заметить, сообщают {@link Result#diagnostics()}.</p>
 *
 * <p>Класс потокобезопасен; виджеты нужно читать в том потоке, где ими разрешено управлять.</p>
 */
public final class Snapshotter {
    private final Schema schema;

    /**
     * Создаёт snapshotter.
     *
     * @param schema реестр типов, по которому класс виджета сопоставляется имени и свойствам
     */
    public Snapshotter(Schema schema) {
        if (schema == null) throw new IllegalArgumentException("schema must not be null");
        this.schema = schema;
    }

    /**
     * Записывает дерево, начиная с корня.
     *
     * @param root корневой виджет
     * @return документ и замечания
     * @throws IllegalArgumentException если для класса корня нет типа в схеме
     */
    public Result snapshot(Widget root) {
        if (root == null) throw new IllegalArgumentException("root must not be null");
        Run run = new Run();
        UiNode node = run.node(root, root.getClass().getSimpleName());
        if (node == null) {
            throw new IllegalArgumentException("No XAML type is registered for " + root.getClass().getName());
        }
        run.declareNamespaces(node);
        return new Result(UiDocument.of(node), run.diagnostics);
    }

    /**
     * Результат снимка.
     *
     * @param document    документ; корень соответствует переданному виджету
     * @param diagnostics что в снимке записано неточно или пропущено; пусто, если потерь нет
     */
    public record Result(UiDocument document, List<String> diagnostics) {
        public Result {
            diagnostics = List.copyOf(diagnostics);
        }

        /**
         * @return {@code true}, если снимок не заметил потерь
         */
        public boolean clean() {
            return diagnostics.isEmpty();
        }
    }

    private final class Run {
        private final List<String> diagnostics = new ArrayList<>();
        private final Map<TypeInfo<?>, Map<String, String>> defaults = new IdentityHashMap<>();
        private final Map<String, String> usedNamespaces = new LinkedHashMap<>();

        UiNode node(Widget widget, String path) {
            // Все компоненты — один Java-класс, поэтому тип определяет не класс, а определение компонента.
            Optional<TypeInfo<?>> found = widget instanceof ComponentHost host
                    ? schema.type(host.definition().tag())
                    : schema.typeOf(widget.getClass());
            if (found.isEmpty()) {
                diagnostics.add(path + ": no XAML type is registered for " + widget.getClass().getName()
                        + "; the widget was skipped");
                return null;
            }
            TypeInfo<?> type = found.get();
            if (type.javaType() != widget.getClass()) {
                diagnostics.add(path + ": " + widget.getClass().getSimpleName() + " is saved as its base type "
                        + type.name().local() + "; behaviour added by the subclass is not preserved");
            }
            return build(type, widget, path);
        }

        private <T extends Widget> UiNode build(TypeInfo<T> type, Widget widget, String path) {
            T typed = type.javaType().cast(widget);
            UiNode node = new UiNode(type.name());
            noteNamespace(type.name());

            String id = widget.id();
            if (id != null && !id.isBlank()) node.set("id", id);

            if (XamlSources.find(widget, "Resources").orElse(null) instanceof UiValue.Elements resources) {
                List<UiContent> entries = new ArrayList<>();
                for (var item : resources.content()) {
                    if (item instanceof UiNode entry) {
                        noteNamespaces(entry);
                        for (var property : entry.properties()) noteNamespace(property.name());
                        entries.add(entry.copy());
                    }
                }
                node.set(new UiProperty(UiName.of("Resources"), type.name(),
                        new UiValue.Elements(entries), UiProperty.Form.ELEMENT, null));
            }
            Map<String, String> defaultTexts = defaultsOf(type);
            var sourceText = widget instanceof dev.sixik.unigui.widgets.display.TextWidget label ? label.sourceText()
                    : widget instanceof dev.sixik.unigui.widgets.interaction.ButtonBase<?> button ? button.richText() : null;
            if (XamlSources.find(widget, TextRuns.MEMBER).orElse(null) instanceof UiValue.Elements elements) {
                List<UiContent> copy = new ArrayList<>();
                for (var item : elements.content()) if (item instanceof UiNode run) copy.add(run.copy());
                node.set(new UiProperty(UiName.of(TextRuns.MEMBER), type.name(), new UiValue.Elements(copy),
                        UiProperty.Form.ELEMENT, null));
            } else if (sourceText != null && !sourceText.hasInlineContent() && XamlSources.find(widget, "text").isEmpty()) {
                var runs = TextRuns.snapshot(sourceText);
                if (runs.formatted()) node.set(new UiProperty(UiName.of(TextRuns.MEMBER), type.name(),
                        runs.elements(), UiProperty.Form.ELEMENT, null));
            }
            for (PropertyInfo<? super T, ?> property : type.properties()) {
                if (property.name().equals("text") && TextRuns.property(node) != null) continue;
                // Выражение привязки или команды, которым свойство было задано, важнее его текущего значения.
                UiValue source = XamlSources.find(widget, property.name()).orElse(null);
                if (source != null && !property.name().equals("id")) {
                    node.set(UiProperty.attribute(UiName.of(property.name()), source));
                    continue;
                }
                if (!property.writable() || property.name().equals("id")) continue;
                String text;
                try {
                    text = property.readText(typed);
                } catch (RuntimeException failure) {
                    diagnostics.add(path + ": cannot read '" + property.name() + "': " + failure.getMessage());
                    continue;
                }
                if (text == null || text.equals(defaultTexts.get(property.name()))) continue;
                node.set(UiProperty.attribute(property.name(), text));
            }

            if (widget instanceof SurfaceWidget<?> surface) writeShaderParameters(node, type, surface, path);
            writeSlots(node, type, typed, path);

            if (!type.canExportChildren()) {
                diagnostics.add(path + ": children of " + type.name().local()
                        + " cannot be read back from the widget and were not saved");
                return node;
            }
            // Дети, добавленные из кода, до первого layout стоят в очереди.
            if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
            int index = 0;
            for (Widget child : type.exportChildren(typed)) {
                String label = (child.id() == null || child.id().isBlank())
                        ? child.getClass().getSimpleName() + "[" + index + "]" : "#" + child.id();
                UiNode childNode = node(child, path + "/" + label);
                if (childNode != null) node.add(childNode);
                index++;
            }
            return node;
        }

        private void writeShaderParameters(UiNode node, TypeInfo<?> type, SurfaceWidget<?> surface, String path) {
            Map<String, Object> values = surface.shaderParameters();
            Set<String> sources = XamlSources.names(surface);
            if (values.isEmpty() && sources.isEmpty()) return;
            Set<String> keys = new TreeSet<>(values.keySet());
            for (String name : sources) {
                if (ShaderParameterProperties.isParameter(name)) {
                    keys.add(name.substring(ShaderParameterProperties.PREFIX.length()));
                }
            }
            for (String key : keys) {
                String name = ShaderParameterProperties.PREFIX + key;
                if (type.property(name).isEmpty()) {
                    diagnostics.add(path + ": cannot export shader parameter '" + name + "'.");
                    continue;
                }
                UiValue value = XamlSources.find(surface, name).orElse(null);
                if (value == null) value = new UiValue.Literal(ShaderParameterProperties.format(values.get(key)));
                node.set(new UiProperty(UiName.of(key), UiName.of(ShaderParameterProperties.OWNER), value,
                        UiProperty.Form.ATTRIBUTE, null));
            }
        }

        /** Шаблоны и именованные части сохраняются отдельно от прямых детей. */
        private <T extends Widget> void writeSlots(UiNode node, TypeInfo<T> type, T widget, String path) {
            for (SlotInfo<T> slot : type.slots()) {
                List<UiContent> contents;
                if (slot.reader() != null) {
                    List<Widget> children = slot.reader().apply(widget);
                    if (children.isEmpty()) continue;
                    contents = new ArrayList<>(children.size());
                    for (Widget child : children) {
                        UiNode content = node(child, path + "." + slot.name());
                        if (content != null) contents.add(content);
                    }
                    if (contents.isEmpty()) continue;
                } else if (slot.template() != null) {
                    Template template = slot.template().current(widget);
                    if (template == null) continue;
                    UiNode content = template.node().copy();
                    noteNamespaces(content);
                    contents = List.of(content);
                } else {
                    continue;
                }
                node.set(new UiProperty(UiName.of(slot.name()), type.name(),
                        new UiValue.Elements(contents), UiProperty.Form.ELEMENT, null));
            }
        }

        private void noteNamespaces(UiNode node) {
            noteNamespace(node.type());
            for (UiNode child : node.children()) noteNamespaces(child);
        }

        /**
         * Тексты свойств у свежесозданного виджета типа: всё, что совпало с ними, в документ не пишется.
         */
        private <T extends Widget> Map<String, String> defaultsOf(TypeInfo<T> type) {
            return defaults.computeIfAbsent(type, key -> {
                Map<String, String> texts = new Object2ObjectOpenHashMap<>();
                T fresh;
                try {
                    fresh = type.create();
                } catch (RuntimeException failure) {
                    diagnostics.add(type.name().local() + ": cannot create a default instance to detect defaults ("
                            + failure.getMessage() + "); every readable property was saved");
                    return texts;
                }
                for (PropertyInfo<? super T, ?> property : type.properties()) {
                    if (!property.writable()) continue;
                    try {
                        String text = property.readText(fresh);
                        if (text != null) texts.put(property.name(), text);
                    } catch (RuntimeException ignored) {
                        // Нечитаемое значение по умолчанию просто не участвует в сравнении.
                    }
                }
                return texts;
            });
        }

        private void noteNamespace(UiName name) {
            if (name.namespace().isEmpty() || name.namespace().equals(Schema.UI_NAMESPACE)) return;
            if (!name.prefix().isEmpty()) usedNamespaces.putIfAbsent(name.prefix(), name.namespace());
        }

        /**
         * Объявляет на корне префиксы всех namespace, которые встретились в документе.
         */
        void declareNamespaces(UiNode root) {
            usedNamespaces.forEach(root::declareNamespace);
        }
    }
}
