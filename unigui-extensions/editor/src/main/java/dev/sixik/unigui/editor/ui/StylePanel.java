package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiName;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.edit.*;
import dev.sixik.unigui.xaml.schema.TypeInfo;
import dev.sixik.unigui.xaml.schema.ValueKind;

import java.util.List;
import java.util.Optional;

import static dev.sixik.unigui.editor.ui.StyleFields.*;

/**
 * Стили документа: ключ, тип-цель и сеттеры каждого стиля из ресурсов корня (для компонента — из ресурсов его тела).
 * Значение сеттера правится на месте, новый сеттер добавляется парой «свойство, значение» и кнопкой Add. Правки идут
 * через {@link StyleEdits}: неизвестное свойство и неподходящее значение отклоняются с причиной.
 *
 * <p>Идентификаторы: {@code style.add}, {@code style.key}, {@code style.target}, {@code style.<ключ>.add},
 * {@code style.<ключ>.property}, {@code style.<ключ>.value}, {@code style.<ключ>.setter.<свойство>},
 * {@code style.menu.<ключ>}.</p>
 */
final class StylePanel extends SessionPanel {
    /**
     * Идентификатор панели.
     */
    static final String ID = "styles";

    private static final MutableColor PROBLEM = MutableColor.rgba255(235, 100, 100, 255);

    private final VBox toolbar = new VBox();
    private final VBox content = new VBox();
    private final Label problem = new Label("");
    private final TextField newKey = new TextField();
    private final TextField newTarget = new TextField();
    private StylePackPanel packs;
    private boolean syncing;
    private boolean applying;

    /**
     * Узел, чьи ресурсы показывает панель: корень документа или, у компонента, корень тела.
     */
    private static UiNode host(EditorSession session) {
        UiNode root = session.document().root();
        if (root.type().local().equals("Struct")) return null;
        return WidgetRoot.body(root).orElse(null);
    }

    /**
     * Цвет ли это свойство: по схеме целевого типа, а у стиля без типа — по самой записи.
     */
    private static boolean color(EditorSession session, String target, String property, String value) {
        var type = target.isEmpty() ? Optional.<TypeInfo<?>>empty()
                : session.schema().type(target);
        if (type.isEmpty()) return value.startsWith("#");
        for (var info : type.get().properties()) {
            if (info.name().equals(property)) return info.kind() == ValueKind.COLOR;
        }
        return value.startsWith("#");
    }

    private static String keyOf(UiNode style) {
        return style.properties().stream().filter(property -> property.name().local().equals("Key"))
                .map(property -> property.value() instanceof UiValue.Literal literal
                        ? literal.text().trim() : "").findFirst().orElse("");
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Styles";
    }

    @Override
    public UiIcon icon() {
        return EditorIcons.STYLE;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.RIGHT;
    }

    @Override
    public float share() {
        return 0.28f;
    }

    @Override
    protected Widget build(EditorContext editorContext) {
        ScrollView scroll = new ScrollView(content);
        scroll.id("styles.scroll");
        EditorStyles.styleScroll(scroll);
        scroll.layout(style -> style.widthPercent(100).flexGrow(1).flexShrink(1).minHeight(0));
        packs = new StylePackPanel(editorContext, () -> session().orElse(null), this::rebuild, () -> scroll.scrollTo(0, 0));
        toolbar.spacing(4);
        toolbar.layout(style -> style.widthPercent(100).padding(9, 9, 10, 2).flexShrink(0));
        content.spacing(5);
        content.layout(style -> style.widthPercent(100).padding(9, 0, 10, 14));
        problem.color(PROBLEM);
        problem.wrap(true);
        newKey.id("style.key");
        newKey.placeholder("e.g. Primary");
        newTarget.id("style.target");
        newTarget.placeholder("Any widget");
        VBox panel = new VBox();
        panel.layout(style -> style.sizePercent(100, 100));
        panel.addChild(toolbar);
        panel.addChild(scroll);
        panel.applyQueuedMutations();
        return panel;
    }

