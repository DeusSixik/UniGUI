package dev.sixik.unigui.xaml.logic;

import dev.sixik.unigui.xaml.component.Components;
import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.component.Library;
import dev.sixik.unigui.xaml.component.WidgetMembers;
import dev.sixik.unigui.xaml.logic.node.BlueprintNodes;
import dev.sixik.unigui.xaml.logic.node.NodePalette;
import dev.sixik.unigui.xaml.logic.node.NodeRegistry;
import dev.sixik.unigui.xaml.logic.node.NodeType;
import dev.sixik.unigui.xaml.struct.Structs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Каталог нод, которые можно добавить в граф компонента: общие ноды, ноды по событиям и параметрам контракта и вызовы
 * зарегистрированных функций. Редактор показывает каталог в палитре графа.
 *
 * <p>Каждая запись добавляется с готовыми атрибутами, поэтому граф остаётся собираемым сразу после добавления.</p>
 */
public final class NodeCatalog {
    private NodeCatalog() {
    }

    /**
     * Строит каталог для контракта.
     *
     * @param contract контракт компонента
     * @return записи по группам в порядке показа
     */
    public static List<Entry> entries(Contract contract) {
        return entries(contract, List.of(), List.of());
    }

    /**
     * Строит каталог с нодами, которым нужен выбор из документа или реестров: виджеты тела ({@code Widget.*}),
     * зарегистрированные структуры ({@code Struct.*}), компоненты ({@code Component.Create}) и пользовательские
     * события графа ({@code Event.Call}).
     *
     * @param contract     контракт компонента
     * @param widgets      именованные виджеты тела
     * @param customEvents имена пользовательских событий, объявленных в графе
     * @return записи по группам в порядке показа
     */
    public static List<Entry> entries(Contract contract, List<Target> widgets, List<String> customEvents) {
        return entries(contract, GraphSource.EVENTS, widgets, customEvents);
    }

    /**
     * Каталог для графа событий или для функции: у функции нет событий и задержек, зато есть выход и свои переменные.
     *
     * @param contract     контракт компонента
     * @param function     имя функции или {@link GraphSource#EVENTS}
     * @param widgets      именованные виджеты тела
     * @param customEvents имена пользовательских событий
     * @return записи по группам в порядке показа
     */
    public static List<Entry> entries(Contract contract, String function, List<Target> widgets,
                                      List<String> customEvents) {
        return Library.in(contract.library(), () -> build(contract, contract.function(function).orElse(null), widgets,
                customEvents));
    }

    private static List<Entry> build(Contract contract, FunctionDefinition function, List<Target> widgets,
                                     List<String> customEvents) {
        // Каждая нода сама решает, сколько записей ей нужно: по одной на параметр, событие, анимацию…
        NodePalette palette = new NodePalette(contract, function, widgets, customEvents);
        for (NodeType type : NodeRegistry.types(BlueprintNodes.class)) type.palette(palette);
        return new ArrayList<>(palette.entries());
    }

    /**
     * @param variable переменная
     * @return ноды для неё: чтение и запись, а у списка, множества и словаря ещё и правка на месте
     */
    public static List<Entry> variable(Contract.Param variable) {
        String name = variable.name();
        List<Entry> entries = new ArrayList<>();
        entries.add(entry("Var.Get", "Get " + name, "Variables", "Name", name));
        entries.add(entry("Var.Set", "Set " + name, "Variables", "Name", name));
        if (variable.type().element() != null) {
            entries.add(entry("Var.AddItem", "Add to " + name, "Variables", "Name", name));
            entries.add(entry("Var.RemoveItem", "Remove from " + name, "Variables", "Name", name));
            entries.add(entry("Var.Clear", "Clear " + name, "Variables", "Name", name));
        }
        return entries;
    }

