package dev.sixik.unigui.api.text;

/** Виджет с собственным шрифтом. Размер и цвет задаются независимо от гарнитуры. */
public interface FontTarget {
    /** Шрифт экземпляра или null для стандартного шрифта бэкенда. */
    FontFace fontFace();

    /** Меняет шрифт и обновляет метрики текста. */
    void fontFace(FontFace face);

    /** Задаёт поиск шрифтов из правил оформления в ресурсах текущего документа. */
    default void styleFontResolver(java.util.function.Function<String, FontFace> resolver) {}
}
