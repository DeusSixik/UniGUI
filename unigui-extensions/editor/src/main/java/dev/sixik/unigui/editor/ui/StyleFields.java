package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.render.ImageFit;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.style.StylePropertyDescriptor;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.ColorPicker;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.load.ResourceScope;
import dev.sixik.unigui.xaml.pack.PackFonts;
import dev.sixik.unigui.xaml.project.Project;

import java.util.*;
import java.util.function.Consumer;

import static dev.sixik.unigui.api.style.StyleKeys.*;

/** Поля формируют значение Setter. До Apply черновик не влияет на пакет. */
final class StyleFields {
    private final EditorContext context;
    private final TextField value;
    private final VBox details = new VBox();

    StyleFields(EditorContext context, VBox body, StylePropertyDescriptor<?> descriptor, String text, ResourceScope resources) {
        this.context = context;
        value = field("pack.value", text).placeholder("value or {StaticResource Key}");
        var key = descriptor.key();
        var type = key.type();
        var variables = resources.declarations().entrySet().stream().filter(e -> e.getValue().accepts(type))
                .map(Map.Entry::getKey).sorted().toList();
        if (!variables.isEmpty()) {
            var names = new ArrayList<>(variables);
            names.add(0, "Custom value");
            var links = new ArrayList<String>();
            links.add("");
            for (var name : variables) links.add("{StaticResource " + name + "}");
            var picker = choice("pack.link", names, names.get(Math.max(0, links.indexOf(text))), name -> {
                int index = names.indexOf(name);
                if (index > 0) value.text(links.get(index));
                else {
                    int previous = links.indexOf(value.text());
                    if (previous > 0) value.text(resources.find(names.get(previous)).orElse(""));
                }
            });
            value.onTextChanged(event -> picker.silentSelectedIndex(Math.max(0, links.indexOf(value.text()))));
            body.addChild(row("Variable", picker));
        }
        if (key == TEXT_FONT) {
            var custom = row("Font ID", value);
            var picker = fontPicker(context, text, "Custom ID", id -> {
                custom.visibility(id.isEmpty() ? Visibility.VISIBLE
                        : Visibility.COLLAPSED);
                if (!id.isEmpty()) value.text(id);
            });
            custom.visibility(picker.selectedIndex() == 0 ? Visibility.VISIBLE
                    : Visibility.COLLAPSED);
            value.onTextChanged(event -> {
                int index = picker.items().indexOf(value.text());
                picker.silentSelectedIndex(Math.max(0, index));
                if (index < 1) custom.visibility(Visibility.VISIBLE);
            });
            body.addChild(row("Font", picker));
            body.addChild(custom);
            return;
        }
        if (type == ColorView.class) {
            var swatch = new ColorSwatch("pack.pick", value, null);
            swatch.resources(resources);
            body.addChild(row("Value", line(value, swatch.widget())));
        } else body.addChild(row("Value", value));
        if (!descriptor.description().isBlank()) body.addChild(hint(descriptor.description()));
        details.spacing(3);
        details.layout(s -> s.widthPercent(100).flexShrink(0));
        body.addChild(details);
        if (text.startsWith("{")) return;
        String canon = text.isBlank() ? "" : descriptor.format(descriptor.parse(text));
        if (type == TextureHandle.class || type == ShaderHandle.class) {
            details.addChild(asset("pack.asset", type == ShaderHandle.class ? GameAssets.Kind.SHADER : GameAssets.Kind.TEXTURE,
                    text.split("\\s+")[0], id -> value.text(id)));
        } else if (type.isEnum() || type == Boolean.class) {
            List<String> items = type.isEnum() ? Arrays.stream(type.getEnumConstants()).map(descriptor::format).toList()
                    : List.of("true", "false");
            details.addChild(choice("pack.option", items, canon, value::text));
        } else if (key == BACKGROUND_TEXTURE_SOURCE) components("U V Width Height", "0 0 1 1", canon);
        else if (key == SLICE_BORDERS) components("Left Top Right Bottom", "0 0 0 0", canon);
        else if (key == BACKGROUND_GRADIENT) components("Axis Start End", "horizontal #247BFA #2DE1B7", canon);
        else if (key == SHADOW) components("X Y Radius Color", "0 3 6 #00000099", canon);
        else if (key == GLOW) components("Radius Color Period", "6 #17EACA72 0", canon);
        else if (key == SHADER_OPTIONS) components("Uniforms Blend Offset", "true true -0.25", canon);
        else if (key == BACKGROUND_TEXTURE_GROUP || key == OVERLAY_TEXTURES) list(canon, true);
        else if (key == SHADER_INPUTS) list(canon, false);
        details.applyQueuedMutations();
    }

