package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.schema.Converters;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.ValueConverter;
import dev.sixik.unigui.xaml.schema.ValueKind;
import dev.sixik.unigui.xaml.struct.StructType;
import dev.sixik.unigui.xaml.struct.Structs;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Тип параметра или аргумента события компонента.
 *
 * <p>Набор намеренно небольшой и совпадает с конвертерами схемы, поэтому параметр можно задать текстом
 * ({@code Price="50"}), привязкой или из Java. Тип {@code object} принимает любое Java-значение (запись каталога,
 * список) и текстом не задаётся.</p>
 */
public final class ParamType {
    private static final Map<String, ParamType> BY_NAME = new LinkedHashMap<>();

    /**
     * Строка; значение по умолчанию — пустая строка.
     */
    public static final ParamType STRING = register("string", Converters.STRING, "");
    /**
     * Целое; значение по умолчанию — 0.
     */
    public static final ParamType INT = register("int", Converters.INT, 0);
    /**
     * Длинное целое; значение по умолчанию — 0. Ноды {@code Math.*} считают в числах двойной точности, поэтому целые
     * больше 2^53 через них проходят с округлением.
     */
    public static final ParamType LONG = register("long", Converters.LONG, 0L);
    /**
     * Число с плавающей точкой; значение по умолчанию — 0.
     */
    public static final ParamType FLOAT = register("float", Converters.FLOAT, 0.0f);
    /**
     * Число двойной точности; значение по умолчанию — 0.
     */
    public static final ParamType DOUBLE = register("double", Converters.DOUBLE, 0.0d);
    /**
     * Логическое; значение по умолчанию — {@code false}.
     */
    public static final ParamType BOOL = register("bool", Converters.BOOLEAN, false);
    /**
     * Цвет; значение по умолчанию отсутствует.
     */
    public static final ParamType COLOR = register("color", Converters.COLOR, null);
    /**
     * Текстура; значение по умолчанию отсутствует.
     */
    public static final ParamType TEXTURE = register("texture", Converters.TEXTURE, null);
    /**
     * Шейдер, которым можно залить фон виджета.
     */
    public static final ParamType SHADER = register("shader", Converters.SHADER, null);
    /**
     * Любое Java-значение; текстом не задаётся.
     */
    public static final ParamType OBJECT = register("object", ValueConverter.of(Object.class, ValueKind.STRING,
            text -> {
                throw new IllegalArgumentException("An object parameter cannot be set from text; "
                        + "pass it from Java or bind it");
            }), null);

    /**
     * Ссылка на созданный или вложенный виджет с контрактом. Запись {@code component:Тег} уточняет, какой это виджет:
     * тогда граф знает его параметры и события.
     */
    public static final ParamType COMPONENT = register("component", reference(), null);
    /**
     * Ссылка на любой виджет. Запись {@code widget:Label} уточняет, какой это виджет: тогда граф знает его свойства
     * (см. {@link WidgetMembers}).
     */
    public static final ParamType WIDGET = register("widget", ValueConverter.of(Widget.class, ValueKind.STRING, text -> {
        throw new IllegalArgumentException("A widget reference cannot be set from text; pass it from a graph");
    }), null);
    private static final String LIST = "list:";
    private static final String SET = "set:";
    private static final String MAP = "map:";
    private static final String REFERENCE = "component:";

    private final String name;
    private final ValueConverter<?> converter;
    private final Object defaultValue;
    private final StructType structType;

    private final Container container;
    private final ParamType key;
    private final ParamType element;
    private ParamType list;
    private ParamType set;

    private ParamType(String name, ValueConverter<?> converter, Object defaultValue, StructType structType) {
        this(name, converter, defaultValue, structType, Container.SINGLE, null, null);
    }

    private ParamType(String name, ValueConverter<?> converter, Object defaultValue, StructType structType,
                      Container container, ParamType key, ParamType element) {
        this.container = container;
        this.key = key;
        this.element = element;
        this.name = name;
        this.converter = converter;
        this.defaultValue = defaultValue;
        this.structType = structType;
    }

    private static ValueConverter<?> reference() {
        return ValueConverter.of(ComponentInstance.class, ValueKind.STRING, text -> {
            throw new IllegalArgumentException("A widget reference cannot be set from text; pass it from a graph");
        });
    }

