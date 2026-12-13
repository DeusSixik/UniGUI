package dev.sixik.unigui.xaml.logic.node;

import dev.sixik.unigui.widgets.graph.runtime.NodeBehavior;
import dev.sixik.unigui.widgets.graph.runtime.NodeContext;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.logic.GraphRuntime;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.function.Function;

/**
 * Тип ноды, прочитанный из класса с {@link GraphNode}: пины полей, настройки и как её запускать.
 */
public final class NodeType {
    private final Class<? extends BaseNode> type;
    private final GraphNode info;
    private final Constructor<? extends BaseNode> constructor;
    private final List<PinSpec> pins;
    private final List<AttributeSpec> attributes;

    private NodeType(Class<? extends BaseNode> type) {
        this.type = type;
        this.info = type.getAnnotation(GraphNode.class);
        if (info == null) throw new IllegalArgumentException(type.getName() + " has no @GraphNode");
        if (Modifier.isAbstract(type.getModifiers()))
            throw new IllegalArgumentException(type.getName() + " is abstract");
        try {
            constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
        } catch (NoSuchMethodException | RuntimeException failure) {
            throw new IllegalArgumentException(type.getName() + " needs a constructor without arguments", failure);
        }
        List<PinSpec> pins = new ArrayList<>();
        List<AttributeSpec> attributes = new ArrayList<>();
        if (FlowNode.class.isAssignableFrom(type))
            pins.add(new PinSpec(FlowNode.EXEC, true, PinTypes.EXEC, false, null, ""));
        for (Field field : fields(type)) {
            InputPort input = field.getAnnotation(InputPort.class);
            OutputPort output = field.getAnnotation(OutputPort.class);
            NodeAttribute attribute = field.getAnnotation(NodeAttribute.class);
            int marks = (input == null ? 0 : 1) + (output == null ? 0 : 1) + (attribute == null ? 0 : 1);
            if (marks == 0) continue;
            if (marks > 1)
                throw new IllegalArgumentException(where(field) + " has more than one of @InputPort, @OutputPort, @NodeAttribute");
            if (Modifier.isStatic(field.getModifiers()) || Modifier.isFinal(field.getModifiers())) {
                throw new IllegalArgumentException(where(field) + " must not be static or final");
            }
            field.setAccessible(true);
            if (attribute != null) {
                attributes.add(new AttributeSpec(attribute.id().isEmpty() ? capitalized(field.getName()) : attribute.id(),
                        field, List.of(attribute.options()), attribute.min(), attribute.max(), attribute.initial()));
                continue;
            }
            boolean in = input != null;
            String id = in ? input.id() : output.id();
            String declared = in ? input.type() : output.type();
            String pinType = declared.isEmpty() ? defaultType(field.getType()) : declared;
            if (field.getType() == Exec.class && in) {
                throw new IllegalArgumentException(where(field) + ": the execution input 'exec' is added by FlowNode");
            }
            if (field.getType() == Exec.class && !FlowNode.class.isAssignableFrom(type)) {
                throw new IllegalArgumentException(where(field) + ": only a FlowNode has execution outputs");
            }
            if ((field.getType() == Exec.class) != pinType.equals(PinTypes.EXEC)) {
                throw new IllegalArgumentException(where(field) + ": execution pins are Exec fields");
            }
            pins.add(new PinSpec(id.isEmpty() ? field.getName() : id, in, pinType, in && input.required(), field,
                    in ? input.initial() : ""));
        }
        Set<String> seen = new LinkedHashSet<>();
        for (PinSpec pin : pins) {
            if (!seen.add((pin.input() ? "in:" : "out:") + pin.id())) {
                throw new IllegalArgumentException(type.getName() + " declares pin '" + pin.id() + "' twice");
            }
        }
        this.pins = List.copyOf(pins);
        this.attributes = List.copyOf(attributes);
    }

    static NodeType of(Class<? extends BaseNode> type) {
        return new NodeType(type);
    }

