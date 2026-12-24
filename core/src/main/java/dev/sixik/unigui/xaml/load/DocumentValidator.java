package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.TextWidget;
import dev.sixik.unigui.widgets.interaction.ButtonBase;
import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.component.ComponentDefinition;
import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.logic.GraphCompiler;
import dev.sixik.unigui.xaml.schema.*;
import dev.sixik.unigui.xaml.struct.StructType;

import java.util.*;

/**
 * Проверяет документ по схеме, не создавая ни одного виджета.
 *
 * <p>В отличие от загрузчика, который останавливается на первой ошибке, валидатор собирает все проблемы за один
 * проход и каждой даёт позицию, поэтому редактор может подсветить их сразу. Значения свойств проверяются теми же
 * конвертерами, что и при загрузке: {@code color="not-a-color"} находится без создания виджета.</p>
 *
 * <p>Чего валидатор проверить не может: то, что решает сам setter во время загрузки (например, неизвестная
 * команда в {@code onClick} или второй ребёнок у {@code ScrollView}).</p>
 */
public final class DocumentValidator {
    private static final Set<String> ID_NAMES = Set.of("id", "name", "Name");
    private static final Set<String> SCREEN_NAMES = Set.of("screen", "uiscreen", "xmlscreen");

    private final Schema schema;
    private final ResourceScope rootResources;
    private final MarkupExtensionRegistry extensions;
    private final boolean strictAttributes;
    /**
     * Контракт компонента, чьё тело проверяется; {@code null} вне документа компонента.
     */
    private Contract contract;

    /**
     * Создаёт строгий валидатор со встроенными расширениями.
     *
     * @param schema реестр типов
     */
    public DocumentValidator(Schema schema) {
        this(schema, MarkupExtensionRegistry.DEFAULT, true);
    }

    /**
     * Создаёт валидатор.
     *
     * @param schema           реестр типов
     * @param extensions       известные markup extension
     * @param strictAttributes {@code true} — неизвестный атрибут считается проблемой
     */
    public DocumentValidator(Schema schema, MarkupExtensionRegistry extensions, boolean strictAttributes) {
        this(schema, extensions, strictAttributes, ResourceScope.EMPTY);
    }

    /** Использует те же внешние ресурсы и расширения, что и загрузчик документа. */
    public DocumentValidator(Schema schema, LoadOptions options) {
        this(schema, options.extensions(), options.strictAttributes(), options.resources());
    }

    private DocumentValidator(Schema schema, MarkupExtensionRegistry extensions, boolean strictAttributes,
                              ResourceScope rootResources) {
        this.rootResources = rootResources;
        if (schema == null) throw new IllegalArgumentException("schema must not be null");
        this.schema = schema;
        this.extensions = extensions == null ? MarkupExtensionRegistry.DEFAULT : extensions;
        this.strictAttributes = strictAttributes;
    }

    private static boolean isElementForm(UiProperty property) {
        return property.form() == UiProperty.Form.ELEMENT || property.value() instanceof UiValue.Elements;
    }

    private static boolean isIdProperty(UiProperty property) {
        return property.owner() == null
                && ID_NAMES.contains(property.name().local())
                && (property.name().namespace().isEmpty() || XamlNamespaces.isLanguage(property.name().namespace()));
    }

    /**
     * Граф шейдера проверяется своим компилятором: каждая ошибка указывает ноду.
     */
    private static List<UiDiagnostic> validateShaderGraph(UiDocument document) {
        List<UiDiagnostic> found = new java.util.ArrayList<>();
        for (var problem : dev.sixik.unigui.xaml.shader.ShaderGraphEdits.analyze("shader", document.root()).all()) {
            found.addAll(new XamlLoadException(problem.message(), problem.at(), null).diagnostics());
        }
        return found;
    }

    /**
     * Структура — не дерево виджетов: у неё проверяются только имя и поля.
     */
    private static List<UiDiagnostic> validateStruct(UiDocument document) {
        try {
            StructType.parse(document);
            return List.of();
        } catch (XamlLoadException failure) {
            return failure.diagnostics();
        }
    }

