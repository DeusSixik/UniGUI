package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.graph.*;
import dev.sixik.unigui.widgets.graph.node.*;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.component.Renames;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.SessionChange;
import dev.sixik.unigui.xaml.edit.ValueEditing;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.*;
import dev.sixik.unigui.xaml.preview.ComponentPreview;

import java.util.*;

/**
 * Граф поведения компонента ({@code Component.Graph}) в виде полотна нод.
 *
 * <p>Документ остаётся единственным источником истины. Полотно — его отражение: любое жесты (перетащить ноду,
 * протянуть или убрать провод, изменить значение пина, удалить выбранное) превращаются в правки {@link GraphEdits} с
 * историей отмены, а отмена, повтор и правки текста перестраивают полотно по документу. Встроенные история, палитра и
 * клавиши копирования полотна отключены, чтобы они не расходились с документом. Правка, которую граф не принимает
 * (несовместимые типы, второй провод в вход данных…), откатывается вместе с жестом, а причина показывается под
 * полотном; провод, который не пройдёт проверку, не удаётся даже протянуть.</p>
 *
 * <p>Управление и вид повторяют редактор Blueprint ({@link NodeGraphControls#UNREAL}): рамка левой кнопкой, панорама
 * правой, палитра и меню по правому клику, ноды потока и вычислений, компактные операторы. Идентификатор полотна для
 * тестов и автоматизации — {@code graph.view}.</p>
 */
final class GraphPanel extends SessionPanel {
    /**
     * Идентификатор панели в каркасе.
     */
    static final String ID = "graph";

    private static final int ERROR_LEVEL = 2;
    private static final int PALETTE_ROWS = 14;
    private static final String FLOW = "flow";
    /**
     * Типы данных графа: пины и провода окрашиваются одинаково, цвет совпадает с записями контракта.
     */
    private static final List<String> DATA_TYPES = List.of("bool", "int", "long", "float", "double", "string", "color", "widget");
    private static final String NO_RUNS = "No runs yet";
    /**
     * Рамки-комментарии в Blueprint по умолчанию серые: они не спорят с цветами нод.
     */
    private static final int COMMENT_COLOR = 0xFFB4B4B4;
    private final NodeGraph graph = new DocumentGraph();
    private final HBox path = new HBox();
    private final Label pathName = new Label("");
    /**
     * Записи каталога по идентификаторам типов во встроенной палитре полотна.
     */
    private final Map<String, NodeCatalog.Entry> typeEntries = new LinkedHashMap<>();
    /**
     * Запись, по которой палитра только что создала ноду; к событию добавления она превращается в правку.
     */
    private final Map<String, NodeCatalog.Entry> spawned = new LinkedHashMap<>();
    private final Label problem = new Label("");
    private final Label debugStatus = new Label(NO_RUNS);
    private final ComponentView componentView;
    private final dev.sixik.unigui.widgets.display.CanvasWidget probe = new dev.sixik.unigui.widgets.display.CanvasWidget();
    /**
     * Показанный граф: имя функции или пустая строка для графа событий.
     */
    private String graphName = GraphSource.EVENTS;
    private dev.sixik.unigui.xaml.logic.GraphTrace.Run shownRun;
    private int stepIndex = -1;
    private boolean syncing;
    private boolean applying;
    /**
     * Причина последней отклонённой правки: переживает перестройку полотна, которая откатывает жест.
     */
    private String rejection = "";
    private boolean showingPause;
    private boolean framePending = true;
    private boolean framedOnce;

    GraphPanel(ComponentView componentView) {
        this.componentView = componentView;
    }

    private static boolean typing(Widget target) {
        return target instanceof dev.sixik.unigui.widgets.interaction.TextInput
                || target instanceof dev.sixik.unigui.widgets.interaction.TextArea
                || target instanceof dev.sixik.unigui.widgets.interaction.NumberField;
    }

    /**
     * Вид ноды Blueprint: почти чёрное просвечивающее тело, шапка растворяется вправо, пины внутри ноды.
     */
    private static NodeStyle nodeStyle() {
        return new NodeStyle()
                .bodyColor(0xE80E0F10)
                .cornerRadius(7.0f)
                .headerHeight(22.0f)
                .headerFade(true)
                .rowHeight(20.0f)
                .padding(7.0f)
                .pinInset(11.0f)
                .minWidth(110.0f);
    }

    /**
     * Открывает граф и показывает в нём ноду.
     *
     * @param context контекст редактора
     * @param view    общий вид: панель графа может быть ещё не построена
     * @param nodeId  идентификатор ноды
     */
    static void show(dev.sixik.unigui.editor.EditorContext context, ComponentView view, String nodeId) {
        show(context, view, GraphSource.EVENTS, nodeId);
    }

    /**
     * Открывает граф событий или функции и показывает в нём ноду.
     *
     * @param context контекст редактора
     * @param view    общий вид
     * @param graph   имя функции или пустая строка
     * @param nodeId  идентификатор ноды
     */
    static void show(dev.sixik.unigui.editor.EditorContext context, ComponentView view, String graph, String nodeId) {
        context.commands().run(DocumentModes.Mode.GRAPH.command(), context);
        view.reveal(graph, nodeId);
    }

    /**
     * @return имя переменной или параметра, если нода его читает или пишет; иначе {@code null}
     */
    private static String variable(GraphDefinition.Node node) {
        return switch (node.type()) {
            case "Var.Get", "Var.Set", "Param.Get", "Param.Set" -> node.attributes().getOrDefault("Name", "None");
            case "Widget.Reference" -> node.attributes().getOrDefault("Target", "None");
            default -> null;
        };
    }

    /**
     * @return знак, который Blueprint рисует вместо шапки ({@code GraphNode.sign}); {@code null} у обычных нод
     */
    private static String sign(String type) {
        return dev.sixik.unigui.xaml.logic.node.NodeRegistry.find(
                dev.sixik.unigui.xaml.logic.node.BlueprintNodes.class, type).map(dev.sixik.unigui.xaml.logic.node.NodeType::sign).filter(sign -> !sign.isEmpty()).orElse(null);
    }

    /**
     * Значение свойства подписано его именем: «Text», «Visibility», а не общим «Value».
     */
    private static String pinLabel(GraphDefinition.Node node, String pin) {
        boolean member = (node.type().equals("Widget.Get") || node.type().equals("Widget.Set")) && pin.equals("value");
        return pinName(member ? node.attributes().getOrDefault("Property", pin) : pin);
    }

    // ------------------------------------------------------------------ отладка

