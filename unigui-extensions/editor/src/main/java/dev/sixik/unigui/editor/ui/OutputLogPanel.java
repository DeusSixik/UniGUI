package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.EditorPanel;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.logic.GraphSource;

import java.util.*;

/**
 * Output Log: журнал {@link OutputLog} с поиском и фильтром по видам. Текст журнала ({@link LogView}) выделяется и
 * копируется; двойной щелчок по ошибке открывает её ноду.
 */
final class OutputLogPanel implements EditorPanel {
    /**
     * Идентификатор панели в каркасе.
     */
    static final String ID = "log";

    private final ComponentView componentView;
    private final OutputLog log;
    private final TextField search = EditorStyles.searchField();
    private final Label empty = EditorStyles.caption("");
    private final Set<OutputLog.Kind> shownKinds = EnumSet.allOf(OutputLog.Kind.class);
    private List<OutputLog.Line> lines = List.of();
    private EditorContext context;
    private final LogView view = new LogView(this::show);
    private boolean stale;

    OutputLogPanel(ComponentView componentView) {
        this.componentView = componentView;
        this.log = componentView.log();
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Output Log";
    }

    @Override
    public UiIcon icon() {
        return EditorIcons.CODE;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.BOTTOM;
    }

    @Override
    public Widget create(EditorContext editorContext) {
        context = editorContext;
        VBox root = new VBox();
        root.layout(style -> style.sizePercent(100.0f, 100.0f));
        view.id("log.lines");
        view.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f).height(10.0f).minHeight(0.0f)
                .margin(4.0f, 0.0f, 2.0f, 2.0f));
        empty.id("log.empty");
        empty.layout(style -> style.flexShrink(0.0f).margin(8.0f, 2.0f));
        root.addChild(toolbar());
        root.addChild(empty);
        root.addChild(view);
        root.addChild(new Refresher());
        root.applyQueuedMutations();
        log.subscribe(() -> {
            stale = true;
            root.invalidate(dev.sixik.unigui.api.core.InvalidationFlags.VISUAL);
        });
        view.on(dev.sixik.unigui.api.event.PointerPressedEvent.TYPE, event -> {
            if (event.button() != dev.sixik.unigui.api.input.PointerButton.SECONDARY) return;
            ContextMenus.open(context, event.rootX(), event.rootY(), menu(view.lineUnder(event.rootX(), event.rootY())));
            event.cancel();
        });
        refresh();
        return root;
    }

    private Widget toolbar() {
        HBox bar = new HBox();
        bar.spacing(3.0f);
        bar.layout(style -> style.widthPercent(100.0f).height(25.0f).flexShrink(0.0f).padding(4.0f, 3.0f)
                .alignItems(Align.CENTER));
        search.id("log.search");
        search.placeholder("Search Log");
        search.layout(style -> style.width(170.0f).flexGrow(0.0f).flexShrink(1.0f).minWidth(0.0f));
        search.onTextChanged(event -> refresh());
        bar.addChild(search);
        for (OutputLog.Kind kind : List.of(OutputLog.Kind.PRINT, OutputLog.Kind.EVENT, OutputLog.Kind.ERROR)) {
            ToolButton filter = new ToolButton(null, kind == OutputLog.Kind.PRINT ? "Print" : kind.title() + "s",
                    ToolButton.Variant.GHOST);
            filter.id("log.filter." + kind.title());
            filter.active(true);
            filter.onClick(click -> {
                boolean shown = !shownKinds.remove(kind);
                if (shown) shownKinds.add(kind);
                filter.active(shown);
                refresh();
            });
            bar.addChild(filter);
        }
        HBox gap = new HBox();
        gap.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f));
        bar.addChild(gap);
        ToolButton clear = new ToolButton(EditorIcons.CLEAR, "Clear Log");
        clear.id("log.clear");
        clear.onClick(click -> log.clear());
        bar.addChild(clear);
        bar.applyQueuedMutations();
        return bar;
    }

    private List<ContextMenus.Entry> menu(OutputLog.Line line) {
        String selected = view.selectedText();
        return List.of(
                ContextMenus.Entry.of("Copy", "Ctrl+C", !selected.isEmpty(), () -> copy(selected)),
                ContextMenus.Entry.of("Copy All", !lines.isEmpty(), () -> copy(view.text())),
                ContextMenus.Entry.of("Show Node in Graph", line != null && !line.node().isEmpty(), () -> show(line)),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Clear", !log.lines().isEmpty(), log::clear));
    }

    /**
     * Отбирает строки и показывает их.
     */
    void refresh() {
        stale = false;
        String query = search.text().trim().toLowerCase(Locale.ROOT);
        List<OutputLog.Line> all = log.lines();
        List<OutputLog.Line> next = new ArrayList<>();
        for (OutputLog.Line line : all) {
            if (shownKinds.contains(line.kind()) && (query.isEmpty()
                    || line.plain().toLowerCase(Locale.ROOT).contains(query))) next.add(line);
        }
        lines = next;
        view.show(next);
        empty.text(all.isEmpty() ? "Press Play to see events, Print and errors" : "Nothing matches the filter");
        empty.visibility(lines.isEmpty() ? dev.sixik.unigui.api.widget.Visibility.VISIBLE
                : dev.sixik.unigui.api.widget.Visibility.COLLAPSED);
    }

    /**
     * Открывает ноду, на которой граф остановился, если она ещё есть в документе.
     */
    private void show(OutputLog.Line line) {
        if (line.node().isEmpty()) return;
        var session = UiEditor.sessionOf(context);
        if (session == null) return;
        UiNode root = session.document().root();
        if (dev.sixik.unigui.xaml.shader.ShaderGraphEdits.isShaderGraph(root)) {
            context.commands().run(DocumentModes.Mode.SHADER.command(), context);
            componentView.reveal(line.node());
            return;
        }
        for (String graph : GraphSource.names(root)) {
            for (UiContent item : GraphSource.items(root, graph)) {
                if (item instanceof UiNode node && node.attributeText("Id", "").equals(line.node())) {
                    GraphPanel.show(context, componentView, graph, line.node());
                    return;
                }
            }
        }
    }

    private void copy(String text) {
        var ui = context.require(OverlayLayer.class).uiContext();
        if (ui == null) return;
        ui.clipboard().setText(text);
        ui.focusManager().requestFocus(view); // меню забирало фокус: без него Ctrl+C дальше не работает
    }

    /**
     * @return журнал панели; нужно тестам
     */
    OutputLog log() {
        return log;
    }

    /**
     * @return показанные строки целиком; нужно тестам
     */
    List<String> shown() {
        return lines.stream().map(OutputLog.Line::plain).toList();
    }

    /**
     * Print в тике пишет много строк за кадр: список обновляется один раз, в начале кадра.
     */
    private final class Refresher extends WidgetBase {
        private Refresher() {
            layout(style -> style.size(0.0f, 0.0f).flexShrink(0.0f));
        }

        @Override
        public void tick(FrameContext frame) {
            super.tick(frame);
            if (stale) refresh();
        }
    }
}
