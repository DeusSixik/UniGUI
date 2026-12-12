package dev.sixik.unigui.xaml.logic;

import dev.sixik.unigui.widgets.graph.runtime.GraphModel;
import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.UiName;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.component.ComponentDefinition;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.ElementListEdit;
import dev.sixik.unigui.xaml.load.XamlLoadException;

import java.util.*;

/**
 * Правки графа компонента как обычные {@link Edit}: добавить и удалить ноду, поменять её атрибут, передвинуть,
 * соединить и разъединить пины. Правки идут через {@code EditorSession.apply}, поэтому попадают в историю отмены и в
 * то же событие изменения документа, что и правки виджетов.
 *
 * <p>Каждая правка проверяется до применения: после неё граф должен компилироваться ({@link GraphCompiler#check}),
 * иначе правка отклоняется с сообщением, которое называет причину и позицию. Проверка не требует полноты: пока автор
 * собирает граф, обязательные входы могут быть не подключены. Это правило применяется только при запуске.</p>
 *
 * <p>Ноды и провода адресуются по идентификаторам, а не по объектам: правка заменяет содержимое {@code Component.Graph}
 * целиком, поэтому идентичность {@link UiNode} внутри графа не сохраняется.</p>
 *
 * @see GraphDefinition
 * @see ElementListEdit
 */
public final class GraphEdits {
    private GraphEdits() {
    }

    /**
     * Читает граф корня компонента без проверок типов.
     *
     * @param componentRoot корневой узел документа компонента
     * @return граф или пустой граф, если {@code Component.Graph} нет
     */
    public static GraphDefinition read(UiNode componentRoot) {
        return read(componentRoot, GraphSource.EVENTS);
    }

    /**
     * Читает граф событий или граф функции без проверок типов.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @return граф или пустой граф, если его нет
     */
    public static GraphDefinition read(UiNode componentRoot, String graph) {
        return GraphDefinition.read(GraphSource.items(componentRoot, graph), componentRoot.location(),
                graph.isEmpty() ? "Component.Graph" : "Function '" + graph + "'", Set.of("Var"),
                (at, message) -> new XamlLoadException(message, at, null));
    }

    /**
     * Подбирает свободный идентификатор ноды вида {@code Math_Add_1}.
     *
     * @param componentRoot корневой узел документа компонента
     * @param type          тип ноды
     * @return идентификатор, которого в графе ещё нет
     */
    public static String freshId(UiNode componentRoot, String type) {
        return freshId(componentRoot, GraphSource.EVENTS, type);
    }

    /**
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param type          тип ноды
     * @return идентификатор, которого в этом графе ещё нет
     */
    public static String freshId(UiNode componentRoot, String graph, String type) {
        String base = type.replaceAll("[^A-Za-z0-9_]", "_");
        List<String> used = new ArrayList<>();
        for (UiContent item : GraphSource.items(componentRoot, graph)) {
            if (item instanceof UiNode node && !node.type().local().equals("Wire")) {
                node.attributeText("Id").ifPresent(used::add);
            }
        }
        for (int i = 1; ; i++) {
            String candidate = base + "_" + i;
            if (!used.contains(candidate)) return candidate;
        }
    }

    /**
     * Добавляет ноду.
     *
     * @param componentRoot корневой узел документа компонента
     * @param id            идентификатор ноды
     * @param type          тип ({@code Math.Add}, {@code Event.Buy}…)
     * @param attributes    атрибуты ноды: значения по умолчанию пинов и параметры типа
     * @param x             положение в редакторе
     * @param y             положение в редакторе
     * @return правка
     */
    public static Edit addNode(UiNode componentRoot, String id, String type, Map<String, String> attributes,
                               float x, float y) {
        return addNode(componentRoot, GraphSource.EVENTS, id, type, attributes, x, y);
    }

