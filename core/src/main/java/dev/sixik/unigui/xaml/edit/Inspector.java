package dev.sixik.unigui.xaml.edit;

import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.schema.*;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Модель панели свойств: что показать для выбранного узла.
 *
 * <p>Модель строится из схемы типа и текущего состояния узла. Она ничего не меняет: правки идут через
 * {@link Edits}, чтобы попадать в историю отмены.</p>
 */
public final class Inspector {
    private static final List<String> CATEGORY_ORDER =
            List.of("Common", "Layout", "Parent slot", "Container", "Appearance", "Content", "Behavior", "Assets", "Inactive layout");
    private static final Set<String> ID_NAMES = Set.of("id", "name", "Name");

    private Inspector() {
    }

    /**
     * Осматривает узел.
     *
     * @param schema реестр типов
     * @param node   узел
     * @return модель панели; для неизвестного типа содержит только {@code unknown}
     */
    public static Inspection inspect(Schema schema, UiNode node) {
        return inspect(schema, node, null, null);
    }

    /** Shows the controls applicable in the document and keeps inactive declarations editable. */
    public static Inspection inspect(EditorSession session, UiNode node) {
        return inspect(session, node, null);
    }

    /**
     * Supplies checks for placement changes that do not edit the document. Discard the checks
     * when the selection or document changes and rebuild the rows when any check returns true.
     */
    public static Inspection inspect(EditorSession session, UiNode node, Consumer<BooleanSupplier> watch) {
        return inspect(session.schema(), node, LayoutPlacement.find(session, node), watch);
    }

    /** Reads one named style setter without building the panel or applying a local override. */
    public static String styleValue(EditorSession session, UiNode node, String name) {
        if (node.property("Style").isEmpty()) return null;
        var placement = LayoutPlacement.find(session, node);
        return placement == null ? null : placement.inherited(name);
    }

    /** Исходный Setter стиля документа. Нужен для перехода к объявлению после правок текста. */
    public record StyleSetter(String style, UiNode setter) {}

    /**
     * Возвращает действующие объявления именованного стиля до наложения локальных атрибутов.
     * Берёт результат разрешения BasedOn у загрузчика, включая затенение ресурсов во вложенных областях.
     */
    public static Map<String, StyleSetter> styleSetters(EditorSession session, UiNode node) {
        if (node.property("Style").isEmpty()) return Map.of();
        var placement = LayoutPlacement.find(session, node);
        if (placement == null || placement.setters().isEmpty()) return Map.of();
        Map<String, UiValue> effective = new HashMap<>();
        for (var setter : placement.setters()) effective.put(setter.name(), setter.value());
        Map<String, StyleSetter> result = new LinkedHashMap<>();
        var path = NodePath.find(session.document(), node).orElseThrow();
        while (true) {
            UiNode owner = path.resolve(session.document()).orElseThrow();
            for (var entry : NodePath.nodesAt(owner, "Resources")) {
                if (!entry.type().local().equals("Style")) continue;
                String key = entry.properties().stream().filter(p -> p.name().local().equals("Key"))
                        .map(p -> MarkupExtensions.write(p.value())).findFirst().orElse("");
                for (var setter : entry.children()) {
                    var value = setter.property("Value").orElse(null);
                    if (value == null) continue;
                    String name = setter.attributeText("Property", "").trim();
                    // StyleDef сохраняет исходный UiValue. Одинаковый текст в другом стиле не совпадёт.
                    if (effective.get(name) == value.value()) result.put(name, new StyleSetter(key, setter));
                }
            }
            if (path.isRoot() || result.size() == placement.setters().size()) break;
            path = path.parent();
        }
        return Map.copyOf(result);
    }

    private static Inspection inspect(Schema schema, UiNode node, LayoutPlacement placement, Consumer<BooleanSupplier> watch) {
        TypeInfo<?> type = schema.type(node.type()).orElse(null);
        if (type == null) {
            return new Inspection(node, false, node.type().qualified(), node.type().qualified(), "Unknown", "",
                    List.of(), List.of(), new ArrayList<>(node.properties()));
        }
        return build(node, type, placement, watch);
    }

