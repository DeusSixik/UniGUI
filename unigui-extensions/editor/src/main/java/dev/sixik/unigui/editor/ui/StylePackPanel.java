package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.text.FontTarget;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.IndexedParts;
import dev.sixik.unigui.widgets.containers.CompositeControl;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;

import java.util.*;
import java.util.function.Supplier;

import static dev.sixik.unigui.editor.ui.StylePackDocument.KEYS;
import static dev.sixik.unigui.editor.ui.StyleFields.*;

/** Панель правил пакета. Стили из словаря документа остаются отдельным режимом. */
final class StylePackPanel {
    record Selected(StylePack pack, String owner, boolean binary) {
        boolean template() { return owner != null; }
    }
    private enum Page { RULES, VARIABLES, TEMPLATES }
    private Page page = Page.RULES;
    private boolean fileForm;
    private enum RuleMode { BROWSE, NEW, EDIT, COPY, TEXT }
    private RuleMode ruleMode = RuleMode.BROWSE;
    private final Label selectionInfo = hint("");
    private final Label previewInfo = hint("");
    private final Label priorityHint = hint("");
    private ToolButton selectionRule;
    private String matchingRule;
    private ToolButton selectedAction;
    private TemplatePanel template;

    private static final String LOCAL = "Document styles";
    private static final String WHOLE = "Widget";
    private final EditorContext context;
    private final Project project;
    private final Supplier<EditorSession> session;
    private final Runnable rebuild;
    private final Runnable scrollToTop;
    private final Map<String, StylePackDocument> documents = new HashMap<>();
    private final Label message = EditorStyles.caption("").wrap(true);
    private StylePackDocument document;
    private String rule = "";
    private String partName = WHOLE;
    private String category = "Background";
    private String property = StyleKeys.BACKGROUND_COLOR.id();
    private WidgetState state = WidgetState.NORMAL;
    private String variable = "";
    private boolean writing;
    private StylePart.Preview forced;
    private IndexedParts.Preview indexed;
    private EventSubscription subscription;
    private boolean addingVariable;
    private boolean active;

    StylePackPanel(EditorContext context, Supplier<EditorSession> session, Runnable rebuild, Runnable scrollToTop) {
        this.context = context;
        this.session = session;
        this.rebuild = rebuild;
        this.scrollToTop = scrollToTop;
        message.id("pack.message");
        message.color(EditorStyles.ERROR_RED);
        selectionInfo.id("pack.selection");
        previewInfo.id("pack.preview");
        priorityHint.id("pack.priority");
        priorityHint.color(EditorStyles.WARNING_YELLOW);
        project = context.service(Project.class).orElseGet(() -> Project.create(new PackManifest("scratch", "1", "Styles", "")));
        project.onChanged(this::externalChange);
        context.provide(StylePackPanel.class, this);
        active = context.service(DocumentModes.class).map(DocumentModes::current).orElse(null) == DocumentModes.Mode.STYLES;
        context.events().on(DocumentModes.Changed.class, e -> {
            active = e.mode() == DocumentModes.Mode.STYLES;
            if (template != null) preview();
            context.commandTarget(active ? document : null);
            previewState();
        });
    }

    StylePack selected() {
        return document == null ? null : document.pack();
    }

    private void externalChange() {
        if (writing || document != null && document.writing()) return;
        documents.values().removeIf(d -> !d.current());
        if (document != null && !document.current()) {
            String path = document.path();
            run(() -> select(project.has(path) ? path : LOCAL));
        } else rebuild.run();
    }

    private void run(Runnable operation) {
        message.text("");
        message.color(EditorStyles.ERROR_RED);
        writing = true;
        try {
            operation.run();
        } catch (RuntimeException failed) {
            message.text(Objects.toString(failed.getMessage(), "Cannot edit this style pack"));
        } finally {
            writing = false;
        }
    }

    private String screenPath() {
        return context.document().filter(ProjectDocument.class::isInstance).map(ProjectDocument.class::cast)
                .map(ProjectDocument::path).filter(path -> path.startsWith("screens/"))
                .map(Project::screenStylePath).orElse(null);
    }

