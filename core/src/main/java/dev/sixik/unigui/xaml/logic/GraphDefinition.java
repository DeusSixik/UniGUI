package dev.sixik.unigui.xaml.logic;

import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.load.XamlLoadException;

import java.util.*;
import java.util.function.BiFunction;
import java.util.regex.Pattern;

/**
 * Граф поведения компонента, как он записан в документе: ноды и провода без смысла.
 *
 * <pre>{@code
 * <Component.Graph>
 *   <Node Id="onRename" Type="Event.Rename" X="0" Y="0"/>
 *   <Node Id="set" Type="Param.Set" Name="Title"/>
 *   <Wire From="onRename.then" To="set.exec"/>
 *   <Wire From="onRename.title" To="set.value"/>
 * </Component.Graph>
 * }</pre>
 *
 * <p>У ноды обязательны {@code Id} и {@code Type}; {@code X} и {@code Y} — положение в редакторе и на исполнение не
 * влияют; остальные атрибуты — значения входов по умолчанию либо параметры типа ({@code Name}, {@code Function}).
 * Что значит каждый тип и какие у него пины, определяет {@link GraphCompiler}.</p>
 */
public final class GraphDefinition {
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final Set<String> TRIMMED = Set.of("Id", "Type", "X", "Y", "Width", "Height", "From", "To", "Name",
            "Of", "Count", "Op", "ValueType", "Args", "Target", "Property", "Struct", "Field", "Component", "Event",
            "Handler");
    private static final Set<String> RESERVED = Set.of("Id", "Type", "X", "Y", "Comment");
    private final List<Node> nodes;
    private final List<Wire> wires;
    private final List<Comment> comments;

    GraphDefinition(List<Node> nodes, List<Wire> wires) {
        this(nodes, wires, List.of());
    }

    private GraphDefinition(List<Node> nodes, List<Wire> wires, List<Comment> comments) {
        this.comments = List.copyOf(comments);
        this.nodes = List.copyOf(nodes);
        this.wires = List.copyOf(wires);
    }

    /**
     * @return пустой граф
     */
    public static GraphDefinition empty() {
        return new GraphDefinition(List.of(), List.of());
    }

    /**
     * Читает элемент {@code Component.Graph}.
     *
     * @param property свойство-элемент с нодами и проводами
     * @param fail     создаёт исключение с позицией и сообщением
     * @return граф
     * @throws XamlLoadException если разметка нарушает правила
     */
    public static GraphDefinition read(UiProperty property,
                                       BiFunction<SourceLocation, String, XamlLoadException> fail) {
        if (property.value() instanceof UiValue.Literal matchedLiteral1 && matchedLiteral1.text().isBlank()) {
            return empty();
        }
        if (!(property.value() instanceof UiValue.Elements matchedElements2)) {
            throw fail.apply(property.location(), "Component.Graph must contain <Node> and <Wire> elements.");
        }
        return read(matchedElements2.content(), property.location(), "Component.Graph", Set.of(), fail);
    }

    /**
     * Читает граф из списка элементов.
     *
     * @param content  элементы
     * @param location место графа в документе
     * @param owner    чей это граф: имя для сообщений
     * @param skipped  элементы, которые читает владелец графа
     * @param fail     создаёт исключение загрузки
     * @return граф
     */
    public static GraphDefinition read(List<UiContent> content, SourceLocation location, String owner,
                                       Set<String> skipped,
                                       BiFunction<SourceLocation, String, XamlLoadException> fail) {
        List<Comment> comments = new ArrayList<>();
        List<Node> nodes = new ArrayList<>();
        List<Wire> wires = new ArrayList<>();
        Map<String, Node> byId = new LinkedHashMap<>();
        for (UiContent item : content) {
            if (item instanceof UiContent.Text text) {
                if (!text.blank()) throw fail.apply(location, owner + " cannot contain text.");
                continue;
            }
            if (!(item instanceof UiNode element) || skipped.contains(element.type().local())) continue;
            switch (element.type().local()) {
                case "Node" -> {
                    Node node = readNode(element, fail);
                    if (byId.putIfAbsent(node.id(), node) != null) {
                        throw fail.apply(element.location(), "Duplicate graph node id '" + node.id() + "'.");
                    }
                    nodes.add(node);
                }
                case "Wire" -> wires.add(readWire(element, fail));
                case "Comment" -> comments.add(readComment(element, fail));
                default -> throw fail.apply(element.location(), owner + " can hold <Node>, <Wire> and <Comment>, got <"
                        + element.type().qualified() + ">.");
            }
        }
        return new GraphDefinition(nodes, wires, comments);
    }

    private static Comment readComment(UiNode element, BiFunction<SourceLocation, String, XamlLoadException> fail) {
        Map<String, String> values = attributes(element, fail);
        return new Comment(required(element, values, "Id", fail), values.getOrDefault("Text", ""),
                number(element, values, "X", fail), number(element, values, "Y", fail),
                number(element, values, "Width", fail), number(element, values, "Height", fail));
    }