    /**
     * То же для графа функции.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param id            идентификатор ноды
     * @param type          тип ноды
     * @param attributes    атрибуты ноды
     * @param x             положение
     * @param y             положение
     * @return правка
     */
    public static Edit addNode(UiNode componentRoot, String graph, String id, String type, Map<String, String> attributes,
                               float x, float y) {
        return edit(componentRoot, graph, "Add node " + type, items -> {
            if (indexOfNode(items, id) >= 0)
                throw new IllegalArgumentException("Graph node '" + id + "' already exists.");
            UiNode node = UiNode.of("Node").set("Id", id).set("Type", type);
            attributes.forEach(node::set);
            node.set("X", number(x)).set("Y", number(y));
            items.add(node);
        }, true, null);
    }

    /**
     * Удаляет ноду вместе со всеми проводами, которые к ней подходят и от неё отходят.
     *
     * @param componentRoot корневой узел документа компонента
     * @param id            идентификатор ноды
     * @return правка
     */
    public static Edit removeNode(UiNode componentRoot, String id) {
        return removeNode(componentRoot, GraphSource.EVENTS, id);
    }

    /**
     * То же для графа функции.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param id            идентификатор ноды
     * @return правка
     */
    public static Edit removeNode(UiNode componentRoot, String graph, String id) {
        return edit(componentRoot, graph, "Remove node " + id, items -> {
            int index = indexOfNode(items, id);
            if (index < 0) throw new IllegalArgumentException("No graph node '" + id + "'.");
            items.remove(index);
            items.removeIf(item -> item instanceof UiNode wire && wire.type().local().equals("Wire")
                    && (touches(wire.attributeText("From", ""), id) || touches(wire.attributeText("To", ""), id)));
        }, true, null);
    }

    /**
     * Задаёт или снимает атрибут ноды.
     *
     * @param componentRoot корневой узел документа компонента
     * @param nodeId        идентификатор ноды
     * @param name          имя атрибута
     * @param value         значение или {@code null}, чтобы снять
     * @return правка
     */
    public static Edit setAttribute(UiNode componentRoot, String nodeId, String name, String value) {
        return setAttribute(componentRoot, GraphSource.EVENTS, nodeId, name, value);
    }

    /**
     * То же для графа функции.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param nodeId        идентификатор ноды
     * @param name          имя атрибута
     * @param value         значение или {@code null}, чтобы снять
     * @return правка
     */
    public static Edit setAttribute(UiNode componentRoot, String graph, String nodeId, String name, String value) {
        return edit(componentRoot, graph, (value == null ? "Clear " : "Set ") + name + " on " + nodeId, items -> {
            int index = indexOfNode(items, nodeId);
            if (index < 0) throw new IllegalArgumentException("No graph node '" + nodeId + "'.");
            if (name.equals("Id") || name.equals("Type")) {
                throw new IllegalArgumentException("The " + name + " of a node cannot be changed; replace the node.");
            }
            UiNode copy = ((UiNode) items.get(index)).copy();
            if (value == null) copy.remove(null, UiName.of(name));
            else copy.set(name, value);
            items.set(index, copy);
        }, true, null);
    }

    /**
     * Переименовывает ноду: меняет её идентификатор, концы проводов и ссылки {@code Target} других нод.
     *
     * @param componentRoot корневой узел документа компонента
     * @param oldId         прежний идентификатор
     * @param newId         новый идентификатор: буквы, цифры и подчёркивания
     * @return правка
     */
    public static Edit renameNode(UiNode componentRoot, String oldId, String newId) {
        return renameNode(componentRoot, GraphSource.EVENTS, oldId, newId);
    }

