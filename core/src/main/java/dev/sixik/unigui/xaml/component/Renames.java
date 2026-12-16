package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.edit.ElementListEdit;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.GraphCompiler;
import dev.sixik.unigui.xaml.logic.GraphSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Переименование с обновлением ссылок: параметр, переменная и событие контракта компонента меняют имя везде, где на
 * них ссылаются, — в контракте, в {@code {Param}} и {@code {Raise}} тела и в нодах графа.
 *
 * <p>Всё переименование — одна транзакция сессии: один шаг отмены. Промежуточные состояния (контракт уже новый,
 * ссылки ещё старые) не проверяются; проверяется итог: документ должен разбираться, а граф — собираться в мягком
 * режиме. Если итог неверен (имя занято, не идентификатор), документ остаётся прежним, а причина доступна в
 * {@link EditorSession.Channel#EDIT}.</p>
 */
public final class Renames {
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    /**
     * Имя виджета — это его {@code id}: в готовых документах встречаются дефисы и точки.
     */
    private static final Pattern WIDGET = Pattern.compile("[A-Za-z_][A-Za-z0-9_.-]*");
    private static final String OUTPUT = "From";
    private static final String INPUT = "To";

    private Renames() {
    }

    /**
     * Переименовывает параметр.
     *
     * @param session сессия документа компонента
     * @param oldName прежнее имя
     * @param newName новое имя
     * @return {@code true}, если переименовано
     */
    public static boolean param(EditorSession session, String oldName, String newName) {
        return rename(session, "Param", oldName, newName, "Param", List.of("Param.Get", "Param.Set"), List.of());
    }

    /**
     * Переименовывает переменную графа.
     *
     * @param session сессия документа компонента
     * @param oldName прежнее имя
     * @param newName новое имя
     * @return {@code true}, если переименовано
     */
    public static boolean variable(EditorSession session, String oldName, String newName) {
        return rename(session, "Var", oldName, newName, "Var", List.of("Var.Get", "Var.Set", "Var.AddItem", "Var.RemoveItem",
                "Var.Clear"), List.of());
    }

    /**
     * Переименовывает событие: входящее ({@code Event.Имя} в графе) или исходящее ({@code {Raise}} и
     * {@code Raise.Имя}).
     *
     * @param session сессия документа компонента
     * @param oldName прежнее имя
     * @param newName новое имя
     * @return {@code true}, если переименовано
     */
    public static boolean event(EditorSession session, String oldName, String newName) {
        return rename(session, "Event", oldName, newName, "Raise", List.of(), List.of("Event.", "Raise."));
    }

    /**
     * Переименовывает пользовательское событие графа: объявление и все ноды, которые его вызывают или подписывают.
     *
     * @param session сессия документа компонента
     * @param oldName прежнее имя
     * @param newName новое имя
     * @return {@code true}, если переименовано
     */
    public static boolean customEvent(EditorSession session, String oldName, String newName) {
        UiNode root = session.document().root();
        if (!root.type().local().equals("Component")) return fail(session, "Only a component has a graph.");
        if (oldName.equals(newName)) return true;
        if (!IDENTIFIER.matcher(newName).matches()) {
            return fail(session, "'" + newName + "' is not a valid name. Use letters, digits and underscores.");
        }
        String[] why = {""};
        boolean done = session.transaction("Rename " + oldName + " to " + newName, () -> {
            for (Edit edit : GraphSource.editAll(root, "Rename custom event", (graph, items) -> {
                for (int i = 0; i < items.size(); i++) {
                    if (!(items.get(i) instanceof UiNode node) || !node.type().local().equals("Node")) continue;
                    String type = node.attributeText("Type", "");
                    boolean named = (type.equals("Event.Custom") || type.equals("Event.Call"))
                            && oldName.equals(node.attributeText("Name", ""));
                    boolean handler = oldName.equals(node.attributeText("Handler", ""));
                    if (!named && !handler) continue;
                    UiNode copy = node.copy();
                    copy.set(named ? "Name" : "Handler", newName);
                    items.set(i, copy);
                }
            })) {
                if (!step(session, edit, why)) return false;
            }
            String problem = verify(session);
            if (problem != null) why[0] = problem;
            return problem == null;
        });
        if (!done) fail(session, why[0].isEmpty() ? "The rename was rejected." : why[0]);
        return done;
    }

    /**
     * Заменяет список аргументов события контракта или пользовательского события. Провода к исчезнувшим пинам
     * убираются вместе с аргументом, поэтому граф остаётся собираемым.
     *
     * @param session сессия документа компонента
     * @param event   имя события
     * @param args    аргументы в записи {@code имя:тип, имя:тип}; пустая строка убирает все
     * @return {@code true}, если список изменён
     */
    public static boolean arguments(EditorSession session, String event, String args) {
        return changeArguments(session, event, args, null, null);
    }

    /**
     * Переименовывает аргумент события: меняются список, провода от его пина и значения на нодах {@code Raise}.
     *
     * @param session сессия документа компонента
     * @param event   имя события
     * @param args    новый список аргументов
     * @param oldName прежнее имя аргумента
     * @param newName новое имя аргумента
     * @return {@code true}, если переименовано
     */
    public static boolean argument(EditorSession session, String event, String args, String oldName, String newName) {
        if (!IDENTIFIER.matcher(newName).matches()) {
            return fail(session, "'" + newName + "' is not a valid name. Use letters, digits and underscores.");
        }
        return changeArguments(session, event, args, oldName, newName);
    }

    private static boolean changeArguments(EditorSession session, String event, String args, String oldName,
                                           String newName) {
        UiNode root = session.document().root();
        boolean contractEvent = declared(root, "Event", event);
        String customId = contractEvent ? null : customNode(root, event);
        if (!contractEvent && customId == null) return fail(session, "No event '" + event + "'.");
        List<String> kept = argumentNames(args);
        List<String> before = argumentNames(contractEvent
                ? ElementListEdit.items(root, "Component", "Contract").stream()
                .filter(item -> item instanceof UiNode node && event.equals(node.attributeText("Name", "")))
                .map(item -> ((UiNode) item).attributeText("Args", "")).findFirst().orElse("")
                : GraphSource.items(root, GraphSource.EVENTS).stream()
                .filter(item -> item instanceof UiNode node && customId.equals(node.attributeText("Id", "")))
                .map(item -> ((UiNode) item).attributeText("Args", "")).findFirst().orElse(""));
        String[] why = {""};
        boolean done = session.transaction("Change arguments of " + event, () -> {
            Edit declaration = contractEvent
                    ? ContractEdits.setAttribute(root, "Event", event, "Args", args)
                    : dev.sixik.unigui.xaml.logic.GraphEdits.setAttribute(root, customId, "Args", args.isEmpty() ? null : args);
            if (!step(session, declaration, why)) return false;
            for (Edit wires : GraphSource.editAll(root, "Update event pins",
                    (graph, items) -> rewritePins(items, node -> sides(node, event), dropped(before, kept), oldName, newName))) {
                if (!step(session, wires, why)) return false;
            }
            String problem = verify(session);
            if (problem != null) why[0] = problem;
            return problem == null;
        });
        if (!done) fail(session, why[0].isEmpty() ? "The change was rejected." : why[0]);
        return done;
    }

    private static List<String> argumentNames(String args) {
        List<String> names = new ArrayList<>();
        for (String part : args.split(",")) {
            int colon = part.indexOf(':');
            if (colon > 0) names.add(part.substring(0, colon).trim());
        }
        return names;
    }

    private static String customNode(UiNode root, String event) {
        for (UiContent item : ElementListEdit.items(root, "Component", "Graph")) {
            if (item instanceof UiNode node && node.attributeText("Type", "").equals("Event.Custom")
                    && event.equals(node.attributeText("Name", ""))) return node.attributeText("Id", "");
        }
        return null;
    }

    /**
     * С какой стороны ноды видны аргументы события: выходы у обработчика, входы у вызова и подписки.
     *
     * @return {@link #OUTPUT}, {@link #INPUT} или {@code null}, если аргументов у ноды нет
     */
    private static String sides(UiNode node, String event) {
        String type = node.attributeText("Type", "");
        if (type.equals("Event." + event)) return OUTPUT;
        if (type.equals("Raise." + event)) return INPUT;
        if (type.equals("Event.Custom") && event.equals(node.attributeText("Name", ""))) return OUTPUT;
        if (type.equals("Event.Call") && event.equals(node.attributeText("Name", ""))) return INPUT;
        return type.equals("Dispatcher.Bind") && event.equals(node.attributeText("Handler", "")) ? INPUT : null;
    }

    private static java.util.Set<String> dropped(List<String> before, List<String> kept) {
        java.util.Set<String> dropped = new java.util.HashSet<>(before);
        kept.forEach(dropped::remove);
        return dropped;
    }

    /**
     * Приводит провода и значения пинов к новому списку аргументов.
     *
     * @param side    сторона ноды, на которой видны аргументы, или {@code null}
     * @param dropped имена, которых больше нет
     * @param oldName прежнее имя переименованного аргумента или {@code null}
     * @param newName его новое имя
     */
    private static void rewritePins(List<UiContent> items, java.util.function.Function<UiNode, String> side,
                                    java.util.Set<String> dropped, String oldName, String newName) {
        Map<String, String> owners = new java.util.HashMap<>();
        for (UiContent item : items) {
            if (!(item instanceof UiNode node) || !node.type().local().equals("Node")) continue;
            String found = side.apply(node);
            if (found != null) owners.put(node.attributeText("Id", ""), found);
        }
        for (int i = items.size() - 1; i >= 0; i--) {
            if (!(items.get(i) instanceof UiNode node)) continue;
            if (node.type().local().equals("Node") && INPUT.equals(owners.get(node.attributeText("Id", "")))) {
                // Значение входного пина хранится атрибутом с именем аргумента.
                for (String name : dropped) {
                    String value = node.attributeText(name).orElse(null);
                    if (value == null) continue;
                    UiNode copy = node.copy();
                    copy.remove(null, dev.sixik.unigui.xaml.UiName.of(name));
                    if (name.equals(oldName)) copy.set(newName, value);
                    items.set(i, copy);
                    node = copy;
                }
            } else if (node.type().local().equals("Wire")) {
                String from = pin(node.attributeText(OUTPUT, ""), OUTPUT, owners, dropped, oldName, newName);
                String to = pin(node.attributeText(INPUT, ""), INPUT, owners, dropped, oldName, newName);
                if (from == null || to == null) {
                    items.remove(i);
                } else if (!from.equals(node.attributeText("From", "")) || !to.equals(node.attributeText("To", ""))) {
                    UiNode copy = node.copy();
                    copy.set("From", from);
                    copy.set("To", to);
                    items.set(i, copy);
                }
            }
        }
    }

    /**
     * @return новый конец провода или {@code null}, если пина больше нет
     */
    private static String pin(String end, String side, Map<String, String> owners, java.util.Set<String> dropped,
                              String oldName, String newName) {
        int dot = end.indexOf('.');
        if (dot < 0 || !side.equals(owners.get(end.substring(0, dot)))) return end;
        String port = end.substring(dot + 1);
        if (!dropped.contains(port)) return end;
        return port.equals(oldName) ? end.substring(0, dot) + "." + newName : null;
    }

    /**
     * Переименовывает функцию вместе с нодами, которые её вызывают, и привязками {@code {Function Имя}}.
     *
     * @param session сессия документа
     * @param oldName прежнее имя
     * @param newName новое имя
     * @return {@code true}, если переименовано
     */
    public static boolean function(EditorSession session, String oldName, String newName) {
        UiNode root = session.document().root();
        if (oldName.equals(newName)) return true;
        if (provided(root, oldName)) return fail(session, providedReason(root, oldName));
        if (!IDENTIFIER.matcher(newName).matches()) {
            return fail(session, "'" + newName + "' is not a valid name. Use letters, digits and underscores.");
        }
        return run(session, "Rename " + oldName + " to " + newName, why -> {
            if (!step(session, FunctionEdits.rename(root, oldName, newName), why)) return false;
            for (Edit edit : bodyReferences(root, "Function", oldName, newName)) {
                if (!step(session, edit, why)) return false;
            }
            for (Edit edit : rewriteGraph(root, oldName, newName, List.of("Function.Call"), List.of())) {
                if (!step(session, edit, why)) return false;
            }
            return true;
        });
    }

    /**
     * Переименовывает локальную переменную функции.
     *
     * @param session  сессия документа
     * @param function имя функции
     * @param oldName  прежнее имя переменной
     * @param newName  новое имя
     * @return {@code true}, если переименовано
     */
    public static boolean local(EditorSession session, String function, String oldName, String newName) {
        UiNode root = session.document().root();
        if (oldName.equals(newName)) return true;
        if (!IDENTIFIER.matcher(newName).matches()) {
            return fail(session, "'" + newName + "' is not a valid name. Use letters, digits and underscores.");
        }
        return run(session, "Rename " + oldName + " to " + newName, why -> step(session, GraphSource.edit(root, function,
                "Rename variable", items -> {
                    for (int i = 0; i < items.size(); i++) {
                        if (!(items.get(i) instanceof UiNode node) || !oldName.equals(node.attributeText("Name", "")))
                            continue;
                        boolean declaration = node.type().local().equals("Var");
                        if (!declaration && !node.attributeText("Type", "").startsWith("Var.")) continue;
                        UiNode copy = node.copy();
                        copy.set("Name", newName);
                        items.set(i, copy);
                    }
                }, null, null), why));
    }

    /**
     * Заменяет список входов или выходов функции. Провода и значения у исчезнувших пинов убираются, переименованный
     * пин сохраняет свои провода.
     *
     * @param session  сессия документа
     * @param function имя функции
     * @param inputs   {@code true} для входов, {@code false} для выходов
     * @param args     новый список в записи {@code имя:тип, имя:тип}
     * @param oldName  прежнее имя переименованного пина или {@code null}
     * @param newName  его новое имя или {@code null}
     * @return {@code true}, если список изменён
     */
    public static boolean functionPins(EditorSession session, String function, boolean inputs, String args,
                                       String oldName, String newName) {
        UiNode root = session.document().root();
        if (newName != null && !IDENTIFIER.matcher(newName).matches()) {
            return fail(session, "'" + newName + "' is not a valid name. Use letters, digits and underscores.");
        }
        String attribute = inputs ? "Inputs" : "Outputs";
        java.util.Set<String> dropped = dropped(argumentNames(FunctionEdits.find(root, function)
                .map(node -> node.attributeText(attribute, "")).orElse("")), argumentNames(args));
        return run(session, "Change " + attribute.toLowerCase() + " of " + function, why -> {
            if (!step(session, FunctionEdits.setAttribute(root, function, attribute, args), why)) return false;
            for (Edit edit : GraphSource.editAll(root, "Update pins", (graph, items) -> rewritePins(items, node -> {
                String type = node.attributeText("Type", "");
                if (type.equals("Function.Call") && function.equals(node.attributeText("Name", ""))) {
                    return inputs ? INPUT : OUTPUT;
                }
                if (!graph.equals(function)) return null;
                if (inputs) return type.equals(dev.sixik.unigui.xaml.logic.FunctionDefinition.ENTRY) ? OUTPUT : null;
                return type.equals(dev.sixik.unigui.xaml.logic.FunctionDefinition.RETURN) ? INPUT : null;
            }, dropped, oldName, newName))) {
                if (!step(session, edit, why)) return false;
            }
            return true;
        });
    }

    /**
     * Делает функцию чистой или обычной. У чистого вызова нет пинов потока, поэтому поток идёт мимо него: нода перед
     * вызовом соединяется с нодой после него.
     *
     * @param session  сессия
     * @param function имя функции
     * @param pure     {@code true}, если функция только вычисляет значение
     * @return {@code true}, если изменено
     */
    public static boolean pure(EditorSession session, String function, boolean pure) {
        UiNode root = session.document().root();
        return run(session, (pure ? "Make " : "Unmake ") + function + " pure", why -> {
            if (!step(session, FunctionEdits.setAttribute(root, function, "Pure", pure ? "true" : null), why))
                return false;
            if (!pure) return true;
            for (Edit edit : GraphSource.editAll(root, "Bypass calls", (graph, items) -> bypass(items, function))) {
                if (!step(session, edit, why)) return false;
            }
            return true;
        });
    }

    private static void bypass(List<UiContent> items, String function) {
        List<String> calls = new ArrayList<>();
        for (UiContent item : items) {
            if (item instanceof UiNode node && node.attributeText("Type", "").equals("Function.Call")
                    && function.equals(node.attributeText("Name", ""))) calls.add(node.attributeText("Id", ""));
        }
        for (String call : calls) {
            String next = null;
            List<String> before = new ArrayList<>();
            for (UiContent item : List.copyOf(items)) {
                if (!(item instanceof UiNode wire) || !wire.type().local().equals("Wire")) continue;
                if (wire.attributeText("From", "").equals(call + ".then")) next = wire.attributeText("To", "");
                else if (wire.attributeText("To", "").equals(call + ".exec"))
                    before.add(wire.attributeText("From", ""));
                else continue;
                items.remove(wire);
            }
            if (next == null) continue;
            for (String source : before) items.add(UiNode.of("Wire").set("From", source).set("To", next));
        }
    }

    /**
     * Шаги одной транзакции с проверкой итога. Причина отказа остаётся в диагностике правок.
     */
    private static boolean run(EditorSession session, String label, java.util.function.Predicate<String[]> steps) {
        String[] why = {""};
        boolean done = session.transaction(label, () -> {
            if (!steps.test(why)) return false;
            String problem = verify(session);
            if (problem != null) why[0] = problem;
            return problem == null;
        });
        if (!done) fail(session, why[0].isEmpty() ? "The change was rejected." : why[0]);
        return done;
    }

    /**
     * Переименовывает анимацию вместе с нодами, которые её запускают и ждут.
     *
     * @param session сеанс
     * @param oldName прежнее имя
     * @param newName новое имя
     * @return {@code true}, если переименование прошло
     */
    public static boolean animation(EditorSession session, String oldName, String newName) {
        UiNode root = session.document().root();
        if (oldName.equals(newName)) return true;
        if (!IDENTIFIER.matcher(newName).matches()) {
            return fail(session, "'" + newName + "' is not a valid name. Use letters, digits and underscores.");
        }
        return run(session, "Rename " + oldName + " to " + newName, why -> {
            if (!step(session, AnimationEdits.renameDeclaration(root, oldName, newName), why)) return false;
            for (Edit edit : rewriteGraph(root, oldName, newName, List.of("Animation.Play", "Animation.Reverse",
                    "Animation.Stop", "Animation.IsPlaying", "Animation.Finished"), List.of())) {
                if (!step(session, edit, why)) return false;
            }
            return true;
        });
    }

    /**
     * Даёт виджету имя, под которым он виден графу, или меняет его вместе с нодами, которые к виджету обращаются.
     * Дерево без графа при этом остаётся обычным: имя — это просто {@code id}.
     *
     * @param session сессия
     * @param widget  узел виджета
     * @param newName новое имя: начинается с буквы или подчёркивания, дальше буквы, цифры и {@code _ - .}
     * @return {@code true}, если переименовано
     */
    public static boolean widget(EditorSession session, UiNode widget, String newName) {
        UiNode root = session.document().root();
        String oldName = WidgetVariables.name(widget).orElse("");
        if (oldName.equals(newName)) return true;
        if (!WIDGET.matcher(newName).matches()) {
            return fail(session, "'" + newName + "' is not a valid widget name. Use letters, digits, '_', '-' and '.'.");
        }
        if (WidgetVariables.find(root, newName).isPresent()) {
            return fail(session, "A widget named '" + newName + "' already exists.");
        }
        String[] why = {""};
        boolean done = session.transaction(oldName.isEmpty() ? "Name " + newName : "Rename " + oldName + " to " + newName, () -> {
            if (!step(session, Edits.setProperty(widget, "id", newName), why)) return false;
            if (!oldName.isEmpty() && !AnimationEdits.using(root, List.of(oldName)).isEmpty()
                    && !step(session, AnimationEdits.retarget(root, oldName, newName), why)) return false;
            if (oldName.isEmpty() || WidgetVariables.usages(root, List.of(oldName)).isEmpty()) return true;
            for (Edit edit : GraphSource.editAll(root, "Rename in graph", (graph, items) -> {
                for (int i = 0; i < items.size(); i++) {
                    if (!(items.get(i) instanceof UiNode node) || !node.type().local().equals("Node")
                            || !WidgetVariables.references(node.attributeText("Type", ""))
                            || !oldName.equals(node.attributeText("Target", ""))) continue;
                    UiNode copy = node.copy();
                    copy.set("Target", newName);
                    items.set(i, copy);
                }
            })) {
                if (!step(session, edit, why)) return false;
            }
            return true;
        });
        if (!done) fail(session, why[0].isEmpty() ? "The rename was rejected." : why[0]);
        return done;
    }

    private static boolean rename(EditorSession session, String kind, String oldName, String newName,
                                  String extension, List<String> namedTypes, List<String> typePrefixes) {
        UiNode root = session.document().root();
        if (!root.type().local().equals("Component")) return fail(session, "Only a component has a contract.");
        if (oldName.equals(newName)) return true;
        if (provided(root, oldName)) return fail(session, providedReason(root, oldName));
        if (!IDENTIFIER.matcher(newName).matches()) {
            return fail(session, "'" + newName + "' is not a valid name. Use letters, digits and underscores.");
        }
        if (!declared(root, kind, oldName)) return fail(session, "No " + kind + " '" + oldName + "' in the contract.");

        String[] why = {""};
        boolean done = session.transaction("Rename " + oldName + " to " + newName, () -> {
            // 1. Контракт.
            if (!step(session, renameDeclaration(root, kind, oldName, newName), why)) return false;
            // 2. {Param X} / {Raise X} в теле.
            if (extension != null) {
                for (Edit edit : bodyReferences(root, extension, oldName, newName)) {
                    if (!step(session, edit, why)) return false;
                }
            }
            // 3. Ноды графа.
            for (Edit edit : rewriteGraph(root, oldName, newName, namedTypes, typePrefixes)) {
                if (!step(session, edit, why)) return false;
            }
            String problem = verify(session);
            if (problem != null) why[0] = problem;
            return problem == null;
        });
        // Откат сбрасывает диагностику правок, поэтому причина возвращается в неё уже после отката.
        if (!done) fail(session, why[0].isEmpty() ? "The rename was rejected." : why[0]);
        return done;
    }

    private static boolean step(EditorSession session, Edit edit, String[] why) {
        if (session.apply(edit)) return true;
        var found = session.diagnostics(EditorSession.Channel.EDIT);
        why[0] = found.isEmpty() ? "The rename was rejected." : found.get(0).message();
        return false;
    }

    /**
     * @param root корень документа
     * @param name имя члена контракта
     * @return {@code true}, если член объявлен модом: его имя и тип менять нельзя
     */
    public static boolean provided(UiNode root, String name) {
        UiContract mod = root.library() == null ? null : root.library().provided();
        return mod != null && mod.declares(name);
    }

    /**
     * @param root корень документа
     * @param name имя члена мода
     * @return причина отказа для автора
     */
    public static String providedReason(UiNode root, String name) {
        return "'" + name + "' is provided by " + root.library().provided().namespace()
                + ": it cannot be renamed, removed or change its type.";
    }

    private static boolean fail(EditorSession session, String reason) {
        session.apply(new Refused(reason));
        return false;
    }

    private static boolean declared(UiNode root, String kind, String name) {
        for (UiContent item : ElementListEdit.items(root, "Component", "Contract")) {
            if (item instanceof UiNode node && node.type().local().equals(kind)
                    && name.equals(node.attributeText("Name", ""))) return true;
        }
        return false;
    }

    private static Edit renameDeclaration(UiNode root, String kind, String oldName, String newName) {
        return ElementListEdit.of(root, "Component", "Contract", "Rename " + kind.toLowerCase() + " " + oldName,
                items -> {
                    for (int i = 0; i < items.size(); i++) {
                        if (items.get(i) instanceof UiNode node && node.type().local().equals(kind)
                                && oldName.equals(node.attributeText("Name", ""))) {
                            UiNode copy = node.copy();
                            copy.set("Name", newName);
                            items.set(i, copy);
                            return;
                        }
                    }
                }, null, null);
    }

    /**
     * Правки каждого свойства тела, значение которого — {@code {extension oldName}}.
     */
    private static List<Edit> bodyReferences(UiNode root, String extension, String oldName, String newName) {
        List<Edit> edits = new ArrayList<>();
        for (UiNode child : root.children()) collect(child, extension, oldName, newName, edits);
        return edits;
    }

    private static void collect(UiNode node, String extension, String oldName, String newName, List<Edit> edits) {
        for (UiProperty property : node.properties()) {
            if (property.value() instanceof UiValue.Extension matchedExtension1 && matchedExtension1.name().local().equals(extension)
                    && matchedExtension1.positional().size() == 1 && matchedExtension1.named().isEmpty()
                    && matchedExtension1.positional().get(0) instanceof UiValue.Literal matchedLiteral2
                    && matchedLiteral2.text().trim().equals(oldName)) {
                edits.add(Edits.setProperty(node, property.owner(), property.name(),
                        new UiValue.Extension(matchedExtension1.name(), List.of(new UiValue.Literal(newName)), Map.of())));
            } else if (property.value() instanceof UiValue.Elements matchedElements3) {
                for (UiContent item : matchedElements3.content()) {
                    if (item instanceof UiNode nested) collect(nested, extension, oldName, newName, edits);
                }
            }
        }
        for (UiNode child : node.children()) collect(child, extension, oldName, newName, edits);
    }

    /**
     * Правки графа событий и функций: всё переименованное внутри заменяется разом.
     */
    private static List<Edit> rewriteGraph(UiNode root, String oldName, String newName, List<String> namedTypes,
                                           List<String> typePrefixes) {
        return GraphSource.editAll(root, "Rename in graph", (graph, items) -> {
            for (int i = 0; i < items.size(); i++) {
                if (!(items.get(i) instanceof UiNode node) || !node.type().local().equals("Node")) continue;
                String type = node.attributeText("Type", "");
                if (namedTypes.contains(type) && oldName.equals(node.attributeText("Name", ""))) {
                    UiNode copy = node.copy();
                    copy.set("Name", newName);
                    items.set(i, copy);
                    continue;
                }
                for (String prefix : typePrefixes) {
                    if (type.equals(prefix + oldName)) {
                        UiNode copy = node.copy();
                        copy.set("Type", prefix + newName);
                        items.set(i, copy);
                        break;
                    }
                }
            }
        });
    }

    /**
     * Итог должен разбираться и собираться; иначе транзакция откатывается.
     */
    private static String verify(EditorSession session) {
        try {
            ComponentDefinition definition = ComponentDefinition.parse("rename", UiDocument.of(session.document().root()));
            GraphCompiler.check("rename", definition.graph(), definition.contract());
            return null;
        } catch (XamlLoadException failure) {
            return failure.getMessage();
        }
    }

    /**
     * Правка-отказ: ничего не меняет, но кладёт причину в диагностику редактора.
     */
    private record Refused(String reason) implements Edit {
        @Override
        public String label() {
            return "Rename";
        }

        @Override
        public java.util.Optional<String> check(dev.sixik.unigui.xaml.schema.Schema schema) {
            return java.util.Optional.of(reason);
        }

        @Override
        public void apply() {
            throw new IllegalStateException(reason);
        }

        @Override
        public void undo() {
            throw new IllegalStateException(reason);
        }
    }
}