    /**
     * Ноды, которые имеют смысл только для ссылки на виджет: его свойства, параметры и события. В общем каталоге их
     * нет, потому что записей было бы по несколько на каждое свойство каждого виджета.
     *
     * @param contract контракт документа
     * @param function имя функции или {@link GraphSource#EVENTS}
     * @param type     тип выхода, от которого тянут провод
     * @return записи в порядке показа; пусто для остальных типов
     */
    public static List<Entry> forWire(Contract contract, String function, String type) {
        if (!WidgetMembers.isReference(type)) return List.of();
        List<Entry> entries = new ArrayList<>();
        if (type.startsWith(WidgetMembers.COMPONENT))
            entries.addAll(authored(contract, function, WidgetMembers.tag(type)));
        entries.addAll(Library.in(contract.library(), () -> members(type)));
        return entries;
    }

    /**
     * Ноды, которые ставят параметры шейдера фона виджета. Параметры берутся только из графа шейдера: шейдер на GLSL
     * их не объявляет. Матрицы с виджета не задаются и не предлагаются.
     *
     * @param parameters параметры графа шейдера, который стоит фоном у виджета
     * @return записи без группы: в палитре провода они идут первыми
     */
    public static List<Entry> shaderParameters(List<dev.sixik.unigui.xaml.shader.ShaderParameter> parameters) {
        List<Entry> entries = new ArrayList<>();
        for (dev.sixik.unigui.xaml.shader.ShaderParameter parameter : parameters) {
            if (dev.sixik.unigui.xaml.schema.ShaderParameterProperties.contractType(parameter.type()) == null) continue;
            entries.add(entry("Widget.SetShaderParameter", "Set Shader " + parameter.name(), "",
                    "Parameter", parameter.name(), "ShaderType", parameter.type()));
        }
        return entries;
    }

    /**
     * Свойства виджета: частые идут первыми и без группы, остальные — по категориям.
     */
    private static List<Entry> members(String type) {
        List<Entry> entries = new ArrayList<>();
        if (WidgetMembers.container(type)) {
            entries.add(entry("Widget.AddChild", "Add child", ""));
            entries.add(entry("Widget.Clear", "Clear children", ""));
        } else if (type.startsWith("component")) {
            entries.add(entry("Widget.AddChild", "Add child", "")); // созданный виджет кладут в контейнер
        }
        for (WidgetMembers.Member member : WidgetMembers.of(type)) {
            String group = dev.sixik.unigui.xaml.component.WidgetVariables.main(member.name()) || member.category().isEmpty()
                    ? "" : member.category();
            String words = words(member.name());
            if (member.readable()) entries.add(entry("Widget.Get", "Get " + words, group, "Property", member.name()));
            entries.add(entry("Widget.Set", "Set " + words, group, "Property", member.name()));
        }
        return entries;
    }

