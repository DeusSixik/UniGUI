package dev.sixik.unigui.xaml.edit;

import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.format.XamlFormat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Виджеты в буфере обмена. Скопированное — обычная разметка, поэтому её можно вставить в другой документ, в редактор
 * кода или прислать другому автору, а разметку из текста — вставить в Designer.
 */
public final class WidgetFragments {
    /**
     * Обёртка нескольких виджетов; в документ она не попадает.
     */
    private static final String SEVERAL = "Widgets";
    private static final Set<String> NOT_WIDGETS = Set.of("Component", "Struct", "Graph", "Contract");

    private WidgetFragments() {
    }

    /**
     * Узлы, с которыми действие работает целиком: без тех, что лежат внутри других выбранных, в порядке документа.
     *
     * @param document документ
     * @param nodes    выбранные узлы
     * @return верхние узлы
     */
    public static List<UiNode> top(UiDocument document, Collection<UiNode> nodes) {
        Set<UiNode> wanted = Collections.newSetFromMap(new IdentityHashMap<>());
        wanted.addAll(nodes);
        List<UiNode> found = new ArrayList<>();
        collect(document.root(), wanted, found);
        // Узлы внутри property-элементов обход детей не видит: они остаются как есть.
        for (UiNode node : nodes)
            if (NodePath.find(document, node).isPresent() && !covered(found, node)) found.add(node);
        return found;
    }

    private static void collect(UiNode node, Set<UiNode> wanted, List<UiNode> found) {
        if (wanted.contains(node)) {
            found.add(node);
            return;
        }
        for (UiNode child : node.children()) collect(child, wanted, found);
    }

    private static boolean covered(List<UiNode> found, UiNode node) {
        for (UiNode top : found) if (contains(top, node)) return true;
        return false;
    }

    private static boolean contains(UiNode outer, UiNode node) {
        if (outer == node) return true;
        for (UiNode child : outer.children()) if (contains(child, node)) return true;
        return false;
    }

    /**
     * Записывает узлы текстом.
     *
     * @param nodes узлы
     * @return разметка; пустая строка, если узлов нет
     */
    public static String copy(List<UiNode> nodes) {
        if (nodes.isEmpty()) return "";
        if (nodes.size() == 1) return XamlFormat.INSTANCE.write(UiDocument.of(nodes.get(0).copy()));
        UiNode wrapper = UiNode.of(SEVERAL);
        for (UiNode node : nodes) wrapper.add(node.copy());
        return XamlFormat.INSTANCE.write(UiDocument.of(wrapper));
    }

    /**
     * Читает виджеты из текста.
     *
     * @param text текст буфера обмена
     * @return узлы; пусто, если это не разметка виджетов
     */
    public static List<UiNode> read(String text) {
        if (text == null || !text.stripLeading().startsWith("<")) return List.of();
        UiNode root;
        try {
            root = XamlFormat.INSTANCE.read(text).root();
        } catch (RuntimeException notMarkup) {
            return List.of();
        }
        List<UiNode> nodes = root.type().local().equals(SEVERAL) ? root.children() : List.of(root);
        for (UiNode node : nodes) if (NOT_WIDGETS.contains(node.type().local())) return List.of();
        return nodes.stream().map(UiNode::copy).toList();
    }

    /**
     * Вставляет узлы подряд одним шагом отмены и выбирает их. Имена, которые уже заняты, меняются на свободные.
     *
     * @param session сессия
     * @param parent  куда вставить
     * @param index   место среди детей
     * @param nodes   новые узлы
     * @param label   описание шага отмены
     * @return {@code true}, если вставлены все; иначе причина в {@link EditorSession.Channel#EDIT}
     */
    public static boolean insert(EditorSession session, UiNode parent, int index, List<UiNode> nodes, String label) {
        if (nodes.isEmpty()) return false;
        boolean done = session.transaction(label, () -> {
            int at = index;
            for (UiNode node : nodes) {
                WidgetVariables.renameCopies(session.document().root(), node);
                if (!session.apply(Edits.addChild(parent, at++, node))) return false;
            }
            return true;
        });
        if (done) session.selectAll(nodes);
        return done;
    }
}