    static ComboBox fontPicker(EditorContext context, String current, String first, Consumer<String> change) {
        var fonts = new LinkedHashSet<String>();
        context.service(Project.class).ifPresent(project -> {
            for (String id : project.resources().ids(PackFonts.FOLDER)) if (PackFonts.supported(id)) fonts.add(id);
        });
        fonts.addAll(dev.sixik.unigui.impl.text.DefaultFontRegistry.global().faces().keySet());
        var options = new ArrayList<>(fonts);
        options.add(0, first);
        return choice("pack.font", options, fonts.contains(current) ? current : first,
                value -> change.accept(first.equals(value) ? "" : value));
    }

    String text() { return value.text(); }

    static ToolButton button(String id, String label, Runnable action) {
        return action(id, new ToolButton(null, label, ToolButton.Variant.SOLID), action);
    }

    static ToolButton primary(String id, UiIcon icon, String label, Runnable action) {
        return action(id, new ToolButton(icon, label, ToolButton.Variant.ACCENT), action);
    }

    static ToolButton icon(String id, UiIcon icon, String tooltip, Runnable action) {
        return action(id, new ToolButton(icon, tooltip), action);
    }

    static ToolButton tab(String id, UiIcon icon, String text, boolean selected, Runnable action) {
        var tab = action(id, new ToolButton(icon, text, ToolButton.Variant.GHOST).active(selected), action);
        tab.layout(s -> s.width(1).minWidth(0).flexGrow(1).flexShrink(1).height(24));
        return tab;
    }

    private static ToolButton action(String id, ToolButton button, Runnable action) {
        button.id(id);
        button.onClick(e -> action.run());
        return button;
    }

    static Label hint(String text) {
        Label hint = EditorStyles.caption(text).wrap(true);
        hint.color(EditorStyles.TEXT_LABEL);
        hint.layout(s -> s.widthPercent(100).flexShrink(0));
        return hint;
    }

    static void section(VBox body, String title, Widget... actions) {
        var divider = EditorStyles.separatorLine();
        divider.layout(s -> s.margin(0, 4, 0, 2));
        body.addChild(divider);
        var header = line(EditorStyles.sectionLabel(title));
        for (var action : actions) header.addChild(action);
        header.applyQueuedMutations();
        body.addChild(header);
    }

    static TextField field(String id, String text) {
        var result = EditorStyles.textField(text);
        result.id(id);
        return result;
    }

    static ComboBox choice(String id, List<String> items, String selected, Consumer<String> change) {
        var result = EditorStyles.combo();
        result.id(id);
        result.items(items);
        result.silentSelectedIndex(items.indexOf(selected));
        result.onSelectionChanged(e -> {
            if (result.selectedIndex() >= 0) change.accept(result.selectedItem());
        });
        return result;
    }

    static HBox line(Widget... widgets) {
        HBox line = new HBox();
        line.spacing(4);
        line.layout(s -> s.widthPercent(100).flexShrink(0));
        for (Widget widget : widgets) {
            if (widget instanceof WidgetBase base && !(widget instanceof Button) && !(widget instanceof ColorPicker)) {
                base.layout(s -> s.width(10).minWidth(0).flexGrow(1).flexShrink(1));
            }
            line.addChild(widget);
        }
        line.applyQueuedMutations();
        return line;
    }

    static HBox row(String label, Widget widget) {
        return EditorStyles.propertyRow(label, widget);
    }

