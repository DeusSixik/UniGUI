package dev.sixik.unigui.xaml.text;

import dev.sixik.unigui.widgets.interaction.CompletionItem;
import dev.sixik.unigui.widgets.interaction.TokenKind;
import dev.sixik.unigui.xaml.XamlNamespaces;
import dev.sixik.unigui.xaml.animation.AnimationTracks;
import dev.sixik.unigui.xaml.animation.Curves;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.load.StyleVariable;
import dev.sixik.unigui.xaml.logic.GraphCompiler;
import dev.sixik.unigui.xaml.logic.NodeCatalog;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.SlotInfo;
import dev.sixik.unigui.xaml.schema.TypeInfo;
import dev.sixik.unigui.xaml.schema.ValueKind;

import java.util.*;

/**
 * Подсказки продолжения текста: элементы, атрибуты и значения, которые уместны у каретки.
 */
final class XamlCompletion {
    private final XamlScope scope;
    private final XamlText text;
    private final List<CompletionItem> items = new ArrayList<>();
    private int start;
    private int end;

    XamlCompletion(XamlScope scope) {
        this.scope = scope;
        this.text = scope.text;
    }

    private static boolean present(XamlText.Element around, String child) {
        return around.children().stream().anyMatch(element -> element.name().equals(child));
    }

    static String describe(TypeInfo<?> type) {
        String own = type.description();
        if (own.isEmpty()) own = type.acceptsChildren() ? "Can contain other widgets." : "Has no child widgets.";
        return own;
    }

    /**
     * То, ради чего виджет ставят, идёт первым: имя, содержимое, действия, а общее оформление и раскладка — после.
     */
    private static int rank(PropertyInfo<?, ?> property) {
        if (property.name().equals("id")) return 0;
        if (property.category().equals("Content")) return 1;
        if (property.action()) return 2;
        return switch (property.name()) {
            case "width", "height", "padding", "margin", "color", "background", "spacing" -> 3;
            default -> 4;
        };
    }

    static String kind(PropertyInfo<?, ?> property) {
        return switch (property.kind()) {
            case BINDING_OR_ACTION -> "action";
            case RESOURCE_ID -> "resource";
            case SIZE_VALUE -> "size";
            default -> property.kind().name().toLowerCase(Locale.ROOT);
        };
    }

    static String describe(PropertyInfo<?, ?> property, XamlScope scope) {
        StringBuilder result = new StringBuilder(property.description());
        List<String> options = property.kind() == ValueKind.RESOURCE_ID ? List.of() : scope.options(property);
        if (!options.isEmpty() && property.valueType() != Boolean.class) {
            line(result, "Values: " + String.join(", ", options));
        }
        if (!property.defaultValue().isEmpty()) line(result, "Default: " + property.defaultValue());
        return result.toString();
    }

    static void line(StringBuilder target, String line) {
        if (line.isEmpty()) return;
        if (!target.isEmpty()) target.append('\n');
        target.append(line);
    }

    private static List<Value> plain(List<String> values) {
        return values.stream().map(value -> new Value(value, "", "")).toList();
    }

    List<CompletionItem> complete(int caret) {
        XamlText.Place place = text.placeAt(caret);
        start = place.start();
        end = caret;
        switch (place.kind()) {
            case ELEMENT_NAME -> {
                end = Math.max(caret, place.element().nameEnd());
                elements(place.element().parent(), "");
            }
            case CONTENT -> {
                XamlText.Element around = place.element();
                if (around != null && !around.closed()) {
                    add("</" + around.name() + ">", "</" + around.name() + ">", "close", TokenKind.TAG, "");
                }
                elements(around, "<");
            }
            case CLOSING_NAME -> {
                XamlText.Element around = place.element();
                if (around == null) break;
                while (end < text.text().length() && Character.isLetterOrDigit(text.text().charAt(end))) end++;
                boolean closed = text.text().startsWith(">", end);
                add(around.name(), around.name() + (closed ? "" : ">"), "", TokenKind.TAG, "");
            }
            case ATTRIBUTE_NAME -> {
                if (place.attribute() != null) end = Math.max(caret, place.attribute().nameEnd());
                attributes(place.element(), place.attribute());
            }
            case ATTRIBUTE_VALUE -> {
                end = Math.max(caret, place.attribute().valueEnd());
                values(place.attribute());
                // Обычное слово в тексте кнопки не должно вызывать список привязок.
                String typed = text.text().substring(start, caret);
                if (!typed.isEmpty() && !typed.startsWith("{")) {
                    items.removeIf(item -> item.labelPlainText().startsWith("{"));
                }
            }
            default -> {
            }
        }
        return items;
    }

