package dev.sixik.unigui.xaml.text;

import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.UiName;
import dev.sixik.unigui.xaml.XamlNamespaces;
import dev.sixik.unigui.xaml.component.ComponentDefinition;
import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.component.Library;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.ResourceCatalog;
import dev.sixik.unigui.xaml.edit.ValueEditing;
import dev.sixik.unigui.xaml.logic.GraphCompiler;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.GraphSource;
import dev.sixik.unigui.xaml.logic.NodeCatalog;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.TypeInfo;
import dev.sixik.unigui.xaml.schema.ValueKind;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Что известно о документе в момент подсказки: типы и свойства виджетов, объявленные имена, ресурсы и ноды.
 *
 * <p>Имена берутся из самого текста, поэтому только что написанный параметр уже виден. Форма нод графа зависит от
 * всего контракта, и для неё служит последний разобранный документ.</p>
 */
final class XamlScope {
    private static final Set<String> NODE_PLACE = Set.of("Id", "Type", "X", "Y", "Comment");

    final XamlText text;
    final Schema schema;
    private final ResourceCatalog resources;
    private final UiDocument document;
    private ComponentDefinition definition;
    private boolean definitionRead;

    /**
     * @param text      разметка
     * @param schema    реестр типов
     * @param document  последний разобранный документ или {@code null}
     * @param resources ресурсы проекта
     */
    XamlScope(XamlText text, Schema schema, UiDocument document, ResourceCatalog resources) {
        this.text = text;
        this.schema = schema;
        this.document = document;
        this.resources = resources == null ? ResourceCatalog.NONE : resources;
    }

    /**
     * @return тип виджета; для property-элемента — тип владельца
     */
    Optional<TypeInfo<?>> type(XamlText.Element element) {
        if (element == null || XamlVocabulary.of(element).isPresent()) return Optional.empty();
        return type(element, element.property() ? ownerName(element.name()) : element.name());
    }

    Optional<TypeInfo<?>> type(XamlText.Element at, String written) {
        int colon = written.indexOf(':');
        String prefix = colon < 0 ? "" : written.substring(0, colon);
        String local = written.substring(colon + 1);
        if (local.isEmpty()) return Optional.empty();
        return schema.type(new UiName(namespace(at, prefix), local, prefix));
    }

    static String ownerName(String propertyElement) {
        return propertyElement.substring(0, propertyElement.lastIndexOf('.'));
    }

    /**
     * Пространство имён префикса в месте элемента; у неизвестного префикса — пустое.
     */
    private static String namespace(XamlText.Element at, String prefix) {
        String attribute = prefix.isEmpty() ? "xmlns" : "xmlns:" + prefix;
        for (XamlText.Element current = at; current != null; current = current.parent()) {
            Optional<String> value = current.value(attribute);
            if (value.isPresent()) return value.get();
        }
        return "";
    }

    /**
     * @return префикс, объявленный для пространства имён; пустая строка — оно основное
     */
    Optional<String> prefix(XamlText.Element at, String namespace) {
        if (namespace.isEmpty() || namespace.equals(Schema.UI_NAMESPACE)) return Optional.of("");
        for (XamlText.Element current = at; current != null; current = current.parent()) {
            for (XamlText.Attribute attribute : current.attributes()) {
                boolean same = attribute.value().equals(namespace)
                        || XamlNamespaces.isLanguage(namespace) && XamlNamespaces.isLanguage(attribute.value());
                if (attribute.name().startsWith("xmlns:") && same) return Optional.of(attribute.name().substring(6));
            }
        }
        return Optional.empty();
    }

    /**
     * @return имена типов, как их пишут в этом месте; типы без объявленного префикса пропускаются
     */
    Map<String, TypeInfo<?>> types(XamlText.Element at) {
        Map<String, TypeInfo<?>> result = new LinkedHashMap<>();
        for (TypeInfo<?> type : schema.types()) {
            prefix(at, type.name().namespace()).ifPresent(prefix ->
                    result.put((prefix.isEmpty() ? "" : prefix + ":") + type.name().local(), type));
        }
        return result;
    }

    Optional<PropertyInfo<?, ?>> property(XamlText.Attribute attribute) {
        TypeInfo<?> type = type(attribute.element()).orElse(null);
        if (type == null) return Optional.empty();
        return property(type, attribute.name());
    }

