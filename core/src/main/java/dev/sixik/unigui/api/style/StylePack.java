package dev.sixik.unigui.api.style;

import dev.sixik.unigui.xaml.load.ResourceScope;
import dev.sixik.unigui.xaml.load.ButtonTemplate;
import dev.sixik.unigui.xaml.load.SliderTemplate;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.TextureGroup;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;

import java.util.*;

/**
 * Named collection of reusable styles and animation presets.
 *
 * <p>{@code StylePack} also implements {@link Theme}: existing widgets can receive it via
 * {@code UIContext.theme(...)}, while editors can inspect and edit named styles, bindings,
 * and event-to-animation mappings as plain data.</p>
 *
 * <p>The pack stores {@link StyleDefinition} rules, selects matching definitions via
 * {@link StyleSelector}, and resolves layered property values when a widget queries styles
 * or builds a declarative render plan.</p>
 */
@AiDoc(
        summary = "Named theme containing reusable style rules, widget bindings, design tokens, and animation presets.",
        purpose = "Acts as both a `Theme` and an editable style-sheet model for Java or XML-defined UI styling.",
        useWhen = {
                "Install a set of reusable styles on `UIContext.theme(...)`.",
                "Resolve selectors and explicit style ids for a concrete widget.",
                "Load or edit a complete XML `<StylePack>` including animations and renderer bindings."
        },
        criticalRules = {
                "Use `Style.from` for a single `<Style>`; use `StylePack.from` for a full `<StylePack>` document.",
                "Later matching selectors override earlier ones. An explicit style id has the highest priority.",
                "`bind(widgetType, styleId)` supplies a base definition; matching selector rules can still layer over it.",
                "`resolveStyleFor` layers tokens, fallback, and matching definitions in that order.",
                "Adding or removing rules increments the pack version; returned maps and definition lists are snapshots."
        },
        related = {"Theme", "Style", "MutableStyle", "StyleDefinition", "StyleAnimationDefinition", "ThemeTokens"},
        examples = @AiDoc.Example(
                title = "Build and install a style pack",
                code = """
                        StylePack pack = StylePack.create("app")
                                .put(StyleDefinition.of("button.primary", primaryStyle)
                                        .target(Button.STYLE_TYPE)
                                        .styleClass("primary"));
                        context.theme(pack);
                        """))
@WikiPage(
        title = "StylePack",
        slug = "style-pack",
        category = "<key:style.category>",
        summary = "<key:style.pack.summary>",
        order = 40)
@WikiSection(title = "<key:style.pack.section.overview.title>",
        markdown = "<key:style.pack.section.overview.body>", order = 10)
@WikiSection(title = "<key:style.pack.section.cascade.title>",
        markdown = "<key:style.pack.section.cascade.body>", order = 20)
@WikiExample(title = "<key:style.pack.example.java.title>",
        code = "<key:style.pack.example.java.code>", order = 10)
@WikiExample(title = "<key:style.pack.example.xml.title>",
        code = "<key:style.pack.example.xml.code>", language = "xml", order = 20)
public final class StylePack implements Theme {
    private final Map<String, StyleDefinition> styles = new LinkedHashMap<>();
    private final Map<String, String> widgetBindings = new LinkedHashMap<>();
    private final Map<String, StyleAnimationDefinition> animations = new LinkedHashMap<>();
    private String id;
    private Style fallback = Style.EMPTY;
    private String fallbackStyleId = "";
    private ThemeTokens tokens = ThemeTokens.EMPTY;
    // При замене слоя переносим его накопленную версию сюда, иначе удаление
    // единственной декларации может погасить прибавку за изменение самой темы.
    private long version;
    private ResourceScope resources = ResourceScope.EMPTY;
    private SliderTemplate sliderTemplate;
    private ButtonTemplate buttonTemplate;

    /** Снимок переменных для загрузки XAML с той же палитрой, что и правила пакета. */
    public ResourceScope resources() {
        return resources;
    }

    /** Меняет объявленную переменную. При ошибке проверки действующие правила и шаблон сохраняются. */
    public StylePack variable(String key, String value) {
        updateResources(resources.withValue(key, value));
        version++;
        return this;
    }

