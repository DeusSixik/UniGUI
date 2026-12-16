package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.xaml.UiName;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.logic.GraphEdits;
import dev.sixik.unigui.xaml.schema.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Превращает свойство виджета тела компонента в значение контракта: параметр ({@code {Param X}}) или переменную
 * ({@code {Var X}}), к которым можно обращаться из нод графа. Числа, логические значения, цвета и текстуры сохраняют
 * свой тип; перечисления, размеры и отступы хранятся текстом в записи свойства ({@code auto}, {@code 50%}, {@code Row}).
 *
 * <p>Текущее значение свойства становится значением по умолчанию, поэтому вид компонента не меняется. Всё действие —
 * одна транзакция сессии: один шаг отмены.</p>
 */
public final class Promotions {
    /**
     * Типы, в которые можно превратить свойство; порядок важен: первым берётся самый точный.
     */
    private static final List<ParamType> CANDIDATES = List.of(ParamType.BOOL, ParamType.INT, ParamType.FLOAT,
            ParamType.DOUBLE, ParamType.COLOR, ParamType.TEXTURE, ParamType.SHADER);

    private Promotions() {
    }

    /**
     * @param session  сессия
     * @param node     узел документа
     * @param property имя свойства
     * @return {@code true}, если свойство можно превратить: это значение виджета тела компонента, ещё не привязанное
     */
    public static boolean supported(EditorSession session, UiNode node, String property) {
        UiNode root = session.document().root();
        if (!isWidget(root, node) || binding(node, property).isPresent()) return false;
        if (property.equals("id") || property.equals("class")) return false;
        return info(session, node, property).filter(found -> found.kind() != ValueKind.BINDING_OR_ACTION)
                .flatMap(found -> typeFor(node, property, found)).isPresent();
    }

    /**
     * @param node     узел документа
     * @param property имя свойства
     * @return имя параметра или переменной, к которой привязано свойство
     */
    public static Optional<String> binding(UiNode node, String property) {
        return named(node, property, List.of("Param", "Var", "Function"));
    }

    /**
     * Создаёт значение контракта и привязывает к нему свойство.
     *
     * @param session  сессия документа компонента
     * @param node     узел тела
     * @param property имя свойства
     * @param kind     параметр или переменная
     * @return имя созданного значения или пусто, если свойство превратить нельзя
     */
    public static Optional<String> promote(EditorSession session, UiNode node, String property, Kind kind) {
        if (!supported(session, node, property)) return Optional.empty();
        return promote(session, node, property, kind,
                info(session, node, property).flatMap(info -> typeFor(node, property, info)).orElseThrow());
    }

    /**
     * Создаёт значение контракта выбранного типа и привязывает к нему свойство: подписи удобно хранить счётчик, хотя
     * само свойство — текст.
     *
     * @param session  сессия документа компонента
     * @param node     узел тела
     * @param property имя свойства
     * @param kind     параметр или переменная
     * @param type     тип значения; должен подходить свойству
     * @return имя созданного значения или пусто, если свойство превратить нельзя
     */
    public static Optional<String> promote(EditorSession session, UiNode node, String property, Kind kind,
                                           ParamType type) {
        return promote(session, node, property, kind, type, null);
    }

    /**
     * Создаёт значение контракта выбранного типа с запасным значением по умолчанию: оно нужно, когда значение
     * свойства задаёт не схема, а другой ассет (параметр шейдера берёт его из графа).
     *
     * @param session  сессия документа компонента
     * @param node     узел тела
     * @param property имя свойства
     * @param kind     параметр или переменная
     * @param type     тип значения; должен подходить свойству
     * @param fallback значение по умолчанию, если у свойства его нет; {@code null} — без него
     * @return имя созданного значения или пусто, если свойство превратить нельзя
     */
    public static Optional<String> promote(EditorSession session, UiNode node, String property, Kind kind,
                                           ParamType type, String fallback) {
        if (!supported(session, node, property)) return Optional.empty();
        UiNode root = session.document().root();
        PropertyInfo<?, ?> info = info(session, node, property).orElseThrow();
        if (!type.fits(info.valueType()) && !(type == ParamType.STRING && ParamType.needsText(info.valueType()))) {
            return Optional.empty();
        }
        String name = freshName(root, node, property);
        String own = defaultText(node, property, info, type);
        String defaultText = own != null || fallback == null || fallback.isBlank() ? own : fallback.trim();
        String label = "Promote " + property + " to " + name;
        boolean plain = !WidgetRoot.isComponent(root);
        boolean done = step(session, label, () -> {
            boolean added = session.apply(kind == Kind.PARAM
                    ? ContractEdits.addParam(root, name, type.name(), defaultText)
                    : ContractEdits.addVar(root, name, type.name(), defaultText));
            return added && session.apply(Edits.setProperty(target(root, node, plain), property,
                    new UiValue.Extension(UiName.of(kind.element()), List.of(new UiValue.Literal(name)), Map.of())));
        });
        return done ? Optional.of(name) : Optional.empty();
    }