    /**
     * Разбирает и проверяет текст. Синтаксическая ошибка становится диагностикой, а не исключением.
     *
     * @param source текст документа
     * @return результат; {@link Result#document()} равен {@code null} при синтаксической ошибке
     */
    public Result validate(CharSequence source) {
        if (source == null || source.toString().isBlank()) {
            return new Result(null, List.of(new UiDiagnostic("XAML source must not be blank.")));
        }
        UiDocument document;
        try {
            document = XamlFormat.INSTANCE.read(source);
        } catch (UiParseException failure) {
            return new Result(null, List.of(new UiDiagnostic("Cannot parse XAML source: " + failure.reason(),
                    failure.location())));
        }
        return validate(document);
    }

    /**
     * Проверяет готовое дерево разметки.
     *
     * @param document документ
     * @return результат со всеми найденными проблемами
     */
    public Result validate(UiDocument document) {
        if (document == null) throw new IllegalArgumentException("document must not be null");
        UiNode root = document.root();
        if (schema.library() != null) {
            dev.sixik.unigui.xaml.component.Library own = root.library();
            root.library(dev.sixik.unigui.xaml.component.Library.providing(schema.library(), own == null ? null : own.provided()));
        }
        if (WidgetRoot.isComponent(root)) return new Result(document, validateComponent(document));
        if (root.library() != null && root.library().provided() != null && WidgetRoot.canHaveGraph(root)) {
            // Экран мода без своего контракта игра оборачивает: проверка видит его так же.
            UiNode wrapped = root.copy();
            WidgetRoot.wrap(wrapped, "Screen").apply();
            return new Result(document, validateComponent(UiDocument.of(wrapped)));
        }
        if (dev.sixik.unigui.xaml.shader.ShaderGraphEdits.isShaderGraph(root)) {
            return new Result(document, validateShaderGraph(document));
        }
        if (!WidgetRoot.canHaveGraph(root)) return new Result(document, validateStruct(document));
        Run run = new Run();
        if (run.isScreen(root)) run.screen(root);
        else run.node(root, rootResources);
        return new Result(document, run.problems);
    }

    /**
     * Проверяет документ компонента: контракт и структуру ({@link ComponentDefinition}), тело как обычное поддерево
     * виджетов (где разрешены {@code {Param}} и {@code {Raise}}) и граф в мягком режиме, допускающем недособранность.
     */
    private List<UiDiagnostic> validateComponent(UiDocument document) {
        List<UiDiagnostic> problems = new ArrayList<>();
        ComponentDefinition definition;
        try {
            definition = ComponentDefinition.parse("component", document);
        } catch (XamlLoadException failure) {
            problems.addAll(failure.diagnostics());
            return problems;
        }
        MarkupExtensionRegistry inside = extensions.copy()
                .replace("Param", (context, use, target) -> {
                })
                .replace("Var", (context, use, target) -> {
                })
                .replace("Function", (context, use, target) -> {
                })
                .replace("Raise", (context, use, target) -> {
                });
        DocumentValidator body = new DocumentValidator(schema, inside, strictAttributes, rootResources);
        body.contract = definition.contract();
        Run run = body.new Run();
        if (run.isScreen(definition.body())) run.screen(definition.body());
        else run.node(definition.body(), rootResources);
        problems.addAll(run.problems);
        for (var animation : definition.contract().animations()) {
            problems.addAll(dev.sixik.unigui.xaml.animation.AnimationTracks.check(animation, definition.body(), schema));
        }
        try {
            GraphCompiler.check("component", definition.graph(), definition.contract());
            List<dev.sixik.unigui.xaml.logic.GraphDefinition.Node> nodes = new ArrayList<>(definition.graph().nodes());
            for (var function : definition.contract().functions()) nodes.addAll(function.graph().nodes());
            for (var node : nodes) {
                String target = node.attributes().get("Target");
                if (!WidgetVariables.references(node.type()) || target == null || target.isEmpty()
                        || WidgetVariables.find(document.root(), target).isPresent()) continue;
                problems.add(new UiDiagnostic("Graph node '" + node.id() + "' refers to widget '" + target
                        + "' which is not in the tree.", node.location()));
            }
        } catch (XamlLoadException failure) {
            problems.addAll(failure.diagnostics());
        }
        return problems;
    }