    void bindScreen() {
        String path = screenPath();
        if (path != null && project.has(path)) open(path);
        else if (document != null && document.path().startsWith("styles/screens/")) open(LOCAL);
    }

    private void screenStyle(VBox body) {
        String path = screenPath();
        if (path == null) return;
        if (path.equals(document.path())) {
            body.addChild(hint("Applied to this screen"));
            return;
        }
        boolean exists = project.has(path);
        body.addChild(line(EditorStyles.caption("Preview only"), button("pack.screen", exists ? "Open screen styles" : "Copy to this screen",
                () -> run(() -> {
                    if (!project.has(path)) project.addResource(path, document.xml().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    select(path);
                }))));
    }

    void open(String path) {
        run(() -> select(path));
        if (!(document == null ? LOCAL : document.path()).equals(path)) rebuild.run();
    }

    private void select(String path) {
        var next = path.equals(LOCAL) ? null : documents.computeIfAbsent(path, key ->
                new StylePackDocument(project, key, context.service(ContentBrowser.class).orElse(null)));
        if (subscription != null) subscription.unsubscribe();
        document = next;
        scrollToTop.run();
        template = null;
        page = Page.RULES;
        fileForm = false;
        ruleMode = RuleMode.BROWSE;
        if (active) context.commandTarget(document);
        subscription = document == null ? null : document.onChanged(this::changed);
        rule = "";
        partName = WHOLE;
        state = WidgetState.NORMAL;
        addingVariable = false;
        changed();
    }

    private void changed() {
        addingVariable = false;
        release();
        if (template != null) template.restore();
        preview();
        context.document().ifPresent(d -> context.events().post(new EditorContext.DocumentEdited(d)));
        rebuild.run();
    }

    Selected selection() {
        return active && template != null ? new Selected(template.previewPack(), template.owner(), template.binary())
                : new Selected(selected(), null, false);
    }

    private void preview() {
        context.events().post(selection());
    }

    private void release() {
        if (forced != null) forced.previewStyleState(null);
        forced = null;
        if (indexed != null) indexed.clearPartPreview();
        indexed = null;
    }

    private void previewState() {
        release();
        var owner = session.get();
        if (page != Page.RULES || ruleMode != RuleMode.BROWSE || !active || owner == null || document == null) return;
        priorityHint.visibility(Visibility.COLLAPSED);
        if (selectionRule != null) selectionRule.visibility(Visibility.COLLAPSED);
        var node = owner.selected().orElse(null);
        var style = selected().styles().get(rule);
        if (style == null) return;
        previewInfo.text("Select a matching widget on Canvas to preview this state.");
        if (node == null) return;
        Widget widget = owner.previewWidget(node);
        if (widget == null) return;
        String type = node.type().local();
        var matches = selected().matchingDefinitions(type, widget.styleId(), widget.styleClasses());
        matchingRule = matches.isEmpty() ? null : matches.get(matches.size() - 1).id();
        if (selectionRule != null && StylePackDocument.textStyle(style)) {
            if (widget instanceof FontTarget && StylePackDocument.textChoice(selected(), node) != null) {
                selectionRule.text(matches.contains(style) ? "Applied" : "Apply to " + type);
                selectionRule.enabled(!matches.contains(style));
                selectionRule.visibility(Visibility.VISIBLE);
            }
        } else if (selectionRule != null && !rule.equals(matchingRule)) {
            selectionRule.text((matchingRule == null ? "New rule for " : "Edit ") + type);
            selectionRule.visibility(Visibility.VISIBLE);
        }
        if (!matches.contains(style) || !style.selector().target().isEmpty()
                && !style.selector().target().equals(type)) return;
        var part = KEYS.parts(style.selector().target()).stream().filter(p -> p.name().equals(partName)).findFirst().orElse(null);
        if (part == null && widget instanceof FontTarget) {
            String attribute = switch (property) {
                case StyleIds.Key.TEXT_FONT -> "font";
                case StyleIds.Key.TEXT_SIZE -> "fontSize";
                case StyleIds.Key.TEXT_COLOR -> node.property("color").isPresent() ? "color" : "textColor";
                default -> "";
            };
            if (!attribute.isEmpty() && node.property(attribute).isPresent()) {
                priorityHint.text("Clear " + attribute + " in Inspector to see this rule.");
                priorityHint.visibility(Visibility.VISIBLE);
            }
        }
        if (part != null && widget instanceof WidgetBase base) {
            for (var field : part.properties()) {
                if (!field.name().equals(property)) continue;
                var sources = base.explainStyle(field.key(), state);
                if (!sources.isEmpty() && sources.get(0).layer().equals("Instance")) {
                    priorityHint.text("The selected widget sets " + field.attributeFor(state)
                            + ". Clear it in Inspector to see the rule.");
                    priorityHint.visibility(Visibility.VISIBLE);
                }
            }
        }
        if (state == WidgetState.NORMAL) return;
        previewInfo.text("This widget cannot preview the selected state.");
        if (part != null && widget instanceof IndexedParts parts) {
            if (parts.partCount(part) == 0) return;
            if (parts instanceof IndexedParts.Preview view) {
                if (part == StylePart.GRAPH_PORT && view.partColumns(part, 0) == 0) return;
                indexed = view;
                view.previewPart(part, 0, 0, state);
                previewInfo.text("Previewing the first visible item on Canvas.");
                return;
            }
            if (parts instanceof CompositeControl<?> composite) widget = composite.partWidget(part, 0);
        }
        if (widget instanceof StylePart.Preview preview) {
            if (part == null && !supportsPreview(type, widget, state)) return;
            forced = preview;
            preview.previewStyleState(state);
            String id = node.attributeText("id", "");
            previewInfo.text("Previewing " + stateLabel(state) + " on " + node.type().local() + (id.isBlank() ? "" : " #" + id));
        }
    }

    private static boolean supportsPreview(String type, Widget widget, WidgetState state) {
        if (widget instanceof dev.sixik.unigui.widgets.display.TextWidget
                || widget instanceof dev.sixik.unigui.widgets.interaction.EditableText<?>) {
            return StylePart.INTERACTION_STATES.contains(state) && !state.contains(WidgetState.PRESSED);
        }
        return KEYS.parts(type).stream().anyMatch(p -> p.states().contains(state));
    }

    private void showPage(Page next) {
        if (page == next) {
            scrollToTop.run();
            return;
        }
        release();
        boolean switchPreview = page == Page.TEMPLATES || next == Page.TEMPLATES;
        page = next;
        scrollToTop.run();
        template = page == Page.TEMPLATES ? new TemplatePanel(document, rebuild, this::preview, selectedType()) : null;
        addingVariable = false;
        ruleMode = RuleMode.BROWSE;
        message.text("");
        if (switchPreview) preview();
        rebuild.run();
    }

    /** Возвращает true, если вместо локального словаря показан пакет. */
    boolean build(VBox toolbar, VBox body) {
        selectedAction = null;
        selectionRule = null;
        var paths = new ArrayList<>(StylePackDocument.files(project));
        paths.add(0, LOCAL);
        var source = choice("pack.source", paths, document == null ? LOCAL : document.path(), this::open);
        toolbar.addChild(row("Editing", source));
        toolbar.addChild(message);
        if (document == null) {
            release();
            if (screenPath() != null) {
                section(body, "Screen styles");
                selectedAction = primary("pack.quick", EditorIcons.STYLE, "", () -> run(this::quickStart));
                body.addChild(selectionInfo);
                body.addChild(selectedAction);
                selectionChanged();
            }
            section(body, "Shared style pack");
            body.addChild(hint("Create a reusable file or paste a StylePack from the clipboard."));
            fileActions(body);
            return false;
        }
        var undo = icon("pack.undo", EditorIcons.UNDO, "Undo change", () -> run(document::undo));
        var redo = icon("pack.redo", EditorIcons.REDO, "Redo change", () -> run(document::redo));
        undo.enabled(document.canUndo());
        redo.enabled(document.canRedo());
        var files = icon("pack.files", EditorIcons.PLUS, "Create or import a pack", () -> {
            fileForm = !fileForm;
            rebuild.run();
        }).active(fileForm);
        toolbar.addChild(line(undo, redo, files,
                EditorStyles.caption(document.canSave() ? (document.dirty() ? "Unsaved · Ctrl+S" : "Saved") : "In memory · Copy to keep"),
                button("pack.export", "Copy XML", () -> run(() -> {
                    toolbar.uiContext().clipboard().setText(document.xml());
                    message.color(EditorStyles.INFO_BLUE);
                    message.text("Copied " + document.path());
                }))));
        if (fileForm) fileActions(toolbar);
        screenStyle(toolbar);
        toolbar.addChild(EditorStyles.separatorLine());
        toolbar.addChild(line(tab("pack.rules", EditorIcons.STYLE, "Rules", page == Page.RULES, () -> showPage(Page.RULES)),
                tab("pack.variables", EditorIcons.PALETTE, "Variables", page == Page.VARIABLES, () -> showPage(Page.VARIABLES)),
                tab("pack.template", EditorIcons.CUBE, "Templates", page == Page.TEMPLATES, () -> showPage(Page.TEMPLATES))));
        switch (page) {
            case RULES -> rules(body);
            case VARIABLES -> variables(body);
            case TEMPLATES -> template.build(body);
        }
        previewState();
        return true;
    }

    private void fileActions(VBox body) {
        var name = field("pack.name", "").placeholder("Pack name");
        body.addChild(line(name, button("pack.new", "New pack", () -> run(() ->
                select(StylePackDocument.create(project, name.text().trim(), null)))),
                button("pack.import", "Paste XML", () -> run(() -> {
                    String xml = body.uiContext().clipboard().getText();
                    if (xml == null || xml.isBlank()) throw new IllegalArgumentException("Clipboard is empty");
                    String file = name.text().isBlank() ? StylePack.from(xml).id() : name.text().trim();
                    select(StylePackDocument.create(project, file, xml));
                }))));
    }

    private String selectedType() {
        var owner = session.get();
        return owner == null ? "" : owner.selected().filter(n -> owner.schema().type(n.type()).isPresent())
                .map(n -> n.type().local()).orElse("");
    }

    void selectionChanged() {
        if (selectedAction != null) {
            String type = selectedType();
            if (document == null) {
                var path = screenPath();
                if (path == null) return;
                boolean exists = project.has(path);
                selectedAction.text(exists ? "Open screen styles" : type.isEmpty() ? "Create screen styles" : "Style " + type);
                selectionInfo.text(exists ? "This screen already has a style pack."
                        : type.isEmpty() ? "Pick a widget on Canvas to start with its type, or create an empty pack."
                        : "Create a rule for every " + type + " on this screen.");
            } else {
                selectedAction.visibility(type.isEmpty() ? Visibility.COLLAPSED : Visibility.VISIBLE);
                selectedAction.text("Use " + type);
            }
        }
        previewState();
    }

    private void quickStart() {
        String path = screenPath();
        if (path == null) return;
        String type = selectedType();
        if (!project.has(path)) {
            var pack = StylePack.create("screen");
            if (!type.isEmpty()) pack.put(StyleDefinition.of(type, new MutableStyle()).target(type));
            project.addResource(path, StylePackXml.toXmlString(pack).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        select(path);
    }

    private void variables(VBox body) {
        var declarations = selected().resources().declarations();
        section(body, "Shared values", button("pack.variable.new",
                addingVariable ? "Cancel" : "New variable", () -> {
                    addingVariable = !addingVariable;
                    rebuild.run();
                }));
        body.addChild(hint("Change a value once for every property that uses it."));
        if (addingVariable) {
            var type = choice("pack.variable.type", List.of("Color", "Size", "Resource"), "Color", ignored -> {});
            var name = field("pack.variable.name", "").placeholder("key");
            var initial = field("pack.variable.initial", "").placeholder("initial value");
            body.addChild(row("Type", type));
            body.addChild(row("Name", name));
            body.addChild(line(initial, primary("pack.variable.add", EditorIcons.PLUS, "Create", () -> run(() -> {
                variable = name.text().trim();
                document.addVariable(variable, type.selectedItem(), initial.text());
            }))));
            return;
        }
        if (declarations.isEmpty()) return;
        if (!declarations.containsKey(variable)) variable = declarations.keySet().iterator().next();
        var declaration = declarations.get(variable);
        body.addChild(row("Variable", choice("pack.variable", List.copyOf(declarations.keySet()), variable, key -> {
            variable = key;
            rebuild.run();
        })));
        TextField text = field("pack.variable.value", declaration.text());
        var apply = primary("pack.variable.apply", EditorIcons.CHECK, "Apply",
                () -> run(() -> document.variable(variable, text.text())));
        body.addChild(hint("Use {StaticResource " + variable + "} in a rule or template."));
        body.addChild(declaration.type().equals("Color")
                ? line(text, new ColorSwatch("pack.variable.pick", text, null).widget(), apply) : line(text, apply));
    }

    private void selectRule(String id) {
        rule = id;
        state = WidgetState.NORMAL;
        partName = WHOLE;
        category = "Background";
        property = StyleKeys.BACKGROUND_COLOR.id();
        var current = selected().styles().get(id);
        if (current == null) return;
        String target = current.selector().target();
        var parts = KEYS.parts(target);
        if (StylePackDocument.textStyle(current)) {
            category = "Text";
            property = StyleKeys.TEXT_FONT.id();
        } else if (!parts.isEmpty()) {
            partName = target.equals("Slider") ? "Thumb" : parts.iterator().next().name();
            property = "color";
        } else if (target.equals("Label")) {
            category = KEYS.descriptor(StyleKeys.TEXT_COLOR).orElseThrow().category();
            property = StyleKeys.TEXT_COLOR.id();
        }
    }

    private void ruleMode(RuleMode mode) {
        ruleMode = mode;
        scrollToTop.run();
        message.text("");
        release();
        rebuild.run();
    }

    private void rules(VBox body) {
        var styles = selected().styles();
        if (!styles.containsKey(rule)) {
            var owner = session.get();
            var widget = owner == null ? null : owner.selected().map(owner::previewWidget).orElse(null);
            String id = widget == null ? "" : selected().styleDefinitionFor(selectedType(), widget.styleId(), widget.styleClasses())
                    .map(StyleDefinition::id).orElse("");
            selectRule(id.isEmpty() ? styles.keySet().stream().findFirst().orElse("") : id);
        }
        var current = styles.get(rule);
        if (ruleMode == RuleMode.TEXT) {
            textForm(body);
            return;
        }
        if (current == null || ruleMode != RuleMode.BROWSE) {
            var mode = current == null ? RuleMode.NEW : ruleMode;
            if (current == null) section(body, "Create your first rule");
            else {
                String title = switch (mode) {
                    case COPY -> "Duplicate " + rule;
                    case EDIT -> "Edit " + rule;
                    default -> "New rule";
                };
                section(body, title, button("pack.rule.cancel", "Cancel", () -> ruleMode(RuleMode.BROWSE)));
            }
            if (mode != RuleMode.COPY || !StylePackDocument.textStyle(current))
                body.addChild(hint("Choose a widget type. Add a class to style only widgets with that class."));
            ruleForm(body, mode == RuleMode.NEW ? null : current);
            if (mode == RuleMode.NEW) body.addChild(textStyleButton());
            return;
        }
        section(body, "Style rule",
                icon("pack.rule.edit", EditorIcons.RENAME, "Edit widget type and class", () -> ruleMode(RuleMode.EDIT)),
                button("pack.rule.duplicate", "Duplicate", () -> ruleMode(RuleMode.COPY)),
                button("pack.rule.create", "New rule", () -> ruleMode(RuleMode.NEW)));
        body.addChild(line(choice("pack.rule", List.copyOf(styles.keySet()), rule, id -> {
            selectRule(id);
            rebuild.run();
        }), textStyleButton()));
        var selector = current.selector();
        String applies = selector.target().isBlank() ? "All widget types" : selector.target();
        if (!selector.styleClass().isEmpty()) applies += "  ·  class " + selector.styleClass();
        if (!selector.widgetId().isEmpty()) applies += "  ·  style " + selector.widgetId();
        selectionRule = button("pack.rule.selection", "", () -> {
            if (StylePackDocument.textStyle(current)) {
                var owner = session.get();
                if (owner == null) return;
                owner.selected().ifPresent(node -> {
                    var choice = StylePackDocument.textChoice(selected(), node);
                    if (choice != null) choice.apply(owner, node, current.id());
                });
            } else if (matchingRule == null) ruleMode(RuleMode.NEW);
            else {
                selectRule(matchingRule);
                rebuild.run();
            }
        });
        selectionRule.visibility(Visibility.COLLAPSED);
        if (StylePackDocument.textStyle(current)) {
            body.addChild(line(EditorStyles.caption("Inspector → Typography → Text style"), selectionRule));
        } else body.addChild(line(EditorStyles.caption("Applies to " + applies), selectionRule));
        properties(body, current);
    }

    private ToolButton textStyleButton() {
        return button("pack.text.new", "+ Text style", () -> ruleMode(RuleMode.TEXT));
    }

    private void textForm(VBox body) {
        section(body, "New text style", button("pack.rule.cancel", "Cancel", () -> ruleMode(RuleMode.BROWSE)));
        body.addChild(hint("Share typography between labels, buttons and input fields. Blank settings inherit from the widget."));
        var name = field("pack.text.name", "").placeholder("e.g. Title");
        var sample = new Label("Aa Яя 0123");
        sample.id("pack.text.sample");
        sample.themeEnabled(false);
        sample.fontSize(16);
        sample.background(EditorStyles.BG_INPUT);
        sample.layout(s -> s.widthPercent(100).padding(8).flexShrink(0));
        var font = fontPicker(context, "", "Inherit", id -> run(() -> {
            var face = id.isEmpty() ? null : project.font(id);
            sample.fontFace(face == null && !id.isEmpty() ? dev.sixik.unigui.api.text.Fonts.global().find(id) : face);
        }));
        var size = field("pack.text.size", "").placeholder("Inherit");
        var color = field("pack.text.color", "").placeholder("Inherit");
        var swatch = new ColorSwatch("pack.text.pick", color, "#FFFFFF");
        size.onTextChanged(event -> {
            try {
                float pixels = size.text().isBlank() ? 16 : Float.parseFloat(size.text().trim());
                if (Float.isFinite(pixels) && pixels >= 1) sample.fontSize(Math.min(64, pixels));
            } catch (NumberFormatException incomplete) {
                // Оставляем последний образец, пока пользователь дописывает число.
            }
        });
        color.onTextChanged(event -> {
            try {
                sample.color(dev.sixik.unigui.api.math.MutableColor.fromHex(color.text().isBlank() ? "#FFFFFF" : color.text().trim()));
            } catch (IllegalArgumentException incomplete) {
                // Полная проверка цвета выполняется при сохранении.
            }
        });
        body.addChild(row("Name", name));
        body.addChild(row("Font", font));
        body.addChild(row("Size", size));
        body.addChild(row("Color", line(color, swatch.widget())));
        body.addChild(sample);
        body.addChild(primary("pack.text.add", EditorIcons.PLUS, "Create text style", () -> {
            String id = name.text().trim();
            writeRule(id, () -> {
                checkTextName(id);
                document.addTextStyle(id, font.selectedIndex() <= 0 ? "" : font.selectedItem(),
                        size.text().trim(), color.text().trim());
            });
        }));
    }

    private void checkTextName(String id) {
        var owner = session.get();
        var schema = owner == null ? Xaml.defaultSchema() : owner.schema();
        if (schema.types().stream().anyMatch(type -> type.name().local().equals(id)))
            throw new IllegalArgumentException("Choose a name different from the widget type.");
    }

    private void ruleForm(VBox body, StyleDefinition current) {
        if (ruleMode == RuleMode.COPY && current != null && StylePackDocument.textStyle(current)) {
            var name = field("pack.rule.name", "").placeholder("e.g. Subtitle");
            body.addChild(row("Name", name));
            body.addChild(primary("pack.rule.copy", EditorIcons.PLUS, "Duplicate text style", () -> {
                String id = name.text().trim();
                writeRule(id, () -> {
                    checkTextName(id);
                    document.addRule(id, "", document.textClass(id), current.id());
                });
            }));
            return;
        }
        var owner = session.get();
        var types = new TreeSet<String>();
        var schema = owner == null ? Xaml.defaultSchema() : owner.schema();
        schema.types().forEach(t -> types.add(t.name().local()));
        String target = current == null ? selectedType() : current.selector().target();
        if (target.isEmpty() && current == null) target = "Button";
        types.add(target);
        types.remove("");
        var choices = new ArrayList<>(types);
        choices.add(0, "All widgets");
        var targetField = choice("pack.target", choices, target.isEmpty() ? "All widgets" : target, ignored -> {});
        Supplier<String> type = () -> targetField.selectedIndex() == 0 ? "" : targetField.selectedItem();
        selectedAction = button("pack.selection.use", "", () -> targetField.selectedIndex(choices.indexOf(selectedType())));
        selectionChanged();
        var styleClass = field("pack.class", current == null ? "" : current.selector().styleClass()).placeholder("Optional class");
        body.addChild(row("Widget", line(targetField, selectedAction)));
        body.addChild(row("Class", styleClass));
        if (current != null && ruleMode == RuleMode.EDIT) {
            body.addChild(primary("pack.retarget", EditorIcons.CHECK, "Update rule",
                    () -> writeRule(rule, () -> document.retarget(rule, type.get(), styleClass.text()))));
            return;
        }
        var name = field("pack.rule.name", "").placeholder("e.g. Primary");
        body.addChild(row("Rule name", name));
        String from = current == null ? null : current.id();
        body.addChild(primary(current == null ? "pack.rule.add" : "pack.rule.copy", EditorIcons.PLUS,
                current == null ? "Create rule" : "Duplicate rule", () -> {
                    String id = name.text().trim();
                    writeRule(id, () -> document.addRule(id, type.get(), styleClass.text(), from));
                }));
    }

    private void writeRule(String id, Runnable edit) {
        run(() -> {
            edit.run();
            selectRule(id);
            ruleMode(RuleMode.BROWSE);
        });
    }

    private static String stateLabel(WidgetState state) {
        return Arrays.stream(state.name().split("\\+"))
                .map(flag -> flag.equals("HOVERED") ? "Hover" : flag.charAt(0) + flag.substring(1).toLowerCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.joining(" + "));
    }

    private void properties(VBox body, StyleDefinition current) {
        section(body, "Appearance");
        String target = current.selector().target();
        var parts = KEYS.parts(target);
        var part = parts.stream().filter(p -> p.name().equals(partName)).findFirst().orElse(null);
        if (part == null) partName = WHOLE;
        if (!parts.isEmpty()) {
            List<String> names = new ArrayList<>();
            names.add(WHOLE);
            parts.forEach(p -> names.add(p.name()));
            body.addChild(row("Part", choice("pack.part", names, partName, name -> {
                partName = name;
                rebuild.run();
            })));
        }
        boolean typography = StylePackDocument.textStyle(current);
        List<WidgetState> states;
        if (part != null) states = part.states();
        else if (typography) states = StylePart.CHECKBOX_STATES;
        else if (parts.isEmpty()) states = List.of(WidgetState.values());
        else states = parts.stream().flatMap(p -> p.states().stream()).distinct().toList();
        if (!states.contains(state)) state = WidgetState.NORMAL;
        var ordered = states.stream().sorted(Comparator.comparingInt(s -> Integer.bitCount(s.mask()))).toList();
        var namesByState = ordered.stream().map(StylePackPanel::stateLabel).toList();
        body.addChild(row("State", choice("pack.state", namesByState, stateLabel(state), name -> {
            state = ordered.get(namesByState.indexOf(name));
            rebuild.run();
        })));
        if (state != WidgetState.NORMAL) body.addChild(previewInfo);
        Map<String, StyleKey<?>> fields = new LinkedHashMap<>();
        if (part == null) {
            var descriptors = KEYS.descriptors();
            var groups = descriptors.stream().filter(d -> d.key() != StyleKeys.RENDERER && (!typography || d.category().equals("Text")))
                    .map(StylePropertyDescriptor::category).distinct().sorted().toList();
            if (!groups.contains(category)) category = groups.get(0);
            if (!typography) body.addChild(row("Group", choice("pack.category", groups, category, name -> {
                category = name;
                rebuild.run();
            })));
            for (var d : descriptors) {
                if (typography && (d.key() == StyleKeys.PLACEHOLDER_COLOR || d.key() == StyleKeys.CARET_COLOR)) continue;
                if (d.category().equals(category) && d.key() != StyleKeys.RENDERER) fields.put(d.key().id(), d.key());
            }
        } else for (var p : part.properties()) fields.put(p.name(), p.key());
        if (!fields.containsKey(property)) property = fields.keySet().iterator().next();
        var ids = List.copyOf(fields.keySet());
        var labels = typography ? fields.values().stream().map(key -> KEYS.descriptor(key).orElseThrow().displayName()).toList() : ids;
        body.addChild(row("Property", choice("pack.property", labels, labels.get(ids.indexOf(property)), name -> {
            property = ids.get(labels.indexOf(name));
            rebuild.run();
        })));
        var key = fields.get(property);
        var descriptor = KEYS.descriptor(key).orElseThrow();
        var style = (MutableStyle) current.style();
        Object own = style.values().getOrDefault(state, Map.of()).get(key);
        var selector = current.selector();
        Object value = selected().styleFor(target, selector.widgetId(),
                selector.styleClass().isEmpty() ? List.of() : List.of(selector.styleClass())).get(key, state, null);
        String ref = style.reference(key, state);
        String text = ref != null ? ref : descriptor.format(own == null ? value : own);
        String originText = value == null ? "No value set in this pack" : "Inherited  ·  " + descriptor.format(value);
        if (own != null) originText = (ref == null ? "Set here" : "Linked value") + "  ·  " + descriptor.format(own);
        var origin = hint(originText);
        origin.color(own == null ? EditorStyles.TEXT_LABEL : EditorStyles.INFO_BLUE);
        body.addChild(origin);
        body.addChild(priorityHint);
        var input = new StyleFields(context, body, descriptor, text, selected().resources());
        var reset = button("pack.reset", "Reset", () -> run(() -> document.set(rule, part, state, key, null)));
        reset.enabled(own != null);
        body.addChild(line(primary("pack.apply", EditorIcons.CHECK, "Apply change",
                () -> run(() -> document.set(rule, part, state, key, input.text()))), reset));
        overrides(body, current);
    }

    /** Список заданных свойств одновременно служит переходом к нужной части и состоянию. */
    private void overrides(VBox body, StyleDefinition current) {
        var values = current.style().values();
        if (values.isEmpty()) return;
        section(body, "In this rule");
        var parts = KEYS.parts(current.selector().target());
        for (var condition : values.keySet().stream().sorted(Comparator.comparingInt(WidgetState::mask)).toList()) {
            var declarations = values.get(condition).entrySet().stream()
                    .sorted(Comparator.comparing(e -> e.getKey().id())).toList();
            for (var declaration : declarations) {
                var key = declaration.getKey();
                var descriptor = KEYS.descriptor(key).orElse(null);
                if (key == StyleKeys.RENDERER || descriptor == null) continue;
                var part = parts.stream().filter(p -> p.states().contains(condition)
                        && p.properties().stream().anyMatch(prop -> prop.key().equals(key))).findFirst().orElse(null);
                String field = part == null ? key.id() : part.properties().stream()
                        .filter(p -> p.key().equals(key)).findFirst().orElseThrow().name();
                String name = StylePackDocument.textStyle(current) ? descriptor.displayName()
                        : part == null ? field : part.name() + " · " + field;
                if (condition != WidgetState.NORMAL) name += "   " + stateLabel(condition);
                Object value = declaration.getValue();
                var jump = new ToolButton(value instanceof ColorView ? EditorIcons.forWidget("Box") : EditorIcons.KEY,
                        name + "    " + descriptor.format(value), ToolButton.Variant.GHOST).alignStart();
                if (value instanceof ColorView color) jump.iconColor(color);
                jump.id("pack.override." + condition.name() + "." + key.id());
                jump.active(condition == state && property.equals(field) && partName.equals(part == null ? WHOLE : part.name()));
                jump.onClick(click -> {
                    scrollToTop.run();
                    state = condition;
                    partName = part == null ? WHOLE : part.name();
                    category = descriptor.category();
                    property = field;
                    rebuild.run();
                });
                body.addChild(jump);
            }
        }
    }
}
