package dev.sixik.unigui.xaml.logic.node;

import java.lang.annotation.*;

/**
 * Входной пин ноды. Перед запуском ноды в поле кладётся значение с провода или из поля пина на ноде, приведённое к
 * типу поля: {@code double}, {@code int}, {@code boolean}, {@code String}, {@code List}, {@code Set}
 * ({@code Collection}), {@code Map} или {@code Object} для любого значения.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface InputPort {
    /**
     * @return имя пина; пусто — имя поля
     */
    String id() default "";

    /**
     * Тип пина. Пусто — по типу поля ({@code double} → {@code float}, {@code List} → {@code list}…). Одна заглавная
     * буква — переменная типа: {@code list:T} у входа и {@code T} у выхода значат, что выход получает тип элемента
     * подключённого списка. Переменная, которую ничто не задало, становится {@code any}.
     *
     * @return тип пина
     */
    String type() default "";

    /**
     * @return {@code true}, если без провода нода не запустится
     */
    boolean required() default false;

    /**
     * @return значение, с которым нода добавляется из палитры; пусто — без значения
     */
    String initial() default "";

    /**
     * @return подсказка
     */
    String tips() default "";
}