    private static List<Field> fields(Class<?> type) {
        List<Class<?>> chain = new ArrayList<>();
        for (Class<?> at = type; at != null && at != BaseNode.class; at = at.getSuperclass()) chain.add(0, at);
        List<Field> fields = new ArrayList<>();
        for (Class<?> at : chain) fields.addAll(Arrays.asList(at.getDeclaredFields()));
        return fields;
    }

    private static String where(Field field) {
        return field.getDeclaringClass().getName() + "." + field.getName();
    }

    private static String capitalized(String name) {
        return name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private static String defaultType(Class<?> type) {
        if (type == Exec.class) return PinTypes.EXEC;
        if (type == double.class || type == Double.class || type == float.class || type == Float.class) return "float";
        if (type == int.class || type == Integer.class || type == short.class || type == Short.class) return "int";
        if (type == long.class || type == Long.class) return "long";
        if (type == boolean.class || type == Boolean.class) return "bool";
        if (type == String.class) return "string";
        if (Map.class.isAssignableFrom(type)) return PinTypes.MAP;
        if (Set.class.isAssignableFrom(type)) return PinTypes.SET;
        if (Collection.class.isAssignableFrom(type)) return PinTypes.LIST;
        return PinTypes.ANY;
    }

    /**
     * @return тип ноды в документе ({@code Math.Add})
     */
    public String id() {
        return info.id();
    }

    /**
     * @return подпись
     */
    public String title() {
        return info.title();
    }

    /**
     * @return группа палитры
     */
    public String category() {
        return info.category();
    }

    /**
     * @return знак вместо заголовка или пустая строка
     */
    public String sign() {
        return info.sign();
    }

    /**
     * @return подсказка
     */
    public String description() {
        return info.description();
    }

    /**
     * @return цвет заголовка или {@code 0}
     */
    public int color() {
        return info.color();
    }

    /**
     * @return класс ноды
     */
    public Class<? extends BaseNode> nodeClass() {
        return type;
    }

    /**
     * @return {@code true}, если нода не может стоять в функции
     */
    public boolean eventGraphOnly() {
        return info.eventGraphOnly();
    }

    /**
     * @return {@code true}, если тип описывает семейство ({@code Raise.*})
     */
    public boolean family() {
        return id().endsWith(".*");
    }

    /**
     * Пины в том виде, как они объявлены в классе: обобщённый тип ({@code T}) ещё не выведен, а пины, которые нода
     * добавляет или убирает по настройкам, сюда не входят.
     *
     * @return объявленные пины
     */
    public List<Pin> declaredPins() {
        List<Pin> declared = new ArrayList<>(pins.size());
        for (PinSpec pin : pins) declared.add(new Pin(pin.id(), pin.input(), pin.type(), pin.required()));
        return declared;
    }

    /**
     * @return {@code true}, если нода предлагается в палитре ({@link GraphNode#palette()})
     */
    public boolean listed() {
        return info.palette();
    }

    /**
     * Добавляет записи ноды в палитру.
     *
     * @param palette палитра
     */
    public void palette(NodePalette palette) {
        if (!info.palette() || eventGraphOnly() && !palette.events()) return;
        palette.current = this;
        create().palette(palette);
    }

    /**
     * @return провайдеры (редакторы), в которых нода доступна
     */
    public List<Class<? extends NodeProvider>> providers() {
        return List.of(info.providers());
    }

    /**
     * @return начальные значения входов из {@link InputPort#initial()} по именам
     */
    public Map<String, String> initialInputs() {
        Map<String, String> values = new LinkedHashMap<>();
        for (PinSpec pin : pins) if (pin.input() && !pin.initial().isEmpty()) values.put(pin.id(), pin.initial());
        return values;
    }

    /**
     * @return {@code true}, если ноду умеет запускать {@link GraphRuntime}: она {@link PureNode} или {@link FlowNode}
     */
    public boolean runnable() {
        return PureNode.class.isAssignableFrom(type) || FlowNode.class.isAssignableFrom(type);
    }

    /**
     * @return {@code true} у ноды с потоком выполнения
     */
    public boolean flow() {
        return FlowNode.class.isAssignableFrom(type);
    }

    /**
     * @return имена настроек в порядке объявления
     */
    public List<String> attributeNames() {
        return attributes.stream().map(AttributeSpec::id).toList();
    }

    /**
     * @param attribute имя настройки
     * @return допустимые значения; пусто — свободный ввод или выбор по типу настройки
     */
    public List<String> attributeOptions(String attribute) {
        for (AttributeSpec spec : attributes) if (spec.id().equals(attribute)) return spec.options();
        return List.of();
    }

    /**
     * @return атрибуты, с которыми нода добавляется из палитры: начальные значения настроек и входов
     */
    public Map<String, String> initialAttributes() {
        Map<String, String> values = new LinkedHashMap<>();
        for (PinSpec pin : pins) if (pin.input() && !pin.initial().isEmpty()) values.put(pin.id(), pin.initial());
        for (AttributeSpec spec : attributes) if (!spec.initial().isEmpty()) values.put(spec.id(), spec.initial());
        return values;
    }

    /**
     * Описывает ноду в графе: читает настройки, добавляет пины, которые от них зависят, и выводит переменные типа по
     * проводам.
     *
     * @param scope документ и нода в нём
     * @return описание
     * @throws IllegalArgumentException если настройка задана неверно; сообщение готово для автора графа
     */
    public Resolved resolve(NodeScope scope) {
        Map<String, String> attributes = scope.attributes();
        Function<String, String> wired = scope::wired;
        BaseNode prototype = create();
        prototype.scope(scope);
        Map<String, Object> values = new LinkedHashMap<>();
        for (AttributeSpec spec : this.attributes) {
            String text = attributes.get(spec.id());
            if (text != null) spec.apply(prototype, text);
            values.put(spec.id(), spec.read(prototype));
        }
        NodePorts ports = new NodePorts(pins);
        try {
            prototype.ports(ports);
        } finally {
            prototype.scope(null);
        }
        // То, что нода нашла в документе, переходит в каждый запуск.
        Map<Field, Object> state = new LinkedHashMap<>();
        for (Field field : fields(type)) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            try {
                field.setAccessible(true);
                state.put(field, field.get(prototype));
            } catch (IllegalAccessException | RuntimeException failure) {
                throw new IllegalStateException("Cannot read " + where(field), failure);
            }
        }
        Map<String, String> vars = new HashMap<>();
        for (PinSpec pin : ports.pins()) {
            if (pin.input() && PinTypes.generic(pin.type())) PinTypes.bind(pin.type(), wired.apply(pin.id()), vars);
        }
        List<Pin> resolved = new ArrayList<>();
        List<PinSpec> specs = new ArrayList<>();
        for (PinSpec pin : ports.pins()) {
            resolved.add(new Pin(pin.id(), pin.input(), PinTypes.substitute(pin.type(), vars), pin.required()));
            specs.add(pin);
        }
        return new Resolved(resolved, specs, values, state, ports.entryEvent(), !flow() || ports.isPure());
    }