    /**
     * Результат проверки.
     *
     * @param document    разобранный документ; {@code null}, если текст синтаксически некорректен
     * @param diagnostics найденные проблемы в порядке обхода документа
     */
    public record Result(UiDocument document, List<UiDiagnostic> diagnostics) {
        public Result {
            diagnostics = List.copyOf(diagnostics);
        }

        /**
         * @return {@code true}, если документ разобран и проблем нет
         */
        public boolean valid() {
            return document != null && diagnostics.isEmpty();
        }

        /**
         * @return {@code true}, если есть хотя бы одна проблема
         */
        public boolean hasDiagnostics() {
            return !diagnostics.isEmpty();
        }
    }

    List<UiDiagnostic> validateTemplate(ControlTemplate template, ResourceScope scope) {
        Run run = new Run();
        run.controlTemplate = template;
        run.node(template.visual(), scope);
        return run.problems;
    }

    private final class Run {
        private ControlTemplate controlTemplate;
        private final List<UiDiagnostic> problems = new ArrayList<>();
        private final Set<String> ids = new HashSet<>();

        private void add(SourceLocation at, String message) {
            problems.add(new UiDiagnostic(message, at));
        }

        void node(UiNode node, ResourceScope parentScope) {
            TypeInfo<?> type = schema.type(node.type()).orElse(null);
            ResourceScope scope = resources(node, parentScope);
            if (type == null) {
                add(node.location(), "Unknown widget type '" + node.type().qualified() + "'.");
                descendUnknown(node, scope);
                return;
            }
            check(node, type, scope);
        }

        /**
         * У неизвестного типа проверить нечего, но вложенные виджеты всё равно проверяются.
         */
        private void descendUnknown(UiNode node, ResourceScope scope) {
            for (UiProperty property : node.properties()) {
                if (property.value() instanceof UiValue.Elements matchedElements1) {
                    for (UiContent item : matchedElements1.content())
                        if (item instanceof UiNode child) node(child, scope);
                }
            }
            for (UiNode child : node.children()) node(child, scope);
        }

        private <T extends Widget> void check(UiNode node, TypeInfo<T> type, ResourceScope scope) {
            checkId(node);
            Set<String> assigned = null;
            for (UiProperty property : node.properties()) {
                if (isIdProperty(property)) continue;
                if (isElementForm(property)) {
                    if (assigned == null) assigned = new HashSet<>();
                    checkElementProperty(node, property, type, scope, assigned);
                } else {
                    checkAttribute(node, property, type, scope);
                }
            }
            checkText(node, type);
            for (UiNode child : node.children()) {
                TypeInfo<?> childType = schema.type(child.type()).orElse(null);
                if (childType != null && !type.acceptsChildren()) {
                    add(child.location(), "Widget " + type.name().local() + " cannot contain child "
                            + childType.javaType().getSimpleName() + ".");
                } else if (childType != null && dev.sixik.unigui.widgets.rendering.Scene3D.NodeContent.class
                        .isAssignableFrom(childType.javaType())
                        && !dev.sixik.unigui.widgets.rendering.Scene3D.class.isAssignableFrom(type.javaType())) {
                    add(child.location(), sceneOnly(childType.name().local()));
                }
                node(child, scope);
            }
        }

        /**
         * Элемент 3D-сцены вне {@code Scene3D} ничего не рисует; для интерфейса есть виджеты-превью Minecraft.
         */
        private String sceneOnly(String element) {
            String preview = switch (element) {
                case "Item" -> " To show an item in the UI, use mc:ItemPreview.";
                case "Block" -> " To show a block in the UI, use mc:BlockPreview.";
                case "Entity" -> " To show an entity in the UI, use mc:EntityPreview.";
                default -> "";
            };
            return "'" + element + "' is a 3D scene element and shows only inside Scene3D." + preview;
        }