    private static <T extends dev.sixik.unigui.api.widget.Widget> Inspection build(
            UiNode node, TypeInfo<T> type, LayoutPlacement placement, Consumer<BooleanSupplier> watch) {
        Set<String> described = new java.util.HashSet<>();
        List<PropertyView> properties = new ArrayList<>();
        Set<String> inactive = placement == null ? Set.of() : inactiveLayout(placement, type, watch);
        var parent = placement == null || placement.absolute() ? TypeInfo.ContentLayout.OTHER : placement.parent();
        if (watch != null && placement != null && placement.live() != null && !placement.absolute()) {
            watch.accept(() -> parent != placement.parent());
        }
        for (PropertyInfo<? super T, ?> info : type.properties()) {
            described.add(info.name());
            UiProperty current = info.name().equals("id") ? idProperty(node) : attribute(node, info.name());
            var role = inactive.contains(info.name()) ? TypeInfo.LayoutRole.INACTIVE
                    : placement == null ? TypeInfo.LayoutRole.GENERAL : type.layoutRoleIn(info, parent);
            if (role == TypeInfo.LayoutRole.INACTIVE && current == null) continue;
            String category = switch (role) {
                case SLOT -> "Parent slot";
                case CONTAINER -> "Container";
                case INACTIVE -> "Inactive layout";
                case GENERAL -> info.category();
            };
            String text = current == null ? null : MarkupExtensions.write(current.value());
            properties.add(new PropertyView(info.name(), info.displayName(), category, info.kind(),
                    info.defaultValue(), info.description(), text, info.bindable(),
                    current == null ? null : problem(info, current), options(info),
                    placement == null ? null : placement.inherited(info.name())));
        }

        List<SlotView> slots = new ArrayList<>();
        for (SlotInfo<T> slot : type.slots()) {
            described.add(slot.name());
            int count = 0;
            for (UiProperty property : node.properties()) {
                if (property.name().local().equals(slot.name()) && property.value() instanceof UiValue.Elements) {
                    count += NodePath.nodesAt(node, slot.name()).size();
                }
            }
            slots.add(new SlotView(slot.name(), slot.description(), slot.single(), count));
        }

        List<UiProperty> unknown = new ArrayList<>();
        for (UiProperty property : node.properties()) {
            boolean idAlias = property.owner() == null && ID_NAMES.contains(property.name().local());
            boolean style = property.owner() == null && property.name().namespace().isEmpty()
                    && property.name().local().equals("Style") && property.form() == UiProperty.Form.ATTRIBUTE;
            if (idAlias || style || property.name().local().equals("Resources")) continue;
            if (property.name().local().equals(dev.sixik.unigui.xaml.TextRuns.MEMBER)
                    && dev.sixik.unigui.xaml.TextRuns.supported(type.javaType()) && property.value() instanceof UiValue.Elements) continue;
            boolean known = property.owner() == null && property.name().namespace().isEmpty()
                    && described.contains(property.name().local());
            boolean slot = property.value() instanceof UiValue.Elements && described.contains(property.name().local());
            boolean elementForm = property.form() == UiProperty.Form.ELEMENT
                    && (described.contains(property.name().local())
                    || described.contains(Character.toLowerCase(property.name().local().charAt(0))
                    + property.name().local().substring(1)));
            // Параметры шейдера фона (Shader.Tint) схема создаёт по имени, а инспектор показывает их в группе фона.
            boolean shader = property.owner() != null
                    && property.owner().local().equals(dev.sixik.unigui.xaml.schema.ShaderParameterProperties.OWNER)
                    && type.property(property.displayName()).isPresent();
            if (!known && !slot && !elementForm && !shader) unknown.add(property);
        }
        return new Inspection(node, true, type.name().local(), type.displayName(), type.category(),
                type.description(), properties, slots, unknown);
    }

