package dev.sixik.unigui.api.style;

import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.load.ResourceScope;
import java.util.List;
import dev.sixik.unigui.api.docs.*;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Mutable implementation of {@link Style}.
 *
 * <p>Used by Java builders, the XML loader, and editor tooling where a style is assembled
 * incrementally by adding properties, state overrides, and a renderer override. All values are
 * type-checked against {@link StyleKey#type()} on write so mismatches fail immediately rather than
 * during widget rendering.</p>
 *
 * @see StyleKey
 * @see WidgetState
 */
@AiDoc(
        summary = "Fluent mutable implementation used to build typed styles and state overrides.",
        purpose = "Builds or edits a style in Java while validating each value against its `StyleKey` type.",
        useWhen = {
                "Create a reusable style for a `StyleDefinition`, theme, or widget.",
                "Override a property for hover, pressed, selected, disabled, or another widget state."
        },
        criticalRules = {
                "Use `put(key, value)` for `NORMAL`; use the state overload only for an override.",
                "Values must be non-null and match the key type. Use remove to clear a property.",
                "Every write increments `version`; use `putAll` instead of mutating maps returned by `values`.",
                "A renderer set directly on a widget still has priority over a renderer stored in its style."
        },
        related = {"Style", "StyleKeys", "WidgetState", "StyleDefinition", "WidgetRenderRegistry"},
        examples = @AiDoc.Example(
                title = "Build state-aware colors",
                code = """
                        Style buttonStyle = new MutableStyle()
                                .put(StyleKeys.BACKGROUND_COLOR, normalColor)
                                .put(StyleKeys.BACKGROUND_COLOR, WidgetState.HOVERED, hoverColor)
                                .put(StyleKeys.TEXT_COLOR, textColor);
                        """))
@WikiPage(
        title = "MutableStyle",
        slug = "mutable-style",
        category = "<key:style.category>",
        summary = "<key:mutable.style.summary>",
        order = 20)
@WikiSection(title = "<key:mutable.style.section.overview.title>",
        markdown = "<key:mutable.style.section.overview.body>", order = 10)
@WikiExample(title = "<key:mutable.style.example.states.title>",
        code = "<key:mutable.style.example.states.code>", order = 10)
public final class MutableStyle implements Style {
    private final Map<WidgetState, Map<StyleKey<?>, Object>> values = new HashMap<>();
    private record Slot(StyleKey<?> key, WidgetState state) {}
    private record Reference<T>(StylePropertyDescriptor<T> descriptor, UiValue.Extension expression) {
        Runnable prepare(MutableStyle style, WidgetState state, ResourceScope scope) {
            T value = descriptor.parse(scope.resolve(expression, descriptor.key().type()));
            return () -> {
                style.put(descriptor.key(), state, value);
                style.references.put(new Slot(descriptor.key(), state), this);
            };
        }
    }

    private Map<Slot, Reference<?>> references;

    <T> void bind(StylePropertyDescriptor<T> descriptor, WidgetState state,
                  UiValue.Extension expression, ResourceScope scope) {
        if (references == null) references = new HashMap<>();
        new Reference<>(descriptor, expression).prepare(this, state, scope).run();
    }

    void prepareReferences(ResourceScope scope, List<Runnable> updates) {
        if (references == null) return;
        references.forEach((slot, ref) -> updates.add(ref.prepare(this, slot.state(), scope)));
    }

    void copyReferences(MutableStyle source) {
        if (source.references == null) return;
        if (references == null) references = new HashMap<>();
        references.putAll(source.references);
    }

    /** Исходная ссылка из Setter для сохранения и Inspector, либо null для литерала. */
    public String reference(StyleKey<?> key, WidgetState state) {
        if (references == null) return null;
        var ref = references.get(new Slot(key, state));
        return ref == null ? null : MarkupExtensions.write(ref.expression());
    }

    private long version;
    private long layoutVersion;
    private int statefulLayoutKeys;

    @Override
    public boolean hasStatefulLayout() {
        return statefulLayoutKeys != 0;
    }

    /** Версия метрик для проверки кэша измерений без сброса при смене цвета. */
    public long layoutVersion() {
        return layoutVersion;
    }

    private void changed(StyleKey<?> key) {
        version++;
        if (StyleKeys.affectsLayout(key)) layoutVersion++;
    }

    /**
     * Stores a property value for the {@link WidgetState#NORMAL} state.
     *
     * @param key   typed property key
     * @param value non-null property value
     * @param <T>   Java type of the property
     * @return this style for fluent configuration
     * @throws NullPointerException if the key or value is null
     * @throws IllegalArgumentException if the value has the wrong type
     */
    @AiDoc(section = "Properties", sectionOrder = 10, order = 10,
            summary = "Stores a typed property for the `NORMAL` widget state.")
    @WikiMethod(title = "put(StyleKey, T)", summary = "<key:mutable.style.method.put.summary>",
            section = "<key:mutable.style.api.section.properties>", sectionOrder = 10, order = 10)
    @WikiReturn("<key:mutable.style.method.fluent.return>")
    @WikiThrows(type = IllegalArgumentException.class, description = "<key:mutable.style.method.put.type_throws>")
    public <T> MutableStyle put(
            @WikiParameter(name = "key", description = "<key:mutable.style.method.put.key>") StyleKey<T> key,
            @WikiParameter(name = "value", description = "<key:mutable.style.method.put.value>") T value) {
        return put(key, WidgetState.NORMAL, value);
    }

    /**
     * Stores a property value for a specific widget state.
     *
     * @param key   typed property key
     * @param state widget state for which the value applies
     * @param value non-null property value
     * @param <T>   Java type of the property
     * @return this style for fluent configuration
     * @throws NullPointerException if a parameter is null
     * @throws IllegalArgumentException for a type mismatch or a state-specific renderer
     */
    @AiDoc(section = "Properties", sectionOrder = 10, order = 20,
            summary = "Stores a typed property override for one widget state.")
    @WikiMethod(title = "put(StyleKey, WidgetState, T)", summary = "<key:mutable.style.method.put_state.summary>",
            section = "<key:mutable.style.api.section.properties>", sectionOrder = 10, order = 20)
    @WikiReturn("<key:mutable.style.method.fluent.return>")
    @WikiThrows(type = IllegalArgumentException.class, description = "<key:mutable.style.method.put.type_throws>")
    public <T> MutableStyle put(
            @WikiParameter(name = "key", description = "<key:mutable.style.method.put.key>") StyleKey<T> key,
            @WikiParameter(name = "state", description = "<key:mutable.style.method.put_state.state>") WidgetState state,
            @WikiParameter(name = "value", description = "<key:mutable.style.method.put.value>") T value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(value, "Use remove(key, state) to clear a declaration");
        if (StyleKeys.RENDERER.equals(key) && state != WidgetState.NORMAL) {
            throw new IllegalArgumentException("A renderer applies to the entire widget, not a state");
        }
        if (!key.type().isInstance(value)) {
            throw new IllegalArgumentException("Style value for " + key.id() + " must be " + key.type().getName());
        }
        Object previous = values.computeIfAbsent(state, ignored -> new Object2ObjectOpenHashMap<>()).put(key, value);
        if (previous == null && state != WidgetState.NORMAL && StyleKeys.affectsLayout(key)) statefulLayoutKeys++;
        if (references != null) references.remove(new Slot(key, state));
        changed(key);
        return this;
    }

    /**
     * Removes a property value from the {@link WidgetState#NORMAL} state.
     *
     * @param key property key
     * @return this style for fluent configuration
     */
    public MutableStyle remove(StyleKey<?> key) {
        return remove(key, WidgetState.NORMAL);
    }

    /**
     * Removes a property value from a specific widget state.
     *
     * @param key   property key
     * @param state state from which the value should be removed
     * @return this style for fluent configuration
     */
    public MutableStyle remove(StyleKey<?> key, WidgetState state) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(state, "state");
        Map<StyleKey<?>, Object> stateValues = values.get(state);
        if (stateValues == null || !stateValues.containsKey(key)) return this;
        stateValues.remove(key);
        if (references != null) references.remove(new Slot(key, state));
        if (state != WidgetState.NORMAL && StyleKeys.affectsLayout(key)) statefulLayoutKeys--;
        if (stateValues.isEmpty()) {
            values.remove(state);
        }
        changed(key);
        return this;
    }

    /**
     * Copies all values from another style, preserving per-state entries.
     *
     * @param source source style; null and {@link Style#EMPTY} are ignored
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Composition", sectionOrder = 20, order = 10,
            summary = "Copies all normal and state-specific values from another style.")
    @WikiMethod(title = "putAll(Style)", summary = "<key:mutable.style.method.put_all.summary>",
            section = "<key:mutable.style.api.section.composition>", sectionOrder = 20, order = 10)
    @WikiReturn("<key:mutable.style.method.fluent.return>")
    public MutableStyle putAll(
            @WikiParameter(name = "source", description = "<key:mutable.style.method.put_all.source>") Style source) {
        if (source == null || source == Style.EMPTY) return this;
        for (Map.Entry<WidgetState, Map<StyleKey<?>, Object>> stateEntry : source.values().entrySet()) {
            for (Map.Entry<StyleKey<?>, Object> entry : stateEntry.getValue().entrySet()) {
                putUnchecked(entry.getKey(), stateEntry.getKey(), entry.getValue());
            }
        }
        if (source instanceof MutableStyle mutable) copyReferences(mutable);
        return this;
    }

    /**
     * Sets a renderer override for widgets using this style.
     *
     * <p>Each widget casts the value to its expected renderer interface. A local renderer
     * assigned directly on a widget instance still takes priority over this style value.</p>
     *
     * @param renderer compatible renderer object, or null to remove the override
     * @return this style for fluent configuration
     */
    public MutableStyle renderer(Object renderer) {
        return renderer == null ? remove(StyleKeys.RENDERER) : put(StyleKeys.RENDERER, renderer);
    }

    /**
     * Sets a renderer override by id from {@link dev.sixik.unigui.api.widget.render.WidgetRenderRegistry}.
     *
     * <p>This variant is used for declarative StylePack/XML styles that cannot hold a Java object
     * directly, allowing them to reference a registered renderer by a stable string id.</p>
     *
     * @param rendererId renderer id in the registry
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Rendering", sectionOrder = 30, order = 10,
            summary = "Selects a renderer registered by stable string id.")
    @WikiMethod(title = "rendererId(String)", summary = "<key:mutable.style.method.renderer_id.summary>",
            section = "<key:mutable.style.api.section.rendering>", sectionOrder = 30, order = 10)
    @WikiReturn("<key:mutable.style.method.fluent.return>")
    public MutableStyle rendererId(
            @WikiParameter(name = "rendererId", description = "<key:mutable.style.method.renderer_id.id>") String rendererId) {
        return put(StyleKeys.RENDERER, rendererId == null ? "" : rendererId.trim());
    }

    @Override
    public long version() {
        return version;
    }

    @Override
    public <T> T get(StyleKey<T> key, WidgetState state, T fallback) {
        Objects.requireNonNull(key, "key");
        WidgetState normalizedState = state == null ? WidgetState.NORMAL : state;
        Object value = normalizedState.lookup(values, key);
        return value == null ? fallback : key.type().cast(value);
    }

    @Override
    public Map<WidgetState, Map<StyleKey<?>, Object>> values() {
        if (values.isEmpty()) return Map.of();
        Map<WidgetState, Map<StyleKey<?>, Object>> snapshot = new HashMap<>();
        for (Map.Entry<WidgetState, Map<StyleKey<?>, Object>> entry : values.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                snapshot.put(entry.getKey(), Map.copyOf(entry.getValue()));
            }
        }
        return Collections.unmodifiableMap(snapshot);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void putUnchecked(StyleKey<?> key, WidgetState state, Object value) {
        put((StyleKey) key, state, value);
    }

    /** Задаёт свойство части через тот же ключ, который использует пакет стилей. */
    public MutableStyle putPart(StylePart part, String property, WidgetState state, Object value) {
        if (!part.states().contains(state)) {
            throw new IllegalArgumentException("Unsupported state " + state + " on " + part.target() + "." + part.name());
        }
        putUnchecked(part.property(property).key(), state, value);
        return this;
    }
}
