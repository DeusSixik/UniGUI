package dev.sixik.unigui.api.widget.render;

import dev.sixik.unigui.api.docs.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Registry for Java renderers that can be referenced by a declarative {@code StylePack}.
 *
 * <p>The primary path of the new style system is a declarative {@code RenderPlan}, which can be
 * edited as data. However, not every visual effect is convenient or possible to express as style
 * properties. For those cases there is an escape hatch: a renderer is registered under a string id,
 * and {@code StyleDefinition} stores that id via {@code renderer="..."} in XML or via
 * {@code StyleDefinition.custom(...)} in Java.</p>
 *
 * <p>All renderers implement the single {@link WidgetRender} interface: one interface, one method.
 * A semantic role separates, for instance, a regular button renderer from a checkbox control.
 * A renderer without a role ({@link WidgetRole#UNSPECIFIED}) is accepted for any role.</p>
 *
 * <pre>{@code
 * WidgetRenderRegistry.global().register(
 *         "testmod:destiny/button",
 *         WidgetRole.BUTTON,
 *         DestinyLikeButtonRenders.DEFAULT);
 *
 * StyleDefinition destiny = StyleDefinition.custom(
 *         "button.destiny",
 *         "testmod:destiny/button",
 *         style)
 *         .target(Button.STYLE_TYPE);
 * }</pre>
 *
 * <p>Renderer precedence on a widget is typically: per-instance renderer, style-assigned renderer,
 * declarative {@code RenderPlan}, then the default renderer from {@code WidgetsRender}.</p>
 *
 * @see dev.sixik.unigui.api.style.StyleDefinition#custom(String, String, dev.sixik.unigui.api.style.Style)
 * @see dev.sixik.unigui.api.style.StyleBackend.Custom
 */
@AiDoc(
        summary = "Thread-safe registry mapping string renderer ids and optional WidgetRole constraints to WidgetRender implementations.",
        purpose = "Provides a lookup and role-validation bridge between declarative styles/XML (renderer=\"...\") and procedural Java WidgetRender instances.",
        useWhen = {
                "Registering custom Java WidgetRender implementations under stable string ids.",
                "Resolving renderer ids from style packs with semantic role verification."
        },
        related = {"WidgetRender", "WidgetRole"}
)
@WikiPage(
        title = "WidgetRenderRegistry",
        slug = "widget-render-registry",
        category = "<key:widget.base.category>",
        summary = "<key:widget.render.registry.summary>",
        order = 40)
@WikiSection(title = "<key:widget.render.registry.section.overview.title>", markdown = "<key:widget.render.registry.section.overview.body>", order = 10)
@WikiExample(title = "<key:widget.render.registry.example.basic.title>", code = "<key:widget.render.registry.example.basic.code>", order = 10)
@WikiLink(label = "WidgetRender", target = "page:widget-render")
@WikiLink(label = "StyleDefinition", target = "page:style-definition")
public final class WidgetRenderRegistry {
    private static final WidgetRenderRegistry GLOBAL = new WidgetRenderRegistry();

    private final Map<String, RegisteredRenderer> renderers = new ConcurrentHashMap<>();
    /**
     * Registry version; incremented on every renderer replacement or removal.
     */
    private final AtomicLong version = new AtomicLong();

    /**
     * Returns the global renderer registry.
     *
     * <p>This is sufficient for mods and normal runtime usage. A separate instance can be created
     * manually for tests or isolated tooling, though widgets look up the global registry by default.</p>
     *
     * @return process-wide shared registry
     */
    public static WidgetRenderRegistry global() {
        return GLOBAL;
    }

    private static String normalizeRequired(String value, String name) {
        String normalized = normalize(value);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " cannot be empty");
        }
        return normalized;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * Registers a renderer under a stable id.
     *
     * <p>Re-registering the same id replaces the previous renderer. This is convenient for hot-reload
     * dev workflows, while production code should keep ids stable and unique.</p>
     *
     * @param id       string renderer id, e.g. {@code testmod:destiny/button}
     * @param renderer renderer instance
     * @return this registry for fluent chaining
     */
    public WidgetRenderRegistry register(String id, WidgetRender renderer) {
        return register(id, WidgetRole.UNSPECIFIED, renderer);
    }

    /**
     * Registers a renderer with an explicit semantic role.
     *
     * <p>The role prevents assigning, for example, a regular button renderer to a checkbox control.
     * A renderer with no declared role is accepted for any expected role.</p>
     *
     * @param id       string renderer id
     * @param role     semantic role this renderer is intended for
     * @param renderer renderer instance
     * @return this registry for fluent chaining
     */
    public WidgetRenderRegistry register(String id, WidgetRole role, WidgetRender renderer) {
        String normalized = normalizeRequired(id, "id");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(renderer, "renderer");
        if (!role.accepts(renderer.role())) {
            throw new IllegalArgumentException("Renderer '" + normalized + "' has role "
                    + renderer.role() + ", expected " + role);
        }
        renderers.put(normalized, new RegisteredRenderer(normalized, role, renderer));
        version.incrementAndGet();
        return this;
    }

    /**
     * Returns the registry version for invalidating cached renderer resolutions.
     *
     * @return monotonically increasing registry version
     */
    public long version() {
        return version.get();
    }

    /**
     * Removes a renderer from the registry.
     *
     * @param id renderer id; blank ids are ignored
     * @return this registry for fluent chaining
     */
    public WidgetRenderRegistry unregister(String id) {
        String normalized = normalize(id);
        if (!normalized.isEmpty()) {
            if (renderers.remove(normalized) != null) version.incrementAndGet();
        }
        return this;
    }

    /**
     * Returns the full descriptor of a registered renderer.
     *
     * @param id renderer id
     * @return renderer descriptor, or {@link Optional#empty()}
     */
    public Optional<RegisteredRenderer> descriptor(String id) {
        return Optional.ofNullable(renderers.get(normalize(id)));
    }

    /**
     * Returns a renderer by id.
     *
     * @param id renderer id
     * @return renderer, or {@link Optional#empty()}
     */
    public Optional<WidgetRender> renderer(String id) {
        return renderer(id, WidgetRole.UNSPECIFIED);
    }

    /**
     * Returns a renderer only if its role is compatible with the expected role.
     *
     * @param id   renderer id
     * @param role expected widget role
     * @return compatible renderer, or {@link Optional#empty()}
     */
    public Optional<WidgetRender> renderer(String id, WidgetRole role) {
        Objects.requireNonNull(role, "role");
        RegisteredRenderer descriptor = renderers.get(normalize(id));
        if (descriptor == null || !role.accepts(descriptor.role())) {
            return Optional.empty();
        }
        return Optional.of(descriptor.renderer());
    }

    /**
     * Resolves a renderer style-key value into a concrete renderer object.
     *
     * <p>{@code value} may already be a renderer instance or a string id. If the value is empty,
     * unknown, or incompatible with the role, {@code fallback} is returned.</p>
     *
     * @param value    renderer instance or string renderer id
     * @param fallback fallback value
     * @return resolved renderer, or {@code fallback}
     */
    public WidgetRender resolve(Object value, WidgetRender fallback) {
        return resolve(WidgetRole.UNSPECIFIED, value, fallback);
    }

    /**
     * Resolves a renderer with semantic role validation.
     *
     * @param role     expected widget role
     * @param value    renderer instance or string id
     * @param fallback fallback value
     * @return compatible renderer, or {@code fallback}
     */
    public WidgetRender resolve(WidgetRole role, Object value, WidgetRender fallback) {
        Objects.requireNonNull(role, "role");
        if (value instanceof WidgetRender renderer && role.accepts(renderer.role())) {
            return renderer;
        }
        if (value instanceof String id) {
            return renderer(id, role).orElse(fallback);
        }
        return fallback;
    }

    /**
     * Returns a read-only snapshot of all registered renderers.
     *
     * @return snapshot of descriptors currently in the registry
     */
    public Collection<RegisteredRenderer> descriptors() {
        return Collections.unmodifiableCollection(new LinkedHashMap<>(renderers).values());
    }

    /**
     * Descriptor of a single renderer entry in the registry.
     *
     * @param id       string renderer id
     * @param role     semantic role of the renderer
     * @param renderer renderer instance
     */
    public record RegisteredRenderer(String id, WidgetRole role, WidgetRender renderer) {
        /**
         * Compatibility constructor for callers without a semantic role.
         */
        public RegisteredRenderer(String id, WidgetRender renderer) {
            this(id, WidgetRole.UNSPECIFIED, renderer);
        }

        /**
         * Normalizes the id and validates required descriptor fields.
         */
        public RegisteredRenderer {
            id = normalizeRequired(id, "id");
            role = Objects.requireNonNull(role, "role");
            renderer = Objects.requireNonNull(renderer, "renderer");
        }
    }
}
