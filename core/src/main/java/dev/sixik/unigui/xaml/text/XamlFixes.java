package dev.sixik.unigui.xaml.text;

import dev.sixik.unigui.widgets.interaction.CodeAction;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Исправления проблемного места. Причина определяется заново по разметке и схеме, а не по тексту замечания: сообщения
 * пишутся для людей и могут меняться.
 */
final class XamlFixes {
    private static final Pattern REFERENCE = Pattern.compile("\\{(Param|Var|Raise|Function|StaticResource)\\s+(\\w+)\\s*}");
    private static final int SUGGESTIONS = 3;

    private final XamlScope scope;
    private final XamlText text;
    private final String source;
    private final List<CodeAction> actions = new ArrayList<>();

    XamlFixes(XamlScope scope) {
        this.scope = scope;
        this.text = scope.text;
        this.source = text.text();
    }

    /**
     * Исправления для места, на которое указывает замечание.
     *
     * @param offset позиция замечания
     * @return исправления, лучшее первым
     */
    List<CodeAction> at(int offset) {
        if (source.startsWith("</", offset)) {
            closingTag(offset);
            return actions;
        }
        XamlText.Element element = text.elementStartingAt(offset).orElse(null);
        if (element != null) {
            element(element);
            return actions;
        }
        text.attributeAt(offset).ifPresent(this::attribute);
        return actions;
    }

    private void replace(String title, int start, int end, String replacement) {
        actions.add(CodeAction.replace(title, start, end, replacement));
    }

    /**
     * Закрывающий тег, который не подходит открытому элементу.
     */
    private void closingTag(int offset) {
        XamlText.Element open = text.elements().stream()
                .filter(element -> element.terminated() && !element.selfClosing() && element.start() < offset
                        && (element.closeStart() < 0 || element.closeStart() > offset) && element.end() >= offset)
                .reduce((first, second) -> second).orElse(null);
        int nameEnd = offset + 2;
        while (nameEnd < source.length() && !Character.isWhitespace(source.charAt(nameEnd))
                && "<>/".indexOf(source.charAt(nameEnd)) < 0) nameEnd++;
        int end = nameEnd < source.length() && source.charAt(nameEnd) == '>' ? nameEnd + 1 : nameEnd;
        if (open == null) {
            replace("Remove the extra closing tag", offset, end, "");
            return;
        }
        if (!open.closed()) {
            // Чужой тег закрывает кого-то снаружи — скорее всего, забыт свой, а не написан неверный.
            String name = source.substring(offset + 2, nameEnd);
            boolean outer = false;
            for (XamlText.Element parent = open.parent(); parent != null; parent = parent.parent()) {
                outer |= parent.name().equals(name);
            }
            if (outer) close(open, offset);
        }
        replace("Change to </" + open.name() + ">", offset, end, "</" + open.name() + ">");
    }

    private void close(XamlText.Element element, int limit) {
        if (!element.terminated()) {
            replace("Close <" + element.name() + ">", lastSolid(element.start(), limit), lastSolid(element.start(), limit), "/>");
            return;
        }
        int at = lastSolid(element.tagEnd(), limit);
        if (at == element.tagEnd()) {
            replace("Close <" + element.name() + ">", element.tagEnd() - 1, element.tagEnd(), "/>");
            return;
        }
        boolean multiline = source.substring(element.tagEnd(), at).indexOf('\n') >= 0;
        replace("Close <" + element.name() + ">", at, at,
                (multiline ? "\n" + text.indentAt(element.start()) : "") + "</" + element.name() + ">");
    }

    /**
     * Позиция за последним непробельным символом перед границей.
     */
    private int lastSolid(int from, int limit) {
        int at = limit;
        while (at > from && Character.isWhitespace(source.charAt(at - 1))) at--;
        return at;
    }