    private void add(String label, String insert, String detail, String kind, String description) {
        items.add(item(label, insert, detail, kind, description));
    }

    private CompletionItem item(String label, String insert, String detail, String kind, String description) {
        return new CompletionItem(label, insert, detail, start, end).kind(kind).describe(description);
    }

    private void elements(XamlText.Element around, String open) {
        XamlVocabulary.Tag tag = XamlVocabulary.of(around).orElse(null);
        if (tag != null) {
            for (String child : tag.children()) {
                if (child.contains(".") && present(around, child)) continue;
                String name = tag.name().equals("Resources") && !child.equals("Style")
                        ? scope.prefix(around, XamlNamespaces.LANGUAGE).orElse("x") + ":" + child : child;
                add(name, open + name, "", TokenKind.KEYWORD,
                        XamlVocabulary.find(child).map(XamlVocabulary.Tag::description).orElse(""));
            }
            if (!tag.holdsWidgets()) return;
        }
        scope.types(around).forEach((name, type) -> add(name, open + name, type.category(), TokenKind.TAG, describe(type)));
        if (around == null) {
            for (String root : List.of("Component", "Struct")) {
                add(root, open + root, "", TokenKind.KEYWORD,
                        XamlVocabulary.find(root).map(XamlVocabulary.Tag::description).orElse(""));
            }
            return;
        }
        if (around.property()) return;
        TypeInfo<?> type = scope.type(around).orElse(null);
        if (type == null) return;
        for (SlotInfo<?> slot : type.slots()) {
            String name = around.name() + "." + slot.name();
            if (!present(around, name)) add(name, open + name, "slot", TokenKind.PROPERTY, slot.description());
        }
        String resources = around.name() + ".Resources";
        String rich = around.name() + ".RichText";
        if (dev.sixik.unigui.xaml.TextRuns.supported(type.javaType()) && !present(around, rich)
                && around.attributes().stream().noneMatch(a -> a.local().equals("text"))) {
            add(rich, open + rich, "", TokenKind.KEYWORD, "Formatted text made of Run elements.");
        }
        if (!present(around, resources)) {
            add(resources, open + resources, "", TokenKind.KEYWORD,
                    XamlVocabulary.find("Resources").map(XamlVocabulary.Tag::description).orElse(""));
        }
    }

    private void attributes(XamlText.Element element, XamlText.Attribute current) {
        Set<String> used = new HashSet<>();
        for (XamlText.Attribute attribute : element.attributes()) if (attribute != current) used.add(attribute.local());
        boolean assigned = current != null && current.end() > current.nameEnd();
        XamlVocabulary.Tag tag = XamlVocabulary.of(element).orElse(null);
        if (tag != null) {
            for (XamlVocabulary.Attribute attribute : tag.attributes()) {
                if (used.contains(attribute.name())) continue;
                attribute(languageName(element, tag, attribute.name()), assigned, "", attribute.description(),
                        !valuesOf(element, tag, attribute.name()).isEmpty());
            }
            if (tag.name().equals("Node")) nodeAttributes(element, used, assigned);
            return;
        }
        TypeInfo<?> type = scope.type(element).orElse(null);
        if (type == null || element.property()) return;
        List<PropertyInfo<?, ?>> properties = new ArrayList<>(type.properties());
        properties.sort(Comparator.comparingInt(XamlCompletion::rank));
        for (PropertyInfo<?, ?> property : properties) {
            if (used.contains(property.name())) continue;
            if (property.name().equals("text") && present(element, element.name() + ".RichText")) continue;
            attribute(property.name(), assigned, kind(property), describe(property, scope),
                    !values(element, property).isEmpty());
        }
        if (!used.contains("Style") && !scope.keys(element, true).isEmpty()) {
            attribute("Style", assigned, "style", "Style from the resources above.", true);
        }
    }

    /**
     * Имя и ключ ресурса пишутся с префиксом языка, если он объявлен.
     */
    private String languageName(XamlText.Element element, XamlVocabulary.Tag tag, String name) {
        boolean language = name.equals("Key") && Set.of("Style", "String", "Color", "Size", "Resource").contains(tag.name())
                || name.equals("Name") && Set.of("Component", "Struct").contains(tag.name());
        if (!language) return name;
        Optional<String> prefix = scope.prefix(element, XamlNamespaces.LANGUAGE);
        if (prefix.isEmpty() && name.equals("Name")) return name;
        return prefix.orElse("x") + ":" + name;
    }

