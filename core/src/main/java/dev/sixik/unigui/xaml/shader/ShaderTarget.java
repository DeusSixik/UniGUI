package dev.sixik.unigui.xaml.shader;

import java.util.List;
import java.util.Optional;

/**
 * Во что рисует граф шейдера: фон виджета, эффект поверх экрана, поверхность 3D-модели. Цель решает, какие
 * встроенные значения есть на входе ({@code UV}, {@code Time}, {@code World Normal}), какие пины у ноды
 * {@code Output} и как обернуть сгенерированный код в готовый шейдер. Ядро генератора и ноды математики о цели не
 * знают. Цели регистрируются в {@link ShaderTargets}.
 */
public interface ShaderTarget {
    /**
     * @return имя цели в документе ({@code ui.background})
     */
    String id();

    /**
     * @return подпись для автора
     */
    String title();

    /**
     * @return встроенные значения на входе; в палитре это ноды {@code Input.<id>}
     */
    List<Builtin> inputs();

    /**
     * @return пины ноды {@code Output}
     */
    List<Output> outputs();

    /**
     * @return наименьшая версия GLSL, с которой цель работает
     */
    default int minVersion() {
        return 120;
    }

    /**
     * Проверяет параметры шейдера: цель с упакованными параметрами (четыре числа у 3D-поверхности) запрещает
     * лишние.
     *
     * @param parameters параметры
     * @return причина отказа или пустая строка
     */
    default String checkParameters(List<ShaderParameter> parameters) {
        return "";
    }

    /**
     * @param id имя встроенного значения
     * @return встроенное значение
     */
    default Optional<Builtin> input(String id) {
        return inputs().stream().filter(input -> input.id().equals(id)).findFirst();
    }

    /**
     * Собирает готовый шейдер из сгенерированного тела.
     *
     * @param code       тело, функции, юниформы и выходы ({@link ShaderCode#results()}: значение есть у каждого
     *                   выхода, уже нужного типа)
     * @param parameters параметры шейдера
     * @param fallback   запасной цвет или {@code null}
     * @return шейдер
     */
    GeneratedShader assemble(ShaderCode code, List<ShaderParameter> parameters, Integer fallback);

    /**
     * Встроенное значение цели.
     *
     * @param id          имя ({@code UV}); нода {@code Input.UV}
     * @param title       подпись в палитре
     * @param type        тип
     * @param expression  выражение GLSL
     * @param description подсказка
     */
    record Builtin(String id, String title, String type, String expression, String description) {
    }

    /**
     * Выход шейдера: пин ноды {@code Output}.
     *
     * @param id      имя
     * @param type    тип
     * @param initial значение, если пин не подключён
     */
    record Output(String id, String type, String initial) {
    }
}
