package dev.sixik.unigui.xaml.component;

import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Контракт экрана, который объявляет мод: что экран получает из Java и что Java ждёт от экрана.
 *
 * <pre>{@code
 * UiContract shop = UiContract.screen("sdm_shop:shop")
 *         .struct("Product", s -> s.field("id", "string").field("title", "string").field("price", "int"))
 *         .param("Products", "list:struct:Product", "Goods for sale")
 *         .param("Balance", "int", "Coins of the player")
 *         .event("BalanceChanged", Contract.Direction.IN)
 *         .function("Buy", f -> f.input("product", "struct:Product"))
 *         .function("PriceText", f -> f.input("price", "int").output("text", "string").pure().overridable()
 *                 .body((instance, args) -> args.get("price") + " coins"))
 *         .build();
 * }</pre>
 *
 * <p>Разметку экрана мод кладёт паком, а игрок может её заменить своим паком. Члены контракта при загрузке
 * подмешиваются в контракт документа: в документе их можно не объявлять, удалить или сменить им тип нельзя, а значение
 * по умолчанию и описание документ может задать свои.</p>
 *
 * <p>Функции бывают двух видов. Обычную граф только вызывает (нода {@code Native.Call}), реализацию даёт Java:
 * {@link FunctionBuilder#body} для всех экранов или {@link ComponentInstance#implement} для одного. Функцию с
 * {@link FunctionBuilder#overridable()} документ может заменить своей функцией с тем же именем и входами-выходами;
 * исходную реализацию из неё вызывает нода {@code Native.Parent}.</p>
 *
 * <p>Объект неизменяем: строится {@link Builder} и регистрируется в {@code UiMods}.</p>
 */
public final class UiContract {
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private final String id;
    private final String group;
    private final String description;
    private final boolean protectedFromDeletion;
    private final List<StructSpec> structs;
    private final List<Member> params;
    private final List<Member> vars;
    private final List<EventSpec> events;
    private final List<Function> functions;
    private final java.util.Map<String, Object> samples;

    private UiContract(Builder builder) {
        this.samples = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(builder.samples));
        this.id = builder.id;
        this.group = builder.group;
        this.description = builder.description;
        this.protectedFromDeletion = builder.protectedFromDeletion;
        this.structs = List.copyOf(builder.structs);
        this.params = List.copyOf(builder.params);
        this.vars = List.copyOf(builder.vars);
        this.events = List.copyOf(builder.events);
        this.functions = List.copyOf(builder.functions);
    }

    /**
     * Начинает контракт экрана.
     *
     * @param id идентификатор экрана {@code пространство:имя}, тот же, что у {@code UiPacks.open}
     * @return билдер
     */
    public static Builder screen(String id) {
        return new Builder(id);
    }

    private static void checkIdentifier(String what, String name) {
        if (name == null || !IDENTIFIER.matcher(name).matches()) {
            throw new IllegalArgumentException(what + " name '" + name + "' must be a letter or _ followed by letters, "
                    + "digits or _.");
        }
    }

    private static Pin pin(String text) {
        int colon = text == null ? -1 : text.indexOf(':');
        if (colon <= 0 || colon == text.length() - 1) {
            throw new IllegalArgumentException("Argument '" + text + "' must be name:type, for example product:struct:Product.");
        }
        return new Pin(text.substring(0, colon).trim(), text.substring(colon + 1).trim());
    }

    /**
     * @return идентификатор экрана {@code пространство:имя}
     */
    public String id() {
        return id;
    }

    /**
     * @return пространство имён мода: часть идентификатора до двоеточия
     */
    public String namespace() {
        return id.substring(0, id.indexOf(':'));
    }

    /**
     * @return группа экрана в каталоге UI мода
     */
    public String group() {
        return group;
    }

    /**
     * @return короткое описание экрана для каталога UI мода
     */
    public String description() {
        return description;
    }

    /**
     * @return {@code true}, если экран нельзя удалить в UI Editor
     */
    public boolean protectedFromDeletion() {
        return protectedFromDeletion;
    }

    /**
     * @return структуры по порядку объявления
     */
    public List<StructSpec> structs() {
        return structs;
    }

    /**
     * @return параметры: значения, которые Java задаёт экрану
     */
    public List<Member> params() {
        return params;
    }

    /**
     * @return переменные графа, которые Java может читать и задавать
     */
    public List<Member> vars() {
        return vars;
    }

    /**
     * @return события по порядку объявления
     */
    public List<EventSpec> events() {
        return events;
    }

    /**
     * @return функции, реализованные в Java
     */
    public List<Function> functions() {
        return functions;
    }

    /**
     * Образцы данных для предпросмотра в редакторе: в редакторе нет мода, который задал бы настоящие значения.
     *
     * @return значения параметров и переменных по именам
     */
    public java.util.Map<String, Object> samples() {
        return samples;
    }

    /**
     * @param name имя функции
     * @return функция или пусто
     */
    public Optional<Function> function(String name) {
        for (Function function : functions) if (function.name().equals(name)) return Optional.of(function);
        return Optional.empty();
    }

    /**
     * @param name имя параметра, переменной, события или функции
     * @return {@code true}, если член объявлен этим контрактом
     */
    public boolean declares(String name) {
        for (Member member : params) if (member.name().equals(name)) return true;
        for (Member member : vars) if (member.name().equals(name)) return true;
        for (EventSpec event : events) if (event.name().equals(name)) return true;
        return function(name).isPresent();
    }

    @Override
    public String toString() {
        return "UiContract[" + id + "]";
    }

    /**
     * Реализация функции в Java.
     */
    @FunctionalInterface
    public interface Body {
        /**
         * @param instance экран, из графа которого вызвана функция
         * @param args     значения входов по именам
         * @return {@code null}; значение единственного выхода; {@link Args} или {@link java.util.Map} — значения
         * выходов по именам
         */
        Object call(ComponentInstance instance, Args args);
    }

    /**
     * Поле структуры или вход-выход функции: имя и тип текстом ({@code int}, {@code list:struct:Product}).
     *
     * @param name имя
     * @param type тип
     */
    public record Pin(String name, String type) {
    }

    /**
     * Структура, которую объявляет мод.
     *
     * @param name   имя: тип {@code struct:Имя}
     * @param fields поля по порядку
     */
    public record StructSpec(String name, List<Pin> fields) {
        public StructSpec {
            fields = List.copyOf(fields);
        }
    }

    /**
     * Параметр или переменная.
     *
     * @param name         имя
     * @param type         тип
     * @param defaultValue значение по умолчанию текстом; {@code null} — значение типа по умолчанию
     * @param description  подсказка для редактора
     */
    public record Member(String name, String type, String defaultValue, String description) {
    }

    /**
     * Событие.
     *
     * @param name      имя
     * @param direction {@link Contract.Direction#IN} — Java сообщает экрану, {@link Contract.Direction#OUT} — экран
     *                  сообщает Java
     * @param args      аргументы
     */
    public record EventSpec(String name, Contract.Direction direction, List<Pin> args) {
        public EventSpec {
            args = List.copyOf(args);
        }
    }

    /**
     * Функция, реализованная в Java.
     *
     * @param name        имя
     * @param inputs      входы
     * @param outputs     выходы
     * @param pure        чистая: вычисляется по требованию, без потока выполнения
     * @param overridable документ может заменить её своей функцией
     * @param description подсказка для редактора
     * @param body        реализация для всех экранов; {@code null} — её задаёт {@link ComponentInstance#implement}
     */
    public record Function(String name, List<Pin> inputs, List<Pin> outputs, boolean pure, boolean overridable,
                           String description, Body body) {
        public Function {
            inputs = List.copyOf(inputs);
            outputs = List.copyOf(outputs);
        }
    }

    /**
     * Билдер {@link UiContract}.
     */
    public static final class Builder {
        private final String id;
        private String group = "Screens";
        private String description = "";
        private boolean protectedFromDeletion;
        private final List<StructSpec> structs = new ArrayList<>();
        private final List<Member> params = new ArrayList<>();
        private final List<Member> vars = new ArrayList<>();
        private final List<EventSpec> events = new ArrayList<>();
        private final List<Function> functions = new ArrayList<>();
        private final Set<String> names = new HashSet<>();
        private final java.util.Map<String, Object> samples = new java.util.LinkedHashMap<>();

        private Builder(String id) {
            int colon = id == null ? -1 : id.indexOf(':');
            if (colon <= 0 || colon == id.length() - 1) {
                throw new IllegalArgumentException("Screen id '" + id + "' must be namespace:name, for example sdm_shop:shop.");
            }
            this.id = id.trim();
        }

        private static String text(String value) {
            return value == null ? "" : value;
        }

        private void claim(String what, String name) {
            checkIdentifier(what, name);
            if (!names.add(name)) throw new IllegalArgumentException("Duplicate name '" + name + "' in " + id + ".");
        }

        /**
         * Задаёт подгруппу экрана в UI мода. Экраны с одинаковой группой отображаются вместе.
         *
         * @param group название группы; пустое значение означает {@code Screens}
         * @return этот билдер
         */
        public Builder group(String group) {
            String normalized = text(group).trim();
            this.group = normalized.isEmpty() ? "Screens" : normalized;
            return this;
        }

        /**
         * Задаёт короткое описание экрана в UI мода.
         *
         * @param description описание
         * @return этот билдер
         */
        public Builder description(String description) {
            this.description = text(description).trim();
            return this;
        }

        /**
         * Запрещает удалять экран из проекта UI Editor. Используйте для экранов, на которые мод ссылается по ID.
         *
         * @return этот билдер
         */
        public Builder protectFromDeletion() {
            this.protectedFromDeletion = true;
            return this;
        }

        /**
         * Объявляет структуру: тип {@code struct:Имя}.
         *
         * @param name   имя
         * @param fields поля
         * @return этот билдер
         */
        public Builder struct(String name, Consumer<StructBuilder> fields) {
            checkIdentifier("Struct", name);
            for (StructSpec existing : structs) {
                if (existing.name().equals(name))
                    throw new IllegalArgumentException("Duplicate struct '" + name + "'.");
            }
            StructBuilder builder = new StructBuilder(name);
            fields.accept(builder);
            if (builder.fields.isEmpty()) throw new IllegalArgumentException("Struct '" + name + "' has no fields.");
            structs.add(new StructSpec(name, builder.fields));
            return this;
        }

        /**
         * @param name        имя
         * @param type        тип
         * @param description подсказка
         * @return этот билдер
         */
        public Builder param(String name, String type, String description) {
            return param(name, type, null, description);
        }

        /**
         * @param name         имя
         * @param type         тип
         * @param defaultValue значение по умолчанию текстом или {@code null}
         * @param description  подсказка
         * @return этот билдер
         */
        public Builder param(String name, String type, String defaultValue, String description) {
            claim("Param", name);
            params.add(new Member(name, Objects.requireNonNull(type, "type"), defaultValue, text(description)));
            return this;
        }

        /**
         * Переменная графа: внутреннее состояние экрана, которое Java может читать и задавать.
         *
         * @param name         имя
         * @param type         тип
         * @param defaultValue значение по умолчанию текстом или {@code null}
         * @param description  подсказка
         * @return этот билдер
         */
        public Builder var(String name, String type, String defaultValue, String description) {
            claim("Var", name);
            vars.add(new Member(name, Objects.requireNonNull(type, "type"), defaultValue, text(description)));
            return this;
        }

        /**
         * @param name      имя
         * @param direction направление
         * @param args      аргументы {@code имя:тип}
         * @return этот билдер
         */
        public Builder event(String name, Contract.Direction direction, String... args) {
            claim("Event", name);
            List<Pin> pins = new ArrayList<>();
            for (String arg : args) pins.add(pin(arg));
            events.add(new EventSpec(name, Objects.requireNonNull(direction, "direction"), pins));
            return this;
        }

        /**
         * Функция, реализованная в Java.
         *
         * @param name  имя
         * @param shape входы, выходы и реализация
         * @return этот билдер
         */
        public Builder function(String name, Consumer<FunctionBuilder> shape) {
            claim("Function", name);
            FunctionBuilder builder = new FunctionBuilder(name);
            shape.accept(builder);
            if (builder.pure && builder.outputs.isEmpty()) {
                throw new IllegalArgumentException("A pure function must have an output: " + name);
            }
            functions.add(new Function(name, builder.inputs, builder.outputs, builder.pure, builder.overridable,
                    builder.description, builder.body));
            return this;
        }

        /**
         * Образец значения для предпросмотра в редакторе, например несколько товаров. В игре не используется.
         *
         * @param name  имя параметра или переменной
         * @param value значение; структуры — {@link java.util.Map} или {@code record}, списки — {@link List}
         * @return этот билдер
         */
        public Builder sample(String name, Object value) {
            samples.put(Objects.requireNonNull(name, "name"), value);
            return this;
        }

        /**
         * @return готовый контракт
         * @throws IllegalArgumentException если образец задан для неизвестного параметра или переменной
         */
        public UiContract build() {
            for (String name : samples.keySet()) {
                boolean known = params.stream().anyMatch(member -> member.name().equals(name))
                        || vars.stream().anyMatch(member -> member.name().equals(name));
                if (!known) throw new IllegalArgumentException("Sample '" + name + "' of " + id
                        + " is not a parameter or a variable of the contract.");
            }
            return new UiContract(this);
        }
    }

    /**
     * Поля структуры.
     */
    public static final class StructBuilder {
        private final String struct;
        private final List<Pin> fields = new ArrayList<>();

        private StructBuilder(String struct) {
            this.struct = struct;
        }

        /**
         * @param name имя поля
         * @param type тип поля
         * @return этот билдер
         */
        public StructBuilder field(String name, String type) {
            checkIdentifier("Field", name);
            for (Pin field : fields) {
                if (field.name().equals(name))
                    throw new IllegalArgumentException("Duplicate field '" + name + "' in " + struct + ".");
            }
            fields.add(new Pin(name, Objects.requireNonNull(type, "type")));
            return this;
        }
    }

    /**
     * Форма и реализация функции.
     */
    public static final class FunctionBuilder {
        private final String function;
        private final List<Pin> inputs = new ArrayList<>();
        private final List<Pin> outputs = new ArrayList<>();
        private final Set<String> pins = new HashSet<>();
        private boolean pure;
        private boolean overridable;
        private String description = "";
        private Body body;

        private FunctionBuilder(String function) {
            this.function = function;
        }

        private Pin claim(String name, String type) {
            checkIdentifier("Pin", name);
            if (!pins.add(name))
                throw new IllegalArgumentException("Duplicate pin '" + name + "' in " + function + ".");
            return new Pin(name, Objects.requireNonNull(type, "type"));
        }

        /**
         * @param name имя входа
         * @param type тип
         * @return этот билдер
         */
        public FunctionBuilder input(String name, String type) {
            inputs.add(claim(name, type));
            return this;
        }

        /**
         * @param name имя выхода
         * @param type тип
         * @return этот билдер
         */
        public FunctionBuilder output(String name, String type) {
            outputs.add(claim(name, type));
            return this;
        }

        /**
         * Чистая функция: без побочных эффектов, вычисляется, когда нужен её выход.
         *
         * @return этот билдер
         */
        public FunctionBuilder pure() {
            this.pure = true;
            return this;
        }

        /**
         * Документ может заменить функцию своей; исходная вызывается нодой {@code Native.Parent}.
         *
         * @return этот билдер
         */
        public FunctionBuilder overridable() {
            this.overridable = true;
            return this;
        }

        /**
         * @param text подсказка для редактора
         * @return этот билдер
         */
        public FunctionBuilder description(String text) {
            this.description = text == null ? "" : text;
            return this;
        }

        /**
         * @param implementation реализация для всех экранов
         * @return этот билдер
         */
        public FunctionBuilder body(Body implementation) {
            this.body = Objects.requireNonNull(implementation, "body");
            return this;
        }
    }
}