    private BaseNode create() {
        try {
            return constructor.newInstance();
        } catch (ReflectiveOperationException failure) {
            Throwable cause = failure.getCause() == null ? failure : failure.getCause();
            throw new IllegalStateException("Cannot create node " + id() + ": " + cause, cause);
        }
    }

    @Override
    public String toString() {
        return id() + " (" + type.getName() + ")";
    }

    /**
     * Пин в описании ноды.
     *
     * @param id       имя
     * @param input    {@code true} у входа
     * @param type     тип; может содержать переменные
     * @param required вход без провода не запустит ноду
     * @param field    поле или {@code null} у пина из {@link BaseNode#ports(NodePorts)}
     * @param initial  значение при добавлении из палитры
     */
    record PinSpec(String id, boolean input, String type, boolean required, Field field, String initial) {
    }

    private record AttributeSpec(String id, Field field, List<String> options, int min, int max, String initial) {
        private static String bound(int value) {
            return value == Integer.MIN_VALUE ? "any" : value == Integer.MAX_VALUE ? "any" : String.valueOf(value);
        }

        void apply(BaseNode node, String text) {
            Class<?> type = field.getType();
            Object value;
            if (type == int.class || type == Integer.class) {
                int number;
                try {
                    number = Integer.parseInt(text.trim());
                } catch (NumberFormatException failure) {
                    throw new IllegalArgumentException(id + " must be a whole number.");
                }
                if (number < min || number > max) {
                    throw new IllegalArgumentException(id + " must be " + bound(min) + " to " + bound(max) + ".");
                }
                value = number;
            } else if (type == boolean.class || type == Boolean.class) {
                if (!text.trim().equals("true") && !text.trim().equals("false")) {
                    throw new IllegalArgumentException(id + " must be true or false.");
                }
                value = Boolean.parseBoolean(text.trim());
            } else if (type == ParamType.class) {
                value = ParamType.parse(text.trim()); // сообщение об ошибке уже понятное
            } else {
                value = text;
            }
            if (!options.isEmpty() && !options.contains(String.valueOf(value))) {
                throw new IllegalArgumentException(id + " must be one of " + options + ".");
            }
            try {
                field.set(node, value);
            } catch (IllegalAccessException failure) {
                throw new IllegalStateException(failure);
            }
        }

