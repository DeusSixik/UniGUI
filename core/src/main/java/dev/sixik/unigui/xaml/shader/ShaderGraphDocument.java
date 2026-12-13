package dev.sixik.unigui.xaml.shader;

import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.format.UiFormat;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.schema.Schema;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Граф шейдера, как он записан в {@code shaders/<имя>.shadergraph}.
 *
 * <pre>{@code
 * <ShaderGraph x:Name="Glow" Target="ui.background" Version="150" Fallback="#203040FF"
 *              xmlns:x="https://unigui.dev/xaml">
 *   <ShaderGraph.Parameters>
 *     <Parameter Name="Tint" Type="color" Default="#66CCFFFF"/>
 *     <Parameter Name="Speed" Type="float" Default="1"/>
 *   </ShaderGraph.Parameters>
 *   <ShaderGraph.Graph>
 *     <Node Id="out" Type="Output"/>
 *     ...
 *   </ShaderGraph.Graph>
 * </ShaderGraph>
 * }</pre>
 *
 * <p>{@code Target} — цель ({@link ShaderTargets}), по умолчанию {@code ui.background}. {@code Version} — наименьшая
 * версия GLSL: 120, 150 (по умолчанию) или 330. {@code Fallback} — цвет {@code #RRGGBB[AA]}, если шейдер не
 * запустится.</p>
 */
public final class ShaderGraphDocument {
    /**
     * Версии GLSL, которые можно выбрать.
     */
    public static final List<Integer> VERSIONS = List.of(120, 150, 330);
    /**
     * Версия по умолчанию.
     */
    public static final int DEFAULT_VERSION = 150;
    /**
     * Цель по умолчанию.
     */
    public static final String DEFAULT_TARGET = UiBackgroundTarget.ID;
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");
    private static final Set<String> ROOT_ATTRIBUTES = Set.of("Name", "Target", "Version", "Fallback", "Description");
    private static final Set<String> PARAMETER_ATTRIBUTES = Set.of("Name", "Type", "Default", "Description");

    private final String id;
    private final String name;
    private final String description;
    private final String target;
    private final int version;
    private final Integer fallback;
    private final List<ShaderParameter> parameters;
    private final GraphDefinition graph;
    private final SourceLocation location;

    private ShaderGraphDocument(String id, String name, String description, String target, int version,
                                Integer fallback, List<ShaderParameter> parameters, GraphDefinition graph,
                                SourceLocation location) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.target = target;
        this.version = version;
        this.fallback = fallback;
        this.parameters = List.copyOf(parameters);
        this.graph = graph;
        this.location = location;
    }

    /**
     * @param id     имя для сообщений (путь файла)
     * @param source текст документа
     * @return документ
     * @throws XamlLoadException если документ нарушает правила
     */
    public static ShaderGraphDocument parse(String id, CharSequence source) {
        if (source == null || source.toString().isBlank()) {
            throw new XamlLoadException("Shader graph '" + id + "' source must not be blank.");
        }
        try {
            return parse(id, XamlFormat.INSTANCE.read(source, UiFormat.ReadOptions.DEFAULT));
        } catch (UiParseException failure) {
            throw new XamlLoadException("Cannot parse shader graph '" + id + "': " + failure.reason(),
                    failure.location(), failure);
        }
    }

    /**
     * @param id       имя для сообщений (путь файла)
     * @param document дерево разметки
     * @return документ
     * @throws XamlLoadException если документ нарушает правила
     */
    public static ShaderGraphDocument parse(String id, UiDocument document) {
        return new Reader(id).read(document.root());
    }

    /**
     * @param text {@code #RRGGBB} или {@code #RRGGBBAA}
     * @return цвет {@code 0xAARRGGBB}
     * @throws IllegalArgumentException если запись неверна
     */
    public static int color(String text) {
        String digits = text.trim().startsWith("#") ? text.trim().substring(1) : "";
        if (digits.length() != 6 && digits.length() != 8 || !digits.matches("[0-9A-Fa-f]+")) {
            throw new IllegalArgumentException("'" + text + "' is not a color: expected #RRGGBB or #RRGGBBAA.");
        }
        long value = Long.parseLong(digits, 16);
        if (digits.length() == 6) return (int) (0xFF000000L | value);
        return (int) (((value & 0xFF) << 24) | (value >>> 8));
    }

    /**
     * @return имя для сообщений
     */
    public String id() {
        return id;
    }

    /**
     * @return {@code x:Name}
     */
    public String name() {
        return name;
    }

    /**
     * @return описание или пустая строка
     */
    public String description() {
        return description;
    }

    /**
     * @return имя цели
     */
    public String target() {
        return target;
    }

    /**
     * @return наименьшая версия GLSL
     */
    public int version() {
        return version;
    }

    /**
     * @return запасной цвет {@code 0xAARRGGBB} или {@code null}
     */
    public Integer fallback() {
        return fallback;
    }

    /**
     * @return параметры
     */
    public List<ShaderParameter> parameters() {
        return parameters;
    }

    /**
     * @return ноды и провода
     */
    public GraphDefinition graph() {
        return graph;
    }

    /**
     * @return место корня в документе
     */
    public SourceLocation location() {
        return location;
    }

    private record Reader(String id) {

        private XamlLoadException fail(SourceLocation at, String message) {
                return new XamlLoadException("Shader graph '" + id + "': " + message, at, null);
            }

            ShaderGraphDocument read(UiNode root) {
                UiName type = root.type();
                boolean plain = type.namespace().isEmpty() || type.namespace().equals(Schema.UI_NAMESPACE);
                if (!plain || !type.local().equals("ShaderGraph")) {
                    throw fail(root.location(), "A shader graph document must start with <ShaderGraph>, got <"
                            + type.qualified() + ">.");
                }
                String name = null;
                String description = "";
                String target = UiBackgroundTarget.ID;
                int version = DEFAULT_VERSION;
                Integer fallback = null;
                List<ShaderParameter> parameters = List.of();
                GraphDefinition graph = GraphDefinition.empty();
                Set<String> seen = new HashSet<>();
                for (UiProperty property : root.properties()) {
                    if (property.owner() == null && !(property.value() instanceof UiValue.Elements)) {
                        String local = property.name().local();
                        boolean known = property.name().namespace().isEmpty()
                                || XamlNamespaces.isLanguage(property.name().namespace());
                        if (!known || !ROOT_ATTRIBUTES.contains(local)) {
                            throw fail(property.location(), "Unknown attribute '" + property.displayName()
                                    + "' on ShaderGraph. Allowed: x:Name, Target, Version, Fallback, Description.");
                        }
                        String text = literal(property).trim();
                        switch (local) {
                            case "Name" -> name = text;
                            case "Description" -> description = text;
                            case "Target" -> target = text;
                            case "Version" -> version = version(property, text);
                            default -> {
                                try {
                                    fallback = color(text);
                                } catch (IllegalArgumentException failure) {
                                    throw fail(property.location(), "Fallback: " + failure.getMessage());
                                }
                            }
                        }
                        continue;
                    }
                    if (property.owner() == null || !property.owner().local().equals("ShaderGraph")) {
                        throw fail(property.location(), "Unexpected property element '" + property.displayName()
                                + "' in ShaderGraph.");
                    }
                    String local = property.name().local();
                    if (!seen.add(local))
                        throw fail(property.location(), "ShaderGraph." + local + " is set more than once.");
                    switch (local) {
                        case "Parameters" -> parameters = parameters(property);
                        case "Graph" -> graph = graph(property);
                        default -> throw fail(property.location(), "Unknown property element 'ShaderGraph." + local
                                + "'. Allowed: ShaderGraph.Parameters, ShaderGraph.Graph.");
                    }
                }
                if (name == null || name.isEmpty()) throw fail(root.location(), "ShaderGraph requires x:Name.");
                return new ShaderGraphDocument(id, name, description, target, version, fallback, parameters, graph,
                        root.location());
            }

            private int version(UiProperty property, String text) {
                try {
                    int version = Integer.parseInt(text);
                    if (VERSIONS.contains(version)) return version;
                } catch (NumberFormatException ignored) {
                    // ниже — общее сообщение
                }
                throw fail(property.location(), "Version must be one of " + VERSIONS + ", got '" + text + "'.");
            }

            private List<ShaderParameter> parameters(UiProperty property) {
                List<ShaderParameter> parameters = new ArrayList<>();
                Set<String> names = new HashSet<>();
                for (UiNode element : elements(property)) {
                    if (!element.type().local().equals("Parameter")) {
                        throw fail(element.location(), "ShaderGraph.Parameters can hold <Parameter>, got <"
                                + element.type().qualified() + ">.");
                    }
                    for (UiProperty attribute : element.properties()) {
                        if (attribute.owner() != null || !PARAMETER_ATTRIBUTES.contains(attribute.name().local())) {
                            throw fail(attribute.location(), "Unknown attribute '" + attribute.displayName()
                                    + "' on <Parameter>. Allowed: Name, Type, Default, Description.");
                        }
                    }
                    String name = element.attributeText("Name", "").trim();
                    if (!IDENTIFIER.matcher(name).matches() || name.startsWith("gl_") || name.startsWith("n_")
                            || name.startsWith("sg_")) {
                        throw fail(element.location(), "Parameter name '" + name + "' must start with a letter and hold "
                                + "letters, digits and underscores (not gl_, n_ or sg_ at the start).");
                    }
                    if (!names.add(name)) throw fail(element.location(), "Parameter '" + name + "' is declared twice.");
                    String type = element.attributeText("Type", "").trim();
                    if (!ShaderTypes.known(type)) {
                        throw fail(element.location(), "Parameter '" + name + "' has type '" + type + "'. Types: "
                                + ShaderTypes.ALL + ".");
                    }
                    String initial = element.attributeText("Default", "");
                    if (!initial.isBlank()) {
                        try {
                            ShaderTypes.literal(type, initial);
                        } catch (IllegalArgumentException failure) {
                            throw fail(element.location(), "Parameter '" + name + "': " + failure.getMessage());
                        }
                    }
                    parameters.add(new ShaderParameter(name, type, initial.trim(),
                            element.attributeText("Description", "").trim()));
                }
                return parameters;
            }

            private GraphDefinition graph(UiProperty property) {
                if (property.value() instanceof UiValue.Literal matchedLiteral1 && matchedLiteral1.text().isBlank()) {
                    return GraphDefinition.empty();
                }
                if (!(property.value() instanceof UiValue.Elements matchedElements2)) {
                    throw fail(property.location(), "ShaderGraph.Graph must contain <Node> and <Wire> elements.");
                }
                return GraphDefinition.read(matchedElements2.content(), property.location(), "ShaderGraph.Graph", Set.of(),
                        this::fail);
            }

            private List<UiNode> elements(UiProperty property) {
                if (property.value() instanceof UiValue.Literal matchedLiteral3 && matchedLiteral3.text().isBlank()) return List.of();
                if (!(property.value() instanceof UiValue.Elements matchedElements4)) {
                    throw fail(property.location(), "ShaderGraph." + property.name().local() + " must contain elements.");
                }
                List<UiNode> nodes = new ArrayList<>();
                for (UiContent item : matchedElements4.content()) {
                    if (item instanceof UiNode node) nodes.add(node);
                    else if (item instanceof UiContent.Text text && !text.blank()) {
                        throw fail(property.location(), "ShaderGraph." + property.name().local() + " cannot contain text.");
                    }
                }
                return nodes;
            }

            private String literal(UiProperty property) {
                if (property.value() instanceof UiValue.Literal matchedLiteral5) return matchedLiteral5.text();
                throw fail(property.location(), "'" + property.displayName() + "' must be plain text.");
            }
        }
}
