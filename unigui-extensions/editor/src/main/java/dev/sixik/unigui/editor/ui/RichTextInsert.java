package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.TextRuns.Run;
import dev.sixik.unigui.xaml.UiName;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.component.ComponentDefinition;
import dev.sixik.unigui.xaml.component.ComponentHost;
import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.XamlLoadException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import static dev.sixik.unigui.editor.ui.StyleFields.*;

/** Выбор ссылки для вставки в подпись. В документ попадает имя, а значение нужно только для примера. */
final class RichTextInsert {
    private final ComboBox kind;
    private final ComboBox name = EditorStyles.combo();
    private final TextField key = field("rich.key", "");
    private final AssetField icon;
    private final ToolButton insert;
    private final ToolButton replace;
    private final ComponentHost host;
    private final Contract contract;
    private final LoadOptions options;
    private Run selected;

    RichTextInsert(EditorContext context, EditorSession session, ComponentView view, LoadOptions options,
                   BiConsumer<UiValue.Extension, Boolean> write) {
        this.options = options;
        host = view.active().flatMap(preview -> preview.host()).orElse(null);
        contract = host == null ? contract(session, options) : host.definition().contract();
        var kinds = new ArrayList<String>();
        if (!contract.params().isEmpty()) kinds.add("Param");
        if (!contract.vars().isEmpty()) kinds.add("Var");
        kinds.addAll(List.of("Binding", "Translate", "Icon"));
        kind = choice("rich.kind", kinds, kinds.get(0), next -> fields(next, ""));
        name.id("rich.name");
        name.onSelectionChanged(event -> update());
        key.onTextChanged(event -> update());
        icon = new AssetField(context, "rich.icon", GameAssets.Kind.TEXTURE, "", "Choose texture", next -> update());
        insert = button("rich.insert", "Insert", () -> write.accept(expression(false), false));
        replace = button("rich.replace", "Replace", () -> write.accept(expression(true), true));
        fields(kind.selectedItem(), "");
    }

    private static Contract contract(EditorSession session, LoadOptions options) {
        if (session.document().root().type().local().equals("Component")) {
            try {
                return ComponentDefinition.parse("preview", session.document(), options.contract()).contract();
            } catch (XamlLoadException invalid) {
                // Ошибка уже показана на Canvas. Остальные виды вставок остаются доступны.
            }
        }
        return Contract.empty();
    }

    HBox row() {
        var row = line(kind, name, key, icon, replace, insert);
        kind.layout(s -> s.width(105).flexGrow(0));
        return row;
    }

    void selection(Run run) {
        selected = run;
        if (run != null && kind.items().contains(run.kind())) {
            kind.silentSelectedIndex(kind.items().indexOf(run.kind()));
            fields(run.kind(), run.key());
        } else update();
    }

    private void fields(String type, String current) {
        boolean texture = type.equals("Icon");
        boolean member = type.equals("Param") || type.equals("Var");
        icon.visibility(texture ? Visibility.VISIBLE : Visibility.COLLAPSED);
        name.visibility(member ? Visibility.VISIBLE : Visibility.COLLAPSED);
        key.visibility(!member && !texture ? Visibility.VISIBLE : Visibility.COLLAPSED);
        if (member) {
            var entries = type.equals("Param") ? contract.params() : contract.vars();
            name.items(entries.stream().map(Contract.Param::name).toList());
            name.silentSelectedIndex(current.isEmpty() ? 0 : name.items().indexOf(current));
        } else if (texture) {
            icon.value(current);
        } else {
            key.placeholder(type.equals("Binding") ? "Binding path, e.g. shop.price" : "Translation key, e.g. shop.buy");
            key.text(current);
        }
        update();
    }

    private String value() {
        return switch (kind.selectedItem()) {
            case "Icon" -> icon.value();
            case "Param", "Var" -> name.selectedIndex() < 0 ? "" : name.selectedItem();
            default -> key.text().trim();
        };
    }

    private void update() {
        boolean valid = !value().isBlank();
        insert.enabled(valid);
        replace.visibility(selected == null ? Visibility.COLLAPSED : Visibility.VISIBLE);
        replace.enabled(valid && selected != null &&
                (!kind.selectedItem().equals(selected.kind()) || !value().equals(selected.key())));
    }

    private UiValue.Extension expression(boolean replacing) {
        String type = kind.selectedItem();
        var mode = replacing && type.equals("Binding") ? selected.source().named().get("Mode") : null;
        return new UiValue.Extension(UiName.of(type), List.of(new UiValue.Literal(value())),
                mode == null ? null : Map.of("Mode", mode));
    }

    String sample(Run run) {
        Object value;
        if (run.kind().equals("Binding")) {
            var bindings = options.bindingContext();
            if (bindings == null) return run.text();
            var source = bindings.value(run.key());
            if (source.isEmpty()) return run.text();
            value = source.get().get();
        } else {
            boolean param = run.kind().equals("Param");
            var member = param ? contract.param(run.key()) : contract.var(run.key());
            if (member.isEmpty()) return run.text();
            if (host == null) value = member.get().value();
            else value = param ? host.instance().get(run.key()) : host.instance().variable(run.key());
        }
        return value == null ? "" : ParamType.text(value);
    }
}