    /**
     * Тип словаря: {@code map:string:int}, {@code map:int:struct:Item}. Значение — неизменяемый {@link Map}, который
     * помнит порядок добавления.
     *
     * @param key   тип ключа: строка, число или логическое (см. {@link #keyNames()})
     * @param value тип значения
     * @return тип словаря
     * @throws IllegalArgumentException если значения такого типа не могут быть ключами
     */
    public static ParamType map(ParamType key, ParamType value) {
        if (!key.isKey()) {
            throw new IllegalArgumentException("A map key cannot be " + key + ". Key types: "
                    + String.join(", ", keyNames()));
        }
        return new ParamType(MAP + key.name + ":" + value.name, container(Map.class, "map"), Map.of(), null,
                Container.MAP, key, value);
    }

    private static ValueConverter<?> container(Class<?> type, String what) {
        return ValueConverter.of(type, ValueKind.STRING, text -> {
            throw new IllegalArgumentException("A " + what + " cannot be set from text; pass it from Java or a graph");
        });
    }

    /**
     * @return имена типов, которые могут быть ключами словаря
     */
    public static java.util.List<String> keyNames() {
        return BY_NAME.values().stream().filter(ParamType::isKey).map(ParamType::name).toList();
    }

    /**
     * Тип параметра для структуры. Создаётся самой структурой; пользователи получают его через
     * {@link StructType#paramType()} или {@link #parse(String)} с записью {@code struct:Имя}.
     *
     * @param struct структура
     * @return тип
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ParamType forStruct(StructType struct) {
        ValueConverter converter = ValueConverter.of((Class) struct.valueClass(), ValueKind.STRING, text -> {
            throw new IllegalArgumentException("A struct parameter cannot be set from text; pass it from Java or a graph");
        });
        return new ParamType("struct:" + struct.name(), converter, null, struct);
    }

    private static ParamType register(String name, ValueConverter<?> converter, Object defaultValue) {
        ParamType type = new ParamType(name, converter, defaultValue, null);
        BY_NAME.put(name, type);
        return type;
    }

    /**
     * Находит тип по имени из документа.
     *
     * @param name {@code string}, {@code int}, {@code long}, {@code float}, {@code double}, {@code bool},
     *             {@code color}, {@code texture}, {@code object}, {@code component}, {@code widget}, {@code struct:Имя}; коллекции —
     *             {@code list:тип}, {@code set:тип}, {@code map:ключ:значение}
     * @return тип
     * @throws IllegalArgumentException если имя неизвестно
     */
    public static ParamType parse(String name) {
        if (name != null && name.trim().startsWith("struct:")) {
            return Structs.require(name.trim().substring("struct:".length()).trim()).paramType();
        }
        if (name != null && name.trim().startsWith(LIST)) return parse(name.trim().substring(LIST.length())).list();
        if (name != null && name.trim().startsWith(SET)) return parse(name.trim().substring(SET.length())).set();
        if (name != null && name.trim().startsWith(MAP)) {
            String pair = name.trim().substring(MAP.length());
            int colon = pair.indexOf(':');
            if (colon < 0) {
                throw new IllegalArgumentException("Type '" + name.trim() + "' needs a key and a value, like map:string:int");
            }
            return map(parse(pair.substring(0, colon)), parse(pair.substring(colon + 1)));
        }
        if (name != null && name.trim().startsWith(REFERENCE)) {
            return new ParamType(name.trim(), COMPONENT.converter, null, null);
        }
        if (name != null && name.trim().startsWith(WidgetMembers.WIDGET)) {
            return new ParamType(name.trim(), WIDGET.converter, null, null);
        }
        String key = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        if (key.equals("boolean")) key = "bool";
        ParamType type = BY_NAME.get(key);
        if (type == null) {
            throw new IllegalArgumentException("Unknown parameter type '" + name + "'. Known types: "
                    + String.join(", ", BY_NAME.keySet()));
        }
        return type;
    }

    /**
     * Все типы, которые автор может выбрать: встроенные и зарегистрированные структуры.
     *
     * @return имена в записи документа
     */
    public static java.util.List<String> names() {
        java.util.List<String> names = new java.util.ArrayList<>(BY_NAME.keySet());
        for (String struct : Structs.names()) names.add("struct:" + struct);
        return names;
    }

    /**
     * @return имена типов, значение которых задаётся текстом: они годятся для литералов графа
     */
    public static java.util.List<String> textualNames() {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (ParamType type : BY_NAME.values()) if (type.textual()) names.add(type.name());
        return names;
    }

