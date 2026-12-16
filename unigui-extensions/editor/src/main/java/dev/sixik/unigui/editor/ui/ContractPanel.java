package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.*;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.dnd.DragController;
import dev.sixik.unigui.widgets.dnd.DragGhost;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.dnd.DropController;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.animation.AnimationDefinition;
import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.component.*;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.ElementListEdit;
import dev.sixik.unigui.xaml.edit.SessionChange;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.GraphEdits;
import dev.sixik.unigui.xaml.logic.GraphSource;

import java.util.*;

/**
 * Контракт компонента списком, как My Blueprint в Unreal: группы с кнопкой добавления и однострочные записи с именем и
 * типом. Здесь записи только создаются, ищутся, выбираются и перетаскиваются; настраиваются они в инспекторе
 * ({@link ContractDetails}), а запуск живёт в {@link RunPanel}.
 *
 * <p>Запись можно бросить на полотно графа (меню Get/Set или On/Raise) и на строку свойства в инспекторе (привязка).
 * Виджеты с именем стоят тут же: их свойства читаются и задаются нодами, как переменные.
 * Переименование и удаление — в меню по правой кнопке. Идентификаторы {@code entry.Вид.Имя}, {@code name.Вид.Имя},
 * {@code add.…}, {@code group.…} стабильны и нужны тестам.</p>
 */
final class ContractPanel extends SessionPanel {
    /**
     * Идентификатор панели в каркасе.
     */
    static final String ID = "contract";
    /**
     * Тип данных перетаскивания: в {@link DragPayload#data} лежит {@link ComponentView.Entry}.
     */
    static final String PAYLOAD_TYPE = "unigui.contract";

    private final ComponentView componentView;
    private final VBox content = new VBox();
    private final TextField search = EditorStyles.searchField();
    private final Label problem = new Label("");
    private final Set<String> collapsed = new HashSet<>();
    private final Map<ComponentView.Entry, java.util.function.Supplier<List<ContextMenus.Entry>>> menus = new java.util.HashMap<>();
    private ComponentView.Entry renaming;
    private HBox lastBar;

    ContractPanel(ComponentView componentView) {
        this.componentView = componentView;
    }

    /**
     * @param session сессия
     * @param entry   запись
     * @return пространство имён мода, который объявил запись, или пустая строка
     */
    static String provider(EditorSession session, ComponentView.Entry entry) {
        UiContract mod = session.provided();
        if (mod == null) return "";
        boolean member = switch (entry.kind()) {
            case "Param", "Var", "Event", ComponentView.NATIVE, ComponentView.FUNCTION -> mod.declares(entry.name());
            default -> false;
        };
        return member ? mod.namespace() : "";
    }

    /**
     * Открывает замену функции мода, а если её ещё нет, создаёт её с вызовом исходной реализации.
     *
     * @param context контекст редактора
     * @param view    общий выбор записи и графа
     * @param session сессия
     * @param name    имя функции мода
     * @return {@code false}, если замену создать нельзя; причина — в диагностике сессии
     */
    static boolean override(dev.sixik.unigui.editor.EditorContext context, ComponentView view, EditorSession session,
                            String name) {
        UiNode root = session.document().root();
        if (FunctionEdits.find(root, name).isEmpty()) {
            var function = WidgetRoot.contract(root).nativeFunction(name).orElse(null);
            if (function == null || !function.overridable()) return false;
            if (!WidgetRoot.ensure(session, "Override " + name, () -> session.apply(FunctionEdits.override(root, function)))) {
                return false;
            }
        }
        view.entry(new ComponentView.Entry(ComponentView.FUNCTION, name));
        context.commands().run(DocumentModes.Mode.GRAPH.command(), context);
        view.graph(name);
        return true;
    }

    private static String arguments(String text) {
        if (text == null || text.isBlank()) return "";
        int count = text.split(",").length;
        return count == 1 ? "1 arg" : count + " args";
    }

    private static List<UiNode> contractNodes(UiNode root, String kind) {
        return ElementListEdit.items(root, "Component", "Contract").stream()
                .filter(UiNode.class::isInstance).map(UiNode.class::cast)
                .filter(node -> node.type().local().equals(kind)).toList();
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Contract";
    }

