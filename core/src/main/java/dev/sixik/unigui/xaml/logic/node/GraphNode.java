package dev.sixik.unigui.xaml.logic.node;

import java.lang.annotation.*;

/**
 * Описывает тип ноды графа. Класс с этой аннотацией наследует {@link PureNode} (вычисление без потока выполнения) или
 * {@link FlowNode} (нода с входом {@code exec}), а пины объявляет полями с {@link InputPort} и {@link OutputPort}:
 *
 * <pre>{@code
 * @GraphNode(id = "Math.Add", title = "Add", category = "Math", sign = "+")
 * public final class Add extends PureNode {
 *     @InputPort public double a;
 *     @InputPort public double b;
 *     @OutputPort public double result;
 *
 *     @Override
 *     protected void compute() {
 *         result = a + b;
 *     }
 * }
 * }</pre>
 *
 * <p>Тип регистрируется вызовом {@link NodeRegistry#register(Class[])}; после этого он есть в палитре всех редакторов,
 * чьи провайдеры перечислены в {@link #providers()}, и собирается компилятором графа.</p>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface GraphNode {
    /**
     * Тип ноды в документе: {@code Группа.Имя}, например {@code Math.Add}. Запись {@code Группа.*} описывает
     * семейство: {@code Raise.*} принимает {@code Raise.Buy}, {@code Raise.Close}…; часть после точки нода получает из
     * {@link NodeScope#suffix()}. Точное имя важнее семейства.
     *
     * @return тип ноды
     */
    String id();

    /**
     * @return подпись в палитре и в заголовке ноды
     */
    String title();

    /**
     * @return группа в палитре
     */
    String category();

    /**
     * @return короткий знак, который рисуется вместо заголовка ({@code +}, {@code AND}); пусто — обычный заголовок
     */
    String sign() default "";

    /**
     * @return подсказка в палитре
     */
    String description() default "";

    /**
     * @return цвет заголовка ARGB; {@code 0} — цвет группы
     */
    int color() default 0;

    /**
     * @return {@code false}, если нода не предлагается в палитре сама по себе (её записи добавляет другая нода или
     * она служебная)
     */
    boolean palette() default true;

    /**
     * @return {@code true}, если нода ждёт или принимает события и поэтому не может стоять в функции, которая
     * выполняется сразу ({@code Flow.Delay}, обработчики событий)
     */
    boolean eventGraphOnly() default false;

    /**
     * @return редакторы (наборы нод), в которых нода доступна
     */
    Class<? extends NodeProvider>[] providers() default {BlueprintNodes.class};
}