    private static Node readNode(UiNode element, BiFunction<SourceLocation, String, XamlLoadException> fail) {
        Map<String, String> values = attributes(element, fail);
        String id = required(element, values, "Id", fail);
        if (!IDENTIFIER.matcher(id).matches()) {
            throw fail.apply(element.location(), "Graph node id '" + id + "' must be letters, digits and underscores.");
        }
        String type = required(element, values, "Type", fail);
        float x = number(element, values, "X", fail);
        float y = number(element, values, "Y", fail);
        Map<String, String> rest = new LinkedHashMap<>(values);
        RESERVED.forEach(rest::remove);
        return new Node(id, type, rest, x, y, element.location());
    }

    private static Wire readWire(UiNode element, BiFunction<SourceLocation, String, XamlLoadException> fail) {
        Map<String, String> values = attributes(element, fail);
        String from = required(element, values, "From", fail);
        String to = required(element, values, "To", fail);
        for (String key : values.keySet()) {
            if (!key.equals("From") && !key.equals("To")) {
                throw fail.apply(element.location(), "Unknown attribute '" + key + "' on <Wire>. Allowed: From, To.");
            }
        }
        String[] source = endpoint(element, from, "From", fail);
        String[] target = endpoint(element, to, "To", fail);
        return new Wire(source[0], source[1], target[0], target[1], element.location());
    }

    private static String[] endpoint(UiNode element, String text, String attribute,
                                     BiFunction<SourceLocation, String, XamlLoadException> fail) {
        int dot = text.indexOf('.');
        if (dot <= 0 || dot == text.length() - 1) {
            throw fail.apply(element.location(), attribute + "=\"" + text + "\" must look like node.pin.");
        }
        return new String[]{text.substring(0, dot), text.substring(dot + 1)};
    }

    private static Map<String, String> attributes(UiNode element,
                                                  BiFunction<SourceLocation, String, XamlLoadException> fail) {
        Map<String, String> values = new LinkedHashMap<>();
        for (UiProperty property : element.properties()) {
            boolean plain = property.name().namespace().isEmpty() || XamlNamespaces.isLanguage(property.name().namespace());
            if (property.owner() != null || !plain || !(property.value() instanceof UiValue.Literal matchedLiteral3)) {
                throw fail.apply(property.location(), "<" + element.type().local() + "> only takes plain attributes, got '"
                        + property.displayName() + "'.");
            }
            String name = property.name().local();
            // Пробелы в значении пина значимы: « монет» после числа. У служебных атрибутов они всегда случайны.
            if (values.putIfAbsent(name, TRIMMED.contains(name) ? matchedLiteral3.text().trim() : matchedLiteral3.text()) != null) {
                throw fail.apply(property.location(), "Attribute '" + property.name().local() + "' is set twice.");
            }
        }
        if (!element.children().isEmpty()) {
            throw fail.apply(element.children().get(0).location(), "<" + element.type().local() + "> cannot contain elements.");
        }
        return values;
    }

    private static String required(UiNode element, Map<String, String> values, String name,
                                   BiFunction<SourceLocation, String, XamlLoadException> fail) {
        String value = values.get(name);
        if (value == null || value.isEmpty()) {
            throw fail.apply(element.location(), "<" + element.type().local() + "> requires " + name + ".");
        }
        return value;
    }

    private static float number(UiNode element, Map<String, String> values, String name,
                                BiFunction<SourceLocation, String, XamlLoadException> fail) {
        String text = values.get(name);
        if (text == null || text.isEmpty()) return 0.0f;
        try {
            return Float.parseFloat(text);
        } catch (NumberFormatException failure) {
            throw fail.apply(element.location(), name + "=\"" + text + "\" is not a number.");
        }
    }

    /**
     * @return ноды по порядку документа
     */
    public List<Node> nodes() {
        return nodes;
    }

    /**
     * @return провода по порядку документа
     */
    public List<Wire> wires() {
        return wires;
    }

    /**
     * @return комментарии-рамки; на работу графа не влияют
     */
    public List<Comment> comments() {
        return comments;
    }

    /**
     * @return {@code true}, если в графе нет нод
     */
    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    /**
     * Комментарий-рамка вокруг нод.
     *
     * @param id     идентификатор
     * @param text   подпись
     * @param x      положение
     * @param y      положение
     * @param width  ширина
     * @param height высота
     */
    public record Comment(String id, String text, float x, float y, float width, float height) {
    }

    /**
     * Нода графа.
     *
     * @param id         идентификатор в пределах графа
     * @param type       тип ноды ({@code Event.Buy}, {@code Flow.Branch}, {@code Call.shop.buy}…)
     * @param attributes остальные атрибуты как текст
     * @param x          положение в редакторе
     * @param y          положение в редакторе
     * @param location   позиция в документе
     */
    public record Node(String id, String type, Map<String, String> attributes, float x, float y,
                       SourceLocation location) {
        public Node {
            attributes = Map.copyOf(attributes);
        }
    }

    /**
     * Провод от выходного пина к входному.
     *
     * @param fromNode нода-источник
     * @param fromPort выходной пин
     * @param toNode   нода-приёмник
     * @param toPort   входной пин
     * @param location позиция в документе
     */
    public record Wire(String fromNode, String fromPort, String toNode, String toPort, SourceLocation location) {
    }
}
