package dev.sixik.unigui.xaml.shader;

import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.UiName;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.edit.ElementListEdit;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.GraphDefinition;

import java.util.*;

/**
 * Правки документа графа шейдера как обычные {@link Edit}: ноды, провода, рамки, параметры и настройки корня. Все
 * идут через {@code EditorSession.apply}, поэтому отменяются и повторяются вместе с правками текста.
 *
 * <p>Правка графа отклоняется, только если она добавляет ошибку описания: провод не тех типов, цикл, неверное
 * значение. Ошибки, которые уже были, правке не мешают: автор, понизивший версию, может удалить лишние ноды. Сборка
 * целиком (подключён ли каждый обязательный вход) не проверяется: граф собирают по шагам.</p>
 */
public final class ShaderGraphEdits {
    /**
     * Корень документа.
     */
    public static final String ROOT = "ShaderGraph";
    private static final String GRAPH = "Graph";
    private static final String PARAMETERS = "Parameters";
    private static final String FRAGMENT = "Graph";

    private ShaderGraphEdits() {
    }

    /**
     * @param root корень документа
     * @return {@code true}, если это документ графа шейдера
     */
    public static boolean isShaderGraph(UiNode root) {
        return root != null && root.type().local().equals(ROOT);
    }

    /**
     * Текст нового документа.
     *
     * @param name   имя шейдера
     * @param target цель
     * @return документ с одной нодой выхода
     */
    public static String template(String name, ShaderTarget target) {
        StringBuilder output = new StringBuilder("    <Node Id=\"Output\" Type=\"Output\" X=\"320\" Y=\"0\"");
        for (ShaderTarget.Output pin : target.outputs()) {
            if (pin.id().equals("Color")) output.append(" Color=\"#7FB2FF\"");
        }
        output.append("/>\n");
        return "<ShaderGraph x:Name=\"" + name + "\" Target=\"" + target.id() + "\" Version=\""
                + ShaderGraphDocument.DEFAULT_VERSION + "\" xmlns:x=\"" + dev.sixik.unigui.xaml.XamlNamespaces.LANGUAGE + "\">\n"
                + "  <ShaderGraph.Parameters>\n  </ShaderGraph.Parameters>\n  <ShaderGraph.Graph>\n" + output
                + "  </ShaderGraph.Graph>\n</ShaderGraph>\n";
    }

    /**
     * Читает граф без проверок типов.
     *
     * @param root корень документа
     * @return граф; пустой, если его нет
     */
    public static GraphDefinition read(UiNode root) {
        return GraphDefinition.read(ElementListEdit.items(root, ROOT, GRAPH), root.location(), "ShaderGraph.Graph",
                Set.of(), (at, message) -> new XamlLoadException(message, at, null));
    }

    /**
     * Разбирает документ для редактора.
     *
     * @param id   имя шейдера
     * @param root корень документа
     * @return отчёт; документ, который не разбирается, даёт отчёт с одной ошибкой
     */
    public static ShaderGraphCompiler.Report analyze(String id, UiNode root) {
        try {
            return ShaderGraphCompiler.analyze(ShaderGraphDocument.parse(id, UiDocument.of(root)));
        } catch (XamlLoadException failure) {
            return new ShaderGraphCompiler.Report(Map.of(),
                    List.of(new ShaderGraphCompiler.Problem(null, ShaderGraphCompiler.text(failure),
                            failure.diagnostics().get(0).location())), null, null);
        }
    }

    /**
     * @param root корень документа
     * @param type тип ноды
     * @return идентификатор вида {@code Math_Add_1}, которого в графе ещё нет
     */
    public static String freshId(UiNode root, String type) {
        String base = type.replaceAll("[^A-Za-z0-9_]", "_");
        Set<String> used = new LinkedHashSet<>();
        for (UiContent item : ElementListEdit.items(root, ROOT, GRAPH)) {
            if (item instanceof UiNode node) node.attributeText("Id").ifPresent(used::add);
        }
        for (int i = 1; ; i++) {
            String candidate = base + "_" + i;
            if (!used.contains(candidate)) return candidate;
        }
    }