        private void checkId(UiNode node) {
            String id = null;
            for (UiProperty property : node.properties()) {
                if (!isIdProperty(property)) continue;
                if (!(property.value() instanceof UiValue.Literal matchedLiteral2)) {
                    add(property.location(), "The id of " + node.type().qualified() + " must be plain text.");
                    continue;
                }
                String value = matchedLiteral2.text().trim();
                if (id != null && !id.equals(value)) {
                    add(property.location(), "Conflicting id attributes on " + node.type().qualified() + ".");
                }
                id = value;
            }
            if (id != null && !id.isEmpty() && !ids.add(id)) add(node.location(), "Duplicate widget id '" + id + "'.");
        }

        private <T extends Widget> void checkAttribute(UiNode node, UiProperty property, TypeInfo<T> type, ResourceScope scope) {
            if (property.owner() == null && property.name().namespace().isEmpty()
                    && property.name().local().equals("Style")) {
                String key = StyleDef.keyOf(property.value());
                if (key == null || key.isEmpty()) {
                    add(property.location(), "Style must be a style key or {StaticResource key}.");
                    return;
                }
                try {
                    var setters = scope.resolveStyle(key);
                    var style = scope.findStyle(key).orElseThrow();
                    if (style.targetType() != null) {
                        var target = schema.type(style.targetType()).orElse(null);
                        if (target != null && !target.javaType().isAssignableFrom(type.javaType())) {
                            add(property.location(), "Style '" + key + "' targets " + style.targetType().local()
                                    + " but is applied to " + type.name().local());
                            return;
                        }
                    }
                    // Untyped and inherited setters only acquire their concrete target here.
                    if (style.targetType() == null || style.basedOn() != null) {
                        for (var setter : setters) {
                            if (type.property(setter.name()).isPresent()
                                    || node.properties().stream().anyMatch(p -> p.displayName().equals(setter.name()))) continue;
                            UiProperty attribute = setter.asAttribute();
                            if (!LegacyAttributes.accepts(type, attribute)
                                    && !LegacyAttributes.migrationHint(type, attribute).isEmpty()) {
                                add(setter.location(), LegacyAttributes.diagnostic(type, attribute));
                            }
                        }
                    }
                } catch (IllegalArgumentException failure) {
                    add(property.location(), failure.getMessage());
                }
                return;
            }
            PropertyInfo<? super T, ?> info = null;
            boolean qualifiedOk = property.owner() == null && property.name().namespace().isEmpty();
            if (property.owner() != null) {
                qualifiedOk = schema.type(property.owner()).orElse(null) == type;
                if (!qualifiedOk) {
                    @SuppressWarnings("unchecked")
                    PropertyInfo<? super T, ?> attached = (PropertyInfo<? super T, ?>)
                            schema.attachedProperty(type, property.owner(), property.name().local()).orElse(null);
                    info = attached;
                }
            }
            if (qualifiedOk) info = type.property(property.name().local()).orElse(null);
            if (info == null) {
                if (LegacyAttributes.accepts(type, property)) return;
                if (strictAttributes) {
                    add(property.location(), LegacyAttributes.diagnostic(type, property));
                }
                return;
            }
            checkValue(info, property, type, scope);
        }

        private <T extends Widget> void checkValue(PropertyInfo<? super T, ?> info, UiProperty property,
                                                   TypeInfo<T> type, ResourceScope scope) {
            UiValue value = property.value();
            String where = "Cannot apply attribute on " + type.name().local() + ": ";
            if (value instanceof UiValue.Literal matchedLiteral3) {
                convert(info, matchedLiteral3.text(), property, where);
            } else if (value instanceof UiValue.Extension extension) {
                if (controlTemplate != null && extension.name().local().equals("TemplateBinding")) {
                    try {
                        controlTemplate.checkBinding(extension, info.valueType());
                    } catch (IllegalArgumentException failure) {
                        add(property.location(), where + property.displayName() + " " + MarkupExtensions.write(extension)
                                + " · " + failure.getMessage());
                    }
                    return;
                }
                if (extensions.find(extension.name()).isEmpty()) {
                    add(property.location(), where + "Unknown markup extension '" + extension.name().qualified() + "'.");
                    return;
                }
                String name = extension.name().local();
                if (contract != null && List.of("Param", "Var", "Raise", "Function").contains(name)) {
                    checkComponentUse(name, extension, info, property, where);
                } else if (name.equals("Binding") && !info.bindable()) {
                    add(property.location(), where + "Attribute '" + property.displayName()
                            + "' does not support XML binding");
                } else if (name.equals("StaticResource")) {
                    try {
                        convert(info, scope.resolve(extension, info.valueType()), property, where);
                    } catch (IllegalArgumentException problem) {
                        add(property.location(), where + problem.getMessage());
                    }
                }
            }
        }

