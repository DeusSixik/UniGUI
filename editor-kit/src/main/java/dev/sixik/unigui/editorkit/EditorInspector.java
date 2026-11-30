package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.FocusLostEvent;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.utils.reactive.SignalSubscription;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.dnd.ReorderController;
import dev.sixik.unigui.widgets.interaction.NumberField;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.*;

/**
 * Binds editable fields and custom sections to a shared selection. A property reads every selected item
 * to distinguish shared and mixed values, and an edit writes the value to each selected item.
 *
 * @param <T> inspected model item
 */
@AiDoc(summary = "Typed properties and custom sections for editor selections.",
        purpose = "Use builder() to configure sections, themed numeric fields, custom controls, and an optional shared selection. Use refresh() after external model changes. Use onBeginEdit to group focused edits into a model transaction.",
        criticalRules = {"Each field or widget factory creates a fresh instance for each build.",
                "Close the inspector when discarding it to release a selection supplied to the builder. Close subscriptions returned by observe(selection) separately.",
                "A null property setter makes the field read-only. Writable fields apply edits to all selected items."},
        related = {"EditorSelection", "EditorHistory", "TerrainEditorScreen"},
        examples = @AiDoc.Example(title = "Build an Inspector with a numeric field", code = EditorInspector.EXAMPLE))
@WikiPage(title = "EditorInspector", slug = "editor-inspector", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.editor-inspector.summary>", order = 60)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.editor-inspector.overview>", order = 10)
@WikiSection(title = "<key:editor.kit.editor-inspector.builder.title>",
        markdown = "<key:editor.kit.editor-inspector.builder.body>", order = 20)
@WikiSection(title = "<key:editor.kit.editor-inspector.custom-section.title>",
        markdown = "<key:editor.kit.editor-inspector.custom-section.body>", order = 30)
