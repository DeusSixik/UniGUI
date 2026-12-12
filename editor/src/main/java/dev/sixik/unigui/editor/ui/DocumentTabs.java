package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.EditorDocument;
import dev.sixik.unigui.editor.EditorDocuments;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.xaml.component.WidgetRoot;

import java.util.ArrayList;
import java.util.List;

/**
 * Вкладки открытых документов над панелью инструментов. Точка перед именем отмечает несохранённые правки; закрытие
 * такого документа предлагает сохранить его, закрыть без сохранения или передумать.
 *
 * <p>Идентификаторы {@code tab.<документ>} и {@code tab.close.<документ>} стабильны для тестов.</p>
 */
final class DocumentTabs extends LinearBox {
    private static final float HEIGHT = 24.0f;

    private final EditorContext context;
    private final List<Tab> tabs = new ArrayList<>();

    DocumentTabs(EditorContext context) {
        super(Orientation.HORIZONTAL);
        this.context = context;
        spacing(2.0f);
        layout(style -> style.widthPercent(100.0f).height(HEIGHT).flexShrink(0.0f).padding(6.0f, 0.0f, 6.0f, 0.0f)
                .alignItems(Align.CENTER));
        context.events().on(EditorDocuments.Changed.class, event -> rebuild());
        context.events().on(EditorContext.DocumentChanged.class, event -> refresh());
        context.events().on(EditorContext.DocumentEdited.class, event -> refresh());
        rebuild();
    }

    /**
     * Закрывает документ; изменённый сначала предлагает сохранить.
     *
     * @param context  контекст редактора
     * @param document документ
     * @param x        место вопроса
     * @param y        место вопроса
     */
    static void close(EditorContext context, EditorDocument document, float x, float y) {
        List<ContextMenus.Entry> question = closeMenu(context, document);
        if (question.isEmpty()) context.documents().close(document);
        else ContextMenus.open(context, x, y, question);
    }

    /** @return варианты закрытия; пусто, если спрашивать не о чем */
    static List<ContextMenus.Entry> closeMenu(EditorContext context, EditorDocument document) {
        if (!document.dirty()) return List.of();
        return List.of(
                ContextMenus.Entry.of("Save and Close", document.canSave(), () -> {
                    if (document.save()) context.documents().close(document);
                }),
                ContextMenus.Entry.of("Close without Saving", () -> {
                    document.discard();
                    context.documents().close(document);
                }),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Cancel", () -> { }));
    }

    private void rebuild() {
        clearChildren();
        tabs.clear();
        visibility(context.documents().open().isEmpty() ? Visibility.COLLAPSED : Visibility.VISIBLE);
        for (EditorDocument document : context.documents().open()) {
            Tab tab = new Tab(document);
            tabs.add(tab);
            addChild(tab);
        }
        applyQueuedMutations();
    }

    private void refresh() {
        tabs.forEach(Tab::refresh);
    }

    private static dev.sixik.unigui.api.render.UiIcon iconOf(EditorDocument document) {
        if (!(document instanceof XamlEditorDocument xaml)) return EditorIcons.CONTRACT;
        var root = xaml.session().document().root();
        if (root.type().local().equals("Struct")) return EditorIcons.STRUCT;
        return WidgetRoot.isComponent(root) ? EditorIcons.GRAPH : EditorIcons.VIEWPORT;
    }

    private final class Tab extends LinearBox {
        private final EditorDocument document;
        private final ToolButton title;

        Tab(EditorDocument document) {
            super(Orientation.HORIZONTAL);
            this.document = document;
            layout(style -> style.height(HEIGHT - 3.0f).flexShrink(0.0f).alignItems(Align.CENTER));
            title = new ToolButton(iconOf(document), document.title(), ToolButton.Variant.GHOST);
            title.id("tab." + document.id());
            title.onClick(click -> context.document(document));
            title.on(PointerPressedEvent.TYPE, event -> {
                if (event.button() != PointerButton.MIDDLE) return;
                requestClose();
                event.cancel();
            });
            ToolButton close = new ToolButton(EditorIcons.CLOSE, "Close");
            close.id("tab.close." + document.id());
            close.iconColor(EditorStyles.TEXT_MUTED);
            close.onClick(click -> requestClose());
            addChild(title);
            addChild(close);
            applyQueuedMutations();
            refresh();
        }

        private void requestClose() {
            RectView bounds = layoutBounds();
            DocumentTabs.close(context, document, bounds.x(), bounds.y() + bounds.height() + 2.0f);
        }

        private void refresh() {
            String label = (document.dirty() ? "• " : "") + document.title();
            if (!label.equals(title.text())) title.text(label);
            title.icon(iconOf(document)).active(context.document().orElse(null) == document);
        }

        @Override
        public void tick(FrameContext frame) {
            super.tick(frame);
            refresh(); // «Сохранить всё» меняет и те документы, что не открыты сейчас
        }
    }
}