        /**
         * {@code {Param X}} и {@code {Raise X}} в теле компонента должны ссылаться на объявленное в контракте.
         */
        private void checkComponentUse(String kind, UiValue.Extension use, PropertyInfo<?, ?> info,
                                       UiProperty property, String where) {
            if (use.positional().size() > 1 || !use.named().isEmpty()) {
                add(property.location(), where + kind + " takes a single name, for example {" + kind + " Name}");
                return;
            }
            if (!(use.argument("Name", 0) instanceof UiValue.Literal matchedLiteral5) || matchedLiteral5.text().isBlank()) {
                add(property.location(), where + kind + " requires a name, for example {" + kind
                        + (kind.equals("Param") ? " Title}" : " Buy}"));
                return;
            }
            String name = matchedLiteral5.text().trim();
            if (kind.equals("Function")) {
                var function = contract.function(name).orElse(null);
                if (function == null) {
                    add(property.location(), where + "the component has no function '" + name + "'.");
                } else if (!function.bindable()) {
                    add(property.location(), where + "function '" + name
                            + "' cannot be bound: it must be pure, without inputs and with exactly one output.");
                } else if (!function.outputs().get(0).type().fits(info.valueType())
                        && !(function.outputs().get(0).type() == dev.sixik.unigui.xaml.component.ParamType.STRING
                        && dev.sixik.unigui.xaml.component.ParamType.needsText(info.valueType()))) {
                    add(property.location(), where + "function '" + name + "' returns "
                            + function.outputs().get(0).type().name() + " but '" + property.displayName() + "' expects "
                            + info.valueType().getSimpleName() + ".");
                }
                return;
            }
            if (kind.equals("Param") || kind.equals("Var")) {
                boolean parameter = kind.equals("Param");
                Contract.Param declared = (parameter ? contract.param(name) : contract.var(name)).orElse(null);
                if (declared == null) {
                    add(property.location(), where + "the component has no " + (parameter ? "parameter" : "variable")
                            + " '" + name + "'." + (parameter ? " Declared: " + contract.paramNames() + "." : ""));
                } else if (declared.type() == dev.sixik.unigui.xaml.component.ParamType.STRING
                        && dev.sixik.unigui.xaml.component.ParamType.needsText(info.valueType())) {
                    // Значение проверит конвертер свойства; значение по умолчанию известно уже сейчас.
                    if (declared.defaultText() != null && !declared.defaultText().isEmpty()) {
                        convert(info, declared.defaultText(), property, where);
                    }
                } else if (!declared.type().fits(info.valueType())) {
                    add(property.location(), where + (parameter ? "parameter" : "variable") + " '" + name + "' is " + declared.type().name()
                            + " but '" + property.displayName() + "' expects " + info.valueType().getSimpleName() + ".");
                }
                return;
            }
            Contract.Event event = contract.event(name).orElse(null);
            if (event == null) {
                add(property.location(), where + "the component has no event '" + name + "'. Declared: "
                        + contract.eventNames() + ".");
            } else if (event.direction() != Contract.Direction.OUT) {
                add(property.location(), where + "event '" + name
                        + "' is incoming and cannot be raised from the component body.");
            }
        }

        private void convert(PropertyInfo<?, ?> info, String text, UiProperty property, String where) {
            try {
                info.convert(text, LoadContext.DEFAULT);
            } catch (RuntimeException failure) {
                add(property.location(), where + "Cannot parse/apply attribute '" + property.displayName()
                        + "' value '" + MarkupExtensions.write(new UiValue.Literal(text)) + "': " + failure.getMessage());
            }
        }