    /**
     * Добавляет ноду.
     *
     * @param root       корень документа
     * @param id         идентификатор
     * @param type       тип
     * @param attributes значения входов и настройки
     * @param x          положение
     * @param y          положение
     * @return правка
     */
    public static Edit addNode(UiNode root, String id, String type, Map<String, String> attributes, float x, float y) {
        return graph(root, "Add node " + type, items -> {
            if (indexOf(items, "Node", id) >= 0)
                throw new IllegalArgumentException("Graph node '" + id + "' already exists.");
            UiNode node = UiNode.of("Node").set("Id", id).set("Type", type);
            attributes.forEach(node::set);
            items.add(node.set("X", number(x)).set("Y", number(y)));
        }, true, null);
    }

    /**
     * Удаляет ноду вместе с её проводами.
     *
     * @param root корень документа
     * @param id   идентификатор
     * @return правка
     */
    public static Edit removeNode(UiNode root, String id) {
        return graph(root, "Remove node " + id, items -> {
            int index = indexOf(items, "Node", id);
            if (index < 0) throw new IllegalArgumentException("No graph node '" + id + "'.");
            items.remove(index);
            items.removeIf(item -> isWire(item) && (touches(((UiNode) item).attributeText("From", ""), id)
                    || touches(((UiNode) item).attributeText("To", ""), id)));
        }, true, null);
    }

    /**
     * Задаёт или снимает значение входа или настройку ноды.
     *
     * @param root   корень документа
     * @param nodeId нода
     * @param name   имя атрибута
     * @param value  значение или {@code null}
     * @return правка
     */
    public static Edit setAttribute(UiNode root, String nodeId, String name, String value) {
        return graph(root, (value == null ? "Clear " : "Set ") + name + " on " + nodeId, items -> {
            int index = indexOf(items, "Node", nodeId);
            if (index < 0) throw new IllegalArgumentException("No graph node '" + nodeId + "'.");
            if (name.equals("Id") || name.equals("Type")) {
                throw new IllegalArgumentException("The " + name + " of a node cannot be changed; replace the node.");
            }
            UiNode copy = ((UiNode) items.get(index)).copy();
            if (value == null) copy.remove(null, UiName.of(name));
            else copy.set(name, value);
            items.set(index, copy);
        }, true, "value:" + nodeId + "." + name);
    }

    /**
     * Передвигает ноды и рамки одним шагом отмены.
     *
     * @param root      корень документа
     * @param positions новые положения {@code {x, y}} по идентификаторам нод
     * @param comments  рамки в новом виде
     * @return правка
     */
    public static Edit arrange(UiNode root, Map<String, float[]> positions, List<GraphDefinition.Comment> comments) {
        return graph(root, "Move nodes", items -> {
            for (Map.Entry<String, float[]> entry : positions.entrySet()) {
                int index = indexOf(items, "Node", entry.getKey());
                if (index < 0) throw new IllegalArgumentException("No graph node '" + entry.getKey() + "'.");
                items.set(index, ((UiNode) items.get(index)).copy()
                        .set("X", number(entry.getValue()[0])).set("Y", number(entry.getValue()[1])));
            }
            for (GraphDefinition.Comment comment : comments) {
                int index = indexOf(items, "Comment", comment.id());
                if (index < 0) throw new IllegalArgumentException("No comment '" + comment.id() + "'.");
                items.set(index, write(comment));
            }
        }, false, null);
    }

    /**
     * Соединяет выход со входом. Вход принимает один провод: прежний уходит.
     *
     * @param root корень документа
     * @param from источник {@code нода.пин}
     * @param to   приёмник {@code нода.пин}
     * @return правка
     */
    public static Edit connect(UiNode root, String from, String to) {
        return graph(root, "Connect " + from + " to " + to, items -> {
            items.removeIf(item -> isWire(item) && ((UiNode) item).attributeText("To", "").equals(to));
            items.add(UiNode.of("Wire").set("From", from).set("To", to));
        }, true, null);
    }

    /**
     * Убирает провод.
     *
     * @param root корень документа
     * @param from источник
     * @param to   приёмник
     * @return правка
     */
    public static Edit disconnect(UiNode root, String from, String to) {
        return graph(root, "Disconnect " + from + " from " + to, items -> {
            boolean removed = items.removeIf(item -> isWire(item) && ((UiNode) item).attributeText("From", "").equals(from)
                    && ((UiNode) item).attributeText("To", "").equals(to));
            if (!removed) throw new IllegalArgumentException("No wire from " + from + " to " + to + ".");
        }, false, null);
    }