    private static final Set<String> INSETS = Set.of("left", "right", "top", "bottom");
    private static final Set<String> GRID_ONLY = Set.of("gridCellWidth", "gridCellHeight", "gridColumns", "columnGap");

    private static VirtualListView.ViewMode previewMode(LayoutPlacement placement, String path) {
        if (path != null && !placement.session().hasPreviewBinding(path, VirtualListView.ViewMode.class)) return null;
        return placement.session().previewWidget(placement.node()) instanceof VirtualListView list ? list.viewMode() : null;
    }

    private static boolean fixedColumns(LayoutPlacement placement, String path, boolean fallback) {
        if (path != null && !placement.session().hasPreviewBinding(path, Integer.class)) return false;
        return placement.session().previewWidget(placement.node()) instanceof VirtualListView list
                ? list.configuredGridColumns() > 0 : fallback;
    }

    private static boolean fixedColumns(LayoutPlacement placement, Consumer<BooleanSupplier> watch) {
        String path = placement.bindingPath("gridColumns");
        String text = placement.value(placement.node(), "gridColumns", "0").trim();
        boolean declared;
        try {
            declared = path == null && Integer.parseInt(text) > 0;
        } catch (NumberFormatException unresolved) {
            return false;
        }
        boolean fixed = fixedColumns(placement, path, declared);
        if (watch != null) watch.accept(() -> fixed != fixedColumns(placement, path, declared));
        return fixed;
    }

    private static Set<String> inactiveLayout(LayoutPlacement placement, TypeInfo<?> type, Consumer<BooleanSupplier> watch) {
        UiNode node = placement.node();
        boolean staticPosition = placement.value(node, "position", "").trim().equalsIgnoreCase("static");
        Set<String> inactive = Set.of();
        if (VirtualListView.class.isAssignableFrom(type.javaType())) {
            String mode = placement.value(node, "viewMode", "").trim();
            // Use the actual widget so OneTime bindings keep the value captured on load.
            if (mode.startsWith("{") || mode.isEmpty()) {
                String path = placement.bindingPath("viewMode");
                var live = previewMode(placement, path);
                if (watch != null) watch.accept(() -> live != previewMode(placement, path));
                if (live != null) mode = live.name();
            }
            if (mode.isEmpty() && node.property("Style").isEmpty() && node.property("style").isEmpty()
                    && node.property("class").isEmpty() && node.property("styleClass").isEmpty()) mode = "list";
            if (mode.equalsIgnoreCase("list")) inactive = GRID_ONLY;
            else if (mode.equalsIgnoreCase("grid")) inactive = fixedColumns(placement, watch)
                    ? Set.of("itemHeight", "gridCellWidth") : Set.of("itemHeight");
        }
        if (!staticPosition) return inactive;
        if (inactive.isEmpty()) return INSETS;
        Set<String> combined = new HashSet<>(INSETS);
        combined.addAll(inactive);
        return combined;
    }

    /**
     * Допустимые значения: константы перечисления в записи документа или {@code true}/{@code false}.
     */
    private static List<String> options(PropertyInfo<?, ?> info) {
        Class<?> type = info.valueType();
        if (type == Boolean.class) return List.of("true", "false");
        if (!type.isEnum()) return List.of();
        List<String> options = new ArrayList<>();
        for (Object constant : type.getEnumConstants()) options.add(info.converter().format(constant));
        return options;
    }

    private static UiProperty attribute(UiNode node, String name) {
        for (UiProperty property : node.properties()) {
            if (property.owner() == null && property.name().namespace().isEmpty()
                    && property.name().local().equals(name)) {
                return property;
            }
        }
        return null;
    }

    private static UiProperty idProperty(UiNode node) {
        for (UiProperty property : node.properties()) {
            if (property.owner() == null && ID_NAMES.contains(property.name().local())) return property;
        }
        return null;
    }

