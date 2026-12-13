package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.animation.AnimationDefinition;
import dev.sixik.unigui.xaml.format.UiFormat;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.*;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.Schema;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Описание компонента: имя тега, контракт и тело.
 *
 * <p>Документ компонента выглядит так:</p>
 * <pre>{@code
 * <Component x:Name="ProductCard">
 *   <Component.Contract>
 *     <Param Name="Title" Type="string"/>
 *     <Param Name="Price" Type="int" Default="0"/>
 *     <Event Name="Buy" Direction="Out" Args="productId:string"/>
 *     <Event Name="Invalidate" Direction="In" Coalesce="true"/>
 *   </Component.Contract>
 *   <HBox>
 *     <Label text="{Param Title}"/>
 *     <Button text="Buy" onClick="{Raise Buy}"/>
 *   </HBox>
 * </Component>
 * }</pre>
 *
 * <p>Тело можно записать и явно в {@code <Component.Content>}. Класс только читает и проверяет документ; виджеты
 * создаёт {@link ComponentHost}. Все ошибки документа сообщаются с позицией.</p>
 */
public final class ComponentDefinition {
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final Set<String> ROOT_ATTRIBUTES = Set.of("Name", "Description");
    private static final Set<String> PARAM_ATTRIBUTES = Set.of("Name", "Type", "Default", "Description");
    private static final Set<String> FUNCTION_ATTRIBUTES = Set.of("Name", "Inputs", "Outputs", "Pure", "Description");
    private static final Set<String> EVENT_ATTRIBUTES = Set.of("Name", "Direction", "Args", "Coalesce", "Description");

    private final String id;
    private final UiName tag;
    private final String description;
    private final Contract contract;
    private final UiNode body;
    private final SourceLocation location;
    private final GraphDefinition graph;
    private final List<java.util.function.Consumer<ComponentInstance>> behaviors =
            new java.util.concurrent.CopyOnWriteArrayList<>();
    private GraphProgram program;

    private ComponentDefinition(String id, UiName tag, String description, Contract contract, UiNode body,
                                SourceLocation location, GraphDefinition graph) {
        this.graph = graph;
        this.id = id;
        this.tag = tag;
        this.description = description;
        this.contract = contract;
        this.body = body;
        this.location = location;
    }

    /**
     * Читает и проверяет документ компонента.
     *
     * @param id     идентификатор регистрации ({@code mymod:product_card})
     * @param source текст XAML
     * @return определение
     * @throws XamlLoadException если документ не разбирается или нарушает правила
     */
    public static ComponentDefinition parse(String id, CharSequence source) {
        if (source == null || source.toString().isBlank()) {
            throw new XamlLoadException("Component '" + id + "' source must not be blank.");
        }
        try {
            return parse(id, XamlFormat.INSTANCE.read(source, UiFormat.ReadOptions.DEFAULT));
        } catch (UiParseException failure) {
            throw new XamlLoadException("Cannot parse component '" + id + "': " + failure.reason(),
                    failure.location(), failure);
        }
    }

    /**
     * Проверяет готовое дерево разметки.
     *
     * @param id       идентификатор регистрации
     * @param document документ
     * @return определение
     * @throws XamlLoadException если документ нарушает правила
     */
    public static ComponentDefinition parse(String id, UiDocument document) {
        return parse(id, document, null);
    }

    /**
     * Проверяет документ экрана мода: члены контракта мода подмешиваются в контракт документа.
     *
     * @param id       идентификатор регистрации
     * @param document документ
     * @param provided контракт мода или {@code null}
     * @return определение
     * @throws XamlLoadException если документ нарушает правила или не подходит контракту мода
     */
    public static ComponentDefinition parse(String id, UiDocument document, UiContract provided) {
        if (id == null || id.isBlank()) throw new XamlLoadException("Component id must not be blank.");
        Library library = document.root().library();
        UiContract effective = provided != null ? provided : library == null ? null : library.provided();
        return Library.in(library, () -> new Reader(id, effective).read(document.root()));
    }

    /**
     * @return идентификатор регистрации
     */
    public String id() {
        return id;
    }