    /**
     * @param session  сессия
     * @param node     узел
     * @param property имя свойства
     * @return {@code true}, если свойство — действие (например {@code onClick}), которое ещё никуда не ведёт
     */
    public static boolean canHandle(EditorSession session, UiNode node, String property) {
        return isWidget(session.document().root(), node) && node.attributeText(property).isEmpty()
                && raised(node, property).isEmpty()
                && info(session, node, property).filter(PropertyInfo::action).isPresent();
    }

    /**
     * @param node     узел
     * @param property имя свойства-действия
     * @return событие, в которое направлено действие: {@code Buy} у {@code onClick="{Raise Buy}"}
     */
    public static Optional<String> raised(UiNode node, String property) {
        return named(node, property, List.of("Raise"));
    }

    /**
     * Находит ноду, которая обрабатывает действие виджета, а если её нет, создаёт вместе с событием.
     *
     * @param session  сессия
     * @param node     узел
     * @param property имя действия
     * @return идентификатор ноды события или пусто, если связать нельзя: например, действие отдано команде игры
     */
    public static Optional<String> handler(EditorSession session, UiNode node, String property) {
        UiNode root = session.document().root();
        String event = raised(node, property).orElse(null);
        if (event == null) event = handle(session, node, property).orElse(null);
        if (event == null) return Optional.empty();
        String type = "Event." + event;
        Optional<String> found = nodeOf(root, type);
        if (found.isPresent()) return found;
        String id = GraphEdits.freshId(root, type);
        return session.apply(GraphEdits.addNode(root, id, type, Map.of(), 0.0f, below(root))) ? Optional.of(id)
                : Optional.empty();
    }

    private static Optional<String> nodeOf(UiNode root, String type) {
        return GraphEdits.read(root).nodes().stream().filter(node -> node.type().equals(type))
                .map(dev.sixik.unigui.xaml.logic.GraphDefinition.Node::id).findFirst();
    }

    /**
     * Место для новой ноды события: под всеми остальными.
     */
    private static float below(UiNode root) {
        float bottom = 0.0f;
        for (var existing : GraphEdits.read(root).nodes()) bottom = Math.max(bottom, existing.y() + 120.0f);
        return bottom;
    }

    /**
     * Связывает действие виджета с графом: объявляет событие, направляет в него действие и ставит ноду события. Если
     * действие несёт значение (слайдер сдвинули, текст изменили), оно становится аргументом события.
     * Дерево без графа при этом оборачивается в компонент. Всё вместе — один шаг отмены.
     *
     * @param session  сессия
     * @param node     узел
     * @param property имя действия, например {@code onClick}
     * @return имя события или пусто, если связать нельзя
     */
    public static Optional<String> handle(EditorSession session, UiNode node, String property) {
        if (!canHandle(session, node, property)) return Optional.empty();
        UiNode root = session.document().root();
        boolean plain = !WidgetRoot.isComponent(root);
        String event = freshName(root, node, property.startsWith("on") ? property.substring(2) : property);
        String label = "Handle " + event;
        float y = below(root);
        String payload = info(session, node, property).map(PropertyInfo::payload).filter(text -> !text.isEmpty())
                .orElse(null);
        boolean done = step(session, label, () ->
                session.apply(ContractEdits.addEvent(root, event, "Out", payload, false))
                        && raise(session, target(root, node, plain), property, event)
                        && session.apply(GraphEdits.addNode(root, GraphEdits.freshId(root, "Event." + event),
                        "Event." + event, Map.of(), 0.0f, y)));
        return done ? Optional.of(event) : Optional.empty();
    }

    /**
     * Несколько правок одним шагом отмены; обёртка, если она нужна, входит в тот же шаг.
     */
    private static boolean step(EditorSession session, String label, BooleanSupplier body) {
        return WidgetRoot.isComponent(session.document().root()) ? session.transaction(label, body)
                : WidgetRoot.ensure(session, label, body);
    }