        Object read(BaseNode node) {
            try {
                return field.get(node);
            } catch (IllegalAccessException failure) {
                throw new IllegalStateException(failure);
            }
        }
    }

    /**
     * Пин ноды в графе.
     *
     * @param id       имя
     * @param input    {@code true} у входа
     * @param type     тип данных или {@code exec}
     * @param required без провода нода не запустится
     */
    public record Pin(String id, boolean input, String type, boolean required) {
    }

    /**
     * Нода, описанная для одного графа: её пины с выведенными типами и прочитанные настройки.
     */
    public final class Resolved {
        private final List<Pin> pins;
        private final List<PinSpec> specs;
        private final Map<String, Object> attributeValues;
        private final Map<String, String> types = new HashMap<>();
        private final Map<Field, Object> state;
        private final String entryEvent;
        private final boolean pure;

        private Resolved(List<Pin> pins, List<PinSpec> specs, Map<String, Object> attributeValues,
                         Map<Field, Object> state, String entryEvent, boolean pure) {
            this.state = state;
            this.entryEvent = entryEvent;
            this.pure = pure;
            this.pins = List.copyOf(pins);
            this.specs = List.copyOf(specs);
            this.attributeValues = Collections.unmodifiableMap(attributeValues);
            for (Pin pin : pins) types.putIfAbsent(pin.id(), pin.type());
        }

        /**
         * @return тип ноды
         */
        public NodeType type() {
            return NodeType.this;
        }

        /**
         * @return пины в порядке показа
         */
        public List<Pin> pins() {
            return pins;
        }

        /**
         * @return имена настроек
         */
        public List<String> attributes() {
            return attributeNames();
        }

        /**
         * @return событие, на которое нода срабатывает как точка входа; {@code null} у обычной ноды
         */
        public String entryEvent() {
            return entryEvent;
        }

        /**
         * Создаёт экземпляр ноды с тем, что она нашла в документе, и настройками: так ноду использует не исполнитель
         * графа, а другой редактор (генератор шейдера).
         *
         * @return новый экземпляр
         */
        public BaseNode instance() {
            BaseNode node = create();
            restore(node);
            return node;
        }