    private AssetField asset(String id, GameAssets.Kind kind, String name, Consumer<String> change) {
        return new AssetField(context, id, kind, name, "Choose asset", change);
    }

    private void components(String labels, String defaults, String text) {
        String[] fields = defaults.split(" ");
        if (!text.isEmpty() && !text.equals("none")) {
            String[] actual = text.split("\\s+");
            System.arraycopy(actual, 0, fields, 0, Math.min(actual.length, fields.length));
        }
        controls(labels, fields, () -> value.text(String.join(" ", fields)));
    }

    private void controls(String labels, String[] values, Runnable sync) {
        String[] names = labels.split(" ");
        for (int i = 0; i < names.length; i++) {
            int index = i;
            String id = "pack.field." + names[i];
            Consumer<String> change = text -> {
                values[index] = text.trim();
                sync.run();
            };
            var choices = switch (names[i]) {
                case "Axis" -> List.of("horizontal", "vertical");
                case "Fit" -> Arrays.stream(ImageFit.values()).map(Enum::name).toList();
                case "Visible", "Uniforms", "Blend" -> List.of("true", "false");
                case "Type" -> List.of("number", "boolean", "vector", "color", "texture", "int", "float", "vec2", "vec3", "vec4", "mat4");
                default -> List.<String>of();
            };
            if (!choices.isEmpty()) {
                details.addChild(row(names[i], choice(id, choices, values[i], change)));
                continue;
            }
            var field = field(id, values[i]);
            field.onTextChanged(e -> change.accept(field.text()));
            if (values[i].startsWith("#")) {
                details.addChild(row(names[i], line(field, new ColorSwatch(id + ".pick", field, null).widget())));
            } else details.addChild(row(names[i], field));
            if (names[i].equals("Texture") || names[i].equals("Value") && values[1].equals("texture")) {
                details.addChild(asset("pack.layer.asset", GameAssets.Kind.TEXTURE, values[i].split("\\s+")[0], field::text));
            }
        }
    }

    private void list(String text, boolean layers) {
        var entries = new ArrayList<String>();
        if (!text.isBlank() && !text.equals("none")) entries.addAll(List.of(text.split(layers ? "\\|" : ", ")));
        showItem(entries, layers, 0);
    }

    private void showItem(List<String> items, boolean layers, int index) {
        details.clearChildren();
        String separator = layers ? "|" : ", ";
        Runnable sync = () -> value.text(items.isEmpty() ? "none" : String.join(separator, items));
        var add = primary("pack.item.add", EditorIcons.PLUS, layers ? "Add layer" : "Add input", () -> {
            items.add(layers ? ",16,16,STRETCH,0,0,1,1,0,0,0,0,#FFFFFFFF,0,0,0,0,true"
                    : "Param" + (items.size() + 1) + " number 0");
            sync.run();
            showItem(items, layers, items.size() - 1);
        });
        if (items.isEmpty()) {
            details.addChild(add);
        } else {
            var labels = new ArrayList<String>();
            for (int i = 1; i <= items.size(); i++) labels.add((layers ? "Layer " : "Input ") + i);
            var pick = choice("pack.item", labels, labels.get(index), name -> showItem(items, layers, labels.indexOf(name)));
            details.addChild(line(pick, add, button("pack.item.remove", "Remove", () -> {
                items.remove(index);
                sync.run();
                showItem(items, layers, Math.max(0, index - 1));
            })));
            String entry = items.get(index);
            if (layers && entry.split(",", -1).length == 17) entry += ",true";
            String[] fields = layers ? entry.split(",", -1) : entry.split("\\s+", 3);
            controls(layers ? "Texture Width Height Fit U V UVWidth UVHeight Left Top Right Bottom Tint SliceL SliceT SliceR SliceB Visible"
                    : "Name Type Value", fields, () -> {
                items.set(index, String.join(layers ? "," : " ", fields));
                sync.run();
            });
        }
        details.applyQueuedMutations();
        EditorStyles.apply(details);
    }
}
