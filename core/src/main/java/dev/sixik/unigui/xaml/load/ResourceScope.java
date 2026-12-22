package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.api.style.ThemeTokens;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static dev.sixik.unigui.xaml.load.XamlLoader.fail;

/**
 * Цепочка словарей ресурсов: поиск идёт от ближайшего элемента к корню, как в WPF.
 *
 * <p>Текстовые ресурсы подставляются через {@code {StaticResource Accent}} и разбираются конвертером
 * свойства. Для именованных стилей область хранит наборы свойств и разрешает цепочки {@code BasedOn}.</p>
 */
public final class ResourceScope {
    /**
     * Пустая область без ресурсов; корень цепочки.
     */
    public static final ResourceScope EMPTY = new ResourceScope(null, Map.of(), Map.of(), ThemeTokens.EMPTY);

    private final ResourceScope parent;
    private final Map<String, StyleVariable> declarations;
    private final Map<String, StyleVariable> entries = new LinkedHashMap<>();
    private final Map<String, StyleDef> styles;
    private final ThemeTokens tokens;

    ResourceScope(ResourceScope parent, Map<String, StyleVariable> declarations, Map<String, StyleDef> styles) {
        this(parent, declarations, styles, parent.tokens);
    }

    private ResourceScope(ResourceScope parent, Map<String, StyleVariable> declarations,
                          Map<String, StyleDef> styles, ThemeTokens tokens) {
        this.parent = parent;
        this.declarations = Collections.unmodifiableMap(new LinkedHashMap<>(declarations));
        this.styles = Map.copyOf(styles);
        this.tokens = tokens;
        // Вычисляем граф ссылок один раз, в области объявления, включая ссылки вперёд.
        var path = new LinkedHashSet<String>();
        for (String key : declarations.keySet()) lookup(key, path);
    }

    /** Исходные объявления текущего словаря, включая ссылки на другие ключи. */
    public Map<String, StyleVariable> declarations() {
        return declarations;
    }

    /** Собирает новый снимок с той же разметкой и другим набором токенов темы. */
    public ResourceScope withTokens(ThemeTokens tokens) {
        if (this.tokens == tokens) return this;
        return new ResourceScope(parent == null ? null : parent.withTokens(tokens), declarations, styles, tokens);
    }

    /** Меняет одно объявление с проверкой всех зависящих от него ресурсов. */
    public ResourceScope withValue(String key, String value) {
        var original = declarations.get(key);
        if (original == null) throw new IllegalArgumentException("Unknown resource '" + key + "'");
        var next = new LinkedHashMap<>(declarations);
        next.put(key, new StyleVariable(original.type(), value.trim()));
        return new ResourceScope(parent, next, styles, tokens);
    }

    private StyleVariable lookup(String key, Set<String> path) {
        StyleVariable result = entries.get(key);
        if (result != null) return result;
        StyleVariable declaration = declarations.get(key);
        if (declaration == null) {
            if (parent != null) return parent.lookup(key, path);
            return StyleVariable.token(tokens, key);
        }
        if (path.size() >= 128) throw new IllegalArgumentException("Resource chain too deep at '" + key + "'");
        if (!path.add(key)) throw new IllegalArgumentException("Resource cycle: " + String.join(" -> ", path) + " -> " + key);
        String text = declaration.text();
        if (declaration.typed() && MarkupExtensions.isExtension(text)) {
            var reference = (UiValue.Extension) MarkupExtensions.parse(text, null);
            var source = resolve(reference, path);
            if (source.typed() && !declaration.type().equals(source.type())) {
                throw source.mismatch(key, declaration.type());
            }
            text = source.text();
        }
        result = new StyleVariable(declaration.type(), text);
        result.validate(key);
        entries.put(key, result);
        path.remove(key);
        return result;
    }

    private static String key(UiValue.Extension use) {
        if (!use.name().local().equals("StaticResource")
                || !(use.argument("ResourceKey", 0) instanceof UiValue.Literal name) || name.text().isBlank()
                || use.positional().size() + use.named().size() != (use.named().containsKey("Fallback") ? 2 : 1)) {
            throw new IllegalArgumentException("StaticResource requires a key and optional Fallback");
        }
        return name.text().trim();
    }

    private StyleVariable resolve(UiValue.Extension use, Set<String> path) {
        String name = key(use);
        StyleVariable result = lookup(name, path);
        if (result != null) return result;
        var fallback = use.named().get("Fallback");
        if (fallback instanceof UiValue.Literal literal) return new StyleVariable("String", literal.text());
        if (fallback instanceof UiValue.Extension other) return resolve(other, path);
        throw new IllegalArgumentException("Resource '" + name + "' was not found");
    }

    /** Проверяет тип ссылки перед разбором значения штатным конвертером свойства. */
    public String resolve(UiValue.Extension use, Class<?> target) {
        var value = resolve(use, Set.of());
        if (target != Object.class && !value.accepts(target)) throw value.mismatch(key(use), target.getSimpleName());
        return value.text();
    }

