package dev.sixik.unigui.xaml.logic.node;

import java.lang.annotation.*;

/**
 * Выходной пин ноды. Поле типа {@link Exec} — выход потока выполнения; остальные поля — данные, которые после
 * {@link PureNode#compute()} (у {@link FlowNode} — перед каждым переходом по потоку) уходят на провода.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface OutputPort {
    /**
     * @return имя пина; пусто — имя поля
     */
    String id() default "";

    /**
     * @return тип пина; пусто — по типу поля. Переменные типа — как у {@link InputPort#type()}
     */
    String type() default "";

    /**
     * @return подсказка
     */
    String tips() default "";
}
