package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.schema.Schema;

import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Корень документа виджета: обычный виджет или {@code <Component>} с контрактом и графом.
 *
 * <p>Телом может стать и {@code <Screen>}: его масштаб и ресурсы остаются при нём. Не оборачивается только
 * {@code <Struct>}, потому что это не виджет.</p>
 *
 * <p>Экран, записанный одним деревом виджетов, графа не имеет. Как только автору понадобились переменная, событие или
 * нода, {@link #ensure} оборачивает дерево в {@code <Component>} отменяемой правкой. Узел корня остаётся тем же
 * объектом и только меняет тип, а его прежнее содержимое переезжает в новый узел тела. Поэтому правки, уже лежащие в
 * истории, после отмены обёртки снова указывают на свой узел.</p>
 */
public final class WidgetRoot {
    private static final String COMPONENT = "Component";
    private static final String PREFIX = "x";

    private WidgetRoot() {
    }

    /**
     * @param root корень документа
     * @return {@code true}, если у документа уже есть место для контракта и графа
     */
    public static boolean isComponent(UiNode root) {
        return root != null && root.type().local().equals(COMPONENT)
                && (root.type().namespace().isEmpty() || root.type().namespace().equals(Schema.UI_NAMESPACE));
    }

    /**
     * @param root корень документа
     * @return {@code true}, если граф у документа есть или может появиться
     */
    public static boolean canHaveGraph(UiNode root) {
        return root != null && (isComponent(root) || !root.type().local().equals("Struct")
                && !dev.sixik.unigui.xaml.shader.ShaderGraphEdits.isShaderGraph(root));
    }

    /**
     * Контракт документа; у ещё не обёрнутого дерева он пуст.
     *
     * @param root корень документа
     * @return контракт
     * @throws XamlLoadException если компонент не читается или документ не может иметь графа
     */
    public static Contract contract(UiNode root) {
        if (isComponent(root)) {
            return ComponentDefinition.parse("widget", UiDocument.of(root)).contract();
        }
        if (!canHaveGraph(root)) throw new XamlLoadException("<" + root.type().local() + "> cannot have a graph.");
        if (root.library() != null && root.library().provided() != null) {
            // Экран мода без своего контракта всё равно видит члены мода: в игре он оборачивается так же.
            UiNode wrapped = root.copy();
            wrap(wrapped, "Screen").apply();
            return ComponentDefinition.parse("widget", UiDocument.of(wrapped)).contract();
        }
        return Library.in(root.library(), Contract::empty);
    }

    /**
     * @param root корень документа
     * @return имя, под которым компонент доступен другим документам; пусто, если документ не компонент или безымянный
     */
    public static Optional<UiName> name(UiNode root) {
        if (!isComponent(root)) return Optional.empty();
        for (UiProperty property : root.properties()) {
            if (property.owner() == null && property.name().local().equals("Name")
                    && property.value() instanceof UiValue.Literal matchedLiteral1 && !matchedLiteral1.text().isBlank()) {
                return Optional.of(Schema.name(matchedLiteral1.text().trim()));
            }
        }
        return Optional.empty();
    }

    /**
     * Узел, с которого начинаются виджеты документа.
     *
     * @param root корень документа
     * @return сам корень, а у компонента его тело; пусто, если у компонента тела ещё нет
     */
    public static Optional<UiNode> body(UiNode root) {
        if (!isComponent(root)) return Optional.ofNullable(root);
        return root.children().stream().findFirst();
    }

    /**
     * Выполняет правку, которой нужен контракт или граф. Обычное дерево сначала оборачивается; обёртка и правка
     * отменяются одним шагом, а при отказе документ остаётся прежним.
     *
     * @param session сессия
     * @param label   подпись шага отмены
     * @param body    правка; корень сессии к её началу уже компонент
     * @return {@code true}, если правка применена
     */
    public static boolean ensure(EditorSession session, String label, BooleanSupplier body) {
        UiNode root = session.document().root();
        if (isComponent(root)) return body.getAsBoolean();
        UiNode selected = session.selected().orElse(null);
        boolean done = session.transaction(label, () -> session.apply(wrap(root, nameFor(session.title()))) && body.getAsBoolean());
        // Был выбран корневой виджет: теперь это тело, а прежний узел стал самим компонентом.
        if (done && selected == root && session.selected().orElse(null) == root) {
            session.select(body(root).orElse(null));
        }
        return done;
    }

    /**
     * Имя компонента из имени файла: {@code main_menu.xaml} становится {@code Main_menu}.
     */
    private static String nameFor(String title) {
        int dot = title.lastIndexOf('.');
        String name = (dot < 0 ? title : title.substring(0, dot)).replaceAll("[^A-Za-z0-9_]", "");
        if (name.isEmpty() || !Character.isLetter(name.charAt(0))) return "Widget";
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /**
     * Правка, которая превращает дерево виджетов в тело компонента.
     *
     * @param root корень документа
     * @param name {@code x:Name} компонента; у экрана это только подпись
     * @return правка; для корня, который обернуть нельзя, отклоняется с причиной
     */
    public static Edit wrap(UiNode root, String name) {
        return new Wrap(root, UiName.of(root.type().namespace(), COMPONENT), name, "Make a component");
    }

    /**
     * Правка, которая вкладывает корневой виджет документа в контейнер: корнем становится контейнер.
     *
     * @param root      корень документа без контракта
     * @param container тип контейнера
     * @param label     подпись шага отмены
     * @return правка; для корня, который обернуть нельзя, отклоняется с причиной
     */
    public static Edit nest(UiNode root, UiName container, String label) {
        return new Wrap(root, container, null, label);
    }

    private static final class Wrap implements Edit {
        private final UiNode root;
        private final UiName outer;
        private final String name;
        private final String label;
        private final UiName type;
        /**
         * Тело создаётся один раз: более поздние правки в истории ссылаются на него и после отмены и повтора.
         */
        private final UiNode body;
        private final UiName nameAttribute = new UiName(XamlNamespaces.LANGUAGE, "Name", PREFIX);
        private boolean declared;

        /**
         * @param name {@code x:Name} компонента; {@code null}, если корнем становится обычный контейнер
         */
        private Wrap(UiNode root, UiName outer, String name, String label) {
            this.root = root;
            this.outer = outer;
            this.name = name;
            this.label = label;
            this.type = root.type();
            this.body = new UiNode(type);
        }

        private static void move(UiNode from, UiNode to) {
            for (UiProperty property : List.copyOf(from.properties())) {
                from.remove(property.owner(), property.name());
                to.set(property);
            }
            for (UiContent item : List.copyOf(from.content())) {
                from.remove(item);
                to.add(item);
            }
        }

        @Override
        public String label() {
            return label;
        }

        @Override
        public Optional<String> check(Schema schema) {
            if (isComponent(root)) return Optional.of("The document already is a component.");
            if (!canHaveGraph(root)) {
                return Optional.of("<" + root.type().local() + "> cannot have variables, events or a graph.");
            }
            return Optional.empty();
        }

        @Override
        public void apply() {
            move(root, body);
            root.type(outer);
            if (name == null) {
                root.add(body);
                return;
            }
            declared = !root.namespaces().containsKey(PREFIX);
            if (declared) root.declareNamespace(PREFIX, XamlNamespaces.LANGUAGE);
            root.set(new UiProperty(nameAttribute, null,
                    new UiValue.Literal(name), UiProperty.Form.ATTRIBUTE, null));
            root.add(body);
        }

        @Override
        public void undo() {
            root.remove(body);
            if (name != null) root.remove(null, nameAttribute);
            if (declared) root.removeNamespace(PREFIX);
            root.type(type);
            move(body, root);
        }
    }
}
