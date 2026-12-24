package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.edit.NodePath;
import dev.sixik.unigui.xaml.format.Baml;
import dev.sixik.unigui.xaml.load.ButtonTemplate;
import dev.sixik.unigui.xaml.load.ControlTemplate;
import dev.sixik.unigui.xaml.load.SliderTemplate;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.TypeInfo;
import dev.sixik.unigui.xaml.schema.ValueKind;
import java.util.ArrayList;
import java.util.List;

import static dev.sixik.unigui.editor.ui.StyleFields.*;

/** Изолированный редактор шаблона. Ошибочная ветвь остаётся в черновике до исправления или отмены. */
final class TemplatePanel {
    private static final String NUMBERED = """
            <ControlTemplate Target="Slider">
              <StackPanel>
                <Box Part="Track" height="8" radius="4" background="#334560"/>
                <Box Part="Fill" height="8" radius="4" background="#33D5BC"/>
                <Box Part="Thumb" width="42" height="26" radius="8" background="#DCFFF8">
                  <Label text="{TemplateBinding value}" fontSize="13" color="#0D4940"
                         horizontalAlignment="center" verticalAlignment="center"/>
                </Box>
              </StackPanel>
            </ControlTemplate>""";
    private static final String COMPACT = """
            <ControlTemplate Target="Slider">
              <StackPanel>
                <Box Part="Track" height="14" radius="2" background="#402E42"/>
                <Box Part="Fill" height="14" radius="2" background="#F7634B"/>
                <Box Part="Thumb" width="10" height="28" radius="2" background="#FFE6B1"/>
              </StackPanel>
            </ControlTemplate>""";

    private static final String FILLED = """
            <ControlTemplate Target="Button">
              <StackPanel>
                <Box Part="Background" radius="8" background="{TemplateBinding background}"/>
                <Label Part="Label" text="{TemplateBinding text}" color="{TemplateBinding textColor}"
                       horizontalAlignment="center" verticalAlignment="center"/>
              </StackPanel>
            </ControlTemplate>""";
    private static final String OUTLINE = """
            <ControlTemplate Target="Button">
              <StackPanel>
                <Box Part="Background" radius="4" borderWidth="2" border="{TemplateBinding textColor}"/>
                <Label Part="Label" text="{TemplateBinding text}" color="{TemplateBinding textColor}"
                       horizontalAlignment="center" verticalAlignment="center"/>
              </StackPanel>
            </ControlTemplate>""";

    private final StylePackDocument document;
    private final Runnable rebuild;
    private final Runnable preview;
    private final Schema schema = Xaml.defaultSchema();
    private String owner = "Slider";
    private List<String> types;
    private TemplateTree tree;
    private NodePath selected = TemplateTree.ROOT;
    private String property = "";
    private String category = "";
    private String problem = "";
    private String slot = "";
    private String nextType = "Label";
    private boolean binary;

    TemplatePanel(StylePackDocument document, Runnable rebuild, Runnable preview, String selectedType) {
        if (selectedType.equals("Button") || !selectedType.equals("Slider")
                && document.pack().buttonTemplate() != null && document.pack().sliderTemplate() == null) owner = "Button";
        this.document = document;
        this.rebuild = rebuild;
        this.preview = preview;
        configureTypes();
        restore();
    }

    String owner() { return owner; }

    private boolean buttonTarget() { return owner.equals("Button"); }

    private ControlTemplate current() {
        return buttonTarget() ? document.pack().buttonTemplate() : document.pack().sliderTemplate();
    }

    private void configureTypes() {
        types = schema.types().stream().filter(t -> ControlTemplate.allowsChild(owner, t.javaType())
                        && t.name().prefix().isEmpty())
                .map(t -> t.name().local()).sorted().toList();
        if (!types.contains(nextType)) nextType = "Label";
    }

    void restore() {
        var template = current();
        tree = template == null ? null : new TemplateTree(template.declaration());
        if (tree == null || tree.items.stream().noneMatch(i -> i.path().equals(selected))) selected = TemplateTree.ROOT;
        problem = "";
    }

    boolean binary() { return binary; }

    StylePack previewPack() {
        if (!binary) return document.pack();
        return StylePack.from(Baml.decompile(Baml.compile(document.xml())));
    }

    private void choose(NodePath path) {
        selected = path;
        property = "";
        category = "";
        slot = "";
        rebuild.run();
    }

