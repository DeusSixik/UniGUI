package dev.sixik.unigui.xaml.logic;

import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.ElementListEdit;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Где в документе лежат ноды и провода: граф событий ({@code Component.Graph}) или граф одной функции
 * ({@code <Function>} внутри {@code Component.Functions}). Граф событий обозначается пустым именем.
 *
 * <p>Правки графов и переименования работают через этот класс, поэтому одинаковы для обоих мест.</p>
 */
public final class GraphSource {
    /**
     * Имя графа событий.
     */
    public static final String EVENTS = "";
    static final String OWNER = "Component";
    static final String GRAPH = "Graph";
    static final String FUNCTIONS = "Functions";

    private GraphSource() {
    }

    /**
     * @param root корень документа
     * @return имена всех графов: граф событий первым, затем функции в порядке документа
     */
    public static List<String> names(UiNode root) {
        List<String> names = new ArrayList<>();
        names.add(EVENTS);
        for (UiContent item : ElementListEdit.items(root, OWNER, FUNCTIONS)) {
            if (item instanceof UiNode node && node.type().local().equals("Function")) {
                names.add(node.attributeText("Name", ""));
            }
        }
        return names;
    }

    /**
     * @param root корень документа
     * @param name имя функции или {@link #EVENTS}
     * @return элементы графа; у функции среди них есть и объявления {@code <Var>}
     */
    public static List<UiContent> items(UiNode root, String name) {
        if (name.isEmpty()) return ElementListEdit.items(root, OWNER, GRAPH);
        List<UiContent> functions = ElementListEdit.items(root, OWNER, FUNCTIONS);
        int index = functionIndex(functions, name);
        return index < 0 ? List.of() : ((UiNode) functions.get(index)).content();
    }

    /**
     * Правка элементов одного графа.
     *
     * @param root     корень документа
     * @param name     имя функции или {@link #EVENTS}
     * @param label    подпись шага отмены
     * @param change   изменение списка
     * @param check    проверка результата или {@code null}
     * @param mergeKey ключ слияния подряд идущих правок или {@code null}
     * @return правка
     */
    public static Edit edit(UiNode root, String name, String label, ElementListEdit.Change change,
                            ElementListEdit.Check check, String mergeKey) {
        if (name.isEmpty()) return ElementListEdit.of(root, OWNER, GRAPH, label, change, check, mergeKey);
        return ElementListEdit.of(root, OWNER, FUNCTIONS, label, functions -> {
            int index = functionIndex(functions, name);
            if (index < 0) throw new IllegalArgumentException("No function '" + name + "'.");
            UiNode function = (UiNode) functions.get(index);
            List<UiContent> items = new ArrayList<>(function.content());
            change.apply(items);
            functions.set(index, withContent(function, items));
        }, check, mergeKey == null ? null : name + "/" + mergeKey);
    }

    /**
     * Одна и та же правка во всех графах документа.
     *
     * @param root   корень документа
     * @param label  подпись
     * @param change получает имя графа и его элементы
     * @return не больше двух правок: графа событий и всех функций разом; графы без изменений пропускаются
     */
    public static List<Edit> editAll(UiNode root, String label, BiConsumer<String, List<UiContent>> change) {
        List<Edit> edits = new ArrayList<>();
        if (changes(ElementListEdit.items(root, OWNER, GRAPH), items -> change.accept(EVENTS, items))) {
            edits.add(edit(root, EVENTS, label, items -> change.accept(EVENTS, items), null, null));
        }
        ElementListEdit.Change functions = list -> {
            for (int i = 0; i < list.size(); i++) {
                if (!(list.get(i) instanceof UiNode function) || !function.type().local().equals("Function")) continue;
                List<UiContent> items = new ArrayList<>(function.content());
                change.accept(function.attributeText("Name", ""), items);
                if (!items.equals(function.content())) list.set(i, withContent(function, items));
            }
        };
        if (changes(ElementListEdit.items(root, OWNER, FUNCTIONS), functions)) {
            edits.add(ElementListEdit.of(root, OWNER, FUNCTIONS, label, functions, null, null));
        }
        return edits;
    }

    private static boolean changes(List<UiContent> before, ElementListEdit.Change change) {
        List<UiContent> after = new ArrayList<>(before);
        change.apply(after);
        return !after.equals(before);
    }

    /**
     * Копия элемента с другим содержимым: сам узел дерева не меняется, иначе отмена вернула бы уже изменённый.
     *
     * @param node  элемент
     * @param items новое содержимое
     * @return копия
     */
    public static UiNode withContent(UiNode node, List<UiContent> items) {
        UiNode copy = node.copy();
        for (UiContent item : List.copyOf(copy.content())) copy.remove(item);
        items.forEach(copy::add);
        return copy;
    }

    private static int functionIndex(List<UiContent> functions, String name) {
        for (int i = 0; i < functions.size(); i++) {
            if (functions.get(i) instanceof UiNode node && node.type().local().equals("Function")
                    && name.equals(node.attributeText("Name", ""))) return i;
        }
        return -1;
    }
}