    private void element(XamlText.Element element) {
        if (!element.closed()) close(element, element.end());
        XamlVocabulary.Tag tag = XamlVocabulary.of(element).orElse(null);
        if (tag != null) {
            languageElement(element, tag);
            return;
        }
        if (element.property()) {
            TypeInfo<?> owner = scope.type(element).orElse(null);
            if (owner == null) return;
            List<String> slots = new ArrayList<>(owner.slots().stream().map(slot -> slot.name()).toList());
            slots.add("Resources");
            for (String slot : similar(element.member(), slots)) {
                rename(element, XamlScope.ownerName(element.name()) + "." + slot);
            }
            return;
        }
        XamlVocabulary.Tag parent = XamlVocabulary.of(element.parent()).orElse(null);
        List<String> names = new ArrayList<>();
        if (parent != null) names.addAll(parent.children());
        if (parent == null || parent.holdsWidgets()) {
            if (scope.type(element).isPresent()) {
                duplicateId(element);
                return;
            }
            names.addAll(scope.types(element.parent()).keySet());
        }
        for (String name : similar(element.name(), names)) rename(element, name);
        if (element.closed()) replace("Remove <" + element.name() + ">", lineStart(element.start()), element.end(), "");
    }

    private void rename(XamlText.Element element, String name) {
        List<CodeAction.Edit> edits = new ArrayList<>();
        edits.add(new CodeAction.Edit(element.start() + 1, element.nameEnd(), name));
        if (element.closeStart() >= 0) {
            int at = element.closeStart() + 2;
            edits.add(new CodeAction.Edit(at, at + element.name().length(), name));
        }
        actions.add(new CodeAction("Change to <" + name + ">", edits));
    }

    private void duplicateId(XamlText.Element element) {
        XamlText.Attribute id = XamlScope.idAttribute(element).orElse(null);
        if (id == null || id.valueStart() < 0) return;
        String name = id.value().trim();
        boolean taken = text.elements().stream().anyMatch(other -> other != element && !other.property()
                && XamlVocabulary.of(other).isEmpty() && XamlScope.id(other).filter(name::equals).isPresent());
        if (!taken || name.isEmpty()) return;
        List<String> ids = scope.ids();
        int number = 2;
        while (ids.contains(name + number)) number++;
        replace("Rename to '" + name + number + "'", id.valueStart(), id.valueEnd(), name + number);
    }

    private void languageElement(XamlText.Element element, XamlVocabulary.Tag tag) {
        if (!tag.name().equals("Node") && !tag.name().equals("Track")) return;
        // Замечания графа и анимаций указывают на элемент целиком; виновата обычно ссылка на виджет.
        for (String name : List.of("Type", "Target", "Name", "Property")) {
            XamlText.Attribute attribute = element.attribute(name).orElse(null);
            if (attribute == null || attribute.valueStart() < 0) continue;
            List<String> known = switch (name) {
                case "Type" -> List.copyOf(scope.nodeTypes(element).keySet());
                case "Target" ->
                        tag.name().equals("Track") || attribute.element().value("Type").orElse("").startsWith("Widget.")
                                ? scope.ids() : scope.nodeOptions(element, name);
                case "Property" -> element.value("Target").flatMap(scope::widget).flatMap(scope::type)
                        .map(type -> type.properties().stream().map(PropertyInfo::name).toList()).orElse(List.of());
                default -> scope.nodeOptions(element, name);
            };
            if (known.isEmpty() || known.contains(attribute.value())) continue;
            for (String value : similar(attribute.value(), known)) {
                replace("Change " + name + " to '" + value + "'", attribute.valueStart(), attribute.valueEnd(), value);
            }
            return;
        }
    }