    Optional<PropertyInfo<?, ?>> property(TypeInfo<?> type, String name) {
        int dot = name.indexOf('.');
        if (dot > 0) return schema.attachedProperty(type, UiName.of(name.substring(0, dot)), name.substring(dot + 1));
        return type.property(name).map(info -> (PropertyInfo<?, ?>) info);
    }

    /**
     * @return конечный список значений свойства; пустой, если значение свободное
     */
    List<String> options(PropertyInfo<?, ?> info) {
        Class<?> type = info.valueType();
        if (type == Boolean.class) return List.of("true", "false");
        if (info.kind() == ValueKind.RESOURCE_ID) return resources.ids(ValueEditing.folderOf(info.name()));
        if (!type.isEnum()) return List.of();
        List<String> options = new ArrayList<>();
        for (Object constant : type.getEnumConstants()) options.add(info.converter().format(constant));
        return options;
    }

    /**
     * @return все {@code id} виджетов
     */
    List<String> ids() {
        Set<String> ids = new LinkedHashSet<>();
        for (XamlText.Element element : text.elements()) {
            if (!element.property() && XamlVocabulary.of(element).isEmpty()) id(element).ifPresent(ids::add);
        }
        return List.copyOf(ids);
    }

    static Optional<String> id(XamlText.Element element) {
        return idAttribute(element).map(XamlText.Attribute::value).map(String::trim).filter(value -> !value.isEmpty());
    }

    static Optional<XamlText.Attribute> idAttribute(XamlText.Element element) {
        return element.attribute("id").or(() -> element.attribute("name")).or(() -> element.attributes().stream()
                .filter(attribute -> attribute.name().contains(":") && attribute.local().equals("Name")).findFirst());
    }

    Optional<XamlText.Element> widget(String id) {
        return text.elements().stream().filter(element -> !element.property() && XamlVocabulary.of(element).isEmpty()
                && id(element).filter(id::equals).isPresent()).findFirst();
    }

    /**
     * @return объявления вида: {@code Param}, {@code Var}, {@code Event}, {@code Function}, {@code Animation}
     */
    List<Declared> declared(String kind) {
        List<Declared> result = new ArrayList<>();
        for (XamlText.Element element : text.elements()) {
            if (!element.local().equals(kind) || XamlVocabulary.of(element).isEmpty()) continue;
            boolean local = kind.equals("Var") && element.parent().local().equals("Function");
            String name = element.localValue("Name").orElse("");
            if (!local && !name.isBlank()) result.add(new Declared(name.trim(), element));
        }
        return result;
    }

    /**
     * Объявление в контракте.
     */
    record Declared(String name, XamlText.Element element) {
        String attribute(String attribute) {
            return element.localValue(attribute).orElse("").trim();
        }

        boolean outgoing() {
            return !attribute("Direction").equalsIgnoreCase("in");
        }
    }

    /**
     * @return подходит ли значение объявленного типа свойству
     */
    boolean fits(String type, PropertyInfo<?, ?> info) {
        try {
            ParamType parsed = Library.in(schema.library(), () -> ParamType.parse(type));
            return parsed.fits(info.valueType())
                    || parsed == ParamType.STRING && ParamType.needsText(info.valueType());
        } catch (IllegalArgumentException unknown) {
            return false;
        }
    }

    /**
     * @return тип параметра, которым можно заполнить свойство
     */
    String paramType(PropertyInfo<?, ?> info) {
        for (String candidate : List.of("bool", "int", "long", "float", "double", "color", "texture", "shader")) {
            if (ParamType.parse(candidate).javaType() == info.valueType()) return candidate;
        }
        return "string";
    }

    /**
     * @return тип единственного выхода функции или пустая строка
     */
    static String outputType(Declared function) {
        String outputs = function.attribute("Outputs");
        if (outputs.isEmpty() || outputs.contains(",") || !function.attribute("Inputs").isEmpty()
                || !function.attribute("Pure").equalsIgnoreCase("true")) return "";
        return outputs.substring(outputs.indexOf(':') + 1).trim();
    }

