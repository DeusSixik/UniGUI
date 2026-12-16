package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.edit.Hierarchy;
import dev.sixik.unigui.xaml.edit.WidgetFragments;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Структурные правки документа, которыми пользуются палитра, иерархия и меню Edit. Каждая правка идёт через
 * {@link EditorSession#apply}, поэтому попадает в историю отмены и в событие изменения документа.
 */
final class UiEdits {
    private UiEdits() {
    }

    /**
     * Добавляет в документ новый узел указанного типа. Узел попадает в выбранный контейнер; если выбранный узел
     * детей не принимает, поднимаемся к ближайшему предку, который принимает.
     *
     * @param session сессия
     * @param type    тип нового виджета
     * @return добавленный узел или пусто, если принять его некому
     */
    static Optional<UiNode> insert(EditorSession session, TypeInfo<?> type) {
        UiNode target = container(session).orElse(null);
        if (target == null || isSelf(session, type)) return Optional.empty();
        UiNode created = new UiNode(type.name());
        if (!session.apply(Edits.addChild(target, target.children().size(), created))) return Optional.empty();
        session.select(created);
        return Optional.of(created);
    }

    /**
     * Добавляет новый узел в указанное место: в сам узел, если он принимает детей, иначе в ближайшего предка,
     * который принимает.
     *
     * @param session сессия
     * @param type    тип нового виджета
     * @param target  узел, на который бросили или который выбран
     * @return добавленный узел или пусто, если принять его некому
     */
    static Optional<UiNode> insertInto(EditorSession session, TypeInfo<?> type, UiNode target) {
        UiNode container = container(session, target).orElse(null);
        if (container == null || isSelf(session, type)) return Optional.empty();
        UiNode created = new UiNode(type.name());
        if (!session.apply(Edits.addChild(container, container.children().size(), created))) return Optional.empty();
        session.select(created);
        return Optional.of(created);
    }

    /**
     * Переносит узел на строку иерархии: внутрь, если строка принимает детей, иначе следом за ней.
     *
     * @param session сессия
     * @param node    переносимый узел
     * @param row     узел, на который бросили
     * @return {@code true}, если узел перенесён
     */
    static boolean moveOnto(EditorSession session, UiNode node, UiNode row) {
        UiNode root = session.document().root();
        if (node == root || node == row || isInside(node, row)) return false;
        UiNode parent;
        int index;
        Optional<TypeInfo<?>> type = session.schema().type(row.type());
        if (type.isPresent() && type.get().acceptsChildren() && !isComponentRoot(root, row)) {
            parent = row;
            index = row.children().size();
        } else {
            parent = Hierarchy.parentOf(session.document(), row).orElse(null);
            if (parent == null) return false;
            index = parent.children().indexOf(row) + 1;
        }
        Optional<UiNode> oldParent = Hierarchy.parentOf(session.document(), node);
        if (oldParent.isPresent() && oldParent.get() == parent && parent.children().indexOf(node) < index) index--;
        return session.apply(Edits.move(session.document(), node, parent, index));
    }

    /**
     * Место, куда узел будет вставлен относительно строки иерархии.
     */
    enum DropPosition {
        BEFORE,
        INSIDE,
        AFTER
    }

    /**
     * Определяет drop-зону строки. У контейнера центральная часть означает вложение, у листа — перестановку до или после.
     */
    static DropPosition dropPosition(EditorSession session, UiNode target, float rowTop, float rowHeight, float pointerY) {
        if (session == null || target == null || rowHeight <= 0.0f) return null;
        float relative = Math.max(0.0f, Math.min(1.0f, (pointerY - rowTop) / rowHeight));
        boolean acceptsChildren = !isComponentRoot(session.document().root(), target)
                && session.schema().type(target.type()).map(TypeInfo::acceptsChildren).orElse(false);
        if (acceptsChildren) {
            if (relative < 0.25f) return DropPosition.BEFORE;
            if (relative > 0.75f) return DropPosition.AFTER;
            return DropPosition.INSIDE;
        }
        return relative < 0.5f ? DropPosition.BEFORE : DropPosition.AFTER;
    }

    /**
     * @return {@code true}, если выбранные узлы можно переместить в это место
     */
    static boolean canMoveAt(EditorSession session, UiNode dragged, UiNode target, DropPosition position) {
        return movePlan(session, dragged, target, position) != null;
    }

    /**
     * Перемещает выбранные узлы до строки, внутрь неё или после неё одной отменяемой правкой.
     */
    static boolean moveAt(EditorSession session, UiNode dragged, UiNode target, DropPosition position) {
        MovePlan plan = movePlan(session, dragged, target, position);
        if (plan == null) return false;
        boolean moved = session.transaction("Move", () -> {
            for (UiNode node : plan.nodes()) {
                if (!session.apply(Edits.remove(session.document(), node))) return false;
            }
            int index = insertionIndex(plan.parent(), target, position);
            if (index < 0) return false;
            for (int i = 0; i < plan.nodes().size(); i++) {
                if (!session.apply(Edits.addChild(plan.parent(), index + i, plan.nodes().get(i)))) return false;
            }
            return true;
        });
        if (moved) session.selectAll(plan.nodes());
        return moved;
    }

    private static MovePlan movePlan(EditorSession session, UiNode dragged, UiNode target, DropPosition position) {
        if (session == null || dragged == null || target == null || position == null) return null;
        UiNode root = session.document().root();
        Map<UiNode, Integer> order = new IdentityHashMap<>();
        Map<UiNode, Hierarchy.Row> rows = new IdentityHashMap<>();
        List<Hierarchy.Row> documentRows = Hierarchy.rows(session.document(), session.schema());
        for (int i = 0; i < documentRows.size(); i++) {
            Hierarchy.Row row = documentRows.get(i);
            order.put(row.node(), i);
            rows.put(row.node(), row);
        }
        Hierarchy.Row targetRow = rows.get(target);
        if (targetRow == null || !targetRow.structureEditable()) return null;

        List<UiNode> nodes = session.selection().contains(dragged) ? movable(session) : new ArrayList<>(List.of(dragged));
        if (nodes.isEmpty() || nodes.contains(target)) return null;
        for (UiNode node : nodes) {
            Hierarchy.Row row = rows.get(node);
            if (node == root || row == null || !row.structureEditable()
                    || WidgetRoot.isComponent(root) && root.children().contains(node)) return null;
        }
        nodes.sort(Comparator.comparingInt(node -> order.getOrDefault(node, Integer.MAX_VALUE)));

        UiNode parent;
        if (position == DropPosition.INSIDE) {
            if (isComponentRoot(root, target)
                    || !session.schema().type(target.type()).map(TypeInfo::acceptsChildren).orElse(false)) return null;
            parent = target;
        } else {
            if (isComponentBodyRoot(root, target)) return null;
            parent = Hierarchy.parentOf(session.document(), target).orElse(null);
            if (parent == null) return null;
        }
        for (UiNode node : nodes) {
            if (node == parent || isInside(node, parent)) return null;
        }

        List<UiNode> original = parent.children();
        List<UiNode> remaining = new ArrayList<>(original);
        remaining.removeAll(nodes);
        int index = position == DropPosition.INSIDE ? remaining.size() : remaining.indexOf(target)
                + (position == DropPosition.AFTER ? 1 : 0);
        if (index < 0 || index > remaining.size()) return null;

        boolean sameParent = true;
        for (UiNode node : nodes) {
            if (Hierarchy.parentOf(session.document(), node).orElse(null) != parent) sameParent = false;
            if (Edits.move(session.document(), node, parent, index).check(session.schema()).isPresent()) return null;
        }
        List<UiNode> movedOrder = new ArrayList<>(remaining);
        movedOrder.addAll(index, nodes);
        if (sameParent && movedOrder.equals(original)) return null;
        return new MovePlan(List.copyOf(nodes), parent);
    }

    private static int insertionIndex(UiNode parent, UiNode target, DropPosition position) {
        if (position == DropPosition.INSIDE) return parent.children().size();
        int index = parent.children().indexOf(target);
        return index < 0 ? -1 : index + (position == DropPosition.AFTER ? 1 : 0);
    }

    private static boolean isComponentBodyRoot(UiNode root, UiNode node) {
        return WidgetRoot.isComponent(root) && root.children().contains(node);
    }

    private record MovePlan(List<UiNode> nodes, UiNode parent) {
    }

    /**
     * @return выбранные виджеты для обёртки; в отличие от переноса, годится и самый верхний виджет документа
     */
    static List<UiNode> wrappable(EditorSession session) {
        List<UiNode> nodes = movable(session);
        UiNode root = session.document().root();
        UiNode top = WidgetRoot.body(root).orElse(null);
        if (nodes.isEmpty() && top != null && session.selected().filter(top::equals).isPresent()) return List.of(top);
        return nodes;
    }

    /**
     * @return {@code true}, если {@code inner} лежит внутри {@code outer} на любой глубине
     */
    private static boolean isInside(UiNode outer, UiNode inner) {
        for (UiNode child : outer.children()) {
            if (child == inner || isInside(child, inner)) return true;
        }
        return false;
    }

    /**
     * Компонент внутри самого себя строился бы бесконечно.
     */
    private static boolean isSelf(EditorSession session, TypeInfo<?> type) {
        return WidgetRoot.name(session.document().root()).filter(type.name()::sameAs).isPresent();
    }

    /**
     * Ближайший к выбору узел, принимающий детей: сам выбранный, затем его предки.
     */
    private static Optional<UiNode> container(EditorSession session) {
        return container(session, session.selected().orElse(session.document().root()));
    }

    /**
     * Ближайший к узлу принимающий детей: сам узел, затем его предки.
     */
    private static Optional<UiNode> container(EditorSession session, UiNode start) {
        UiNode root = session.document().root();
        UiNode node = start;
        if (isComponentRoot(root, node)) {
            // Корень компонента — не виджет: без тела новый узел станет телом, с телом вставка идёт в тело.
            if (node.children().isEmpty()) return Optional.of(node);
            node = node.children().get(0);
        }
        while (node != null) {
            if (isComponentRoot(root, node)) return Optional.empty(); // поднялись выше тела: принять некому
            Optional<TypeInfo<?>> type = session.schema().type(node.type());
            if (type.isPresent() && type.get().acceptsChildren()) return Optional.of(node);
            node = Hierarchy.parentOf(session.document(), node).orElse(null);
        }
        return Optional.empty();
    }

    /**
     * @return {@code true}, если узел — корень документа компонента ({@code <Component>})
     */
    static boolean isComponentRoot(UiNode documentRoot, UiNode node) {
        return node == documentRoot && WidgetRoot.isComponent(node);
    }

    // ------------------------------------------------------------------ выбранные узлы

    /**
     * Узлы, с которыми работают Delete, Duplicate и перенос: верхние из выбранных, без корня документа.
     *
     * @param session сессия
     * @return узлы в порядке документа
     */
    static List<UiNode> movable(EditorSession session) {
        UiNode root = session.document().root();
        // Единственный корневой виджет компонента обязателен: без него документ перестаёт разбираться.
        boolean component = WidgetRoot.isComponent(root);
        return WidgetFragments.top(session.document(), session.selection().stream()
                .filter(node -> node != root && !(component && root.children().contains(node))).toList());
    }

    /**
     * Удаляет выбранные узлы; корень удалить нельзя.
     *
     * @param session сессия
     * @return {@code true}, если узлы удалены
     */
    static boolean deleteSelected(EditorSession session) {
        List<UiNode> nodes = movable(session);
        if (nodes.isEmpty()) return false;
        UiNode parent = Hierarchy.parentOf(session.document(), nodes.get(0)).orElse(null);
        // Дорожкам удалённого виджета двигать нечего: они уходят вместе с ним, одним шагом отмены.
        List<String> names = nodes.stream().flatMap(node -> WidgetVariables.inside(node).stream())
                .flatMap(found -> WidgetVariables.name(found).stream()).toList();
        UiNode root = session.document().root();
        boolean animated = !AnimationEdits.using(root, names).isEmpty();
        boolean done = nodes.size() == 1 && !animated ? session.apply(Edits.remove(session.document(), nodes.get(0)))
                : session.transaction("Delete", () -> {
            if (animated && !session.apply(AnimationEdits.removeTracks(root, names))) return false;
            for (UiNode node : nodes) if (!session.apply(Edits.remove(session.document(), node))) return false;
            return true;
        });
        if (done && parent != null) session.select(parent);
        return done;
    }

    /**
     * Создаёт копии выбранных узлов: каждую сразу после своего узла.
     *
     * @param session сессия
     * @return {@code true}, если копии добавлены
     */
    static boolean duplicateSelected(EditorSession session) {
        List<UiNode> nodes = movable(session);
        if (nodes.isEmpty()) return false;
        List<UiNode> copies = new ArrayList<>();
        boolean done = session.transaction("Duplicate", () -> {
            for (UiNode node : nodes) {
                UiNode parent = Hierarchy.parentOf(session.document(), node).orElse(null);
                if (parent == null) return false;
                UiNode copy = node.copy();
                WidgetVariables.renameCopies(session.document().root(), copy); // имя виджета в документе единственное
                if (!session.apply(Edits.addChild(parent, parent.children().indexOf(node) + 1, copy))) return false;
                copies.add(copy);
            }
            return true;
        });
        if (done) session.selectAll(copies);
        return done;
    }

    /**
     * Сдвигает выбранные узлы среди соседей.
     *
     * @param session сессия
     * @param delta   на сколько позиций: -1 выше, 1 ниже
     * @return {@code true}, если сдвинуты все; если одному двигаться некуда, на месте остаются все
     */
    static boolean moveSelected(EditorSession session, int delta) {
        List<UiNode> nodes = new ArrayList<>(movable(session));
        if (nodes.isEmpty()) return false;
        if (delta > 0) java.util.Collections.reverse(nodes); // соседи в выборе не должны перепрыгивать друг через друга
        for (UiNode node : nodes) {
            UiNode parent = Hierarchy.parentOf(session.document(), node).orElse(null);
            int target = parent == null ? -1 : parent.children().indexOf(node) + delta;
            if (target < 0 || target >= parent.children().size()) return false;
        }
        return session.transaction("Move", () -> {
            for (UiNode node : nodes) {
                UiNode parent = Hierarchy.parentOf(session.document(), node).orElseThrow();
                if (!session.apply(Edits.move(session.document(), node, parent, parent.children().indexOf(node) + delta))) {
                    return false;
                }
            }
            return true;
        });
    }

    /**
     * Переносит на строку иерархии узел, а если он выбран вместе с другими — все выбранные, сохраняя их порядок.
     *
     * @param session сессия
     * @param dragged узел, за который тянут
     * @param row     узел, на который бросили
     * @return {@code true}, если перенесены все
     */
    static boolean moveAllOnto(EditorSession session, UiNode dragged, UiNode row) {
        List<UiNode> nodes = session.selection().contains(dragged) ? movable(session) : List.of(dragged);
        if (nodes.size() < 2) return moveOnto(session, dragged, row);
        for (UiNode node : nodes) if (node == row || isInside(node, row)) return false;
        Optional<TypeInfo<?>> type = session.schema().type(row.type());
        boolean inside = type.isPresent() && type.get().acceptsChildren();
        return session.transaction("Move", () -> {
            UiNode at = row;
            for (UiNode node : nodes) {
                // Внутрь узлы ложатся в конец по очереди, а после строки — каждый следом за предыдущим.
                if (inside ? !moveOnto(session, node, row) : !moveAfter(session, node, at)) return false;
                at = node;
            }
            return true;
        });
    }

    private static boolean moveAfter(EditorSession session, UiNode node, UiNode sibling) {
        UiNode parent = Hierarchy.parentOf(session.document(), sibling).orElse(null);
        if (parent == null) return false;
        int index = parent.children().indexOf(sibling) + 1;
        int now = parent.children().indexOf(node);
        return session.apply(Edits.move(session.document(), node, parent, now >= 0 && now < index ? index - 1 : index));
    }

    /**
     * @param session сессия
     * @return {@code true}, если выбран узел, который можно сдвинуть, копировать или удалить
     */
    static boolean hasMovableSelection(EditorSession session) {
        return !movable(session).isEmpty();
    }

    // ------------------------------------------------------------------ буфер обмена

    private static List<UiNode> copyable(EditorSession session) {
        UiNode root = session.document().root();
        return WidgetFragments.top(session.document(),
                session.selection().stream().filter(node -> !isComponentRoot(root, node)).toList());
    }

    /**
     * @return {@code true}, если выбран виджет, который можно скопировать
     */
    static boolean canCopy(EditorSession session) {
        return !copyable(session).isEmpty();
    }

    /**
     * @return выбранные виджеты разметкой; пустая строка, если копировать нечего
     */
    static String copySelected(EditorSession session) {
        return WidgetFragments.copy(copyable(session));
    }

    /**
     * Вставляет виджеты из текста. Контейнер принимает их внутрь, у остальных они встают следом. Если выбрано то же, что
     * лежит в буфере, копия тоже встаёт следом: повторная вставка не вкладывает контейнер сам в себя.
     *
     * @param session сессия
     * @param text    текст буфера обмена
     * @return {@code true}, если вставлено
     */
    static boolean paste(EditorSession session, String text) {
        List<UiNode> nodes = WidgetFragments.read(text);
        if (nodes.isEmpty()) return false;
        UiNode root = session.document().root();
        String self = WidgetRoot.name(root).map(dev.sixik.unigui.xaml.UiName::local).orElse("");
        if (!self.isEmpty() && nodes.stream().anyMatch(node -> uses(node, self))) return false; // виджет внутри себя
        List<UiNode> selected = copyable(session);
        UiNode target = session.selected().orElse(root);
        boolean accepts = session.schema().type(target.type()).filter(TypeInfo::acceptsChildren).isPresent();
        boolean again = !selected.isEmpty() && unnamed(selected).equals(unnamed(nodes));
        if (again || !accepts && !isComponentRoot(root, target)) {
            UiNode last = again ? selected.get(selected.size() - 1) : target;
            UiNode parent = Hierarchy.parentOf(session.document(), last).orElse(null);
            if (parent != null && !isComponentRoot(root, parent)) {
                return WidgetFragments.insert(session, parent, parent.children().indexOf(last) + 1, nodes, "Paste");
            }
        }
        UiNode container = container(session, target).orElse(null);
        return container != null && WidgetFragments.insert(session, container, container.children().size(), nodes, "Paste");
    }

    private static boolean uses(UiNode node, String type) {
        return node.type().local().equals(type) || node.children().stream().anyMatch(child -> uses(child, type));
    }

    /**
     * Разметка без имён: у вставленной копии имена уже другие.
     */
    private static String unnamed(List<UiNode> nodes) {
        List<UiNode> copies = nodes.stream().map(UiNode::copy).toList();
        for (UiNode copy : copies) for (UiNode named : WidgetVariables.inside(copy)) named.set("id", "");
        return WidgetFragments.copy(copies);
    }
}
