package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.xaml.struct.StructType;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Структуры и виджеты, которые видны документам одного проекта, хотя в игре они не зарегистрированы.
 *
 * <p>Документ помнит свою библиотеку ({@code UiNode.library}), поэтому контракт и граф читаются одинаково и в
 * редакторе, и в предпросмотре. На время чтения библиотека становится текущей, и
 * {@link dev.sixik.unigui.xaml.struct.Structs} с {@link Components} сначала ищут в ней, а потом среди
 * зарегистрированного. Документы без библиотеки её не видят, даже если открыт редактор.</p>
 */
public interface Library {
    /**
     * @param name имя структуры
     * @return структура проекта
     */
    Optional<StructType> struct(String name);

    /**
     * @return имена структур проекта
     */
    List<String> structs();

    /**
     * @param name тег виджета проекта
     * @return определение
     */
    Optional<ComponentDefinition> component(String name);

    /**
     * @return теги виджетов проекта, у которых есть контракт
     */
    List<String> components();

    /**
     * @return число, которое меняется при каждом изменении структур и виджетов
     */
    long version();

    /**
     * @return библиотека, для которой сейчас читается документ, или {@code null}
     */
    static Library current() {
        return Scope.CURRENT.get();
    }

    /**
     * Выполняет действие с указанной библиотекой и возвращает прежнюю.
     *
     * @param library библиотека; {@code null} — видно только зарегистрированное в игре
     * @param action  действие
     * @param <T>     тип результата
     * @return результат действия
     */
    static <T> T in(Library library, Supplier<T> action) {
        Library previous = Scope.CURRENT.get();
        if (previous == library) return action.get();
        set(library);
        try {
            return action.get();
        } finally {
            set(previous);
        }
    }

    private static void set(Library library) {
        if (library == null) Scope.CURRENT.remove();
        else Scope.CURRENT.set(library);
    }

    /**
     * Текущая библиотека потока.
     */
    final class Scope {
        private static final ThreadLocal<Library> CURRENT = new ThreadLocal<>();

        private Scope() {
        }
    }
}