    /**
     * То же для графа функции.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param oldId         прежний идентификатор
     * @param newId         новый идентификатор
     * @return правка
     */
    public static Edit renameNode(UiNode componentRoot, String graph, String oldId, String newId) {
        return edit(componentRoot, graph, "Rename node " + oldId + " to " + newId, items -> {
            if (!newId.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                throw new IllegalArgumentException("'" + newId + "' is not a valid node id.");
            }
            int index = indexOfNode(items, oldId);
            if (index < 0) throw new IllegalArgumentException("No graph node '" + oldId + "'.");
            if (indexOfNode(items, newId) >= 0)
                throw new IllegalArgumentException("Graph node '" + newId + "' already exists.");
            for (int i = 0; i < items.size(); i++) {
                if (!(items.get(i) instanceof UiNode item)) continue;
                if (item.type().local().equals("Node")) {
                    UiNode copy = item.copy();
                    if (oldId.equals(item.attributeText("Id", ""))) copy.set("Id", newId);
                    if (oldId.equals(item.attributeText("Target", ""))) copy.set("Target", newId);
                    items.set(i, copy);
                } else if (item.type().local().equals("Wire")) {
                    UiNode copy = item.copy();
                    for (String end : new String[]{"From", "To"}) {
                        String value = item.attributeText(end, "");
                        if (value.startsWith(oldId + ".")) copy.set(end, newId + value.substring(oldId.length()));
                    }
                    items.set(i, copy);
                }
            }
        }, true, null);
    }

    /**
     * Передвигает ноду в редакторе. Подряд идущие сдвиги одной ноды сливаются в один шаг отмены; проверка при сдвиге
     * не нужна, потому что положение смысл графа не меняет.
     *
     * @param componentRoot корневой узел документа компонента
     * @param nodeId        идентификатор ноды
     * @param x             новое положение
     * @param y             новое положение
     * @return правка
     */
    public static Edit moveNode(UiNode componentRoot, String nodeId, float x, float y) {
        return moveNode(componentRoot, GraphSource.EVENTS, nodeId, x, y);
    }

    /**
     * То же для графа функции.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param nodeId        идентификатор ноды
     * @param x             положение
     * @param y             положение
     * @return правка
     */
    public static Edit moveNode(UiNode componentRoot, String graph, String nodeId, float x, float y) {
        return edit(componentRoot, graph, "Move node " + nodeId, items -> {
            int index = indexOfNode(items, nodeId);
            if (index < 0) throw new IllegalArgumentException("No graph node '" + nodeId + "'.");
            UiNode copy = ((UiNode) items.get(index)).copy();
            copy.set("X", number(x)).set("Y", number(y));
            items.set(index, copy);
        }, false, "move:" + nodeId);
    }

    /**
     * Соединяет выходной пин с входным. Если у входа данных уже был провод, он заменяется (вход данных принимает один
     * провод); входы потока принимают несколько.
     *
     * @param componentRoot корневой узел документа компонента
     * @param from          источник в виде {@code нода.пин}
     * @param to            приёмник в виде {@code нода.пин}
     * @return правка
     */
    public static Edit connect(UiNode componentRoot, String from, String to) {
        return connect(componentRoot, GraphSource.EVENTS, from, to);
    }

    /**
     * То же для графа функции.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param from          источник
     * @param to            приёмник
     * @return правка
     */
    public static Edit connect(UiNode componentRoot, String graph, String from, String to) {
        return edit(componentRoot, graph, "Connect " + from + " to " + to, items -> {
            for (UiContent item : items) {
                if (item instanceof UiNode wire && wire.type().local().equals("Wire")
                        && wire.attributeText("From", "").equals(from) && wire.attributeText("To", "").equals(to)) {
                    throw new IllegalArgumentException("Pins " + from + " and " + to + " are already connected.");
                }
            }
            // Вход данных принимает один провод: прежний уходит. Тип пина узнаём из текущего графа.
            if (isDataInput(componentRoot, graph, to)) {
                items.removeIf(item -> item instanceof UiNode wire && wire.type().local().equals("Wire")
                        && wire.attributeText("To", "").equals(to));
            }
            // Выход потока ведёт в одно место, поэтому новый провод заменяет прежний, как в Blueprint.
            if (isFlow(componentRoot, graph, from)) {
                items.removeIf(item -> item instanceof UiNode wire && wire.type().local().equals("Wire")
                        && wire.attributeText("From", "").equals(from));
            }
            items.add(UiNode.of("Wire").set("From", from).set("To", to));
        }, true, null);
    }