    /**
     * @return имя тега, под которым компонент доступен в документах
     */
    public UiName tag() {
        return tag;
    }

    /**
     * @return описание из документа или пустая строка
     */
    public String description() {
        return description;
    }

    /**
     * @return контракт
     */
    public Contract contract() {
        return contract;
    }

    /**
     * @return корень тела; не изменяется загрузчиком
     */
    public UiNode body() {
        return body;
    }

    /**
     * Добавляет поведение: код, который выполняется над каждым новым экземпляром до события {@code Construct}.
     * Здесь подписываются на входящие события ({@link ComponentInstance#handle}) и на {@code Construct}; позже
     * тем же способом подключается граф нод.
     *
     * @param behavior действие над экземпляром
     * @return это определение
     */
    public ComponentDefinition behavior(java.util.function.Consumer<ComponentInstance> behavior) {
        if (behavior == null) throw new IllegalArgumentException("behavior must not be null");
        behaviors.add(behavior);
        return this;
    }

    void applyBehaviors(ComponentInstance instance) {
        for (var behavior : behaviors) behavior.accept(instance);
    }

    /**
     * @return граф поведения из {@code Component.Graph}; пустой, если его нет
     */
    public GraphDefinition graph() {
        return graph;
    }

    /**
     * Компилирует граф и проверяет его по контракту и реестру {@link GraphFunctions}. Результат кэшируется до
     * изменения реестра функций.
     *
     * @return программа
     * @throws XamlLoadException если граф некорректен (сообщение содержит позицию в документе)
     */
    public synchronized GraphProgram program() {
        return Library.in(contract.library(), () -> {
            if (program == null || program.stamp() != GraphCompiler.stamp()) {
                program = GraphCompiler.compile(id, graph, contract);
            }
            return program;
        });
    }

    /**
     * @return позиция корня в документе
     */
    public SourceLocation location() {
        return location;
    }

    @Override
    public String toString() {
        return "Component[" + id + " <" + tag.local() + ">]";
    }

    /**
         * Читатель одного документа: хранит идентификатор для сообщений.
         */
        private record Reader(String id, UiContract provided) {

        private static boolean isPlainOrLanguage(UiName name) {
                return name.namespace().isEmpty() || XamlNamespaces.isLanguage(name.namespace());
            }