    /**
     * Узел — виджет документа, у которого граф есть или может появиться; сам {@code <Component>} не виджет.
     */
    private static boolean isWidget(UiNode root, UiNode node) {
        return WidgetRoot.canHaveGraph(root) && !(WidgetRoot.isComponent(root) && node == root);
    }

    /**
     * Обёртка переносит содержимое корня в узел тела: правка корневого виджета должна попасть туда же.
     */
    private static UiNode target(UiNode root, UiNode node, boolean wrapped) {
        return wrapped && node == root ? WidgetRoot.body(root).orElseThrow() : node;
    }

    /**
     * @param session  сессия документа компонента
     * @param node     узел тела
     * @param property имя свойства
     * @param kind     параметр или переменная
     * @param name     имя записи контракта
     * @return {@code true}, если значение этого типа можно записать в свойство
     */
    public static boolean canBind(EditorSession session, UiNode node, String property, Kind kind, String name) {
        UiNode root = session.document().root();
        if (!isWidget(root, node) || property.equals("id") || property.equals("class")) {
            return false;
        }
        PropertyInfo<?, ?> info = info(session, node, property).orElse(null);
        UiNode entry = entry(root, kind.element(), name);
        if (info == null || entry == null || info.kind() == ValueKind.BINDING_OR_ACTION) return false;
        try {
            String declared = kind == Kind.FUNCTION ? result(entry) : entry.attributeText("Type", "");
            if (declared == null) return false;
            ParamType type = Library.in(root.library(), () -> ParamType.parse(declared));
            return type.fits(info.valueType()) || (type == ParamType.STRING && ParamType.needsText(info.valueType()));
        } catch (IllegalArgumentException unknownType) {
            return false;
        }
    }

    /**
     * @param session  сессия
     * @param node     узел тела
     * @param property имя свойства
     * @param kind     параметр или переменная
     * @return имена записей контракта, к которым можно привязать свойство, в порядке объявления
     */
    public static List<String> candidates(EditorSession session, UiNode node, String property, Kind kind) {
        List<String> names = new java.util.ArrayList<>();
        for (var item : dev.sixik.unigui.xaml.edit.ElementListEdit.items(session.document().root(), "Component",
                kind.member())) {
            if (!(item instanceof UiNode entry) || !entry.type().local().equals(kind.element())) continue;
            String name = entry.attributeText("Name", "");
            if (canBind(session, node, property, kind, name)) names.add(name);
        }
        return names;
    }

    /**
     * @param session  сессия
     * @param node     узел
     * @param property имя свойства
     * @return {@code true}, если свойство показывает текст: ему подходит переменная любого типа
     */
    public static boolean isText(EditorSession session, UiNode node, String property) {
        return info(session, node, property).filter(found -> found.valueType() == String.class).isPresent();
    }

    /**
     * Привязывает свойство к существующей записи контракта.
     *
     * @param session  сессия
     * @param node     узел тела
     * @param property имя свойства
     * @param kind     параметр или переменная
     * @param name     имя записи
     * @return {@code true}, если привязано
     */
    public static boolean bind(EditorSession session, UiNode node, String property, Kind kind, String name) {
        return canBind(session, node, property, kind, name) && session.apply(Edits.setProperty(node, property, new UiValue.Extension(UiName.of(kind.element()), List.of(new UiValue.Literal(name)), Map.of())));
    }

    /**
     * @param session  сессия
     * @param node     узел тела
     * @param property имя свойства-действия
     * @param event    имя события
     * @return {@code true}, если действие может поднимать это событие: только исходящее и только на свойстве-действии
     */
    public static boolean canRaise(EditorSession session, UiNode node, String property, String event) {
        UiNode root = session.document().root();
        if (!isWidget(root, node)) return false;
        UiNode entry = entry(root, "Event", event);
        return entry != null && entry.attributeText("Direction", "Out").equals("Out")
                && info(session, node, property).filter(PropertyInfo::action).isPresent();
    }

    /**
     * Назначает действию свойства исходящее событие: {@code onClick="{Raise Buy}"}.
     *
     * @param session  сессия
     * @param node     узел тела
     * @param property имя свойства-действия
     * @param event    имя события
     * @return {@code true}, если назначено
     */
    public static boolean raise(EditorSession session, UiNode node, String property, String event) {
        return canRaise(session, node, property, event) && session.apply(Edits.setProperty(node, property,
                new UiValue.Extension(UiName.of("Raise"), List.of(new UiValue.Literal(event)), Map.of())));
    }