        private <T extends Widget> void checkElementProperty(UiNode node, UiProperty property, TypeInfo<T> type, ResourceScope scope, Set<String> assigned) {
            String member = property.name().local();
            String shown = (property.owner() != null ? property.owner().qualified() : type.name().local()) + "." + member;
            if (property.owner() != null && schema.type(property.owner()).orElse(null) != type) {
                add(property.location(), "Property element '" + shown + "' cannot be used inside "
                        + type.name().local() + ".");
                descend(property, scope);
                return;
            }
            if (member.equals("Resources")) return;
            if (member.equals(TextRuns.MEMBER) && TextRuns.supported(type.javaType())) {
                if (!assigned.add(member)) add(property.location(), "Duplicate " + shown);
                try {
                    var runs = TextRuns.parse(node, property);
                    for (var run : runs.runs()) {
                        if (!run.dynamic()) continue;
                        if (extensions.find(run.source().name()).isEmpty()) {
                            add(property.location(), shown + ": unknown Run expression '" + run.kind() + "'.");
                        } else if (contract != null && !run.kind().equals("Binding")) {
                            checkComponentUse(run.kind(), run.source(), type.property("text").orElseThrow(),
                                    property, shown + ": ");
                        }
                    }
                } catch (IllegalArgumentException error) {
                    add(property.location(), shown + ": " + error.getMessage());
                }
                return;
            }

            SlotInfo<T> slot = type.slot(member).orElse(null);
            if (slot != null) {
                if (slot.single() && !assigned.add(member)) add(property.location(), "Duplicate slot '" + shown + "'.");
                checkSlot(property, shown, scope, slot.single(),
                        member.equals("Template") && (type.name().local().equals("Slider") || type.name().local().equals("Button"))
                                ? type.name().local() : null);
                return;
            }
            PropertyInfo<? super T, ?> info = type.property(member)
                    .or(() -> type.property(Character.toLowerCase(member.charAt(0)) + member.substring(1)))
                    .orElse(null);
            if (info != null && !(property.value() instanceof UiValue.Elements)) {
                checkValue(info, property, type, scope);
                return;
            }
            add(property.location(), "Unknown property element '" + shown + "' on " + type.name().local() + ".");
            descend(property, scope);
        }

        private void checkSlot(UiProperty property, String shown, ResourceScope scope, boolean single, String control) {
            UiValue value = property.value();
            if (value instanceof UiValue.Elements matchedElements6) {
                boolean filled = false;
                for (UiContent item : matchedElements6.content()) {
                    if (item instanceof UiNode child) {
                        if (single && filled) add(child.location(), "Slot '" + shown + "' accepts only one widget.");
                        filled = true;
                        if (control != null) {
                            try {
                                ControlTemplate template = control.equals("Button")
                                        ? new ButtonTemplate(child, schema) : new SliderTemplate(child, schema);
                                problems.addAll(validateTemplate(template, scope));
                            } catch (XamlLoadException failure) {
                                problems.addAll(failure.diagnostics());
                            }
                        } else node(child, scope);
                    } else if (item instanceof UiContent.Text text && !text.blank()) {
                        add(property.location(), "Property element '" + shown + "' cannot contain text content.");
                    }
                }
                if (!filled && control != null) add(property.location(), control + ".Template requires a ControlTemplate.");
            } else if (control != null) {
                add(property.location(), control + ".Template requires a ControlTemplate.");
            } else if (!(value instanceof UiValue.Literal matchedLiteral7) || !matchedLiteral7.text().isBlank()) {
                add(property.location(), "Property element '" + shown + "' cannot contain text content.");
            }
        }

        private void descend(UiProperty property, ResourceScope scope) {
            if (property.value() instanceof UiValue.Elements matchedElements8) {
                for (UiContent item : matchedElements8.content()) if (item instanceof UiNode child) node(child, scope);
            }
        }

        private <T extends Widget> void checkText(UiNode node, TypeInfo<T> type) {
            if (node.text().isBlank()) return;
            boolean textLike = TextWidget.class.isAssignableFrom(type.javaType())
                    || ButtonBase.class.isAssignableFrom(type.javaType());
            if (!textLike) add(node.location(), "Widget " + type.name().local() + " cannot contain text content.");
        }