        /**
         * Записывает значения в поля входов.
         *
         * @param node   экземпляр из {@link #instance()}
         * @param values значение по имени входа; входы без значения не трогаются
         */
        public void inject(BaseNode node, Map<String, ?> values) {
            for (PinSpec spec : specs) {
                if (!spec.input() || spec.field() == null || !values.containsKey(spec.id())) continue;
                try {
                    spec.field().set(node, values.get(spec.id()));
                } catch (IllegalAccessException | IllegalArgumentException failure) {
                    throw new IllegalStateException("Cannot set input '" + spec.id() + "' of " + id(), failure);
                }
            }
        }

        /**
         * @param node экземпляр из {@link #instance()}
         * @return значения полей выходов по именам; выходы без поля не входят
         */
        public Map<String, Object> outputs(BaseNode node) {
            Map<String, Object> values = new LinkedHashMap<>();
            for (PinSpec spec : specs) {
                if (spec.input() || spec.field() == null) continue;
                try {
                    values.put(spec.id(), spec.field().get(node));
                } catch (IllegalAccessException failure) {
                    throw new IllegalStateException(failure);
                }
            }
            return values;
        }

        private void restore(BaseNode node) {
            for (Map.Entry<Field, Object> saved : state.entrySet()) {
                try {
                    saved.getKey().set(node, saved.getValue());
                } catch (IllegalAccessException failure) {
                    throw new IllegalStateException(failure);
                }
            }
        }

        Map<String, Object> attributeValues() {
            return attributeValues;
        }

        String type(String pin) {
            return types.getOrDefault(pin, PinTypes.ANY);
        }

        /**
         * @param runtime исполнитель графа; {@code null}, когда граф только проверяют
         * @return поведение ноды для исполнителя
         */
        public NodeBehavior behavior(GraphRuntime runtime) {
            NodeBehavior body = context -> {
                BaseNode node = prepare(context, runtime);
                if (node instanceof FlowNode flow) flow.run();
                else ((PureNode) node).compute();
                node.flush();
            };
            return pure ? NodeBehavior.pure(body) : NodeBehavior.exec(body);
        }

        private BaseNode prepare(NodeContext context, GraphRuntime runtime) {
            BaseNode node = create();
            restore(node);
            node.bind(context, runtime, this);
            for (int i = 0; i < specs.size(); i++) {
                PinSpec spec = specs.get(i);
                if (spec.field() == null) continue;
                try {
                    if (spec.field().getType() == Exec.class) spec.field().set(node, new Exec(spec.id(), node));
                    else if (spec.input()) spec.field().set(node, inject(spec, pins.get(i).type(), context));
                } catch (IllegalAccessException failure) {
                    throw new IllegalStateException(failure);
                }
            }
            return node;
        }

        private Object inject(PinSpec spec, String pinType, NodeContext context) {
            Class<?> type = spec.field().getType();
            String id = spec.id();
            if (type == double.class || type == Double.class) return context.number(id);
            if (type == float.class || type == Float.class) return (float) context.number(id);
            if (type == int.class || type == Integer.class) return (int) context.number(id);
            if (type == long.class || type == Long.class) return (long) context.number(id);
            if (type == short.class || type == Short.class) return (short) context.number(id);
            if (type == boolean.class || type == Boolean.class) return context.bool(id);
            Object raw = context.input(id);
            if (type == String.class) return raw == null ? "" : ParamType.text(raw);
            String kind = PinTypes.kindOf(pinType);
            if (Map.class.isAssignableFrom(type) || kind.equals(PinTypes.MAP)) return CollectionValues.entries(raw);
            if (kind.equals(PinTypes.SET)) return CollectionValues.unique(raw);
            if (Collection.class.isAssignableFrom(type) || kind.equals(PinTypes.LIST))
                return CollectionValues.items(raw);
            return raw;
        }

        void flush(BaseNode node, NodeContext context) {
            for (PinSpec spec : specs) {
                if (spec.input() || spec.field() == null || spec.field().getType() == Exec.class) continue;
                try {
                    context.output(spec.id(), spec.field().get(node));
                } catch (IllegalAccessException failure) {
                    throw new IllegalStateException(failure);
                }
            }
        }
    }
}