    private void nodeAttributes(XamlText.Element element, Set<String> used, boolean assigned) {
        GraphCompiler.Shape shape = scope.shape(element).orElse(null);
        Set<String> names = new java.util.LinkedHashSet<>();
        if (shape != null) names.addAll(shape.attributes());
        else if (element.value("Type").filter(type -> !type.isBlank()).isPresent()) {
            // Форма ноды ещё не известна, потому что не выбрано главное: имя, цель или свойство.
            NodeCatalog.Entry entry = scope.nodeTypes(element).get(element.value("Type").orElse(""));
            if (entry != null) names.addAll(entry.attributes().keySet());
        }
        for (String name : names) {
            if (!used.contains(name)) {
                attribute(name, assigned, "setting", "", !scope.nodeOptions(element, name).isEmpty());
            }
        }
        if (shape == null) return;
        for (GraphCompiler.Pin pin : shape.pins()) {
            if (pin.input() && !pin.flow() && !used.contains(pin.id()) && !names.contains(pin.id())) {
                attribute(pin.id(), assigned, pin.type(), "Value of the input when no wire is connected.",
                        pin.type().equals("bool"));
            }
        }
    }

    private void attribute(String name, boolean assigned, String detail, String description, boolean choice) {
        CompletionItem item = item(name, assigned ? name : name + "=\"\"", detail, TokenKind.ATTRIBUTE, description);
        items.add(assigned ? item : item.caret(name.length() + 2, choice));
    }

    private void values(XamlText.Attribute attribute) {
        XamlText.Element element = attribute.element();
        XamlVocabulary.Tag tag = XamlVocabulary.of(element).orElse(null);
        if (tag != null) {
            for (Value value : valuesOf(element, tag, attribute.local())) add(value);
            if (tag.name().equals("Run") && attribute.local().equals("text")) {
                for (String kind : List.of("Binding", "Translate", "Icon")) {
                    String expression = "{" + kind + " }";
                    items.add(item(expression, expression, "text", TokenKind.FUNCTION, switch (kind) {
                        case "Translate" -> "Translation key, e.g. {Translate shop.buy}.";
                        case "Icon" -> "Inline texture, e.g. {Icon icons/coin.png}.";
                        default -> "Value provided by Java, e.g. {Binding shop.price}.";
                    }).caret(expression.length() - 1, false));
                }
            }
            return;
        }
        if (attribute.name().equals("Style")) {
            scope.keys(element, true).keySet().forEach(key -> add(new Value(key, "style", "")));
            return;
        }
        PropertyInfo<?, ?> property = scope.property(attribute).orElse(null);
        if (property == null) return;
        values(element, property).forEach(this::add);
        if (property.action()) {
            items.add(item("{Command }", "{Command }", "command", TokenKind.FUNCTION,
                    "Runs a command registered in Java.").caret(9, false));
        } else if (property.bindable()) {
            items.add(item("{Binding }", "{Binding }", "binding", TokenKind.FUNCTION,
                    "Shows a value provided by Java: {Binding player.health}.").caret(9, false));
        }
    }

    private void add(Value value) {
        add(value.text(), value.text(), value.detail(),
                value.text().startsWith("{") ? TokenKind.FUNCTION : TokenKind.CONSTANT, value.description());
    }

    /**
     * Готовые значения свойства: варианты, объявленное в контракте подходящего типа и ресурсы.
     */
    private List<Value> values(XamlText.Element element, PropertyInfo<?, ?> property) {
        List<Value> result = new ArrayList<>();
        if (property.action()) {
            for (XamlScope.Declared event : scope.declared("Event")) {
                if (event.outgoing()) {
                    result.add(new Value("{Raise " + event.name() + "}", "event", event.attribute("Description")));
                }
            }
            return result;
        }
        for (String option : scope.options(property)) {
            result.add(new Value(option, option.equals(property.defaultValue()) ? "default" : "", ""));
        }
        if (property.name().equals("id")) return result;
        for (String kind : List.of("Param", "Var")) {
            for (XamlScope.Declared declared : scope.declared(kind)) {
                if (scope.fits(declared.attribute("Type"), property)) {
                    result.add(new Value("{" + kind + " " + declared.name() + "}", declared.attribute("Type"),
                            declared.attribute("Description")));
                }
            }
        }
        for (XamlScope.Declared function : scope.declared("Function")) {
            String output = XamlScope.outputType(function);
            if (!output.isEmpty() && scope.fits(output, property)) {
                result.add(new Value("{Function " + function.name() + "}", output, function.attribute("Description")));
            }
        }
        scope.keys(element, false).forEach((key, entry) -> {
            String value = entry.closeStart() < 0 ? "" : text.text().substring(entry.tagEnd(), entry.closeStart()).trim();
            try {
                var variable = new StyleVariable(entry.local(), value);
                if (!variable.accepts(property.valueType())) return;
                if (!MarkupExtensions.isExtension(value)) {
                    property.convert(value, dev.sixik.unigui.xaml.schema.LoadContext.DEFAULT);
                }
                result.add(new Value("{StaticResource " + key + "}", value, "Value from the resources above."));
            } catch (RuntimeException unfit) {
                // ресурс другого вида этому свойству не подходит
            }
        });
        return result;
    }

