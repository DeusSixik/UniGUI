package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.editor.EditorDocument;
import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.project.Project;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;

/**
 * История одного XML-пакета. Правки идут в копию дерева, чтобы сохранялись
 * комментарии, ссылки и порядок соседних правил. В Canvas попадает проверенный пакет.
 */
final class StylePackDocument implements EditorDocument {
    private static final WidgetState NORMAL = WidgetState.NORMAL;
    static final StyleKeyRegistry KEYS = StyleKeyRegistry.builtIns();

    private final List<Runnable> listeners = new ArrayList<>();
    private final ContentBrowser browser;
    private boolean writing;
    private final Project project;
    private final String path;
    private final ArrayDeque<String> undo = new ArrayDeque<>();
    private final ArrayDeque<String> redo = new ArrayDeque<>();
    private String xml;
    private StylePack pack;

    StylePackDocument(Project project, String path) {
        this(project, path, null);
    }

    StylePackDocument(Project project, String path, ContentBrowser browser) {
        this.browser = browser;
        this.project = project;
        this.path = path;
        xml = project.text(path).orElseThrow();
        pack = parse(xml);
    }

    static List<String> files(Project project) {
        return project.entries().stream().map(Project.Entry::path)
                .filter(Project::isStylePack).toList();
    }

    static String create(Project project, String name, String source) {
        if (!name.matches("[A-Za-z0-9_][A-Za-z0-9_.-]*") || name.contains("..")) {
            throw new IllegalArgumentException("Enter a file name using letters, digits, dots, _ or -");
        }
        String path = "styles/" + name + ".xml";
        if (project.has(path)) throw new IllegalArgumentException(path + " already exists");
        String xml = source == null ? StylePackXml.toXmlString(StylePack.create(name)) : source;
        parse(xml);
        project.addResource(path, xml.getBytes(StandardCharsets.UTF_8));
        return path;
    }

    private static StylePack parse(String xml) {
        var pack = StylePack.from(xml);
        var seen = new HashSet<String>();
        for (var child : XamlFormat.INSTANCE.read(xml).root().children()) {
            if (child.type().local().equals("Style") && !seen.add(child.attributeText("id", "").trim())) {
                throw new IllegalArgumentException("Duplicate style id: " + child.attributeText("id", ""));
            }
        }
        return pack;
    }

    String path() { return path; }
    String xml() { return xml; }
    StylePack pack() { return pack; }
    @Override public String id() { return path; }
    @Override public String title() { return pack.id(); }
    @Override public String kind() { return "StylePack"; }
    @Override public boolean dirty() { return project.unsaved(path); }
    @Override public boolean canUndo() { return !undo.isEmpty(); }
    @Override public boolean canRedo() { return !redo.isEmpty(); }
    @Override public boolean undo() { return step(true); }
    @Override public boolean redo() { return step(false); }
    @Override public boolean canSave() { return browser != null && browser.hasFolder(); }
    @Override public boolean save() { return canSave() && current() && browser.saveStylePack(path); }

