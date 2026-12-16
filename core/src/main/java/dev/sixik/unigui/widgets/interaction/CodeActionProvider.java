package dev.sixik.unigui.widgets.interaction;

import java.util.List;

/**
 * Источник исправлений, которые {@link CodeEditor} предлагает по Alt+Enter и в подсказке у ошибки.
 */
@FunctionalInterface
public interface CodeActionProvider {
    /**
     * Ничего не предлагает.
     */
    CodeActionProvider NONE = (context, problems) -> List.of();

    /**
     * @param context  текст и каретка
     * @param problems замечания, для которых нужны исправления, с позициями в этом тексте
     * @return исправления, лучшее первым
     */
    List<CodeAction> actions(CompletionContext context, List<CodeEditor.Diagnostic> problems);
}
