package dev.sixik.unigui.xaml.logic;

import dev.sixik.unigui.xaml.SourceLocation;
import dev.sixik.unigui.xaml.component.Contract;

import java.util.List;
import java.util.Optional;

/**
 * Функция, собранная автором в графе: {@code <Function>} внутри {@code Component.Functions}. У неё свой граф с нодами
 * {@code Function.Entry} и {@code Function.Return}, свои переменные и те же ноды, что в графе событий, кроме событий и
 * задержек: функция отрабатывает сразу.
 *
 * <p>Чистая функция вызывается нодой без пинов потока. Если у неё нет входов и один выход, к ней можно привязать
 * свойство виджета: {@code text="{Function PriceText}"}.</p>
 *
 * @param name        имя
 * @param inputs      входы
 * @param outputs     выходы
 * @param pure        {@code true}, если функция только вычисляет
 * @param locals      локальные переменные: живут один вызов
 * @param graph       граф
 * @param description описание для автора
 * @param location    место в документе
 */
public record FunctionDefinition(String name, List<Contract.Arg> inputs, List<Contract.Arg> outputs, boolean pure,
                                 List<Contract.Param> locals, GraphDefinition graph, String description,
                                 SourceLocation location) {
    /**
     * Тип ноды, с которой начинается функция.
     */
    public static final String ENTRY = "Function.Entry";
    /**
     * Тип ноды, которая заканчивает функцию и отдаёт выходы.
     */
    public static final String RETURN = "Function.Return";

    public FunctionDefinition {
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
        locals = List.copyOf(locals);
        description = description == null ? "" : description;
    }

    /**
     * @param variable имя
     * @return локальная переменная
     */
    public Optional<Contract.Param> local(String variable) {
        return locals.stream().filter(local -> local.name().equals(variable)).findFirst();
    }

    /**
     * @return {@code true}, если к функции можно привязать свойство виджета
     */
    public boolean bindable() {
        return pure && inputs.isEmpty() && outputs.size() == 1;
    }
}
