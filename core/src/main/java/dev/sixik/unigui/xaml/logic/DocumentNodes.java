package dev.sixik.unigui.xaml.logic;

import dev.sixik.unigui.xaml.component.*;
import dev.sixik.unigui.xaml.logic.node.*;
import dev.sixik.unigui.xaml.pack.UiPacks;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.struct.StructType;
import dev.sixik.unigui.xaml.struct.Structs;

import java.util.*;

/**
 * Ноды, которые зависят от документа: события, параметры, переменные, функции, анимации, задержки, ссылки на
 * виджеты, структуры и созданные компоненты. Что именно нода делает, она узнаёт в {@code ports()} из
 * {@link NodeScope} и запоминает в полях.
 */
public final class DocumentNodes {
    /**
     * Ссылка на экземпляр компонента: результат {@code Component.Create}, цель {@code Dispatcher.Bind}.
     */
    static final String COMPONENT = "component";
    /**
     * Ссылка на любой виджет; {@code widget:Label} уточняет, на какой.
     */
    static final String WIDGET = "widget";
    private static final String EXEC = PinTypes.EXEC;
    private static final String ANY = PinTypes.ANY;

    private DocumentNodes() {
    }

    private static String node(NodeScope scope) {
        return "Node '" + scope.nodeId() + "'";
    }

