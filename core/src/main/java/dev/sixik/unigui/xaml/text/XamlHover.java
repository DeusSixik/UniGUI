package dev.sixik.unigui.xaml.text;

import dev.sixik.unigui.widgets.interaction.CodeHover;
import dev.sixik.unigui.xaml.logic.NodeCatalog;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.SlotInfo;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Описание элемента, атрибута или значения под указателем.
 */
final class XamlHover {
    private static final Pattern REFERENCE = Pattern.compile("\\{(Param|Var|Raise|Function|StaticResource)\\s+(\\w+)\\s*}");

    private final XamlScope scope;

    XamlHover(XamlScope scope) {
        this.scope = scope;
    }

    Optional<CodeHover> at(int index) {
        XamlText.Place place = scope.text.placeAt(index + 1);
        XamlText.Element element = place.element();
        if (element == null) return Optional.empty();
        return switch (place.kind()) {
            case ELEMENT_NAME -> element(element, element.start() + 1);
            case CLOSING_NAME -> element(element, place.start());
            case ATTRIBUTE_NAME -> place.attribute() == null ? Optional.empty() : attribute(place.attribute());
            case ATTRIBUTE_VALUE -> value(place.attribute()).or(() -> attribute(place.attribute()));
            default -> Optional.empty();
        };
    }

    private Optional<CodeHover> element(XamlText.Element element, int start) {
        int end = start + element.name().length();
        XamlVocabulary.Tag tag = XamlVocabulary.of(element).orElse(null);
        if (tag != null) return Optional.of(new CodeHover(element.name(), tag.description(), start, end));
        TypeInfo<?> type = scope.type(element).orElse(null);
        if (type == null) return Optional.empty();
        if (element.property()) {
            for (SlotInfo<?> slot : type.slots()) {
                if (slot.name().equals(element.member())) {
                    return Optional.of(new CodeHover(element.name(), slot.description(), start, end));
                }
            }
            return scope.property(type, element.member())
                    .map(info -> new CodeHover(element.name(), XamlCompletion.describe(info, scope), start, end));
        }
        return Optional.of(new CodeHover(element.name() + " — " + type.category(), XamlCompletion.describe(type), start, end));
    }

    private Optional<CodeHover> attribute(XamlText.Attribute attribute) {
        int start = attribute.start();
        int end = attribute.nameEnd();
        XamlVocabulary.Tag tag = XamlVocabulary.of(attribute.element()).orElse(null);
        if (tag != null) {
            return tag.attribute(attribute.local())
                    .map(known -> new CodeHover(attribute.name(), known.description(), start, end));
        }
        PropertyInfo<?, ?> property = scope.property(attribute).orElse(null);
        if (property == null) return Optional.empty();
        return Optional.of(new CodeHover(attribute.name() + ": " + XamlCompletion.kind(property),
                XamlCompletion.describe(property, scope), start, end));
    }

    private Optional<CodeHover> value(XamlText.Attribute attribute) {
        int start = attribute.valueStart();
        int end = attribute.valueEnd();
        if (attribute.local().equals("Type") && attribute.element().local().equals("Node")) {
            NodeCatalog.Entry entry = scope.nodeTypes(attribute.element()).get(attribute.value());
            return entry == null ? Optional.empty()
                    : Optional.of(new CodeHover(entry.title(), entry.category(), start, end));
        }
        Matcher reference = REFERENCE.matcher(attribute.value());
        if (!reference.matches()) return Optional.empty();
        String kind = reference.group(1);
        String name = reference.group(2);
        if (kind.equals("StaticResource")) {
            XamlText.Element entry = scope.keys(attribute.element(), false).get(name);
            if (entry == null || entry.closeStart() < 0) return Optional.empty();
            return Optional.of(new CodeHover(name, scope.text.text().substring(entry.tagEnd(), entry.closeStart()),
                    start, end));
        }
        List<XamlScope.Declared> declared = scope.declared(kind.equals("Raise") ? "Event" : kind);
        for (XamlScope.Declared candidate : declared) {
            if (!candidate.name().equals(name)) continue;
            String signature = switch (kind) {
                case "Raise" -> "Event " + name + "(" + candidate.attribute("Args") + ")";
                case "Function" -> "Function " + name + " → " + candidate.attribute("Outputs");
                default -> kind + " " + name + ": " + candidate.attribute("Type");
            };
            StringBuilder body = new StringBuilder(candidate.attribute("Description"));
            if (!candidate.attribute("Default").isEmpty()) {
                XamlCompletion.line(body, "Default: " + candidate.attribute("Default"));
            }
            return Optional.of(new CodeHover(signature, body.toString(), start, end));
        }
        return Optional.empty();
    }
}
