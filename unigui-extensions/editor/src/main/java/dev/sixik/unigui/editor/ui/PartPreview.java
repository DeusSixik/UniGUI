package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.FocusLostEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.style.StyleKeyRegistry;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.impl.widget.StyleTrace;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.IndexedParts;
import dev.sixik.unigui.widgets.containers.CompositeControl;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.bind.XamlObservableValue;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Inspector;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.*;
import java.util.function.Consumer;

/** Состояние и источники свойств выбранного контрола на холсте Designer. */
final class PartPreview {
    private static final StyleKeyRegistry KEYS = StyleKeyRegistry.builtIns();
    private final Map<String, Label> labels = new LinkedHashMap<>();
    private final Map<String, Consumer<String>> defaults = new HashMap<>();
    private final Set<String> expanded = new HashSet<>();
    private final List<XamlObservableValue<?>> bindings = new ArrayList<>();
    private Map<String, Inspector.StyleSetter> setters = Map.of();
    private EditorSession session;
    private UiNode node;
    private TypeInfo<?> type;
    private List<StylePart> parts = List.of();
    private WidgetBase widget;
    private WidgetBase target;
    private int partIndex;
    private int itemIndex;
    private int columnIndex;
    private int columns;
    private HBox columnRow;
    private TextField column;
    private Label columnTotal;
    private TextField item;
    private Label total;
    private ComboBox stateChoice;
    private int count = -1;
    private WidgetState forced;
    private WidgetState displayed;
    private long version;
    private boolean detailsChanged;

    void clear() {
        releaseTarget();
        widget = null;
        partIndex = itemIndex = columnIndex = columns = 0;
        columnRow = null;
        column = null;
        columnTotal = null;
        stateChoice = null;
        item = null;
        total = null;
        count = -1;
        forced = null;
        displayed = null;
        node = null;
        session = null;
        expanded.clear();
        setters = Map.of();
        bindings.clear();
        type = null;
        parts = List.of();
        labels.clear();
        defaults.clear();
    }

    void bind(EditorSession owner, UiNode selection, boolean single) {
        if (session != owner || node != selection || !single) clear();
        if (!single) return;
        session = owner;
        node = selection;
        type = owner.schema().type(node.type()).orElse(null);
        parts = type == null ? List.of() : type.styleParts();
        setters = Inspector.styleSetters(session, node);
        labels.clear();
        bindings.clear();
        defaults.clear();
        displayed = null;
    }

    boolean available() {
        return !parts.isEmpty();
    }

    List<StylePart> parts() {
        return parts;
    }

    String group(String attribute) {
        for (StylePart part : parts) {
            for (var property : part.properties()) {
                if (property.attribute().equals(attribute) || attribute.equals(property.activeAttribute())) return part.name();
            }
        }
        return null;
    }

    Label source(String attribute) {
        if (group(attribute) == null) {
            if (node == null || type == null) return null;
            var setter = setters.get(attribute);
            var property = node.property(attribute).orElseGet(() -> setter == null ? null
                    : setter.setter().property("Value").orElse(null));
            if (property == null || !(property.value() instanceof UiValue.Extension use)
                    || !use.name().local().equals("StaticResource")) return null;
            var preview = session.previewWidget(node);
            String text = preview == null ? null : readText(type, preview, attribute);
            var source = EditorStyles.caption(MarkupExtensions.write(use) + " · " + (text == null ? "No preview" : text)).wrap(true);
            source.id("inspector.source." + attribute);
            source.layout(s -> s.widthPercent(100).flexShrink(0));
            return source;
        }
        Label label = EditorStyles.caption("").wrap(true);
        label.id("inspector.source." + attribute);
        label.layout(s -> s.widthPercent(100).flexShrink(0));
        label.on(PointerPressedEvent.TYPE, event -> {
            if (event.button() != PointerButton.PRIMARY || widget == null) return;
            if (!expanded.add(attribute)) expanded.remove(attribute);
            detailsChanged = true;
            refresh();
            event.cancel();
        });
        labels.put(attribute, label);
        return label;
    }

    void onDefault(String attribute, Consumer<String> update) {
        defaults.put(attribute, update);
    }

    private void releaseTarget() {
        if (target instanceof IndexedParts.Preview view) view.clearPartPreview();
        if (target instanceof StylePart.Preview previous) previous.previewStyleState(null);
        target = null;
        displayed = null;
    }

    private static HBox row(String name, ComboBox combo) {
        var row = new HBox();
        row.layout(s -> s.widthPercent(100).flexShrink(0).height(EditorStyles.ROW_HEIGHT));
        var title = EditorStyles.caption(name);
        title.layout(s -> s.width(90).flexShrink(0));
        row.addChild(title);
        combo.layout(s -> s.width(10).flexGrow(1).minWidth(0));
        row.addChild(combo);
        return row;
    }

