package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.widget.Widget;

/**
 * Контейнер с произвольным списком дочерних виджетов.
 * Изменения применяются очередью перед обходом. Для чтения актуального списка
 * сразу после изменения вызовите {@link #applyQueuedMutations()}.
 */
public interface ChildContainer extends Widget {
    void addChild(Widget child);
    void insertChild(int index, Widget child);
    void removeChild(Widget child);
    void clearChildren();
    void applyQueuedMutations();
}