    private void preset(String xml) {
        selected = NodePath.of(0, buttonTarget() ? 0 : 2);
        property = xml.equals(OUTLINE) ? "border" : "background";
        category = "";
        tree = TemplateTree.read(xml);
        commit();
    }

    private void change(Runnable operation) {
        try {
            operation.run();
            commit();
        } catch (IllegalArgumentException invalid) {
            problem = invalid.getMessage();
            rebuild.run();
        }
    }

    private void commit() {
        tree = tree.located();
        try {
            if (buttonTarget()) ButtonTemplate.compile(tree.declaration(), document.pack().resources());
            else SliderTemplate.compile(tree.declaration(), document.pack().resources());
        } catch (XamlLoadException invalid) {
            var error = invalid.diagnostics().get(0);
            var item = tree.at(error.location());
            if (item != null) {
                selected = item.path();
                property = item.node().properties().stream().filter(p -> p.location().equals(error.location()))
                        .map(p -> p.name().local()).findFirst().orElse("");
            }
            problem = error.message();
            rebuild.run();
            return;
        }
        problem = "";
        var previous = document.pack();
        document.template(owner, tree.declaration());
        if (previous == document.pack()) rebuild.run();
    }

    void build(VBox body) {
        section(body, "Control template");
        body.addChild(row("Control", choice("template.target", List.of("Slider", "Button"), owner, name -> {
            if (owner.equals(name)) return;
            owner = name;
            configureTypes();
            restore();
            choose(TemplateTree.ROOT);
            preview.run();
        })));
        var format = choice("template.format", List.of("XAML", "BAML"), binary ? "BAML" : "XAML", name -> {
            binary = name.equals("BAML");
            preview.run();
        });
        body.addChild(row("File format", format));
        body.addChild(hint("Both Canvas examples use this template and refresh as you edit it."));
        body.addChild(line(buttonTarget() ? button("template.filled", "Filled", () -> preset(FILLED))
                        : button("template.numbered", "Numbered", () -> preset(NUMBERED)),
                buttonTarget() ? button("template.outline", "Outline", () -> preset(OUTLINE))
                        : button("template.compact", "Compact", () -> preset(COMPACT)),
                button("template.reset", "Default", () -> {
                    if (current() != null) document.template(owner, null);
                    else { restore(); rebuild.run(); }
                })));
        if (tree == null) {
            body.addChild(hint("Choose a preset above. The two samples on Canvas let you test the same template with different values."));
            return;
        }
        if (!problem.isEmpty()) {
            var error = EditorStyles.caption("Draft · " + problem).wrap(true);
            error.id("template.problem");
            error.color(EditorStyles.ERROR_RED);
            body.addChild(error);
            body.addChild(button("template.discard", "Discard draft", () -> { restore(); rebuild.run(); }));
        }
        section(body, "Visual tree");
        body.addChild(hint("Choose a layer to edit its properties or move it in the draw order."));
        int index = 0;
        for (var item : tree.items) {
            var icon = item.path().equals(TemplateTree.ROOT) ? EditorIcons.HIERARCHY
                    : item.node().property("Part").isPresent() ? EditorIcons.CUBE : EditorIcons.CHEVRON_RIGHT;
            var button = new ToolButton(icon, item.title(), ToolButton.Variant.GHOST)
                    .alignStart().active(selected.equals(item.path()));
            button.layout(style -> style.height(24).flexShrink(0));
            button.id("template.node." + index++);
            button.layout(s -> s.margin((item.path().steps().size() - 1) * 14, 0, 0, 0).flexShrink(0));
            button.onClick(event -> choose(item.path()));
            body.addChild(button);
        }
        UiNode node = tree.node(selected);
        var type = schema.type(node.type()).orElseThrow();
        if (selected.parent().equals(TemplateTree.ROOT)) {
            var parts = new ArrayList<>(buttonTarget() ? ButtonTemplate.PARTS : SliderTemplate.PARTS);
            parts.add("Decoration");
            body.addChild(row("Part", choice("template.part", parts,
                    node.attributeText("Part", "Decoration"), name -> change(() -> tree.assign(selected, name)))));
            body.addChild(hint("Parts label major visual layers. Decoration leaves a layer available without giving it a special role."));
        }
        section(body, type.name().local() + " properties");
        attributes(body, type, node);
        content(body, type, node);
    }