    /**
     * Имя пина как в Blueprint: {@code itemCount} показывается как «Item Count».
     */
    static String pinName(String id) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < id.length(); i++) {
            char at = id.charAt(i);
            boolean word = i > 0 && Character.isUpperCase(at) && Character.isLowerCase(id.charAt(i - 1));
            if (at == '_' || word) text.append(' ');
            if (at != '_') text.append(i == 0 || id.charAt(i - 1) == '_' ? Character.toUpperCase(at) : at);
        }
        return text.toString();
    }

    /**
     * Смешивает цвет с другим: {@code share} — доля первого.
     */
    private static int mix(int color, int other, float share, int alpha) {
        int mixed = alpha << 24;
        for (int shift = 0; shift <= 16; shift += 8) {
            float part = ((color >> shift) & 0xFF) * share + ((other >> shift) & 0xFF) * (1.0f - share);
            mixed |= Math.round(part) << shift;
        }
        return mixed;
    }

    /**
     * Список, структуру и ссылку на виджет текстом не записать: у таких пинов есть только провод.
     */
    private static boolean textual(String type) {
        return TypeIcons.Parts.of(type).kind().isEmpty() && !type.startsWith("struct:")
                && !dev.sixik.unigui.xaml.component.WidgetMembers.isReference(type) && !type.equals("object");
    }

    /**
     * Значение из известного набора выбирается списком; незаписанное показано пустой строкой, а не первым значением.
     */
    private static dev.sixik.unigui.widgets.graph.node.ValueEditor optionEditor(List<String> options, String text) {
        List<String> items = new ArrayList<>(options);
        String current = text == null ? "" : text;
        if (!items.contains(current)) items.add(0, current);
        return ValueEditors.choice(items, items.indexOf(current));
    }

    /**
     * Цвета шапок Blueprint: события красные, вычисления зелёные, управление потоком серое, вызовы синие.
     */
    private static int colorOf(String type) {
        int declared = dev.sixik.unigui.xaml.logic.node.NodeRegistry.find(
                        dev.sixik.unigui.xaml.logic.node.BlueprintNodes.class, type)
                .map(dev.sixik.unigui.xaml.logic.node.NodeType::color).orElse(0);
        if (declared != 0) return declared;
        String group = type.contains(".") ? type.substring(0, type.indexOf('.')) : type;
        return switch (group) {
            case "Event" -> type.equals("Event.Call") ? 0xFF2C6A94 : 0xFF961212;
            case "Flow" -> 0xFF7A7A7A;
            case "Math", "Logic", "Text", "Value", "List", "Set", "Map" -> 0xFF4F8545;
            case "Struct" -> 0xFF17498C;
            case "Function" -> type.equals("Function.Call") ? 0xFF2C6A94 : 0xFF6A3B93;
            default -> 0xFF2C6A94;
        };
    }

    /**
     * Идентификатор типа в палитре без точек: из него NodeGraph строит идентификаторы нод, а точка разделяет ноду и пин.
     */
    private static String typeKey(NodeCatalog.Entry entry) {
        StringBuilder key = new StringBuilder(entry.type().replace('.', '_'));
        for (String value : entry.attributes().values()) {
            if (key.length() > 0 && !value.isEmpty()) key.append('_').append(value.replaceAll("[^A-Za-z0-9_]", "_"));
        }
        return key.toString();
    }

    private static String endpoint(NodeGraphPortRef ref) {
        return ref.itemId() + "." + ref.portId();
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Graph";
    }

    @Override
    public dev.sixik.unigui.api.render.UiIcon icon() {
        return dev.sixik.unigui.editor.style.EditorIcons.GRAPH;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.CENTER;
    }

    @Override
    protected Widget build(EditorContext editorContext) {
        VBox root = new VBox();
        root.layout(style -> style.sizePercent(100.0f, 100.0f));
        // Настройки игрока сохраняют вид полотна, который панель держит у себя до ухода с документа.
        editorContext.events().on(EditorState.Collecting.class, event -> {
            if (UiEditor.sessionOf(editorContext) == null) return;
            rememberCamera(documentView());
            documentView().graph = graphName;
        });

        graph.id("graph.view");
        styleCanvas();
        graph.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).heightPercent(100.0f));
        // Документ — источник истины: собственная история, палитра и копирование полотна с ним разошлись бы.
        graph.keyboardEditingEnabled(false);
        // Палитра нод — встроенная, как в Unreal: правая кнопка по пустому месту или протягивание провода в пустоту.
        // Созданная ею нода превращается в правку документа по событию добавления.
        graph.nodePaletteEnabled(true);
        graph.onItemAdded(event -> {
            if (!syncing) added(event.itemId());
        });
        graph.snapToGrid(true);
        graph.controls(NodeGraphControls.UNREAL);
        graph.focusable(true);
        graph.connectionPolicy(this::policy);
        graph.onConnectionCreated(event -> {
            if (!syncing) connected(event.from(), event.to());
        });
        graph.onConnectionRemoved(event -> {
            if (!syncing) disconnected(event.from(), event.to());
        });
        graph.onItemRemoved(event -> {
            if (!syncing) removed(event.itemId());
        });
        graph.onItemMoveEnded(event -> {
            if (!syncing) moved();
        });
        graph.onValueChanged(event -> {
            if (!syncing) valueChanged(event.itemId(), event.portId(), event.serialized());
        });
        graph.on(KeyPressedEvent.TYPE, event -> {
            // Клавиши от виджетов внутри нод тоже относятся к графу, кроме полей, где идёт ввод текста.
            if (event.phase() == dev.sixik.unigui.api.event.EventPhase.CAPTURE || typing(event.target())) return;
            if (event.keyCode() == KeyCodes.DELETE || event.keyCode() == KeyCodes.BACKSPACE) {
                deleteSelection();
                event.cancel();
            } else if (event.keyCode() == KeyCodes.F9) {
                toggleBreakpoints();
                event.cancel();
            } else if (shortcut(event)) {
                event.cancel();
            }
        });

        // Запись контракта с панели превращается в ноду: что именно создать, автор выбирает в меню у точки броска.
        dev.sixik.unigui.widgets.dnd.DropController.attach(graph).accepts(ContractPanel.PAYLOAD_TYPE + " " + DropActions.NODE_TYPE
                + " " + TypePicker.ACCEPTED).accepts(payload -> TypePicker.dragged(payload) == null
                || contract() != null && TypePicker.declares(payload, contract().library())).onDrop(event -> {
            var view = graph.viewport();
            float x = (event.rootX() - graph.layoutBounds().x() - view.x()) / view.zoom();
            float y = (event.rootY() - graph.layoutBounds().y() - view.y()) / view.zoom();
            String type = TypePicker.dragged(event.payload());
            List<ContextMenus.Entry> choices = type != null ? typeMenu(type, x, y)
                    : dropMenu(event.payload().matchesType(DropActions.NODE_TYPE)
                    ? widgetEntry(event.payload().data(UiNode.class))
                    : event.payload().data(ComponentView.Entry.class), x, y);
            if (choices.size() == 1) choices.get(0).action().run(); // выбирать не из чего: нода встаёт сразу
            else ContextMenus.open(context(), event.rootX(), event.rootY(), choices);
        });

        HBox body = new HBox();
        body.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f));
        body.addChild(graph);
        body.applyQueuedMutations();

        problem.color(EditorStyles.ERROR_RED);
        problem.layout(style -> style.flexShrink(0.0f).margin(6.0f, 2.0f));
        problem.visibility(dev.sixik.unigui.api.widget.Visibility.COLLAPSED);
        // Полотно получает размер только при отрисовке: подгонка вида под ноды откладывается до неё.
        probe.layout(style -> style.size(0.0f, 0.0f).flexShrink(0.0f));
        probe.onDraw(draw -> {
            frameOnce();
            revealNode();
            componentView.revealed(); // ноды, которой на полотне нет, ждать незачем
        });
        componentView.onReveal(this::revealNode);
        componentView.onGraph(() -> switchGraph(componentView.graph()));
        root.addChild(debugBar());
        root.addChild(pathBar());
        root.addChild(body);
        root.addChild(problem);
        root.addChild(probe);
        componentView.subscribe(this::refreshDebug);
        root.applyQueuedMutations();
        EditorStyles.apply(root);
        return root;
    }

    @Override
    protected void leaving(DocumentView previous) {
        // Пока полотно ни разу не показали, запоминать нечего: вид подберётся под ноды.
        rememberCamera(previous);
        previous.graph = graphName;
    }

    private void rememberCamera(DocumentView view) {
        if (framePending) return;
        var camera = graph.viewport();
        view.cameras.put(graphName, new DocumentView.GraphCamera(camera.x(), camera.y(), camera.zoom()));
    }

    // ------------------------------------------------------------------ вид полотна

    private void restoreCamera() {
        DocumentView.GraphCamera camera = documentView().cameras.get(graphName);
        framePending = camera == null;
        framedOnce = false;
        if (camera != null) graph.viewport(camera.x(), camera.y(), camera.zoom());
        probe.invalidate(dev.sixik.unigui.api.core.InvalidationFlags.VISUAL);
    }

    /**
     * Показывает другой граф документа; вид каждого графа запоминается отдельно.
     */
    private void switchGraph(String name) {
        if (graphName.equals(name) || session().isEmpty()) return;
        rememberCamera(documentView());
        graphName = name;
        rejection = "";
        clearSelection(); // в другом графе те же идентификаторы значат другие ноды
        rebuild();
        restoreCamera();
    }

    /**
     * Строка над полотном: какой граф открыт и как вернуться к графу событий.
     */
    private Widget pathBar() {
        path.spacing(2.0f);
        path.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).padding(4.0f, 2.0f)
                .alignItems(dev.sixik.unigui.api.layout.Align.CENTER));
        ToolButton events = new ToolButton(EditorIcons.GRAPH, "EventGraph", ToolButton.Variant.GHOST);
        events.id("graph.path.events");
        events.onClick(click -> componentView.graph(GraphSource.EVENTS));
        pathName.id("graph.path.name");
        pathName.color(EditorStyles.TEXT_BOLD);
        pathName.layout(style -> style.height(EditorStyles.ROW_HEIGHT));
        path.addChild(events);
        path.addChild(pathName);
        HBox spacer = new HBox();
        spacer.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).height(1.0f));
        ToolButton minimap = new ToolButton(EditorIcons.VIEWPORT, "Minimap");
        minimap.id("graph.path.minimap");
        minimap.onClick(click -> graph.minimapEnabled(!graph.minimapEnabled()));
        path.addChild(spacer);
        path.addChild(minimap);
        path.applyQueuedMutations();
        return path;
    }

    @Override
    protected void bound(EditorSession next) {
        rejection = "";
        graphName = documentView().graph;
        componentView.graph(graphName);
        clearSelection();
        rebuild();
        restoreCamera();
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case DOCUMENT_CHANGED -> {
                if (!applying) {
                    rejection = "";
                    rebuild();
                }
            }
            case REVERTED -> {
                rejection = "";
                rebuild();
            }
            default -> {
            }
        }
    }

    private Widget debugBar() {
        HBox bar = new HBox();
        bar.spacing(1.0f);
        bar.layout(style -> style.widthPercent(100.0f).height(26.0f).flexShrink(0.0f).padding(4.0f, 3.0f, 6.0f, 3.0f)
                .alignItems(dev.sixik.unigui.api.layout.Align.CENTER));
        ToolButton resume = new ToolButton(EditorIcons.PLAY, "Continue", ToolButton.Variant.GHOST);
        resume.iconColor(EditorStyles.PLAY_GREEN);
        resume.id("graph.debug.continue");
        resume.onClick(click -> debugger().ifPresent(GraphDebugger::resume));
        ToolButton stepNode = new ToolButton(EditorIcons.STEP, "Step node", ToolButton.Variant.GHOST);
        stepNode.id("graph.debug.stepnode");
        stepNode.onClick(click -> debugger().ifPresent(GraphDebugger::step));
        ToolButton breakpoint = new ToolButton(EditorIcons.BREAKPOINT, "Breakpoint", ToolButton.Variant.GHOST);
        breakpoint.iconColor(EditorStyles.ERROR_RED);
        breakpoint.id("graph.debug.break");
        breakpoint.onClick(click -> toggleBreakpoints());
        ToolButton previous = new ToolButton(EditorIcons.STEP_BACK, "Previous step");
        previous.id("graph.debug.prev");
        previous.onClick(click -> step(-1));
        ToolButton next = new ToolButton(EditorIcons.STEP, "Next step");
        next.id("graph.debug.next");
        next.onClick(click -> step(1));
        ToolButton clear = new ToolButton(EditorIcons.CLEAR, "Clear runs");
        clear.id("graph.debug.clear");
        clear.onClick(click -> componentView.active().ifPresent(preview -> preview.trace().clear()));
        debugStatus.color(EditorStyles.TEXT_MUTED);
        debugStatus.textAlignment(dev.sixik.unigui.api.layout.Alignment.END);
        debugStatus.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f)
                .height(EditorStyles.ROW_HEIGHT));
        bar.addChild(resume);
        bar.addChild(stepNode);
        bar.addChild(breakpoint);
        bar.addChild(EditorChrome.divider());
        bar.addChild(previous);
        bar.addChild(next);
        bar.addChild(clear);
        bar.addChild(debugStatus);
        bar.applyQueuedMutations();
        refreshDebug();
        return bar;
    }

    private dev.sixik.unigui.xaml.logic.GraphTrace.Run lastRun() {
        return componentView.active().map(preview -> preview.trace().last()).orElse(null);
    }

    private java.util.Optional<GraphDebugger> debugger() {
        return componentView.preview().map(ComponentPreview::debugger);
    }

    /**
     * Ставит или снимает точку останова на выбранных нодах (клавиша F9 делает то же).
     */
    void toggleBreakpoints() {
        GraphDebugger debugger = debugger().orElse(null);
        if (debugger == null) return;
        if (!graphName.isEmpty()) {
            showProblem("A function runs in one step: put the breakpoint on the node that calls it");
            return;
        }
        for (String id : graph.selectedItemIds()) debugger.toggle(id);
    }

    // ------------------------------------------------------------------ документ → полотно

    /**
     * Отмечает на полотне ноды с точками останова; рамка предупреждения не трогает ноды с ошибками.
     */
    private void markBreakpoints(GraphDebugger debugger) {
        if (!graphName.isEmpty()) return;
        for (NodeGraphItem item : graph.items()) {
            if (item.issueLevel() >= ERROR_LEVEL) continue;
            boolean marked = debugger != null && debugger.isBreakpoint(item.id());
            item.issues(marked ? 1 : 0, marked ? List.of("Breakpoint") : List.of());
        }
    }

    /**
     * Показывает остановку запуска, а без неё — итог последнего запуска. Остановка выделяет ноду, перед которой
     * запуск стоит; новый запуск сбрасывает шаги; ошибка сразу выделяет ноду, на которой запуск упал.
     */
    private void refreshDebug() {
        GraphDebugger debugger = debugger().orElse(null);
        markBreakpoints(debugger);
        if (debugger != null) {
            var pause = debugger.paused();
            if (pause.isPresent()) {
                showingPause = true;
                debugStatus.text("Paused before " + pause.get().type() + " " + pause.get().nodeId()
                        + ". Continue or Step node");
                selectStep(pause.get().nodeId());
                return;
            }
        }
        boolean leavingPause = showingPause;
        showingPause = false;
        var run = lastRun();
        if (run == shownRun && !leavingPause) return;
        shownRun = run;
        stepIndex = -1;
        if (run == null) {
            debugStatus.text(NO_RUNS);
            return;
        }
        String summary = "Run from " + run.entry() + ": " + run.steps().size() + " steps";
        if (!run.error().isEmpty()) {
            debugStatus.text(summary + ", FAILED at " + run.failedNode() + ": " + run.error());
            selectStep(run.failedNode());
        } else {
            debugStatus.text(summary + ". Use Step to walk through it");
        }
    }

    /**
     * Переходит на шаг записи вперёд или назад и выделяет его ноду на полотне.
     */
    private void step(int delta) {
        var run = lastRun();
        if (run == null || run.steps().isEmpty()) return;
        int index = Math.max(0, Math.min(run.steps().size() - 1, stepIndex + delta));
        stepIndex = index;
        var step = run.steps().get(index);
        selectStep(step.nodeId());
        StringBuilder text = new StringBuilder().append(index + 1).append('/').append(run.steps().size()).append(' ')
                .append(step.type()).append(' ').append(step.nodeId());
        if (step.pure()) text.append(" (value)");
        if (!step.outputs().isEmpty()) text.append(" -> ").append(step.outputs());
        if (!step.continuations().isEmpty()) text.append(" then ").append(step.continuations());
        debugStatus.text(text.toString());
    }

    /**
     * Запуск записывает ноды графа событий: на полотне функции выделять нечего.
     */
    private void selectStep(String nodeId) {
        if (graphName.isEmpty() && graph.item(nodeId) != null) graph.selectItem(nodeId);
    }

    /**
     * @return текст строки отладки; нужен тестам
     */
    String debugText() {
        return debugStatus.text();
    }

    /**
     * Цвета полотна редактора Blueprint: тёмный стол, чёрные линейки через восемь клеток, оранжевое выделение.
     */
    private void styleCanvas() {
        graph.gridSize(16.0f);
        graph.majorGridEvery(8);
        graph.zoomRange(0.1f, 2.0f);
        graph.backgroundColor().set(MutableColor.rgba255(31, 31, 31, 255));
        graph.gridColor().set(MutableColor.rgba255(41, 41, 41, 255));
        graph.majorGridColor().set(MutableColor.rgba255(14, 14, 14, 255));
        graph.itemBorderColor().set(MutableColor.rgba255(0, 0, 0, 200));
        graph.hoveredItemBorderColor().set(MutableColor.rgba255(92, 92, 92, 255));
        graph.selectedItemBorderColor().set(MutableColor.rgba255(241, 163, 10, 255));
        graph.hoveredPortColor().set(EditorStyles.TEXT_BOLD);
        graph.connectionColor().set(MutableColor.rgba255(230, 231, 235, 255));
        graph.selectedConnectionColor().set(MutableColor.rgba255(241, 163, 10, 255));
        graph.connectionPreviewColor().set(MutableColor.rgba255(230, 231, 235, 255));
        graph.selectionBoxFillColor().set(MutableColor.rgba255(255, 255, 255, 16));
        graph.selectionBoxBorderColor().set(MutableColor.rgba255(255, 255, 255, 170));
        graph.minimapBackgroundColor().set(EditorStyles.BG_PANEL);
        graph.minimapBorderColor().set(EditorStyles.BORDER_SUBTLE);
        graph.minimapViewportColor().set(EditorStyles.TEXT_MUTED);
        graph.minimapEnabled(false);
        graph.minimapSize(120.0f, 76.0f);
        graph.portTypes().register(PortType.flow(FLOW, 0xFFFFFFFF).shape(PortShape.EXEC));
        graph.portTypes().register(PortType.data("any", EditorStyles.pinColor(null)).shape(PortShape.PIN));
        for (String type : DATA_TYPES) {
            graph.portTypes().register(PortType.data(type, EditorStyles.pinColor(type)).shape(PortShape.PIN));
        }
    }

    /**
     * Подгоняет вид под ноды один раз после того, как полотно получило размер.
     */
    private void frameOnce() {
        if (!framePending || graph.layoutBounds().width() <= 0.0f || graph.items().isEmpty()) return;
        // Размеры новых нод известны только после первой отрисовки, поэтому вид подгоняется дважды.
        framePending = !framedOnce;
        framedOnce = !framedOnce;
        graph.frameAll();
        if (framePending) probe.invalidate(dev.sixik.unigui.api.core.InvalidationFlags.VISUAL);
        keepActualSize();
    }

    /**
     * Показывает выбранное, а без выбора — весь граф (Home).
     */
    private void frame() {
        if (graph.selectedItemIds().isEmpty()) graph.frameAll();
        else graph.frameSelection();
        keepActualSize();
    }

    /**
     * Небольшой граф не раздувается на всё полотно: один к одному читается лучше всего.
     */
    private void keepActualSize() {
        var view = graph.viewport();
        if (view.zoom() > 1.0f) {
            var bounds = graph.layoutBounds();
            float scale = 1.0f / view.zoom();
            graph.viewport(bounds.width() * 0.5f - (bounds.width() * 0.5f - view.x()) * scale,
                    bounds.height() * 0.5f - (bounds.height() * 0.5f - view.y()) * scale, 1.0f);
        }
    }

    /**
     * Выделяет ноду, которую попросили показать, и ставит её в середину, как только известен размер полотна.
     */
    private void revealNode() {
        String id = componentView.revealing().orElse(null);
        NodeGraphItem item = id == null ? null : graph.item(id);
        NodeGraphRegion region = id == null || item != null ? null : graph.region(id);
        if (item == null && region == null) return;
        if (item != null) graph.selectItem(id);
        else graph.selectRegion(region);
        var bounds = graph.layoutBounds();
        if (bounds.width() <= 0.0f) return;
        framePending = false;
        float zoom = graph.viewport().zoom();
        float x = item != null ? item.x() + item.width() * 0.5f : region.x() + region.width() * 0.5f;
        float y = item != null ? item.y() + item.height() * 0.5f : region.y() + region.height() * 0.5f;
        graph.viewport(bounds.width() * 0.5f - x * zoom, bounds.height() * 0.4f - y * zoom, zoom);
    }

    private UiNode root() {
        return session().map(session -> session.document().root()).orElse(null);
    }

    /**
     * Граф есть у любого виджета; у экрана, в котором ещё нет нод, полотно просто пустое.
     */
    private boolean hasGraph() {
        UiNode root = root();
        return WidgetRoot.canHaveGraph(root);
    }

    /**
     * Контракт документа или {@code null}, если он сейчас не читается.
     */
    private Contract contract() {
        UiNode root = root();
        if (!hasGraph()) return null;
        try {
            return WidgetRoot.contract(root);
        } catch (XamlLoadException failure) {
            return null;
        }
    }

    private void rebuild() {
        UiNode root = root();
        Contract contract = contract();
        if (hasGraph() && contract == null) {
            // Документ временно не разбирается (правка текста, нет тела): прежнее полотно остаётся, ноды не пропадают.
            showProblem("The widget is not valid yet; fix it to edit the graph");
            return;
        }
        if (!graphName.isEmpty() && root != null && !GraphSource.names(root).contains(graphName)) {
            // Функцию удалили или переименовали: показывать больше нечего.
            graphName = GraphSource.EVENTS;
            framePending = true;
            componentView.graph(graphName);
        }
        pathName.text(graphName.isEmpty() ? "" : "› " + graphName);
        // Полотно строится заново, а выбранное должно пережить и отмену, и правку значения.
        List<String> selectedNodes = new ArrayList<>(graph.selectedItemIds());
        List<String> selectedComments = graph.selectedRegions().stream().map(NodeGraphRegion::id).toList();
        syncing = true;
        try {
            graph.clearItems();
            graph.clearRegions();
            typeEntries.clear();
            graph.nodeTypes().clear(); // встроенные reroute-ноды в документе не хранятся
            if (root == null || contract == null) {
                showProblem(root == null ? "" : "This document has no graph");
                return;
            }
            GraphDefinition definition = GraphEdits.read(root, graphName);
            List<String> errors = new ArrayList<>();
            registerTypes(contract, definition);
            for (GraphDefinition.Node node : definition.nodes()) {
                graph.addItem(item(contract, definition, node, errors));
            }
            for (GraphDefinition.Comment comment : definition.comments()) {
                graph.addRegion(comment.id(), comment.text(), comment.x(), comment.y(),
                        Math.max(NodeGraphRegion.MIN_WIDTH, comment.width()),
                        Math.max(NodeGraphRegion.MIN_HEIGHT, comment.height()));
                graph.region(comment.id()).color(COMMENT_COLOR);
            }
            int index = 0;
            for (GraphDefinition.Wire wire : definition.wires()) {
                NodeGraphPortRef from = new NodeGraphPortRef(wire.fromNode(), wire.fromPort());
                NodeGraphPortRef to = new NodeGraphPortRef(wire.toNode(), wire.toPort());
                if (graph.port(from) == null || graph.port(to) == null) continue; // нода с ошибкой пинов не имеет
                try {
                    graph.addConnection("w" + index++, from, to);
                } catch (IllegalArgumentException failure) {
                    errors.add("Wire " + wire.fromNode() + "." + wire.fromPort() + " -> " + wire.toNode() + "."
                            + wire.toPort() + ": " + failure.getMessage());
                }
            }
            showProblem(errors.isEmpty() ? rejection : errors.get(0));
            graph.history().clear();
            // Точки останова живут в отладчике редактора: у удалённых нод они пропадают, у остальных отмечаются.
            if (graphName.isEmpty()) debugger().ifPresent(debugger -> {
                java.util.Set<String> ids = new java.util.HashSet<>();
                for (GraphDefinition.Node node : definition.nodes()) ids.add(node.id());
                debugger.retain(ids);
            });
            markBreakpoints(debugger().orElse(null));
            for (String id : selectedNodes) if (graph.item(id) != null) graph.selectItem(graph.item(id), true);
            for (String id : selectedComments) if (graph.region(id) != null) graph.selectRegion(graph.region(id), true);
        } finally {
            syncing = false;
        }
    }

    private NodeGraphItem item(Contract contract, GraphDefinition definition, GraphDefinition.Node node,
                               List<String> errors) {
        String title = NodeCatalog.titleOf(contract, node.type(), node.attributes());
        GraphCompiler.Shape shape;
        try {
            shape = GraphCompiler.shape(contract, graphName, definition, node);
        } catch (XamlLoadException failure) {
            // Нода, которую нельзя разобрать, остаётся на полотне с причиной, чтобы её можно было увидеть и удалить.
            NodeGraphItem broken = NodeBuilder.node(node.id()).at(node.x(), node.y()).type(node.type())
                    .style(nodeStyle()).color(0xFF8E3434).header(title).build();
            broken.issues(ERROR_LEVEL, List.of(failure.getMessage()));
            errors.add(failure.getMessage());
            return broken;
        }
        for (GraphCompiler.Pin pin : shape.pins()) registerPin(pin);
        if (node.type().equals("Flow.Reroute") || node.type().equals("Value.Reroute")) {
            NodeGraphItem bend = dev.sixik.unigui.widgets.graph.node.RerouteModule.createKnot(node.id(),
                    node.type().equals("Flow.Reroute"));
            bend.position(node.x(), node.y());
            return bend;
        }
        String variable = variable(node);
        String sign = sign(node.type());
        boolean getter = variable != null && !node.type().endsWith(".Set");
        boolean setter = variable != null && node.type().endsWith(".Set");
        NodeStyle style = nodeStyle();
        NodeBuilder builder = NodeBuilder.node(node.id()).at(node.x(), node.y()).type(node.type()).style(style);
        if (getter) {
            // Чтение переменной — маленькая пилюля с именем, подкрашенная цветом типа.
            int tint = shape.pins().stream().filter(pin -> !pin.input() && !pin.flow()).findFirst()
                    .map(pin -> EditorStyles.pinColor(pin.type())).orElse(0xFF808080);
            style.cornerRadius(11.0f).minWidth(50.0f).rowHeight(22.0f).bodyColor(mix(tint, 0xFF101112, 0.20f, 0xF0));
        } else if (sign != null) {
            style.minWidth(60.0f);
            builder.module(new CompactTitleModule(sign, sign.length() > 1 ? 13.0f : 20.0f));
        } else {
            int color = setter ? shape.pins().stream().filter(pin -> pin.input() && !pin.flow()).findFirst()
                    .map(pin -> mix(EditorStyles.pinColor(pin.type()), 0xFF000000, 0.55f, 0xFF)).orElse(colorOf(node.type()))
                    : colorOf(node.type());
            builder.color(color).header(setter ? "SET" : title,
                    header -> header.collapsible(false).glyph(GraphIcons.of(node.type())));
        }

        for (String attribute : shape.attributes()) {
            if (variable != null) continue; // имя уже написано на ноде, меняется в её меню
            // Свойство названо в заголовке, а виджет приходит по проводу: полей у такой ноды нет, как в Blueprint.
            if (node.type().startsWith("Widget.") && !node.attributes().containsKey("Target")
                    && (attribute.equals("Target") || node.attributes().containsKey(attribute))) continue;
            if (shape.pins().stream().anyMatch(pin -> pin.input() && pin.id().equals(attribute))) continue;
            builder.widget("attr:" + attribute, attributeRow(contract, definition, node, attribute));
        }

        // Входы слева, выходы справа, пины потока первыми: пины одной строки делят её, как в Blueprint.
        List<GraphCompiler.Pin> inputs = new ArrayList<>();
        List<GraphCompiler.Pin> outputs = new ArrayList<>();
        for (GraphCompiler.Pin pin : shape.pins()) if (pin.flow()) (pin.input() ? inputs : outputs).add(pin);
        boolean oneExit = outputs.size() == 1;
        for (GraphCompiler.Pin pin : shape.pins()) if (!pin.flow()) (pin.input() ? inputs : outputs).add(pin);
        for (int i = 0; i < Math.max(inputs.size(), outputs.size()); i++) {
            GraphCompiler.Pin in = i < inputs.size() ? inputs.get(i) : null;
            GraphCompiler.Pin out = i < outputs.size() ? outputs.get(i) : null;
            String inLabel = in == null || in.flow() || sign != null ? "" : setter ? variable : pinLabel(node, in.id());
            String outLabel = out == null || out.flow() && oneExit || sign != null ? ""
                    : getter ? variable : setter && !out.flow() ? "" : pinLabel(node, out.id());
            PortRowModule row = PortRowModule.row(in == null ? null : in.id(), inLabel, in == null ? null : in.flow() ? FLOW : in.type(),
                    out == null ? null : out.id(), outLabel, out == null ? null : out.flow() ? FLOW : out.type());
            if (in != null && !in.flow() && textual(in.type())) {
                String value = node.attributes().getOrDefault(in.id(), NodeCatalog.initial(node.type(), in.id()).orElse(null));
                List<String> options = NodeCatalog.pinOptions(contract, graphName, definition, node, in.id());
                var asset = NodeCatalog.pinAsset(contract, graphName, definition, node, in.id());
                row.editor(asset.isPresent() ? new AssetValue(context(), asset.get(), value)
                        : options.isEmpty() ? pinEditor(in.type(), value) : optionEditor(options, value));
                row.stretchInline(false);
            }
            builder.module(row);
        }
        NodeGraphItem built = builder.build();
        for (var module : built.modules()) for (Widget child : module.widgets()) EditorStyles.apply(child);
        return built;
    }

    /**
     * Структуры, виджеты и списки появляются вместе с проектом, поэтому их пины окрашиваются по мере встречи.
     */
    private void registerPin(GraphCompiler.Pin pin) {
        if (pin.flow() || graph.portTypes().has(pin.type())) return;
        TypeIcons.Parts parts = TypeIcons.Parts.of(pin.type());
        PortType type = PortType.data(pin.type(), EditorStyles.pinColor(pin.type()));
        graph.portTypes().register(switch (parts.kind()) {
            case "list" -> type.shape(PortShape.GRID);
            case "set" -> type.shape(PortShape.BRACES);
            case "map" -> type.shape(PortShape.TABLE).accent(EditorStyles.pinColor(parts.element()));
            default -> type.shape(PortShape.PIN);
        });
    }

    /**
     * Редактор значения пина по его типу: флажок, целое, число, цвет или текст.
     */
    private dev.sixik.unigui.widgets.graph.node.ValueEditor pinEditor(String type, String text) {
        var asset = Assets.kindOf(type);
        if (asset.isPresent()) return new AssetValue(context(), asset.get(), text);
        try {
            return switch (type) {
                case "bool" -> ValueEditors.bool(text != null && Boolean.parseBoolean(text.trim()));
                case "int" -> ValueEditors.integer(text == null || text.isBlank() ? 0 : Integer.parseInt(text.trim()),
                        Integer.MIN_VALUE, Integer.MAX_VALUE);
                case "float", "double" ->
                        ValueEditors.number(text == null || text.isBlank() ? 0.0 : Double.parseDouble(text.trim()));
                case "color" -> {
                    if (text == null || text.isBlank()) yield ValueEditors.color(0xFFFFFFFF);
                    ValueEditing.ColorValue color = ValueEditing.ColorValue.parse(text);
                    yield ValueEditors.color((color.alpha() << 24) | (color.red() << 16) | (color.green() << 8) | color.blue());
                }
                default -> ValueEditors.text(text == null ? "" : text);
            };
        } catch (RuntimeException notTyped) {
            return ValueEditors.text(text == null ? "" : text); // привязка или запись, которую типовой редактор не читает
        }
    }

    /**
     * Атрибут с известным набором значений выбирается из списка, остальные вводятся текстом.
     */
    private Widget attributeRow(Contract contract, GraphDefinition definition, GraphDefinition.Node node, String attribute) {
        TypePicker.Scope types = switch (attribute) {
            case "Of" -> TypePicker.Scope.SINGLE;
            case "KeyType" -> TypePicker.Scope.KEY;
            case "ValueType" -> TypePicker.Scope.TEXTUAL;
            case "Struct" -> TypePicker.Scope.STRUCT;
            default -> null;
        };
        if (types != null) return attributeType(contract, node, attribute, types);
        List<String> options = NodeCatalog.attributeOptions(contract, graphName, definition, node, attribute,
                targets(), customEvents());
        return options.isEmpty() ? attributeField(node, attribute) : attributeChoice(node, attribute, options);
    }

    /**
     * Атрибут с типом: то же поле со значком, поиском и перетаскиванием, что у переменных.
     */
    private Widget attributeType(Contract contract, GraphDefinition.Node node, String attribute, TypePicker.Scope scope) {
        HBox row = new HBox();
        row.spacing(4.0f);
        Label name = new Label(switch (attribute) {
            case "Of" -> node.type().equals("Map.Make") ? "Value" : "Type";
            case "KeyType" -> "Key";
            case "ValueType" -> "Type";
            default -> attribute;
        });
        name.color(EditorStyles.TEXT_LABEL);
        name.layout(style -> style.height(EditorStyles.ROW_HEIGHT));
        String prefix = scope == TypePicker.Scope.STRUCT ? "struct:" : "";
        TypePicker picker = new TypePicker(context(), contract.library(), "graph.attr." + node.id() + "." + attribute,
                prefix + node.attributes().getOrDefault(attribute, prefix.isEmpty() ? "string" : ""), scope, chosen -> {
            if (!syncing) attributeChosen(node.id(), attribute, chosen.substring(prefix.length()));
        });
        picker.layout(style -> style.width(96.0f).flexGrow(0.0f).flexShrink(0.0f));
        row.addChild(name);
        row.addChild(picker);
        row.applyQueuedMutations();
        return row;
    }

    // ------------------------------------------------------------------ палитра

    private Widget attributeChoice(GraphDefinition.Node node, String attribute, List<String> options) {
        HBox row = new HBox();
        row.spacing(4.0f);
        Label name = new Label(attribute);
        name.color(EditorStyles.TEXT_LABEL);
        name.layout(style -> style.height(EditorStyles.ROW_HEIGHT));
        List<String> items = new ArrayList<>(options);
        String current = node.attributes().getOrDefault(attribute, "");
        // Значение, которого уже нет в списке, остаётся видимым: автор сам решает, чем его заменить.
        if (!current.isEmpty() && !items.contains(current)) items.add(0, current);
        dev.sixik.unigui.widgets.interaction.ComboBox combo = new dev.sixik.unigui.widgets.interaction.ComboBox();
        combo.id("graph.attr." + node.id() + "." + attribute);
        combo.items(items);
        combo.silentSelectedIndex(Math.max(0, items.indexOf(current)));
        combo.layout(style -> style.width(70.0f));
        combo.onSelectionChanged(event -> {
            int index = combo.selectedIndex();
            if (syncing || index < 0) return;
            attributeChosen(node.id(), attribute, items.get(index));
        });
        row.addChild(name);
        row.addChild(combo);
        row.applyQueuedMutations();
        return row;
    }

    private Widget attributeField(GraphDefinition.Node node, String attribute) {
        HBox row = new HBox();
        row.spacing(4.0f);
        Label name = new Label(attribute);
        name.color(EditorStyles.TEXT_LABEL);
        name.layout(style -> style.height(EditorStyles.ROW_HEIGHT));
        TextField field = new TextField(node.attributes().getOrDefault(attribute, ""));
        field.id("graph.attr." + node.id() + "." + attribute);
        field.layout(style -> style.width(70.0f));
        field.onTextChanged(event -> {
            if (!syncing) attributeChanged(node.id(), attribute, field.text());
        });
        row.addChild(name);
        row.addChild(field);
        row.applyQueuedMutations();
        return row;
    }

    /**
     * Наполняет встроенную палитру полотна записями каталога для текущего контракта.
     */
    private void registerTypes(Contract contract, GraphDefinition definition) {
        for (NodeCatalog.Entry entry : NodeCatalog.entries(contract, graphName, targets(), customEvents())) {
            String key = typeKey(entry);
            typeEntries.put(key, entry);
            graph.nodeTypes().register(NodeType.of(key, entry.title(), entry.category(), proposed -> {
                // Идентификатор, который предлагает полотно («Math_Add-1»), не годится: в документе нужны только
                // буквы, цифры и подчёркивания. Берём свободный идентификатор из документа.
                UiNode current = root();
                String itemId = current == null ? proposed.replace('-', '_') : GraphEdits.freshId(current, graphName, entry.type());
                NodeCatalog.Entry made = named(entry);
                spawned.put(itemId, made);
                GraphDefinition.Node node = new GraphDefinition.Node(itemId, made.type(), made.attributes(), 0, 0,
                        dev.sixik.unigui.xaml.SourceLocation.UNKNOWN);
                return item(contract, definition, node, new ArrayList<>());
            }));
        }
    }

    /**
     * Двух пользовательских событий с одним именем быть не может, поэтому новое сразу получает свободное.
     */
    private NodeCatalog.Entry named(NodeCatalog.Entry entry) {
        if (!entry.type().equals("Event.Custom")) return entry;
        return new NodeCatalog.Entry(entry.type(), entry.title(), entry.category(),
                Map.of("Name", freshEvent(entry.attributes().getOrDefault("Name", "CustomEvent"))));
    }

    /**
     * Именованные виджеты тела: цели для нод {@code Widget.*}.
     */
    private List<NodeCatalog.Target> targets() {
        return session().map(session -> WidgetVariables.targets(session.document().root(), session.schema()))
                .orElse(List.of());
    }

    /**
     * Пользовательские события, которые уже объявлены нодами графа событий.
     */
    private List<String> customEvents() {
        List<String> names = new ArrayList<>();
        for (GraphDefinition.Node node : GraphEdits.read(root()).nodes()) {
            if (node.type().equals("Event.Custom") && node.attributes().containsKey("Name")) {
                names.add(node.attributes().get("Name"));
            }
        }
        return names;
    }

    /**
     * Виджет из иерархии: безымянный получает имя, потому что граф обращается к виджетам по именам.
     */
    private ComponentView.Entry widgetEntry(UiNode node) {
        EditorSession session = session().orElseThrow();
        if (WidgetVariables.name(node).isEmpty()) {
            Renames.widget(session, node, WidgetVariables.freshName(session.document().root(), node));
        }
        return new ComponentView.Entry(ComponentView.WIDGET, WidgetVariables.name(node).orElse(""));
    }

    /**
     * Меню броска записи контракта на полотно.
     *
     * @param entry запись
     * @param x     положение ноды на полотне
     * @param y     положение ноды на полотне
     * @return пункты: Get и Set у значений и частых свойств виджета, On и Raise у событий
     */
    List<ContextMenus.Entry> dropMenu(ComponentView.Entry entry, float x, float y) {
        String name = entry.name();
        Map<String, String> named = Map.of("Name", name);
        return switch (entry.kind()) {
            case ComponentView.WIDGET -> targets().stream().filter(target -> target.name().equals(name))
                    .flatMap(target -> NodeCatalog.entries(target).stream())
                    .map(node -> spawnEntry(node.title(), node.type(), node.attributes(), x, y)).toList();
            case "Param" -> List.of(spawnEntry("Get " + name, "Param.Get", named, x, y),
                    spawnEntry("Set " + name, "Param.Set", named, x, y));
            case "Var" -> variableMenu(contract() == null ? null : contract().var(name).orElse(null), x, y);
            case ComponentView.LOCAL -> variableMenu(contract() == null ? null : contract().function(graphName)
                    .flatMap(function -> function.local(name)).orElse(null), x, y);
            case ComponentView.ANIMATION -> NodeCatalog.animation(name, graphName.isEmpty()).stream()
                    .map(node -> spawnEntry(node.title(), node.type(), node.attributes(), x, y)).toList();
            case ComponentView.FUNCTION -> List.of(spawnEntry("Call " + name, "Function.Call", named, x, y));
            case "Event" -> List.of(spawnEntry("On " + name, "Event." + name, Map.of(), x, y),
                    spawnEntry("Raise " + name, "Raise." + name, Map.of(), x, y));
            default -> List.of(spawnEntry("Raise " + name, "Event.Call", named, x, y));
        };
    }

    /**
     * @param type брошенный на полотно тип: структура или виджет проекта
     * @param x    X полотна
     * @param y    Y полотна
     * @return что из него можно создать
     */
    List<ContextMenus.Entry> typeMenu(String type, float x, float y) {
        String name = type.substring(type.indexOf(':') + 1);
        if (!type.startsWith("struct:")) {
            return List.of(spawnEntry("Create " + name, "Component.Create", Map.of("Component", name), x, y));
        }
        return List.of(spawnEntry("Make " + name, "Struct.Make", Map.of("Struct", name), x, y),
                spawnEntry("Break " + name, "Struct.Break", Map.of("Struct", name), x, y));
    }

    private List<ContextMenus.Entry> variableMenu(Contract.Param variable, float x, float y) {
        if (variable == null) return List.of();
        return NodeCatalog.variable(variable).stream()
                .map(node -> spawnEntry(node.title(), node.type(), node.attributes(), x, y)).toList();
    }

    private ContextMenus.Entry spawnEntry(String title, String type, Map<String, String> attributes,
                                          float x, float y) {
        return ContextMenus.Entry.of(title, () -> {
            UiNode root = root();
            if (root != null && commit(GraphEdits.addNode(root, graphName, GraphEdits.freshId(root, graphName, type), type, attributes, x, y))) {
                rebuild();
            }
        });
    }

    // ------------------------------------------------------------------ полотно → документ

    /**
     * Палитра создала ноду на полотне: записываем её в документ.
     */
    private void added(String itemId) {
        NodeCatalog.Entry entry = spawned.remove(itemId);
        NodeGraphItem item = graph.item(itemId);
        UiNode root = root();
        if (entry == null || item == null || root == null) return;
        if (!commit(GraphEdits.addNode(root, graphName, itemId, entry.type(), entry.attributes(), item.x(), item.y()))) {
            syncing = true;
            try {
                graph.removeItem(item);
            } finally {
                syncing = false;
            }
        }
    }

    private NodeGraphConnectionValidation policy(NodeGraph view, NodeGraphPortRef from, NodeGraphPortRef to) {
        if (from == null || to == null || from.empty() || to.empty()) {
            return NodeGraphConnectionValidation.invalid("Missing port");
        }
        NodeGraphPort source = view.port(from);
        NodeGraphPort target = view.port(to);
        if (source == null || target == null) return NodeGraphConnectionValidation.invalid("Port not found");
        if (syncing) return NodeGraphConnectionValidation.accepted(); // восстановление из документа не перепроверяется
        if (source.kind() != NodeGraphPortKind.OUTPUT || target.kind() != NodeGraphPortKind.INPUT) {
            return NodeGraphConnectionValidation.invalid("A wire goes from an output to an input");
        }
        if (view.hasConnection(from, to)) return NodeGraphConnectionValidation.invalid("Connection already exists");
        UiNode root = root();
        EditorSession session = session().orElse(null);
        if (root == null || session == null) return NodeGraphConnectionValidation.invalid("No document");
        Optional<String> reason = GraphEdits.connect(root, graphName, endpoint(from), endpoint(to)).check(session.schema());
        return reason.map(NodeGraphConnectionValidation::invalid).orElseGet(NodeGraphConnectionValidation::accepted);
    }

    private void connected(NodeGraphPortRef from, NodeGraphPortRef to) {
        UiNode root = root();
        if (root == null) return;
        if (!commit(GraphEdits.connect(root, graphName, endpoint(from), endpoint(to)))) rebuild();
    }

    private void disconnected(NodeGraphPortRef from, NodeGraphPortRef to) {
        UiNode root = root();
        if (root == null) return;
        if (!commit(GraphEdits.disconnect(root, graphName, endpoint(from), endpoint(to)))) rebuild();
    }

    private void removed(String itemId) {
        UiNode root = root();
        if (root == null) return;
        if (!commit(GraphEdits.removeNode(root, graphName, itemId))) rebuild();
        else retainBreakpoints(root);
    }

    /**
     * У удалённой ноды точка останова пропадает вместе с ней.
     */
    private void retainBreakpoints(UiNode root) {
        if (!graphName.isEmpty()) return;
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (GraphDefinition.Node node : GraphEdits.read(root, graphName).nodes()) ids.add(node.id());
        debugger().ifPresent(debugger -> debugger.retain(ids));
    }

    /**
     * Записывает новые положения всех сдвинутых нод и рамок: группа едет одним шагом отмены.
     */
    private void moved() {
        UiNode root = root();
        if (root == null) return;
        GraphDefinition definition = GraphEdits.read(root, graphName);
        Map<String, float[]> positions = new LinkedHashMap<>();
        for (GraphDefinition.Node node : definition.nodes()) {
            NodeGraphItem item = graph.item(node.id());
            if (item != null && (item.x() != node.x() || item.y() != node.y())) {
                positions.put(node.id(), new float[]{item.x(), item.y()});
            }
        }
        List<GraphDefinition.Comment> comments = new ArrayList<>();
        for (GraphDefinition.Comment comment : definition.comments()) {
            var region = graph.region(comment.id());
            if (region == null) continue;
            GraphDefinition.Comment now = new GraphDefinition.Comment(comment.id(), region.title(), region.x(),
                    region.y(), region.width(), region.height());
            if (!now.equals(comment)) comments.add(now);
        }
        if (positions.size() == 1 && comments.isEmpty()) {
            positions.forEach((id, at) -> commit(GraphEdits.moveNode(root, graphName, id, at[0], at[1])));
        } else if (!positions.isEmpty() || !comments.isEmpty()) {
            commit(GraphEdits.arrange(root, graphName, positions, comments));
        }
    }

    private void valueChanged(String itemId, String pin, String text) {
        UiNode root = root();
        if (root == null) return;
        // Значение приводится к записи по типу пина: 5.0 → 5, #ff8800 → #FF8800, чтобы в документе не было шума.
        NodeGraphItem item = graph.item(itemId);
        NodeGraphPort port = item == null ? null : item.port(pin);
        String value = text;
        if (port != null && text != null && !text.isEmpty()) {
            try {
                // Палитра цвета в графе пишет #AARRGGBB, а документ хранит #RRGGBBAA.
                if (port.type().equals("color") && text.length() == 9)
                    text = "#" + text.substring(3) + text.substring(1, 3);
                value = ValueEditing.normalize(ValueEditing.editorForType(port.type(), null), text);
            } catch (IllegalArgumentException invalid) {
                showProblem(invalid.getMessage());
                return;
            }
        }
        commit(GraphEdits.setAttribute(root, graphName, itemId, pin, value == null || value.isEmpty() ? null : value));
    }

    /**
     * Атрибут ноды изменён. Если от него зависят пины, полотно перестраивается.
     */
    private void attributeChanged(String itemId, String attribute, String text) {
        UiNode root = root();
        if (root == null) return;
        String before = pinSignature(root, itemId);
        if (!commit(GraphEdits.setAttribute(root, graphName, itemId, attribute, text.isEmpty() ? null : text))) return;
        if (!before.equals(pinSignature(root, itemId))) rebuild();
    }

    /**
     * Значение из списка: подпись и пины ноды могут зависеть от него, поэтому полотно перестраивается.
     */
    private void attributeChosen(String itemId, String attribute, String value) {
        UiNode root = root();
        if (root == null) return;
        boolean done = commit("Set " + attribute, session -> {
            for (String stale : unreadable(root, itemId, attribute, value)) {
                if (!session.apply(GraphEdits.setAttribute(root, graphName, itemId, stale, null))) return false;
            }
            return session.apply(GraphEdits.setAttribute(root, graphName, itemId, attribute, value));
        });
        if (done) rebuild();
    }

    /**
     * Значения ноды, которые не читаются новым типом: они сбрасываются вместе с его сменой, иначе нода перестала бы
     * собираться.
     */
    private List<String> unreadable(UiNode root, String itemId, String attribute, String type) {
        List<String> stale = new ArrayList<>();
        for (GraphDefinition.Node node : GraphEdits.read(root, graphName).nodes()) {
            if (!node.id().equals(itemId)) continue;
            String pins = switch (attribute) {
                case "ValueType" -> "Value";
                case "KeyType" -> "key\\d+";
                case "Of" -> node.type().equals("Map.Make") ? "value\\d+" : "item\\d+";
                default -> null;
            };
            if (pins == null) return stale;
            for (Map.Entry<String, String> written : node.attributes().entrySet()) {
                if (!written.getKey().matches(pins)) continue;
                try {
                    dev.sixik.unigui.xaml.component.ParamType.parse(type)
                            .parse(written.getValue(), dev.sixik.unigui.xaml.schema.LoadContext.DEFAULT);
                } catch (RuntimeException notThisType) {
                    stale.add(written.getKey());
                }
            }
        }
        return stale;
    }

    private String pinSignature(UiNode root, String itemId) {
        Contract contract = contract();
        if (contract == null) return "";
        GraphDefinition definition = GraphEdits.read(root, graphName);
        for (GraphDefinition.Node node : definition.nodes()) {
            if (!node.id().equals(itemId)) continue;
            try {
                return GraphCompiler.shape(contract, graphName, definition, node).pins().toString();
            } catch (XamlLoadException failure) {
                return "error";
            }
        }
        return "";
    }

    /**
     * Удаляет выбранные провода и ноды правками документа.
     */
    private void deleteSelection() {
        UiNode root = root();
        if (root == null) return;
        List<String> wires = new ArrayList<>(graph.selectedConnectionIds());
        List<String> nodes = new ArrayList<>(graph.selectedItemIds());
        List<String> comments = graph.selectedRegions().stream().map(NodeGraphRegion::id).toList();
        EditorSession session = session().orElse(null);
        if (session == null) return;
        for (GraphDefinition.Node node : GraphEdits.read(root, graphName).nodes()) {
            if (node.type().equals(FunctionDefinition.ENTRY)) nodes.remove(node.id()); // у функции всегда есть начало
        }
        // Удаление выбранного — один шаг отмены, сколько бы проводов и нод в него ни входило.
        applying = true;
        try {
            session.transaction("Delete selection", () -> {
                for (String id : wires) {
                    NodeGraphConnection connection = graph.connection(id);
                    if (connection != null) {
                        session.apply(GraphEdits.disconnect(root(), graphName, endpoint(connection.from()), endpoint(connection.to())));
                    }
                }
                for (String id : nodes) session.apply(GraphEdits.removeNode(root(), graphName, id));
                for (String id : comments) session.apply(GraphEdits.removeComment(root(), graphName, id));
                return true;
            });
        } finally {
            applying = false;
        }
        rebuild();
    }

    /**
     * Применяет правку без перестройки полотна: оно уже показывает результат жеста.
     */
    private boolean commit(Edit edit) {
        return run(edit.label(), session -> session.apply(edit));
    }

    /**
     * То же для нескольких правок, которые отменяются одним шагом.
     */
    private boolean commit(String label, java.util.function.Predicate<EditorSession> steps) {
        return run(label, session -> session.transaction(label, () -> steps.test(session)));
    }

    private boolean run(String label, java.util.function.Predicate<EditorSession> steps) {
        EditorSession session = session().orElse(null);
        if (session == null) return false;
        applying = true;
        boolean done;
        try {
            // Первая нода экрана заодно заводит место под граф; вместе это один шаг отмены.
            done = WidgetRoot.ensure(session, label, () -> steps.test(session));
        } finally {
            applying = false;
        }
        if (done) {
            rejection = "";
        } else {
            var found = session.diagnostics(EditorSession.Channel.EDIT);
            rejection = found.isEmpty() ? "The edit was rejected" : found.get(0).message();
        }
        showProblem(rejection);
        return done;
    }

    // ------------------------------------------------------------------ нода от провода

    /**
     * Ноды, которые можно поставить на конец протянутого провода. Первыми идут ноды, имеющие смысл только для этого
     * типа: параметры и события виджета по ссылке.
     *
     * @param from выход, от которого тянут
     * @return подходящие записи с входом для провода
     */
    List<Match> matches(NodeGraphPortRef from) {
        UiNode root = root();
        Contract contract = contract();
        String type = pinType(root, contract, from);
        if (type == null) return List.of();
        List<NodeCatalog.Entry> entries = new ArrayList<>(NodeCatalog.shaderParameters(shaderParametersOf(root, from)));
        entries.addAll(NodeCatalog.forWire(contract, graphName, type));
        boolean members = !entries.isEmpty();
        for (NodeCatalog.Entry entry : NodeCatalog.entries(contract, graphName, targets(), customEvents())) {
            // Общие ноды свойств не нужны, когда свойства виджета уже предложены по именам.
            if (!members || !entry.type().startsWith("Widget.")) entries.add(entry);
        }
        GraphDefinition definition = GraphEdits.read(root, graphName);
        List<Match> found = new ArrayList<>();
        for (NodeCatalog.Entry entry : entries) {
            GraphDefinition.Node node = new GraphDefinition.Node("candidate", entry.type(), entry.attributes(), 0, 0,
                    dev.sixik.unigui.xaml.SourceLocation.UNKNOWN);
            try {
                String input = null;
                // Созданный виджет кладут в контейнер, а не наоборот.
                boolean child = entry.type().equals("Widget.AddChild") && (type.startsWith("widget") || type.startsWith("component"));
                boolean target = members && entry.type().startsWith("Component.") && !entry.type().equals("Component.Create");
                for (GraphCompiler.Pin pin : GraphCompiler.shape(contract, graphName, definition, node).pins()) {
                    if (!pin.input() || !GraphCompiler.connects(type, pin.type())
                            || child && !pin.id().equals("child") || target && !pin.id().equals("target")) continue;
                    if (input == null || pin.type().equals(type)) input = pin.id();
                    if (pin.type().equals(type)) break; // точное совпадение лучше преобразования
                }
                if (input != null) found.add(new Match(entry, input));
            } catch (XamlLoadException broken) {
                // Запись, которая сейчас не собирается (например, испорченная функция), не предлагается.
            }
        }
        return found;
    }

    /**
     * Параметры графа шейдера, который стоит фоном у виджета на конце провода. Виджет известен, только когда провод
     * идёт от {@code Widget.Reference} с именем: у ссылки из переменной шейдер выяснится лишь при запуске.
     */
    private List<dev.sixik.unigui.xaml.shader.ShaderParameter> shaderParametersOf(UiNode root, NodeGraphPortRef from) {
        GraphDefinition definition = GraphEdits.read(root, graphName);
        String target = definition.nodes().stream().filter(node -> node.id().equals(from.itemId()))
                .filter(node -> node.type().equals("Widget.Reference")).map(node -> node.attributes().get("Target"))
                .findFirst().orElse(null);
        if (target == null || target.isEmpty()) return List.of();
        String shader = dev.sixik.unigui.xaml.component.WidgetVariables.find(root, target)
                .flatMap(widget -> widget.attributeText("backgroundShader")).map(String::trim).orElse("");
        return shader.isEmpty() ? List.of() : Assets.of(context()).shaderParameters(shader);
    }

    /**
     * Ноды, выход которых подойдёт ко входу: их предлагает палитра, когда провод тянут от входа.
     *
     * @param to вход, от которого тянут
     * @return подходящие записи; {@link Match#input()} здесь — выход ноды
     */
    List<Match> sources(NodeGraphPortRef to) {
        UiNode root = root();
        Contract contract = contract();
        String type = pinType(root, contract, to, true);
        if (type == null) return List.of();
        GraphDefinition definition = GraphEdits.read(root, graphName);
        List<Match> found = new ArrayList<>();
        for (NodeCatalog.Entry entry : NodeCatalog.entries(contract, graphName, targets(), customEvents())) {
            GraphDefinition.Node node = new GraphDefinition.Node("candidate", entry.type(), entry.attributes(), 0, 0,
                    dev.sixik.unigui.xaml.SourceLocation.UNKNOWN);
            try {
                String output = null;
                for (GraphCompiler.Pin pin : GraphCompiler.shape(contract, graphName, definition, node).pins()) {
                    if (pin.input() || !GraphCompiler.connects(pin.type(), type)) continue;
                    if (output == null || pin.type().equals(type)) output = pin.id();
                    if (pin.type().equals(type)) break;
                }
                if (output != null) found.add(new Match(entry, output));
            } catch (XamlLoadException broken) {
                // Запись, которая сейчас не собирается, не предлагается.
            }
        }
        return found;
    }

    /**
     * @return тип выхода в документе; {@code null}, если его нет
     */
    private String pinType(UiNode root, Contract contract, NodeGraphPortRef ref) {
        return pinType(root, contract, ref, false);
    }

    private String pinType(UiNode root, Contract contract, NodeGraphPortRef ref, boolean input) {
        if (root == null || contract == null) return null;
        GraphDefinition definition = GraphEdits.read(root, graphName);
        for (GraphDefinition.Node node : definition.nodes()) {
            if (!node.id().equals(ref.itemId())) continue;
            try {
                for (GraphCompiler.Pin pin : GraphCompiler.shape(contract, graphName, definition, node).pins()) {
                    if (pin.input() == input && pin.id().equals(ref.portId())) return pin.type();
                }
            } catch (XamlLoadException broken) {
                return null;
            }
        }
        return null;
    }

    /**
     * Ставит ноду и сразу подключает к ней провод. Подписка на событие заодно получает готовый обработчик.
     *
     * @param match запись из {@link #matches}
     * @param from  выход, от которого тянули
     * @param x     положение ноды
     * @param y     положение ноды
     * @return идентификатор ноды; пусто, если правка отклонена
     */
    Optional<String> addFromWire(Match match, NodeGraphPortRef from, float x, float y) {
        UiNode root = root();
        if (root == null) return Optional.empty();
        NodeCatalog.Entry entry = match.entry();
        String id = GraphEdits.freshId(root, graphName, entry.type());
        Map<String, String> attributes = new LinkedHashMap<>(entry.attributes());
        String event = attributes.getOrDefault("Event", "");
        boolean handler = entry.type().equals("Dispatcher.Bind") && !event.isEmpty();
        String type = handler ? pinType(root, contract(), from) : "";
        boolean done = commit("Add " + entry.title(), session -> {
            if (handler) {
                String name = freshEvent("On" + event);
                attributes.put("Handler", name);
                Map<String, String> custom = new LinkedHashMap<>();
                custom.put("Name", name);
                String args = eventArguments(type, event);
                if (!args.isEmpty()) custom.put("Args", args);
                if (!session.apply(GraphEdits.addNode(root(), graphName, GraphEdits.freshId(root(), graphName, "Event.Custom"),
                        "Event.Custom", custom, x, y + 110.0f))) return false;
            }
            return session.apply(GraphEdits.addNode(root(), graphName, id, entry.type(), attributes, x, y))
                    && session.apply(GraphEdits.connect(root(), graphName, endpoint(from), id + "." + match.input()));
        });
        rebuild();
        if (!done) return Optional.empty();
        selectOnly(List.of(id));
        return Optional.of(id);
    }

    /**
     * Ставит ноду и ведёт от неё провод во вход, от которого тянули.
     *
     * @param match запись из {@link #sources}
     * @param to    вход
     * @param x     положение ноды
     * @param y     положение ноды
     * @return идентификатор ноды; пусто, если правка отклонена
     */
    Optional<String> addToWire(Match match, NodeGraphPortRef to, float x, float y) {
        UiNode root = root();
        if (root == null) return Optional.empty();
        NodeCatalog.Entry entry = named(match.entry());
        String id = GraphEdits.freshId(root, graphName, entry.type());
        boolean done = commit("Add " + entry.title(), session ->
                session.apply(GraphEdits.addNode(root(), graphName, id, entry.type(), entry.attributes(), x, y))
                        && session.apply(GraphEdits.connect(root(), graphName, id + "." + match.input(), endpoint(to))));
        rebuild();
        if (done) selectOnly(List.of(id));
        return done ? Optional.of(id) : Optional.empty();
    }

    private void selectOnly(List<String> ids) {
        clearSelection();
        for (String id : ids) if (graph.item(id) != null) graph.selectItem(graph.item(id), true);
    }

    private void clearSelection() {
        graph.clearSelection();
        graph.clearConnectionSelection();
        graph.selectRegion(null);
    }

    /**
     * Ставит ноду по типу и выделяет её.
     */
    private void spawn(String type, Map<String, String> attributes, float x, float y) {
        UiNode root = root();
        if (root == null) return;
        String id = GraphEdits.freshId(root, graphName, type);
        if (!commit(GraphEdits.addNode(root, graphName, id, type, attributes, x, y))) return;
        rebuild();
        selectOnly(List.of(id));
    }

    private String freshEvent(String base) {
        List<String> used = customEvents();
        String name = base;
        for (int i = 2; used.contains(name); i++) name = base + i;
        return name;
    }

    private String eventArguments(String reference, String event) {
        Contract contract = contract();
        if (contract == null || reference == null || !reference.startsWith("component:")) return "";
        return dev.sixik.unigui.xaml.component.Library.in(contract.library(), () ->
                        dev.sixik.unigui.xaml.component.Components.find(reference.substring("component:".length())))
                .flatMap(target -> target.contract().event(event))
                .map(found -> dev.sixik.unigui.xaml.component.FunctionEdits.write(found.args())).orElse("");
    }

    /**
     * Клавиши полотна повторяют Blueprint: Ctrl+A, C, X, V, D — выбор и буфер обмена, Ctrl+E — функция из выбранного,
     * C — рамка, F2 — подпись рамки, Q — выпрямить провода, Shift+W, A, S, D — выровнять, Home — показать выбранное.
     */
    private boolean shortcut(KeyPressedEvent event) {
        int held = event.modifiers();
        boolean control = dev.sixik.unigui.api.input.KeyModifiers.has(held, dev.sixik.unigui.api.input.KeyModifiers.CONTROL);
        if (!control) {
            NodeGraphAlign align = dev.sixik.unigui.api.input.KeyModifiers.has(held, dev.sixik.unigui.api.input.KeyModifiers.SHIFT)
                    ? NodeGraph.alignKey(event.keyCode(), dev.sixik.unigui.api.input.KeyModifiers.has(held,
                    dev.sixik.unigui.api.input.KeyModifiers.ALT)) : null;
            if (align != null) {
                align(align);
                return true;
            }
            switch (event.keyCode()) {
                case KeyCodes.C -> addComment();
                case KeyCodes.Q -> straighten();
                case KeyCodes.HOME -> frame();
                case KeyCodes.F2 -> renameComment();
                default -> {
                    return false;
                }
            }
            return true;
        }
        switch (event.keyCode()) {
            case KeyCodes.A -> graph.selectAllItems();
            case KeyCodes.C -> copySelection();
            case KeyCodes.X -> cutSelection();
            case KeyCodes.V -> pasteText(clipboard());
            case KeyCodes.D -> duplicate();
            case KeyCodes.E -> collapse();
            default -> {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ копирование, рамки, функции

    private void align(NodeGraphAlign mode) {
        if (graph.alignSelected(mode)) moved();
    }

    private void straighten() {
        if (graph.straightenSelected()) moved();
    }

    private void distribute(boolean horizontal) {
        if (graph.distributeSelected(horizontal)) moved();
    }

    private void renameComment() {
        if (graph.selectedRegions().size() == 1) {
            graph.openRegionEditor(graph.selectedRegions().get(0), RegionEditor.Mode.TITLE);
        }
    }

    private void cutSelection() {
        copySelection();
        deleteSelection();
    }

    private String clipboard() {
        var ui = graph.uiContext();
        return ui == null ? "" : ui.clipboard().getText();
    }

    /**
     * @return выбранные ноды и рамка текстом
     */
    String selectionText() {
        UiNode root = root();
        if (root == null) return "";
        List<String> ids = new ArrayList<>(graph.selectedItemIds());
        for (NodeGraphRegion region : graph.selectedRegions()) ids.add(region.id());
        return GraphFragments.copy(root, graphName, ids);
    }

    private void copySelection() {
        String text = selectionText();
        var ui = graph.uiContext();
        if (!text.isEmpty() && ui != null) ui.clipboard().setText(text);
    }

    private void duplicate() {
        String text = selectionText();
        if (text.isEmpty()) return;
        paste(text, left() + 32.0f, top() + 32.0f);
    }

    private float left() {
        double nodes = graph.selectedItemIds().stream().mapToDouble(id -> graph.item(id).x()).min().orElse(Double.MAX_VALUE);
        double comments = graph.selectedRegions().stream().mapToDouble(NodeGraphRegion::x).min().orElse(Double.MAX_VALUE);
        return (float) Math.min(nodes, comments);
    }

    private float top() {
        double nodes = graph.selectedItemIds().stream().mapToDouble(id -> graph.item(id).y()).min().orElse(Double.MAX_VALUE);
        double comments = graph.selectedRegions().stream().mapToDouble(NodeGraphRegion::y).min().orElse(Double.MAX_VALUE);
        return (float) Math.min(nodes, comments);
    }

    /**
     * Вставленное встаёт под курсор, как в Blueprint.
     */
    private void pasteText(String text) {
        paste(text, graph.pointerWorldX(), graph.pointerWorldY());
    }

    /**
     * Вставляет ноды из текста и выбирает их.
     *
     * @param text текст из {@link #selectionText()}
     * @param x    левый край
     * @param y    верхний край
     */
    void paste(String text, float x, float y) {
        List<String> ids = new ArrayList<>();
        commit("Paste", session -> {
            ids.addAll(GraphFragments.paste(session, graphName, text, x, y));
            return !ids.isEmpty() || session.diagnostics(EditorSession.Channel.EDIT).isEmpty();
        });
        rebuild();
        if (ids.isEmpty()) return;
        selectOnly(ids);
        for (String id : ids) if (graph.region(id) != null) graph.selectRegion(graph.region(id), true);
    }

    /**
     * Ставит рамку вокруг выбранного, а без выбора — пустую под курсором.
     */
    void addComment() {
        UiNode root = root();
        if (root == null) return;
        float right = -Float.MAX_VALUE;
        float bottom = -Float.MAX_VALUE;
        for (String id : graph.selectedItemIds()) {
            NodeGraphItem item = graph.item(id);
            right = Math.max(right, item.x() + item.arrangedWidth());
            bottom = Math.max(bottom, item.y() + item.arrangedHeight());
        }
        for (NodeGraphRegion region : graph.selectedRegions()) {
            right = Math.max(right, region.x() + region.width());
            bottom = Math.max(bottom, region.y() + region.height());
        }
        boolean around = right > -Float.MAX_VALUE;
        float x = around ? left() - 16.0f : graph.pointerWorldX();
        float y = around ? top() - 16.0f - NodeGraphRegion.HEADER_HEIGHT : graph.pointerWorldY();
        if (!around) {
            right = x + 304.0f;
            bottom = y + 112.0f;
        }
        String id = GraphEdits.freshId(root, graphName, "Comment");
        if (!commit(GraphEdits.addComment(root, graphName, new GraphDefinition.Comment(id, "Comment", x, y,
                right + 16.0f - x, bottom + 16.0f - y)))) return;
        rebuild();
        var region = graph.region(id);
        clearSelection();
        graph.selectRegion(region);
        graph.openRegionEditor(region, RegionEditor.Mode.TITLE);
    }

    /**
     * Переносит выбранные ноды в новую функцию; имя автор меняет сразу в панели контракта.
     */
    void collapse() {
        UiNode root = root();
        if (root == null) return;
        String name = dev.sixik.unigui.xaml.component.FunctionEdits.freshName(root, "Function");
        String[] reason = {""};
        run("Collapse to function", session -> {
            reason[0] = GraphFragments.collapse(session, graphName, graph.selectedItemIds(), name);
            return reason[0].isEmpty();
        });
        rejection = reason[0];
        rebuild();
        if (reason[0].isEmpty()) componentView.entry(new ComponentView.Entry(ComponentView.FUNCTION, name));
    }

    private Optional<GraphDefinition.Node> node(String id) {
        UiNode root = root();
        if (root == null) return Optional.empty();
        return GraphEdits.read(root, graphName).nodes().stream().filter(node -> node.id().equals(id)).findFirst();
    }

    /**
     * @return действия над выбранными нодами в порядке меню ноды Blueprint
     */
    List<ContextMenus.Entry> nodeMenu() {
        List<ContextMenus.Entry> entries = new ArrayList<>();
        List<String> selected = graph.selectedItemIds();
        GraphDefinition.Node single = selected.size() == 1 ? node(selected.get(0)).orElse(null) : null;
        if (single != null && single.type().equals("Function.Call")) {
            entries.add(ContextMenus.Entry.of("Open Function",
                    () -> componentView.graph(single.attributes().getOrDefault("Name", ""))));
            entries.add(ContextMenus.Entry.separator());
        }
        editEntries(entries);
        entries.add(ContextMenus.Entry.of("Break Node Links", selected.stream().anyMatch(this::wired),
                () -> breakNodeLinks(List.copyOf(selected))));
        if (single != null && variable(single) != null) {
            entries.add(ContextMenus.Entry.submenu("Replace Variable", replacements(single)));
        }
        entries.add(ContextMenus.Entry.separator());
        entries.add(ContextMenus.Entry.submenu("Alignment", selected.size() < 2 ? List.of() : List.of(
                ContextMenus.Entry.of("Align Top", "Shift+W", true, () -> align(NodeGraphAlign.TOP)),
                ContextMenus.Entry.of("Align Middle", "Alt+Shift+W", true, () -> align(NodeGraphAlign.CENTER_Y)),
                ContextMenus.Entry.of("Align Bottom", "Shift+S", true, () -> align(NodeGraphAlign.BOTTOM)),
                ContextMenus.Entry.of("Align Left", "Shift+A", true, () -> align(NodeGraphAlign.LEFT)),
                ContextMenus.Entry.of("Align Center", "Alt+Shift+S", true, () -> align(NodeGraphAlign.CENTER_X)),
                ContextMenus.Entry.of("Align Right", "Shift+D", true, () -> align(NodeGraphAlign.RIGHT)),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Straighten Connections", "Q", true, this::straighten),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Distribute Horizontally", selected.size() > 2, () -> distribute(true)),
                ContextMenus.Entry.of("Distribute Vertically", selected.size() > 2, () -> distribute(false)))));
        entries.add(ContextMenus.Entry.of("Collapse to Function", "Ctrl+E", true, this::collapse));
        entries.add(ContextMenus.Entry.of("Comment Around", "C", true, this::addComment));
        entries.add(ContextMenus.Entry.separator());
        entries.add(ContextMenus.Entry.of("Toggle Breakpoint", "F9", graphName.isEmpty(), this::toggleBreakpoints));
        return entries;
    }

    private void editEntries(List<ContextMenus.Entry> entries) {
        entries.add(ContextMenus.Entry.of("Delete", "Del", true, this::deleteSelection));
        entries.add(ContextMenus.Entry.of("Cut", "Ctrl+X", true, this::cutSelection));
        entries.add(ContextMenus.Entry.of("Copy", "Ctrl+C", true, this::copySelection));
        entries.add(ContextMenus.Entry.of("Duplicate", "Ctrl+D", true, this::duplicate));
    }

    private boolean wired(String id) {
        return graph.connections().stream().anyMatch(wire -> wire.fromItemId().equals(id) || wire.toItemId().equals(id));
    }

    /**
     * Другие переменные или параметры, которые нода может читать или писать вместо своей.
     */
    private List<ContextMenus.Entry> replacements(GraphDefinition.Node node) {
        Contract contract = contract();
        if (contract == null) return List.of();
        String attribute = node.type().equals("Widget.Reference") ? "Target" : "Name";
        return NodeCatalog.attributeOptions(contract, graphName, GraphEdits.read(root(), graphName), node, attribute,
                        targets(), customEvents()).stream().filter(name -> !name.equals(variable(node)))
                .map(name -> ContextMenus.Entry.of(name, () -> attributeChosen(node.id(), attribute, name))).toList();
    }

    /**
     * @return действия над пином: провода, сброс значения, вынос в переменную
     */
    List<ContextMenus.Entry> pinMenu(NodeGraphPortRef ref) {
        NodeGraphPort port = graph.port(ref);
        if (port == null) return List.of();
        List<ContextMenus.Entry> entries = new ArrayList<>();
        List<NodeGraphPortRef> others = graph.linkedTo(ref);
        entries.add(ContextMenus.Entry.of(others.size() > 1 ? "Break All Pin Links" : "Break Link", "Alt+Click",
                !others.isEmpty(), () -> graph.breakLinks(ref)));
        if (others.size() > 1) {
            entries.add(ContextMenus.Entry.submenu("Break Link To", others.stream().map(other ->
                    ContextMenus.Entry.of(nodeTitle(other.itemId()), () -> breakPairs(List.<NodeGraphPortRef[]>of(pair(ref, other))))).toList()));
        }
        if (FLOW.equals(port.type())) return entries;
        boolean input = port.kind() == NodeGraphPortKind.INPUT;
        entries.add(ContextMenus.Entry.separator());
        if (input) {
            boolean set = node(ref.itemId()).map(node -> node.attributes().containsKey(ref.portId())).orElse(false);
            entries.add(ContextMenus.Entry.of("Reset to Default Value", set, () -> {
                if (commit(GraphEdits.setAttribute(root(), graphName, ref.itemId(), ref.portId(), null))) rebuild();
            }));
        }
        entries.add(ContextMenus.Entry.of("Promote to Variable", () -> promote(ref)));
        return entries;
    }

    private String nodeTitle(String id) {
        Contract contract = contract();
        return node(id).map(node -> contract == null ? node.type()
                : NodeCatalog.titleOf(contract, node.type(), node.attributes())).orElse(id);
    }

    /**
     * @return действия над проводом
     */
    private List<ContextMenus.Entry> wireMenu(NodeGraphConnection wire, float x, float y) {
        return List.of(ContextMenus.Entry.of("Break Link", "Alt+Click", true, () -> graph.breakLink(wire)),
                ContextMenus.Entry.of("Add Reroute Node", () -> graph.insertReroute(wire.id(), x, y)));
    }

    /**
     * Выносит пин в новую переменную: у входа её читают вместо записанного значения, у выхода — записывают.
     *
     * @param ref пин данных
     */
    void promote(NodeGraphPortRef ref) {
        UiNode root = root();
        NodeGraphPort port = graph.port(ref);
        NodeGraphItem item = graph.item(ref.itemId());
        if (root == null || port == null || item == null) return;
        boolean input = port.kind() == NodeGraphPortKind.INPUT;
        String type = pinType(root, contract(), ref, input);
        String name = dev.sixik.unigui.xaml.component.ContractEdits.freshName(root, "Var");
        String value = input ? node(ref.itemId()).map(node -> node.attributes().get(ref.portId())).orElse(null) : null;
        String kind = input ? "Var.Get" : "Var.Set";
        String id = GraphEdits.freshId(root, graphName, kind);
        float x = input ? item.x() - 144.0f : item.x() + item.arrangedWidth() + 64.0f;
        boolean done = commit("Promote to variable", session ->
                session.apply(dev.sixik.unigui.xaml.component.ContractEdits.addVar(root(), name, type, value))
                        && session.apply(GraphEdits.addNode(root(), graphName, id, kind, Map.of("Name", name), x, item.y() + 32.0f))
                        && session.apply(input ? GraphEdits.connect(root(), graphName, id + ".value", endpoint(ref))
                        : GraphEdits.connect(root(), graphName, endpoint(ref), id + ".value")));
        rebuild();
        if (!done) return;
        selectOnly(List.of(id));
        componentView.entry(new ComponentView.Entry("Var", name)); // имя автор меняет сразу в панели контракта
    }

    private void breakNodeLinks(List<String> ids) {
        List<NodeGraphPortRef[]> pairs = new ArrayList<>();
        for (NodeGraphConnection wire : graph.connections()) {
            if (ids.contains(wire.fromItemId()) || ids.contains(wire.toItemId())) {
                pairs.add(new NodeGraphPortRef[]{wire.from(), wire.to()});
            }
        }
        breakPairs(pairs);
    }

    /**
     * Пара «выход, вход» для провода между двумя пинами.
     */
    private NodeGraphPortRef[] pair(NodeGraphPortRef ref, NodeGraphPortRef other) {
        return graph.port(ref).kind() == NodeGraphPortKind.OUTPUT ? new NodeGraphPortRef[]{ref, other}
                : new NodeGraphPortRef[]{other, ref};
    }

    /**
     * Снимает провода одним шагом отмены.
     */
    private void breakPairs(List<NodeGraphPortRef[]> pairs) {
        if (pairs.isEmpty()) return;
        commit("Break links", session -> {
            for (NodeGraphPortRef[] wire : pairs) {
                if (!session.apply(GraphEdits.disconnect(root(), graphName, endpoint(wire[0]), endpoint(wire[1]))))
                    return false;
            }
            return true;
        });
        rebuild();
    }

    private void showProblem(String text) {
        problem.text(text == null ? "" : text);
        problem.visibility(text == null || text.isEmpty() ? dev.sixik.unigui.api.widget.Visibility.COLLAPSED
                : dev.sixik.unigui.api.widget.Visibility.VISIBLE);
    }

    /**
     * Подсказка для автоматизации: сколько проводов и нод сейчас на полотне.
     */
    Map<String, Integer> counts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("nodes", graph.items().size());
        counts.put("wires", graph.connections().size());
        return counts;
    }

    /**
     * @return полотно; нужно тестам
     */
    NodeGraph view() {
        return graph;
    }

    /**
     * @return текст проблемы под полотном
     */
    String problemText() {
        return problem.text();
    }

    /**
     * Запись палитры, подходящая к проводу, и вход, в который он войдёт.
     */
    record Match(NodeCatalog.Entry entry, String input) {
    }

    /**
     * Полотно, жесты которого сразу становятся правками документа.
     */
    private final class DocumentGraph extends NodeGraph {
        private final Label watermark = new Label("WIDGET BLUEPRINT").textAlignment(dev.sixik.unigui.api.layout.Alignment.END);
        private final Label zoomLabel = new Label("").textAlignment(dev.sixik.unigui.api.layout.Alignment.END);
        private final Label errorLabel = new Label("ERROR!").textAlignment(dev.sixik.unigui.api.layout.Alignment.CENTER);
        private NodePalette actions;

        DocumentGraph() {
            watermark.richText(watermark.richText().withTextStyle(34.0f, null, null));
            watermark.color(MutableColor.rgba255(255, 255, 255, 18));
            zoomLabel.color(MutableColor.rgba255(255, 255, 255, 110));
            errorLabel.color(EditorStyles.TEXT_BOLD);
        }

        @Override
        public NodePalette nodePalette() {
            if (actions == null) {
                actions = blueprint(new NodePalette(nodeTypes(), PALETTE_ROWS), typeEntries::get)
                        .caption("All Actions for this Blueprint");
            }
            return actions;
        }

        @Override
        public void dispose() {
            if (actions != null) actions.close();
            super.dispose();
        }

        private NodePalette blueprint(NodePalette opened, java.util.function.Function<String, NodeCatalog.Entry> entries) {
            return opened.blueprintLook().icons(type -> GraphIcons.of(entries.apply(type.id()).type()),
                    type -> GraphIcons.tint(entries.apply(type.id()), contract()));
        }

        @Override
        public boolean openNodePaletteFromPort(NodeGraphPortRef from, float rootX, float rootY) {
            return openWirePalette(from, false, rootX, rootY);
        }

        @Override
        public boolean openNodePaletteToPort(NodeGraphPortRef to, float rootX, float rootY) {
            return openWirePalette(to, true, rootX, rootY);
        }

        private boolean openWirePalette(NodeGraphPortRef pin, boolean input, float rootX, float rootY) {
            var layer = overlayHost();
            Contract contract = contract();
            if (layer == null || contract == null) return false;
            float x = (rootX - layoutBounds().x() - viewport().x()) / viewport().zoom();
            float y = (rootY - layoutBounds().y() - viewport().y()) / viewport().zoom();
            // У палитры свой каталог: ноды для этого провода есть не все в общем, и вход каждой уже известен.
            var types = new dev.sixik.unigui.widgets.graph.node.NodeTypeRegistry();
            Map<String, Match> fitting = new LinkedHashMap<>();
            Map<String, NodeCatalog.Entry> known = new LinkedHashMap<>();
            for (Match match : input ? sources(pin) : GraphPanel.this.matches(pin)) {
                String key = typeKey(match.entry());
                if (fitting.putIfAbsent(key, match) != null) continue;
                known.put(key, match.entry());
                types.register(NodeType.of(key, match.entry().title(), match.entry().category(), NodeGraphItem::new));
            }
            if (fitting.isEmpty()) return false;
            // Без «Context Sensitive» доступен весь каталог; такая нода встаёт без провода.
            for (NodeCatalog.Entry entry : NodeCatalog.entries(contract, graphName, targets(), customEvents())) {
                String key = typeKey(entry);
                if (known.putIfAbsent(key, entry) != null) continue;
                types.register(NodeType.of(key, entry.title(), entry.category(), NodeGraphItem::new));
            }
            String type = port(pin).type();
            NodePalette opened = blueprint(new NodePalette(types, PALETTE_ROWS), known::get)
                    .caption(FLOW.equals(type) ? "Executable actions"
                            : "Actions " + (input ? "providing a(n) " : "taking a(n) ") + TypeIcons.title(type))
                    .contextSensitive(candidate -> fitting.containsKey(candidate.id()));
            // У виджета сначала его частые свойства, параметры и события, а потом группы.
            if (!input && dev.sixik.unigui.xaml.component.WidgetMembers.isReference(type)) opened.catalogOrder();
            opened.expandAll(true).onPick(picked -> {
                Match match = fitting.get(picked.id());
                if (match == null) {
                    NodeCatalog.Entry entry = named(known.get(picked.id()));
                    GraphPanel.this.spawn(entry.type(), entry.attributes(), x, y);
                } else if (input) {
                    addToWire(match, pin, x - 128.0f, y);
                } else {
                    addFromWire(match, pin, x, y);
                }
            });
            layer.applyQueuedMutations();
            layer.addOverlay(opened);
            opened.openAt(rootX, rootY);
            return true;
        }

        // Провода меняет только документ: полотно после правки строится заново.

        @Override
        protected NodeGraphConnection connectDragged(NodeGraphPortRef from, NodeGraphPortRef to) {
            commit(GraphEdits.connect(root(), graphName, endpoint(from), endpoint(to)));
            rebuild();
            return null;
        }

        @Override
        public boolean breakLinks(NodeGraphPortRef ref) {
            List<NodeGraphPortRef> others = linkedTo(ref);
            breakPairs(others.stream().map(other -> pair(ref, other)).toList());
            return !others.isEmpty();
        }

        @Override
        public void breakLink(NodeGraphConnection connection) {
            if (connection != null)
                breakPairs(List.<NodeGraphPortRef[]>of(new NodeGraphPortRef[]{connection.from(), connection.to()}));
        }

        @Override
        public boolean moveLinks(NodeGraphPortRef from, NodeGraphPortRef to) {
            List<NodeGraphPortRef[]> old = linkedTo(from).stream().map(other -> pair(from, other)).toList();
            boolean done = commit("Move links", session -> {
                for (NodeGraphPortRef[] wire : old) {
                    if (!session.apply(GraphEdits.disconnect(root(), graphName, endpoint(wire[0]), endpoint(wire[1]))))
                        return false;
                }
                for (NodeGraphPortRef[] wire : old) {
                    String source = endpoint(wire[0].equals(from) ? to : wire[0]);
                    String target = endpoint(wire[1].equals(from) ? to : wire[1]);
                    if (!session.apply(GraphEdits.connect(root(), graphName, source, target))) return false;
                }
                return true;
            });
            rebuild();
            return done;
        }

        /**
         * Клавиша и клик ставят частую ноду, как в Blueprint.
         */
        @Override
        protected boolean emptySpacePressed(float rootX, float rootY) {
            String type = keyHeld(KeyCodes.B) ? "Flow.Branch" : keyHeld(KeyCodes.S) ? "Flow.Sequence"
                    : keyHeld(KeyCodes.F) ? "Flow.ForEach" : keyHeld(KeyCodes.D) ? "Flow.Delay" : null;
            if (type == null || keyHeld(KeyCodes.LEFT_CONTROL) || keyHeld(KeyCodes.RIGHT_CONTROL)) return false;
            GraphPanel.this.spawn(type, type.equals("Flow.Sequence") ? Map.of("Count", "2") : Map.of(),
                    worldX(rootX), worldY(rootY));
            return true;
        }

        private float worldX(float rootX) {
            return (rootX - layoutBounds().x() - viewport().x()) / viewport().zoom();
        }

        private float worldY(float rootY) {
            return (rootY - layoutBounds().y() - viewport().y()) / viewport().zoom();
        }

        @Override
        protected boolean openItem(NodeGraphItem item) {
            GraphDefinition.Node node = node(item.id()).orElse(null);
            if (node == null || !node.type().equals("Function.Call")) return false;
            componentView.graph(node.attributes().getOrDefault("Name", ""));
            return true;
        }

        @Override
        protected boolean openPortMenu(NodeGraphPortRef ref, float rootX, float rootY) {
            ContextMenus.open(GraphPanel.this.context(), rootX, rootY, pinMenu(ref));
            return true;
        }

        @Override
        protected boolean openWireMenu(NodeGraphConnection connection, float rootX, float rootY) {
            ContextMenus.open(GraphPanel.this.context(), rootX, rootY, wireMenu(connection, worldX(rootX), worldY(rootY)));
            return true;
        }

        @Override
        protected String portHint(NodeGraphPortRef ref, NodeGraphPort port) {
            return pinName(port.id()) + (FLOW.equals(port.type()) ? ": Exec" : ": " + port.type());
        }

        // ---------------------------------------------------------- вид

        @Override
        protected void renderRegions(dev.sixik.unigui.api.render.RenderContext context,
                                     dev.sixik.unigui.api.render.DrawScope draw) {
            var bounds = layoutBounds();
            paintLabel(context, watermark, bounds.x(), bounds.y() + bounds.height() - 48.0f, bounds.width() - 14.0f, 40.0f);
            zoomLabel.text(zoomText());
            paintLabel(context, zoomLabel, bounds.x(), bounds.y() + 6.0f, bounds.width() - 10.0f, 14.0f);
            super.renderRegions(context, draw);
        }

        /**
         * Точка останова отмечена кружком на углу, поэтому рамку красит только ошибка.
         */
        @Override
        protected dev.sixik.unigui.api.math.ColorView issueColor(NodeGraphItem item) {
            return item.issueLevel() >= ERROR_LEVEL ? super.issueColor(item) : null;
        }

        @Override
        protected void renderModularItem(dev.sixik.unigui.api.render.RenderContext context,
                                         dev.sixik.unigui.api.render.DrawScope draw, NodeGraphItem item) {
            super.renderModularItem(context, draw, item);
            if (item.issueLevel() == 0) return;
            float z = zoom();
            float x = worldToRootX(item.x());
            float y = worldToRootY(item.y());
            if (item.issueLevel() >= ERROR_LEVEL) {
                float top = y + (item.arrangedHeight() + 2.0f) * z;
                draw.roundedRect(x, top, item.arrangedWidth() * z, 15.0f * z, 3.0f * z,
                        dev.sixik.unigui.api.render.Paint.fill(MutableColor.rgba255(176, 22, 22, 255)));
                paintZoomed(context, x, top, () -> paintLabel(context, errorLabel, x, top, item.arrangedWidth(), 15.0f));
            } else {
                draw.addCircleFilled(x + 1.0f, y + 1.0f, 6.5f * z, MutableColor.rgba255(20, 4, 4, 255), 18);
                draw.addCircleFilled(x + 1.0f, y + 1.0f, 5.0f * z, MutableColor.rgba255(222, 28, 28, 255), 18);
            }
        }

        @Override
        public NodeGraphItem insertReroute(String connectionId, float worldX, float worldY) {
            NodeGraphConnection wire = connection(connectionId);
            UiNode root = root();
            if (wire == null || root == null) return null;
            boolean flow = FLOW.equals(port(wire.from()).type());
            String id = GraphEdits.freshId(root, graphName, "Reroute");
            boolean done = commit(GraphEdits.reroute(root, graphName, id, flow, endpoint(wire.from()), endpoint(wire.to()),
                    Math.round(worldX - 14.0f), Math.round(worldY - 8.0f)));
            rebuild();
            return done ? item(id) : null;
        }

        @Override
        protected void regionDragEnded(NodeGraphRegion region) {
            moved();
        }

        @Override
        public boolean renameRegion(NodeGraphRegion region, String title) {
            boolean changed = super.renameRegion(region, title);
            if (changed) moved(); // подпись рамки записывается вместе с её положением
            return changed;
        }

        @Override
        public boolean openNodeMenu(float rootX, float rootY) {
            ContextMenus.open(GraphPanel.this.context(), rootX, rootY, nodeMenu());
            return true;
        }

        @Override
        public boolean openRegionMenu(float rootX, float rootY) {
            List<ContextMenus.Entry> entries = new ArrayList<>();
            editEntries(entries);
            entries.add(ContextMenus.Entry.separator());
            entries.add(ContextMenus.Entry.of("Rename", "F2", selectedRegions().size() == 1, GraphPanel.this::renameComment));
            entries.add(ContextMenus.Entry.of("Comment", selectedRegions().size() == 1, () -> graph.openRegionEditor(selectedRegions().get(0), RegionEditor.Mode.COMMENT)));
            ContextMenus.open(GraphPanel.this.context(), rootX, rootY, entries);
            return true;
        }
    }
}
