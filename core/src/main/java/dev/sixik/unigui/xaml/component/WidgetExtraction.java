package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.animation.AnimationDefinition;
import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.edit.*;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.MarkupExtensionRegistry;
import dev.sixik.unigui.xaml.load.StyleDef;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.*;

/**
 * Выносит виджет вместе с содержимым в отдельный компонент проекта, как Extract to User Widget в Unreal Engine: на его
 * месте остаётся тег нового компонента.
 *
 * <p>Связи с документом не рвутся:</p>
 * <ul>
 *   <li>значения {@code {Param}}, {@code {Var}}, {@code {Function}}, {@code {Binding}} и {@code {Item}} становятся параметрами нового
 *       компонента, а тег на прежнем месте передаёт их;</li>
 *   <li>события {@code {Raise}} повторяются в новом компоненте и уходят в прежние;</li>
 *   <li>стили и ресурсы, взятые у родителей, копируются;</li>
 *   <li>место у родителя и видимость остаются у тега, поэтому вид документа не меняется.</li>
 * </ul>
 *
 * <p>Имена виджетов снаружи компонента не видны, поэтому вынести виджет, к которому обращается граф или анимация
 * документа, нельзя: причины перечисляет {@link #obstacles()}. Исключение — сам выносимый виджет, если у него меняют
 * общие свойства вроде {@code opacity}: его имя переходит к тегу.</p>
 */
public final class WidgetExtraction {
    private static final Set<String> STATE = Set.of("visible", "visibility");
    private static final String COMPONENT = "Component";
    private final EditorSession session;
    private final UiNode root;
    private final UiNode node;
    private final UiNode body;
    private final List<UiProperty> kept = new ArrayList<>();
    private final Map<String, Link> params = new LinkedHashMap<>();
    private final Map<String, Link> events = new LinkedHashMap<>();
    private final Map<String, UiNode> resources = new LinkedHashMap<>();
    private final Set<String> names = new HashSet<>();
    private final Set<String> common;
    private final List<Obstacle> obstacles = new ArrayList<>();
    /**
     * Обход внутри шаблона списка, который выносится целиком: {@code {Item}} и {@code {Binding}} там свои.
     */
    private boolean template;

    private WidgetExtraction(EditorSession session, UiNode node) {
        this.session = session;
        this.root = session.document().root();
        this.node = node;
        this.body = node.copy();
        this.common = commonProperties(session);
        names.addAll(common);
        names.addAll(Set.of("id", "name", "Name", "key", Contract.CONSTRUCT, Contract.DESTRUCT));
        for (UiProperty property : node.properties()) {
            if (isPlacement(property) || isId(property)) kept.add(property);
        }
        for (UiProperty property : kept) if (!isId(property)) body.remove(property.owner(), property.name());
        try {
            findUsages();
        } catch (XamlLoadException failure) {
            obstacles.add(new Obstacle("Fix the problems of this document first.", null));
        }
        rewrite(body, Set.of());
    }

    /**
     * Готовит вынос, ничего не меняя.
     *
     * @param session сессия документа
     * @param node    виджет документа, не корневой
     * @return вынос; пусто, если узел не виджет, стоящий среди детей другого виджета
     */
    public static Optional<WidgetExtraction> of(EditorSession session, UiNode node) {
        UiNode root = session.document().root();
        UiNode parent = node == root ? null : Hierarchy.parentOf(session.document(), node).orElse(null);
        if (parent == null || !parent.children().contains(node)) return Optional.empty();
        if (parent == root && WidgetRoot.isComponent(root)) return Optional.empty(); // это и есть весь компонент
        return Optional.of(new WidgetExtraction(session, node));
    }

    private static UiValue named(Link link, String extension, UiValue otherwise) {
        return link == null ? otherwise
                : new UiValue.Extension(UiName.of(extension), List.of(new UiValue.Literal(link.name())), Map.of());
    }

    private static String argument(UiValue.Extension use) {
        return use.argument("Name", 0) instanceof UiValue.Literal matchedLiteral1 ? matchedLiteral1.text().trim() : "";
    }

    private static Optional<String> key(UiNode entry) {
        for (UiProperty property : entry.properties()) {
            if (property.name().local().equals("Key") && XamlNamespaces.isLanguage(property.name().namespace())
                    && property.value() instanceof UiValue.Literal matchedLiteral2)
                return Optional.of(matchedLiteral2.text().trim());
        }
        return Optional.empty();
    }

    private static boolean isId(UiProperty property) {
        return property.owner() == null && property.name().local().equals("id");
    }

