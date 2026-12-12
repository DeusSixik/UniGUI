package dev.sixik.unigui.xaml.logic.node;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Значения коллекций в графе. Коллекции неизменяемы: ноды отдают новую, а не меняют полученную. Числа разных типов
 * равны по значению: сложение отдаёт дробное, а в списке лежит целое.
 */
public final class CollectionValues {
    private CollectionValues() {
    }

    /**
     * @param value значение пина списка
     * @return элементы; пусто, если значения нет
     */
    public static List<?> items(Object value) {
        if (value == null) return List.of();
        if (value instanceof List<?> list) return list;
        if (value instanceof Collection<?> collection) return new ArrayList<>(collection);
        throw new IllegalStateException("Expected a list but got " + value.getClass().getSimpleName());
    }

    /**
     * @param value значение пина множества
     * @return элементы; пусто, если значения нет
     */
    public static Collection<?> unique(Object value) {
        if (value == null) return Set.of();
        if (value instanceof Set<?> set) return set;
        throw new IllegalStateException("Expected a set but got " + value.getClass().getSimpleName());
    }

    /**
     * @param value значение пина словаря
     * @return записи; пусто, если значения нет
     */
    public static Map<?, ?> entries(Object value) {
        if (value == null) return Map.of();
        if (value instanceof Map<?, ?> map) return map;
        throw new IllegalStateException("Expected a map but got " + value.getClass().getSimpleName());
    }

    /**
     * Находит в коллекции значение, равное данному.
     *
     * @return найденное значение в массиве из одного элемента ({@code null} тоже может быть значением) или {@code null}
     */
    public static Object[] find(Collection<?> items, Object item) {
        if (items.contains(item)) return new Object[]{item};
        if (item instanceof Number)
            for (Object candidate : items) if (same(candidate, item)) return new Object[]{candidate};
        return null;
    }

    /**
     * Кладёт значение по ключу; ключ, равный уже лежащему (1 и 1.0), заменяет его значение.
     */
    public static void put(Map<Object, Object> map, Object key, Object value) {
        Object[] found = find(map.keySet(), key);
        map.put(found == null ? key : found[0], value);
    }

    /**
     * @return место первого равного значения или {@code -1}
     */
    public static int indexOf(List<?> items, Object item) {
        for (int i = 0; i < items.size(); i++) if (same(items.get(i), item)) return i;
        return -1;
    }

    /**
     * Убирает первое равное значение.
     */
    public static void remove(List<Object> items, Object item) {
        int index = indexOf(items, item);
        if (index >= 0) items.remove(index);
    }

    /**
     * @return {@code true}, если значения равны; числа сравниваются по значению
     */
    public static boolean same(Object a, Object b) {
        if (a instanceof Number left && b instanceof Number right) return left.doubleValue() == right.doubleValue();
        return Objects.equals(a, b);
    }
}