    Widget controls() {
        var box = new VBox();
        box.layout(s -> s.widthPercent(100).flexShrink(0));
        stateChoice = new ComboBox();
        stateChoice.id("inspector.partState");
        count = -1;
        if (IndexedParts.class.isAssignableFrom(type.javaType())) {
            var part = new ComboBox();
            part.id("inspector.part");
            part.items(parts.stream().map(StylePart::name).toList());
            part.silentSelectedIndex(partIndex);
            var choose = row("Preview part", part);
            item = indexField("inspector.partIndex", false);
            choose.addChild(item);
            total = EditorStyles.caption("");
            total.layout(s -> s.flexShrink(0));
            choose.addChild(total);
            choose.applyQueuedMutations();
            box.addChild(choose);
            boolean ports = parts.contains(StylePart.GRAPH_PORT);
            if (ports || parts.contains(StylePart.TABLE_CELL)) {
                columnRow = new HBox();
                columnRow.layout(s -> s.widthPercent(100).flexShrink(0).height(EditorStyles.ROW_HEIGHT));
                Label title = EditorStyles.caption(ports ? "Port" : "Column");
                title.layout(s -> s.width(90).flexShrink(0));
                columnRow.addChild(title);
                column = indexField("inspector.partColumn", true);
                columnRow.addChild(column);
                columnTotal = EditorStyles.caption("");
                columnRow.addChild(columnTotal);
                columnRow.applyQueuedMutations();
                box.addChild(columnRow);
            }
            part.onSelectionChanged(event -> {
                if (part.selectedIndex() < 0) return;
                partIndex = part.selectedIndex();
                itemIndex = columnIndex = 0;
                forced = null;
                displayed = null;
                count = -1;
                updateChoices();
                refresh();
            });
        }
        updateChoices();
        stateChoice.onSelectionChanged(event -> {
            forced = stateChoice.selectedIndex() <= 0 ? null : WidgetState.valueOf(stateChoice.selectedItem());
            displayed = null;
            refresh();
        });
        var stateRow = row("Preview state", stateChoice);
        stateRow.applyQueuedMutations();
        box.addChild(stateRow);
        box.applyQueuedMutations();
        return box;
    }

    private TextField indexField(String id, boolean horizontal) {
        var field = new TextField();
        field.id(id);
        field.layout(s -> s.width(44).flexShrink(0));
        field.onTextChanged(event -> {
            // Ввод с единицы без построения списка всех виртуальных строк.
            try {
                int next = Integer.parseInt(field.text()) - 1;
                if (next < 0 || next >= (horizontal ? columns : count)
                        || next == (horizontal ? columnIndex : itemIndex)) return;
                if (horizontal) columnIndex = next;
                else itemIndex = next;
                displayed = null;
                refresh();
            } catch (NumberFormatException ignored) {
                // При вводе номера поле может временно быть пустым.
            }
        });
        field.on(FocusLostEvent.TYPE, event -> syncItem());
        return field;
    }

    private void syncItem() {
        if (item != null) item.text(count <= 0 ? "" : Integer.toString(itemIndex + 1));
        if (column != null) column.text(columns <= 0 ? "" : Integer.toString(columnIndex + 1));
    }

    private void updateChoices() {
        var names = new ArrayList<String>();
        names.add("Live");
        for (var state : parts.get(partIndex).states()) {
            if (item != null || parts.stream().allMatch(part -> part.states().contains(state))) names.add(state.name());
        }
        stateChoice.items(names);
        stateChoice.silentSelectedIndex(forced == null ? 0 : names.indexOf(forced.name()));
    }

    void refresh() {
        if (!available()) return;
        Widget current = session.previewWidget(node);
        if (widget != current) {
            releaseTarget();
            widget = current instanceof WidgetBase base ? base : null;
            displayed = null;
        }
        if (widget == null) {
            bindings.clear();
            labels.forEach((name, label) -> {
                String expression = expression(name);
                label.text(expression == null ? "No preview" : expression + " · No preview");
            });
            return;
        }
        updateState();
    }

