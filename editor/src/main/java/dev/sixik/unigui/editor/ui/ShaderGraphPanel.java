package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.graph.*;
import dev.sixik.unigui.widgets.graph.node.*;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.SessionChange;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.GraphFragments;
import dev.sixik.unigui.xaml.logic.node.NodeRegistry;
import dev.sixik.unigui.xaml.logic.node.NodeType.Pin;
import dev.sixik.unigui.xaml.shader.*;

import java.util.*;

/**
 * Полотно графа шейдера ({@code ShaderGraph.Graph}). Устроено как граф компонента: документ — единственный источник
 * истины, жесты полотна становятся правками {@link ShaderGraphEdits} с историей отмены, а отмена и правка текста
 * перестраивают полотно.
 *
 * <p>Палитра ({@link ShaderGraphCatalog}) зависит от цели и версии: {@code Input.*} — по встроенному значению цели,
 * {@code Parameter.*} — по параметру, ноды, которым нужна другая версия или цель, подписаны причиной и не ставятся.
 * Ошибка ноды видна на ней самой и попадает в Output Log. Идентификатор полотна — {@code shader.graph.view}.</p>
 */
final class ShaderGraphPanel extends SessionPanel {
    /**
     * Идентификатор панели.
     */
    static final String ID = "shaderGraph";

    private static final int ERROR_LEVEL = 2;
    private static final int PALETTE_ROWS = 14;
    private static final int COMMENT_COLOR = 0xFFB4B4B4;

    private final ComponentView componentView;
    private final NodeGraph graph = new ShaderCanvas();
    private final Label problem = new Label("");
    /**
     * Записи палитры по ключу типа в полотне.
     */
    private final Map<String, ShaderGraphCatalog.Entry> entries = new LinkedHashMap<>();
    /**
     * Запись, по которой палитра только что создала ноду; к событию добавления она становится правкой.
     */
    private final Map<String, ShaderGraphCatalog.Entry> spawned = new LinkedHashMap<>();
    /**
     * Ошибки, уже записанные в журнал: одна и та же не пишется на каждую перестройку.
     */
    private Set<String> logged = new LinkedHashSet<>();
    private ShaderGraphCompiler.Report report;
    private boolean syncing;
    private boolean applying;
    private boolean framePending = true;
    private String rejection = "";

    ShaderGraphPanel(ComponentView componentView) {
        this.componentView = componentView;
    }

    private static String title(GraphDefinition.Node node, dev.sixik.unigui.xaml.logic.node.NodeType type) {
        if (node.type().startsWith("Input.") || node.type().startsWith("Parameter.")) {
            return node.type().substring(node.type().indexOf('.') + 1);
        }
        return type == null ? node.type() : type.title();
    }

    private static String label(dev.sixik.unigui.xaml.logic.node.NodeType.Pin pin) {
        String id = pin.id();
        if (id.length() <= 3 && id.chars().allMatch(Character::isLetter) && !id.equals("out") && !id.equals("in")) {
            return id.toUpperCase(java.util.Locale.ROOT); // uv, rgb, a — сокращения
        }
        return id.isEmpty() ? "" : Character.toUpperCase(id.charAt(0)) + id.substring(1);
    }

    /**
     * У значения без провода есть поле: число, цвет или набор чисел через запятую.
     */
    private static boolean editable(String type) {
        return ShaderTypes.size(type) > 0;
    }

    /**
     * @return {@code true}, если значение пина выбирается палитрой цвета: цвет или vec3 с именем Color
     */
    static boolean colorPin(String type, String pin, String text) {
        return type.equals(ShaderTypes.COLOR) || (type.equals(ShaderTypes.VEC3) || type.equals(ShaderTypes.VEC4))
                && (pin.equalsIgnoreCase("color") || text != null && text.trim().startsWith("#"));
    }

    private static ValueEditor pinEditor(String type, String pin, String text) {
        try {
            if (type.equals(ShaderTypes.FLOAT)) {
                return ValueEditors.number(text == null || text.isBlank() ? 0.0 : Double.parseDouble(text.trim()));
            }
            if (colorPin(type, pin, text) && (text == null || text.isBlank() || text.trim().startsWith("#"))) {
                return ValueEditors.color(text == null || text.isBlank() ? 0xFFFFFFFF : ShaderGraphDocument.color(text.trim()));
            }
        } catch (RuntimeException notTyped) {
            // значение, которое типовой редактор не читает, правится текстом
        }
        return ValueEditors.text(text == null ? "" : text);
    }

    /**
     * Цвет шапки по группе: входы красные, математика зелёная, цвет оранжевый, узоры синие.
     */
    private static int colorOf(String id, dev.sixik.unigui.xaml.logic.node.NodeType type) {
        int declared = type == null ? 0 : type.color();
        if (declared != 0) return declared;
        String category = type == null ? "" : type.category();
        if (id.equals(ShaderGraphCompiler.OUTPUT)) return 0xFF5B2E91;
        if (id.startsWith("Input.") || id.startsWith("Parameter.") || category.startsWith("Input")) return 0xFF961212;
        if (category.startsWith("Math") || category.startsWith("Vector")) return 0xFF4F8545;
        if (category.startsWith("Color")) return 0xFFA3561C;
        return 0xFF2C6A94;
    }