    /**
     * Свойство без подходящего типа контракта (перечисление, размер, отступы) привязывается строкой: текст разбирает
     * конвертер самого свойства. Свойства с настоящим типом этого пути не получают, поэтому {@code string} на числовом
     * свойстве остаётся ошибкой.
     *
     * @param target класс значения свойства
     * @return {@code true}, если значение задаётся только текстом
     */
    public static boolean needsText(Class<?> target) {
        if (target == String.class || target == Object.class) return false;
        for (ParamType type : BY_NAME.values()) {
            if (type != STRING && type != OBJECT && type != COMPONENT && type != WIDGET && type.fits(target))
                return false;
        }
        return true;
    }

    /**
     * Приводит значение параметра к классу значения свойства (см. {@link #fits(Class)}).
     *
     * @param value  значение параметра
     * @param target класс значения свойства
     * @return значение для свойства
     */
    public static Object adapt(Object value, Class<?> target) {
        if (value == null) return null;
        if (target.isInstance(value)) return value;
        if (target == String.class) return text(value);
        if (value instanceof Number number) {
            if (target == Float.class) return number.floatValue();
            if (target == Double.class) return number.doubleValue();
            if (target == Integer.class) return whole(number);
            if (target == Long.class) return number.longValue();
        }
        throw new IllegalArgumentException("Cannot use " + value.getClass().getSimpleName()
                + " where " + target.getSimpleName() + " is expected");
    }

