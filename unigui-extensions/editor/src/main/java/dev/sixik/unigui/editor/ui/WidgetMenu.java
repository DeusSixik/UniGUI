package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.WidgetWrapping;

import java.util.List;

/**
 * Меню выбранных виджетов, общее для иерархии и предпросмотра, и буфер обмена окна.
 */
final class WidgetMenu {
    private WidgetMenu() {
    }

    /**
     * @param context контекст редактора
     * @param view    общий вид графа
     * @param session сессия
     * @return пункты для текущего выбора
     */
    static List<ContextMenus.Entry> entries(EditorContext context, ComponentView view, EditorSession session) {
        boolean movable = UiEdits.hasMovableSelection(session);
        return List.of(
                ContextMenus.Entry.of("Cut", "Ctrl+X", movable, () -> cut(context, view, session)),
                ContextMenus.Entry.of("Copy", "Ctrl+C", UiEdits.canCopy(session), () -> copy(context, session)),
                ContextMenus.Entry.of("Paste", "Ctrl+V", true, () -> paste(context, session)),
                ContextMenus.Entry.of("Duplicate", "Ctrl+D", movable, () -> UiEdits.duplicateSelected(session)),
                ContextMenus.Entry.of("Delete", "Delete", movable, () -> WidgetDeletion.request(context, view, session)),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.submenu("Wrap With", wrap(session)),
                ContextMenus.Entry.of("Extract to Widget...", WidgetExtractor.available(context, session),
                        () -> WidgetExtractor.request(context, view, session)),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Move Up", movable, () -> UiEdits.moveSelected(session, -1)),
                ContextMenus.Entry.of("Move Down", movable, () -> UiEdits.moveSelected(session, 1)));
    }

    /**
     * Контейнеры для обёртки: недоступен тот, который выбранные виджеты не вместит.
     */
    private static List<ContextMenus.Entry> wrap(EditorSession session) {
        List<UiNode> nodes = UiEdits.wrappable(session);
        return WidgetWrapping.CONTAINERS.stream().map(container -> ContextMenus.Entry.of(container,
                WidgetWrapping.canWrap(session, nodes, container),
                () -> WidgetWrapping.wrap(session, nodes, container))).toList();
    }

    static void copy(EditorContext context, EditorSession session) {
        String text = UiEdits.copySelected(session);
        var ui = context.require(OverlayLayer.class).uiContext();
        if (!text.isEmpty() && ui != null) ui.clipboard().setText(text);
    }

    static void cut(EditorContext context, ComponentView view, EditorSession session) {
        copy(context, session);
        WidgetDeletion.request(context, view, session);
    }

    static void paste(EditorContext context, EditorSession session) {
        var ui = context.require(OverlayLayer.class).uiContext();
        if (ui != null) UiEdits.paste(session, ui.clipboard().getText());
    }
}