    private void attribute(XamlText.Attribute attribute) {
        XamlText.Element element = attribute.element();
        if (attribute.valueStart() < 0) {
            String value = attribute.bareStart() >= 0 ? source.substring(attribute.bareStart(), attribute.end()) : "";
            replace(value.isEmpty() ? "Add an empty value" : "Put the value in quotes", attribute.nameEnd(), attribute.end(), "=\"" + value + "\"");
            remove(attribute);
            return;
        }
        if (!attribute.quoted()) {
            // Конец тега попал в значение только потому, что кавычку забыли.
            int end = lastSolid(attribute.valueStart(), attribute.valueEnd());
            if (attribute.value().stripTrailing().endsWith("/>")) end -= 2;
            else if (attribute.value().stripTrailing().endsWith(">")) end--;
            replace("Add the closing quote", end, end,
                    String.valueOf(source.charAt(attribute.valueStart() - 1)));
            return;
        }
        if (element.attributes().stream().anyMatch(other -> other != attribute && other.name().equals(attribute.name()))) {
            remove(attribute);
            return;
        }
        XamlVocabulary.Tag tag = XamlVocabulary.of(element).orElse(null);
        if (tag != null) {
            languageAttribute(attribute, tag);
            return;
        }
        TypeInfo<?> type = scope.type(element).orElse(null);
        if (type == null) return;
        PropertyInfo<?, ?> property = scope.property(attribute).orElse(null);
        if (property == null && !attribute.name().equals("Style")) {
            List<String> names = type.properties().stream().map(PropertyInfo::name)
                    .filter(name -> element.attribute(name).isEmpty()).toList();
            for (String name : similar(attribute.local(), names)) {
                replace("Change to '" + name + "'", attribute.start(), attribute.nameEnd(), name);
            }
        } else if (attribute.value().startsWith("{")) {
            reference(attribute, property);
        } else if (property == null) {
            similar(attribute.value(), scope.keys(element, true).keySet()).forEach(key -> value(attribute, key));
        } else {
            wrongValue(attribute, property);
        }
        remove(attribute);
    }

    private void languageAttribute(XamlText.Attribute attribute, XamlVocabulary.Tag tag) {
        if (tag.attribute(attribute.local()).isEmpty() && !tag.name().equals("Node")) {
            List<String> names = tag.attributes().stream().map(XamlVocabulary.Attribute::name)
                    .filter(name -> attribute.element().localValue(name).isEmpty()).toList();
            for (String name : similar(attribute.local(), names)) {
                replace("Change to '" + name + "'", attribute.nameEnd() - attribute.local().length(), attribute.nameEnd(), name);
            }
            remove(attribute);
            return;
        }
        List<String> known = switch (tag.name() + "." + attribute.local()) {
            case "Param.Type", "Var.Type", "Field.Type" -> scope.paramTypes();
            case "Event.Direction" -> List.of("Out", "In");
            case "Event.Coalesce", "Function.Pure" -> List.of("true", "false");
            case "Key.Easing" -> dev.sixik.unigui.xaml.animation.Curves.names();
            default -> List.of();
        };
        if (!known.contains(attribute.value())) {
            similar(attribute.value(), known).forEach(value -> value(attribute, value));
        }
    }

    private void value(XamlText.Attribute attribute, String value) {
        replace("Change to '" + value + "'", attribute.valueStart(), attribute.valueEnd(), value);
    }

    private void wrongValue(XamlText.Attribute attribute, PropertyInfo<?, ?> property) {
        String value = attribute.value();
        if (accepts(property, value)) return;
        List<String> options = scope.options(property);
        List<String> close = similar(value, options);
        // Коротких списков хватает целиком: выбрать из них быстрее, чем вспоминать.
        (close.isEmpty() && options.size() <= 4 ? options : close).forEach(option -> value(attribute, option));
        Matcher number = Pattern.compile("^\\s*(-?\\d+(\\.\\d+)?)").matcher(value);
        if (close.isEmpty() && number.find() && accepts(property, number.group(1))) value(attribute, number.group(1));
    }

    private static boolean accepts(PropertyInfo<?, ?> property, String value) {
        try {
            property.convert(value, LoadContext.DEFAULT);
            return true;
        } catch (RuntimeException unfit) {
            return false;
        }
    }

    /**
     * Ссылка на имя, которого нет: похожее имя или новое объявление.
     */
    private void reference(XamlText.Attribute attribute, PropertyInfo<?, ?> property) {
        Matcher use = REFERENCE.matcher(attribute.value());
        if (!use.matches() || property == null) return;
        String kind = use.group(1);
        String name = use.group(2);
        if (kind.equals("StaticResource")) {
            for (String key : similar(name, scope.keys(attribute.element(), false).keySet())) {
                value(attribute, "{StaticResource " + key + "}");
            }
            return;
        }
        String declaredAs = kind.equals("Raise") ? "Event" : kind;
        List<String> names = scope.declared(declaredAs).stream()
                .filter(item -> !kind.equals("Raise") || item.outgoing()).map(XamlScope.Declared::name).toList();
        if (names.contains(name)) return;
        similar(name, names).forEach(known -> value(attribute, "{" + kind + " " + known + "}"));
        boolean taken = List.of("Param", "Var", "Event").stream()
                .anyMatch(other -> scope.declared(other).stream().anyMatch(item -> item.name().equals(name)));
        if (kind.equals("Function") || taken) return;
        String line = kind.equals("Raise") ? "<Event Name=\"" + name + "\" Direction=\"Out\"/>"
                : "<" + kind + " Name=\"" + name + "\" Type=\"" + scope.paramType(property) + "\"/>";
        String what = switch (kind) {
            case "Raise" -> "event";
            case "Param" -> "parameter";
            default -> "variable";
        };
        declare(line).ifPresent(edit -> actions.add(new CodeAction("Create " + what + " '" + name + "'", List.of(edit))));
    }