@WikiLink(label = "EditorSelection", target = "page:editor-selection")
@WikiLink(label = "InspectorComponent", target = "page:inspector-component")
@WikiLink(label = "EditorHistory", target = "page:editor-history")
@WikiLink(label = "Terrain Editor Demo", target = "page:terrain-editor-demo")
@WikiExample(title = "<key:editor.kit.editor-inspector.builder.example>", code = EditorInspector.EXAMPLE)
public final class EditorInspector<T> implements AutoCloseable {
    /**
     * Shared documentation example binding a node's existing port value.
     */
    static final String EXAMPLE = """
            EditorInspector<NodeGraphItem> inspector = EditorInspector.<NodeGraphItem>builder()
                    .selection(selection)
                    .section("Height Scale", section -> section.number("Multiplier",
                            node -> ((Number) node.value("multiplier")).doubleValue(),
                            (node, value) -> node.value("multiplier", value),
                            field -> field.range(0, 3).step(0.05)))
                    .customSection(() -> new Label("Changes apply to all selected nodes."))
                    .build();
            host.addChild(inspector.content());
            screen.onClose(inspector::close);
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
     * Subscription owned by the inspector when the builder supplies a selection.
     */
    private SignalSubscription managedSelection;
    /**
     * Global editing permission for bound properties.
     */
    private boolean editable = true;
    /**
     * Whether component headers support drag reordering and move commands.
     */
    private boolean reorderComponents = true;
    /**
     * Receives successful component moves after the view order has changed.
     */
    private Consumer<ComponentMove> componentMoved = move -> {
    };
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
        ReorderController.attach(content).accepts(InspectorComponent.DRAG_TYPE).internalOnly(true)
                .accepts(payload -> {
                    InspectorComponent component = payload.data(InspectorComponent.class);
                    return component != null && canDrag(component);
                })
                .itemFilter(widget -> widget instanceof InspectorComponent && widget.visibility() == Visibility.VISIBLE)
                .indicator(MutableColor.fromArgb(0xFF3B78D8), 2, 6)
                .reorderWhen(event -> event.item() instanceof InspectorComponent component
                        && canMoveComponent(component, event.fromIndex(), event.toIndex()))
                .autoApply(false)
                .onReorder(event -> applyComponentMove((InspectorComponent) event.item(), event.fromIndex(), event.toIndex()));
    }

    /**
     * Starts an inspector definition with the default editor theme.
     *
     * @param <T> inspected model item type
     * @return an empty builder
     */
    @WikiMethod(order = 5, summary = "<key:editor.kit.editor-inspector.builder.method>")
    @WikiReturn("<key:editor.kit.editor-inspector.builder.return>")
    @AiDoc(order = 5, summary = "Configures theme, selection, sections and fields before building an inspector.")
    public static <T> Builder<T> builder() {
        return new Builder<>();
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
        if (section instanceof InspectorComponent component) component.attach(this);
        content.addChild(section);
    }

    /**
     * Inserts a component into an existing inspector while retaining native behavior.
     *
     * @param index     position among all direct children of the inspector
     * @param component live component to add
     */
    public void insertComponent(int index, InspectorComponent component) {
        component.attach(this);
        content.insertChild(index, component);
    }

    /**
     * Enables component reordering through both header drags and move commands.
     *
     * @param allowed whether components may be moved when the inspector is editable
     */
    @AiDoc(summary = "Enables or disables native inspector component reordering at runtime.")
    public void reorderComponents(boolean allowed) {
        if (reorderComponents == allowed) return;
        reorderComponents = allowed;
        updateComponents();
    }

    /**
     * Registers a listener for successful component moves.
     *
     * @param listener receives the moved component and absolute child indices
     */
    @AiDoc(summary = "Reports completed component moves so the application can persist the order.")
    public void onComponentMoved(Consumer<ComponentMove> listener) {
        componentMoved = Objects.requireNonNull(listener, "listener");
    }

    /**
     * Exposes the inspector's editing permission to component controls.
     *
     * @return whether inspector components may be edited
     */
    boolean componentEditing() {
        return editable;
    }

    /**
     * Checks both the editing and reordering settings.
     *
     * @return whether inspector components may be reordered
     */
    boolean componentReordering() {
        return editable && reorderComponents && content.enabled();
    }

    /**
     * Checks the current move source.
     *
     * @param component source component
     * @return whether it can start a gesture in this inspector
     */
    boolean canDrag(InspectorComponent component) {
        return componentReordering() && component.parent() == content && !component.pinned()
                && component.enabled() && component.visibility() == Visibility.VISIBLE;
    }

    /**
     * Finds the next visible component within the current reorder range.
     *
     * @param component source component
     * @param direction -1 for up or 1 for down
     * @return destination child index or -1
     */
    int componentDestination(InspectorComponent component, int direction) {
        if ((direction != -1 && direction != 1) || !canDrag(component)) return -1;
        List<Widget> children = content.children();
        for (int index = children.indexOf(component) + direction; index >= 0 && index < children.size();
             index += direction) {
            if (!(children.get(index) instanceof InspectorComponent neighbor) || neighbor.pinned()) break;
            if (neighbor.visibility() == Visibility.VISIBLE) return index;
        }
        return -1;
    }

    /**
     * Applies a move to the adjacent visible component.
     *
     * @param component source component
     * @param direction -1 for up or 1 for down
     * @return whether the move was applied
     */
    boolean moveComponent(InspectorComponent component, int direction) {
        int destination = componentDestination(component, direction);
        if (destination < 0) return false;
        return applyComponentMove(component, content.children().indexOf(component), destination);
    }

    /**
     * Validates a reorder in full child indices, including hidden barriers.
     *
     * @param component source component
     * @param from      original child index
     * @param to        destination after removing the source
     * @return whether every crossed entry is an unpinned component
     */
    private boolean canMoveComponent(InspectorComponent component, int from, int to) {
        List<Widget> children = content.children();
        if (!canDrag(component) || from < 0 || from >= children.size() || children.get(from) != component
                || to < 0 || to >= children.size() || from == to) return false;
        for (int index = Math.min(from, to); index <= Math.max(from, to); index++) {
            if (!(children.get(index) instanceof InspectorComponent crossed) || crossed.pinned()) return false;
        }
        return true;
    }

    /**
     * Applies an approved move and notifies the application.
     *
     * @param component source component
     * @param from      original child index
     * @param to        destination after removing the source
     * @return whether the move still applied after finishing the current edit
     */
    private boolean applyComponentMove(InspectorComponent component, int from, int to) {
        finishEdit();
        content.applyQueuedMutations();
        if (!canMoveComponent(component, from, to)) return false;
        content.removeChild(component);
        content.insertChild(to, component);
        content.applyQueuedMutations();
        componentMoved.accept(new ComponentMove(component, from, to));
        return true;
    }

    /**
     * Updates component permissions when editing or reorder configuration changes.
     */
    private void updateComponents() {
        content.applyQueuedMutations();
        for (Widget child : content.children()) {
            if (child instanceof InspectorComponent component) component.updateEditing();
        }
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
        updateComponents();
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
     * Detaches the selection supplied to the builder and commits any pending edit.
     * Call this when discarding the inspector. Subscriptions from {@link #observe(EditorSelection)}
     * are owned by their callers.
     */
    @Override
    @WikiMethod(order = 60, summary = "<key:editor.kit.editor-inspector.close>")
    @AiDoc(order = 60, summary = "Detaches the builder-supplied selection and commits the active edit.")
    public void close() {
        if (managedSelection != null) {
            managedSelection.close();
            managedSelection = null;
        }
        finishEdit();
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
     * Reports one committed inspector component move.
     *
     * @param component moved widget
     * @param fromIndex previous index among all direct inspector children
     * @param toIndex   new index among all direct inspector children
     */
    public record ComponentMove(InspectorComponent component, int fromIndex, int toIndex) {
    }

    /**
     * Defines the layout and initial behavior of an inspector. Each build creates an independent view.
     *
     * @param <T> inspected model item type
     */
    public static final class Builder<T> {
        /**
         * Section factories in their display order.
         */
        private final List<Consumer<EditorInspector<T>>> sections = new ArrayList<>();
        /**
         * Theme used for section headings and standard controls.
         */
        private EditorTheme theme = EditorTheme.unity();
        /**
         * Optional shared selection observed by each built view.
         */
        private EditorSelection<T> selection;
        /**
         * Initial permission to write property values.
         */
        private boolean editable = true;
        /**
         * Initial reorder permission for native components.
         */
        private boolean reorderComponents = true;
        /**
         * Callback for native component moves.
         */
        private Consumer<ComponentMove> componentMoved = move -> {
        };
        /**
         * Starts an optional transaction for the field and its selected targets.
         */
        private BiFunction<Widget, List<T>, Runnable> beginEdit = (field, targets) -> null;

        /**
         * Creates an empty inspector definition.
         */
        private Builder() {
        }

        /**
         * Sets the appearance for headings, property captions and numeric inputs.
         *
         * @param theme theme used to create controls
         * @return this builder
         * @throws NullPointerException if the theme is null
         */
        public Builder<T> theme(EditorTheme theme) {
            this.theme = Objects.requireNonNull(theme, "theme");
            return this;
        }

        /**
         * Connects each built inspector to a shared selection. The inspector releases its subscription on close.
         *
         * @param selection shared selection, or null to set targets manually
         * @return this builder
         */
        public Builder<T> selection(EditorSelection<T> selection) {
            this.selection = selection;
            return this;
        }

        /**
         * Sets the initial editing permission across all bound properties.
         *
         * @param allowed whether writable properties initially accept edits
         * @return this builder
         */
        public Builder<T> editable(boolean allowed) {
            editable = allowed;
            return this;
        }

        /**
         * Configures native component reordering for the built inspector.
         *
         * @param allowed whether components may swap order
         * @return this builder
         */
        public Builder<T> reorderComponents(boolean allowed) {
            reorderComponents = allowed;
            return this;
        }

        /**
         * Registers a callback for completed component moves.
         *
         * @param listener receives the component and its old and new child indices
         * @return this builder
         */
        public Builder<T> onComponentMoved(Consumer<ComponentMove> listener) {
            componentMoved = Objects.requireNonNull(listener, "listener");
            return this;
        }

        /**
         * Configures the transaction callback for focused field edits.
         *
         * @param handler receives the field and selected targets and returns an optional commit action
         * @return this builder
         * @throws NullPointerException if the handler is null
         * @see EditorInspector#onBeginEdit(BiFunction)
         */
        public Builder<T> onBeginEdit(BiFunction<Widget, List<T>, Runnable> handler) {
            beginEdit = Objects.requireNonNull(handler, "handler");
            return this;
        }

        /**
         * Adds a labeled section with property rows and custom widgets.
         *
         * @param title     section caption
         * @param configure callback that declares the contents of this section
         * @return this builder
         * @throws NullPointerException if the title or configuration callback is null
         */
        public Builder<T> section(String title, Consumer<SectionBuilder<T>> configure) {
            Objects.requireNonNull(title, "title");
            SectionBuilder<T> section = new SectionBuilder<>();
            Objects.requireNonNull(configure, "configure").accept(section);
            var rows = List.copyOf(section.rows);
            sections.add(inspector -> {
                VBox container = inspector.section(title);
                rows.forEach(row -> row.accept(inspector, container));
            });
            return this;
        }

        /**
         * Adds a native component with typed property rows and optional body widgets.
         *
         * @param title     visible component caption
         * @param configure customizes header, activation, folding and pinning for each built component
         * @param body      declares the property rows and widgets inside the component
         * @return this builder
         */
        public Builder<T> component(String title, Consumer<InspectorComponent> configure,
                                    Consumer<SectionBuilder<T>> body) {
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(configure, "configure");
            SectionBuilder<T> section = new SectionBuilder<>();
            Objects.requireNonNull(body, "body").accept(section);
            var rows = List.copyOf(section.rows);
            return customSection(inspector -> {
                InspectorComponent component = new InspectorComponent(title, inspector.theme);
                configure.accept(component);
                rows.forEach(row -> row.accept(inspector, component.contentHost()));
                return component;
            });
        }

        /**
         * Adds a component with the default header and behavior.
         *
         * @param title visible component caption
         * @param body  declares the property rows and widgets inside the component
         * @return this builder
         */
        public Builder<T> component(String title, Consumer<SectionBuilder<T>> body) {
            return component(title, component -> {
            }, body);
        }

        /**
         * Adds an application widget as a complete section.
         *
         * @param factory creates a fresh unattached widget for each build
         * @return this builder
         * @throws NullPointerException if the factory is null
         */
        public Builder<T> customSection(Supplier<? extends Widget> factory) {
            Objects.requireNonNull(factory, "factory");
            return customSection(inspector -> factory.get());
        }

        /**
         * Adds a custom section that can bind fields in its own layout to the inspector being built.
         *
         * @param factory creates a fresh unattached widget and may bind its controls through the inspector
         * @return this builder
         * @throws NullPointerException if the factory is null
         */
        public Builder<T> customSection(Function<EditorInspector<T>, ? extends Widget> factory) {
            Objects.requireNonNull(factory, "factory");
            sections.add(inspector -> inspector.addSection(Objects.requireNonNull(factory.apply(inspector), "section widget")));
            return this;
        }

        /**
         * Creates the inspector, its widgets and any configured selection binding.
         *
         * @return a fresh inspector. Mount its {@link EditorInspector#content()} in the panel
         */
        public EditorInspector<T> build() {
            EditorSelection<T> source = selection;
            EditorInspector<T> inspector = new EditorInspector<>(theme);
            inspector.editable(editable);
            inspector.reorderComponents(reorderComponents);
            inspector.onComponentMoved(componentMoved);
            inspector.onBeginEdit(beginEdit);
            List.copyOf(sections).forEach(section -> section.accept(inspector));
            if (source != null) {
                // Run the first model read before registering a listener that would outlive a failed build.
                inspector.setTargets(source.state());
                inspector.managedSelection = source.subscribe(state -> {
                    if (!state.equals(inspector.selection)) inspector.setTargets(state);
                });
            }
            return inspector;
        }
    }

    /**
     * Defines the rows and widgets in one labeled section.
     *
     * @param <T> inspected model item type
     */
    public static final class SectionBuilder<T> {
        /**
         * Row factories in their display order.
         */
        private final List<BiConsumer<EditorInspector<T>, VBox>> rows = new ArrayList<>();

        /**
         * Creates an empty section definition.
         */
        private SectionBuilder() {
        }

        /**
         * Binds a model property to an application-supplied field adapter.
         *
         * @param property typed property descriptor
         * @param factory  creates a fresh adapter and widget for each build
         * @param <V>      property value type
         * @return this section builder
         * @throws NullPointerException if the property or factory is null
         */
        public <V> SectionBuilder<T> property(Property<T, V> property, Supplier<? extends Field<V>> factory) {
            Objects.requireNonNull(property, "property");
            Objects.requireNonNull(factory, "factory");
            rows.add((inspector, section) -> inspector.addProperty(section, property,
                    Objects.requireNonNull(factory.get(), "property field")));
            return this;
        }

        /**
         * Adds a numeric property with the theme's default input configuration.
         *
         * @param label property caption
         * @param read  reads the numeric value from a selected item
         * @param write updates the value on each selected item, or null for a read-only property
         * @return this section builder
         * @throws NullPointerException if the label or getter is null
         */
        public SectionBuilder<T> number(String label, Function<T, Double> read, BiConsumer<T, Double> write) {
            return number(label, read, write, field -> {
            });
        }

        /**
         * Adds a themed numeric property with an optional setter.
         *
         * @param label     property caption
         * @param read      reads the numeric value from a selected item
         * @param write     updates the value on each selected item, or null for a read-only property
         * @param configure adjusts the range, step, layout or other options of each new number field
         * @return this section builder
         * @throws NullPointerException if the label, getter or configuration callback is null
         */
        public SectionBuilder<T> number(String label, Function<T, Double> read, BiConsumer<T, Double> write,
                                        Consumer<NumberField> configure) {
            Property<T, Double> property = new Property<>(label, read, write);
            Objects.requireNonNull(configure, "configure");
            rows.add((inspector, section) -> {
                NumberField field = inspector.theme.numberField();
                configure.accept(field);
                inspector.addProperty(section, property, numberField(field));
            });
            return this;
        }

        /**
         * Inserts an application widget alongside the property rows in this section.
         *
         * @param factory creates a fresh unattached widget for each build
         * @return this section builder
         * @throws NullPointerException if the factory is null
         */
        public SectionBuilder<T> widget(Supplier<? extends Widget> factory) {
            Objects.requireNonNull(factory, "factory");
            rows.add((inspector, section) -> section.addChild(Objects.requireNonNull(factory.get(), "section widget")));
            return this;
        }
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
