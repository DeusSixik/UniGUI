package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.UiName;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.ElementListEdit;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.FunctionDefinition;
import dev.sixik.unigui.xaml.logic.GraphSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Правки функций графа ({@code Component.Functions}): добавить и удалить функцию, поменять её свойства и локальные
 * переменные. Ноды внутри функции правит {@link dev.sixik.unigui.xaml.logic.GraphEdits}, а переименования и списки
 * входов и выходов — {@link Renames}, потому что они затрагивают ноды, которые функцию вызывают.
 */
public final class FunctionEdits {
    private static final String OWNER = "Component";
    private static final String MEMBER = "Functions";

    private FunctionEdits() {
    }

    /**
     * @param root корень документа
     * @param name имя функции
     * @return элемент {@code <Function>}
     */
    public static Optional<UiNode> find(UiNode root, String name) {
        List<UiContent> items = ElementListEdit.items(root, OWNER, MEMBER);
        int index = indexOf(items, name);
        return index < 0 ? Optional.empty() : Optional.of((UiNode) items.get(index));
    }

    /**
     * @param root корень документа
     * @param base основа имени
     * @return свободное имя вида {@code Function1}
     */
    public static String freshName(UiNode root, String base) {
        List<String> used = GraphSource.names(root);
        for (int i = 1; ; i++) if (!used.contains(base + i)) return base + i;
    }

    /**
     * Добавляет функцию, в которой вход уже соединён с выходом.
     *
     * @param root корень документа
     * @param name имя
     * @return правка
     */
    public static Edit add(UiNode root, String name) {
        UiNode function = UiNode.of("Function").set("Name", name);
        function.add(UiNode.of("Node").set("Id", "entry").set("Type", FunctionDefinition.ENTRY).set("X", "0").set("Y", "0"));
        function.add(UiNode.of("Node").set("Id", "result").set("Type", FunctionDefinition.RETURN).set("X", "360").set("Y", "0"));
        function.add(UiNode.of("Wire").set("From", "entry.then").set("To", "result.exec"));
        return add(root, function);
    }

    /**
     * Добавляет замену функции мода: та же форма, а внутри вызов исходной реализации ({@code Native.Parent}), поэтому
     * сразу после создания экран работает как прежде.
     *
     * @param root     корень документа
     * @param function функция мода
     * @return правка
     */
    public static Edit override(UiNode root, Contract.Native function) {
        UiNode node = UiNode.of("Function").set("Name", function.name());
        if (!function.inputs().isEmpty()) node.set("Inputs", write(function.inputs()));
        if (!function.outputs().isEmpty()) node.set("Outputs", write(function.outputs()));
        if (function.pure()) node.set("Pure", "true");
        node.add(UiNode.of("Node").set("Id", "entry").set("Type", FunctionDefinition.ENTRY).set("X", "0").set("Y", "0"));
        node.add(UiNode.of("Node").set("Id", "parent").set("Type", "Native.Parent").set("Name", function.name())
                .set("X", "260").set("Y", function.pure() ? "120" : "0"));
        node.add(UiNode.of("Node").set("Id", "result").set("Type", FunctionDefinition.RETURN).set("X", "560").set("Y", "0"));
        if (function.pure()) {
            node.add(UiNode.of("Wire").set("From", "entry.then").set("To", "result.exec"));
        } else {
            node.add(UiNode.of("Wire").set("From", "entry.then").set("To", "parent.exec"));
            node.add(UiNode.of("Wire").set("From", "parent.then").set("To", "result.exec"));
        }
        for (Contract.Arg input : function.inputs()) {
            node.add(UiNode.of("Wire").set("From", "entry." + input.name()).set("To", "parent." + input.name()));
        }
        for (Contract.Arg output : function.outputs()) {
            node.add(UiNode.of("Wire").set("From", "parent." + output.name()).set("To", "result." + output.name()));
        }
        return add(root, node);
    }

    /**
     * Добавляет готовую функцию.
     *
     * @param root     корень документа
     * @param function элемент {@code <Function>}
     * @return правка
     */
    public static Edit add(UiNode root, UiNode function) {
        String name = function.attributeText("Name", "");
        return edit(root, "Add function " + name, items -> {
            if (indexOf(items, name) >= 0)
                throw new IllegalArgumentException("Function '" + name + "' already exists.");
            items.add(function);
        });
    }

    /**
     * Удаляет функцию. Ноды, которые её вызывают, остаются и показываются ошибкой документа.
     *
     * @param root корень документа
     * @param name имя
     * @return правка
     */
    public static Edit remove(UiNode root, String name) {
        return edit(root, "Remove function " + name, items -> items.remove(require(items, name)));
    }

