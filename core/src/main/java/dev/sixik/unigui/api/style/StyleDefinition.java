package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.*;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Named description of a single style rule inside a {@link StylePack}.
 *
 * <p>{@code StyleDefinition} binds together four components:</p>
 *
 * <ul>
 *     <li>{@link #id()} — stable style name selectable via {@code widget.styleId(...)};</li>
 *     <li>{@link #selector()} — automatic matching condition by widget type, style class, and/or style id;</li>
 *     <li>{@link #backend()} — declarative {@link Style} properties or a custom renderer reference;</li>
 *     <li>{@link #eventAnimations()} — mappings from widget events to animation presets.</li>
 * </ul>
 *
 * <p>A standard declarative style is created with {@link #of(String, Style)} and can be fully
 * edited in the inspector (colors, radius, border, text color, and other {@link StyleKeys}).
 * When custom Java rendering is required that cannot be expressed via style properties, use
 * {@link #custom(String, String, Style)} or {@link #rendererId(String)}. The style can still carry
 * ordinary properties while rendering is delegated to a renderer in
 * {@link dev.sixik.unigui.api.widget.render.WidgetRenderRegistry}.</p>
 *
 * <p>Example: apply a style to all buttons with class {@code primary}.</p>
 *
 * <pre>{@code
 * StyleDefinition primary = StyleDefinition.of("button.primary", new MutableStyle()
 *         .put(StyleKeys.BACKGROUND_COLOR, MutableColor.rgba(0.1f, 0.3f, 0.8f, 1.0f))
 *         .put(StyleKeys.TEXT_COLOR, MutableColor.rgba(1.0f, 1.0f, 1.0f, 1.0f)))
 *         .target(Button.STYLE_TYPE)
 *         .styleClass("primary");
 * }</pre>
 *
 * <p>Example: select a specific style from runtime code or XML via {@code style="..."}.</p>
 *
 * <pre>{@code
 * Button button = new Button("Launch");
 * button.styleId("button.destiny");
 *
 * StyleDefinition destiny = StyleDefinition.custom(
 *         "button.destiny",
 *         "testmod:destiny/button",
 *         new MutableStyle().put(StyleKeys.TEXT_COLOR, textColor))
 *         .target(Button.STYLE_TYPE)
 *         .widgetId("button.destiny");
 * }</pre>
 *
 * @param id              style name inside the {@link StylePack}; must not be blank
 * @param selector        selector used by {@link StylePack} to match widgets
 * @param backend         rendering backend and style property set
 * @param eventAnimations mappings {@code eventId -> animationId}
 * @see StylePack
 * @see StyleSelector
 * @see StyleBackend
 * @see StyleAnimationDefinition
 */
@AiDoc(
        summary = "Immutable named style rule containing a selector, backend, properties, and event-to-animation bindings.",
        purpose = "Defines how one reusable rule in a `StylePack` is selected and rendered.",
        useWhen = {
                "Add a declarative style rule targeted by widget type, class, or explicit style id.",
                "Attach a registered custom renderer or animation preset to a style rule."
        },
        criticalRules = {
                "Every modifier returns a new `StyleDefinition`; retain or put the returned instance.",
                "`target` matches a widget style type, `styleClass` matches `addStyleClass`, and `widgetId` matches the widget's explicit `styleId` (not its general-purpose `id`).",
                "A custom renderer id must be registered in `WidgetRenderRegistry` before the style is resolved.",
                "Use stable event ids from `StyleAnimationIds.Event` when binding animation presets."
        },
        related = {"StylePack", "MutableStyle", "StyleSelector", "StyleAnimationDefinition", "WidgetRenderRegistry"},
        examples = @AiDoc.Example(
                title = "Target a primary button rule",
                code = """
                        StyleDefinition primary = StyleDefinition.of(
                                "button.primary",
                                new MutableStyle().put(StyleKeys.BACKGROUND_COLOR, accent))
                                .target(Button.STYLE_TYPE)
                                .styleClass("primary");
                        """))
@WikiPage(
        title = "StyleDefinition",
        slug = "style-definition",
        category = "<key:style.category>",
        summary = "<key:style.definition.summary>",
        order = 30)
@WikiSection(title = "<key:style.definition.section.overview.title>",
        markdown = "<key:style.definition.section.overview.body>", order = 10)
@WikiSection(title = "<key:style.definition.section.selectors.title>",
        markdown = "<key:style.definition.section.selectors.body>", order = 20)
@WikiExample(title = "<key:style.definition.example.rule.title>",
        code = "<key:style.definition.example.rule.code>", order = 10)
public record StyleDefinition(String id,
                              StyleSelector selector,
                              StyleBackend backend,
                              Map<String, String> eventAnimations) {
    /**
     * Creates a style definition without a selector.
     *
     * <p>Such a style is not matched automatically by selector logic, but can still be selected via
     * {@link StylePack#bind(String, String)} or an explicit {@code widget.styleId(id)}.</p>
     *
     * @param id              style name
     * @param backend         style backend
     * @param eventAnimations event-to-animation preset bindings
     */
    public StyleDefinition(String id, StyleBackend backend, Map<String, String> eventAnimations) {
        this(id, StyleSelector.EMPTY, backend, eventAnimations);
    }

    /**
     * Normalizes null fields and drops empty event-to-animation mappings.
     */
    public StyleDefinition {
        id = normalizeRequired(id, "id");
        selector = selector == null ? StyleSelector.EMPTY : selector;
        backend = backend == null ? StyleBackend.declarative(Style.EMPTY) : backend;
        eventAnimations = normalizeEventAnimations(eventAnimations);
    }

    /**
     * Creates a declarative style.
     *
     * @param id    style name
     * @param style editable style property set
     * @return definition backed by {@link StyleBackend.Declarative}
     */
    @AiDoc(section = "Creation", sectionOrder = 10, order = 10,
            summary = "Creates a declarative rule backed only by typed style properties.")
    @WikiMethod(title = "of(String, Style)", summary = "<key:style.definition.method.of.summary>",
            section = "<key:style.definition.api.section.creation>", sectionOrder = 10, order = 10)
    @WikiReturn("<key:style.definition.method.factory.return>")
    @WikiThrows(type = IllegalArgumentException.class, description = "<key:style.definition.method.id_throws>")
    public static StyleDefinition of(
            @WikiParameter(name = "id", description = "<key:style.definition.method.id>") String id,
            @WikiParameter(name = "style", description = "<key:style.definition.method.style>") Style style) {
        return new StyleDefinition(id, StyleSelector.EMPTY, StyleBackend.declarative(style), Map.of());
    }

    /**
     * Creates a style backed by a custom renderer.
     *
     * <p>{@code rendererId} must be registered in
     * {@link dev.sixik.unigui.api.widget.render.WidgetRenderRegistry}.</p>
     *
     * @param id         style name
     * @param rendererId renderer id in the registry
     * @param style      additional style properties that the renderer may read per state
     * @return definition backed by {@link StyleBackend.Custom}
     */
    @AiDoc(section = "Creation", sectionOrder = 10, order = 20,
            summary = "Creates a rule backed by a registered custom renderer plus optional properties.")
    @WikiMethod(title = "custom(String, String, Style)", summary = "<key:style.definition.method.custom.summary>",
            section = "<key:style.definition.api.section.creation>", sectionOrder = 10, order = 20)
    @WikiReturn("<key:style.definition.method.factory.return>")
    @WikiThrows(type = IllegalArgumentException.class, description = "<key:style.definition.method.id_throws>")
    public static StyleDefinition custom(
            @WikiParameter(name = "id", description = "<key:style.definition.method.id>") String id,
            @WikiParameter(name = "rendererId", description = "<key:style.definition.method.renderer_id>") String rendererId,
            @WikiParameter(name = "style", description = "<key:style.definition.method.style>") Style style) {
        return new StyleDefinition(id, StyleSelector.EMPTY, StyleBackend.custom(rendererId, style), Map.of());
    }

    private static Map<String, String> normalizeEventAnimations(Map<String, String> source) {
        if (source == null || source.isEmpty()) return Map.of();
        Map<String, String> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : source.entrySet()) {
            String event = normalizeOptional(entry.getKey());
            String animation = normalizeOptional(entry.getValue());
            if (!event.isEmpty() && !animation.isEmpty()) {
                normalized.put(event, animation);
            }
        }
        return Collections.unmodifiableMap(normalized);
    }

    private static String normalizeRequired(String value, String name) {
        String normalized = normalizeOptional(value);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " cannot be empty");
        }
        return normalized;
    }

    private static String normalizeOptional(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * Returns the declarative style properties regardless of backend type.
     *
     * @return {@link Style} held by {@link #backend()}
     */
    public Style style() {
        return backend.style();
    }

    /**
     * Returns the custom renderer id.
     *
     * @return renderer id or empty string for a declarative style
     */
    public String rendererId() {
        return backend.rendererId();
    }

    /**
     * Checks whether this style requires a registered Java renderer.
     *
     * @return {@code true} if the backend has a non-empty renderer id
     */
    public boolean customRenderer() {
        return backend.customRenderer();
    }

    /**
     * Returns the animation preset id bound to an event.
     *
     * @param eventName event id, e.g. {@link StyleAnimationIds.Event#ON_CLICK}
     * @return animation preset id or empty string
     */
    public String eventAnimation(String eventName) {
        return eventAnimations.getOrDefault(normalizeOptional(eventName), "");
    }

    /**
     * Returns a copy of this definition with a new selector.
     *
     * @param selector new selector; {@code null} is normalized to {@link StyleSelector#EMPTY}
     * @return new {@code StyleDefinition}
     */
    public StyleDefinition selector(StyleSelector selector) {
        return new StyleDefinition(id, selector, backend, eventAnimations);
    }

    /**
     * Restricts this style to a widget type.
     *
     * @param target widget type id, typically from {@link StyleIds.Widget} or {@code Button.STYLE_TYPE}
     * @return new {@code StyleDefinition}
     */
    @AiDoc(section = "Selectors", sectionOrder = 20, order = 10,
            summary = "Returns a copy restricted to a widget style type.")
    @WikiMethod(title = "target(String)", summary = "<key:style.definition.method.target.summary>",
            section = "<key:style.definition.api.section.selectors>", sectionOrder = 20, order = 10)
    @WikiReturn("<key:style.definition.method.copy.return>")
    public StyleDefinition target(
            @WikiParameter(name = "target", description = "<key:style.definition.method.target.value>") String target) {
        return selector(new StyleSelector(target, selector.styleClass(), selector.widgetId()));
    }

    /**
     * Restricts this style to a widget style class.
     *
     * @param styleClass class from {@code widget.addStyleClass(...)} or XML attribute {@code class}
     * @return new {@code StyleDefinition}
     */
    @AiDoc(section = "Selectors", sectionOrder = 20, order = 20,
            summary = "Returns a copy restricted to a widget style class.")
    @WikiMethod(title = "styleClass(String)", summary = "<key:style.definition.method.style_class.summary>",
            section = "<key:style.definition.api.section.selectors>", sectionOrder = 20, order = 20)
    @WikiReturn("<key:style.definition.method.copy.return>")
    public StyleDefinition styleClass(
            @WikiParameter(name = "styleClass", description = "<key:style.definition.method.style_class.value>") String styleClass) {
        return selector(new StyleSelector(selector.target(), styleClass, selector.widgetId()));
    }

    /**
     * Restricts this style to an explicit widget style id.
     *
     * <p>This selector matches when a widget specifies {@code widget.styleId(widgetId)}
     * or the XML attribute {@code style="..."}.</p>
     *
     * @param widgetId widget style id
     * @return new {@code StyleDefinition}
     */
    @AiDoc(section = "Selectors", sectionOrder = 20, order = 30,
            summary = "Returns a copy restricted to a widget's explicit style id.")
    @WikiMethod(title = "widgetId(String)", summary = "<key:style.definition.method.widget_id.summary>",
            section = "<key:style.definition.api.section.selectors>", sectionOrder = 20, order = 30)
    @WikiReturn("<key:style.definition.method.copy.return>")
    public StyleDefinition widgetId(
            @WikiParameter(name = "widgetId", description = "<key:style.definition.method.widget_id.value>") String widgetId) {
        return selector(new StyleSelector(selector.target(), selector.styleClass(), widgetId));
    }

    /**
     * Replaces declarative properties while preserving id, selector, and event-to-animation bindings.
     *
     * @param style new property set
     * @return new {@code StyleDefinition}
     */
    public StyleDefinition style(Style style) {
        return new StyleDefinition(id, selector, StyleBackend.declarative(style), eventAnimations);
    }

    /**
     * Switches this definition to a custom renderer while preserving current style properties.
     *
     * @param rendererId renderer id in {@link dev.sixik.unigui.api.widget.render.WidgetRenderRegistry}
     * @return new {@code StyleDefinition}
     */
    public StyleDefinition rendererId(String rendererId) {
        return new StyleDefinition(id, selector, StyleBackend.custom(rendererId, style()), eventAnimations);
    }

    /**
     * Adds, replaces, or removes an event-to-animation preset binding.
     *
     * <p>If {@code animationId} is blank, the binding for the event is removed. Event ids should
     * come from {@link StyleAnimationIds.Event} or widget nested constants such as
     * {@code Button.AnimationEvents.ON_CLICK}.</p>
     *
     * @param eventName   event id
     * @param animationId {@link StyleAnimationDefinition} id
     * @return new {@code StyleDefinition}
     */
    @AiDoc(section = "Animations", sectionOrder = 30, order = 10,
            summary = "Returns a copy that adds, replaces, or removes an event-to-animation binding.")
    @WikiMethod(title = "eventAnimation(String, String)", summary = "<key:style.definition.method.event_animation.summary>",
            section = "<key:style.definition.api.section.animations>", sectionOrder = 30, order = 10)
    @WikiReturn("<key:style.definition.method.copy.return>")
    public StyleDefinition eventAnimation(
            @WikiParameter(name = "eventName", description = "<key:style.definition.method.event_animation.event>") String eventName,
            @WikiParameter(name = "animationId", description = "<key:style.definition.method.event_animation.animation>") String animationId) {
        String event = normalizeRequired(eventName, "eventName");
        String animation = normalizeOptional(animationId);
        Map<String, String> next = new LinkedHashMap<>(eventAnimations);
        if (animation.isEmpty()) {
            next.remove(event);
        } else {
            next.put(event, animation);
        }
        return new StyleDefinition(id, selector, backend, next);
    }
}