    /**
     * Имя свойства словами: {@code horizontalAlignment} — «Horizontal Alignment».
     */
    private static String words(String property) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < property.length(); i++) {
            char at = property.charAt(i);
            if (i == 0) at = Character.toUpperCase(at);
            else if (Character.isUpperCase(at) && !Character.isUpperCase(property.charAt(i - 1))) text.append(' ');
            text.append(at);
        }
        return text.toString();
    }

    private static List<Entry> authored(Contract contract, String function, String tag) {
        Contract target = Library.in(contract.library(), () -> Components.find(tag)).map(
                dev.sixik.unigui.xaml.component.ComponentDefinition::contract).orElse(null);
        if (target == null) return List.of();
        List<Entry> entries = new ArrayList<>();
        for (Contract.Event event : target.events()) {
            if (event.direction() == Contract.Direction.IN) {
                entries.add(entry("Component.Send", "Send " + event.name(), "", "Event", event.name()));
            } else if (function.isEmpty()) {
                entries.add(entry("Dispatcher.Bind", "Bind " + event.name(), "", "Event", event.name()));
            }
        }
        for (Contract.Param param : target.params()) {
            entries.add(entry("Component.Get", "Get " + param.name(), "", "Name", param.name()));
            entries.add(entry("Component.Set", "Set " + param.name(), "", "Name", param.name()));
        }
        return entries;
    }

    /**
     * Значения, из которых выбирается атрибут ноды: вместо ручного ввода редактор показывает список.
     *
     * @param contract     контракт
     * @param type         тип ноды
     * @param attribute    имя атрибута
     * @param attributes   текущие атрибуты ноды
     * @param widgets      именованные виджеты тела
     * @param customEvents пользовательские события графа
     * @return варианты; пустой список значит свободный ввод
     */
    public static List<String> attributeOptions(Contract contract, String type, String attribute,
                                                Map<String, String> attributes, List<Target> widgets,
                                                List<String> customEvents) {
        return Library.in(contract.library(), () -> options(contract, type, attribute, attributes, widgets, customEvents));
    }

    /**
     * То же, но с учётом графа: у нод, работающих со ссылкой на виджет, предлагаются параметры и события того виджета,
     * на который ссылка ведёт, а у нод переменных — ещё и локальные переменные функции.
     *
     * @param contract     контракт
     * @param function     имя функции или {@link GraphSource#EVENTS}
     * @param graph        граф
     * @param node         нода
     * @param attribute    имя атрибута
     * @param widgets      именованные виджеты тела
     * @param customEvents пользовательские события графа
     * @return варианты; пустой список значит свободный ввод
     */
    public static List<String> attributeOptions(Contract contract, String function, GraphDefinition graph,
                                                GraphDefinition.Node node, String attribute, List<Target> widgets,
                                                List<String> customEvents) {
        String type = node.type();
        boolean reference = type.equals("Component.Get") || type.equals("Component.Set")
                || type.equals("Component.Send") || type.equals("Dispatcher.Bind");
        if (reference && !attribute.equals("Handler")) {
            Contract target = GraphCompiler.referenced(contract, function, graph, node, "target").orElse(null);
            if (target == null) return List.of();
            if (attribute.equals("Name")) return names(target.params());
            boolean bind = type.equals("Dispatcher.Bind");
            return target.events().stream().filter(event -> bind == (event.direction() == Contract.Direction.OUT))
                    .map(Contract.Event::name).toList();
        }
        if (type.startsWith("Widget.") && attribute.equals("Property") && !node.attributes().containsKey("Target")) {
            boolean read = type.equals("Widget.Get");
            return Library.in(contract.library(), () -> WidgetMembers.of(
                            GraphCompiler.incoming(contract, function, graph, node, "target")).stream()
                    .filter(member -> !read || member.readable()).map(WidgetMembers.Member::name).toList());
        }
        FunctionDefinition owner = contract.function(function).orElse(null);
        if (owner != null && attribute.equals("Name") && type.startsWith("Var.")) {
            List<Contract.Param> variables = new ArrayList<>(owner.locals());
            variables.addAll(contract.vars());
            return variableNames(type, variables);
        }
        return attributeOptions(contract, type, attribute, node.attributes(), widgets, customEvents);
    }

    private static List<String> variableNames(String type, List<Contract.Param> variables) {
        boolean list = type.equals("Var.AddItem") || type.equals("Var.RemoveItem") || type.equals("Var.Clear");
        return variables.stream().filter(variable -> !list || variable.type().element() != null)
                .map(Contract.Param::name).toList();
    }

    private static List<String> names(List<Contract.Param> params) {
        return params.stream().map(Contract.Param::name).toList();
    }

    private static List<String> options(Contract contract, String type, String attribute, Map<String, String> attributes,
                                        List<Target> widgets, List<String> customEvents) {
        List<String> declared = NodeRegistry.find(BlueprintNodes.class, type).map(node -> node.attributeOptions(attribute)).orElse(List.of());
        if (!declared.isEmpty()) return declared;
        return switch (attribute) {
            case "Of" -> dev.sixik.unigui.xaml.component.ParamType.names();
            case "KeyType" -> dev.sixik.unigui.xaml.component.ParamType.keyNames();
            case "Handler" -> List.copyOf(customEvents);
            case "Op" -> GraphCompiler.compareOperators();
            case "ValueType" -> dev.sixik.unigui.xaml.component.ParamType.textualNames();
            case "Value" -> "bool".equals(attributes.get("ValueType")) ? List.of("false", "true") : List.of();
            case "Target" -> type.startsWith("Widget.") ? widgets.stream().map(Target::name).toList() : List.of();
            case "Property" -> widgets.stream().filter(widget -> widget.name().equals(attributes.get("Target")))
                    .findFirst().map(type.equals("Widget.Get") ? Target::readable : Target::writable).orElse(List.of());
            case "Struct" -> Structs.names();
            case "Component" -> Components.available();
            case "Name" -> switch (type) {
                case "Param.Get", "Param.Set" -> names(contract.params());
                case "Var.Get", "Var.Set", "Var.AddItem", "Var.RemoveItem", "Var.Clear" ->
                        variableNames(type, contract.vars());
                case "Function.Call" -> contract.functions().stream().map(FunctionDefinition::name).toList();
                case "Native.Call" -> contract.natives().stream().map(Contract.Native::name).toList();
                case "Native.Parent" -> contract.natives().stream().filter(Contract.Native::overridable)
                        .map(Contract.Native::name).toList();
                case "Event.Call" -> List.copyOf(customEvents);
                case "Animation.Play", "Animation.Reverse", "Animation.Stop", "Animation.IsPlaying",
                     "Animation.Finished" -> contract.animations().stream().map(
                        dev.sixik.unigui.xaml.animation.AnimationDefinition::name).toList();
                default -> List.of();
            };
            default -> List.of();
        };
    }

    /**
     * Допустимые значения входа, если их набор известен: вместо ввода текста редактор показывает список.
     *
     * @param contract контракт
     * @param function имя функции или {@link GraphSource#EVENTS}
     * @param graph    граф
     * @param node     нода
     * @param pin      вход
     * @return значения; пустой список значит свободный ввод
     */
    public static List<String> pinOptions(Contract contract, String function, GraphDefinition graph,
                                          GraphDefinition.Node node, String pin) {
        if (!node.type().equals("Widget.Set") || !pin.equals("value")) return List.of();
        String property = node.attributes().getOrDefault("Property", "");
        String target = node.attributes().getOrDefault("Target", "");
        return Library.in(contract.library(), () -> WidgetMembers.find(target.isEmpty()
                        ? GraphCompiler.incoming(contract, function, graph, node, "target")
                        : contract.widget(target).map(WidgetMembers::referenceType).orElse(""), property)
                .map(WidgetMembers.Member::options).orElse(List.of()));
    }

    /**
     * Вид ассета, который ставит вход ноды: у {@code Widget.Set} это вид свойства виджета (картинка, предмет, блок,
     * сущность). Редактор показывает на входе поле выбора ассета, куда его можно и перетащить.
     *
     * @param contract контракт
     * @param function имя функции или {@link GraphSource#EVENTS}
     * @param graph    граф
     * @param node     нода
     * @param pin      вход
     * @return вид; пусто, если вход не ассет
     */
    public static java.util.Optional<dev.sixik.unigui.xaml.edit.GameAssets.Kind> pinAsset(
            Contract contract, String function, GraphDefinition graph, GraphDefinition.Node node, String pin) {
        if (!node.type().equals("Widget.Set") || !pin.equals("value")) return java.util.Optional.empty();
        String property = node.attributes().getOrDefault("Property", "");
        String target = node.attributes().getOrDefault("Target", "");
        return Library.in(contract.library(), () -> WidgetMembers.asset(target.isEmpty()
                ? GraphCompiler.incoming(contract, function, graph, node, "target")
                : contract.widget(target).map(WidgetMembers::referenceType).orElse(""), property));
    }

    /**
     * Ноды одного виджета. Это только ссылка на него: свойства, параметры и события предлагаются, когда из неё тянут
     * провод (см. {@link #forWire}).
     *
     * @param widget виджет
     * @return записи в порядке показа
     */
    public static List<Entry> entries(Target widget) {
        return List.of(entry("Widget.Reference", "Get " + widget.name(), "Widgets", "Target", widget.name()));
    }

    /**
     * Значение входа, который не заполнили и не подключили.
     *
     * @param type тип ноды
     * @param pin  вход
     * @return значение, с которым нода сработает; пусто, если это обычный ноль или пустой текст
     */
    public static java.util.Optional<String> initial(String type, String pin) {
        boolean animation = type.equals("Animation.Play") || type.equals("Animation.Reverse");
        return animation && (pin.equals("speed") || pin.equals("loops")) ? java.util.Optional.of("1") : java.util.Optional.empty();
    }

    /**
     * @param name   имя анимации
     * @param events {@code true}, если граф принимает события
     * @return ноды анимации: запустить, отмотать, остановить, узнать, идёт ли она, и событие о конце
     */
    public static List<Entry> animation(String name, boolean events) {
        List<Entry> entries = new ArrayList<>();
        for (String type : List.of("Animation.Play", "Animation.Reverse", "Animation.Stop", "Animation.IsPlaying",
                "Animation.Finished")) {
            if (!events && type.equals("Animation.Finished")) continue;
            entries.add(entry(type, animationTitle(type, name), "Animations", "Name", name));
        }
        return entries;
    }

    private static String animationTitle(String type, String name) {
        return switch (type) {
            case "Animation.Play" -> "Play " + name;
            case "Animation.Reverse" -> "Play " + name + " backwards";
            case "Animation.Stop" -> "Stop " + name;
            case "Animation.IsPlaying" -> "Is " + name + " playing";
            default -> "On " + name + " finished";
        };
    }

    private static Entry entry(String type, String title, String category, String... attributes) {
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i < attributes.length; i += 2) values.put(attributes[i], attributes[i + 1]);
        return new Entry(type, title, category, values);
    }

    /**
     * Подпись ноды в графе: из каталога, если тип и атрибуты совпадают с записью, иначе сам тип.
     *
     * @param contract   контракт
     * @param type       тип ноды
     * @param attributes атрибуты ноды
     * @return подпись для заголовка
     */
    public static String titleOf(Contract contract, String type, Map<String, String> attributes) {
        if (type.equals("Event.Custom") && attributes.containsKey("Name")) return "On " + attributes.get("Name");
        if (type.equals("Event.Call") && attributes.containsKey("Name")) return "Raise " + attributes.get("Name");
        String name = attributes.getOrDefault("Name", "");
        String event = attributes.getOrDefault("Event", "");
        if (type.startsWith("Animation.")) return animationTitle(type, name);
        switch (type) {
            case "Component.Get" -> {
                return name.isEmpty() ? "Get parameter" : "Get " + name;
            }
            case "Component.Set" -> {
                return name.isEmpty() ? "Set parameter" : "Set " + name;
            }
            case "Component.Send" -> {
                return event.isEmpty() ? "Send event" : "Send " + event;
            }
            case "Dispatcher.Bind" -> {
                return event.isEmpty() ? "Bind event" : "Bind " + event;
            }
            case "Component.Create" -> {
                return "Create " + attributes.getOrDefault("Component", "");
            }
            case "Widget.Create" -> {
                return "Create " + attributes.getOrDefault("Widget", "Widget");
            }
            case "Var.Get" -> {
                return "Get " + name;
            }
            case "Var.Set" -> {
                return "Set " + name;
            }
            case "Var.AddItem" -> {
                return "Add to " + name;
            }
            case "Var.RemoveItem" -> {
                return "Remove from " + name;
            }
            case "Var.Clear" -> {
                return "Clear " + name;
            }
            case "Function.Call", "Native.Call" -> {
                return name;
            }
            case "Native.Parent" -> {
                return "Parent: " + name;
            }
            case FunctionDefinition.ENTRY -> {
                return "Start";
            }
            case FunctionDefinition.RETURN -> {
                return "Return";
            }
            case "Struct.Make" -> {
                return "Make " + attributes.getOrDefault("Struct", "");
            }
            case "Struct.Break" -> {
                return "Break " + attributes.getOrDefault("Struct", "");
            }
            case "Widget.Reference" -> {
                return "Get " + attributes.getOrDefault("Target", "widget");
            }
            case "Widget.SetShaderParameter" -> {
                String target = attributes.getOrDefault("Target", "");
                return "Set Shader " + (target.isEmpty() ? "" : target + ".") + attributes.getOrDefault("Parameter", "");
            }
            default -> {
            }
        }
        if (type.startsWith("Widget.") && attributes.getOrDefault("Target", "").isEmpty()) {
            String property = attributes.containsKey("Property") ? words(attributes.get("Property")) : "property";
            switch (type) {
                case "Widget.Get" -> {
                    return "Get " + property;
                }
                case "Widget.Set" -> {
                    return "Set " + property;
                }
                case "Widget.AddChild" -> {
                    return "Add child";
                }
                case "Widget.Clear" -> {
                    return "Clear children";
                }
                default -> {
                }
            }
        }
        if (type.startsWith("Widget.") && attributes.containsKey("Target")) {
            String target = attributes.get("Target");
            String property = attributes.containsKey("Property") ? target + "." + attributes.get("Property") : target;
            switch (type) {
                case "Widget.Get" -> {
                    return "Get " + property;
                }
                case "Widget.Set" -> {
                    return "Set " + property;
                }
                case "Widget.AddChild" -> {
                    return "Add child to " + target;
                }
                case "Widget.Clear" -> {
                    return "Clear " + target;
                }
                default -> {
                }
            }
        }
        for (Entry entry : entries(contract)) {
            if (!entry.type().equals(type)) continue;
            String declared = entry.attributes().get("Name");
            if (declared == null || declared.equals(attributes.get("Name"))) return entry.title();
        }
        String subject = attributes.get("Name");
        if (subject == null) subject = attributes.get("Target");
        if (subject == null) subject = attributes.get("Struct");
        return subject == null ? type : type + " " + subject;
    }

    /**
     * Виджет, к которому обращаются ноды {@code Widget.*}.
     *
     * @param name      имя: {@code id} виджета
     * @param main      частые свойства, для которых ноды предлагаются сразу
     * @param readable  свойства, которые можно прочитать
     * @param writable  свойства, которые можно задать
     * @param container {@code true}, если виджет принимает детей
     * @param component тег виджета, если он собран автором: на такой можно взять ссылку; иначе пустая строка
     */
    public record Target(String name, List<String> main, List<String> readable, List<String> writable,
                         boolean container, String component) {
        public Target(String name, List<String> main, List<String> readable, List<String> writable, boolean container) {
            this(name, main, readable, writable, container, "");
        }

        public Target {
            main = List.copyOf(main);
            readable = List.copyOf(readable);
            writable = List.copyOf(writable);
        }
    }

    /**
     * Запись каталога.
     *
     * @param type       тип ноды ({@code Math.Add}, {@code Param.Set}…)
     * @param title      подпись в палитре и в заголовке ноды
     * @param category   группа в палитре
     * @param attributes атрибуты, с которыми нода добавляется
     */
    public record Entry(String type, String title, String category, Map<String, String> attributes) {
        public Entry {
            // Порядок сохраняется: в нём атрибуты попадают в документ.
            attributes = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        }
    }
}
