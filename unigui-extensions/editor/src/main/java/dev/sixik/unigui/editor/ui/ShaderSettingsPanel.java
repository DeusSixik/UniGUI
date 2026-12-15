package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.SessionChange;
import dev.sixik.unigui.xaml.shader.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Настройки графа шейдера и его параметры. Graph Settings: цель ({@code Target}), наименьшая версия GLSL
 * ({@code Version}), цвет на случай ошибки ({@code Fallback}) и описание. Parameters: имя, тип и значение по
 * умолчанию каждого параметра; переименование параметра переименовывает и его ноды.
 *
 * <p>Идентификаторы {@code shader.target}, {@code shader.version}, {@code shader.fallback}, {@code shader.parameter.add},
 * {@code shader.parameter.<имя>.name|type|default|remove} стабильны для тестов.</p>
 */
final class ShaderSettingsPanel extends SessionPanel {
    /**
     * Идентификатор панели.
     */
    static final String ID = "shaderSettings";

    private final VBox content = new VBox();
    private final Label problem = new Label("");
    private boolean syncing;
    private boolean applying;

    private static Widget heading(String text, Widget action) {
        HBox header = new HBox();
        header.spacing(4.0f);
        header.layout(style -> style.widthPercent(100.0f).margin(0.0f, 0.0f, 4.0f, 0.0f));
        Label title = new Label(text);
        title.color(EditorStyles.TEXT_BOLD);
        title.layout(style -> style.flexGrow(1.0f).height(EditorStyles.ROW_HEIGHT + 2.0f));
        header.addChild(title);
        if (action != null) header.addChild(action);
        header.applyQueuedMutations();
        return header;
    }

    private static Widget row(String caption, Widget editor) {
        HBox row = new HBox();
        row.spacing(4.0f);
        row.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        Label name = new Label(caption);
        name.color(EditorStyles.TEXT_LABEL);
        name.layout(style -> style.width(70.0f).flexShrink(0.0f).height(EditorStyles.ROW_HEIGHT));
        if (editor instanceof dev.sixik.unigui.impl.widget.WidgetBase base) {
            base.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        }
        row.addChild(name);
        row.addChild(editor);
        row.applyQueuedMutations();
        return row;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Graph Settings";
    }

    @Override
    public dev.sixik.unigui.api.render.UiIcon icon() {
        return EditorIcons.SHADER;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.LEFT;
    }

    @Override
    protected Widget build(EditorContext editorContext) {
        content.spacing(3.0f);
        content.layout(style -> style.widthPercent(100.0f).padding(6.0f, 6.0f, 4.0f, 10.0f));
        problem.color(EditorStyles.ERROR_RED);
        ScrollView scroll = new ScrollView(content);
        EditorStyles.styleScroll(scroll);
        scroll.layout(style -> style.sizePercent(100.0f, 100.0f));
        return scroll;
    }

