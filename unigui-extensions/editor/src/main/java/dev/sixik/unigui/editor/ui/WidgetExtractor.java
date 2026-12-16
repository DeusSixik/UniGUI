package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.Justify;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.WindowWidget;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.component.WidgetExtraction;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.project.Project;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Extract to Widget: спрашивает имя и выносит выбранный виджет в отдельный компонент проекта. Если виджет держат граф
 * или анимация документа, вместо вопроса показывает, что именно мешает.
 */
final class WidgetExtractor {
    private static final float WIDTH = 300.0f;
    private static final float HEIGHT = 112.0f;
    /**
     * Больше причин меню не показывает.
     */
    private static final int SHOWN = 8;

    private WidgetExtractor() {
    }

    /**
     * @param context контекст редактора
     * @param session сессия
     * @return {@code true}, если открыт проект и выбран один виджет, который можно переносить
     */
    static boolean available(EditorContext context, EditorSession session) {
        return context.service(Project.class).isPresent() && selected(session).isPresent();
    }

    private static Optional<UiNode> selected(EditorSession session) {
        List<UiNode> nodes = UiEdits.movable(session);
        return nodes.size() == 1 ? Optional.of(nodes.get(0)) : Optional.empty();
    }

    /**
     * @param context контекст редактора
     * @param view    общий вид графа: через него открывается нода, которая мешает
     * @param session сессия
     */
    static void request(EditorContext context, ComponentView view, EditorSession session) {
        Project project = context.service(Project.class).orElse(null);
        WidgetExtraction extraction = selected(session).flatMap(node -> WidgetExtraction.of(session, node)).orElse(null);
        if (project == null || extraction == null) return;
        OverlayLayer overlay = context.require(OverlayLayer.class);
        if (extraction.obstacles().isEmpty()) {
            new Dialog(context, extraction, project).open();
            return;
        }
        RectView window = overlay.layoutBounds();
        ContextMenus.open(context, window.x() + window.width() * 0.4f, window.y() + window.height() * 0.3f,
                obstacles(context, view, extraction));
    }

    /**
     * Что мешает: у ноды графа есть переход к ней.
     */
    static List<ContextMenus.Entry> obstacles(EditorContext context, ComponentView view, WidgetExtraction extraction) {
        List<ContextMenus.Entry> entries = new ArrayList<>();
        entries.add(ContextMenus.Entry.of("This widget cannot be extracted", false, () -> {
        }));
        entries.add(ContextMenus.Entry.separator());
        List<WidgetExtraction.Obstacle> obstacles = extraction.obstacles();
        for (WidgetExtraction.Obstacle obstacle : obstacles.subList(0, Math.min(SHOWN, obstacles.size()))) {
            WidgetVariables.Usage usage = obstacle.usage();
            entries.add(usage == null ? ContextMenus.Entry.of(obstacle.reason(), false, () -> {
            })
                    : ContextMenus.Entry.of("Show " + WidgetDeletion.title(usage.node()),
                    () -> GraphPanel.show(context, view, usage.graph(), usage.node().id())));
        }
        if (obstacles.size() > SHOWN) {
            entries.add(ContextMenus.Entry.of("and " + (obstacles.size() - SHOWN) + " more", false, () -> {
            }));
        }
        return entries;
    }

    /**
     * Вопрос об имени нового виджета.
     */
    private static final class Dialog extends LinearBox {
        private final EditorContext context;
        private final WidgetExtraction extraction;
        private final Project project;
        private final FlatField name;
        private final Label problem = EditorStyles.caption("");
        private final ToolButton accept = new ToolButton(null, "Extract", ToolButton.Variant.SOLID);
        private final WindowWidget window;

        private Dialog(EditorContext context, WidgetExtraction extraction, Project project) {
            super(Orientation.VERTICAL);
            this.context = context;
            this.extraction = extraction;
            this.project = project;
            spacing(6.0f);
            layout(style -> style.sizePercent(100.0f, 100.0f));

            name = new FlatField(extraction.suggestedName(), next -> {
            }).boxed();
            name.id("extract.name");
            name.layout(style -> style.widthPercent(100.0f).flexGrow(0.0f).flexShrink(0.0f));
            name.onTextChanged(event -> check());
            name.on(KeyPressedEvent.TYPE, event -> {
                if (event.keyCode() == KeyCodes.ENTER || event.keyCode() == KeyCodes.KEYPAD_ENTER) extract();
                if (event.keyCode() == KeyCodes.ESCAPE) close();
            });
            problem.id("extract.problem");
            problem.color(EditorStyles.ERROR_RED);
            problem.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f));

            HBox buttons = new HBox();
            buttons.spacing(6.0f);
            buttons.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).alignItems(Align.CENTER)
                    .justifyContent(Justify.END));
            ToolButton cancel = new ToolButton(null, "Cancel", ToolButton.Variant.GHOST);
            cancel.id("extract.cancel");
            cancel.onClick(click -> close());
            accept.id("extract.accept");
            accept.onClick(click -> extract());
            buttons.addChild(cancel);
            buttons.addChild(accept);

            addChild(EditorStyles.label("Name of the new widget"));
            addChild(name);
            addChild(problem);
            addChild(buttons);
            applyQueuedMutations();

            window = new WindowWidget("Extract to Widget", this).dockable(false).fixedModal(true).resizable(false)
                    .closeButtonVisible(false);
            window.id("extract");
            window.layout(style -> style.size(WIDTH, HEIGHT));
            window.background().set(EditorStyles.BG_WINDOW);
        }

        private void open() {
            OverlayLayer overlay = context.require(OverlayLayer.class);
            overlay.addOverlay(window);
            overlay.applyQueuedMutations();
            window.openModal();
            name.beginEdit();
            name.selectAll();
            center();
        }

        @Override
        public void tick(FrameContext frame) {
            super.tick(frame);
            if (window.opened()) center();
        }

        private void center() {
            RectView area = context.require(OverlayLayer.class).layoutBounds();
            window.position(Math.max(0.0f, (area.width() - WIDTH) * 0.5f), Math.max(0.0f, (area.height() - HEIGHT) * 0.4f));
        }

        private void check() {
            String reason = extraction.checkName(name.text().trim());
            problem.text(reason);
            accept.enabled(reason.isEmpty());
        }

        private void extract() {
            String reason = extraction.extract(project, name.text().trim());
            if (reason.isEmpty()) close();
            else problem.text(reason);
        }

        private void close() {
            window.close();
            context.require(OverlayLayer.class).removeOverlay(window);
        }
    }
}