    /**
     * Тип единственного выхода функции, к которой можно привязаться; {@code null}, если привязаться нельзя.
     */
    private static String result(UiNode function) {
        String outputs = function.attributeText("Outputs", "").trim();
        boolean bindable = Boolean.parseBoolean(function.attributeText("Pure", "false"))
                && function.attributeText("Inputs", "").isBlank() && !outputs.isEmpty() && !outputs.contains(",");
        return bindable ? outputs.substring(outputs.indexOf(':') + 1).trim() : null;
    }

    /**
     * Создаёт чистую функцию с одним выходом подходящего типа и привязывает к ней свойство, как Create Binding в UMG.
     *
     * @param session  сессия документа
     * @param node     узел виджета
     * @param property имя свойства
     * @return имя функции; пусто, если свойство привязать нельзя
     */
    public static Optional<String> function(EditorSession session, UiNode node, String property) {
        if (!supported(session, node, property)) return Optional.empty();
        UiNode root = session.document().root();
        PropertyInfo<?, ?> info = info(session, node, property).orElseThrow();
        ParamType type = typeFor(node, property, info).orElseThrow();
        String base = "Get" + freshName(root, node, property);
        String name = dev.sixik.unigui.xaml.logic.GraphSource.names(root).contains(base)
                ? FunctionEdits.freshName(root, base) : base;
        String current = defaultText(node, property, info, type);
        boolean plain = !WidgetRoot.isComponent(root);
        boolean done = step(session, "Bind " + property + " to " + name, () ->
                session.apply(FunctionEdits.add(root, name))
                        && session.apply(FunctionEdits.setAttribute(root, name, "Pure", "true"))
                        && session.apply(FunctionEdits.setAttribute(root, name, "Outputs", "value:" + type.name()))
                        // Функция сразу отдаёт прежнее значение свойства: вид виджета от привязки не меняется.
                        && (current == null || session.apply(GraphEdits.setAttribute(root, name, "result", "value", current)))
                        && session.apply(Edits.setProperty(target(root, node, plain), property,
                        new UiValue.Extension(UiName.of("Function"), List.of(new UiValue.Literal(name)), Map.of()))));
        return done ? Optional.of(name) : Optional.empty();
    }

    private static UiNode entry(UiNode root, String element, String name) {
        for (var item : dev.sixik.unigui.xaml.edit.ElementListEdit.items(root, "Component",
                element.equals("Function") ? "Functions" : "Contract")) {
            if (item instanceof UiNode node && node.type().local().equals(element)
                    && name.equals(node.attributeText("Name", ""))) return node;
        }
        return null;
    }

    /**
     * Снимает привязку: свойство снова хранит обычное значение, равное значению по умолчанию из контракта. Запись
     * контракта остаётся, потому что на неё могут ссылаться ноды и другие свойства.
     *
     * @param session  сессия
     * @param node     узел тела
     * @param property имя свойства
     * @return {@code true}, если привязка снята
     */
    public static boolean unbind(EditorSession session, UiNode node, String property) {
        String name = binding(node, property).orElse(null);
        if (name == null) return false;
        String defaultText = "";
        for (var item : dev.sixik.unigui.xaml.edit.ElementListEdit.items(session.document().root(), "Component", "Contract")) {
            if (item instanceof UiNode entry && name.equals(entry.attributeText("Name", ""))) {
                defaultText = entry.attributeText("Default", "");
            }
        }
        return session.apply(defaultText.isEmpty() ? Edits.removeProperty(node, property)
                : Edits.setProperty(node, property, new UiValue.Literal(defaultText)));
    }

    /**
     * @param node     узел
     * @param property имя свойства
     * @return вид записи контракта, к которой привязано свойство
     */
    public static Optional<Kind> bindingKind(UiNode node, String property) {
        if (named(node, property, List.of(Kind.PARAM.element())).isPresent()) return Optional.of(Kind.PARAM);
        if (named(node, property, List.of(Kind.FUNCTION.element())).isPresent()) return Optional.of(Kind.FUNCTION);
        return named(node, property, List.of(Kind.VARIABLE.element())).map(name -> Kind.VARIABLE);
    }

    /**
     * Имя из расширения разметки {@code {Вид Имя}} одного из видов.
     */
    private static Optional<String> named(UiNode node, String property, List<String> kinds) {
        for (UiProperty candidate : node.properties()) {
            if (candidate.displayName().equals(property) && candidate.value() instanceof UiValue.Extension use
                    && kinds.contains(use.name().local()) && !use.positional().isEmpty()
                    && use.positional().get(0) instanceof UiValue.Literal matchedLiteral1) {
                return Optional.of(matchedLiteral1.text().trim());
            }
        }
        return Optional.empty();
    }