    void updateResources(ResourceScope next) {
        if (next == resources) return;
        var updates = new ArrayList<Runnable>();
        if (fallback instanceof MutableStyle mutable) mutable.prepareReferences(next, updates);
        for (var rule : styles.values()) {
            if (rule.style() instanceof MutableStyle mutable) mutable.prepareReferences(next, updates);
        }
        var template = sliderTemplate == null ? null : SliderTemplate.compile(sliderTemplate.declaration(), next);
        var button = buttonTemplate == null ? null : ButtonTemplate.compile(buttonTemplate.declaration(), next);
        updates.forEach(Runnable::run);
        buttonTemplate = button;
        sliderTemplate = template;
        resources = next;
    }

    /** Оформление обычных кнопок. У наследников Button собственный контракт отрисовки. */
    public ButtonTemplate buttonTemplate() {
        return buttonTemplate;
    }

    /** Заменяет оформление кнопок. Значение null возвращает штатную отрисовку. */
    public StylePack buttonTemplate(ButtonTemplate template) {
        if (buttonTemplate != template) {
            buttonTemplate = template;
            version++;
        }
        return this;
    }

    /** Общая декларация оформления ползунков этого пакета. */
    public SliderTemplate sliderTemplate() {
        return sliderTemplate;
    }

    /** Заменяет оформление ползунков. Значение null возвращает штатную отрисовку. */
    public StylePack sliderTemplate(SliderTemplate template) {
        if (sliderTemplate != template) {
            sliderTemplate = template;
            version++;
        }
        return this;
    }

    /**
     * Creates a style pack with the given id.
     *
     * @param id pack id; blank values default to {@code style-pack}
     */
    public StylePack(String id) {
        this.id = normalizeOptional(id, "style-pack");
    }

    /**
     * Factory method creating an empty style pack.
     *
     * @param id pack id
     * @return new {@code StylePack}
     */
    @AiDoc(section = "Creation", sectionOrder = 10, order = 10,
            summary = "Creates an empty mutable style pack with a normalized id.")
    @WikiMethod(title = "create(String)", summary = "<key:style.pack.method.create.summary>",
            section = "<key:style.pack.api.section.creation>", sectionOrder = 10, order = 10)
    @WikiReturn("<key:style.pack.method.create.return>")
    public static StylePack create(
            @WikiParameter(name = "id", description = "<key:style.pack.method.create.id>") String id) {
        return new StylePack(id);
    }

    /**
     * Parses a {@code <StylePack>} XML document using the built-in property registry.
     *
     * <p>Provides a concise entry point over {@link StylePackXml#parse(String)} so callers can write
     * {@code StylePack.from(xml)} without depending directly on the codec class.</p>
     *
     * @param xml StylePack XML document
     * @return loaded style pack
     */
    @AiDoc(section = "Creation", sectionOrder = 10, order = 20,
            summary = "Parses a complete XML style pack with the built-in property registry.")
    @WikiMethod(title = "from(String)", summary = "<key:style.pack.method.from.summary>",
            section = "<key:style.pack.api.section.creation>", sectionOrder = 10, order = 20)
    @WikiReturn("<key:style.pack.method.from.return>")
    public static StylePack from(
            @WikiParameter(name = "xml", description = "<key:style.pack.method.from.xml>") String xml) {
        return StylePackXml.parse(xml);
    }

    /**
     * Parses a {@code <StylePack>} XML document using the specified property registry.
     *
     * @param xml      StylePack XML document
     * @param registry registry of known style properties
     * @return loaded style pack
     */
    public static StylePack from(String xml, StyleKeyRegistry registry) {
        return StylePackXml.parse(xml, registry);
    }

    private static void addUnique(List<StyleDefinition> result, Set<String> added, StyleDefinition definition) {
        if (definition == null) return;
        if (added.add(definition.id())) {
            result.add(definition);
        }
    }