    private void attributes(VBox body, TypeInfo<?> type, UiNode node) {
        List<PropertyInfo<?, ?>> members = new ArrayList<>();
        for (var member : type.properties()) if (!member.action()) members.add(member);
        if (members.isEmpty()) return;
        var categories = new ArrayList<String>();
        categories.add("Assigned");
        members.stream().map(PropertyInfo::category).distinct().sorted().forEach(categories::add);
        var assigned = members.stream().filter(p -> node.property(p.name()).isPresent()).toList();
        if (assigned.isEmpty()) categories.remove("Assigned");
        var info = members.stream().filter(p -> p.name().equals(property)).findFirst()
                .orElseGet(() -> assigned.stream().filter(p -> node.attributeText(p.name(), "").startsWith("{TemplateBinding "))
                        .findFirst().orElse(assigned.isEmpty() ? members.get(0) : assigned.get(0)));
        property = info.name();
        String group = category.isEmpty() || !categories.contains(category)
                ? assigned.contains(info) ? "Assigned" : info.category() : category;
        if (!(group.equals("Assigned") ? assigned.contains(info) : group.equals(info.category()))) group = info.category();
        body.addChild(row("Group", choice("template.category", categories, group, name -> {
            category = name;
            property = name.equals("Assigned") ? assigned.get(0).name()
                    : members.stream().filter(p -> p.category().equals(name)).findFirst().orElseThrow().name();
            rebuild.run();
        })));
        final String current = group;
        var names = (group.equals("Assigned") ? assigned.stream() : members.stream().filter(p -> p.category().equals(current)))
                .map(PropertyInfo::name).sorted().toList();
        body.addChild(row("Property", choice("template.property", names, property, name -> {
            category = current;
            property = name;
            rebuild.run();
        })));
        String text = node.attributeText(property, "");
        var field = field("template.value", text).placeholder(info.defaultValue());
        var paths = buttonTarget() ? ButtonTemplate.bindingProperties(info.valueType())
                : SliderTemplate.bindingProperties(info.valueType());
        if (!paths.isEmpty()) {
            var options = new ArrayList<>(paths);
            options.add(0, "Literal");
            String binding = paths.stream().filter(p -> text.equals("{TemplateBinding " + p + "}")).findFirst().orElse("Literal");
            body.addChild(row("Bind to", choice("template.binding", options, binding, name ->
                    field.text(name.equals("Literal") ? "" : "{TemplateBinding " + name + "}"))));
            body.addChild(hint("TemplateBinding updates this value when the control changes."));
        }
        body.addChild(info.kind() == ValueKind.COLOR
                ? line(field, new ColorSwatch("template.pick", field, null).widget()) : field);
        body.addChild(line(primary("template.apply", EditorIcons.CHECK, "Apply change", () -> change(() -> tree.set(selected, property, field.text()))),
                button("template.clear", "Clear", () -> change(() -> tree.set(selected, property, null)))));
    }

    private void content(VBox body, TypeInfo<?> type, UiNode node) {
        var slots = TemplateTree.slots(type);
        body.addChild(EditorStyles.sectionLabel(slots.isEmpty() ? "Leaf" : "Content"));
        if (!slots.isEmpty()) {
            if (!slots.contains(slot)) slot = slots.get(0);
            body.addChild(row("Slot", choice("template.slot", slots, slot, name -> {
                slot = name;
                rebuild.run();
            })));
        }
        if (selected.equals(TemplateTree.ROOT) && slots.isEmpty()) return;
        var picker = choice("template.type", types, nextType, name -> nextType = name);
        body.addChild(row("Widget", picker));
        if (!slots.isEmpty()) {
            boolean full = type.slot(slot).map(s -> s.single() && node.properties().stream()
                    .anyMatch(p -> p.name().local().equals(slot))).orElse(false);
            var add = button("template.add", full ? "Slot occupied" : "Add child", () -> change(() -> {
                selected = tree.add(selected, slot, schema.type(nextType).orElseThrow());
                property = "";
                category = "";
            }));
            add.enabled(!full);
            body.addChild(add);
        }
        if (selected.equals(TemplateTree.ROOT)) return;
        var up = button("template.up", "Move up", () -> change(() -> selected = tree.move(selected, -1)));
        var down = button("template.down", "Move down", () -> change(() -> selected = tree.move(selected, 1)));
        up.enabled(tree.canMove(selected, -1));
        down.enabled(tree.canMove(selected, 1));
        body.addChild(line(up, down));
        body.addChild(line(button("template.replace", "Replace branch", () -> change(() ->
                tree.replace(selected, schema.type(nextType).orElseThrow()))),
                button("template.remove", "Remove", () -> change(() -> {
                    tree.remove(selected);
                    selected = selected.parent();
                }))));
    }
}