    private static Optional<PropertyInfo<?, ?>> info(EditorSession session, UiNode node, String property) {
        TypeInfo<?> type = session.schema().type(node.type()).orElse(null);
        if (type == null) return Optional.empty();
        // Через поиск по имени находятся и свойства, которые схема создаёт сама, например Shader.Tint.
        return type.property(property).map(found -> (PropertyInfo<?, ?>) found);
    }

    /**
     * Тип значения контракта для свойства. У параметра шейдера типа в схеме нет: он берётся из записанного значения,
     * а без него параметр считается числом.
     */
    private static Optional<ParamType> typeFor(UiNode node, String property, PropertyInfo<?, ?> info) {
        Optional<ParamType> own = typeFor(info.valueType());
        if (own.isPresent() || !ShaderParameterProperties.isParameter(property)) return own;
        Object value = ShaderParameterProperties.parse(node.attributeText(property).orElse(""));
        if (value instanceof dev.sixik.unigui.api.math.ColorView) return Optional.of(ParamType.COLOR);
        if (value instanceof Boolean) return Optional.of(ParamType.BOOL);
        if (value instanceof float[]) return Optional.of(ParamType.STRING);
        if (value instanceof String text && !text.isEmpty()) return Optional.of(ParamType.TEXTURE);
        return Optional.of(ParamType.FLOAT);
    }

    /**
     * Тип, которым можно передать значение свойства; у событий, списков и неизвестных свойств его нет.
     */
    static Optional<ParamType> typeOf(EditorSession session, UiNode node, String property) {
        return info(session, node, property).filter(found -> found.kind() != ValueKind.BINDING_OR_ACTION)
                .flatMap(found -> typeFor(node, property, found));
    }

    /**
     * Тип контракта для класса значения свойства; значения без своего типа хранятся текстом ({@link ParamType#needsText}).
     */
    private static Optional<ParamType> typeFor(Class<?> wanted) {
        if (wanted == String.class || ParamType.needsText(wanted)) return Optional.of(ParamType.STRING);
        if (wanted == Object.class) return Optional.empty();
        for (ParamType type : CANDIDATES) {
            if (type.javaType() == wanted || wanted.isAssignableFrom(type.javaType())) return Optional.of(type);
        }
        return Optional.empty();
    }

    private static String defaultText(UiNode node, String property, PropertyInfo<?, ?> info, ParamType type) {
        String text = node.attributeText(property).orElse(info.defaultValue());
        if (text == null || text.isEmpty()) return null;
        try {
            if (ParamType.needsText(info.valueType())) info.convert(text, LoadContext.DEFAULT);
            else type.parse(text, LoadContext.DEFAULT);
            return text;
        } catch (RuntimeException notThisType) {
            return null;
        }
    }

    /**
     * Имя из идентификатора виджета и свойства: {@code volume} + {@code value} дают {@code VolumeValue}.
     */
    private static String freshName(UiNode root, UiNode node, String property) {
        String owner = node.attributeText("id").filter(id -> !id.isBlank()).orElse(node.type().local());
        // Shader.Speed даёт CardSpeed: в имени значения контракта точки быть не может.
        String member = UiNode.ownerDot(property) < 0 ? property : property.substring(UiNode.ownerDot(property) + 1);
        String base = capitalize(owner.replaceAll("[^A-Za-z0-9_]", "")) + capitalize(member.replaceAll("[^A-Za-z0-9_]", ""));
        java.util.Set<String> used = new java.util.HashSet<>();
        for (var item : dev.sixik.unigui.xaml.edit.ElementListEdit.items(root, "Component", "Contract")) {
            if (item instanceof UiNode entry) entry.attributeText("Name").ifPresent(used::add);
        }
        if (!used.contains(base)) return base;
        for (int i = 2; ; i++) {
            if (!used.contains(base + i)) return base + i;
        }
    }

    private static String capitalize(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /**
     * Чем становится свойство.
     */
    public enum Kind {
        /**
         * Параметр: виден снаружи как свойство тега компонента.
         */
        PARAM("Param"),
        /**
         * Переменная: внутреннее состояние компонента.
         */
        VARIABLE("Var"),
        /**
         * Чистая функция графа: значение пересчитывается каждый кадр.
         */
        FUNCTION("Function");

        private final String element;

        Kind(String element) {
            this.element = element;
        }

        private String member() {
            return this == FUNCTION ? "Functions" : "Contract";
        }

        /**
         * @return имя элемента контракта и расширения разметки
         */
        public String element() {
            return element;
        }
    }
}