    /**
     * Цвета пинов: у каждого типа GLSL свой, как в Shader Graph Unity.
     */
    static int pinColor(String type) {
        if (type == null) return 0xFF9A9A9A;
        return switch (type) {
            case ShaderTypes.FLOAT -> 0xFF84E4E7;
            case ShaderTypes.VEC2 -> 0xFF9AEF92;
            case ShaderTypes.VEC3 -> 0xFFF6FF9A;
            case ShaderTypes.VEC4 -> 0xFFFBCBF4;
            case ShaderTypes.COLOR -> 0xFFFF9BE0;
            case ShaderTypes.TEXTURE -> 0xFFFF8B8B;
            case ShaderTypes.MAT3, ShaderTypes.MAT4 -> 0xFF8FC1DF;
            default -> 0xFF9A9A9A;
        };
    }

    // ------------------------------------------------------------------ документ → полотно

    private static NodeStyle nodeStyle() {
        return new NodeStyle().bodyColor(0xE80E0F10).cornerRadius(7.0f).headerHeight(22.0f).headerFade(true)
                .rowHeight(20.0f).padding(7.0f).pinInset(11.0f).minWidth(110.0f);
    }

    private static String endpoint(NodeGraphPortRef ref) {
        return ref.itemId() + "." + ref.portId();
    }

    private static boolean typing(Widget target) {
        return target instanceof dev.sixik.unigui.widgets.interaction.TextInput
                || target instanceof dev.sixik.unigui.widgets.interaction.TextArea
                || target instanceof dev.sixik.unigui.widgets.interaction.NumberField;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Shader Graph";
    }

    @Override
    public dev.sixik.unigui.api.render.UiIcon icon() {
        return EditorIcons.SHADER;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.CENTER;
    }

