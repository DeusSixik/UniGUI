package dev.sixik.unigui.widgets.interaction;

import java.util.List;

/**
 * Находит в тексте блоки, которые редактор кода может свернуть. Блоки могут быть вложены друг в друга; порядок не
 * важен, у двух блоков с одной первой строкой редактор оставит больший.
 */
@FunctionalInterface
public interface FoldingProvider {
    /**
     * Ничего не сворачивается, стрелок в полосе номеров нет.
     */
    FoldingProvider NONE = text -> List.of();

    /**
     * По отступам: строка и следующие за ней строки с большим отступом. Пустые строки в конце блока не входят.
     */
    FoldingProvider INDENT = CodeFolds::indent;

    /**
     * XML и XAML: элемент от открывающего тега до строки с закрывающим, многострочные теги и комментарии.
     */
    FoldingProvider TAGS = CodeFolds::tags;

    /**
     * Скобки {@code {}} и {@code []} вне строк и комментариев, как в JSON.
     */
    FoldingProvider BRACKETS = CodeFolds::brackets;

    /**
     * @param text весь текст, переводы строк {@code \n}
     * @return блоки; строки с единицы
     */
    List<CodeFold> folds(String text);
}