    /**
     * Убирает провод.
     *
     * @param componentRoot корневой узел документа компонента
     * @param from          источник
     * @param to            приёмник
     * @return правка
     */
    public static Edit disconnect(UiNode componentRoot, String from, String to) {
        return disconnect(componentRoot, GraphSource.EVENTS, from, to);
    }

    /**
     * То же для графа функции.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param from          источник
     * @param to            приёмник
     * @return правка
     */
    public static Edit disconnect(UiNode componentRoot, String graph, String from, String to) {
        return edit(componentRoot, graph, "Disconnect " + from + " from " + to, items -> {
            boolean removed = items.removeIf(item -> item instanceof UiNode wire && wire.type().local().equals("Wire")
                    && wire.attributeText("From", "").equals(from) && wire.attributeText("To", "").equals(to));
            if (!removed) throw new IllegalArgumentException("No wire from " + from + " to " + to + ".");
        }, true, null);
    }

    /**
     * Передвигает несколько нод и рамок одним шагом отмены.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param positions     новые положения {@code {x, y}} по идентификаторам нод
     * @param comments      рамки в новом виде
     * @return правка
     */
    public static Edit arrange(UiNode componentRoot, String graph, Map<String, float[]> positions,
                               List<GraphDefinition.Comment> comments) {
        return edit(componentRoot, graph, "Move nodes", items -> {
            for (Map.Entry<String, float[]> entry : positions.entrySet()) {
                int index = indexOfNode(items, entry.getKey());
                if (index < 0) throw new IllegalArgumentException("No graph node '" + entry.getKey() + "'.");
                items.set(index, ((UiNode) items.get(index)).copy()
                        .set("X", number(entry.getValue()[0])).set("Y", number(entry.getValue()[1])));
            }
            for (GraphDefinition.Comment comment : comments) {
                int index = indexOfComment(items, comment.id());
                if (index < 0) throw new IllegalArgumentException("No comment '" + comment.id() + "'.");
                items.set(index, write(comment));
            }
        }, false, null);
    }

    /**
     * Ставит на провод точку изгиба.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param id            идентификатор новой ноды
     * @param flow          {@code true} для провода потока
     * @param from          источник провода
     * @param to            приёмник провода
     * @param x             положение точки
     * @param y             положение точки
     * @return правка
     */
    public static Edit reroute(UiNode componentRoot, String graph, String id, boolean flow, String from, String to,
                               float x, float y) {
        return edit(componentRoot, graph, "Add reroute", items -> {
            boolean removed = items.removeIf(item -> item instanceof UiNode wire && wire.type().local().equals("Wire")
                    && wire.attributeText("From", "").equals(from) && wire.attributeText("To", "").equals(to));
            if (!removed) throw new IllegalArgumentException("No wire from " + from + " to " + to + ".");
            items.add(UiNode.of("Node").set("Id", id).set("Type", flow ? "Flow.Reroute" : "Value.Reroute")
                    .set("X", number(x)).set("Y", number(y)));
            items.add(UiNode.of("Wire").set("From", from).set("To", id + ".in"));
            items.add(UiNode.of("Wire").set("From", id + ".out").set("To", to));
        }, true, null);
    }

    /**
     * Ставит рамку с подписью. На исполнение рамки не влияют.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param comment       рамка
     * @return правка
     */
    public static Edit addComment(UiNode componentRoot, String graph, GraphDefinition.Comment comment) {
        return edit(componentRoot, graph, "Add comment", items -> {
            if (indexOfComment(items, comment.id()) >= 0) {
                throw new IllegalArgumentException("Comment '" + comment.id() + "' already exists.");
            }
            items.add(write(comment));
        }, false, null);
    }