    @Override
    protected void bound(EditorSession next) {
        rebuild();
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case DOCUMENT_CHANGED -> {
                if (!applying) rebuild();
            }
            case REVERTED -> rebuild();
            default -> {
            }
        }
    }

    private UiNode root() {
        UiNode root = session().map(session -> session.document().root()).orElse(null);
        return ShaderGraphEdits.isShaderGraph(root) ? root : null;
    }

    void rebuild() {
        content.clearChildren();
        UiNode root = root();
        if (root == null) {
            content.addChild(EditorStyles.caption(session().isEmpty() ? "No document" : "Not a shader graph"));
            content.applyQueuedMutations();
            EditorStyles.apply(content);
            return;
        }
        syncing = true;
        try {
            content.addChild(heading("Graph Settings", null));
            List<String> targets = ShaderTargets.all().stream().map(ShaderTarget::id).toList();
            String target = ShaderGraphEdits.setting(root, "Target").orElse(ShaderGraphDocument.DEFAULT_TARGET);
            content.addChild(row("Target", choice("shader.target", targets, target, value -> setting("Target", value, true))));
            List<String> versions = ShaderGraphDocument.VERSIONS.stream().map(String::valueOf).toList();
            String version = ShaderGraphEdits.setting(root, "Version").orElse(String.valueOf(ShaderGraphDocument.DEFAULT_VERSION));
            content.addChild(row("Version", choice("shader.version", versions, version, value -> setting("Version", value, true))));
            content.addChild(row("Fallback", field("shader.fallback", ShaderGraphEdits.setting(root, "Fallback").orElse(""),
                    value -> setting("Fallback", value, false))));
            content.addChild(row("Description", field("shader.description",
                    ShaderGraphEdits.setting(root, "Description").orElse(""), value -> setting("Description", value, false))));
            ShaderTargets.find(target).ifPresent(found -> content.addChild(EditorStyles.caption(found.title()
                    + " · GLSL " + version + (version.equals("150") ? "" : " (own vertex shader)"))));

            ToolButton add = new ToolButton(EditorIcons.PLUS, "Add");
            add.id("shader.parameter.add");
            add.onClick(click -> addParameter());
            content.addChild(heading("Parameters", add));
            List<ShaderParameter> parameters = ShaderGraphEdits.parameters(root);
            if (parameters.isEmpty())
                content.addChild(EditorStyles.caption("A parameter is a uniform the widget sets"));
            for (ShaderParameter parameter : parameters) content.addChild(parameterRow(parameter));
            content.addChild(problem);
        } finally {
            syncing = false;
        }
        content.applyQueuedMutations();
        EditorStyles.apply(content);
    }

    private Widget parameterRow(ShaderParameter parameter) {
        VBox box = new VBox();
        box.spacing(2.0f);
        box.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).margin(0.0f, 0.0f, 4.0f, 0.0f));
        String key = "shader.parameter." + parameter.name();
        // Имя и значение правятся при вводе без перестройки панели, поэтому строка помнит параметр в последнем виде.
        ShaderParameter[] current = {parameter};
        HBox first = new HBox();
        first.spacing(4.0f);
        first.layout(style -> style.widthPercent(100.0f));
        TextField name = field(key + ".name", parameter.name(), value -> {
            ShaderParameter next = new ShaderParameter(value, current[0].type(), current[0].defaultValue(), current[0].description());
            if (commit(ShaderGraphEdits.setParameter(root(), current[0].name(), next))) current[0] = next;
        });
        name.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        ComboBox type = choice(key + ".type", ShaderTypes.ALL, parameter.type(), value -> structural(ShaderGraphEdits.setParameter(
                root(), current[0].name(), new ShaderParameter(current[0].name(), value, "", current[0].description()))));
        ToolButton remove = new ToolButton(EditorIcons.CLOSE, "");
        remove.id(key + ".remove");
        remove.onClick(click -> structural(ShaderGraphEdits.removeParameter(root(), current[0].name())));
        first.addChild(name);
        first.addChild(type);
        first.addChild(remove);
        first.applyQueuedMutations();
        box.addChild(first);
        if (!parameter.type().equals(ShaderTypes.TEXTURE)) {
            box.addChild(row("Default", field(key + ".default", parameter.defaultValue(), value -> {
                ShaderParameter next = new ShaderParameter(current[0].name(), current[0].type(), value, current[0].description());
                if (commit(ShaderGraphEdits.setParameter(root(), current[0].name(), next))) current[0] = next;
            })));
        }
        box.applyQueuedMutations();
        return box;
    }

    private void addParameter() {
        UiNode root = root();
        if (root == null) return;
        List<String> used = new ArrayList<>();
        for (ShaderParameter parameter : ShaderGraphEdits.parameters(root)) used.add(parameter.name());
        String name = "Value";
        for (int i = 2; used.contains(name); i++) name = "Value" + i;
        structural(ShaderGraphEdits.addParameter(root, new ShaderParameter(name, ShaderTypes.FLOAT, "", "")));
    }

    private void setting(String name, String value, boolean rebuild) {
        Edit edit = ShaderGraphEdits.setSetting(root(), name, value);
        if (rebuild) structural(edit);
        else commit(edit);
    }

    private boolean commit(Edit edit) {
        EditorSession session = session().orElse(null);
        if (session == null) return false;
        applying = true;
        boolean done;
        try {
            done = session.apply(edit);
        } finally {
            applying = false;
        }
        report(session, done);
        return done;
    }

    private void structural(Edit edit) {
        EditorSession session = session().orElse(null);
        if (session == null) return;
        boolean done = session.apply(edit);
        if (done) rebuild();
        report(session, done);
    }

    // ------------------------------------------------------------------ виджеты

    private void report(EditorSession session, boolean done) {
        if (done) {
            problem.text("");
            return;
        }
        var found = session.diagnostics(EditorSession.Channel.EDIT);
        problem.text(found.isEmpty() ? "The edit was rejected" : found.get(0).message());
    }

    /**
     * @return текст ошибки под панелью; нужен тестам
     */
    String problemText() {
        return problem.text();
    }

    private ComboBox choice(String id, List<String> options, String current, java.util.function.Consumer<String> chosen) {
        List<String> items = new ArrayList<>(options);
        if (!items.contains(current)) items.add(0, current);
        ComboBox combo = new ComboBox();
        combo.id(id);
        combo.items(items);
        combo.silentSelectedIndex(Math.max(0, items.indexOf(current)));
        combo.layout(style -> style.width(72.0f).flexShrink(0.0f));
        combo.onSelectionChanged(event -> {
            int index = combo.selectedIndex();
            if (!syncing && index >= 0 && !items.get(index).equals(current)) chosen.accept(items.get(index));
        });
        return combo;
    }

    private TextField field(String id, String text, java.util.function.Consumer<String> changed) {
        TextField field = new TextField(text);
        field.id(id);
        field.onTextChanged(event -> {
            if (!syncing) changed.accept(field.text());
        });
        return field;
    }
}