    @Override
    protected Widget build(EditorContext editorContext) {
        VBox root = new VBox();
        root.layout(style -> style.sizePercent(100.0f, 100.0f));
        graph.id("shader.graph.view");
        styleCanvas();
        graph.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).widthPercent(100.0f));
        graph.keyboardEditingEnabled(false);
        graph.nodePaletteEnabled(true);
        graph.snapToGrid(true);
        graph.controls(NodeGraphControls.UNREAL);
        graph.focusable(true);
        graph.connectionPolicy(this::policy);
        graph.onItemAdded(event -> {
            if (!syncing) added(event.itemId());
        });
        graph.onConnectionRemoved(event -> {
            if (!syncing)
                commitOrRebuild(ShaderGraphEdits.disconnect(root(), endpoint(event.from()), endpoint(event.to())));
        });
        graph.onItemRemoved(event -> {
            if (!syncing) commitOrRebuild(ShaderGraphEdits.removeNode(root(), event.itemId()));
        });
        graph.onItemMoveEnded(event -> {
            if (!syncing) moved();
        });
        graph.onValueChanged(event -> {
            if (!syncing) valueChanged(event.itemId(), event.portId(), event.serialized());
        });
        graph.on(KeyPressedEvent.TYPE, event -> {
            if (event.phase() == dev.sixik.unigui.api.event.EventPhase.CAPTURE || typing(event.target())) return;
            if (event.keyCode() == KeyCodes.DELETE || event.keyCode() == KeyCodes.BACKSPACE) {
                deleteSelection();
                event.cancel();
            } else if (shortcut(event)) {
                event.cancel();
            }
        });
        problem.color(EditorStyles.ERROR_RED);
        problem.layout(style -> style.flexShrink(0.0f).margin(6.0f, 2.0f));
        problem.visibility(dev.sixik.unigui.api.widget.Visibility.COLLAPSED);
        dev.sixik.unigui.widgets.display.CanvasWidget probe = new dev.sixik.unigui.widgets.display.CanvasWidget();
        probe.layout(style -> style.size(0.0f, 0.0f).flexShrink(0.0f));
        probe.onDraw(draw -> {
            frameOnce();
            revealNode();
        });
        componentView.onReveal(this::revealNode);
        root.addChild(graph);
        root.addChild(problem);
        root.addChild(probe);
        root.applyQueuedMutations();
        EditorStyles.apply(root);
        return root;
    }

    @Override
    protected void bound(EditorSession next) {
        rejection = "";
        logged = new LinkedHashSet<>();
        framePending = true;
        graph.clearSelection();
        rebuild();
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case DOCUMENT_CHANGED -> {
                if (!applying) {
                    rejection = "";
                    rebuild();
                } else {
                    refreshIssues();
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

    private UiNode root() {
        UiNode root = session().map(session -> session.document().root()).orElse(null);
        return ShaderGraphEdits.isShaderGraph(root) ? root : null;
    }

    /**
     * @return имя шейдера для сообщений: заголовок документа
     */
    private String shaderName() {
        return context().document().map(document -> document.title()).orElse("shader");
    }

    private ShaderTarget target(UiNode root) {
        return ShaderTargets.find(ShaderGraphEdits.setting(root, "Target").orElse(ShaderGraphDocument.DEFAULT_TARGET))
                .orElse(null);
    }

    private int version(UiNode root) {
        try {
            return Integer.parseInt(ShaderGraphEdits.setting(root, "Version")
                    .orElse(Integer.toString(ShaderGraphDocument.DEFAULT_VERSION)).trim());
        } catch (NumberFormatException wrong) {
            return ShaderGraphDocument.DEFAULT_VERSION;
        }
    }

    void rebuild() {
        UiNode root = root();
        List<String> selected = new ArrayList<>(graph.selectedItemIds());
        syncing = true;
        try {
            graph.clearItems();
            graph.clearRegions();
            graph.nodeTypes().clear();
            entries.clear();
            if (root == null) {
                report = null;
                showProblem(session().isPresent() ? "This document is not a shader graph" : "");
                return;
            }
            GraphDefinition definition;
            try {
                definition = ShaderGraphEdits.read(root);
            } catch (RuntimeException failure) {
                showProblem(failure.getMessage());
                return;
            }
            report = ShaderGraphEdits.analyze(shaderName(), root);
            registerTypes(root, definition);
            for (GraphDefinition.Node node : definition.nodes()) graph.addItem(item(node));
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
                if (graph.port(from) == null || graph.port(to) == null) continue;
                try {
                    graph.addConnection("w" + index++, from, to);
                } catch (IllegalArgumentException ignored) {
                    // провод не тех типов: ошибка уже показана на ноде
                }
            }
            graph.history().clear();
            for (String id : selected) if (graph.item(id) != null) graph.selectItem(graph.item(id), true);
        } finally {
            syncing = false;
        }
        publish();
    }

    /**
     * Ошибки нод после правки, которую полотно уже показывает: перестраивать его незачем.
     */
    private void refreshIssues() {
        UiNode root = root();
        if (root == null) return;
        report = ShaderGraphEdits.analyze(shaderName(), root);
        for (NodeGraphItem item : graph.items()) {
            Optional<ShaderGraphCompiler.Problem> found = report.problem(item.id());
            item.issues(found.isPresent() ? ERROR_LEVEL : 0, found.map(problem -> List.of(problem.message())).orElse(List.of()));
        }
        publish();
    }

    /**
     * Показывает первую ошибку под полотном и пишет новые в журнал.
     */
    private void publish() {
        List<ShaderGraphCompiler.Problem> all = report == null ? List.of() : report.all();
        Set<String> now = new LinkedHashSet<>();
        for (ShaderGraphCompiler.Problem found : all) {
            String line = found.message();
            now.add(line);
            if (!logged.contains(line)) {
                componentView.log().add(OutputLog.Kind.ERROR, shaderName(), line, found.nodeId() == null ? "" : found.nodeId());
            }
        }
        logged = now;
        showProblem(!rejection.isEmpty() ? rejection : all.isEmpty() ? "" : all.get(0).message());
    }

    private NodeGraphItem item(GraphDefinition.Node node) {
        var type = NodeRegistry.find(ShaderGraphNodes.class, node.type()).orElse(null);
        String title = title(node, type);
        List<Pin> pins = report.pins().get(node.id());
        Optional<ShaderGraphCompiler.Problem> issue = report.problem(node.id());
        if (pins == null) {
            NodeGraphItem broken = NodeBuilder.node(node.id()).at(node.x(), node.y()).type(node.type())
                    .style(nodeStyle()).color(0xFF8E3434).header(title).build();
            broken.issues(ERROR_LEVEL, List.of(issue.map(ShaderGraphCompiler.Problem::message)
                    .orElse("This node cannot be described")));
            return broken;
        }
        NodeBuilder builder = NodeBuilder.node(node.id()).at(node.x(), node.y()).type(node.type()).style(nodeStyle())
                .color(colorOf(node.type(), type)).header(title, header -> header.collapsible(false));
        if (type != null) {
            for (String attribute : type.attributeNames()) {
                if (pins.stream().anyMatch(pin -> pin.input() && pin.id().equals(attribute))) continue;
                builder.widget("attr:" + attribute, attributeRow(node, attribute, type.attributeOptions(attribute)));
            }
        }
        List<Pin> inputs = pins.stream().filter(pin -> pin.input()).toList();
        List<Pin> outputs = pins.stream().filter(pin -> !pin.input()).toList();
        for (int i = 0; i < Math.max(inputs.size(), outputs.size()); i++) {
            var in = i < inputs.size() ? inputs.get(i) : null;
            var out = i < outputs.size() ? outputs.get(i) : null;
            registerPin(in);
            registerPin(out);
            PortRowModule row = PortRowModule.row(in == null ? null : in.id(), in == null ? "" : label(in),
                    in == null ? null : in.type(), out == null ? null : out.id(),
                    out == null || outputs.size() == 1 && !node.type().equals(ShaderGraphCompiler.OUTPUT) ? "" : label(out),
                    out == null ? null : out.type());
            if (in != null && editable(in.type())) {
                String value = node.attributes().getOrDefault(in.id(),
                        type == null ? null : type.initialInputs().get(in.id()));
                row.editor(pinEditor(in.type(), in.id(), value));
                row.stretchInline(false);
            }
            builder.module(row);
        }
        NodeGraphItem built = builder.build();
        issue.ifPresent(found -> built.issues(ERROR_LEVEL, List.of(found.message())));
        for (var module : built.modules()) for (Widget child : module.widgets()) EditorStyles.apply(child);
        return built;
    }

    private Widget attributeRow(GraphDefinition.Node node, String attribute, List<String> options) {
        HBox row = new HBox();
        row.spacing(4.0f);
        Label name = new Label(attribute);
        name.color(EditorStyles.TEXT_LABEL);
        name.layout(style -> style.height(EditorStyles.ROW_HEIGHT));
        row.addChild(name);
        String current = node.attributes().getOrDefault(attribute, "");
        if (options.isEmpty()) {
            TextField field = new TextField(current);
            field.id("shader.attr." + node.id() + "." + attribute);
            field.layout(style -> style.width(70.0f));
            field.onTextChanged(event -> {
                if (!syncing) commit(ShaderGraphEdits.setAttribute(root(), node.id(), attribute,
                        field.text().isEmpty() ? null : field.text()));
            });
            row.addChild(field);
        } else {
            List<String> items = new ArrayList<>(options);
            if (!current.isEmpty() && !items.contains(current)) items.add(0, current);
            ComboBox combo = new ComboBox();
            combo.id("shader.attr." + node.id() + "." + attribute);
            combo.items(items);
            combo.silentSelectedIndex(Math.max(0, items.indexOf(current)));
            combo.layout(style -> style.width(80.0f));
            combo.onSelectionChanged(event -> {
                int index = combo.selectedIndex();
                if (syncing || index < 0) return;
                // От настройки зависят пины (Count у градиента): полотно строится заново.
                if (commit(ShaderGraphEdits.setAttribute(root(), node.id(), attribute, items.get(index)))) rebuild();
            });
            row.addChild(combo);
        }
        row.applyQueuedMutations();
        return row;
    }

    // ------------------------------------------------------------------ палитра

    private void registerPin(dev.sixik.unigui.xaml.logic.node.NodeType.Pin pin) {
        if (pin == null || graph.portTypes().has(pin.type())) return;
        graph.portTypes().register(PortType.data(pin.type(), pinColor(pin.type())).shape(PortShape.PIN));
    }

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
        graph.minimapEnabled(false);
        for (String type : ShaderTypes.ALL)
            graph.portTypes().register(PortType.data(type, pinColor(type)).shape(PortShape.PIN));
    }

    private void registerTypes(UiNode root, GraphDefinition definition) {
        ShaderTarget target = target(root);
        if (target == null) return;
        boolean hasOutput = definition.nodes().stream().anyMatch(node -> node.type().equals(ShaderGraphCompiler.OUTPUT));
        List<dev.sixik.unigui.xaml.shader.ShaderParameter> parameters = ShaderGraphEdits.parameters(root);
        for (ShaderGraphCatalog.Entry entry : ShaderGraphCatalog.entries(target, version(root), parameters, hasOutput)) {
            String key = entry.type().replace('.', '_');
            entries.put(key, entry);
            String title = entry.available() ? entry.title() : entry.title() + "  (unavailable)";
            graph.nodeTypes().register(NodeType.of(key, title, entry.category(), proposed -> {
                UiNode current = root();
                String itemId = current == null ? proposed.replace('-', '_') : ShaderGraphEdits.freshId(current, entry.type());
                spawned.put(itemId, entry);
                GraphDefinition.Node node = new GraphDefinition.Node(itemId, entry.type(), entry.attributes(), 0, 0,
                        dev.sixik.unigui.xaml.SourceLocation.UNKNOWN);
                return NodeBuilder.node(itemId).type(entry.type()).style(nodeStyle())
                        .color(colorOf(entry.type(), NodeRegistry.find(ShaderGraphNodes.class, entry.type()).orElse(null)))
                        .header(title(node, NodeRegistry.find(ShaderGraphNodes.class, entry.type()).orElse(null))).build();
            }).description(entry.available() ? entry.category() : entry.reason()));
        }
    }

    /**
     * @return записи палитры текущего документа; нужны тестам
     */
    List<ShaderGraphCatalog.Entry> paletteEntries() {
        return List.copyOf(entries.values());
    }

    private void added(String itemId) {
        ShaderGraphCatalog.Entry entry = spawned.remove(itemId);
        NodeGraphItem item = graph.item(itemId);
        UiNode root = root();
        if (entry == null || item == null || root == null) return;
        if (!entry.available()) {
            rejection = entry.title() + ": " + entry.reason();
            rebuild();
            return;
        }
        commit(ShaderGraphEdits.addNode(root, itemId, entry.type(), entry.attributes(), item.x(), item.y()));
        rebuild(); // пины новой ноды знает только разбор документа
    }

    // ------------------------------------------------------------------ полотно → документ

    /**
     * Ставит ноду из палитры.
     *
     * @param type тип
     * @param x    положение
     * @param y    положение
     * @return идентификатор или пусто, если правка отклонена
     */
    Optional<String> spawn(String type, float x, float y) {
        UiNode root = root();
        if (root == null) return Optional.empty();
        ShaderGraphCatalog.Entry entry = entries.values().stream().filter(known -> known.type().equals(type)).findFirst()
                .orElse(new ShaderGraphCatalog.Entry(type, type, "", Map.of(), ""));
        if (!entry.available()) {
            rejection = entry.title() + ": " + entry.reason();
            showProblem(rejection);
            return Optional.empty();
        }
        String id = ShaderGraphEdits.freshId(root, type);
        boolean done = commit(ShaderGraphEdits.addNode(root, id, type, entry.attributes(), x, y));
        rebuild();
        return done ? Optional.of(id) : Optional.empty();
    }

    /**
     * Создаёт ноду из палитры провода и подключает её одной правкой отмены.
     *
     * @param own   пин новой ноды; {@code null} — нода встаёт без провода
     * @param input {@code true}, если провод тянули из входа
     */
    private void addOnWire(ShaderGraphCatalog.Entry entry, String own, NodeGraphPortRef pin, boolean input, float x, float y) {
        UiNode root = root();
        EditorSession session = session().orElse(null);
        if (root == null || session == null) return;
        if (!entry.available()) {
            rejection = entry.title() + ": " + entry.reason();
            showProblem(rejection);
            return;
        }
        String id = ShaderGraphEdits.freshId(root, entry.type());
        applying = true;
        try {
            session.transaction("Add node", () -> {
                if (!session.apply(ShaderGraphEdits.addNode(root(), id, entry.type(), entry.attributes(), x, y)))
                    return false;
                if (own != null) {
                    String created = id + "." + own;
                    session.apply(input ? ShaderGraphEdits.connect(root(), created, endpoint(pin))
                            : ShaderGraphEdits.connect(root(), endpoint(pin), created));
                }
                return true;
            });
        } finally {
            applying = false;
        }
        refreshIssues();
        rebuild();
        NodeGraphItem item = graph.item(id);
        if (item != null) {
            graph.clearSelection();
            graph.selectItem(item, true);
        }
    }

    private NodeGraphConnectionValidation policy(NodeGraph view, NodeGraphPortRef from, NodeGraphPortRef to) {
        if (from == null || to == null || from.empty() || to.empty())
            return NodeGraphConnectionValidation.invalid("Missing port");
        NodeGraphPort source = view.port(from);
        NodeGraphPort target = view.port(to);
        if (source == null || target == null) return NodeGraphConnectionValidation.invalid("Port not found");
        if (syncing) return NodeGraphConnectionValidation.accepted();
        if (source.kind() != NodeGraphPortKind.OUTPUT || target.kind() != NodeGraphPortKind.INPUT) {
            return NodeGraphConnectionValidation.invalid("A wire goes from an output to an input");
        }
        if (!ShaderTypes.assignable(source.type(), target.type())) {
            return NodeGraphConnectionValidation.invalid(source.type() + " cannot go into " + target.type()
                    + (ShaderTypes.size(source.type()) > 0 && ShaderTypes.size(target.type()) > 0 ? "; use Combine" : ""));
        }
        UiNode root = root();
        EditorSession session = session().orElse(null);
        if (root == null || session == null) return NodeGraphConnectionValidation.invalid("No document");
        Optional<String> reason = ShaderGraphEdits.connect(root, endpoint(from), endpoint(to)).check(session.schema());
        return reason.map(NodeGraphConnectionValidation::invalid).orElseGet(NodeGraphConnectionValidation::accepted);
    }

    /**
     * Соединяет пины правкой документа.
     *
     * @param from выход {@code нода.пин}
     * @param to   вход {@code нода.пин}
     * @return {@code true}, если правка принята
     */
    boolean connect(String from, String to) {
        UiNode root = root();
        if (root == null) return false;
        boolean done = commit(ShaderGraphEdits.connect(root, from, to));
        rebuild(); // типы пинов следуют за проводом
        return done;
    }

    private void moved() {
        UiNode root = root();
        if (root == null) return;
        GraphDefinition definition = ShaderGraphEdits.read(root);
        Map<String, float[]> positions = new LinkedHashMap<>();
        for (GraphDefinition.Node node : definition.nodes()) {
            NodeGraphItem item = graph.item(node.id());
            if (item != null && (item.x() != node.x() || item.y() != node.y())) {
                positions.put(node.id(), new float[]{item.x(), item.y()});
            }
        }
        List<GraphDefinition.Comment> comments = new ArrayList<>();
        for (GraphDefinition.Comment comment : definition.comments()) {
            NodeGraphRegion region = graph.region(comment.id());
            if (region == null) continue;
            GraphDefinition.Comment now = new GraphDefinition.Comment(comment.id(), region.title(), region.x(),
                    region.y(), region.width(), region.height());
            if (!now.equals(comment)) comments.add(now);
        }
        if (!positions.isEmpty() || !comments.isEmpty()) commit(ShaderGraphEdits.arrange(root, positions, comments));
    }

    private void valueChanged(String itemId, String pin, String text) {
        UiNode root = root();
        if (root == null) return;
        NodeGraphItem item = graph.item(itemId);
        NodeGraphPort port = item == null ? null : item.port(pin);
        String value = text;
        // Палитра цвета пишет #AARRGGBB, а документ хранит #RRGGBBAA; непрозрачный цвет короче.
        if (port != null && text != null && text.length() == 9 && text.startsWith("#")) {
            boolean opaque = text.substring(1, 3).equalsIgnoreCase("FF") || port.type().equals(ShaderTypes.VEC3);
            value = opaque ? "#" + text.substring(3) : "#" + text.substring(3) + text.substring(1, 3);
        }
        if (port != null && port.type().equals(ShaderTypes.FLOAT) && value != null && value.endsWith(".0")) {
            value = value.substring(0, value.length() - 2);
        }
        commit(ShaderGraphEdits.setAttribute(root, itemId, pin, value == null || value.isEmpty() ? null : value));
    }

    private void deleteSelection() {
        UiNode root = root();
        EditorSession session = session().orElse(null);
        if (root == null || session == null) return;
        List<String> wires = new ArrayList<>(graph.selectedConnectionIds());
        List<String> nodes = new ArrayList<>(graph.selectedItemIds());
        List<String> comments = graph.selectedRegions().stream().map(NodeGraphRegion::id).toList();
        if (wires.isEmpty() && nodes.isEmpty() && comments.isEmpty()) return;
        applying = true;
        try {
            session.transaction("Delete selection", () -> {
                for (String id : wires) {
                    NodeGraphConnection wire = graph.connection(id);
                    if (wire != null)
                        session.apply(ShaderGraphEdits.disconnect(root(), endpoint(wire.from()), endpoint(wire.to())));
                }
                for (String id : nodes) session.apply(ShaderGraphEdits.removeNode(root(), id));
                for (String id : comments) session.apply(ShaderGraphEdits.removeComment(root(), id));
                return true;
            });
        } finally {
            applying = false;
        }
        rebuild();
    }

    private void commitOrRebuild(Edit edit) {
        if (!commit(edit)) rebuild();
    }

    // ------------------------------------------------------------------ клавиши, буфер обмена

    /**
     * Применяет правку без перестройки полотна: оно уже показывает результат жеста.
     */
    private boolean commit(Edit edit) {
        EditorSession session = session().orElse(null);
        if (session == null || edit == null) return false;
        applying = true;
        boolean done;
        try {
            done = session.apply(edit);
        } finally {
            applying = false;
        }
        if (done) {
            rejection = "";
        } else {
            var found = session.diagnostics(EditorSession.Channel.EDIT);
            rejection = found.isEmpty() ? "The edit was rejected" : found.get(0).message();
        }
        refreshIssues();
        return done;
    }

    private boolean shortcut(KeyPressedEvent event) {
        boolean control = KeyModifiers.has(event.modifiers(), KeyModifiers.CONTROL);
        if (!control) {
            if (event.keyCode() == KeyCodes.HOME) {
                frame();
                return true;
            }
            if (event.keyCode() == KeyCodes.C) {
                addComment();
                return true;
            }
            return false;
        }
        switch (event.keyCode()) {
            case KeyCodes.A -> graph.selectAllItems();
            case KeyCodes.C -> copySelection();
            case KeyCodes.X -> {
                copySelection();
                deleteSelection();
            }
            case KeyCodes.V -> paste(clipboard(), graph.pointerWorldX(), graph.pointerWorldY());
            case KeyCodes.D -> duplicate();
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * @return выбранные ноды и рамки текстом
     */
    String selectionText() {
        UiNode root = root();
        if (root == null) return "";
        List<String> ids = new ArrayList<>(graph.selectedItemIds());
        for (NodeGraphRegion region : graph.selectedRegions()) ids.add(region.id());
        return ShaderGraphEdits.copy(root, ids);
    }

    private String clipboard() {
        var ui = graph.uiContext();
        return ui == null ? "" : ui.clipboard().getText();
    }

    private void copySelection() {
        String text = selectionText();
        var ui = graph.uiContext();
        if (!text.isEmpty() && ui != null) ui.clipboard().setText(text);
    }

    private void duplicate() {
        String text = selectionText();
        if (text.isEmpty()) return;
        float left = (float) graph.selectedItemIds().stream().mapToDouble(id -> graph.item(id).x()).min().orElse(0.0);
        float top = (float) graph.selectedItemIds().stream().mapToDouble(id -> graph.item(id).y()).min().orElse(0.0);
        paste(text, left + 32.0f, top + 32.0f);
    }

    /**
     * Вставляет кусок графа и выбирает вставленное.
     *
     * @param text текст из {@link #selectionText()}
     * @param x    левый край
     * @param y    верхний край
     */
    void paste(String text, float x, float y) {
        UiNode root = root();
        if (root == null) return;
        Optional<ShaderGraphEdits.Pasted> pasted = ShaderGraphEdits.paste(root, text, x, y);
        if (pasted.isEmpty()) return;
        boolean done = commit(pasted.get().edit());
        rebuild();
        if (!done) return;
        graph.clearSelection();
        for (String id : pasted.get().ids()) {
            if (graph.item(id) != null) graph.selectItem(graph.item(id), true);
            else if (graph.region(id) != null) graph.selectRegion(graph.region(id), true);
        }
    }

    /**
     * Комментарий вокруг выбранного, как в Blueprint: рамка берёт нарисованный размер нод (у нод с авто-размером
     * заданный размер другой) и выбранные комментарии; без выбора — комментарий у указателя. Название сразу правится.
     */
    void addComment() {
        UiNode root = root();
        if (root == null) return;
        String id = "Comment_1";
        for (int i = 2; graph.region(id) != null; i++) id = "Comment_" + i;
        float left = Float.MAX_VALUE, top = Float.MAX_VALUE, right = -Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
        for (String item : graph.selectedItemIds()) {
            NodeGraphItem node = graph.item(item);
            left = Math.min(left, node.x());
            top = Math.min(top, node.y());
            right = Math.max(right, node.x() + node.arrangedWidth());
            bottom = Math.max(bottom, node.y() + node.arrangedHeight());
        }
        for (NodeGraphRegion region : graph.selectedRegions()) {
            left = Math.min(left, region.x());
            top = Math.min(top, region.y());
            right = Math.max(right, region.x() + region.width());
            bottom = Math.max(bottom, region.y() + region.height());
        }
        boolean around = right > -Float.MAX_VALUE;
        float x = around ? left - 16.0f : graph.pointerWorldX();
        float y = around ? top - 16.0f - NodeGraphRegion.HEADER_HEIGHT : graph.pointerWorldY();
        if (!around) {
            right = x + 304.0f;
            bottom = y + 112.0f;
        }
        commit(ShaderGraphEdits.addComment(root, new GraphDefinition.Comment(id, "Comment", Math.round(x), Math.round(y),
                Math.round(right + 16.0f - x), Math.round(bottom + 16.0f - y))));
        rebuild();
        NodeGraphRegion region = graph.region(id);
        if (region == null) return;
        graph.clearSelection();
        graph.selectRegion(region);
        graph.openRegionEditor(region, dev.sixik.unigui.widgets.graph.RegionEditor.Mode.TITLE);
    }

    // ------------------------------------------------------------------ вид

    private void frameOnce() {
        if (!framePending || graph.layoutBounds().width() <= 0.0f || graph.items().isEmpty()) return;
        framePending = false;
        frame();
    }

    private void frame() {
        if (graph.selectedItemIds().isEmpty()) graph.frameAll();
        else graph.frameSelection();
        var view = graph.viewport();
        if (view.zoom() > 1.0f) {
            var bounds = graph.layoutBounds();
            float scale = 1.0f / view.zoom();
            graph.viewport(bounds.width() * 0.5f - (bounds.width() * 0.5f - view.x()) * scale,
                    bounds.height() * 0.5f - (bounds.height() * 0.5f - view.y()) * scale, 1.0f);
        }
    }

    private void revealNode() {
        if (root() == null) return;
        String id = componentView.revealing().orElse(null);
        NodeGraphItem item = id == null ? null : graph.item(id);
        if (item == null) return;
        graph.selectItem(id);
        var bounds = graph.layoutBounds();
        if (bounds.width() <= 0.0f) return;
        componentView.revealed();
        framePending = false;
        float zoom = graph.viewport().zoom();
        graph.viewport(bounds.width() * 0.5f - (item.x() + item.width() * 0.5f) * zoom,
                bounds.height() * 0.4f - (item.y() + item.height() * 0.5f) * zoom, zoom);
    }

    private void showProblem(String text) {
        problem.text(text == null ? "" : text);
        problem.visibility(text == null || text.isEmpty() ? dev.sixik.unigui.api.widget.Visibility.COLLAPSED
                : dev.sixik.unigui.api.widget.Visibility.VISIBLE);
    }

    /**
     * @return текст под полотном; нужен тестам
     */
    String problemText() {
        return problem.text();
    }

    /**
     * @return полотно; нужно тестам
     */
    NodeGraph view() {
        return graph;
    }

    /**
     * @return последний разбор документа или {@code null}
     */
    ShaderGraphCompiler.Report report() {
        return report;
    }

    /**
     * Полотно, провода которого меняет только документ.
     */
    private final class ShaderCanvas extends NodeGraph {
        private final Label watermark = new Label("SHADER GRAPH").textAlignment(dev.sixik.unigui.api.layout.Alignment.END);
        private NodePalette actions;

        ShaderCanvas() {
            watermark.richText(watermark.richText().withTextStyle(34.0f, null, null));
            watermark.color(MutableColor.rgba255(255, 255, 255, 18));
        }

        @Override
        public NodePalette nodePalette() {
            if (actions == null)
                actions = new NodePalette(nodeTypes(), PALETTE_ROWS).blueprintLook().caption("Shader nodes");
            return actions;
        }

        @Override
        public void dispose() {
            if (actions != null) actions.close();
            super.dispose();
        }

        /**
         * Слой оверлеев: предок полотна, а если полотно ещё не в окне — слой редактора.
         */
        @Override
        protected dev.sixik.unigui.widgets.feedback.OverlayLayer overlayHost() {
            var host = super.overlayHost();
            return host != null ? host : ShaderGraphPanel.this.context().service(dev.sixik.unigui.widgets.feedback.OverlayLayer.class)
                    .orElse(null);
        }

        @Override
        public boolean openNodePaletteFromPort(NodeGraphPortRef from, float rootX, float rootY) {
            return openWirePalette(from, false, rootX, rootY);
        }

        @Override
        public boolean openNodePaletteToPort(NodeGraphPortRef to, float rootX, float rootY) {
            return openWirePalette(to, true, rootX, rootY);
        }

        /**
         * Палитра для провода, отпущенного на пустом месте: «Context Sensitive» оставляет ноды, у которых есть пин
         * под этот провод. Выбранная нода встаёт в точке и сразу подключается.
         */
        private boolean openWirePalette(NodeGraphPortRef pin, boolean input, float rootX, float rootY) {
            var layer = overlayHost();
            UiNode root = root();
            NodeGraphPort port = port(pin);
            if (layer == null || root == null || port == null) return false;
            float x = (rootX - layoutBounds().x() - viewport().x()) / viewport().zoom();
            float y = (rootY - layoutBounds().y() - viewport().y()) / viewport().zoom();
            List<Map.Entry<String, ShaderGraphCatalog.Entry>> listed = List.copyOf(entries.entrySet());
            List<List<dev.sixik.unigui.xaml.logic.node.NodeType.Pin>> pins = ShaderGraphCatalog.pins(root,
                    listed.stream().map(Map.Entry::getValue).toList());
            var types = new dev.sixik.unigui.widgets.graph.node.NodeTypeRegistry();
            Map<String, String> fitting = new LinkedHashMap<>();
            for (int i = 0; i < listed.size(); i++) {
                String key = listed.get(i).getKey();
                ShaderGraphCatalog.Entry entry = listed.get(i).getValue();
                String own = input ? ShaderGraphCatalog.outputFor(entry, pins.get(i), port.type())
                        : ShaderGraphCatalog.inputFor(entry, pins.get(i), port.type());
                if (own != null && entry.available()) fitting.put(key, own);
                String title = entry.available() ? entry.title() : entry.title() + "  (unavailable)";
                types.register(NodeType.of(key, title, entry.category(), NodeGraphItem::new)
                        .description(entry.available() ? entry.category() : entry.reason()));
            }
            NodePalette opened = new NodePalette(types, PALETTE_ROWS).blueprintLook()
                    .caption("Nodes " + (input ? "providing a(n) " : "taking a(n) ") + port.type())
                    .contextSensitive(candidate -> fitting.containsKey(candidate.id()));
            opened.expandAll(true).onPick(picked -> {
                ShaderGraphCatalog.Entry entry = entries.get(picked.id());
                if (entry != null) addOnWire(entry, fitting.get(picked.id()), pin, input, input ? x - 160.0f : x, y);
            });
            layer.applyQueuedMutations();
            layer.addOverlay(opened);
            opened.openAt(rootX, rootY);
            return true;
        }

        @Override
        protected NodeGraphConnection connectDragged(NodeGraphPortRef from, NodeGraphPortRef to) {
            connect(endpoint(from), endpoint(to));
            return null;
        }

        @Override
        public boolean breakLinks(NodeGraphPortRef ref) {
            List<NodeGraphPortRef> others = linkedTo(ref);
            if (others.isEmpty()) return false;
            EditorSession session = session().orElse(null);
            if (session == null) return false;
            applying = true;
            try {
                session.transaction("Break links", () -> {
                    for (NodeGraphPortRef other : others) {
                        boolean output = port(ref).kind() == NodeGraphPortKind.OUTPUT;
                        session.apply(ShaderGraphEdits.disconnect(root(), endpoint(output ? ref : other),
                                endpoint(output ? other : ref)));
                    }
                    return true;
                });
            } finally {
                applying = false;
            }
            rebuild();
            return true;
        }

        @Override
        public void breakLink(NodeGraphConnection connection) {
            if (connection == null) return;
            commit(ShaderGraphEdits.disconnect(root(), endpoint(connection.from()), endpoint(connection.to())));
            rebuild();
        }

        @Override
        protected String portHint(NodeGraphPortRef ref, NodeGraphPort port) {
            return label(new dev.sixik.unigui.xaml.logic.node.NodeType.Pin(port.id(), true, port.type(), false))
                    + ": " + port.type();
        }

        @Override
        public boolean openNodeMenu(float rootX, float rootY) {
            boolean any = !graph.selectedItemIds().isEmpty();
            ContextMenus.open(ShaderGraphPanel.this.context(), rootX, rootY, List.of(
                    ContextMenus.Entry.of("Copy", "Ctrl+C", any, ShaderGraphPanel.this::copySelection),
                    ContextMenus.Entry.of("Duplicate", "Ctrl+D", any, ShaderGraphPanel.this::duplicate),
                    ContextMenus.Entry.of("Delete", "Delete", any, ShaderGraphPanel.this::deleteSelection),
                    ContextMenus.Entry.separator(),
                    ContextMenus.Entry.of("Add Comment", "C", true, ShaderGraphPanel.this::addComment)));
            return true;
        }

        private void editEntries(List<ContextMenus.Entry> entries) {
            entries.add(ContextMenus.Entry.of("Delete", "Del", true, ShaderGraphPanel.this::deleteSelection));
            entries.add(ContextMenus.Entry.of("Cut", "Ctrl+X", true, this::cutSelection));
            entries.add(ContextMenus.Entry.of("Copy", "Ctrl+C", true, this::copySelection));
        }

        @Override
        public boolean openRegionMenu(float rootX, float rootY) {
            List<ContextMenus.Entry> entries = new ArrayList<>();
            editEntries(entries);
            entries.add(ContextMenus.Entry.separator());
            entries.add(ContextMenus.Entry.of("Rename", "F2", selectedRegions().size() == 1, this::renameComment));
            entries.add(ContextMenus.Entry.of("Comment", selectedRegions().size() == 1, () -> graph.openRegionEditor(selectedRegions().get(0), RegionEditor.Mode.COMMENT)));
            ContextMenus.open(ShaderGraphPanel.this.context(), rootX, rootY, entries);
            return true;
        }

        private void cutSelection() {
            copySelection();
            deleteSelection();
        }

        private void renameComment() {
            if (graph.selectedRegions().size() == 1) {
                graph.openRegionEditor(graph.selectedRegions().get(0), RegionEditor.Mode.TITLE);
            }
        }

        @Override
        protected void regionDragEnded(NodeGraphRegion region) {
            moved();
        }

        @Override
        public boolean renameRegion(NodeGraphRegion region, String title) {
            boolean changed = super.renameRegion(region, title);
            if (changed) moved();
            return changed;
        }

        @Override
        protected void renderRegions(RenderContext context,
                                     DrawScope draw) {
            var bounds = layoutBounds();
            paintLabel(context, watermark, bounds.x(), bounds.y() + bounds.height() - 48.0f, bounds.width() - 14.0f, 40.0f);
            super.renderRegions(context, draw);
        }
    }
}