    void updateState() {
        if (widget == null) return;
        WidgetBase current = widget;
        if (widget instanceof IndexedParts.Preview view && target == view && displayed != null
                && forced != null && !view.previewingPart()) {
            // Удаление или замена строки завершает предпросмотр в самом контроле.
            forced = null;
            stateChoice.silentSelectedIndex(0);
            displayed = null;
        }
        StylePart selected = parts.get(partIndex);
        if (widget instanceof IndexedParts indexed) {
            int size = indexed.partCount(selected);
            int index = Math.max(0, Math.min(itemIndex, size - 1));
            int width = size > 0 && widget instanceof IndexedParts.Preview view ? view.partColumns(selected, index) : 0;
            if (size != count || columns != width) {
                displayed = null;
                count = size;
                columns = width;
                itemIndex = index;
                item.visible(size > 1);
                total.visible(size != 1);
                total.text(size == 0 ? "Empty" : " / " + size);
                if (columnRow != null) {
                    columnIndex = Math.max(0, Math.min(columnIndex, columns - 1));
                    columnRow.visible(width > 0);
                    columnTotal.text(" / " + width);
                }
                syncItem();
            }
            if (widget instanceof CompositeControl<?> composite) current = composite.partWidget(selected, itemIndex);
            else if (count == 0 || selected == StylePart.GRAPH_PORT && width == 0) current = null;
        }
        if (current != target) {
            releaseTarget();
            target = current;
        }
        if (displayed == null) {
            stateChoice.enabled(target instanceof StylePart.Preview || target instanceof IndexedParts.Preview);
            if (target instanceof IndexedParts.Preview view) view.previewPart(selected, itemIndex, columnIndex, forced);
            else if (target instanceof StylePart.Preview preview) preview.previewStyleState(forced);
        }
        long stamp = widget.currentRenderStyleVersion();
        for (int i = 0; i < bindings.size(); i++) {
            stamp = stamp * 31 + System.identityHashCode(bindings.get(i).get());
        }
        WidgetState state = partState(selected);
        if (widget instanceof IndexedParts) {
            for (int i = 0; i < parts.size(); i++) {
                stamp = stamp * 131 + partState(parts.get(i)).mask();
            }
        }
        if (displayed == state && stamp == version && !detailsChanged) return;
        detailsChanged = false;
        displayed = state;
        version = stamp;
        bindings.clear();
        for (StylePart part : parts) {
            WidgetBase child = widget instanceof CompositeControl<?> composite ? partWidget(composite, part) : widget;
            WidgetState partState = partState(part);
            for (var property : part.properties()) {
                String active = property.attributeFor(partState);
                for (String attribute : property.attributes()) {
                    Label label = labels.get(attribute);
                    if (label == null) continue;
                    String text = active.equals(attribute) ? describe(part, property, attribute, child, partState) : "Inactive · " + active;
                    if (attribute.equals("backgroundVisible")) {
                        text = node.attributeText("backgroundKind", "").equalsIgnoreCase("none")
                                ? "Local · backgroundKind=none (off)\nVisible · " + text : "Visible · " + text;
                    }
                    label.text(!active.equals(attribute) ? text : text + (expanded.contains(attribute) ? "  ▴" : "  ▾"));
                }
            }
        }
    }

    private int indexFor(StylePart part, int size) {
        boolean header = part == StylePart.TABLE_HEADER;
        boolean choosingHeader = parts.get(partIndex) == StylePart.TABLE_HEADER;
        int index = header == choosingHeader ? itemIndex : header ? columnIndex : 0;
        return index < size ? index : 0;
    }

    private int columnFor(StylePart part) {
        if (part == StylePart.TABLE_CELL && parts.get(partIndex) == StylePart.TABLE_HEADER) return itemIndex;
        return part == StylePart.TABLE_CELL || part == StylePart.GRAPH_PORT ? columnIndex : 0;
    }

    private WidgetState partState(StylePart part) {
        if (widget instanceof IndexedParts.Preview view) {
            int size = view.partCount(part);
            return size == 0 ? WidgetState.NORMAL : view.partState(part, indexFor(part, size), columnFor(part));
        }
        if (widget instanceof CompositeControl<?> composite) {
            var child = partWidget(composite, part);
            if (child != null) return child.activeState();
        }
        return widget.activeState();
    }

    private WidgetBase partWidget(CompositeControl<?> composite, StylePart part) {
        return composite.partWidget(part, composite.partCount(part) > 1 ? itemIndex : 0);
    }

