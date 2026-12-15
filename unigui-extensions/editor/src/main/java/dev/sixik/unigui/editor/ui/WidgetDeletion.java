package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.GraphEdits;
import dev.sixik.unigui.xaml.logic.NodeCatalog;

import java.util.ArrayList;
import java.util.List;

/**
 * Удаление виджета с оглядкой на граф: если к нему обращаются ноды, сначала показываются места использования, и автор
 * сам решает, удалить ноды вместе с виджетом или оставить их.
 */
final class WidgetDeletion {
    /**
     * Больше мест меню не показывает: остальные видны в списке проблем.
     */
    private static final int SHOWN = 8;

    private WidgetDeletion() {
    }

    /**
     * Удаляет выбранный виджет; спрашивает, только если на него ссылается граф.
     *
     * @param context контекст редактора
     * @param view    общий вид графа: через него открывается место использования
     * @param session сессия
     */
    static void request(EditorContext context, ComponentView view, EditorSession session) {
        List<ContextMenus.Entry> question = question(context, view, session);
        if (question.isEmpty()) {
            UiEdits.deleteSelected(session);
            return;
        }
        RectView window = context.require(OverlayLayer.class).layoutBounds();
        ContextMenus.open(context, window.x() + window.width() * 0.4f, window.y() + window.height() * 0.3f, question);
    }

    /**
     * @param context контекст редактора
     * @param view    общий вид графа
     * @param session сессия
     * @return варианты удаления; пусто, если граф к виджету не обращается
     */
    static List<ContextMenus.Entry> question(EditorContext context, ComponentView view, EditorSession session) {
        List<UiNode> nodes = UiEdits.movable(session);
        if (nodes.isEmpty()) return List.of();
        List<String> names = nodes.stream().flatMap(node -> WidgetVariables.inside(node).stream())
                .flatMap(found -> WidgetVariables.name(found).stream()).toList();
        List<WidgetVariables.Usage> usages = WidgetVariables.usages(session.document().root(), names);
        if (usages.isEmpty()) return List.of();
        String name = nodes.size() > 1 ? nodes.size() + " widgets"
                : WidgetVariables.name(nodes.get(0)).orElse(nodes.get(0).type().local());
        List<ContextMenus.Entry> entries = new ArrayList<>();
        entries.add(ContextMenus.Entry.of((nodes.size() > 1 ? "These widgets are" : "'" + name + "' is") + " used in the graph", false, () -> {
        }));
        for (WidgetVariables.Usage usage : usages.subList(0, Math.min(SHOWN, usages.size()))) {
            entries.add(ContextMenus.Entry.of("Show " + title(usage.node()),
                    () -> GraphPanel.show(context, view, usage.graph(), usage.node().id())));
        }
        entries.add(ContextMenus.Entry.separator());
        entries.add(ContextMenus.Entry.of(usages.size() == 1 ? "Delete with Its Node" : "Delete with " + usages.size() + " Nodes",
                () -> session.transaction("Delete " + name, () -> {
                    for (WidgetVariables.Usage usage : usages) {
                        if (!session.apply(GraphEdits.removeNode(session.document().root(), usage.graph(),
                                usage.node().id()))) return false;
                    }
                    return UiEdits.deleteSelected(session);
                })));
        entries.add(ContextMenus.Entry.of(nodes.size() > 1 ? "Delete Only the Widgets" : "Delete Only the Widget", () -> UiEdits.deleteSelected(session)));
        entries.add(ContextMenus.Entry.of("Cancel", () -> {
        }));
        return entries;
    }

    /**
     * Подпись ноды виджета не зависит от контракта, поэтому документ для неё разбирать не нужно.
     */
    static String title(GraphDefinition.Node node) {
        return NodeCatalog.titleOf(dev.sixik.unigui.xaml.component.Contract.empty(), node.type(), node.attributes());
    }
}
