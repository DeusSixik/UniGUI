package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.FocusLostEvent;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.utils.reactive.SignalSubscription;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.NumberField;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Binds editable fields and custom sections to a shared selection. A property reads every selected item
 * to distinguish shared and mixed values, and an edit writes the value to each selected item.
 *
 * @param <T> inspected model item
 */
@AiDoc(summary = "Typed properties and custom sections for editor selections.",
        purpose = "Describe a property with a label, getter and optional setter. Bind it to a Field adapter or use the built-in numberField adapter. Use observe(selection) to follow a shared selection and close the returned subscription on disposal. refresh() reads the model after external changes. A focus edit can begin a model transaction with onBeginEdit and finish on focus loss or finishEdit().",
        related = {"EditorSelection", "EditorHistory", "TerrainEditorScreen"},
        examples = @AiDoc.Example(title = "Bind a numeric property", code = EditorInspector.EXAMPLE))
@WikiPage(title = "EditorInspector", slug = "editor-inspector", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.editor-inspector.summary>", order = 60)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.editor-inspector.overview>", order = 10)
@WikiLink(label = "EditorSelection", target = "page:editor-selection")
@WikiLink(label = "EditorHistory", target = "page:editor-history")
@WikiLink(label = "Terrain Editor Demo", target = "page:terrain-editor-demo")
@WikiExample(title = "Bind a numeric property", code = EditorInspector.EXAMPLE)
public final class EditorInspector<T> {
    /**
     * Shared documentation example binding a node's existing port value.
     */
    static final String EXAMPLE = """
            EditorInspector<NodeGraphItem> inspector = new EditorInspector<>();
            VBox section = inspector.section("Height Scale");
            inspector.addProperty(section, new EditorInspector.Property<>("Multiplier",
                    node -> ((Number) node.value("multiplier")).doubleValue(),
                    (node, value) -> node.value("multiplier", value)),
                    EditorInspector.numberField(EditorTheme.unity().numberField().range(0, 3).step(0.05)));
            SignalSubscription subscription = inspector.observe(selection);
            // Call subscription.close() when the inspector is discarded.
            """;
    /**
     * Standard layout for sections. Editors can also mount bound fields in their own UI.
     */
    private final VBox content = new VBox();
    /**
     * Appearance of the inspector's built-in captions.
     */
    private final EditorTheme theme;
    /**
     * Refresh callbacks for the retained property fields.
     */
    private final List<Runnable> fields = new ArrayList<>();
    /**
     * Widgets used as property inputs.
     */
    private final List<Widget> inputs = new ArrayList<>();
    /**
     * Active model item and full batch currently inspected.
     */
    private EditorSelection.State<T> selection = new EditorSelection.State<>(List.of(), null);
    /**
     * Global editing permission for bound properties.
     */
    private boolean editable = true;
    /**
     * Guards against edit notifications emitted while writing display values.
     */
    private boolean refreshing;
    /**
     * Active field when its edits are grouped by focus.
     */
    private Widget editingField;
    /**
     * Optional callback to finish the active edit.
     */
    private Runnable finish;
    /**
     * Starts an application transaction around a grouped field edit.
     */
    private BiFunction<Widget, List<T>, Runnable> beginEdit = (field, targets) -> null;
    /**
     * Creates an empty inspector using the default editor theme.
     */
    public EditorInspector() {
        this(EditorTheme.unity());
    }
    /**
     * Creates an empty inspector with custom section and property captions.
     *
     * @param theme appearance used for the inspector's standard labels
     */
    public EditorInspector(EditorTheme theme) {
        this.theme = Objects.requireNonNull(theme, "theme");
        content.spacing(8.0f);
        content.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f));
    }

    /**
     * Adapts a number field with the default mixed-value display.
     *
     * @param field number input
     * @return number field adapter displaying a dash for mixed values
     */
    @WikiMethod(order = 20, summary = "Adapts a numeric widget and renders a dash for mixed values.")
    @WikiReturn("the numeric field adapter")
    @AiDoc(order = 20, summary = "Adapts a numeric widget and renders a dash for mixed values.")
    public static Field<Double> numberField(NumberField field) {
        return numberField(field, value -> {
            field.placeholder(value.mixed() ? "\u2014" : "");
            if (value.mixed() || value.value() == null) {
                field.silentValue(Double.NaN);
                field.text("");
            } else {
                field.silentValue(value.value());
            }
        });
    }

    /**
     * Uses a custom numeric presentation while sharing finite-value validation and edit dispatch.
     *
     * @param field   number input
     * @param display paints the input without firing a value edit
     * @return bound field adapter
     */
    public static Field<Double> numberField(NumberField field, Consumer<Value<Double>> display) {
        return new Field<>() {
            @Override
            public Widget widget() {
                return field;
            }

            @Override
            public void display(Value<Double> value) {
                field.enabled(value.editable());
                display.accept(value);
            }

            @Override
            public void onEdit(Consumer<Double> listener) {
                field.onValueChanged(event -> {
                    if (Double.isFinite(event.newValue())) listener.accept(event.newValue());
                });
            }
        };
    }

    /**
     * Exposes the inspector's default section container.
     *
     * @return container holding standard and custom sections
     */
    public VBox content() {
        return content;
    }

    /**
     * Adds a labeled section for property rows and application widgets.
     *
     * @param title section caption
     * @return section container
     */
    public VBox section(String title) {
        VBox section = new VBox();
        section.spacing(4.0f);
        section.layout(style -> style.widthPercent(100.0f));
        section.addChild(theme.inspectorLabel(title, true));
        addSection(section);
        return section;
    }

    /**
     * Mounts a custom widget as a section.
     *
     * @param section custom section to add to the inspector
     */
    public void addSection(Widget section) {
        content.addChild(section);
    }

    /**
     * Adds a labeled row using the provided field.
     *
     * @param section  container receiving a labeled property row
     * @param property descriptor for the model value
     * @param field    field exposing the value
     * @param <V>      value type
     * @return new property row
     */
    @WikiMethod(order = 10, summary = "Adds a property row with a label and a typed field adapter.")
    @WikiReturn("the new property row")
    @AiDoc(order = 10, summary = "Adds a property row with a label and a typed field adapter.")
    public <V> HBox addProperty(VBox section, Property<T, V> property, Field<V> field) {
        HBox row = new HBox();
        row.spacing(6.0f);
        row.layout(style -> style.widthPercent(100.0f).alignItems(Align.CENTER));
        Label label = theme.inspectorLabel(property.label(), false);
        label.layout(style -> style.widthPercent(40.0f));
        row.addChild(label);
        row.addChild(bind(property, field));
        section.addChild(row);
        return row;
    }

    /**
     * Binds an existing widget for placement in any property row or section.
     *
     * @param property getter and optional writer
     * @param field    widget adapter
     * @param <V>      property value type
     * @return bound widget
     * @throws IllegalArgumentException if the widget already has a binding in this inspector
     */
    public <V> Widget bind(Property<T, V> property, Field<V> field) {
        Widget widget = field.widget();
        if (inputs.contains(widget)) throw new IllegalArgumentException("Field is already bound");
        inputs.add(widget);
        Runnable refreshField = () -> display(property, field);
        fields.add(refreshField);
        refreshField.run();
        if (property.write() != null) {
            field.onEdit(value -> apply(property, widget, value));
            widget.on(FocusLostEvent.TYPE, event -> {
                if (editingField == widget) finishEdit();
            });
        }
        return widget;
    }

    /**
     * Connects this inspector to an existing selection.
     *
     * @param source shared selection to inspect
     * @return subscription to close when the inspector is discarded
     */
    @WikiMethod(order = 30, summary = "Synchronizes the inspector targets with a shared selection.")
    @WikiReturn("a subscription to close when the view is disposed")
    @AiDoc(order = 30, summary = "Synchronizes the inspector targets with a shared selection.")
    public SignalSubscription observe(EditorSelection<T> source) {
        return source.subscribe(this::setTargets);
    }

    /**
     * Updates the inspected targets and refreshes all fields. The active item must be present in the selection.
     *
     * @param value ordered targets and active item, or an empty selection
     */
    public void setTargets(EditorSelection.State<T> value) {
        Objects.requireNonNull(value, "selection");
        if (value.items().isEmpty() ? value.active() != null
                : value.active() == null || !value.items().contains(value.active())) {
            throw new IllegalArgumentException("Active inspector item must belong to the selection");
        }
        if (!selection.equals(value)) finishEdit();
        selection = value;
        refresh();
    }

    /**
     * Refreshes values after the application model changes.
     */
    @WikiMethod(order = 40, summary = "Reads the current selection's property values from the model.")
    @AiDoc(order = 40, summary = "Reads the current selection's property values from the model.")
    public void refresh() {
        if (refreshing) return;
        refreshing = true;
        try {
            fields.forEach(Runnable::run);
        } finally {
            refreshing = false;
        }
    }

    /**
     * Changes the editing permission for all properties.
     *
     * @param allowed whether bound fields accept new edits
     */
    public void editable(boolean allowed) {
        if (editable == allowed) return;
        finishEdit();
        editable = allowed;
        refresh();
    }

    /**
     * Groups updates from a focused field. The callback is invoked before the first write and returns
     * a commit action, executed when the field loses focus or {@link #finishEdit()} is called.
     *
     * @param handler creates the optional commit action for the field and selected targets
     */
    @WikiMethod(order = 50, summary = "Registers a transaction callback that provides a commit action for a focused field.")
    @AiDoc(order = 50, summary = "Registers a transaction callback that provides a commit action for a focused field.")
    public void onBeginEdit(BiFunction<Widget, List<T>, Runnable> handler) {
        finishEdit();
        beginEdit = Objects.requireNonNull(handler, "handler");
    }

    /**
     * Checks for a grouped edit awaiting completion.
     *
     * @return whether there is an application edit awaiting commit
     */
    public boolean hasPendingEdit() {
        return finish != null;
    }

    /**
     * Commits any grouped field edit.
     */
    public void finishEdit() {
        Runnable commit = finish;
        finish = null;
        editingField = null;
        if (commit != null) commit.run();
    }

    /**
     * Checks if the given widget participates in this inspector.
     *
     * @param widget event target to check
     * @return whether it is a bound field
     */
    public boolean ownsField(Widget widget) {
        return inputs.contains(widget);
    }

    /**
     * Reads the batch and displays the active or mixed value.
     *
     * @param property typed property descriptor
     * @param field    widget adapter
     * @param <V>      value type
     */
    private <V> void display(Property<T, V> property, Field<V> field) {
        List<T> targets = selection.items();
        if (targets.isEmpty()) {
            field.display(new Value<>(null, false, 0, false));
            return;
        }
        T active = selection.active();
        V value = property.read().apply(active);
        boolean mixed = false;
        for (T target : targets) {
            if (target != active && !Objects.equals(value, property.read().apply(target))) {
                mixed = true;
                break;
            }
        }
        field.display(new Value<>(value, mixed, targets.size(), editable && property.write() != null));
    }

    /**
     * Applies one edit to the selected targets.
     *
     * @param property property receiving the edit
     * @param widget   field initiating the edit
     * @param value    user-entered value
     * @param <V>      value type
     */
    private <V> void apply(Property<T, V> property, Widget widget, V value) {
        List<T> targets = selection.items();
        if (refreshing || !editable || targets.isEmpty()) return;
        if (editingField != widget) {
            finishEdit();
            finish = beginEdit.apply(widget, targets);
            if (finish != null) editingField = widget;
        }
        for (T target : targets) property.write().accept(target, value);
        if (widget.uiContext() == null || !widget.uiContext().focusManager().isFocused(widget)) finishEdit();
    }

    /**
     * Adapter connecting a custom widget to a typed property.
     *
     * @param <V> value type
     */
    public interface Field<V> {
        /**
         * Exposes the widget used to render and edit the value.
         *
         * @return widget mounted in the custom or default property row
         */
        Widget widget();

        /**
         * Updates the display from the model, including the mixed and read-only states.
         *
         * @param value view of the selected items
         */
        void display(Value<V> value);

        /**
         * Registers the callback for user edits.
         *
         * @param listener receives the value the user applied
         */
        void onEdit(Consumer<V> listener);
    }

    /**
     * Describes a typed value on an inspected model item.
     *
     * @param label property label displayed in a standard row
     * @param read  reads the property of a model item
     * @param write updates the property of a model item, or null for a read-only property
     * @param <T>   inspected item
     * @param <V>   value type
     */
    public record Property<T, V>(String label, Function<T, V> read, BiConsumer<T, V> write) {
        /**
         * Validates the property descriptor.
         *
         * @param label property label
         * @param read  property getter
         * @param write optional property setter
         */
        public Property {
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(read, "read");
        }
    }

    /**
     * Reports the property value and editability for an inspected selection.
     *
     * @param value       active item's value, or null without a selection
     * @param mixed       whether at least one selected item has a different value
     * @param targetCount number of selected items
     * @param editable    whether this property currently accepts edits
     * @param <V>         value type
     */
    public record Value<V>(V value, boolean mixed, int targetCount, boolean editable) {
    }
}