    /**
     * Ключи ресурсов, видимые в месте элемента.
     *
     * @param style {@code true} — стили, {@code false} — значения
     */
    Map<String, XamlText.Element> keys(XamlText.Element at, boolean style) {
        Map<String, XamlText.Element> result = new LinkedHashMap<>();
        for (XamlText.Element current = at; current != null; current = current.parent()) {
            for (XamlText.Element child : current.children()) {
                if (!child.property() || !child.member().equals("Resources")) continue;
                for (XamlText.Element entry : child.nodes()) {
                    if (entry.local().equals("Style") != style) continue;
                    entry.localValue("Key").filter(key -> !key.isBlank())
                            .ifPresent(key -> result.putIfAbsent(key.trim(), entry));
                }
            }
        }
        return result;
    }

    /**
     * @return последнее разобранное описание виджета
     */
    Optional<ComponentDefinition> definition() {
        if (!definitionRead) {
            definitionRead = true;
            if (document != null) {
                try {
                    definition = ComponentDefinition.parse("component", document);
                } catch (RuntimeException broken) {
                    definition = null; // незаконченный контракт: ноды подскажутся без него
                }
            }
        }
        return Optional.ofNullable(definition);
    }

    private Contract contract() {
        return definition().map(ComponentDefinition::contract).orElseGet(Contract::empty);
    }

    /**
     * @return функция, в графе которой лежит элемент, или {@link GraphSource#EVENTS}
     */
    private static String function(XamlText.Element element) {
        for (XamlText.Element current = element; current != null; current = current.parent()) {
            if (current.local().equals("Function")) return current.localValue("Name").orElse("").trim();
        }
        return GraphSource.EVENTS;
    }

    private GraphDefinition graph(String function) {
        if (function.equals(GraphSource.EVENTS)) {
            return definition().map(ComponentDefinition::graph).orElseGet(GraphDefinition::empty);
        }
        return contract().function(function).map(found -> found.graph()).orElseGet(GraphDefinition::empty);
    }

    private List<NodeCatalog.Target> targets() {
        return document == null ? List.of() : WidgetVariables.targets(document.root(), schema);
    }

    private List<String> customEvents() {
        return text.elements().stream().filter(element -> element.local().equals("Node")
                        && element.value("Type").filter("Event.Custom"::equals).isPresent())
                .flatMap(element -> element.value("Name").stream()).filter(name -> !name.isBlank()).toList();
    }

    /**
     * @return виды нод, доступные графу, в порядке каталога
     */
    Map<String, NodeCatalog.Entry> nodeTypes(XamlText.Element node) {
        Map<String, NodeCatalog.Entry> result = new LinkedHashMap<>();
        for (NodeCatalog.Entry entry : NodeCatalog.entries(contract(), function(node), targets(), customEvents())) {
            result.putIfAbsent(entry.type(), entry);
        }
        return result;
    }

    private static GraphDefinition.Node node(XamlText.Element element) {
        Map<String, String> attributes = new LinkedHashMap<>();
        for (XamlText.Attribute attribute : element.attributes()) {
            if (!NODE_PLACE.contains(attribute.local())) attributes.put(attribute.local(), attribute.value());
        }
        return new GraphDefinition.Node(element.value("Id").orElse("node"), element.value("Type").orElse(""),
                attributes, 0.0f, 0.0f, dev.sixik.unigui.xaml.SourceLocation.UNKNOWN);
    }

    /**
     * @return пины и собственные атрибуты ноды; пусто, если её вид или атрибуты пока не собираются
     */
    Optional<GraphCompiler.Shape> shape(XamlText.Element element) {
        String function = function(element);
        try {
            return Optional.of(GraphCompiler.shape(contract(), function, graph(function), node(element)));
        } catch (RuntimeException incomplete) {
            return Optional.empty();
        }
    }

    /**
     * @return значения атрибута ноды
     */
    List<String> nodeOptions(XamlText.Element element, String attribute) {
        String function = function(element);
        List<String> options = NodeCatalog.attributeOptions(contract(), function, graph(function), node(element),
                attribute, targets(), customEvents());
        return options;
    }

    /**
     * @return ноды того же графа, что и элемент
     */
    List<XamlText.Element> siblings(XamlText.Element element) {
        return element.parent() == null ? List.of() : element.parent().nodes().stream()
                .filter(node -> node.local().equals("Node") && !node.value("Id").orElse("").isBlank()).toList();
    }

    List<String> paramTypes() {
        return Library.in(schema.library(), () -> List.copyOf(ParamType.names()));
    }
}
