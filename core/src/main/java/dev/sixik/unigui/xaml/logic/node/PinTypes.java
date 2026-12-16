package dev.sixik.unigui.xaml.logic.node;

import dev.sixik.unigui.xaml.component.ParamType;

import java.util.List;
import java.util.Map;

/**
 * Записи типов пинов: {@code float}, {@code list:string}, {@code map:string:int}, {@code any}, {@code exec}, и
 * переменные типа ({@code T}, {@code K}, {@code V}) в описаниях нод.
 */
public final class PinTypes {
    /**
     * Любое значение.
     */
    public static final String ANY = "any";
    /**
     * Поток выполнения.
     */
    public static final String EXEC = "exec";
    /**
     * Список.
     */
    public static final String LIST = "list";
    /**
     * Множество.
     */
    public static final String SET = "set";
    /**
     * Словарь.
     */
    public static final String MAP = "map";

    private PinTypes() {
    }

    /**
     * @param type тип пина
     * @return {@code list}, {@code set}, {@code map}; пустая строка, если это одно значение
     */
    public static String kindOf(String type) {
        for (String kind : List.of(LIST, SET, MAP)) {
            if (type.equals(kind) || type.startsWith(kind + ":")) return kind;
        }
        return "";
    }

    /**
     * @param type тип пина
     * @return тип элемента, у словаря — значения; {@code any}, если он неизвестен или это не коллекция
     */
    public static String elementOf(String type) {
        String kind = kindOf(type);
        if (kind.isEmpty() || type.equals(kind)) return ANY;
        String rest = type.substring(kind.length() + 1);
        return kind.equals(MAP) ? rest.substring(rest.indexOf(':') + 1) : rest;
    }

    /**
     * @param type тип пина
     * @return тип ключа словаря; {@code any}, если он неизвестен или это не словарь
     */
    public static String keyOf(String type) {
        if (!type.startsWith(MAP + ":")) return ANY;
        int start = MAP.length() + 1;
        return type.substring(start, type.indexOf(':', start));
    }

    /**
     * @param kind    {@code list} или {@code set}
     * @param element тип элемента
     * @return тип коллекции; без элемента, если он неизвестен
     */
    public static String collectionOf(String kind, String element) {
        return element.equals(ANY) ? kind : kind + ":" + element;
    }

    /**
     * @param element тип элемента
     * @return тип списка
     */
    public static String listOf(String element) {
        return collectionOf(LIST, element);
    }

    /**
     * Тип словаря; ключ, который ключом быть не может, считается ещё неизвестным.
     *
     * @param key   тип ключа
     * @param value тип значения
     * @return тип словаря
     */
    public static String mapOf(String key, String value) {
        String known = ParamType.keyNames().contains(key) ? key : ANY;
        return known.equals(ANY) && value.equals(ANY) ? MAP : MAP + ":" + known + ":" + value;
    }

    /**
     * Запись типа пина, которую можно объявить в контракте: то, что граф ещё не вывел, заменяется общим типом.
     *
     * @param type тип пина
     * @return тип контракта
     */
    public static String declared(String type) {
        if (type.equals(ANY)) return "object";
        String kind = kindOf(type);
        if (kind.isEmpty()) return type;
        String element = declared(elementOf(type));
        if (!kind.equals(MAP)) return kind + ":" + element;
        String key = keyOf(type);
        return MAP + ":" + (key.equals(ANY) ? "string" : key) + ":" + element;
    }

    /**
     * @param token часть записи типа
     * @return {@code true} для переменной типа: одна заглавная латинская буква
     */
    public static boolean isVariable(String token) {
        return token.length() == 1 && token.charAt(0) >= 'A' && token.charAt(0) <= 'Z';
    }

    /**
     * Узнаёт переменные типа из типа провода: образец {@code list:T} и провод {@code list:string} дают
     * {@code T = string}. Уже известные переменные не меняются.
     *
     * @param pattern тип пина в описании ноды
     * @param actual  тип выхода, подключённого к пину
     * @param vars    известные переменные
     */
    public static void bind(String pattern, String actual, Map<String, String> vars) {
        if (isVariable(pattern)) {
            if (!actual.equals(ANY) && !actual.isEmpty() && !actual.equals(EXEC)) vars.putIfAbsent(pattern, actual);
            return;
        }
        String kind = kindOf(pattern);
        if (kind.isEmpty() || !kind.equals(kindOf(actual))) return;
        if (kind.equals(MAP)) bind(keyOf(pattern), keyOf(actual), vars);
        bind(elementOf(pattern), elementOf(actual), vars);
    }

    /**
     * @param pattern тип пина в описании ноды
     * @param vars    известные переменные
     * @return тип с подставленными переменными; неизвестные становятся {@code any}
     */
    public static String substitute(String pattern, Map<String, String> vars) {
        if (isVariable(pattern)) return vars.getOrDefault(pattern, ANY);
        String kind = kindOf(pattern);
        if (kind.isEmpty()) return pattern;
        if (kind.equals(MAP)) return mapOf(substitute(keyOf(pattern), vars), substitute(elementOf(pattern), vars));
        return collectionOf(kind, substitute(elementOf(pattern), vars));
    }

    /**
     * @param pattern тип пина в описании ноды
     * @return {@code true}, если в нём есть переменные типа
     */
    public static boolean generic(String pattern) {
        if (isVariable(pattern)) return true;
        String kind = kindOf(pattern);
        if (kind.isEmpty()) return false;
        if (kind.equals(MAP) && generic(keyOf(pattern))) return true;
        return generic(elementOf(pattern));
    }
}
