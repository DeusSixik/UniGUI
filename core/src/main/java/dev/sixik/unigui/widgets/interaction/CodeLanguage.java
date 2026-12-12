package dev.sixik.unigui.widgets.interaction;

import java.util.List;

/**
 * Язык для {@link CodeEditor}: подсветка, правила редактирования, проверка и автодополнение одним объектом.
 *
 * <p>Языки регистрируются в {@link CodeLanguages} по {@link #id()}; редактор получает язык через
 * {@link CodeEditor#language(CodeLanguage)} или XAML-атрибут {@code language="json"}. Токенизатор помечает токены
 * видами ({@link TokenKind}), а не цветами: цвета задаёт тема редактора.</p>
 *
 */
public interface CodeLanguage {
    /**
     * @return стабильный идентификатор языка в нижнем регистре: {@code "xaml"}, {@code "json"}
     */
    String id();

    /**
     * @return имя для меню и строки состояния
     */
    default String displayName() {
        return id();
    }

    /**
     * @return расширения файлов без точки, по которым язык выбирается для файла
     */
    default List<String> fileExtensions() {
        return List.of();
    }

    /**
     * @return построчный токенизатор подсветки
     */
    CodeLineTokenizer tokenizer();

    /**
     * @return комментарии, скобки, автозакрытие и автоотступ
     */
    default CodeEditingRules editingRules() {
        return CodeEditingRules.DEFAULT;
    }

    /**
     * @return проверка текста; запускается редактором автоматически после паузы в наборе
     */
    default CodeValidator validator() {
        return CodeValidator.NONE;
    }

    /**
     * @return источник автодополнения
     */
    default CompletionProvider completionProvider() {
        return CompletionProvider.NONE;
    }

    /**
     * @return источник описаний под указателем
     */
    default CodeHoverProvider hoverProvider() {
        return CodeHoverProvider.NONE;
    }

    /**
     * @return источник исправлений для найденных проблем
     */
    default CodeActionProvider actionProvider() {
        return CodeActionProvider.NONE;
    }

    /**
     * @return какие блоки можно свернуть; по умолчанию по отступам
     */
    default FoldingProvider foldingProvider() {
        return FoldingProvider.INDENT;
    }
}