    private String describe(StylePart part, StylePart.Property property, String attribute,
                            WidgetBase child, WidgetState state) {
        StyleTrace trace = expanded.contains(attribute) ? widget.traceStyle(property.key(), state) : null;
        var sources = widget instanceof CompositeControl<?> composite && child != null
                ? composite.explainPart(property.key(), child)
                : trace == null ? widget.explainStyle(property.key(), state) : trace.sources();
        var codec = KEYS.descriptor(property.key()).orElse(null);
        Object effective = sources.isEmpty() ? null : sources.get(0).value();
        if (effective == null && widget instanceof IndexedParts.Preview view) {
            effective = view.partFallback(property.key(), indexFor(part, view.partCount(part)), columnFor(part), state);
        }
        if (effective == null) effective = localValue(type, widget, attribute);
        String formatted = effective == null ? "Auto" : codec == null ? String.valueOf(effective) : codec.format(effective);
        if (node.property(attribute).isEmpty()) {
            var update = defaults.get(attribute);
            if (update != null && (effective != null || property.key().type() == Float.class)) update.accept(formatted);
        }
        StringJoiner chain = new StringJoiner("\n");
        String expression = expression(attribute);
        boolean instance = false;
        var setter = setters.get(attribute);
        for (var source : sources) {
            String layer = source.layer();
            if (layer.equals("Instance")) {
                if (source.owner() != widget) layer = "Part";
                else {
                    instance = true;
                    layer = node.property(attribute).isPresent() ? "Local"
                            : setter != null ? "Style " + setter.style() : "Instance";
                    if (expression != null) layer += " " + expression;
                    if (attribute.equals("backgroundVisible") && Boolean.FALSE.equals(source.value())) layer += " (off)";
                }
            }
            if (source.owner() != widget && source.owner().id() != null && !source.owner().id().isEmpty()) {
                layer += " #" + source.owner().id();
            }
            if (source.rule() != null && source.rule() != WidgetState.NORMAL) layer += " " + source.rule().name();
            String value = codec == null ? String.valueOf(source.value()) : codec.format(source.value());
            String prefix = chain.length() == 0 ? "" : trace == null ? "↳ " : "Overridden · ";
            chain.add(prefix + layer + " · " + value);
            if (trace != null && setter != null && source.owner() == widget && source.layer().equals("Instance")
                    && node.property(attribute).isPresent()) {
                chain.add("Overridden · Style " + setter.style() + " · " + setter.setter().attributeText("Value", ""));
            }
        }
        if (sources.isEmpty()) chain.add("Default · " + formatted);
        if (expression != null && !instance) chain.add(expression + " · Not applied");
        if (trace != null) {
            chain.add("State · " + state.name());
            for (var skipped : trace.skipped()) {
                var source = skipped.source();
                String reason = switch (skipped.reason()) {
                    case STATE -> "inactive state";
                    case LESS_SPECIFIC -> "less specific";
                    case STATE_ORDER -> "equal specificity, lower priority";
                    case SCOPE -> "blocked by styleScope" + (skipped.condition() == null || skipped.condition().isEmpty()
                            ? "" : " #" + skipped.condition());
                    case CLASS -> "requires class " + skipped.condition();
                    case STYLE_ID -> "requires styleId " + skipped.condition();
                    case UNBOUND -> "style not selected";
                };
                String owner = source.owner() == widget || source.owner().id() == null || source.owner().id().isEmpty()
                        ? "" : " #" + source.owner().id();
                String value = codec == null ? String.valueOf(source.value()) : codec.format(source.value());
                chain.add(source.layer() + owner + " " + source.rule() + " · " + value + " · " + reason);
            }
        }
        return chain.toString();
    }

    Inspector.StyleSetter setter(String attribute) {
        return setters.get(attribute);
    }

    private String expression(String attribute) {
        var setter = setters.get(attribute);
        var property = node.property(attribute).orElseGet(() -> setter == null ? null
                : setter.setter().property("Value").orElse(null));
        if (property == null || !(property.value() instanceof UiValue.Extension use)) return null;
        if (use.name().local().equals("Binding") && use.argument("Path", 0) instanceof UiValue.Literal path) {
            var source = session.previewBinding(path.text().trim()).orElse(null);
            if (source == null) return MarkupExtensions.write(use) + " (missing source)";
            Class<?> expected = type.property(attribute).orElseThrow().bindingType();
            if (expected != null && !expected.isAssignableFrom(source.valueType())) {
                return MarkupExtensions.write(use) + " (expected " + expected.getSimpleName()
                        + ", got " + source.valueType().getSimpleName() + ")";
            }
            if (widget != null && !bindings.contains(source)) bindings.add(source);
        }
        return MarkupExtensions.write(use);
    }

    private static <T extends Widget> String readText(TypeInfo<T> type, Widget widget, String property) {
        var info = type.property(property).orElse(null);
        if (info == null || !info.readable() || !type.javaType().isInstance(widget)) return null;
        return info.readText(type.javaType().cast(widget));
    }

    private static <T extends Widget> Object localValue(TypeInfo<T> type, Widget widget, String property) {
        return type.property(property).orElseThrow().get(type.javaType().cast(widget));
    }
}