    /** Adds resources declared on the node, preserving lookup in enclosing scopes. */
    public ResourceScope withResources(UiNode node) {
        for (UiProperty property : node.properties()) {
            if (!XamlLoader.isElementForm(property) || !property.name().local().equals("Resources")) continue;
            Map<String, StyleVariable> entries = new LinkedHashMap<>();
            Map<String, StyleDef> styles = new LinkedHashMap<>();
            if (property.value() instanceof UiValue.Elements matchedElements6) {
                for (UiContent item : matchedElements6.content()) {
                    if (item instanceof UiNode entry) readResource(entry, entries, styles);
                    else if (item instanceof UiContent.Text text && !text.blank()) {
                        throw fail(property.location(), "Property element 'Resources' cannot contain text content.");
                    }
                }
            } else if (!(property.value() instanceof UiValue.Literal matchedLiteral7) || !matchedLiteral7.text().isBlank()) {
                throw fail(property.location(), "Property element 'Resources' cannot contain text content.");
            }
            try {
                return entries.isEmpty() && styles.isEmpty() ? this : new ResourceScope(this, entries, styles);
            } catch (IllegalArgumentException failure) {
                throw fail(property.location(), failure.getMessage());
            }
        }
        return this;
    }

    private static void readResource(UiNode entry, Map<String, StyleVariable> entries, Map<String, StyleDef> styles) {
        if (entry.type().local().equals("Style") && (entry.type().namespace().isEmpty()
                || entry.type().namespace().equals(Schema.UI_NAMESPACE))) {
            StyleDef style = StyleDef.read(entry, XamlLoader::fail);
            if (styles.putIfAbsent(style.key(), style) != null) {
                throw fail(entry.location(), "Duplicate resource key '" + style.key() + "'.");
            }
            return;
        }
        if (!XamlNamespaces.isLanguage(entry.type().namespace())) {
            throw fail(entry.location(), "Resources can only hold x: entries such as <x:String>, got '<"
                    + entry.type().qualified() + ">'. Use <Style> for property sets and a component for reusable widgets.");
        }
        String key = null;
        for (UiProperty property : entry.properties()) {
            if (property.owner() == null && property.name().local().equals("Key")
                    && XamlNamespaces.isLanguage(property.name().namespace())
                    && property.value() instanceof UiValue.Literal matchedLiteral8) {
                key = matchedLiteral8.text().trim();
            }
        }
        if (key == null || key.isEmpty()) {
            throw fail(entry.location(), "Resource entry <" + entry.type().qualified() + "> requires x:Key.");
        }
        if (entries.putIfAbsent(key, new StyleVariable(entry.type().local(), entry.text().trim())) != null) {
            throw fail(entry.location(), "Duplicate resource key '" + key + "'.");
        }
    }

    /** Resolves the named style and verifies its target without applying any setters. */
    public List<StyleDef.Setter> resolveStyle(UiProperty reference, Schema schema, TypeInfo<?> type,
                                             Class<? extends Widget> widgetClass) {
        String key = StyleDef.keyOf(reference.value());
        if (key == null || key.isEmpty()) {
            throw fail(reference.location(), "Style must be a style key or {StaticResource key}.");
        }
        List<StyleDef.Setter> setters;
        try {
            setters = resolveStyle(key);
            StyleDef direct = findStyle(key).orElseThrow();
            if (direct.targetType() != null) {
                TypeInfo<?> target = schema.type(direct.targetType()).orElse(null);
                if (target == null || !target.javaType().isAssignableFrom(widgetClass)) {
                    throw new IllegalArgumentException("Style '" + key + "' targets " + direct.targetType().local()
                            + " but is applied to " + type.name().local());
                }
            }
        } catch (IllegalArgumentException failure) {
            throw fail(reference.location(), failure.getMessage());
        }
        return setters;
    }

    /**
     * Находит стиль-ресурс, поднимаясь по вложенным областям.
     *
     * @param key ключ
     * @return стиль или пусто
     */
    public Optional<StyleDef> findStyle(String key) {
        for (ResourceScope scope = this; scope != null; scope = scope.parent) {
            StyleDef value = scope.styles.get(key);
            if (value != null) return Optional.of(value);
        }
        return Optional.empty();
    }

    /**
     * Значения свойств стиля с учётом цепочки {@code BasedOn}: базовые первыми, переопределённые заменяются.
     *
     * @param key ключ стиля
     * @return значения в порядке применения
     * @throws IllegalArgumentException если стиль или его база не найдены либо цепочка зациклена
     */
    public java.util.List<StyleDef.Setter> resolveStyle(String key) {
        java.util.List<StyleDef> chain = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        String current = key;
        while (current != null) {
            if (!seen.add(current)) throw new IllegalArgumentException("Style '" + key + "' is based on itself");
            String lookup = current;
            StyleDef style = findStyle(lookup).orElseThrow(() -> new IllegalArgumentException(
                    "Style '" + lookup + "' was not found"));
            chain.add(0, style);
            current = style.basedOn();
        }
        java.util.Map<String, StyleDef.Setter> merged = new java.util.LinkedHashMap<>();
        for (StyleDef style : chain) for (StyleDef.Setter setter : style.setters()) merged.put(setter.name(), setter);
        return new java.util.ArrayList<>(merged.values());
    }

    /**
     * Ищет ресурс по ключу.
     *
     * @param key ключ {@code x:Key}
     * @return текст ресурса, если он найден в этой области или в одной из внешних
     */
    public Optional<String> find(String key) {
        return Optional.ofNullable(lookup(key, Set.of())).map(StyleVariable::text);
    }
}
