package dev.sixik.unigui.widgets.interaction;

import java.util.Optional;

/**
 * Источник описаний, которые {@link CodeEditor} показывает под указателем.
 */
@FunctionalInterface
public interface CodeHoverProvider {
    /**
     * Ничего не описывает.
     */
    CodeHoverProvider NONE = context -> Optional.empty();

    /**
     * @param context текст и позиция под указателем ({@link CompletionContext#cursorIndex()})
     * @return описание или пусто
     */
    Optional<CodeHover> hover(CompletionContext context);
}