            ComponentDefinition read(UiNode root) {
                UiName type = root.type();
                boolean uiNamespace = type.namespace().isEmpty() || type.namespace().equals(Schema.UI_NAMESPACE);
                if (!uiNamespace || !type.local().equals("Component")) {
                    throw fail(root.location(), "A component document must start with <Component>, got <"
                            + type.qualified() + ">.");
                }

                String name = null;
                String description = "";
                UiProperty contractProperty = null;
                UiProperty contentProperty = null;
                UiProperty graphProperty = null;
                UiProperty functionsProperty = null;
                UiProperty animationsProperty = null;
                for (UiProperty property : root.properties()) {
                    if (property.owner() == null && property.form() != UiProperty.Form.ELEMENT
                            && !(property.value() instanceof UiValue.Elements)) {
                        String local = property.name().local();
                        if (!isPlainOrLanguage(property.name()) || !ROOT_ATTRIBUTES.contains(local)) {
                            throw fail(property.location(), "Unknown attribute '" + property.displayName()
                                    + "' on Component. Allowed: x:Name, Description.");
                        }
                        String text = literal(property);
                        if (local.equals("Name")) name = text.trim();
                        else description = text.trim();
                        continue;
                    }
                    if (property.owner() == null || !property.owner().local().equals("Component")) {
                        throw fail(property.location(), "Unexpected property element '" + property.displayName()
                                + "' in Component.");
                    }
                    switch (property.name().local()) {
                        case "Contract" -> {
                            if (contractProperty != null)
                                throw fail(property.location(), "Component.Contract is set more than once.");
                            contractProperty = property;
                        }
                        case "Content" -> {
                            if (contentProperty != null)
                                throw fail(property.location(), "Component.Content is set more than once.");
                            contentProperty = property;
                        }
                        case "Graph" -> {
                            if (graphProperty != null)
                                throw fail(property.location(), "Component.Graph is set more than once.");
                            graphProperty = property;
                        }
                        case "Functions" -> {
                            if (functionsProperty != null)
                                throw fail(property.location(), "Component.Functions is set more than once.");
                            functionsProperty = property;
                        }
                        case "Animations" -> {
                            if (animationsProperty != null)
                                throw fail(property.location(), "Component.Animations is set more than once.");
                            animationsProperty = property;
                        }
                        default -> throw fail(property.location(), "Unknown property element 'Component."
                                + property.name().local() + "'. Allowed: Component.Contract, Component.Content, "
                                + "Component.Graph, Component.Functions, Component.Animations.");
                    }
                }

                if (name == null || name.isEmpty()) {
                    throw fail(root.location(), "Component requires x:Name, the tag other documents use to place it.");
                }
                if (!IDENTIFIER.matcher(name).matches()) {
                    throw fail(root.location(), "Component name '" + name + "' is not a valid tag name.");
                }

                Contract contract = contractProperty == null ? Contract.empty() : readContract(contractProperty);
                if (provided != null) {
                    SourceLocation at = contractProperty == null ? root.location() : contractProperty.location();
                    try {
                        contract.provide(provided).ifPresent(problem -> {
                            throw fail(at, "Screen " + provided.id() + ": " + problem);
                        });
                    } catch (IllegalArgumentException failure) {
                        throw fail(at, "Screen " + provided.id() + ": " + failure.getMessage());
                    }
                }
                if (functionsProperty != null) contract.functions(readFunctions(functionsProperty, contract));
                if (provided != null) {
                    SourceLocation at = functionsProperty == null ? root.location() : functionsProperty.location();
                    contract.checkOverrides().ifPresent(problem -> {
                        throw fail(at, "Screen " + provided.id() + ": " + problem);
                    });
                }
                if (animationsProperty != null) {
                    contract.animations(AnimationDefinition.read(animationsProperty, this::fail));
                }
                UiNode body = readBody(root, contentProperty);
                Map<String, String> widgets = new LinkedHashMap<>();
                for (UiNode widget : WidgetVariables.inside(body)) {
                    widgets.putIfAbsent(WidgetVariables.name(widget).orElseThrow(), WidgetMembers.tagOf(widget.type()));
                }
                contract.widgets(widgets);
                GraphDefinition graph = graphProperty == null
                        ? GraphDefinition.empty() : GraphDefinition.read(graphProperty, this::fail);
                return new ComponentDefinition(id, UiName.of(Schema.UI_NAMESPACE, name), description, contract, body,
                        root.location(), graph);
            }

            private Contract readContract(UiProperty property) {
                if (property.value() instanceof UiValue.Literal matchedLiteral1 && matchedLiteral1.text().isBlank()) return Contract.empty();
                if (!(property.value() instanceof UiValue.Elements matchedElements2)) {
                    throw fail(property.location(), "Component.Contract must contain <Param> and <Event> elements.");
                }
                List<Contract.Param> params = new ArrayList<>();
                List<Contract.Param> vars = new ArrayList<>();
                List<Contract.Event> events = new ArrayList<>();
                Set<String> names = new HashSet<>();
                Set<String> reserved = reservedNames();

                for (UiContent item : matchedElements2.content()) {
                    if (item instanceof UiContent.Text text) {
                        if (!text.blank()) throw fail(property.location(), "Component.Contract cannot contain text.");
                        continue;
                    }
                    if (!(item instanceof UiNode node)) continue;
                    String kind = node.type().local();
                    if (kind.equals("Param")) {
                        Contract.Param param = readParam(node);
                        checkName(param.name(), node, names, reserved, true);
                        params.add(param);
                    } else if (kind.equals("Var")) {
                        // Переменная — внутреннее состояние графа: имя не должно совпасть со свойствами виджета.
                        Contract.Param variable = readParam(node);
                        checkName(variable.name(), node, names, Set.of(), true);
                        vars.add(variable);
                    } else if (kind.equals("Event")) {
                        Contract.Event event = readEvent(node);
                        checkName(event.name(), node, names, reserved, false);
                        events.add(event);
                    } else {
                        throw fail(node.location(), "Component.Contract can hold <Param>, <Var> and <Event>, got <"
                                + node.type().qualified() + ">.");
                    }
                }
                return new Contract(params, vars, events);
            }