    private static Map<String, Object> values(FlowNode node, List<Contract.Arg> args) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (Contract.Arg arg : args) values.put(arg.name(), inputOf(node, arg.name()));
        return values;
    }

    private static Object inputOf(dev.sixik.unigui.xaml.logic.node.BaseNode node, String pin) {
        return ((Inputs) node).read(pin);
    }

    /**
     * Аргументы пользовательского события: {@code name:type, name:type}.
     *
     * @param nodeId идентификатор ноды для сообщений
     * @param text   запись аргументов или {@code null}
     * @return аргументы
     * @throws NodeDescriptionException если запись неверна
     */
    static List<Contract.Arg> parseArgs(String nodeId, String text) {
        if (text == null || text.isBlank()) return List.of();
        List<Contract.Arg> args = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String part : text.split(",")) {
            String trimmed = part.trim();
            int colon = trimmed.indexOf(':');
            String[] pieces = colon < 0 ? new String[]{trimmed}
                    : new String[]{trimmed.substring(0, colon), trimmed.substring(colon + 1)};
            if (pieces.length != 2 || pieces[0].trim().isEmpty() || pieces[1].trim().isEmpty()) {
                throw new NodeDescriptionException("Node '" + nodeId + "': argument '" + part.trim()
                        + "' must look like name:type.");
            }
            String name = pieces[0].trim();
            if (name.equals("sender") || name.equals("then") || !seen.add(name)) {
                throw new NodeDescriptionException("Node '" + nodeId + "': argument name '" + name
                        + "' is reserved or repeated.");
            }
            try {
                args.add(new Contract.Arg(name, ParamType.parse(pieces[1])));
            } catch (IllegalArgumentException failure) {
                throw new NodeDescriptionException("Node '" + nodeId + "': " + failure.getMessage());
            }
        }
        return args;
    }

    /**
     * @param type тип ссылки на виджет
     * @return контракт созданного компонента, если ссылка уточнена ({@code component:id})
     */
    static Optional<Contract> referencedContract(String type) {
        return type.startsWith(COMPONENT + ":") ? Components.find(type.substring(COMPONENT.length() + 1))
                .map(ComponentDefinition::contract) : Optional.empty();
    }

    private static void inputs(NodePorts ports, List<Contract.Arg> args) {
        for (Contract.Arg arg : args) ports.input(arg.name(), arg.type().name());
    }

    private static void outputs(NodePorts ports, List<Contract.Arg> args) {
        for (Contract.Arg arg : args) ports.output(arg.name(), arg.type().name());
    }

    private static FunctionDefinition enclosing(NodeScope scope) {
        if (scope.function() == null) {
            throw scope.fail(node(scope) + " (" + scope.type() + ") can only stand in a function.");
        }
        return scope.function();
    }

    private static Contract.Param declaredParam(NodeScope scope) {
        String name = scope.attributes().get("Name");
        if (name == null) throw scope.fail(node(scope) + " (" + scope.type() + ") requires Name.");
        return scope.contract().param(name).orElseThrow(() -> scope.fail(node(scope) + " refers to parameter '" + name
                + "' which the contract does not declare. Declared: "
                + scope.contract().params().stream().map(Contract.Param::name).toList() + "."));
    }

    private static Contract.Param declaredVar(NodeScope scope) {
        String name = scope.attributes().get("Name");
        if (name == null) throw scope.fail(node(scope) + " (" + scope.type() + ") requires Name.");
        Contract.Param local = scope.function() == null ? null : scope.function().local(name).orElse(null);
        if (local != null) return local;
        return scope.contract().var(name).orElseThrow(() -> scope.fail(node(scope) + " refers to variable '" + name
                + "' which the contract does not declare. Declared: "
                + scope.contract().vars().stream().map(Contract.Param::name).toList() + "."));
    }

    private static boolean local(NodeScope scope, Contract.Param variable) {
        return scope.function() != null && scope.function().local(variable.name()).isPresent();
    }

    private static String declaredAnimation(NodeScope scope) {
        String name = scope.required("Name");
        if (scope.contract().animation(name).isPresent()) return name;
        throw scope.fail(node(scope) + " refers to animation '" + name + "' which the widget does not declare. Declared: "
                + scope.contract().animations().stream()
                .map(dev.sixik.unigui.xaml.animation.AnimationDefinition::name).toList() + ".");
    }

    /**
     * Тип свойства ноды, получающей виджет ссылкой. Нода с атрибутом {@code Target} принимает что угодно: так работают
     * графы, собранные до появления ссылок.
     */
    private static String propertyType(NodeScope scope, String named, String property, boolean read) {
        if (named != null || property.isEmpty()) return ANY;
        String reference = scope.wired("target");
        if (!WidgetMembers.isReference(reference)) return ANY;
        WidgetMembers.Member member = WidgetMembers.find(reference, property).orElse(null);
        if (member == null && WidgetMembers.tag(reference).isEmpty())
            return ANY; // какой это виджет, станет ясно при запуске
        if (member == null) {
            throw new IllegalArgumentException(WidgetMembers.tag(reference) + " has no property '" + property + "'.");
        }
        if (read && !member.readable())
            throw new IllegalArgumentException("property '" + property + "' cannot be read.");
        return member.type();
    }

    private static StructType declaredStruct(NodeScope scope) {
        String name = scope.required("Struct");
        return Structs.find(name).orElseThrow(() -> scope.fail(node(scope) + " uses struct '" + name
                + "' which is not registered. Registered: " + Structs.names() + "."));
    }

    private static String parameterType(NodeScope scope, String name) {
        return referencedContract(scope.wired("target")).flatMap(found -> found.param(name))
                .map(param -> param.type().name()).orElse(ANY);
    }

    private static Contract.Native nativeOf(NodeScope scope) {
        String wanted = scope.required("Name");
        return scope.contract().nativeFunction(wanted).orElseThrow(() -> scope.fail(node(scope) + " calls Java function '"
                + wanted + "' which the screen's mod does not provide. Provided: "
                + scope.contract().natives().stream().map(Contract.Native::name).toList() + "."));
    }

    /**
     * Доступ к входам из общих помощников: у {@code BaseNode} они защищены.
     */
    private interface Inputs {
        Object read(String pin);
    }

    /**
     * Нода потока с доступом к входам по имени для помощников.
     */
    public abstract static class DocumentFlow extends FlowNode implements Inputs {
        @Override
        public final Object read(String pin) {
            return input(pin);
        }
    }

    /**
     * {@code Event.Construct}, {@code Event.Destruct} и обработчик события контракта {@code Event.<Имя>}.
     */
    @GraphNode(id = "Event.*", title = "On event", category = "Events", eventGraphOnly = true)
    public static final class OnEvent extends DocumentFlow {
        @OutputPort
        public Exec then;

        @Override
        protected void ports(NodePorts ports) {
            NodeScope scope = scope();
            String name = scope.suffix();
            ports.remove(FlowNode.EXEC).entry(name);
            if (name.equals("Construct") || name.equals("Destruct")) return;
            Contract.Event event = scope.contract().event(name).orElseThrow(() -> scope.fail(node(scope)
                    + " refers to event '" + name + "' which the contract does not declare. Declared: "
                    + scope.contract().events().stream().map(Contract.Event::name).toList() + "."));
            outputs(ports, event.args());
        }

        @Override
        protected void run() {
            then.fire();
        }

        @Override
        protected void palette(NodePalette palette) {
            palette.add("Event.Construct", "On Construct", "Events");
            palette.add("Event.Destruct", "On Destruct", "Events");
            // Любое событие контракта доступно в обеих формах: On обрабатывает его, Raise поднимает.
            for (Contract.Event event : palette.contract().events()) {
                palette.add("Event." + event.name(), "On " + event.name(), "Events");
            }
        }
    }

    /**
     * Пользовательское событие графа: точка входа с аргументами, которые записаны в самой ноде.
     */
    @GraphNode(id = "Event.Custom", title = "Custom event", category = "Events", eventGraphOnly = true)
    public static final class CustomEvent extends DocumentFlow {
        @NodeAttribute(initial = "CustomEvent")
        public String name;
        @NodeAttribute
        public String args;
        @OutputPort
        public Exec then;

        @Override
        protected void ports(NodePorts ports) {
            ports.remove(FlowNode.EXEC);
            // Аргументы берутся у самой ноды: палитра спрашивает форму события, которого в графе ещё нет.
            outputs(ports, parseArgs(scope().nodeId(), args));
            ports.output("sender", COMPONENT);
        }

        @Override
        protected void run() {
            then.fire();
        }
    }

    /**
     * Поднимает пользовательское событие графа.
     */
    @GraphNode(id = "Event.Call", title = "Raise custom event", category = "Events")
    public static final class CallCustomEvent extends DocumentFlow {
        @NodeAttribute
        public String name;
        @OutputPort
        public Exec then;
        private List<Contract.Arg> eventArgs = List.of();

        @Override
        protected void ports(NodePorts ports) {
            NodeScope scope = scope();
            if (name == null || name.isEmpty()) throw scope.fail(node(scope) + " requires Name.");
            GraphProgram.CustomEvent event = scope.customEvents().get(name);
            if (event == null) {
                throw scope.fail(node(scope) + " calls custom event '" + name
                        + "' which the graph does not declare. Declared: " + scope.customEvents().keySet() + ".");
            }
            eventArgs = event.args();
            inputs(ports, eventArgs);
            ports.toEnd("then");
        }

        @Override
        protected void run() {
            runtime().callCustom(name, Args.of(values(this, eventArgs)), null);
            then.fire();
        }

        @Override
        protected void palette(NodePalette palette) {
            for (String name : palette.customEvents())
                palette.add("Event.Call", "Raise " + name, "Events", "Name", name);
        }
    }

    /**
     * Поднимает событие контракта: исходящее уходит наружу, входящее граф ставит в очередь самому себе.
     */
    @GraphNode(id = "Raise.*", title = "Raise event", category = "Events")
    public static final class Raise extends DocumentFlow {
        @OutputPort
        public Exec then;
        private String name;
        private List<Contract.Arg> eventArgs = List.of();
        private boolean outgoing;

        @Override
        protected void ports(NodePorts ports) {
            NodeScope scope = scope();
            name = scope.suffix();
            Contract.Event event = scope.contract().event(name).orElseThrow(() -> scope.fail(node(scope)
                    + " raises event '" + name + "' which the contract does not declare."));
            eventArgs = event.args();
            outgoing = event.direction() == Contract.Direction.OUT;
            inputs(ports, eventArgs);
            ports.toEnd("then");
        }

        @Override
        protected void run() {
            Args args = Args.of(values(this, eventArgs));
            if (outgoing) runtime().instance().emit(name, args);
            else runtime().instance().send(name, args);
            then.fire();
        }

        @Override
        protected void palette(NodePalette palette) {
            for (Contract.Event event : palette.contract().events()) {
                palette.add("Raise." + event.name(), "Raise " + event.name(), "Events");
            }
        }
    }

    /**
     * Вызов функции из {@link GraphFunctions}.
     */
    @GraphNode(id = "Call.*", title = "Call function", category = "Functions")
    public static final class CallRegistered extends DocumentFlow {
        @OutputPort
        public Exec then;
        private GraphFunction function;

        @Override
        protected void ports(NodePorts ports) {
            NodeScope scope = scope();
            String name = scope.suffix();
            function = GraphFunctions.find(name).orElseThrow(() -> scope.fail(node(scope) + " calls function '" + name
                    + "' which is not registered. Registered: "
                    + GraphFunctions.all().stream().map(GraphFunction::name).toList() + "."));
            if (function.pure()) ports.pure().remove("then");
            for (GraphFunction.Param param : function.params()) ports.input(param.name(), param.type().name(), true);
            if (function.returns() != null) ports.output("result", function.returns().name());
            if (!function.pure()) ports.toEnd("then");
        }

        @Override
        protected void run() {
            Map<String, Object> values = new LinkedHashMap<>();
            for (GraphFunction.Param param : function.params()) {
                try {
                    values.put(param.name(), param.type().coerce(input(param.name())));
                } catch (IllegalArgumentException failure) {
                    throw new IllegalStateException("Argument '" + param.name() + "' of " + function.name() + ": "
                            + failure.getMessage());
                }
            }
            Object result = function.call(Args.of(values));
            if (function.returns() != null || function.pure()) output("result", result);
            if (!function.pure()) then.fire();
        }

        @Override
        protected void palette(NodePalette palette) {
            for (GraphFunction registered : GraphFunctions.all()) {
                palette.add("Call." + registered.name(), registered.name(), "Functions");
            }
        }
    }

    /**
     * Начало функции автора: её входы.
     */
    @GraphNode(id = FunctionDefinition.ENTRY, title = "Start", category = "Flow", palette = false)
    public static final class FunctionEntry extends DocumentFlow {
        @OutputPort
        public Exec then;

        @Override
        protected void ports(NodePorts ports) {
            ports.remove(FlowNode.EXEC);
            outputs(ports, enclosing(scope()).inputs());
        }

        @Override
        protected void run() {
            then.fire();
        }
    }

    /**
     * Конец функции автора: её выходы.
     */
    @GraphNode(id = FunctionDefinition.RETURN, title = "Return", category = "Flow")
    public static final class FunctionReturn extends DocumentFlow {
        private List<Contract.Arg> results = List.of();

        @Override
        protected void ports(NodePorts ports) {
            results = enclosing(scope()).outputs();
            inputs(ports, results);
        }

        @Override
        protected void run() {
            runtime().returns(values(this, results));
            context().stop();
        }

        @Override
        protected void palette(NodePalette palette) {
            if (!palette.events()) palette.addSelf();
        }
    }

    /**
     * Вызов функции автора; чистая функция вычисляется без потока.
     */
    @GraphNode(id = "Function.Call", title = "Call", category = "My functions")
    public static final class FunctionCall extends DocumentFlow {
        @NodeAttribute
        public String name;
        @OutputPort
        public Exec then;
        private FunctionDefinition called;

        @Override
        protected void ports(NodePorts ports) {
            NodeScope scope = scope();
            String wanted = scope.required("Name");
            called = scope.contract().function(wanted).orElseThrow(() -> scope.fail(node(scope) + " calls function '"
                    + wanted + "' which the widget does not declare. Declared: "
                    + scope.contract().functions().stream().map(FunctionDefinition::name).toList() + "."));
            if (called.pure()) ports.pure().remove("then");
            inputs(ports, called.inputs());
            if (!called.pure()) ports.toEnd("then");
            outputs(ports, called.outputs());
        }

        @Override
        protected void run() {
            runtime().callFunction(called, values(this, called.inputs())).forEach(this::output);
            if (!called.pure()) then.fire();
        }

        @Override
        protected void palette(NodePalette palette) {
            for (FunctionDefinition declared : palette.contract().functions()) {
                palette.add("Function.Call", declared.name(), "My functions", "Name", declared.name());
            }
        }
    }

    /**
     * Вызов функции мода. Если документ заменил её своей функцией с тем же именем, выполняется замена.
     */
    @GraphNode(id = "Native.Call", title = "Call", category = "Mod")
    public static final class NativeCall extends DocumentFlow {
        @NodeAttribute
        public String name;
        @OutputPort
        public Exec then;
        private Contract.Native called;

        @Override
        protected void ports(NodePorts ports) {
            called = nativeOf(scope());
            if (called.pure()) ports.pure().remove("then");
            inputs(ports, called.inputs());
            if (!called.pure()) ports.toEnd("then");
            outputs(ports, called.outputs());
        }

        @Override
        protected void run() {
            Map<String, Object> inputs = values(this, called.inputs());
            var replaced = runtime().instance().definition().contract().function(called.name());
            (replaced.isPresent() ? runtime().callFunction(replaced.get(), inputs)
                    : runtime().instance().callNative(called.name(), Args.of(inputs))).forEach(this::output);
            if (!called.pure()) then.fire();
        }

        @Override
        protected void palette(NodePalette palette) {
            for (Contract.Native declared : palette.contract().natives()) {
                palette.add("Native.Call", declared.name(), declared.provider(), "Name", declared.name());
            }
        }
    }

    /**
     * Реализация функции мода из Java, минуя замену в документе: так замена вызывает исходную функцию.
     */
    @GraphNode(id = "Native.Parent", title = "Parent", category = "Mod")
    public static final class NativeParent extends DocumentFlow {
        @NodeAttribute
        public String name;
        @OutputPort
        public Exec then;
        private Contract.Native called;

        @Override
        protected void ports(NodePorts ports) {
            called = nativeOf(scope());
            if (called.pure()) ports.pure().remove("then");
            inputs(ports, called.inputs());
            if (!called.pure()) ports.toEnd("then");
            outputs(ports, called.outputs());
        }

        @Override
        protected void run() {
            runtime().instance().callNative(called.name(), Args.of(values(this, called.inputs()))).forEach(this::output);
            if (!called.pure()) then.fire();
        }

        @Override
        protected void palette(NodePalette palette) {
            for (Contract.Native declared : palette.contract().natives()) {
                if (declared.overridable()) {
                    palette.add("Native.Parent", "Parent: " + declared.name(), declared.provider(), "Name", declared.name());
                }
            }
        }
    }

    @GraphNode(id = "Param.Get", title = "Get parameter", category = "Parameters")
    public static final class ParamGet extends PureNode {
        @NodeAttribute
        public String name;
        @OutputPort
        public Object value;

        @Override
        protected void ports(NodePorts ports) {
            ports.type("value", declaredParam(scope()).type().name());
        }

        @Override
        protected void compute() {
            value = runtime().instance().get(name);
        }

        @Override
        protected void palette(NodePalette palette) {
            for (Contract.Param param : palette.contract().params()) {
                palette.add("Param.Get", "Get " + param.name(), "Parameters", "Name", param.name());
                palette.add("Param.Set", "Set " + param.name(), "Parameters", "Name", param.name());
            }
        }
    }

    @GraphNode(id = "Param.Set", title = "Set parameter", category = "Parameters", palette = false)
    public static final class ParamSet extends DocumentFlow {
        @NodeAttribute
        public String name;
        @InputPort(required = true)
        public Object value;
        @OutputPort
        public Exec then;
        private ParamType type;

        @Override
        protected void ports(NodePorts ports) {
            type = declaredParam(scope()).type();
            ports.type("value", type.name());
        }

        @Override
        protected void run() {
            Object written = value;
            if (written instanceof String text && type.textual() && type != ParamType.STRING) {
                written = type.parse(text, LoadContext.DEFAULT);
            } else if (written != null && type == ParamType.STRING) {
                written = ParamType.text(written);
            }
            runtime().instance().set(name, written);
            then.fire();
        }
    }

    @GraphNode(id = "Var.Get", title = "Get variable", category = "Variables")
    public static final class VarGet extends PureNode {
        @NodeAttribute
        public String name;
        @OutputPort
        public Object value;
        private boolean local;

        @Override
        protected void ports(NodePorts ports) {
            Contract.Param variable = declaredVar(scope());
            local = local(scope(), variable);
            ports.type("value", variable.type().name());
        }

        @Override
        protected void compute() {
            value = local ? runtime().local(name) : runtime().variable(name);
        }

        @Override
        protected void palette(NodePalette palette) {
            List<Contract.Param> variables = new ArrayList<>(palette.function() == null ? List.of()
                    : palette.function().locals());
            variables.addAll(palette.contract().vars());
            for (Contract.Param variable : variables) NodeCatalog.variable(variable).forEach(palette::add);
        }
    }

    @GraphNode(id = "Var.Set", title = "Set variable", category = "Variables", palette = false)
    public static final class VarSet extends DocumentFlow {
        @NodeAttribute
        public String name;
        @InputPort(required = true)
        public Object value;
        @OutputPort
        public Exec then;
        private Contract.Param variable;
        private boolean local;

        @Override
        protected void ports(NodePorts ports) {
            variable = declaredVar(scope());
            local = local(scope(), variable);
            ports.type("value", variable.type().name());
        }

        @Override
        protected void run() {
            if (local) runtime().setLocal(variable, value);
            else runtime().setVariable(variable.name(), value);
            then.fire();
        }
    }

    /**
     * Правка коллекции в переменной: читает, меняет копию и записывает назад.
     */
    public abstract static class VarCollection extends DocumentFlow {
        @NodeAttribute
        public String name;
        @OutputPort
        public Exec then;
        private Contract.Param variable;
        private boolean local;
        private boolean map;

        @Override
        protected final void ports(NodePorts ports) {
            variable = declaredVar(scope());
            ParamType collection = variable.type();
            if (collection.element() == null) {
                throw new IllegalArgumentException("variable '" + variable.name() + "' is not a list, set or map.");
            }
            local = local(scope(), variable);
            map = collection.container() == ParamType.Container.MAP;
            pins(ports, collection, map);
            ports.toEnd("then");
        }

        protected abstract void pins(NodePorts ports, ParamType collection, boolean map);

        protected abstract void change(List<Object> items, Map<Object, Object> entries, ParamType collection);

        @Override
        protected final void run() {
            Object current = local ? runtime().local(variable.name()) : runtime().variable(variable.name());
            Object written;
            if (map) {
                Map<Object, Object> entries = new LinkedHashMap<>(CollectionValues.entries(current));
                change(null, entries, variable.type());
                written = entries;
            } else {
                // Множество само уберёт повтор, когда переменная приведёт значение к своему типу.
                List<Object> items = new ArrayList<>(CollectionValues.items(current));
                change(items, null, variable.type());
                written = items;
            }
            if (local) runtime().setLocal(variable, written);
            else runtime().setVariable(variable.name(), written);
            then.fire();
        }

        /**
         * Ключ с пина; пустой пин — это пустая строка, ноль или «ложь», а не отсутствие ключа.
         */
        protected final Object key(ParamType collection) {
            Object value = input("key");
            ParamType type = collection.key();
            return value == null ? type.defaultValue() : GraphRuntime.convert(type, value);
        }
    }

    @GraphNode(id = "Var.AddItem", title = "Add to variable", category = "Variables", palette = false)
    public static final class VarAddItem extends VarCollection {
        @Override
        protected void pins(NodePorts ports, ParamType collection, boolean map) {
            if (map) {
                ports.input("key", collection.key().name());
                ports.input("value", collection.element().name());
            } else {
                ports.input("item", collection.element().name());
            }
        }

        @Override
        protected void change(List<Object> items, Map<Object, Object> entries, ParamType collection) {
            if (entries == null) {
                items.add(input("item"));
                return;
            }
            Object value = input("value");
            ParamType element = collection.element();
            CollectionValues.put(entries, key(collection), value == null ? element.defaultValue()
                    : GraphRuntime.convert(element, value));
        }
    }

    @GraphNode(id = "Var.RemoveItem", title = "Remove from variable", category = "Variables", palette = false)
    public static final class VarRemoveItem extends VarCollection {
        @Override
        protected void pins(NodePorts ports, ParamType collection, boolean map) {
            if (map) ports.input("key", collection.key().name());
            else ports.input("item", collection.element().name());
        }

        @Override
        protected void change(List<Object> items, Map<Object, Object> entries, ParamType collection) {
            if (entries == null) CollectionValues.remove(items, input("item"));
            else entries.remove(key(collection));
        }
    }

    @GraphNode(id = "Var.Clear", title = "Clear variable", category = "Variables", palette = false)
    public static final class VarClear extends VarCollection {
        @Override
        protected void pins(NodePorts ports, ParamType collection, boolean map) {
        }

        @Override
        protected void change(List<Object> items, Map<Object, Object> entries, ParamType collection) {
            if (entries == null) items.clear();
            else entries.clear();
        }
    }

    /**
     * Нода анимации: имя проверяется по контракту.
     */
    public abstract static class AnimationFlow extends DocumentFlow {
        @NodeAttribute
        public String name;

        @Override
        protected void ports(NodePorts ports) {
            declaredAnimation(scope());
        }

        /**
         * Вход без значения и провода равен {@code otherwise}, а не нулю.
         */
        protected final double number(String pin, double otherwise) {
            return input(pin) == null ? otherwise : number(pin);
        }
    }

    @GraphNode(id = "Animation.Play", title = "Play animation", category = "Animations")
    public static final class AnimationPlay extends AnimationFlow {
        @InputPort(type = "float")
        public Object speed;
        @InputPort(type = "int")
        public Object loops;
        @OutputPort
        public Exec then;

        @Override
        protected void run() {
            runtime().instance().animations().play(name, (float) number("speed", 1.0), (int) number("loops", 1.0));
            then.fire();
        }

        @Override
        protected void palette(NodePalette palette) {
            for (var animation : palette.contract().animations()) {
                NodeCatalog.animation(animation.name(), palette.events()).forEach(palette::add);
            }
        }
    }

    @GraphNode(id = "Animation.Reverse", title = "Play animation backwards", category = "Animations", palette = false)
    public static final class AnimationReverse extends AnimationFlow {
        @InputPort(type = "float")
        public Object speed;
        @OutputPort
        public Exec then;

        @Override
        protected void run() {
            runtime().instance().animations().reverse(name, (float) number("speed", 1.0));
            then.fire();
        }
    }

    @GraphNode(id = "Animation.Stop", title = "Stop animation", category = "Animations", palette = false)
    public static final class AnimationStop extends AnimationFlow {
        @OutputPort
        public Exec then;

        @Override
        protected void run() {
            runtime().instance().animations().stop(name);
            then.fire();
        }
    }

    @GraphNode(id = "Animation.IsPlaying", title = "Is animation playing", category = "Animations", palette = false)
    public static final class AnimationIsPlaying extends PureNode {
        @NodeAttribute
        public String name;
        @OutputPort
        public boolean value;

        @Override
        protected void ports(NodePorts ports) {
            declaredAnimation(scope());
        }

        @Override
        protected void compute() {
            value = runtime().instance().animations().playing(name);
        }
    }

    @GraphNode(id = "Animation.Finished", title = "On animation finished", category = "Animations", palette = false,
            eventGraphOnly = true)
    public static final class AnimationFinished extends AnimationFlow {
        @OutputPort
        public Exec then;
        @OutputPort
        public boolean reversed;

        @Override
        protected void ports(NodePorts ports) {
            ports.remove(FlowNode.EXEC).entry(GraphProgram.FINISHED + declaredAnimation(scope()));
        }

        @Override
        protected void run() {
            then.fire();
        }
    }

    @GraphNode(id = "Flow.Delay", title = "Delay", category = "Flow", eventGraphOnly = true)
    public static final class Delay extends DocumentFlow {
        @InputPort
        public double seconds;
        @OutputPort
        public Exec then;

        @Override
        protected void run() {
            // Выход then сработает, когда пройдёт время: исполнитель продолжит цепочку сам.
            runtime().schedule(context().node().id(), seconds);
        }
    }

    @GraphNode(id = "Flow.CancelDelay", title = "Cancel delay", category = "Flow", palette = false, eventGraphOnly = true)
    public static final class CancelDelay extends DocumentFlow {
        @NodeAttribute
        public String target;
        @OutputPort
        public Exec then;

        @Override
        protected void ports(NodePorts ports) {
            boolean delay = target != null && scope().node(target).map(node -> node.type().equals("Flow.Delay")).orElse(false);
            if (!delay) throw new IllegalArgumentException("Target must be the id of a Flow.Delay node.");
        }

        @Override
        protected void run() {
            runtime().cancel(target);
            then.fire();
        }
    }

    /**
     * Точка изгиба провода потока.
     */
    @GraphNode(id = "Flow.Reroute", title = "Reroute", category = "Flow", palette = false)
    public static final class FlowReroute extends DocumentFlow {
        @Override
        protected void ports(NodePorts ports) {
            ports.remove(FlowNode.EXEC).input("in", EXEC).output("out", EXEC);
        }

        @Override
        protected void run() {
            fire("out");
        }
    }

    /**
     * Точка изгиба провода данных: тип — тип подключённого провода.
     */
    @GraphNode(id = "Value.Reroute", title = "Reroute", category = "Values", palette = false)
    public static final class ValueReroute extends PureNode {
        @InputPort(id = "in", type = "T")
        public Object in;
        @OutputPort(id = "out", type = "T")
        public Object out;

        @Override
        protected void compute() {
            out = in;
        }
    }

    /**
     * Постоянное значение выбранного типа.
     */
    @GraphNode(id = "Value.Literal", title = "Literal", category = "Values")
    public static final class Literal extends PureNode {
        @NodeAttribute(initial = "string")
        public ParamType valueType = ParamType.STRING;
        @NodeAttribute(id = "Value")
        public String text;
        @OutputPort
        public Object value;
        private Object parsed;

        @Override
        protected void ports(NodePorts ports) {
            if (!valueType.textual()) throw new IllegalArgumentException("a literal cannot be " + valueType + ".");
            try {
                // Литерал без значения равен значению типа по умолчанию: автор ещё не задал его или только что сменил тип.
                parsed = text == null ? valueType.defaultValue() : valueType.parse(text, LoadContext.DEFAULT);
            } catch (RuntimeException failure) {
                throw new IllegalArgumentException("'" + text + "' is not a valid " + valueType.name() + ": "
                        + failure.getMessage());
            }
            if (parsed == null) parsed = "";
            ports.type("value", valueType.name());
        }

        @Override
        protected void compute() {
            value = parsed;
        }
    }

    /**
     * Нода, которая берёт виджет по имени ({@code Target}) или ссылкой на входе {@code target}.
     */
    public abstract static class WidgetFlow extends DocumentFlow {
        @NodeAttribute
        public String target;
        @InputPort(id = "target", type = WIDGET, required = true)
        public Object reference;

        @Override
        protected void ports(NodePorts ports) {
            if (named() != null) ports.remove("target");
        }

        protected final String named() {
            return target == null || target.isEmpty() ? null : target;
        }

        protected final dev.sixik.unigui.api.widget.Widget widget(String what) {
            return runtime().target(named(), named() == null ? input("target") : null, what);
        }
    }

    @GraphNode(id = "Widget.Reference", title = "Get widget", category = "Widgets")
    public static final class WidgetReference extends PureNode {
        @NodeAttribute
        public String target;
        @NodeAttribute
        public String component;
        @OutputPort
        public Object value;

        @Override
        protected void ports(NodePorts ports) {
            String name = scope().required("Target");
            String made = component == null ? "" : component;
            // Вид виджета известен из дерева: если автор заменит надпись кнопкой, ссылка сама станет ссылкой на кнопку.
            ports.type("value", scope().contract().widget(name).map(WidgetMembers::referenceType)
                    .orElse(made.isEmpty() ? WIDGET : COMPONENT + ":" + made));
        }

        @Override
        protected void compute() {
            value = runtime().reference(target);
        }

        @Override
        protected void palette(NodePalette palette) {
            for (NodeCatalog.Target widget : palette.widgets()) NodeCatalog.entries(widget).forEach(palette::add);
        }
    }

    @GraphNode(id = "Widget.Create", title = "Create Widget", category = "Widgets")
    public static final class WidgetCreate extends DocumentFlow {
        @NodeAttribute
        public String widget;
        @OutputPort
        public Object value;
        @OutputPort
        public Exec then;

        @Override
        protected void ports(NodePorts ports) {
            widget = scope().chosen("Widget");
            if (widget.isEmpty()) {
                if (scope().complete()) throw scope().fail(node(scope) + " requires Widget.");
                ports.type("value", WIDGET);
            } else {
                if (!WidgetMembers.tags().contains(widget)) {
                    throw scope().fail(node(scope) + " refers to unknown widget type '" + widget + "'. Available: "
                            + WidgetMembers.tags() + ".");
                }
                ports.type("value", WIDGET + ":" + widget);
            }
            ports.toEnd("then");
        }

        @Override
        protected void run() {
            value = runtime().createWidget(widget);
            then.fire();
        }

        @Override
        protected void palette(NodePalette palette) {
            for (String type : WidgetMembers.tags()) {
                palette.add("Widget.Create", "Create " + type, "Widgets", "Widget", type);
            }
        }
    }

    @GraphNode(id = "Widget.Get", title = "Get property of a widget", category = "Widgets")
    public static final class WidgetGet extends PureNode {
        @NodeAttribute
        public String target;
        @NodeAttribute
        public String property;
        @InputPort(id = "target", type = WIDGET, required = true)
        public Object reference;
        @OutputPort
        public Object value;

        @Override
        protected void ports(NodePorts ports) {
            String named = target == null || target.isEmpty() ? null : target;
            if (named != null) ports.remove("target");
            property = scope().chosen("Property");
            ports.type("value", propertyType(scope(), named, property, true));
        }

        @Override
        protected void compute() {
            String named = target == null || target.isEmpty() ? null : target;
            value = runtime().widgetProperty(runtime().target(named, named == null ? reference : null, "Widget.Get"),
                    property);
        }
    }

    @GraphNode(id = "Widget.Set", title = "Set property of a widget", category = "Widgets")
    public static final class WidgetSet extends WidgetFlow {
        @NodeAttribute
        public String property;
        @InputPort(required = true)
        public Object value;
        @OutputPort
        public Exec then;

        @Override
        protected void ports(NodePorts ports) {
            super.ports(ports);
            property = scope().chosen("Property");
            ports.type("value", propertyType(scope(), named(), property, false));
        }

        @Override
        protected void run() {
            runtime().setWidgetProperty(widget("Widget.Set"), property, value);
            then.fire();
        }
    }

    /**
     * Ставит параметр шейдера фона виджета ({@code Shader.<Parameter>}). Ноду предлагает палитра провода от виджета
     * с графом шейдера: {@code ShaderType} — тип параметра в графе на момент создания, по нему выбран тип входа.
     */
    @GraphNode(id = "Widget.SetShaderParameter", title = "Set shader parameter", category = "Widgets", palette = false)
    public static final class WidgetSetShaderParameter extends WidgetFlow {
        @NodeAttribute
        public String parameter;
        @NodeAttribute
        public String shaderType;
        @InputPort(required = true)
        public Object value;
        @OutputPort
        public Exec then;

        @Override
        protected void ports(NodePorts ports) {
            super.ports(ports);
            parameter = scope().required("Parameter");
            String declared = scope().attributes().getOrDefault("ShaderType", "");
            ParamType pin = dev.sixik.unigui.xaml.schema.ShaderParameterProperties.contractType(declared);
            ports.type("value", pin == null ? ANY : pin.name());
        }

        @Override
        protected void run() {
            // Вектор приходит текстом («1, 0.5») и разбирается как атрибут Shader.*; число, цвет и текстура — как есть.
            runtime().setWidgetProperty(widget("Widget.SetShaderParameter"),
                    dev.sixik.unigui.xaml.schema.ShaderParameterProperties.PREFIX + parameter, value);
            then.fire();
        }
    }

    @GraphNode(id = "Widget.AddChild", title = "Add child", category = "Widgets")
    public static final class WidgetAddChild extends WidgetFlow {
        @InputPort(type = WIDGET, required = true)
        public Object child;
        @OutputPort
        public Exec then;

        @Override
        protected void run() {
            runtime().addChild(widget("Widget.AddChild"), child);
            then.fire();
        }
    }

    @GraphNode(id = "Widget.Clear", title = "Clear children", category = "Widgets")
    public static final class WidgetClear extends WidgetFlow {
        @OutputPort
        public Exec then;

        @Override
        protected void run() {
            runtime().clearChildren(widget("Widget.Clear"));
            then.fire();
        }
    }

    @GraphNode(id = "Struct.Make", title = "Make struct", category = "Structs")
    public static final class StructMake extends PureNode {
        @NodeAttribute
        public String struct;
        @OutputPort
        public Object value;
        private StructType type;

        @Override
        protected void ports(NodePorts ports) {
            type = declaredStruct(scope());
            ports.remove("value");
            for (StructType.Field field : type.fields()) ports.input(field.name(), field.type().name());
            ports.output("value", type.paramType().name());
        }

        @Override
        protected void compute() {
            Map<String, Object> values = new LinkedHashMap<>();
            for (StructType.Field field : type.fields()) {
                Object given = input(field.name());
                if (given != null) values.put(field.name(), given);
            }
            output("value", type.create(Args.of(values)));
        }

        @Override
        protected void palette(NodePalette palette) {
            for (String name : Structs.names()) {
                palette.add("Struct.Make", "Make " + name, "Structs", "Struct", name);
                palette.add("Struct.Break", "Break " + name, "Structs", "Struct", name);
                Structs.find(name).ifPresent(found -> {
                    for (StructType.Field field : found.fields()) {
                        palette.add("Struct.With", "With " + name + "." + field.name(), "Structs",
                                "Struct", name, "Field", field.name());
                    }
                });
            }
        }
    }

    @GraphNode(id = "Struct.Break", title = "Break struct", category = "Structs", palette = false)
    public static final class StructBreak extends PureNode {
        @NodeAttribute
        public String struct;
        @InputPort(required = true)
        public Object value;
        private StructType type;

        @Override
        protected void ports(NodePorts ports) {
            type = declaredStruct(scope());
            ports.type("value", type.paramType().name());
            for (StructType.Field field : type.fields()) ports.output(field.name(), field.type().name());
        }

        @Override
        protected void compute() {
            for (StructType.Field field : type.fields()) output(field.name(), type.read(value, field.name()));
        }
    }

    @GraphNode(id = "Struct.With", title = "With field", category = "Structs", palette = false)
    public static final class StructWith extends PureNode {
        @NodeAttribute
        public String struct;
        @NodeAttribute
        public String field;
        @InputPort(required = true)
        public Object value;
        @InputPort
        public Object newValue;
        @OutputPort
        public Object result;
        private StructType type;

        @Override
        protected void ports(NodePorts ports) {
            type = declaredStruct(scope());
            String name = scope().required("Field");
            StructType.Field found = type.field(name).orElseThrow(() -> new IllegalArgumentException("struct "
                    + type.name() + " has no field '" + name + "'. Fields: "
                    + type.fields().stream().map(StructType.Field::name).toList() + "."));
            ports.type("value", type.paramType().name());
            ports.type("newValue", found.type().name());
            ports.type("result", type.paramType().name());
        }

        @Override
        protected void compute() {
            result = type.with(value, field, newValue);
        }
    }

    @GraphNode(id = "Component.Create", title = "Create widget", category = "Components")
    public static final class ComponentCreate extends DocumentFlow {
        @NodeAttribute
        public String component;
        @OutputPort
        public Exec then;
        private Contract created;

        @Override
        protected void ports(NodePorts ports) {
            NodeScope scope = scope();
            if (component == null || component.isEmpty()) throw scope.fail(node(scope) + " requires Component.");
            created = Components.find(component).orElseThrow(() -> scope.fail(node(scope) + " creates component '"
                    + component + "' which is not registered."
                    + UiPacks.componentProblem(component).map(problem -> " UI pack: " + problem).orElse("")
                    + " Registered: " + Components.ids() + ".")).contract();
            for (Contract.Param param : created.params()) ports.input(param.name(), param.type().name());
            ports.output("instance", COMPONENT + ":" + component);
            ports.toEnd("then");
        }

        @Override
        protected void run() {
            Map<String, Object> values = new LinkedHashMap<>();
            for (Contract.Param param : created.params()) {
                Object given = input(param.name());
                if (given != null) values.put(param.name(), given);
            }
            output("instance", runtime().create(component, Args.of(values)));
            then.fire();
        }

        @Override
        protected void palette(NodePalette palette) {
            for (String id : Components.available()) {
                palette.add("Component.Create", "Create " + id, "Components", "Component", id);
            }
        }
    }

    @GraphNode(id = "Component.Get", title = "Get parameter of a widget", category = "Components")
    public static final class ComponentGet extends PureNode {
        @NodeAttribute
        public String name;
        @InputPort(type = COMPONENT, required = true)
        public Object target;
        @OutputPort
        public Object value;

        @Override
        protected void ports(NodePorts ports) {
            name = scope().chosen("Name");
            ports.type("value", parameterType(scope(), name));
        }

        @Override
        protected void compute() {
            value = GraphRuntime.asInstance(target, "Component.Get").get(name);
        }
    }

    @GraphNode(id = "Component.Set", title = "Set parameter of a widget", category = "Components")
    public static final class ComponentSet extends DocumentFlow {
        @NodeAttribute
        public String name;
        @InputPort(type = COMPONENT, required = true)
        public Object target;
        @InputPort
        public Object value;
        @OutputPort
        public Exec then;

        @Override
        protected void ports(NodePorts ports) {
            name = scope().chosen("Name");
            ports.type("value", parameterType(scope(), name));
        }

        @Override
        protected void run() {
            var instance = GraphRuntime.asInstance(target, "Component.Set");
            ParamType type = instance.definition().contract().param(name).map(Contract.Param::type).orElse(ParamType.OBJECT);
            instance.set(name, value == null ? null : GraphRuntime.convert(type, value));
            then.fire();
        }
    }

    @GraphNode(id = "Component.Send", title = "Send event to a widget", category = "Components")
    public static final class ComponentSend extends DocumentFlow {
        @NodeAttribute
        public String event;
        @InputPort(type = COMPONENT, required = true)
        public Object target;
        @OutputPort
        public Exec then;
        private List<Contract.Arg> eventArgs = List.of();

        @Override
        protected void ports(NodePorts ports) {
            event = scope().chosen("Event");
            eventArgs = referencedContract(scope().wired("target")).flatMap(found -> found.event(event))
                    .map(Contract.Event::args).orElse(List.of());
            inputs(ports, eventArgs);
            ports.toEnd("then");
        }

        @Override
        protected void run() {
            GraphRuntime.asInstance(target, "Component.Send").send(event, Args.of(values(this, eventArgs)));
            then.fire();
        }
    }

    /**
     * Подписывает пользовательское событие графа на событие созданного виджета.
     */
    @GraphNode(id = "Dispatcher.Bind", title = "Bind event of a widget", category = "Components", eventGraphOnly = true)
    public static final class DispatcherBind extends DocumentFlow {
        @NodeAttribute
        public String event;
        @NodeAttribute
        public String handler;
        @InputPort(type = COMPONENT, required = true)
        public Object target;
        @OutputPort
        public Exec then;
        private List<Contract.Arg> extra = List.of();

        @Override
        protected void ports(NodePorts ports) {
            NodeScope scope = scope();
            event = scope.chosen("Event");
            handler = scope.chosen("Handler");
            GraphProgram.CustomEvent custom = scope.customEvents().get(handler);
            if (custom == null && !handler.isEmpty()) {
                throw new IllegalArgumentException("Handler '" + handler + "' is not a custom event of this graph. Declared: "
                        + scope.customEvents().keySet() + ".");
            }
            // Аргументы обработчика, которых в событии нет, задаются при подписке: так карточка из цикла помнит свой товар.
            Contract.Event source = referencedContract(scope.wired("target")).flatMap(found -> found.event(event)).orElse(null);
            extra = custom == null ? List.of() : custom.args().stream()
                    .filter(arg -> source == null || source.arg(arg.name()).isEmpty()).toList();
            inputs(ports, extra);
            ports.toEnd("then");
        }

        @Override
        protected void run() {
            Map<String, Object> captured = new LinkedHashMap<>();
            for (Contract.Arg arg : extra) {
                Object given = input(arg.name());
                if (given != null) captured.put(arg.name(), given);
            }
            runtime().bind(target, event, handler, captured);
            then.fire();
        }
    }

    @GraphNode(id = "Dispatcher.Unbind", title = "Unbind event of a widget", category = "Components", palette = false)
    public static final class DispatcherUnbind extends DocumentFlow {
        @NodeAttribute
        public String event;
        @InputPort(type = COMPONENT, required = true)
        public Object target;
        @OutputPort
        public Exec then;

        @Override
        protected void ports(NodePorts ports) {
            scope().required("Event");
        }

        @Override
        protected void run() {
            runtime().unbind(target, event);
            then.fire();
        }
    }
}