    @Override
    public EventSubscription onChanged(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    boolean writing() { return writing; }

    boolean current() {
        return project.text(path).filter(xml::equals).isPresent();
    }

    private void install(String text) {
        if (!current()) throw new IllegalStateException("File changed outside Styles. Reload " + path);
        StylePack next = parse(text);
        writing = true;
        try {
            project.editStylePack(path, text.getBytes(StandardCharsets.UTF_8));
        } finally {
            writing = false;
        }
        pack = next;
        xml = text;
    }

    private void edit(Consumer<UiNode> operation) {
        UiDocument document = XamlFormat.INSTANCE.read(xml);
        operation.accept(document.root());
        String next = XamlFormat.INSTANCE.write(document);
        if (next.equals(xml)) return;
        String before = xml;
        install(next);
        undo.push(before);
        if (undo.size() > Project.HISTORY_LIMIT) undo.removeLast();
        redo.clear();
        List.copyOf(listeners).forEach(Runnable::run);
    }

    private boolean step(boolean backwards) {
        var from = backwards ? undo : redo;
        if (from.isEmpty() || !current()) return false;
        String before = xml;
        install(from.peek());
        from.pop();
        (backwards ? redo : undo).push(before);
        List.copyOf(listeners).forEach(Runnable::run);
        return true;
    }

    private static UiNode rule(UiNode root, String id) {
        return root.children().stream().filter(n -> n.type().local().equals("Style")
                && id.equals(n.attributeText("id", "").trim())).findFirst().orElseThrow();
    }

    /** Заменяет только шаблон выбранного контрола. Остальные правила, переменные и комментарии сохраняются. */
    void template(String owner, UiNode replacement) {
        edit(root -> {
            var previous = root.children().stream().filter(n -> n.type().local().equals("ControlTemplate")
                    && owner.equals(n.attributeText("Target", "")))
                    .findFirst().orElse(null);
            int at = previous == null ? root.content().size() : root.content().indexOf(previous);
            if (previous != null) root.remove(previous);
            if (replacement != null) root.add(at, replacement.copy());
        });
    }

    /** Обычное правило класса без привязки к типу. Соглашение об имени отличает его от классов оформления поверхности. */
    static final String TEXT_PREFIX = "type-";

    static boolean textStyle(StyleDefinition rule) {
        var selector = rule.selector();
        return selector.target().isEmpty() && selector.widgetId().isEmpty()
                && selector.styleClass().equalsIgnoreCase(TEXT_PREFIX + rule.id());
    }

    /** Одна правка истории на выбор стиля, включая снятие класса с виджета. */
    record TextChoice(String attribute, List<String> classes, String selected) {
        void apply(EditorSession session, UiNode node, String name) {
            var updated = new ArrayList<>(classes);
            if (!name.isEmpty()) updated.add(TEXT_PREFIX + name);
            session.apply(updated.isEmpty() ? Edits.removeProperty(node, attribute)
                    : Edits.setProperty(node, attribute, String.join(" ", updated)), new Object());
        }
    }

    static TextChoice textChoice(StylePack pack, UiNode node) {
        String attribute = node.property("styleClass").isPresent() ? "styleClass" : "class";
        var current = node.property(attribute).orElse(null);
        if (current != null && !(current.value() instanceof UiValue.Literal)) return null;
        if (attribute.equals("styleClass") && node.property("class").isPresent()) return null;
        var classes = new ArrayList<String>();
        String selected = "";
        for (String token : node.attributeText(attribute, "").split("[\\s,]+")) {
            if (token.isBlank()) continue;
            var target = pack.styles().values().stream().filter(StylePackDocument::textStyle)
                    .filter(rule -> rule.selector().styleClass().equalsIgnoreCase(token)).findFirst();
            if (target.isPresent()) selected = target.get().id();
            else classes.add(token);
        }
        return new TextChoice(attribute, classes, selected);
    }

    String textClass(String name) {
        if (!name.matches("[\\p{L}\\p{N}_-]+")) throw new IllegalArgumentException("Use letters, numbers, _ or - for the name.");
        String styleClass = TEXT_PREFIX + name;
        if (pack.styles().values().stream().anyMatch(rule -> rule.id().equalsIgnoreCase(name)
                || rule.selector().styleClass().equalsIgnoreCase(styleClass)))
            throw new IllegalArgumentException("This name is already in use.");
        return styleClass;
    }

    void addTextStyle(String name, String font, String size, String color) {
        String styleClass = textClass(name);
        if (font.isEmpty() && size.isEmpty() && color.isEmpty()) throw new IllegalArgumentException("Set a font, size or color.");
        if (!size.isEmpty()) checkSize(size);
        edit(root -> {
            var rule = UiNode.of("Style").set("id", name).set("class", styleClass);
            if (!font.isEmpty()) rule.add(UiNode.of("Setter").set("property", StyleKeys.TEXT_FONT.id()).set("value", font));
            if (!size.isEmpty()) rule.add(UiNode.of("Setter").set("property", StyleKeys.TEXT_SIZE.id()).set("value", size));
            if (!color.isEmpty()) rule.add(UiNode.of("Setter").set("property", StyleKeys.TEXT_COLOR.id()).set("value", color));
            root.add(rule);
        });
    }

    void addRule(String id, String target, String styleClass, String copyFrom) {
        if (id.isBlank()) throw new IllegalArgumentException("Enter a rule id");
        if (pack.styles().containsKey(id)) throw new IllegalArgumentException("Rule already exists: " + id);
        edit(root -> {
            var node = copyFrom == null ? UiNode.of("Style") : rule(root, copyFrom).copy();
            node.set("id", id);
            selector(node, target, styleClass);
            root.add(node);
        });
    }

    void retarget(String id, String target, String styleClass) {
        edit(root -> selector(rule(root, id), target, styleClass));
    }

    private static void selector(UiNode node, String target, String styleClass) {
        if (target.isEmpty()) node.remove(null, UiName.of("target"));
        else node.set("target", target);
        if (styleClass.isBlank()) node.remove(null, UiName.of("class"));
        else node.set("class", styleClass.trim());
    }

    void addVariable(String key, String type, String value) {
        if (key.isBlank() || pack.resources().declarations().containsKey(key)) {
            throw new IllegalArgumentException("Enter an unused resource key");
        }
        edit(root -> {
            var previous = root.properties().stream().filter(p -> p.name().local().equals("Resources")).findFirst().orElse(null);
            List<UiContent> items = new ArrayList<>();
            if (previous != null && previous.value() instanceof UiValue.Elements elements) items.addAll(elements.content());
            var entry = new UiNode(new UiName(XamlNamespaces.LANGUAGE, type, "x"));
            entry.declareNamespace("x", XamlNamespaces.LANGUAGE);
            entry.set(UiProperty.attribute(new UiName(XamlNamespaces.LANGUAGE, "Key", "x"), new UiValue.Literal(key)));
            items.add(entry.add(new UiContent.Text(value.trim())));
            root.set(new UiProperty(UiName.of("Resources"), previous == null ? root.type() : previous.owner(),
                    new UiValue.Elements(items), UiProperty.Form.ELEMENT, null));
        });
    }

    void variable(String key, String value) {
        edit(root -> {
            for (var property : root.properties()) {
                if (!property.name().local().equals("Resources") || !(property.value() instanceof UiValue.Elements items)) continue;
                for (var item : items.content()) {
                    if (!(item instanceof UiNode entry) || !XamlNamespaces.isLanguage(entry.type().namespace())) continue;
                    boolean found = entry.properties().stream().anyMatch(p -> p.name().local().equals("Key")
                            && p.value() instanceof UiValue.Literal name && name.text().trim().equals(key));
                    if (!found) continue;
                    for (var child : List.copyOf(entry.content())) if (child instanceof UiContent.Text) entry.remove(child);
                    entry.add(new UiContent.Text(value.trim()));
                    return;
                }
            }
            throw new IllegalArgumentException("Unknown variable " + key);
        });
    }

    private static void checkSize(String text) {
        try {
            float pixels = Float.parseFloat(text);
            if (Float.isFinite(pixels) && pixels >= 1) return;
        } catch (NumberFormatException invalid) {
            // Общее сообщение для неполного числа и недопустимого размера.
        }
        throw new IllegalArgumentException("Size must be at least 1.");
    }

    /** Ключ части и его полная запись обозначают один и тот же Setter. */
    void set(String id, StylePart part, WidgetState state, StyleKey<?> key, String text) {
        String property = part == null ? key.id() : part.properties().stream()
                .filter(p -> p.key().equals(key)).findFirst().orElseThrow().name();
        if (part != null && !part.states().contains(state)) throw new IllegalArgumentException("Unsupported state " + state);
        if (text != null && text.isBlank()) throw new IllegalArgumentException("Enter a value or use Reset");
        if (key == StyleKeys.TEXT_SIZE && text != null && !text.trim().startsWith("{")) checkSize(text);
        edit(root -> {
            UiNode style = rule(root, id);
            remove(style, pack.styles().get(id).selector().target(), null, NORMAL, state, key);
            if (text == null) return;
            UiNode parent = part == null ? style : group(style, "Part", part.name());
            if (state != NORMAL) parent = group(parent, "State", state.name());
            var value = MarkupExtensions.parse(text.trim(), null);
            parent.add(UiNode.of("Setter").set("property", property).set(UiProperty.attribute(UiName.of("value"), value)));
        });
    }

    private static UiNode group(UiNode parent, String type, String name) {
        for (var child : parent.children()) {
            if (child.type().local().equals(type) && name.equals(child.attributeText("name", ""))) return child;
        }
        UiNode node = UiNode.of(type).set("name", name);
        parent.add(node);
        return node;
    }

    private static void remove(UiNode parent, String type, StylePart part, WidgetState current,
                               WidgetState state, StyleKey<?> key) {
        for (var child : parent.children()) {
            String name = child.attributeText("name", "").trim();
            switch (child.type().local()) {
                case "Part" -> {
                    var next = KEYS.parts(type).stream().filter(p -> p.name().equals(name)).findFirst().orElseThrow();
                    remove(child, type, next, current, state, key);
                }
                case "State" -> remove(child, type, part, WidgetState.valueOf(name), state, key);
                case "Setter" -> {
                    String field = child.attributeText("property", "").trim();
                    String full = part == null ? field : part.property(field).key().id();
                    if (current == state && key.id().equals(full)) parent.remove(child);
                }
            }
        }
    }
}