            private List<FunctionDefinition> readFunctions(UiProperty property, Contract contract) {
                if (property.value() instanceof UiValue.Literal matchedLiteral3 && matchedLiteral3.text().isBlank()) return List.of();
                if (!(property.value() instanceof UiValue.Elements matchedElements4)) {
                    throw fail(property.location(), "Component.Functions must contain <Function> elements.");
                }
                List<FunctionDefinition> functions = new ArrayList<>();
                Set<String> names = new HashSet<>();
                for (UiContent item : matchedElements4.content()) {
                    if (item instanceof UiContent.Text text) {
                        if (!text.blank()) throw fail(property.location(), "Component.Functions cannot contain text.");
                        continue;
                    }
                    if (!(item instanceof UiNode node)) continue;
                    if (!node.type().local().equals("Function")) {
                        throw fail(node.location(), "Component.Functions can hold <Function>, got <"
                                + node.type().qualified() + ">.");
                    }
                    FunctionDefinition function = readFunction(node, contract);
                    if (!names.add(function.name())) {
                        throw fail(node.location(), "Function '" + function.name() + "' is declared twice.");
                    }
                    functions.add(function);
                }
                return functions;
            }

            private FunctionDefinition readFunction(UiNode node, Contract contract) {
                Attributes attributes = readAttributes(node, FUNCTION_ATTRIBUTES);
                String name = attributes.required("Name");
                if (!IDENTIFIER.matcher(name).matches()) {
                    throw fail(node.location(), "'" + name + "' is not a valid function name. Use letters, digits and "
                            + "underscores, starting with a letter.");
                }
                List<Contract.Param> locals = new ArrayList<>();
                Set<String> names = new HashSet<>();
                for (UiNode child : node.children()) {
                    if (!child.type().local().equals("Var")) continue;
                    Contract.Param local = readParam(child);
                    if (contract.var(local.name()).isPresent()) {
                        throw fail(child.location(), "Function '" + name + "': variable '" + local.name()
                                + "' has the same name as a variable of the widget.");
                    }
                    checkName(local.name(), child, names, Set.of(), true);
                    locals.add(local);
                }
                GraphDefinition body = GraphDefinition.read(node.content(), node.location(), "Function '" + name + "'",
                        Set.of("Var"), this::fail);
                String pure = attributes.optional("Pure");
                return new FunctionDefinition(name, pins(name, "Inputs", attributes), pins(name, "Outputs", attributes),
                        pure != null && pure.trim().equalsIgnoreCase("true"), locals, body,
                        attributes.optional("Description"), node.location());
            }

            private List<Contract.Arg> pins(String function, String attribute, Attributes attributes) {
                List<Contract.Arg> pins = readEventArgs("Function '" + function + "'", attributes, attribute);
                for (Contract.Arg pin : pins) {
                    if (pin.name().equals("exec") || pin.name().equals("then") || pin.name().equals("Name")) {
                        throw fail(attributes.locationOf(attribute), "Function '" + function + "': the name '" + pin.name()
                                + "' is reserved.");
                    }
                }
                return pins;
            }

            private void checkName(String name, UiNode node, Set<String> names, Set<String> reserved, boolean param) {
                if (!IDENTIFIER.matcher(name).matches()) {
                    throw fail(node.location(), "'" + name + "' is not a valid " + (param ? "parameter" : "event")
                            + " name. Use letters, digits and underscores, starting with a letter.");
                }
                if (name.equals(Contract.CONSTRUCT) || name.equals(Contract.DESTRUCT)) {
                    throw fail(node.location(), "'" + name + "' is a reserved lifecycle event and cannot be declared.");
                }
                if (reserved.contains(name)) {
                    throw fail(node.location(), "'" + name + "' clashes with a built-in widget property. "
                            + "Choose another name.");
                }
                if (!names.add(name)) {
                    throw fail(node.location(), "Duplicate name '" + name + "' in Component.Contract.");
                }
            }

