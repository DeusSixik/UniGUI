package dev.sixik.unigui.xaml.logic.node;

import java.lang.annotation.*;

/**
 * Настройка ноды, которая не является пином: число выходов {@code Count}, операция {@code Op}, тип элементов
 * {@code Of}. Пишется атрибутом ноды в документе, редактор показывает её полем на ноде. Поле может быть {@code int},
 * {@code boolean}, {@code String} или {@link dev.sixik.unigui.xaml.component.ParamType}; его начальное значение
 * действует, когда атрибута нет. Настройки читаются до {@link BaseNode#ports(NodePorts)}, поэтому от них могут
 * зависеть пины.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface NodeAttribute {
    /**
     * @return имя атрибута; пусто — имя поля с заглавной буквы ({@code count} → {@code Count})
     */
    String id() default "";

    /**
     * @return допустимые значения; пусто — любые. Редактор показывает их списком
     */
    String[] options() default {};

    /**
     * @return наименьшее значение числа
     */
    int min() default Integer.MIN_VALUE;

    /**
     * @return наибольшее значение числа
     */
    int max() default Integer.MAX_VALUE;

    /**
     * @return значение, с которым нода добавляется из палитры; пусто — атрибут не пишется
     */
    String initial() default "";
}