        private ResourceScope resources(UiNode node, ResourceScope parent) {
            for (UiProperty property : node.properties()) {
                if (!isElementForm(property) || !property.name().local().equals("Resources")) continue;
                Map<String, StyleVariable> entries = new LinkedHashMap<>();
                Map<String, StyleDef> styles = new LinkedHashMap<>();
                if (property.value() instanceof UiValue.Elements matchedElements9) {
                    for (UiContent item : matchedElements9.content()) {
                        if (item instanceof UiNode entry) resource(entry, entries, styles);
                    }
                }
                try {
                    return entries.isEmpty() && styles.isEmpty() ? parent : new ResourceScope(parent, entries, styles);
                } catch (IllegalArgumentException problem) {
                    add(property.location(), problem.getMessage());
                    return parent;
                }
            }
            return parent;
        }

        private void resource(UiNode entry, Map<String, StyleVariable> entries, Map<String, StyleDef> styles) {
            if (entry.type().local().equals("Style") && (entry.type().namespace().isEmpty()
                    || entry.type().namespace().equals(Schema.UI_NAMESPACE))) {
                try {
                    StyleDef style = StyleDef.read(entry, StyleProblem::new);
                    if (styles.putIfAbsent(style.key(), style) != null) {
                        add(entry.location(), "Duplicate resource key '" + style.key() + "'.");
                    }
                    checkSetters(style);
                } catch (StyleProblem problem) {
                    add(problem.at, problem.getMessage());
                }
                return;
            }
            if (!XamlNamespaces.isLanguage(entry.type().namespace())) {
                add(entry.location(), "Resources can only hold x: entries such as <x:String>, got '<"
                        + entry.type().qualified() + ">'. Use <Style> for property sets and a component for reusable widgets.");
                return;
            }
            String key = null;
            for (UiProperty property : entry.properties()) {
                if (property.owner() == null && property.name().local().equals("Key")
                        && XamlNamespaces.isLanguage(property.name().namespace())
                        && property.value() instanceof UiValue.Literal matchedLiteral10) {
                    key = matchedLiteral10.text().trim();
                }
            }
            if (key == null || key.isEmpty()) {
                add(entry.location(), "Resource entry <" + entry.type().qualified() + "> requires x:Key.");
            } else if (entries.putIfAbsent(key, new StyleVariable(entry.type().local(), entry.text().trim())) != null) {
                add(entry.location(), "Duplicate resource key '" + key + "'.");
            }
        }

        /**
         * Сеттеры стиля должны называть существующее свойство и нести значение, которое оно принимает.
         */
        private void checkSetters(StyleDef style) {
            TypeInfo<?> target = style.targetType() == null ? null : schema.type(style.targetType()).orElse(null);
            if (style.targetType() != null && target == null) {
                add(style.location(), "Style '" + style.key() + "' targets unknown type '"
                        + style.targetType().qualified() + "'.");
                return;
            }
            for (StyleDef.Setter setter : style.setters()) {
                PropertyInfo<?, ?> info = null;
                if (target != null) {
                    info = target.property(setter.name()).orElse(null);
                } else {
                    for (TypeInfo<?> type : schema.types()) {
                        info = type.property(setter.name()).orElse(null);
                        if (info != null) break;
                    }
                }
                if (info == null) {
                    UiProperty attribute = setter.asAttribute();
                    if (target != null ? LegacyAttributes.accepts(target, attribute)
                            : schema.types().stream().anyMatch(type -> LegacyAttributes.accepts(type, attribute))) {
                        continue;
                    }
                    add(setter.location(), "Style '" + style.key() + "' sets unknown property '" + setter.name() + "'"
                            + (target == null ? "." : " of " + target.name().local() + "."
                            + LegacyAttributes.migrationHint(target, attribute)));
                    continue;
                }
                if (setter.value() instanceof UiValue.Literal matchedLiteral11) {
                    try {
                        info.convert(matchedLiteral11.text(), LoadContext.DEFAULT);
                    } catch (RuntimeException failure) {
                        add(setter.location(), "Style '" + style.key() + "': '" + matchedLiteral11.text()
                                + "' is not valid for '" + setter.name() + "': " + failure.getMessage());
                    }
                }
            }
        }