    private static Style copyStyle(Style style) {
        MutableStyle copy = new MutableStyle();
        for (Map.Entry<WidgetState, Map<StyleKey<?>, Object>> stateEntry : style.values().entrySet()) {
            for (Map.Entry<StyleKey<?>, Object> valueEntry : stateEntry.getValue().entrySet()) {
                copyStyleValue(copy, valueEntry.getKey(), stateEntry.getKey(), valueEntry.getValue());
            }
        }
        if (style instanceof MutableStyle mutable) copy.copyReferences(mutable);
        return copy;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void copyStyleValue(MutableStyle target,
                                       StyleKey<?> key,
                                       WidgetState state,
                                       Object value) {
        Object copiedValue = value;
        if (value instanceof MutableColor color) copiedValue = color.copy();
        else if (value instanceof MutableRect rect) copiedValue = rect.copy();
        else if (value instanceof ShaderDrawOptions || value instanceof TextureGroup) copiedValue = BoxStyle.snapshot(value);
        target.put((StyleKey) key, state, copiedValue);
    }

    private static String normalizeOptional(String value, String fallback) {
        String normalized = value == null ? "" : value.trim();
        return normalized.isEmpty() ? fallback : normalized;
    }

    /**
     * Creates an independent mutable copy of this pack.
     *
     * <p>Definitions and internal maps are copied, and {@link Style} values are cloned into new
     * {@link MutableStyle} instances while preserving state overrides. Tokens, animation definitions,
     * and renderer ids are safely reused because they are immutable.</p>
     *
     * @return mutable copy of this pack
     */
    @AiDoc(section = "Creation", sectionOrder = 10, order = 30,
            summary = "Creates an independent mutable copy of this pack, including state-aware style values.")
    @WikiMethod(title = "<key:style.pack.method.copy.title>",
            summary = "<key:style.pack.method.copy.summary>",
            section = "<key:style.pack.api.section.creation>", sectionOrder = 10, order = 30)
    @WikiReturn("<key:style.pack.method.copy.return>")
    public StylePack copy() {
        StylePack copy = new StylePack(id);
        copy.sliderTemplate = sliderTemplate;
        copy.buttonTemplate = buttonTemplate;
        copy.tokens = tokens;
        copy.resources = resources;
        copy.fallback = copyStyle(fallback);
        copy.fallbackStyleId = fallbackStyleId;
        for (StyleDefinition definition : styles.values()) {
            StyleBackend backend = definition.backend();
            Style copiedStyle = copyStyle(definition.style());
            StyleBackend copiedBackend = backend.customRenderer()
                    ? StyleBackend.custom(backend.rendererId(), copiedStyle)
                    : StyleBackend.declarative(copiedStyle);
            copy.styles.put(definition.id(), new StyleDefinition(
                    definition.id(), definition.selector(), copiedBackend, definition.eventAnimations()));
        }
        copy.widgetBindings.putAll(widgetBindings);
        copy.animations.putAll(animations);
        copy.version = version;
        return copy;
    }

    /**
     * @return style pack id
     */
    public String id() {
        return id;
    }

    /**
     * Sets the style pack id.
     *
     * @param id new id
     * @return this pack for fluent configuration
     */
    public StylePack id(String id) {
        String normalized = normalizeOptional(id, "style-pack");
        if (this.id.equals(normalized)) return this;
        this.id = normalized;
        version++;
        return this;
    }

    /**
     * Returns the fallback style of this pack.
     *
     * @return style resolved via {@link #fallbackStyle(String)} or direct fallback
     */
    public Style fallback() {
        Style fallbackStyle = styleById(fallbackStyleId);
        return fallbackStyle == null ? fallback : fallbackStyle;
    }

    /**
     * Returns the token fallback of this pack.
     *
     * @return immutable token snapshot
     */
    @Override
    public ThemeTokens tokens() {
        return tokens;
    }

    /**
     * Assigns the token fallback without altering the {@link StylePack} rule cascade.
     *
     * @param tokens token snapshot or {@link ThemeTokens#EMPTY}
     * @return this pack for fluent configuration
     */
    public StylePack tokens(ThemeTokens tokens) {
        var next = tokens == null ? ThemeTokens.EMPTY : tokens;
        updateResources(resources.withTokens(next));
        this.tokens = next;
        version++;
        return this;
    }

    /**
     * Sets a direct fallback style.
     *
     * @param fallback style used for widgets without matching definitions
     * @return this pack for fluent configuration
     */
    public StylePack fallback(Style fallback) {
        version += this.fallback.version();
        this.fallback = fallback == null ? Style.EMPTY : fallback;
        this.fallbackStyleId = "";
        version++;
        return this;
    }

    /**
     * Sets the fallback via the id of a style registered in this pack.
     *
     * @param styleId style definition id
     * @return this pack for fluent configuration
     */
    public StylePack fallbackStyle(String styleId) {
        this.fallbackStyleId = normalizeOptional(styleId, "");
        version++;
        return this;
    }

    /**
     * Returns a snapshot of registered styles.
     *
     * @return map of {@code styleId -> StyleDefinition}
     */
    public Map<String, StyleDefinition> styles() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(styles));
    }

    /**
     * Looks up a style definition by id.
     *
     * @param styleId style id
     * @return definition or {@link Optional#empty()}
     */
    public Optional<StyleDefinition> styleDefinition(String styleId) {
        return Optional.ofNullable(styles.get(normalizeOptional(styleId, "")));
    }

    /**
     * Returns the highest-priority style definition for a widget type without class or style-id filters.
     *
     * @param widgetType widget type id
     * @return matching definition or empty
     */
    public Optional<StyleDefinition> styleDefinitionFor(String widgetType) {
        return styleDefinitionFor(widgetType, "", List.of());
    }

    /**
     * Returns the highest-priority style definition for a specific widget.
     *
     * @param widgetType    widget type id
     * @param widgetStyleId explicit widget style id
     * @param styleClasses  widget style classes
     * @return last matching definition in insertion order
     */
    public Optional<StyleDefinition> styleDefinitionFor(String widgetType, String widgetStyleId, Collection<String> styleClasses) {
        List<StyleDefinition> definitions = matchingDefinitions(widgetType, widgetStyleId, styleClasses);
        return definitions.isEmpty() ? Optional.empty() : Optional.of(definitions.get(definitions.size() - 1));
    }

    /**
     * Returns the custom renderer id for a specific widget.
     *
     * @param widgetType    widget type id
     * @param widgetStyleId explicit widget style id
     * @param styleClasses  widget style classes
     * @return renderer id or empty string
     */
    public String rendererIdFor(String widgetType, String widgetStyleId, Collection<String> styleClasses) {
        List<StyleDefinition> definitions = matchingDefinitions(widgetType, widgetStyleId, styleClasses);
        for (int i = definitions.size() - 1; i >= 0; i--) {
            String rendererId = definitions.get(i).rendererId();
            if (!rendererId.isEmpty()) return rendererId;
        }
        if (!fallbackStyleId.isEmpty()) {
            return styleDefinition(fallbackStyleId).map(StyleDefinition::rendererId).orElse("");
        }
        return "";
    }

    /**
     * Adds a declarative style by id.
     *
     * @param styleId style id
     * @param style   style properties
     * @return this pack for fluent configuration
     */
    public StylePack putStyle(String styleId, Style style) {
        return put(StyleDefinition.of(styleId, style));
    }

    /**
     * Adds or replaces a style definition.
     *
     * @param definition style definition
     * @return this pack for fluent configuration
     */
    @AiDoc(section = "Style Rules", sectionOrder = 20, order = 10,
            summary = "Adds or replaces one named immutable style definition.")
    @WikiMethod(title = "put(StyleDefinition)", summary = "<key:style.pack.method.put.summary>",
            section = "<key:style.pack.api.section.rules>", sectionOrder = 20, order = 10)
    @WikiReturn("<key:style.pack.method.fluent.return>")
    @WikiThrows(type = NullPointerException.class, description = "<key:style.pack.method.put.null_throws>")
    public StylePack put(
            @WikiParameter(name = "definition", description = "<key:style.pack.method.put.definition>") StyleDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        var previous = styles.put(definition.id(), definition);
        if (previous != null) version += previous.style().version();
        version++;
        return this;
    }

    /**
     * Removes a style definition and its associated bindings.
     *
     * @param styleId id of the style to remove
     * @return this pack for fluent configuration
     */
    public StylePack removeStyle(String styleId) {
        String normalized = normalizeOptional(styleId, "");
        if (normalized.isEmpty()) return this;
        var removed = styles.remove(normalized);
        if (removed != null) {
            version += removed.style().version();
            widgetBindings.values().removeIf(normalized::equals);
            if (fallbackStyleId.equals(normalized)) {
                fallbackStyleId = "";
            }
            version++;
        }
        return this;
    }

    /**
     * Returns a snapshot of widget-type-to-style-id bindings.
     *
     * @return map of {@code widgetType -> styleId}
     */
    public Map<String, String> widgetBindings() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(widgetBindings));
    }

    /**
     * Returns the style binding for a widget type.
     *
     * @param widgetType widget type id
     * @return style id or empty string
     */
    public String binding(String widgetType) {
        return widgetBindings.getOrDefault(normalizeOptional(widgetType, ""), "");
    }

    /**
     * Binds a widget type to a style id.
     *
     * @param widgetType widget type id
     * @param styleId    style id
     * @return this pack for fluent configuration
     */
    @AiDoc(section = "Style Rules", sectionOrder = 20, order = 20,
            summary = "Binds a widget style type to a base definition id; an empty id removes the binding.")
    @WikiMethod(title = "bind(String, String)", summary = "<key:style.pack.method.bind.summary>",
            section = "<key:style.pack.api.section.rules>", sectionOrder = 20, order = 20)
    @WikiReturn("<key:style.pack.method.fluent.return>")
    public StylePack bind(
            @WikiParameter(name = "widgetType", description = "<key:style.pack.method.bind.widget_type>") String widgetType,
            @WikiParameter(name = "styleId", description = "<key:style.pack.method.bind.style_id>") String styleId) {
        String normalizedWidgetType = normalizeOptional(widgetType, "");
        String normalizedStyleId = normalizeOptional(styleId, "");
        if (normalizedWidgetType.isEmpty()) return this;
        if (Theme.WILDCARD.equals(normalizedWidgetType)) {
            return fallbackStyle(normalizedStyleId);
        }
        if (normalizedStyleId.isEmpty()) {
            widgetBindings.remove(normalizedWidgetType);
        } else {
            widgetBindings.put(normalizedWidgetType, normalizedStyleId);
        }
        version++;
        return this;
    }

    /**
     * Removes the binding for a widget type.
     *
     * @param widgetType widget type id
     * @return this pack for fluent configuration
     */
    public StylePack unbind(String widgetType) {
        return bind(widgetType, "");
    }

    /**
     * Returns a snapshot of registered animation presets.
     *
     * @return map of {@code animationId -> definition}
     */
    public Map<String, StyleAnimationDefinition> animations() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(animations));
    }

    /**
     * Looks up an animation preset by id.
     *
     * @param animationId preset id
     * @return animation definition or empty
     */
    public Optional<StyleAnimationDefinition> animation(String animationId) {
        return Optional.ofNullable(animations.get(normalizeOptional(animationId, "")));
    }

    /**
     * Adds or replaces an animation preset.
     *
     * @param animation animation definition
     * @return this pack for fluent configuration
     */
    @AiDoc(section = "Animations", sectionOrder = 30, order = 10,
            summary = "Adds or replaces one named animation preset.")
    @WikiMethod(title = "putAnimation(StyleAnimationDefinition)", summary = "<key:style.pack.method.put_animation.summary>",
            section = "<key:style.pack.api.section.animations>", sectionOrder = 30, order = 10)
    @WikiReturn("<key:style.pack.method.fluent.return>")
    @WikiThrows(type = NullPointerException.class, description = "<key:style.pack.method.put_animation.null_throws>")
    public StylePack putAnimation(
            @WikiParameter(name = "animation", description = "<key:style.pack.method.put_animation.animation>") StyleAnimationDefinition animation) {
        Objects.requireNonNull(animation, "animation");
        animations.put(animation.id(), animation);
        version++;
        return this;
    }

    /**
     * Removes an animation preset.
     *
     * @param animationId preset id
     * @return this pack for fluent configuration
     */
    public StylePack removeAnimation(String animationId) {
        String normalized = normalizeOptional(animationId, "");
        if (normalized.isEmpty()) return this;
        if (animations.remove(normalized) != null) {
            version++;
        }
        return this;
    }

    /**
     * Returns the animation id bound to an event on a specific style.
     *
     * @param styleId   style id
     * @param eventName event id
     * @return animation id or empty string
     */
    public String eventAnimation(String styleId, String eventName) {
        return styleDefinition(styleId)
                .map(definition -> definition.eventAnimation(eventName))
                .orElse("");
    }

    /**
     * Resolves the effective style for a specific widget.
     *
     * @param widgetType    widget type id
     * @param widgetStyleId explicit widget style id
     * @param styleClasses  widget style classes
     * @return resolved style combining tokens, fallback, and matching definitions
     */
    @AiDoc(section = "Resolution", sectionOrder = 40, order = 10,
            summary = "Resolves tokens, fallback, bindings, explicit style id, and selector rules into one style.")
    @WikiMethod(title = "resolveStyleFor(String, String, Collection)", summary = "<key:style.pack.method.resolve.summary>",
            section = "<key:style.pack.api.section.resolution>", sectionOrder = 40, order = 10)
    @WikiReturn("<key:style.pack.method.resolve.return>")
    public Style resolveStyleFor(
            @WikiParameter(name = "widgetType", description = "<key:style.pack.method.resolve.widget_type>") String widgetType,
            @WikiParameter(name = "widgetStyleId", description = "<key:style.pack.method.resolve.style_id>") String widgetStyleId,
            @WikiParameter(name = "styleClasses", description = "<key:style.pack.method.resolve.classes>") Collection<String> styleClasses) {
        Style tokenStyle = tokens.asStyle();
        Style fallbackStyle = fallback();
        // Пакет может состоять только из ControlTemplate, без правил и базовой палитры.
        if (styles.isEmpty() && tokenStyle == Style.EMPTY && fallbackStyle == Style.EMPTY) return Style.EMPTY;
        List<Style> layers = new ArrayList<>();
        if (tokenStyle != Style.EMPTY) layers.add(tokenStyle);
        if (fallbackStyle != Style.EMPTY) layers.add(fallbackStyle);
        for (StyleDefinition definition : matchingDefinitions(widgetType, widgetStyleId, styleClasses)) {
            layers.add(definition.style());
        }
        return ResolvedStyle.of(layers);
    }

    /**
     * Returns all matching style definitions in application order.
     *
     * @param widgetType    widget type id
     * @param widgetStyleId explicit widget style id
     * @param styleClasses  widget style classes
     * @return definitions from lowest to highest priority, with an explicit style id last
     */
    public List<StyleDefinition> matchingDefinitions(String widgetType, String widgetStyleId, Collection<String> styleClasses) {
        if (styles.isEmpty()) return List.of();
        String normalizedWidgetType = normalizeOptional(widgetType, "");
        String normalizedStyleId = normalizeOptional(widgetStyleId, "");
        List<StyleDefinition> result = new ArrayList<>();
        Set<String> added = new LinkedHashSet<>();

        StyleDefinition explicit = normalizedStyleId.isEmpty() ? null : styles.get(normalizedStyleId);
        StyleDefinition base = definitionByBindingOrType(normalizedWidgetType).orElse(null);
        if (base != explicit) addUnique(result, added, base);
        for (StyleDefinition definition : styles.values()) {
            if (definition != explicit
                    && definition.selector().matches(normalizedWidgetType, normalizedStyleId, styleClasses)) {
                addUnique(result, added, definition);
            }
        }
        addUnique(result, added, explicit);
        return List.copyOf(result);
    }

    @Override
    public long version() {
        // Токены неизменяемы, их замена уже учтена в tokens(...).
        long result = version + fallback.version();
        // Именованный fallback уже входит в styles и учитывается только один раз.
        if (styles.isEmpty()) return result;
        for (StyleDefinition definition : styles.values()) {
            result += definition.style().version();
        }
        return result;
    }

    @Override
    public Style styleFor(String widgetType) {
        return resolveStyleFor(widgetType, "", List.of());
    }

    @Override
    public Style styleFor(String widgetType, String styleId, Collection<String> styleClasses) {
        return resolveStyleFor(widgetType, styleId, styleClasses);
    }

    private Optional<StyleDefinition> definitionByBindingOrType(String widgetType) {
        if (widgetType == null || widgetType.isEmpty()) return Optional.empty();
        String boundStyleId = widgetBindings.get(widgetType);
        if (boundStyleId != null && !boundStyleId.isEmpty()) {
            return styleDefinition(boundStyleId);
        }
        return Optional.ofNullable(styles.get(widgetType));
    }

    private Style styleById(String styleId) {
        String normalized = normalizeOptional(styleId, "");
        if (normalized.isEmpty()) return null;
        StyleDefinition definition = styles.get(normalized);
        return definition == null ? null : definition.style();
    }
}