    /**
     * Заменяет текст, положение и размер рамки. Подряд идущие правки одной рамки сливаются в один шаг отмены.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param comment       рамка с тем же идентификатором
     * @return правка
     */
    public static Edit setComment(UiNode componentRoot, String graph, GraphDefinition.Comment comment) {
        return edit(componentRoot, graph, "Edit comment", items -> {
            int index = indexOfComment(items, comment.id());
            if (index < 0) throw new IllegalArgumentException("No comment '" + comment.id() + "'.");
            items.set(index, write(comment));
        }, false, "comment:" + comment.id());
    }

    /**
     * Убирает рамку; ноды под ней остаются.
     *
     * @param componentRoot корневой узел документа компонента
     * @param graph         имя функции или {@link GraphSource#EVENTS}
     * @param id            идентификатор рамки
     * @return правка
     */
    public static Edit removeComment(UiNode componentRoot, String graph, String id) {
        return edit(componentRoot, graph, "Remove comment", items -> {
            int index = indexOfComment(items, id);
            if (index < 0) throw new IllegalArgumentException("No comment '" + id + "'.");
            items.remove(index);
        }, false, null);
    }

    private static UiNode write(GraphDefinition.Comment comment) {
        return UiNode.of("Comment").set("Id", comment.id()).set("Text", comment.text())
                .set("X", number(comment.x())).set("Y", number(comment.y()))
                .set("Width", number(comment.width())).set("Height", number(comment.height()));
    }

    private static int indexOfComment(List<UiContent> items, String id) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof UiNode node && node.type().local().equals("Comment")
                    && id.equals(node.attributeText("Id", ""))) return i;
        }
        return -1;
    }

    private static Edit edit(UiNode root, String graph, String label, ElementListEdit.Change change, boolean verify,
                             String mergeKey) {
        return GraphSource.edit(root, graph, label, change, verify ? GraphEdits::verify : null, mergeKey);
    }

    /**
     * После правки граф должен компилироваться в мягком режиме.
     */
    static Optional<String> verify(UiNode root) {
        try {
            ComponentDefinition definition = ComponentDefinition.parse("edit", UiDocument.of(root));
            GraphCompiler.check("edit", definition.graph(), definition.contract());
            return Optional.empty();
        } catch (XamlLoadException failure) {
            return Optional.of(failure.getMessage());
        }
    }

    private static boolean touches(String endpoint, String nodeId) {
        return endpoint.startsWith(nodeId + ".");
    }

    static int indexOfNode(List<UiContent> items, String id) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof UiNode node && node.type().local().equals("Node")
                    && id.equals(node.attributeText("Id", ""))) return i;
        }
        return -1;
    }

    static String number(float value) {
        return value == Math.rint(value) ? Long.toString((long) value) : Float.toString(value);
    }

    /**
     * Вход данных? Решается по компиляции текущего графа; если он ещё не собирается, вход считается входом данных.
     */
    private static boolean isDataInput(UiNode root, String graph, String endpoint) {
        return !isFlow(root, graph, endpoint);
    }

    private static boolean isFlow(UiNode root, String graph, String endpoint) {
        int dot = endpoint.indexOf('.');
        if (dot <= 0) return false;
        try {
            ComponentDefinition definition = ComponentDefinition.parse("edit", UiDocument.of(root));
            GraphProgram program = GraphCompiler.check("edit", definition.graph(), definition.contract());
            GraphModel model = graph.isEmpty() ? program.model() : program.functions().get(graph).model();
            GraphModel.Node node = model.node(endpoint.substring(0, dot));
            GraphModel.Port port = node == null ? null : node.port(endpoint.substring(dot + 1));
            return port != null && port.flow();
        } catch (RuntimeException failure) {
            return false;
        }
    }
}