        boolean isScreen(UiNode root) {
            return (root.type().namespace().isEmpty() || root.type().namespace().equals(Schema.UI_NAMESPACE))
                    && SCREEN_NAMES.contains(ScreenConfig.normalize(root.type().local()))
                    && !schema.contains(root.type());
        }

        void screen(UiNode node) {
            ResourceScope scope = resources(node, rootResources);
            screenAttributes(node.properties(), node.type().local(), node.location());
            if (!node.text().isBlank()) add(node.location(), "Screen element cannot contain text content.");

            int roots = 0;
            for (UiProperty property : node.properties()) {
                if (!isElementForm(property)) continue;
                String shown = node.type().local() + "." + property.name().local();
                switch (property.name().local()) {
                    case "Resources" -> {
                    }
                    case "ScaleProvider" -> scaleProvider(property);
                    case "Content" -> {
                        if (property.value() instanceof UiValue.Elements matchedElements12) {
                            for (UiContent item : matchedElements12.content()) {
                                if (item instanceof UiNode child) {
                                    roots++;
                                    node(child, scope);
                                }
                            }
                        }
                    }
                    default -> add(property.location(), "Unknown property element '" + shown + "' on Screen.");
                }
            }
            for (UiNode child : node.children()) {
                roots++;
                node(child, scope);
            }
            if (roots != 1) add(node.location(), "Screen element must contain exactly one root widget.");
        }

        private void scaleProvider(UiProperty property) {
            UiNode provider = null;
            if (property.value() instanceof UiValue.Elements matchedElements13) {
                for (UiContent item : matchedElements13.content()) if (item instanceof UiNode node) provider = node;
            }
            if (provider == null) {
                add(property.location(),
                        "Screen.ScaleProvider must contain one provider element: Fixed, Mutable, Unity or Identity.");
                return;
            }
            Map<String, ScreenConfig.Attr> attributes = screenAttributes(provider.properties(),
                    "Screen.ScaleProvider." + provider.type().local(), provider.location());
            attributes.putIfAbsent("scaleProvider", new ScreenConfig.Attr("scaleProvider",
                    provider.type().local(), provider.location()));
            readScreenConfig(attributes);
        }

        private Map<String, ScreenConfig.Attr> screenAttributes(List<UiProperty> properties, String owner,
                                                                SourceLocation at) {
            Map<String, ScreenConfig.Attr> values = new LinkedHashMap<>();
            for (UiProperty property : properties) {
                if (isElementForm(property)) continue;
                boolean known = property.owner() == null && property.name().namespace().isEmpty()
                        && ScreenConfig.ATTRIBUTE_NAMES.contains(property.name().local());
                if (!known) {
                    if (strictAttributes) {
                        add(property.location(), "Unknown attribute '" + property.displayName() + "' on " + owner + ".");
                    }
                } else if (property.value() instanceof UiValue.Literal matchedLiteral14) {
                    values.put(property.name().local(),
                            new ScreenConfig.Attr(property.displayName(), matchedLiteral14.text(), property.location()));
                } else {
                    add(property.location(), "Screen attribute '" + property.name().local() + "' must be plain text.");
                }
            }
            if (owner.equals("Screen") || SCREEN_NAMES.contains(ScreenConfig.normalize(owner)))
                readScreenConfig(values);
            return values;
        }

        private void readScreenConfig(Map<String, ScreenConfig.Attr> attributes) {
            try {
                ScreenConfig.read(attributes);
            } catch (XamlLoadException failure) {
                problems.addAll(failure.diagnostics());
            }
        }

        /**
         * Ошибка разбора стиля вместе с позицией: проверка собирает все проблемы, а не останавливается на первой.
         */
        private static final class StyleProblem extends RuntimeException {
            private final SourceLocation at;

            private StyleProblem(SourceLocation at, String message) {
                super(message);
                this.at = at;
            }
        }
    }
}