            private Contract.Param readParam(UiNode node) {
                Attributes attributes = attributes(node, PARAM_ATTRIBUTES);
                String name = attributes.required("Name");
                ParamType type;
                try {
                    type = ParamType.parse(attributes.required("Type"));
                } catch (IllegalArgumentException failure) {
                    throw fail(attributes.locationOf("Type"), "Param '" + name + "': " + failure.getMessage());
                }
                String defaultText = attributes.optional("Default");
                Object value = type.defaultValue();
                if (defaultText != null) {
                    if (!type.textual()) {
                        throw fail(attributes.locationOf("Default"), "Param '" + name
                                + "' is an object and cannot have a text Default.");
                    }
                    try {
                        value = type.parse(defaultText, LoadContext.DEFAULT);
                    } catch (RuntimeException failure) {
                        throw fail(attributes.locationOf("Default"), "Param '" + name + "' default '" + defaultText
                                + "' is not a valid " + type.name() + ": " + failure.getMessage());
                    }
                }
                return new Contract.Param(name, type, defaultText, value,
                        attributes.optional("Description") == null ? "" : attributes.optional("Description"),
                        node.location());
            }

            private Contract.Event readEvent(UiNode node) {
                Attributes attributes = attributes(node, EVENT_ATTRIBUTES);
                String name = attributes.required("Name");
                Contract.Direction direction = Contract.Direction.OUT;
                String directionText = attributes.optional("Direction");
                if (directionText != null) {
                    direction = switch (directionText.trim().toLowerCase(Locale.ROOT)) {
                        case "in" -> Contract.Direction.IN;
                        case "out" -> Contract.Direction.OUT;
                        default -> throw fail(attributes.locationOf("Direction"), "Event '" + name
                                + "' has Direction '" + directionText + "'. Use In or Out.");
                    };
                }
                boolean coalesce = false;
                String coalesceText = attributes.optional("Coalesce");
                if (coalesceText != null) {
                    coalesce = switch (coalesceText.trim().toLowerCase(Locale.ROOT)) {
                        case "true" -> true;
                        case "false" -> false;
                        default -> throw fail(attributes.locationOf("Coalesce"), "Event '" + name
                                + "' has Coalesce '" + coalesceText + "'. Use true or false.");
                    };
                    if (coalesce && direction != Contract.Direction.IN) {
                        throw fail(attributes.locationOf("Coalesce"), "Event '" + name
                                + "': Coalesce only applies to incoming events.");
                    }
                }
                return new Contract.Event(name, direction, readEventArgs("Event '" + name + "'", attributes, "Args"),
                        coalesce, node.location());
            }

            private List<Contract.Arg> readEventArgs(String owner, Attributes attributes, String attribute) {
                String text = attributes.optional(attribute);
                if (text == null || text.isBlank()) return List.of();
                List<Contract.Arg> args = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                for (String part : text.split(",")) {
                    String trimmed = part.trim();
                    int colon = trimmed.indexOf(':');
                    String[] pieces = colon < 0 ? new String[]{trimmed}
                            : new String[]{trimmed.substring(0, colon), trimmed.substring(colon + 1)};
                    if (pieces.length != 2 || pieces[0].trim().isEmpty() || pieces[1].trim().isEmpty()) {
                        throw fail(attributes.locationOf(attribute), owner + " argument '" + part.trim()
                                + "' must look like name:type.");
                    }
                    String argName = pieces[0].trim();
                    if (!IDENTIFIER.matcher(argName).matches()) {
                        throw fail(attributes.locationOf(attribute), owner + " argument name '" + argName
                                + "' is not valid.");
                    }
                    if (!seen.add(argName)) {
                        throw fail(attributes.locationOf(attribute), owner + " declares argument '"
                                + argName + "' twice.");
                    }
                    try {
                        args.add(new Contract.Arg(argName, ParamType.parse(pieces[1])));
                    } catch (IllegalArgumentException failure) {
                        throw fail(attributes.locationOf(attribute), owner + " argument '" + argName
                                + "': " + failure.getMessage());
                    }
                }
                return args;
            }