    /**
     * Вставляет ноды и провода, например из буфера обмена.
     *
     * @param root  корень документа
     * @param label подпись шага отмены
     * @param added узлы {@code <Node>}, {@code <Wire>} и {@code <Comment>}
     * @return правка
     */
    public static Edit insert(UiNode root, String label, List<UiNode> added) {
        return graph(root, label, items -> {
            for (UiNode node : added) {
                String type = node.type().local();
                String id = node.attributeText("Id", "");
                if (!type.equals("Wire") && indexOf(items, type, id) >= 0) {
                    throw new IllegalArgumentException("Graph " + type.toLowerCase(java.util.Locale.ROOT) + " '" + id
                            + "' already exists.");
                }
                items.add(node.copy());
            }
        }, true, null);
    }

    /**
     * @param root    корень документа
     * @param comment новая рамка
     * @return правка
     */
    public static Edit addComment(UiNode root, GraphDefinition.Comment comment) {
        return graph(root, "Add comment", items -> {
            if (indexOf(items, "Comment", comment.id()) >= 0) {
                throw new IllegalArgumentException("Comment '" + comment.id() + "' already exists.");
            }
            items.add(write(comment));
        }, false, null);
    }

    /**
     * @param root корень документа
     * @param id   рамка
     * @return правка
     */
    public static Edit removeComment(UiNode root, String id) {
        return graph(root, "Remove comment", items -> {
            int index = indexOf(items, "Comment", id);
            if (index < 0) throw new IllegalArgumentException("No comment '" + id + "'.");
            items.remove(index);
        }, false, null);
    }

    /**
     * Записывает ноды, рамки и провода между ними текстом {@code <Graph>}: его можно вставить в другой граф шейдера.
     *
     * @param root корень документа
     * @param ids  ноды и рамки
     * @return текст; пустая строка, если копировать нечего
     */
    public static String copy(UiNode root, java.util.Collection<String> ids) {
        Set<String> chosen = new LinkedHashSet<>();
        UiNode fragment = UiNode.of(FRAGMENT);
        List<UiContent> items = ElementListEdit.items(root, ROOT, GRAPH);
        for (UiContent item : items) {
            if (!(item instanceof UiNode node) || isWire(node)) continue;
            String id = node.attributeText("Id", "");
            if (!ids.contains(id)) continue;
            chosen.add(id);
            fragment.add(node.copy());
        }
        for (UiContent item : items) {
            if (item instanceof UiNode wire && isWire(wire) && chosen.contains(nodeOf(wire.attributeText("From", "")))
                    && chosen.contains(nodeOf(wire.attributeText("To", "")))) fragment.add(wire.copy());
        }
        return chosen.isEmpty() ? "" : dev.sixik.unigui.xaml.format.XamlFormat.INSTANCE.write(UiDocument.of(fragment));
    }