    /**
     * Свойства, которые есть у тега любого компонента.
     */
    private static Set<String> commonProperties(EditorSession session) {
        Set<String> found = new HashSet<>();
        TypeInfo<?> panel = session.schema().type(UiName.of("Panel")).orElse(null);
        if (panel != null) panel.properties().forEach(property -> found.add(property.name()));
        return found;
    }

    private static String capitalize(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /**
     * @return причины, по которым вынести нельзя; пусто, если можно
     */
    public List<Obstacle> obstacles() {
        return List.copyOf(obstacles);
    }

    /**
     * @return имя для нового компонента по имени или типу виджета
     */
    public String suggestedName() {
        String source = WidgetVariables.name(node).orElse(node.type().local()).replaceAll("[^A-Za-z0-9_]", "");
        String base = source.isEmpty() || !Character.isLetter(source.charAt(0)) ? "Widget" : capitalize(source);
        if (!taken(base)) return base;
        if (!taken(base + "Widget")) return base + "Widget";
        for (int i = 2; ; i++) if (!taken(base + "Widget" + i)) return base + "Widget" + i;
    }

    /**
     * @param name имя нового компонента
     * @return почему оно не подходит; пустая строка, если подходит
     */
    public String checkName(String name) {
        if (!name.matches("[A-Za-z][A-Za-z0-9_]*")) {
            return "Start with a letter; use letters, digits and underscores.";
        }
        return taken(name) ? "'" + name + "' already exists." : "";
    }

    private boolean taken(String name) {
        return session.schema().type(UiName.of(name)).isPresent() || name.equals(COMPONENT)
                || WidgetRoot.name(root).filter(own -> own.local().equals(name)).isPresent();
    }

    /**
     * Создаёт компонент в проекте и ставит на место виджета его тег. Новый файл — правка проекта, замена — шаг отмены
     * документа: отмена возвращает виджет, а компонент остаётся в проекте.
     *
     * @param project проект, которому принадлежит документ
     * @param name    имя компонента
     * @return пустая строка при успехе или причина отказа
     */
    public String extract(Project project, String name) {
        if (!obstacles.isEmpty()) return obstacles.get(0).reason();
        String problem = checkName(name);
        if (!problem.isEmpty()) return problem;
        String text;
        try {
            text = document(name);
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
        UiNode parent = Hierarchy.parentOf(session.document(), node).orElse(null);
        if (parent == null) return "The widget is no longer in the document.";
        try {
            project.createComponent(name, text);
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
        UiNode tag = tag(name);
        int index = parent.children().indexOf(node);
        boolean done = session.apply(Edits.group("Extract " + name, List.of(Edits.remove(session.document(), node),
                Edits.addChild(parent, index, tag))));
        if (!done) {
            project.undo();
            return "The widget cannot be replaced.";
        }
        session.select(tag);
        return "";
    }

    /**
     * Документ нового компонента.
     */
    private String document(String name) {
        UiNode component = body.copy();
        component.library(root.library());
        // Префиксы, объявленные у предков, нужны и в новом файле.
        for (UiNode at = node; at != null; at = Hierarchy.parentOf(session.document(), at).orElse(null)) {
            at.namespaces().forEach((prefix, uri) -> {
                if (!component.namespaces().containsKey(prefix)) component.declareNamespace(prefix, uri);
            });
        }
        if (!resources.isEmpty()) {
            apply(ElementListEdit.of(component, component.type().local(), "Resources", "Copy resources",
                    items -> items.addAll(0, resources.values()), null, null));
        }
        apply(WidgetRoot.wrap(component, name));
        for (Link param : params.values()) {
            apply(ContractEdits.addParam(component, param.name(), param.type(), param.defaultText()));
        }
        for (Link event : events.values()) {
            apply(ContractEdits.addEvent(component, event.name(), "Out", event.type(), false));
        }
        return XamlFormat.INSTANCE.write(UiDocument.of(component));
    }

    private void apply(Edit edit) {
        Optional<String> problem = edit.check(session.schema());
        if (problem.isPresent()) throw new IllegalArgumentException(problem.get());
        edit.apply();
    }

    private UiNode tag(String name) {
        UiNode tag = new UiNode(UiName.of(node.type().namespace(), name));
        for (UiProperty property : kept) tag.set(property);
        for (Map<String, Link> links : List.of(params, events)) {
            for (Link link : links.values()) tag.set(UiProperty.attribute(UiName.of(link.name()), link.outside()));
        }
        return tag;
    }

    private void findUsages() {
        Set<String> inside = new LinkedHashSet<>();
        for (UiNode named : WidgetVariables.inside(node)) inside.add(WidgetVariables.name(named).orElseThrow());
        String own = WidgetVariables.name(node).orElse(null);
        for (WidgetVariables.Usage usage : WidgetVariables.usages(root, inside)) {
            String target = usage.node().attributes().get("Target");
            if (target.equals(own) && common.contains(usage.node().attributes().getOrDefault("Property", ""))) continue;
            obstacles.add(new Obstacle("The graph uses '" + target + "'.", usage));
        }
        for (AnimationDefinition animation : AnimationEdits.all(root)) {
            for (AnimationDefinition.Track track : animation.tracks()) {
                if (!inside.contains(track.target()) || track.target().equals(own) && common.contains(track.property())) {
                    continue;
                }
                obstacles.add(new Obstacle("The animation '" + animation.name() + "' moves '" + track.target() + "'.", null));
                break;
            }
        }
    }

    private void rewrite(UiNode at, Set<String> outerKeys) {
        Set<String> keys = new HashSet<>(outerKeys);
        for (UiProperty property : at.properties()) {
            if (property.name().local().equals("Resources") && property.value() instanceof UiValue.Elements matchedElements3) {
                for (UiContent item : matchedElements3.content())
                    if (item instanceof UiNode entry) key(entry).ifPresent(keys::add);
            }
        }
        if (XamlNamespaces.isLanguage(at.type().namespace()) && Set.of("Color", "Size", "Resource").contains(at.type().local())
                && MarkupExtensions.isExtension(at.text())) {
            try {
                if (MarkupExtensions.parse(at.text(), null) instanceof UiValue.Extension use) needResource(use, keys);
            } catch (IllegalArgumentException invalid) {
                obstacles.add(new Obstacle(invalid.getMessage(), null));
            }
        }
        for (UiProperty property : List.copyOf(at.properties())) {
            if (property.value() instanceof UiValue.Elements matchedElements4) {
                boolean outer = template;
                template |= property.name().local().endsWith("Template");
                for (UiContent item : matchedElements4.content())
                    if (item instanceof UiNode nested) rewrite(nested, keys);
                template = outer;
                continue;
            }
            boolean style = property.owner() == null && property.name().local().equals("Style");
            if (style) need(StyleDef.keyOf(property.value()), keys);
            if (at.type().local().equals("Style") && property.name().local().equals("BasedOn")) {
                need(StyleDef.keyOf(property.value()), keys);
            }
            UiValue value = rewrite(property.value(), at, property.name().local(), keys);
            if (value != property.value()) {
                at.set(new UiProperty(property.name(), property.owner(), value, property.form(), property.location()));
            }
        }
        for (UiNode child : at.children()) rewrite(child, keys);
    }

    private UiValue rewrite(UiValue value, UiNode at, String property, Set<String> keys) {
        if (!(value instanceof UiValue.Extension use)) return value;
        String kind = use.name().local();
        switch (kind) {
            case "Param", "Var", "Function" -> {
                return named(link(kind, argument(use), use), "Param", value);
            }
            case "Raise" -> {
                return named(event(argument(use), use), "Raise", value);
            }
            case "Binding", "Item" -> {
                if (template && kind.equals("Item")) return value;
                return named(binding(use, at, property), "Param", value);
            }
            case "StaticResource" -> {
                needResource(use, keys);
                return value;
            }
            default -> {
                if (MarkupExtensionRegistry.DEFAULT.find(use.name()).isEmpty()) {
                    obstacles.add(new Obstacle("{" + use.name().qualified() + "} is not available inside a component.", null));
                    return value;
                }
            }
        }
        List<UiValue> positional = use.positional().stream().map(item -> rewrite(item, at, "", keys)).toList();
        Map<String, UiValue> named = new LinkedHashMap<>();
        use.named().forEach((name, item) -> named.put(name, rewrite(item, at, "", keys)));
        return new UiValue.Extension(use.name(), positional, named);
    }

    /**
     * Значение документа, которое новый компонент получит параметром.
     */
    private Link link(String kind, String name, UiValue outside) {
        String key = kind + ":" + name;
        Link known = params.get(key);
        if (known != null) return known;
        UiNode entry = entry(kind.equals("Function") ? "Functions" : "Contract", kind, name);
        if (entry == null) return null; // ссылка уже была битой: об этом скажет список проблем
        boolean function = kind.equals("Function");
        String outputs = entry.attributeText("Outputs", "");
        String type = function ? outputs.substring(outputs.indexOf(':') + 1).trim() : entry.attributeText("Type", "string");
        String base = function && name.matches("Get[A-Z].*") ? name.substring(3) : name;
        Link link = new Link(fresh(base), type, function ? null : entry.attributeText("Default").orElse(null), outside);
        params.put(key, link);
        return link;
    }

    /**
     * Источник данных экрана и элемент списка внутри компонента не видны, поэтому их значения тоже приходят параметрами.
     */
    private Link binding(UiValue.Extension use, UiNode at, String property) {
        String path = use.argument("Path", 0) instanceof UiValue.Literal matchedLiteral5 ? matchedLiteral5.text().trim() : "";
        boolean plain = !use.named().containsKey("Mode")
                || use.named().get("Mode") instanceof UiValue.Literal matchedLiteral6 && !matchedLiteral6.text().trim().equalsIgnoreCase("TwoWay");
        Optional<ParamType> type = plain && !path.isEmpty() ? Promotions.typeOf(session, at, property) : Optional.empty();
        if (type.isEmpty()) {
            obstacles.add(new Obstacle("{" + (use.name().local() + " " + path).trim() + "} cannot be passed to a component.", null));
            return null;
        }
        String key = use.name().local() + ":" + path + ":" + type.get().name() + ":" + use.named();
        Link known = params.get(key);
        if (known != null) return known;
        Link link = new Link(fresh(nameOf(path)), type.get().name(), null, use);
        params.put(key, link);
        return link;
    }

    /**
     * {@code player.gold} становится {@code Gold}, а занятое имя уточняется владельцем: {@code PlayerName}.
     */
    private String nameOf(String path) {
        String name = "";
        List<String> parts = List.of(path.split("\\."));
        for (int i = parts.size() - 1; i >= 0 && (name.isEmpty() || names.contains(name)); i--) {
            String part = parts.get(i).replaceAll("[^A-Za-z0-9_]", "");
            if (!part.isEmpty()) name = capitalize(part) + name;
        }
        return name.isEmpty() || !Character.isLetter(name.charAt(0)) ? "Value" : name;
    }

    private Link event(String name, UiValue outside) {
        Link known = events.get(name);
        if (known != null) return known;
        UiNode entry = entry("Contract", "Event", name);
        if (entry == null) return null;
        Link link = new Link(fresh(name), entry.attributeText("Args").orElse(null), null, outside);
        events.put(name, link);
        return link;
    }

    private UiNode entry(String member, String element, String name) {
        for (UiContent item : ElementListEdit.items(root, COMPONENT, member)) {
            if (item instanceof UiNode found && found.type().local().equals(element)
                    && name.equals(found.attributeText("Name", ""))) return found;
        }
        return null;
    }

    /**
     * Параметр становится свойством тега: имя не должно совпасть с общим свойством виджетов вроде {@code opacity}.
     */
    private String fresh(String base) {
        String name = base;
        for (int i = 2; !names.add(name); i++) name = base + i;
        return name;
    }

    /**
     * Копирует ресурс ближайшего предка, если сам выносимый виджет его не объявляет.
     */
    private void needResource(UiValue.Extension use, Set<String> keys) {
        need(StyleDef.keyOf(use), keys);
        if (use.named().get("Fallback") instanceof UiValue.Extension fallback) needResource(fallback, keys);
    }

    private void need(String key, Set<String> keys) {
        if (key == null || keys.contains(key) || resources.containsKey(key)) return;
        for (UiNode at = node; at != null; at = Hierarchy.parentOf(session.document(), at).orElse(null)) {
            if (at == node) continue;
            for (UiProperty property : at.properties()) {
                if (!property.name().local().equals("Resources") || !(property.value() instanceof UiValue.Elements matchedElements7)) {
                    continue;
                }
                for (UiContent item : matchedElements7.content()) {
                    if (!(item instanceof UiNode entry) || !key(entry).filter(key::equals).isPresent()) continue;
                    UiNode copy = entry.copy();
                    resources.put(key, copy);
                    rewrite(copy, Set.of()); // стиль может опираться на другой стиль или ресурс
                    return;
                }
            }
        }
    }

    private boolean isPlacement(UiProperty property) {
        return Placement.of(node).contains(property)
                || property.owner() == null && STATE.contains(property.name().local());
    }

    /**
     * Причина, по которой виджет вынести нельзя.
     *
     * @param reason описание для автора
     * @param usage  нода, которая мешает, или {@code null}
     */
    public record Obstacle(String reason, WidgetVariables.Usage usage) {
    }

    /**
     * Связь с документом, которая становится записью контракта нового компонента.
     */
    private record Link(String name, String type, String defaultText, UiValue outside) {
    }
}
