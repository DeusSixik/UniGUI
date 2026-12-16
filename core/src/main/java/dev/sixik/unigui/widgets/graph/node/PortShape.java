package dev.sixik.unigui.widgets.graph.node;

import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

/**
 * Форма маркера порта. Вместе с цветом {@link PortType} отличает потоки выполнения (exec) от данных.
 */
@WikiPage(title = "PortShape", slug = "port-shape", category = "<key:graph.category>", summary = "<key:port.shape.summary>")
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:port.shape.overview>", order = 10)
public enum PortShape {
    /**
     * Круг: обычные data-порты.
     */
    CIRCLE,
    /**
     * Квадрат: порты потока выполнения.
     */
    SQUARE,
    /**
     * Ромб: массивы, коллекции и прочие составные значения.
     */
    DIAMOND,
    /**
     * Треугольник: делегаты, события.
     */
    TRIANGLE,
    /**
     * Пятиугольная стрелка: порты потока выполнения, как в Blueprint.
     */
    EXEC,
    /**
     * Кольцо с маленькой стрелкой вправо: data-порты, как в Blueprint.
     */
    PIN,
    /**
     * Сетка три на три: массивы, как в Blueprint.
     */
    GRID,
    /**
     * Фигурные скобки с точкой: множества, как в Blueprint.
     */
    BRACES,
    /**
     * Три строки «ключ — значение»: словари, как в Blueprint. Колонка значений берёт цвет {@link PortType#accent()}.
     */
    TABLE
}