    /**
     * Готовит вставку текста из {@link #copy}: идентификаторы меняются на свободные, левый верхний угол встаёт в
     * точку. Второй выход в граф, где он уже есть, не вставляется.
     *
     * @param root корень документа
     * @param text текст
     * @param x    левый край
     * @param y    верхний край
     * @return вставка или пусто, если текст не кусок графа
     */
    public static Optional<Pasted> paste(UiNode root, String text, float x, float y) {
        UiNode fragment;
        try {
            if (text == null || text.isBlank()) return Optional.empty();
            fragment = dev.sixik.unigui.xaml.format.XamlFormat.INSTANCE.read(text).root();
        } catch (RuntimeException notAGraph) {
            return Optional.empty();
        }
        if (!fragment.type().local().equals(FRAGMENT)) return Optional.empty();
        boolean hasOutput = read(root).nodes().stream().anyMatch(node -> node.type().equals(ShaderGraphCompiler.OUTPUT));
        Set<String> used = new LinkedHashSet<>();
        for (UiContent item : ElementListEdit.items(root, ROOT, GRAPH)) {
            if (item instanceof UiNode node) used.add(node.attributeText("Id", ""));
        }
        Map<String, String> ids = new java.util.LinkedHashMap<>();
        float left = Float.MAX_VALUE;
        float top = Float.MAX_VALUE;
        for (UiNode node : fragment.children()) {
            if (isWire(node)) continue;
            if (hasOutput && node.attributeText("Type", "").equals(ShaderGraphCompiler.OUTPUT)) continue;
            String id = node.attributeText("Id", "");
            String candidate = id;
            String base = id.replaceAll("_?[0-9]+$", "");
            for (int i = 1; !used.add(candidate); i++) candidate = base + "_" + i;
            ids.put(id, candidate);
            left = Math.min(left, coordinate(node, "X"));
            top = Math.min(top, coordinate(node, "Y"));
        }
        if (ids.isEmpty()) return Optional.empty();
        float dx = x - left;
        float dy = y - top;
        List<UiNode> added = new ArrayList<>();
        for (UiNode source : fragment.children()) {
            UiNode node = source.copy();
            if (isWire(node)) {
                String from = node.attributeText("From", "");
                String to = node.attributeText("To", "");
                if (!ids.containsKey(nodeOf(from)) || !ids.containsKey(nodeOf(to))) continue;
                node.set("From", ids.get(nodeOf(from)) + from.substring(from.indexOf('.')));
                node.set("To", ids.get(nodeOf(to)) + to.substring(to.indexOf('.')));
            } else {
                String id = ids.get(node.attributeText("Id", ""));
                if (id == null) continue;
                node.set("Id", id).set("X", number(Math.round(coordinate(node, "X") + dx)))
                        .set("Y", number(Math.round(coordinate(node, "Y") + dy)));
            }
            added.add(node);
        }
        return Optional.of(new Pasted(insert(root, "Paste", added), List.copyOf(ids.values())));
    }

    private static String nodeOf(String endpoint) {
        int dot = endpoint.indexOf('.');
        return dot < 0 ? "" : endpoint.substring(0, dot);
    }

    private static float coordinate(UiNode node, String name) {
        try {
            return Float.parseFloat(node.attributeText(name, "0"));
        } catch (NumberFormatException none) {
            return 0.0f;
        }
    }

    /**
     * @param root корень документа
     * @return объявленные параметры в порядке документа, без проверок
     */
    public static List<ShaderParameter> parameters(UiNode root) {
        List<ShaderParameter> found = new ArrayList<>();
        for (UiContent item : ElementListEdit.items(root, ROOT, PARAMETERS)) {
            if (!(item instanceof UiNode node) || !node.type().local().equals("Parameter")) continue;
            found.add(new ShaderParameter(node.attributeText("Name", ""), node.attributeText("Type", ShaderTypes.FLOAT),
                    node.attributeText("Default", ""), node.attributeText("Description", "")));
        }
        return found;
    }

    // ------------------------------------------------------------------ параметры и настройки

    /**
     * Добавляет параметр.
     *
     * @param root      корень документа
     * @param parameter параметр
     * @return правка
     */
    public static Edit addParameter(UiNode root, ShaderParameter parameter) {
        return ElementListEdit.of(root, ROOT, PARAMETERS, "Add parameter " + parameter.name(), items -> {
            if (indexOf(items, "Parameter", parameter.name()) >= 0) {
                throw new IllegalArgumentException("Parameter '" + parameter.name() + "' already exists.");
            }
            items.add(write(parameter));
        }, ShaderGraphEdits::parses, null);
    }