    /**
     * Вставка строки в контракт; контракта может ещё не быть.
     */
    private Optional<CodeAction.Edit> declare(String line) {
        XamlText.Element root = text.root().filter(element -> element.local().equals("Component") && element.terminated())
                .orElse(null);
        if (root == null || root.selfClosing()) return Optional.empty();
        String unit = text.indentUnit();
        String indent = text.indentAt(root.start()) + unit;
        XamlText.Element contract = root.children().stream()
                .filter(child -> child.property() && child.member().equals("Contract")).findFirst().orElse(null);
        String name = root.name() + ".Contract";
        if (contract == null) {
            return Optional.of(new CodeAction.Edit(root.tagEnd(), root.tagEnd(), "\n" + indent + "<" + name + ">\n"
                    + indent + unit + line + "\n" + indent + "</" + name + ">"));
        }
        if (contract.selfClosing()) {
            return Optional.of(new CodeAction.Edit(contract.start(), contract.end(), "<" + name + ">\n"
                    + indent + unit + line + "\n" + indent + "</" + name + ">"));
        }
        if (contract.closeStart() < 0) return Optional.empty();
        int at = lastSolid(contract.tagEnd(), contract.closeStart());
        return Optional.of(new CodeAction.Edit(at, contract.closeStart(), "\n" + indent + unit + line + "\n" + indent));
    }

    private void remove(XamlText.Attribute attribute) {
        int start = attribute.start();
        while (start > 0 && Character.isWhitespace(source.charAt(start - 1))) start--;
        replace("Remove '" + attribute.name() + "'", start, attribute.end(), "");
    }

    /**
     * Начало строки, если перед позицией в ней только отступ: вместе с элементом уходит и пустая строка.
     */
    private int lineStart(int offset) {
        int start = offset;
        while (start > 0 && (source.charAt(start - 1) == ' ' || source.charAt(start - 1) == '\t')) start--;
        return start > 0 && source.charAt(start - 1) == '\n' ? start - 1 : offset;
    }

    /**
     * @param wrong написанное имя
     * @param names допустимые имена
     * @return самые похожие, не больше трёх; пусто, если ничего похожего нет
     */
    static List<String> similar(String wrong, Collection<String> names) {
        String pattern = wrong.trim().toLowerCase(Locale.ROOT);
        if (pattern.isEmpty()) return List.of();
        int limit = Math.max(1, pattern.length() / 3);
        record Near(String name, int distance) {
        }
        return names.stream().distinct()
                .map(name -> new Near(name, distance(pattern, name.toLowerCase(Locale.ROOT))))
                .filter(near -> near.distance() <= limit && !near.name().equals(wrong))
                .sorted(Comparator.comparingInt(Near::distance).thenComparing(Near::name))
                .limit(SUGGESTIONS).map(Near::name).toList();
    }

    /**
     * Число вставок, удалений, замен и перестановок соседних букв.
     */
    private static int distance(String a, String b) {
        int[][] cost = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) cost[i][0] = i;
        for (int j = 0; j <= b.length(); j++) cost[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int same = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cost[i][j] = Math.min(Math.min(cost[i - 1][j], cost[i][j - 1]) + 1, cost[i - 1][j - 1] + same);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    cost[i][j] = Math.min(cost[i][j], cost[i - 2][j - 2] + 1);
                }
            }
        }
        return cost[a.length()][b.length()];
    }
}