    /**
     * Некорректное значение находится тем же конвертером, что и при загрузке, но без создания виджета.
     */
    private static String problem(PropertyInfo<?, ?> info, UiProperty current) {
        if (!(current.value() instanceof UiValue.Literal matchedLiteral1) || info.name().equals("id")) return null;
        try {
            info.convert(matchedLiteral1.text(), LoadContext.DEFAULT);
            return null;
        } catch (RuntimeException failure) {
            return failure.getMessage();
        }
    }

    /**
     * Одно свойство в панели.
     *
     * @param name         имя в документе
     * @param displayName  заголовок
     * @param category     категория для группировки
     * @param kind         тип редактора значения
     * @param defaultValue значение по умолчанию текстом; пустая строка, если не задано
     * @param description  подсказка
     * @param valueText    значение в документе или {@code null}, если свойство не задано
     * @param bindable     {@code true}, если можно привязать к источнику данных
     * @param problem      почему текущее значение некорректно, или {@code null}
     * @param options      допустимые значения для перечислений и логических свойств, иначе пустой список
     * @param styleValue   значение из именованного стиля до локальной правки или {@code null}
     */
    public record PropertyView(String name, String displayName, String category, ValueKind kind,
                               String defaultValue, String description, String valueText, boolean bindable,
                               String problem, List<String> options, String styleValue) {
        public PropertyView {
            options = List.copyOf(options);
        }

        public PropertyView(String name, String displayName, String category, ValueKind kind,
                            String defaultValue, String description, String valueText, boolean bindable,
                            String problem, List<String> options) {
            this(name, displayName, category, kind, defaultValue, description, valueText, bindable, problem, options, null);
        }

        /** Value shown when the local declaration is removed. */
        public String fallbackValue() {
            return styleValue == null ? defaultValue : styleValue;
        }

        /**
         * @return {@code true}, если свойство явно задано в документе
         */
        public boolean set() {
            return valueText != null;
        }
    }

    /**
     * Слот с вложенными виджетами.
     *
     * @param name        имя после точки
     * @param description описание
     * @param single      {@code true}, если принимает ровно один виджет
     * @param count       сколько узлов в слоте сейчас
     */
    public record SlotView(String name, String description, boolean single, int count) {
    }

    /**
     * Результат осмотра узла.
     *
     * @param node        осмотренный узел
     * @param known       {@code true}, если тип есть в схеме
     * @param typeName    имя типа в документе
     * @param displayName заголовок типа
     * @param category    категория типа
     * @param description описание типа
     * @param properties  все свойства типа, включая незаданные (для известных типов)
     * @param slots       слоты типа
     * @param unknown     свойства, записанные в документе, но не описанные схемой (сохраняются при записи)
     */
    public record Inspection(UiNode node, boolean known, String typeName, String displayName, String category,
                             String description, List<PropertyView> properties, List<SlotView> slots,
                             List<UiProperty> unknown) {
        private static int rank(String category) {
            int index = CATEGORY_ORDER.indexOf(category);
            return index < 0 ? CATEGORY_ORDER.size() : index;
        }

        /**
         * Свойства по категориям в привычном порядке: Common, Layout, Appearance, Content, Behavior, Assets,
         * затем остальные по алфавиту.
         *
         * @return упорядоченное отображение категория → свойства
         */
        public Map<String, List<PropertyView>> byCategory() {
            Map<String, List<PropertyView>> grouped = new LinkedHashMap<>();
            properties.stream()
                    .sorted(Comparator.comparingInt((PropertyView p) -> rank(p.category())).thenComparing(PropertyView::category))
                    .forEach(property -> grouped.computeIfAbsent(property.category(), key -> new ArrayList<>()).add(property));
            return grouped;
        }

        /**
         * Находит свойство по имени.
         *
         * @param name имя в документе
         * @return представление или {@code null}
         */
        public PropertyView property(String name) {
            for (PropertyView property : properties) if (property.name().equals(name)) return property;
            return null;
        }
    }
}