    // ------------------------------------------------------------------ список

    @Override
    public UiIcon icon() {
        return EditorIcons.CONTRACT;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.LEFT;
    }

    @Override
    protected Widget build(EditorContext editorContext) {
        VBox root = new VBox();
        root.layout(style -> style.sizePercent(100.0f, 100.0f));

        HBox top = new HBox();
        top.spacing(4.0f);
        top.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).padding(4.0f, 4.0f, 4.0f, 3.0f));
        ToolButton add = new ToolButton(EditorIcons.PLUS, "Add", ToolButton.Variant.SOLID);
        add.id("contract.add");
        add.iconColor(EditorStyles.PLAY_GREEN);
        add.onClick(click -> {
            var bounds = add.layoutBounds();
            ContextMenus.open(context(), bounds.x(), bounds.y() + bounds.height() + 2.0f, addMenu());
        });
        search.id("contract.search");
        search.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        search.onTextChanged(event -> rebuild());
        top.addChild(add);
        top.addChild(search);
        top.applyQueuedMutations();

        content.layout(style -> style.widthPercent(100.0f));
        ScrollView scroll = new ScrollView(content);
        EditorStyles.styleScroll(scroll);
        scroll.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f));

        problem.color(EditorStyles.ERROR_RED);
        problem.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).margin(6.0f, 2.0f));
        problem.visibility(Visibility.COLLAPSED);

        root.addChild(top);
        root.addChild(scroll);
        root.addChild(problem);
        root.applyQueuedMutations();
        componentView.onEntry(this::rebuild);
        componentView.onGraph(this::rebuild);
        return root;
    }

    @Override
    protected void bound(EditorSession next) {
        rebuild();
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case DOCUMENT_CHANGED, REVERTED, SELECTION_CHANGED -> rebuild();
            default -> {
            }
        }
    }

    private void rebuild() {
        content.clearChildren();
        String reason = componentView.problem();
        problem.text(reason);
        problem.visibility(reason.isEmpty() ? Visibility.COLLAPSED : Visibility.VISIBLE);
        EditorSession session = session().orElse(null);
        UiNode root = session == null ? null : session.document().root();
        if (!WidgetRoot.canHaveGraph(root)) {
            Label empty = EditorStyles.caption(session == null ? "No document" : "This document has no graph");
            empty.layout(style -> style.margin(8.0f, 6.0f));
            content.addChild(empty);
            content.applyQueuedMutations();
            return;
        }
        group("GRAPHS", null, null, List.of(graphRow()));
        group("FUNCTIONS", "add.Function", () -> addFunction(session, root), functionRows(session, root));
        UiContract mod = session.provided();
        if (mod != null && !mod.functions().isEmpty()) {
            group(mod.namespace().toUpperCase(java.util.Locale.ROOT) + " FUNCTIONS", null, null, nativeRows(session, root, mod));
        }
        String function = componentView.graph();
        if (!function.isEmpty() && FunctionEdits.find(root, function).isPresent()) {
            group("LOCAL VARIABLES", "add.Local", () -> addLocal(session, root, function, "string", null),
                    localRows(session, root, function));
            dropType(root, (type, value) -> addLocal(session, root, function, type, value));
        }
        group("PARAMETERS", "add.Param", () -> addValue(session, root, "Param", "string", null), valueRows(session, root, "Param"));
        dropType(root, (type, value) -> addValue(session, root, "Param", type, value));
        group("VARIABLES", "add.Var", () -> addValue(session, root, "Var", "string", null), valueRows(session, root, "Var"));
        dropType(root, (type, value) -> addValue(session, root, "Var", type, value));
        group("WIDGETS", null, null, widgetRows(session, root));
        group("INCOMING EVENTS", "add.Event.In", () -> addEvent(session, root, "In"), eventRows(session, root, "In"));
        group("OUTGOING EVENTS", "add.Event.Out", () -> addEvent(session, root, "Out"), eventRows(session, root, "Out"));
        group("ANIMATIONS", "add.Animation", () -> addAnimation(session, root), animationRows(session, root));
        group("CUSTOM EVENTS", "add.Custom", () -> addCustom(session, root), customRows(session, root));
        content.applyQueuedMutations();
    }

    /**
     * Группа: полоса с шевроном и кнопкой добавления, под ней записи.
     */
    private void group(String title, String addId, Runnable add, List<Widget> rows) {
        boolean closed = collapsed.contains(title);
        HBox bar = new HBox();
        bar.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).margin(0.0f, 0.0f, 0.0f, 1.0f));
        SectionHeader header = new SectionHeader((closed ? "▸ " : "▾ ") + title).banner();
        header.id("group." + title);
        header.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        header.onClick(click -> {
            if (!collapsed.add(title)) collapsed.remove(title);
            rebuild();
        });
        bar.addChild(header);
        if (add != null) {
            ToolButton button = new ToolButton(EditorIcons.PLUS, "Add").variant(ToolButton.Variant.BANNER);
            button.id(addId);
            button.onClick(click -> add.run());
            bar.addChild(button);
        }
        bar.applyQueuedMutations();
        content.addChild(bar);
        lastBar = bar;
        if (!closed) for (Widget row : rows) content.addChild(row);
    }

    /**
     * Последняя добавленная группа принимает структуру, виджет проекта или ассет: из них сразу получается запись нужного
     * типа, а у ассета и значение по умолчанию.
     */
    private void dropType(UiNode root, java.util.function.BiConsumer<String, String> add) {
        if (lastBar == null) return;
        DropController.attach(lastBar).accepts(TypePicker.ACCEPTED + " " + Assets.PAYLOAD_TYPE)
                .accepts(payload -> payload.data() instanceof Assets.Ref || TypePicker.declares(payload, root.library()))
                .onDrop(event -> {
                    if (event.payload().data() instanceof Assets.Ref ref)
                        add.accept(Assets.typeOf(ref.kind()), ref.id());
                    else add.accept(TypePicker.dragged(event.payload()), null);
                });
    }

    /**
     * Ассет, брошенный на строку переменной, становится её значением по умолчанию.
     */
    private Widget dropDefault(EditorSession session, Widget row, ComponentView.Entry entry, String type,
                               java.util.function.Function<String, dev.sixik.unigui.xaml.edit.Edit> set) {
        Assets.kindOf(type).ifPresent(kind -> DropController.attach(row).accepts(Assets.PAYLOAD_TYPE)
                .accepts(payload -> Assets.dropped(payload, kind).isPresent())
                .onDrop(event -> {
                    session.apply(set.apply(Assets.dropped(event.payload(), kind).orElseThrow()));
                    select(session, entry);
                }));
        return row;
    }

    private Widget graphRow() {
        ContractRow row = new ContractRow("EventGraph", EditorIcons.GRAPH, "", null);
        row.id("entry.graph");
        row.onClick(click -> openGraph(GraphSource.EVENTS));
        return row;
    }

    private void openGraph(String name) {
        runCommand(DocumentModes.Mode.GRAPH.command());
        componentView.graph(name);
    }

    /**
     * Функции: щелчок по строке открывает граф функции и показывает её свойства в инспекторе.
     */
    private List<Widget> functionRows(EditorSession session, UiNode root) {
        List<Widget> rows = new ArrayList<>();
        for (String name : GraphSource.names(root)) {
            if (name.isEmpty() || !matches(name)) continue;
            UiNode node = FunctionEdits.find(root, name).orElseThrow();
            boolean pure = Boolean.parseBoolean(node.attributeText("Pure", "false"));
            rows.add(row(session, new ComponentView.Entry(ComponentView.FUNCTION, name), EditorIcons.GRAPH,
                    pure ? "value" : "", null, () -> structural(session, FunctionEdits.remove(root, name))));
        }
        return rows;
    }

    private List<Widget> localRows(EditorSession session, UiNode root, String function) {
        List<Widget> rows = new ArrayList<>();
        for (UiContent item : GraphSource.items(root, function)) {
            if (!(item instanceof UiNode node) || !node.type().local().equals("Var")) continue;
            String name = node.attributeText("Name", "");
            if (!matches(name)) continue;
            String type = node.attributeText("Type", "");
            ComponentView.Entry entry = new ComponentView.Entry(ComponentView.LOCAL, name);
            rows.add(dropDefault(session, row(session, entry, null, TypeIcons.shortTitle(type), TypeIcons.icon(type),
                            () -> structural(session, FunctionEdits.removeLocal(root, function, name))), entry, type,
                    value -> FunctionEdits.setLocal(root, function, name, "Default", value)));
        }
        return rows;
    }

    private void addFunction(EditorSession session, UiNode root) {
        String name = FunctionEdits.freshName(root, "Function");
        added(session, new ComponentView.Entry(ComponentView.FUNCTION, name), FunctionEdits.add(root, name));
    }

    private void addLocal(EditorSession session, UiNode root, String function, String type, String value) {
        java.util.Set<String> used = new HashSet<>();
        for (UiContent item : GraphSource.items(root, function)) {
            if (item instanceof UiNode node) used.add(node.attributeText("Name", ""));
        }
        for (UiNode variable : contractNodes(root, "Var")) used.add(variable.attributeText("Name", ""));
        int number = 1;
        while (used.contains("Local" + number)) number++;
        added(session, new ComponentView.Entry(ComponentView.LOCAL, "Local" + number),
                FunctionEdits.addLocal(root, function, "Local" + number, type, value));
    }

    private void runCommand(String id) {
        context().commands().run(id, context());
    }

    private boolean matches(String name) {
        String query = search.text().trim().toLowerCase(Locale.ROOT);
        return query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query);
    }

    /**
     * Функции мода: их вызывают ноды {@code Native.Call}; заменяемую можно переписать графом.
     */
    private List<Widget> nativeRows(EditorSession session, UiNode root, UiContract mod) {
        List<Widget> rows = new ArrayList<>();
        for (UiContract.Function function : mod.functions()) {
            if (!matches(function.name())) continue;
            boolean replaced = FunctionEdits.find(root, function.name()).isPresent();
            String trailing = replaced ? "overridden" : function.overridable() ? "overridable" : function.pure() ? "value" : "";
            rows.add(row(session, new ComponentView.Entry(ComponentView.NATIVE, function.name()), EditorIcons.GRAPH,
                    trailing, null, null));
        }
        return rows;
    }

    private List<Widget> valueRows(EditorSession session, UiNode root, String kind) {
        List<Widget> rows = new ArrayList<>();
        UiContract mod = session.provided();
        if (mod != null) {
            // Члены мода, которых нет в документе: они всё равно есть у экрана, а объявятся при первой правке.
            for (UiContract.Member member : kind.equals("Param") ? mod.params() : mod.vars()) {
                if (!matches(member.name()) || ContractDetails.declared(root, kind, member.name())) continue;
                rows.add(row(session, new ComponentView.Entry(kind, member.name()), null,
                        TypeIcons.shortTitle(member.type()), TypeIcons.icon(member.type()), null));
            }
        }
        for (UiNode node : contractNodes(root, kind)) {
            String name = node.attributeText("Name", "");
            if (!matches(name)) continue;
            String type = node.attributeText("Type", "");
            ComponentView.Entry entry = new ComponentView.Entry(kind, name);
            rows.add(dropDefault(session, row(session, entry, null, TypeIcons.shortTitle(type), TypeIcons.icon(type),
                            () -> structural(session, ContractEdits.remove(root, kind, name))), entry, type,
                    value -> ContractEdits.setAttribute(root, kind, name, "Default", value)));
        }
        return rows;
    }

    /**
     * Именованные виджеты дерева: граф обращается к ним, как к переменным.
     */
    private List<Widget> widgetRows(EditorSession session, UiNode root) {
        List<Widget> rows = new ArrayList<>();
        for (UiNode node : WidgetVariables.all(root)) {
            String name = WidgetVariables.name(node).orElseThrow();
            if (!matches(name)) continue;
            rows.add(row(session, new ComponentView.Entry(ComponentView.WIDGET, name),
                    EditorIcons.forWidget(node.type().local()), node.type().local(), null, null));
        }
        if (rows.isEmpty() && search.text().isBlank()) {
            Label hint = EditorStyles.caption("Turn on Is Variable in Details to use a widget here.");
            hint.layout(style -> style.margin(14.0f, 3.0f, 4.0f, 4.0f));
            rows.add(hint);
        }
        return rows;
    }

    private List<Widget> eventRows(EditorSession session, UiNode root, String direction) {
        List<Widget> rows = new ArrayList<>();
        UiContract mod = session.provided();
        if (mod != null) {
            for (UiContract.EventSpec event : mod.events()) {
                boolean in = event.direction() == dev.sixik.unigui.xaml.component.Contract.Direction.IN;
                if (in != direction.equals("In") || !matches(event.name())
                        || ContractDetails.declared(root, "Event", event.name())) continue;
                rows.add(row(session, new ComponentView.Entry("Event", event.name()), EditorIcons.BOLT,
                        event.args().isEmpty() ? "" : event.args().size() == 1 ? "1 arg" : event.args().size() + " args",
                        null, null));
            }
        }
        for (UiNode node : contractNodes(root, "Event")) {
            if (!direction.equals(node.attributeText("Direction", "Out"))) continue;
            String name = node.attributeText("Name", "");
            if (!matches(name)) continue;
            rows.add(row(session, new ComponentView.Entry("Event", name), EditorIcons.BOLT, arguments(node.attributeText("Args", "")),
                    null, () -> structural(session, ContractEdits.remove(root, "Event", name))));
        }
        return rows;
    }

    private List<Widget> animationRows(EditorSession session, UiNode root) {
        List<Widget> rows = new ArrayList<>();
        for (AnimationDefinition animation : AnimationEdits.all(root)) {
            if (!matches(animation.name())) continue;
            rows.add(row(session, new ComponentView.Entry(ComponentView.ANIMATION, animation.name()), EditorIcons.ANIMATION,
                    AnimationEdits.number(animation.duration()) + " s", null,
                    () -> structural(session, AnimationEdits.remove(root, animation.name()))));
        }
        return rows;
    }

    private void addAnimation(EditorSession session, UiNode root) {
        String name = AnimationEdits.freshName(root, "Animation");
        added(session, new ComponentView.Entry(ComponentView.ANIMATION, name), AnimationEdits.add(root, name));
    }

    private List<Widget> customRows(EditorSession session, UiNode root) {
        List<Widget> rows = new ArrayList<>();
        for (GraphDefinition.Node node : GraphEdits.read(root).nodes()) {
            if (!node.type().equals("Event.Custom")) continue;
            String name = node.attributes().getOrDefault("Name", "");
            if (!matches(name)) continue;
            rows.add(row(session, new ComponentView.Entry(ComponentView.CUSTOM, name), EditorIcons.BOLT,
                    arguments(node.attributes().getOrDefault("Args", "")), null,
                    () -> structural(session, GraphEdits.removeNode(root, node.id()))));
        }
        return rows;
    }

    /**
     * Строка записи; пока запись переименовывается, вместо неё стоит поле ввода.
     */
    private Widget row(EditorSession session, ComponentView.Entry entry, UiIcon icon, String trailing, UiIcon type,
                       Runnable delete) {
        if (entry.equals(renaming)) {
            FlatField field = new FlatField(entry.name(), next -> rename(session, entry, next)).boxed().reportUnchanged();
            field.id("name." + entry.kind() + "." + entry.name());
            field.layout(style -> style.widthPercent(100.0f).height(ContractRow.HEIGHT).flexGrow(0.0f).flexShrink(0.0f)
                    .margin(10.0f, 0.0f, 4.0f, 0.0f));
            field.beginEdit();
            return field;
        }
        ContractRow row = new ContractRow(entry.name(), icon, trailing, type);
        row.id("entry." + entry.kind() + "." + entry.name());
        row.provider(provider(session, entry));
        row.selected(entry.kind().equals(ComponentView.WIDGET)
                ? session.selected().flatMap(WidgetVariables::name).filter(entry.name()::equals).isPresent()
                : entry.equals(componentView.entry().orElse(null)));
        row.onClick(click -> select(session, entry));
        DragController.attach(row).dragged(row).threshold(4.0f)
                .payload(() -> DragPayload.of(entry.name(), PAYLOAD_TYPE, entry.name(), entry))
                .ghost(DragGhost.text());
        ContextMenus.onSecondaryClick(row, context(), () -> {
            select(session, entry);
            return menu(entry, delete);
        });
        menus.put(entry, () -> menu(entry, delete));
        return row;
    }

    private List<ContextMenus.Entry> menu(ComponentView.Entry entry, Runnable delete) {
        ContextMenus.Entry rename = ContextMenus.Entry.of("Rename", () -> {
            renaming = entry;
            rebuild();
        });
        ContextMenus.Entry find = ContextMenus.Entry.of("Find in Project", () -> FindPanel.open(context(), entry.name()));
        EditorSession current = session().orElse(null);
        String provider = current == null ? "" : provider(current, entry);
        if (!provider.isEmpty()) {
            // Член мода: имя и наличие задаёт Java. Заменённую функцию можно убрать — тогда снова работает Java.
            List<ContextMenus.Entry> entries = new ArrayList<>();
            entries.add(ContextMenus.Entry.of("Rename", false, () -> {
            }));
            UiNode root = current.document().root();
            boolean replaced = FunctionEdits.find(root, entry.name()).isPresent();
            var function = current.provided().function(entry.name()).orElse(null);
            if (function != null) {
                entries.add(ContextMenus.Entry.of(replaced ? "Open Override" : "Override",
                        replaced || function.overridable(), () -> override(current, entry.name())));
            }
            entries.add(find);
            entries.add(ContextMenus.Entry.of(replaced ? "Remove Override" : "Delete", replaced,
                    () -> structural(current, FunctionEdits.remove(root, entry.name()))));
            return entries;
        }
        if (entry.kind().equals(ComponentView.WIDGET)) {
            List<WidgetVariables.Usage> usages = session().map(session ->
                    WidgetVariables.usages(session.document().root(), List.of(entry.name()))).orElse(List.of());
            return List.of(rename,
                    ContextMenus.Entry.of("Show in Designer", () -> runCommand(DocumentModes.Mode.DESIGNER.command())),
                    ContextMenus.Entry.of("Find in Graph", !usages.isEmpty(),
                            () -> GraphPanel.show(context(), componentView, usages.get(0).graph(),
                                    usages.get(0).node().id())), find);
        }
        if (entry.kind().equals(ComponentView.ANIMATION)) {
            return List.of(rename, ContextMenus.Entry.of("Edit in Designer", () -> {
                runCommand(DocumentModes.Mode.DESIGNER.command());
                runCommand(dev.sixik.unigui.editor.DocumentEditor.OPEN_PANEL + AnimationsPanel.ID);
                componentView.animation().select(entry.name());
            }), find, ContextMenus.Entry.of("Delete", delete));
        }
        return List.of(rename, find, ContextMenus.Entry.of("Delete", delete));
    }

    // ------------------------------------------------------------------ добавление

    /**
     * @param entry запись
     * @return меню строки; нужно тестам
     */
    List<ContextMenus.Entry> menuOf(ComponentView.Entry entry) {
        return menus.get(entry).get();
    }

    private void select(EditorSession session, ComponentView.Entry entry) {
        if (entry.kind().equals(ComponentView.WIDGET)) {
            WidgetVariables.find(session.document().root(), entry.name()).ifPresent(session::select);
            return;
        }
        // Инспектор показывает либо узел, либо запись: выбор записи снимает выбор узла.
        session.select((UiNode) null);
        componentView.entry(entry);
        if (entry.kind().equals(ComponentView.FUNCTION)) openGraph(entry.name());
    }

    private void rename(EditorSession session, ComponentView.Entry entry, String next) {
        renaming = null;
        String graph = componentView.graph();
        boolean done = next.equals(entry.name()) || switch (entry.kind()) {
            case ComponentView.FUNCTION -> Renames.function(session, entry.name(), next);
            case ComponentView.LOCAL -> Renames.local(session, graph, entry.name(), next);
            case "Param" -> Renames.param(session, entry.name(), next);
            case "Var" -> Renames.variable(session, entry.name(), next);
            case "Event" -> Renames.event(session, entry.name(), next);
            case ComponentView.ANIMATION ->
                    AnimationsPanel.rename(session, componentView.animation(), entry.name(), next);
            case ComponentView.WIDGET -> WidgetVariables.find(session.document().root(), entry.name())
                    .filter(node -> Renames.widget(session, node, next)).isPresent();
            default -> Renames.customEvent(session, entry.name(), next);
        };
        if (done && entry.kind().equals(ComponentView.WIDGET)) {
            componentView.problem("");
        } else if (done) {
            // Переименованная функция остаётся открытой.
            if (entry.kind().equals(ComponentView.FUNCTION) && graph.equals(entry.name())) componentView.graph(next);
            componentView.entry(new ComponentView.Entry(entry.kind(), next));
        } else {
            var found = session.diagnostics(EditorSession.Channel.EDIT);
            componentView.problem(found.isEmpty() ? "The rename was rejected" : found.get(0).message());
        }
    }

    private List<ContextMenus.Entry> addMenu() {
        EditorSession session = session().orElse(null);
        UiNode root = session == null ? null : session.document().root();
        if (!WidgetRoot.canHaveGraph(root)) return List.of();
        return List.of(ContextMenus.Entry.of("Parameter", () -> addValue(session, root, "Param", "string", null)),
                ContextMenus.Entry.of("Variable", () -> addValue(session, root, "Var", "string", null)),
                ContextMenus.Entry.of("Function", () -> addFunction(session, root)),
                ContextMenus.Entry.of("Animation", () -> addAnimation(session, root)),
                ContextMenus.Entry.separator(),
                ContextMenus.Entry.of("Incoming event", () -> addEvent(session, root, "In")),
                ContextMenus.Entry.of("Outgoing event", () -> addEvent(session, root, "Out")),
                ContextMenus.Entry.of("Custom event", () -> addCustom(session, root)));
    }

    /**
     * Открывает замену функции мода, а если её ещё нет, создаёт её с вызовом исходной реализации.
     *
     * @param session сессия
     * @param name    имя функции мода
     */
    void override(EditorSession session, String name) {
        if (!override(context(), componentView, session, name)) report(session);
    }

    private void addValue(EditorSession session, UiNode root, String kind, String type, String value) {
        String name = ContractEdits.freshName(root, kind);
        added(session, new ComponentView.Entry(kind, name), kind.equals("Param")
                ? ContractEdits.addParam(root, name, type, value)
                : ContractEdits.addVar(root, name, type, value));
    }

    private void addEvent(EditorSession session, UiNode root, String direction) {
        String name = ContractEdits.freshName(root, "Event");
        added(session, new ComponentView.Entry("Event", name), ContractEdits.addEvent(root, name, direction, null, false));
    }

    private void addCustom(EditorSession session, UiNode root) {
        List<String> used = new ArrayList<>();
        float bottom = 0.0f;
        for (GraphDefinition.Node node : GraphEdits.read(root).nodes()) {
            bottom = Math.max(bottom, node.y() + 120.0f);
            if (node.type().equals("Event.Custom")) used.add(node.attributes().getOrDefault("Name", ""));
        }
        int number = 1;
        while (used.contains("CustomEvent" + number)) number++;
        String name = "CustomEvent" + number;
        added(session, new ComponentView.Entry(ComponentView.CUSTOM, name), GraphEdits.addNode(root,
                GraphEdits.freshId(root, "Event.Custom"), "Event.Custom", Map.of("Name", name), 0.0f, bottom));
    }

    /**
     * Новая запись сразу выбрана и готова к переименованию, как в Unreal.
     */
    private void added(EditorSession session, ComponentView.Entry entry, Edit edit) {
        // У экрана без графа место под контракт появляется вместе с первой записью, одним шагом отмены.
        if (!WidgetRoot.ensure(session, edit.label(), () -> session.apply(edit))) {
            report(session);
            return;
        }
        collapsed.clear();
        renaming = entry;
        select(session, entry);
    }

    // ------------------------------------------------------------------ подписи

    private void structural(EditorSession session, Edit edit) {
        if (!session.apply(edit)) report(session);
    }

    private void report(EditorSession session) {
        var found = session.diagnostics(EditorSession.Channel.EDIT);
        componentView.problem(found.isEmpty() ? "The edit was rejected" : found.get(0).message());
    }
}