            private UiNode readBody(UiNode root, UiProperty content) {
                List<UiNode> direct = root.children();
                UiNode explicit = null;
                if (content != null) {
                    if (!(content.value() instanceof UiValue.Elements matchedElements5)) {
                        throw fail(content.location(), "Component.Content must contain exactly one widget.");
                    }
                    for (UiContent item : matchedElements5.content()) {
                        if (item instanceof UiContent.Text text && !text.blank()) {
                            throw fail(content.location(), "Component.Content cannot contain text.");
                        }
                        if (item instanceof UiNode node) {
                            if (explicit != null) {
                                throw fail(node.location(), "Component.Content must contain exactly one widget.");
                            }
                            explicit = node;
                        }
                    }
                }
                if (explicit != null && !direct.isEmpty()) {
                    throw fail(direct.get(0).location(),
                            "Put the body either in Component.Content or directly inside Component, not both.");
                }
                if (explicit != null) return explicit;
                if (direct.size() > 1) {
                    throw fail(direct.get(1).location(), "A component has exactly one root widget.");
                }
                if (direct.isEmpty()) {
                    throw fail(root.location(), "Component '" + id + "' has no body: add one root widget.");
                }
                return direct.get(0);
            }

            private Set<String> reservedNames() {
                Set<String> reserved = new HashSet<>(Set.of("id", "name", "Name", "key"));
                // Общие свойства есть у любого виджета; StackPanel не добавляет к ним своих.
                Schema.builtIns().type("StackPanel").orElseThrow()
                        .properties().forEach(property -> reserved.add(property.name()));
                return reserved;
            }

            private Attributes attributes(UiNode node, Set<String> allowed) {
                Attributes attributes = readAttributes(node, allowed);
                if (!node.children().isEmpty()) {
                    throw fail(node.children().get(0).location(), "<" + node.type().local() + "> cannot contain elements.");
                }
                return attributes;
            }

            private Attributes readAttributes(UiNode node, Set<String> allowed) {
                Attributes attributes = new Attributes(node);
                for (UiProperty property : node.properties()) {
                    if (property.owner() != null || property.value() instanceof UiValue.Elements
                            || property.form() == UiProperty.Form.ELEMENT) {
                        throw fail(property.location(), "<" + node.type().local() + "> only takes attributes, got '"
                                + property.displayName() + "'.");
                    }
                    if (!isPlainOrLanguage(property.name()) || !allowed.contains(property.name().local())) {
                        throw fail(property.location(), "Unknown attribute '" + property.displayName() + "' on <"
                                + node.type().local() + ">. Allowed: " + String.join(", ", new TreeSet<>(allowed)) + ".");
                    }
                    attributes.put(property.name().local(), literal(property), property.location());
                }
                return attributes;
            }

            private String literal(UiProperty property) {
                if (property.value() instanceof UiValue.Literal matchedLiteral6) return matchedLiteral6.text();
                throw fail(property.location(), "'" + property.displayName() + "' must be plain text.");
            }

            private XamlLoadException fail(SourceLocation at, String message) {
                return new XamlLoadException("Component '" + id + "': " + message, at, null);
            }

            /**
             * Атрибуты одного элемента контракта с позициями.
             */
            private final class Attributes {
                private final UiNode node;
                private final Map<String, String> values = new LinkedHashMap<>();
                private final Map<String, SourceLocation> locations = new HashMap<>();

                Attributes(UiNode node) {
                    this.node = node;
                }

                void put(String name, String value, SourceLocation location) {
                    values.put(name, value);
                    locations.put(name, location);
                }

                String required(String name) {
                    String value = values.get(name);
                    if (value == null || value.isBlank()) {
                        throw fail(node.location(), "<" + node.type().local() + "> requires " + name + ".");
                    }
                    return value.trim();
                }

                String optional(String name) {
                    return values.get(name);
                }

                SourceLocation locationOf(String name) {
                    return locations.getOrDefault(name, node.location());
                }
            }
        }
}