    @Override
    protected void bound(EditorSession next) {
        newKey.text("");
        newTarget.text("");
        problem.text("");
        packs.bindScreen();
        rebuild();
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case DOCUMENT_CHANGED -> {
                if (!applying) rebuild();
            }
            case REVERTED -> rebuild();
            case SELECTION_CHANGED -> packs.selectionChanged();
            default -> {
            }
        }
    }

    private void rebuild() {
        content.clearChildren();
        EditorSession session = session().orElse(null);
        UiNode host = session == null ? null : host(session);
        toolbar.clearChildren();
        boolean pack = packs.build(toolbar, content);
        toolbar.applyQueuedMutations();
        EditorStyles.apply(toolbar);
        if (pack) {
            content.applyQueuedMutations();
            EditorStyles.apply(content);
            return;
        }
        if (host == null) {
            content.addChild(EditorStyles.caption(session == null ? "No document" : "This document has no widget to hold styles"));
            content.applyQueuedMutations();
            EditorStyles.apply(content);
            return;
        }
        syncing = true;
        try {
            toolbar.addChild(problem);
            toolbar.applyQueuedMutations();
            section(content, "Named styles");
            content.addChild(hint("Stored in this XAML document. Create a style, then assign it to a widget on Canvas."));
            content.addChild(row("Style name", newKey));
            var types = ContextMenus.button(context(), () -> session.schema().types().stream()
                    .collect(java.util.stream.Collectors.groupingBy(TypeInfo::category, java.util.TreeMap::new,
                            java.util.stream.Collectors.toList())).entrySet().stream()
                    .map(group -> ContextMenus.Entry.submenu(group.getKey(), group.getValue().stream()
                            .map(type -> type.name().local()).sorted()
                            .map(type -> ContextMenus.Entry.of(type, () -> newTarget.text(type))).toList())).toList());
            types.id("style.types");
            content.addChild(row("Widget type", line(newTarget, types)));
            content.addChild(primary("style.add", EditorIcons.PLUS, "Create named style", () -> addStyle(session, host)));
            for (UiContent item : ElementListEdit.items(host, host.type().local(), "Resources")) {
                if (item instanceof UiNode style && style.type().local().equals("Style")) {
                    content.addChild(styleCard(session, host, style));
                }
            }
        } finally {
            syncing = false;
        }
        content.applyQueuedMutations();
        EditorStyles.apply(content);
    }

    private Widget styleCard(EditorSession session, UiNode host, UiNode style) {
        String key = keyOf(style);
        VBox card = new VBox();
        card.spacing(2.0f);
        card.layout(style_ -> style_.widthPercent(100.0f).flexShrink(0.0f));
        String target = style.attributeText("TargetType", "");
        Button menu = ContextMenus.button(context(), () -> List.of(
                ContextMenus.Entry.of("Remove style", () -> structural(session,
                        StyleEdits.removeStyle(session.document(), host, key, session.schema())))));
        menu.id("style.menu." + key);
        var assign = button("style." + key + ".assign", "Apply to selection", () -> {
            problem.color(PROBLEM);
            var node = session.selected().orElse(null);
            if (node == null || session.schema().type(node.type()).isEmpty()) {
                problem.text("Select a widget on Canvas first.");
                return;
            }
            var widgetClass = session.schema().type(node.type()).orElseThrow().javaType();
            if (!target.isEmpty() && session.schema().type(target)
                    .map(type -> !type.javaType().isAssignableFrom(widgetClass)).orElse(true)) {
                problem.text("Select a " + target + " to use " + key + ".");
                return;
            }
            var reference = new UiValue.Extension(UiName.of("StaticResource"), List.of(new UiValue.Literal(key)), null);
            if (session.apply(Edits.setProperty(node, "Style", reference))) {
                problem.color(EditorStyles.INFO_BLUE);
                problem.text("Applied " + key + " to " + node.type().local() + ".");
            } else report(session, false);
        });
        section(card, key + (target.isEmpty() ? "" : "  ·  " + target), assign, menu);

        for (UiNode setter : style.children()) {
            if (!setter.type().local().equals("Setter")) continue;
            String property = setter.attributeText("Property", "");
            HBox row = new HBox();
            row.spacing(4.0f);
            row.layout(style_ -> style_.widthPercent(100.0f).flexShrink(0.0f));
            Label name = new Label(property);
            name.layout(style_ -> style_.width(80.0f).flexShrink(0.0f));
            TextField value = new TextField(setter.attributeText("Value", ""));
            value.id("style." + key + ".setter." + property);
            value.layout(style_ -> style_.flexGrow(1.0f).flexShrink(1.0f));
            value.onTextChanged(event -> {
                if (!syncing)
                    commit(session, StyleEdits.setSetter(session.document(), host, key, property, value.text(),
                            session.schema()));
            });
            Button remove = ContextMenus.button(context(), () -> List.of(
                    ContextMenus.Entry.of("Remove setter", () -> structural(session,
                            StyleEdits.removeSetter(session.document(), host, key, property, session.schema())))));
            row.addChild(name);
            if (color(session, target, property, value.text())) {
                row.addChild(new ColorSwatch("style." + key + ".setter." + property + ".pick", value, null).widget());
            }
            row.addChild(value);
            row.addChild(remove);
            row.applyQueuedMutations();
            card.addChild(row);
        }

        String prefix = "style." + key;
        var property = field(prefix + ".property", "").placeholder("Property");
        var value = field(prefix + ".value", "").placeholder("Value");
        var picker = ContextMenus.button(context(), () -> {
            var type = session.schema().type(target).orElseThrow();
            return type.properties().stream().filter(p -> !p.action() && p.writable())
                    .collect(java.util.stream.Collectors.groupingBy(p -> p.category(), java.util.TreeMap::new,
                            java.util.stream.Collectors.toList())).entrySet().stream()
                    .map(group -> ContextMenus.Entry.submenu(group.getKey(), group.getValue().stream()
                            .map(p -> p.name()).sorted()
                            .map(name -> ContextMenus.Entry.of(name, () -> property.text(name))).toList())).toList();
        });
        picker.id(prefix + ".properties");
        var addSetter = button(prefix + ".add", "Add property", () -> {
            if (property.text().isBlank()) {
                problem.color(PROBLEM);
                problem.text("Choose a property first.");
                return;
            }
            structural(session, StyleEdits.setSetter(session.document(), host, key, property.text().trim(),
                    value.text(), session.schema()));
        });
        card.addChild(row("Property", target.isBlank() || session.schema().type(target).isEmpty()
                ? property : line(property, picker)));
        card.addChild(row("Value", line(value, addSetter)));
        card.applyQueuedMutations();
        return card;
    }

    private void addStyle(EditorSession session, UiNode host) {
        String key = newKey.text().trim();
        if (key.isEmpty()) {
            problem.color(PROBLEM);
            problem.text("Type a key for the new style.");
            return;
        }
        structural(session, StyleEdits.addStyle(session.document(), host, key, newTarget.text().trim(), null,
                session.schema()));
    }

    /**
     * Правка значения при вводе: панель не пересобирается.
     */
    private void commit(EditorSession session, Edit edit) {
        applying = true;
        boolean done;
        try {
            done = session.apply(edit);
        } finally {
            applying = false;
        }
        report(session, done);
    }

    /**
     * Структурная правка меняет набор строк, поэтому панель пересобирается.
     */
    private void structural(EditorSession session, Edit edit) {
        boolean done = session.apply(edit);
        report(session, done);
        if (done) {
            newKey.text("");
            newTarget.text("");
            rebuild();
        }
    }

    private void report(EditorSession session, boolean done) {
        if (done) {
            problem.text("");
            return;
        }
        problem.color(PROBLEM);
        var found = session.diagnostics(EditorSession.Channel.EDIT);
        problem.text(found.isEmpty() ? "The edit was rejected" : found.get(0).message());
    }
}