    /**
     * Задаёт или снимает атрибут функции: {@code Pure}, {@code Description}, {@code Inputs}, {@code Outputs}.
     *
     * @param root      корень документа
     * @param name      имя функции
     * @param attribute имя атрибута
     * @param value     значение; {@code null} или пустая строка снимает атрибут
     * @return правка
     */
    public static Edit setAttribute(UiNode root, String name, String attribute, String value) {
        return edit(root, "Set " + attribute + " of " + name, items -> replace(items, require(items, name), attribute, value));
    }

    static Edit rename(UiNode root, String oldName, String newName) {
        return edit(root, "Rename function " + oldName, items -> {
            if (indexOf(items, newName) >= 0)
                throw new IllegalArgumentException("Function '" + newName + "' already exists.");
            replace(items, require(items, oldName), "Name", newName);
        });
    }

    /**
     * Добавляет локальную переменную.
     *
     * @param root     корень документа
     * @param function имя функции
     * @param name     имя переменной
     * @param type     тип
     * @return правка
     */
    public static Edit addLocal(UiNode root, String function, String name, String type) {
        return addLocal(root, function, name, type, null);
    }

    /**
     * Добавляет локальную переменную со значением.
     *
     * @param root         корень документа
     * @param function     имя функции
     * @param name         имя переменной
     * @param type         тип
     * @param defaultValue начальное значение или {@code null}
     * @return правка
     */
    public static Edit addLocal(UiNode root, String function, String name, String type, String defaultValue) {
        return GraphSource.edit(root, function, "Add variable " + name, items -> {
            if (indexOfLocal(items, name) >= 0)
                throw new IllegalArgumentException("'" + name + "' is already declared.");
            UiNode variable = UiNode.of("Var").set("Name", name).set("Type", type);
            if (defaultValue != null) variable.set("Default", defaultValue);
            items.add(0, variable);
        }, FunctionEdits::verify, null);
    }

    /**
     * Удаляет локальную переменную.
     *
     * @param root     корень документа
     * @param function имя функции
     * @param name     имя переменной
     * @return правка
     */
    public static Edit removeLocal(UiNode root, String function, String name) {
        return GraphSource.edit(root, function, "Remove variable " + name, items -> {
            int index = indexOfLocal(items, name);
            if (index < 0) throw new IllegalArgumentException("No variable '" + name + "'.");
            items.remove(index);
        }, FunctionEdits::verify, null);
    }

    /**
     * Меняет тип или начальное значение локальной переменной. Со сменой типа начальное значение сбрасывается.
     *
     * @param root      корень документа
     * @param function  имя функции
     * @param name      имя переменной
     * @param attribute {@code Type}, {@code Default} или {@code Description}
     * @param value     значение; {@code null} или пустая строка снимает атрибут
     * @return правка
     */
    public static Edit setLocal(UiNode root, String function, String name, String attribute, String value) {
        return GraphSource.edit(root, function, "Set " + attribute + " of " + name, items -> {
            int index = indexOfLocal(items, name);
            if (index < 0) throw new IllegalArgumentException("No variable '" + name + "'.");
            if (attribute.equals("Type")) replace(items, index, "Default", null);
            replace(items, index, attribute, value);
        }, FunctionEdits::verify, attribute.equals("Default") ? "default:" + function + ":" + name : null);
    }

    private static void replace(List<UiContent> items, int index, String attribute, String value) {
        UiNode copy = ((UiNode) items.get(index)).copy();
        if (value == null || value.isEmpty()) copy.remove(null, UiName.of(attribute));
        else copy.set(attribute, value);
        items.set(index, copy);
    }

    private static Edit edit(UiNode root, String label, ElementListEdit.Change change) {
        return ElementListEdit.of(root, OWNER, MEMBER, label, change, FunctionEdits::verify, null);
    }

    /**
     * Документ после правки должен читаться; собираемость графов проверяют правки нод.
     */
    private static Optional<String> verify(UiNode root) {
        try {
            ComponentDefinition.parse("edit", UiDocument.of(root));
            return Optional.empty();
        } catch (XamlLoadException failure) {
            return Optional.of(failure.getMessage());
        }
    }

    private static int require(List<UiContent> items, String name) {
        int index = indexOf(items, name);
        if (index < 0) throw new IllegalArgumentException("No function '" + name + "'.");
        return index;
    }

    private static int indexOf(List<UiContent> items, String name) {
        return indexOf(items, "Function", name);
    }

    private static int indexOfLocal(List<UiContent> items, String name) {
        return indexOf(items, "Var", name);
    }

    private static int indexOf(List<UiContent> items, String element, String name) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof UiNode node && node.type().local().equals(element)
                    && name.equals(node.attributeText("Name", ""))) return i;
        }
        return -1;
    }

    /**
     * @param args список пинов
     * @return запись {@code имя:тип, имя:тип}
     */
    public static String write(List<Contract.Arg> args) {
        List<String> parts = new ArrayList<>();
        for (Contract.Arg arg : args) parts.add(arg.name() + ":" + arg.type().name());
        return String.join(", ", parts);
    }
}