    private List<Value> valuesOf(XamlText.Element element, XamlVocabulary.Tag tag, String attribute) {
        return switch (tag.name() + "." + attribute) {
            case "Run.text" -> {
                List<Value> sources = new ArrayList<>();
                for (String kind : List.of("Param", "Var")) {
                    for (var member : scope.declared(kind)) {
                        sources.add(new Value("{" + kind + " " + member.name() + "}", member.attribute("Type"),
                                member.attribute("Description")));
                    }
                }
                yield sources;
            }
            case "Param.Type", "Var.Type", "Field.Type" -> plain(scope.paramTypes());
            case "Event.Direction" -> List.of(new Value("Out", "", "Sent to the parent."),
                    new Value("In", "", "Called from outside."));
            case "Event.Coalesce", "Function.Pure" -> plain(List.of("true", "false"));
            case "Param.Default", "Var.Default" ->
                    element.value("Type").filter("bool"::equals).isPresent() ? plain(List.of("true", "false")) : List.of();
            case "Wire.From" -> pins(element, false);
            case "Wire.To" -> pins(element, true);
            case "Track.Target" -> plain(scope.ids());
            case "Track.Property" -> element.value("Target").flatMap(scope::widget).flatMap(scope::type)
                    .map(type -> type.properties().stream().filter(AnimationTracks::animatable)
                            .map(property -> new Value(property.name(), kind(property), property.description()))
                            .toList()).orElse(List.of());
            case "Key.Easing" -> plain(Curves.names());
            case "Style.TargetType" -> plain(List.copyOf(scope.types(element).keySet()));
            case "Style.BasedOn" -> plain(scope.keys(element, true).keySet().stream()
                    .filter(key -> !key.equals(element.localValue("Key").orElse(""))).toList());
            case "Setter.Property" -> target(element).map(type -> type.properties().stream()
                    .filter(property -> !property.name().equals("id"))
                    .map(property -> new Value(property.name(), kind(property), property.description()))
                    .toList()).orElse(List.of());
            case "Setter.Value" -> target(element)
                    .flatMap(type -> scope.property(type, element.value("Property").orElse("")))
                    .map(property -> values(element, property)).orElse(List.of());
            default -> tag.name().equals("Node") ? nodeValues(element, attribute) : List.of();
        };
    }

    private Optional<TypeInfo<?>> target(XamlText.Element setter) {
        return setter.parent().value("TargetType").flatMap(name -> scope.type(setter, name.trim()));
    }

    private List<Value> nodeValues(XamlText.Element element, String attribute) {
        if (attribute.equals("Type")) {
            List<Value> result = new ArrayList<>();
            scope.nodeTypes(element).forEach((type, entry) -> result.add(new Value(type, entry.category(), entry.title())));
            return result;
        }
        if (List.of("Id", "X", "Y").contains(attribute)) return List.of();
        List<String> options = scope.nodeOptions(element, attribute);
        if (!options.isEmpty()) return plain(options);
        boolean bool = scope.shape(element).stream().flatMap(shape -> shape.pins().stream())
                .anyMatch(pin -> pin.input() && pin.id().equals(attribute) && pin.type().equals("bool"));
        return bool ? plain(List.of("true", "false")) : List.of();
    }

    private List<Value> pins(XamlText.Element wire, boolean input) {
        List<Value> result = new ArrayList<>();
        for (XamlText.Element node : scope.siblings(wire)) {
            String id = node.value("Id").orElse("");
            scope.shape(node).ifPresent(shape -> shape.pins().stream().filter(pin -> pin.input() == input)
                    .forEach(pin -> result.add(new Value(id + "." + pin.id(), pin.type(), node.value("Type").orElse("")))));
        }
        return result;
    }

    /**
     * Значение атрибута и пояснение к нему.
     */
    private record Value(String text, String detail, String description) {
    }
}