    /**
     * Целое, которое не помещается в {@code int}, прижимается к границе, как это делает дробное, а не переворачивается.
     */
    private static int whole(Number number) {
        return number instanceof Long large
                ? (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, large)) : number.intValue();
    }

    /**
     * Печатает значение для показа. Целое число, посчитанное нодами как дробное, пишется без {@code .0}: счётчик
     * показывает «1», а не «1.0».
     *
     * @param value значение или {@code null}
     * @return текст
     */
    public static String text(Object value) {
        if (value instanceof Double || value instanceof Float) {
            double number = ((Number) value).doubleValue();
            if (number == Math.rint(number) && Math.abs(number) < 1.0e15) return Long.toString((long) number);
        }
        return String.valueOf(value);
    }

    private static Map<String, Object> recordFields(Object record) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (java.lang.reflect.RecordComponent component : record.getClass().getRecordComponents()) {
            try {
                java.lang.reflect.Method accessor = component.getAccessor();
                accessor.trySetAccessible();
                fields.put(component.getName(), accessor.invoke(record));
            } catch (ReflectiveOperationException failure) {
                throw new IllegalArgumentException("Cannot read " + record.getClass().getSimpleName() + "."
                        + component.getName() + ": " + failure.getMessage(), failure);
            }
        }
        return fields;
    }

    /**
     * Тип списка с элементами этого типа: {@code list:string}, {@code list:struct:Item}. Значение — неизменяемый
     * {@link java.util.List}; граф меняет список, создавая новый.
     *
     * @return тип списка; у одного типа он один и тот же
     */
    public synchronized ParamType list() {
        if (list == null) {
            list = new ParamType(LIST + name, container(java.util.List.class, "list"), java.util.List.of(), null,
                    Container.LIST, null, this);
        }
        return list;
    }

    /**
     * Тип множества с элементами этого типа: {@code set:string}. Значение — неизменяемое {@link java.util.Set},
     * которое помнит порядок добавления.
     *
     * @return тип множества; у одного типа он один и тот же
     */
    public synchronized ParamType set() {
        if (set == null) {
            set = new ParamType(SET + name, container(java.util.Set.class, "set"), java.util.Set.of(), null,
                    Container.SET, null, this);
        }
        return set;
    }

    private boolean isKey() {
        return this == STRING || this == INT || this == LONG || this == FLOAT || this == DOUBLE || this == BOOL;
    }

    /**
     * @return как тип хранит значения
     */
    public Container container() {
        return container;
    }

    /**
     * @return тип элемента списка или множества, тип значения словаря; у остальных типов {@code null}
     */
    public ParamType element() {
        return element;
    }

    /**
     * @return тип ключа, если это словарь, иначе {@code null}
     */
    public ParamType key() {
        return key;
    }

    /**
     * @return описание структуры для типов {@code struct:Имя}, иначе {@code null}
     */
    public StructType structType() {
        return structType;
    }

    /**
     * @return имя типа в документе
     */
    public String name() {
        return name;
    }

    /**
     * @return конвертер текста; для {@code object} он всегда отказывает
     */
    public ValueConverter<?> converter() {
        return converter;
    }

    /**
     * @return Java-класс значения
     */
    public Class<?> javaType() {
        return converter.type();
    }

    /**
     * @return {@code true}, если значение можно задать текстом
     */
    public boolean textual() {
        return this != OBJECT && structType == null && element == null && javaType() != ComponentInstance.class
                && javaType() != Widget.class;
    }

    /**
     * @return значение, которое параметр имеет без явного {@code Default}; может быть {@code null}
     */
    public Object defaultValue() {
        return defaultValue;
    }

    /**
     * Разбирает текст значения этим типом.
     *
     * @param text    текст
     * @param context контекст загрузки
     * @return значение
     */
    public Object parse(String text, LoadContext context) {
        return converter.convert(text, context);
    }

    /**
     * Приводит значение к типу параметра: целые расширяются до {@code float}/{@code double}.
     *
     * @param value значение или {@code null}
     * @return значение нужного класса
     * @throws IllegalArgumentException если значение не подходит
     */
    public Object coerce(Object value) {
        if (value == null) return null;
        Class<?> type = javaType();
        if (container == Container.MAP) {
            if (!(value instanceof Map<?, ?> entries)) {
                throw new IllegalArgumentException("Expected " + name + " but got " + value.getClass().getSimpleName());
            }
            Map<Object, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : entries.entrySet()) {
                copy.put(key.coerce(entry.getKey()), element.coerce(entry.getValue()));
            }
            return java.util.Collections.unmodifiableMap(copy);
        }
        if (element != null) {
            if (!(value instanceof java.util.Collection<?> items)) {
                throw new IllegalArgumentException("Expected " + name + " but got " + value.getClass().getSimpleName());
            }
            java.util.Collection<Object> copy = container == Container.SET
                    ? new java.util.LinkedHashSet<>() : new java.util.ArrayList<>(items.size());
            for (Object item : items) copy.add(element.coerce(item));
            return copy instanceof java.util.Set<Object> unique ? java.util.Collections.unmodifiableSet(unique)
                    : java.util.Collections.unmodifiableList((java.util.List<Object>) copy);
        }
        if (type.isInstance(value)) return value;
        if (type == Widget.class && value instanceof ComponentInstance made) return made.widget();
        if (structType != null) {
            // Значения из Java: поля по именам картой или своим record с теми же полями.
            if (value instanceof Map<?, ?> fields) {
                Map<String, Object> named = new LinkedHashMap<>();
                fields.forEach((field, fieldValue) -> named.put(String.valueOf(field), fieldValue));
                return structType.create(Args.of(named));
            }
            if (value.getClass().isRecord()) return structType.create(Args.of(recordFields(value)));
            throw new IllegalArgumentException("Expected " + name + " but got " + value.getClass().getSimpleName());
        }
        if (value instanceof Number number) {
            if (type == Float.class) return number.floatValue();
            if (type == Double.class) return number.doubleValue();
            if (number.doubleValue() == Math.rint(number.doubleValue())) {
                if (type == Integer.class) return whole(number);
                if (type == Long.class) return number.longValue();
            }
        }
        throw new IllegalArgumentException("Expected " + name + " but got " + value.getClass().getSimpleName());
    }

    /**
     * Проверяет, можно ли подставить значение этого параметра в свойство с классом значения {@code target}.
     * Строка принимает всё (через {@code toString}), числа расширяются.
     *
     * @param target класс значения свойства
     * @return {@code true}, если подстановка возможна
     */
    public boolean fits(Class<?> target) {
        if (target == String.class || target == Object.class) return true;
        Class<?> own = javaType();
        if (own == Object.class) return true; // содержимое проверяется при подстановке
        if (target.isAssignableFrom(own)) return true;
        boolean ownNumber = Number.class.isAssignableFrom(own);
        return ownNumber && (target == Float.class || target == Double.class || target == Integer.class
                || target == Long.class);
    }

    @Override
    public String toString() {
        return name;
    }

    /**
     * Сколько значений держит тип и как они хранятся: одно, список, множество или словарь.
     */
    public enum Container {
        /**
         * Одно значение.
         */
        SINGLE,
        /**
         * Список: порядок и повторы сохраняются.
         */
        LIST,
        /**
         * Множество: каждое значение встречается один раз.
         */
        SET,
        /**
         * Словарь: значение находится по ключу.
         */
        MAP
    }
}
