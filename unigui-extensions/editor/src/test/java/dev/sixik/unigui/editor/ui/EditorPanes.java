package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.docking.DockPane;

/** Панели в тестах: нужная панель может не входить в текущий режим, тогда она открывается, как из меню Window. */
final class EditorPanes {
    private EditorPanes() {
    }

    static DockPane pane(DocumentEditor editor, String id) {
        if (!editor.shell().isOpen(id)) editor.shell().openPanel(id);
        DockPane pane = editor.shell().dock().findPane(id);
        if (id.equals(UiEditor.CONTENT)) layout(pane.content());
        return pane;
    }

    /** Ячейки Content Browser появляются при раскладке: без неё в тесте справа было бы пусто. */
    private static void layout(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (widget instanceof VirtualListView list) {
            list.measure(new LayoutContext(600.0f, 600.0f));
            list.arrange(new MutableRect(0.0f, 0.0f, 600.0f, 600.0f));
            return;
        }
        for (Widget child : widget.children()) layout(child);
    }
}