    /**
     * Заменяет параметр. Если меняется имя, ноды {@code Parameter.<имя>} переименовываются тем же шагом отмены.
     *
     * @param root   корень документа
     * @param name   прежнее имя
     * @param change параметр в новом виде
     * @return правка
     */
    public static Edit setParameter(UiNode root, String name, ShaderParameter change) {
        Edit parameters = ElementListEdit.of(root, ROOT, PARAMETERS, "Edit parameter " + name, items -> {
            int index = indexOf(items, "Parameter", name);
            if (index < 0) throw new IllegalArgumentException("No parameter '" + name + "'.");
            if (!change.name().equals(name) && indexOf(items, "Parameter", change.name()) >= 0) {
                throw new IllegalArgumentException("Parameter '" + change.name() + "' already exists.");
            }
            items.set(index, write(change));
        }, ShaderGraphEdits::parses, change.name().equals(name) ? "parameter:" + name : null);
        if (change.name().equals(name)) return parameters;
        Edit nodes = graph(root, "Rename parameter", items -> {
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i) instanceof UiNode node && node.type().local().equals("Node")
                        && node.attributeText("Type", "").equals("Parameter." + name)) {
                    items.set(i, node.copy().set("Type", "Parameter." + change.name()));
                }
            }
        }, false, null);
        return Edits.group("Rename parameter " + name + " to " + change.name(), List.of(parameters, nodes));
    }

    /**
     * Убирает параметр. Ноды, которые его читают, остаются и показывают ошибку.
     *
     * @param root корень документа
     * @param name имя
     * @return правка
     */
    public static Edit removeParameter(UiNode root, String name) {
        return ElementListEdit.of(root, ROOT, PARAMETERS, "Remove parameter " + name, items -> {
            int index = indexOf(items, "Parameter", name);
            if (index < 0) throw new IllegalArgumentException("No parameter '" + name + "'.");
            items.remove(index);
        }, null, null);
    }

    /**
     * Задаёт настройку корня: {@code Target}, {@code Version}, {@code Fallback}, {@code Description}.
     *
     * @param root  корень документа
     * @param name  имя
     * @param value значение или {@code null}, чтобы снять
     * @return правка
     */
    public static Edit setSetting(UiNode root, String name, String value) {
        return value == null || value.isEmpty() ? Edits.removeProperty(root, name) : Edits.setProperty(root, name, value);
    }

    /**
     * @param root корень документа
     * @param name имя настройки
     * @return значение или пусто
     */
    public static Optional<String> setting(UiNode root, String name) {
        return root.attributeText(name);
    }

    private static Edit graph(UiNode root, String label, ElementListEdit.Change change, boolean verify, String mergeKey) {
        if (!verify) return ElementListEdit.of(root, ROOT, GRAPH, label, change, null, mergeKey);
        Set<String> before = problems(root);
        return ElementListEdit.of(root, ROOT, GRAPH, label, change, after -> {
            for (String problem : problems(after)) if (!before.contains(problem)) return Optional.of(problem);
            return Optional.empty();
        }, mergeKey);
    }

    // ------------------------------------------------------------------ служебное

    /**
     * Ошибки описания графа: от них зависит, примет ли он правку.
     */
    private static Set<String> problems(UiNode root) {
        Set<String> found = new LinkedHashSet<>();
        for (ShaderGraphCompiler.Problem problem : analyze("edit", root).problems()) found.add(problem.message());
        return found;
    }

    private static Optional<String> parses(UiNode root) {
        try {
            ShaderGraphDocument.parse("edit", UiDocument.of(root));
            return Optional.empty();
        } catch (XamlLoadException failure) {
            return Optional.of(failure.getMessage());
        }
    }

    private static UiNode write(ShaderParameter parameter) {
        UiNode node = UiNode.of("Parameter").set("Name", parameter.name()).set("Type", parameter.type());
        if (!parameter.defaultValue().isEmpty()) node.set("Default", parameter.defaultValue());
        if (!parameter.description().isEmpty()) node.set("Description", parameter.description());
        return node;
    }

    private static UiNode write(GraphDefinition.Comment comment) {
        return UiNode.of("Comment").set("Id", comment.id()).set("Text", comment.text())
                .set("X", number(comment.x())).set("Y", number(comment.y()))
                .set("Width", number(comment.width())).set("Height", number(comment.height()));
    }

    private static boolean isWire(UiContent item) {
        return item instanceof UiNode node && node.type().local().equals("Wire");
    }

    private static boolean touches(String endpoint, String nodeId) {
        return endpoint.startsWith(nodeId + ".");
    }

    private static int indexOf(List<UiContent> items, String type, String id) {
        String key = type.equals("Parameter") ? "Name" : "Id";
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof UiNode node && node.type().local().equals(type)
                    && id.equals(node.attributeText(key, ""))) return i;
        }
        return -1;
    }

    private static String number(float value) {
        return value == Math.rint(value) ? Long.toString((long) value) : Float.toString(value);
    }

    /**
     * Вставка куска графа.
     *
     * @param edit правка
     * @param ids  новые идентификаторы нод и рамок
     */
    public record Pasted(Edit edit, List<String> ids) {
    }
}
