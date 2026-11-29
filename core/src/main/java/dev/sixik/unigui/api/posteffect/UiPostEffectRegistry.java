package dev.sixik.unigui.api.posteffect;

import dev.sixik.unigui.api.docs.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

/**
 * Registry of named UI PostEffect definitions.
 *
 * <p>The registry stores only backend-neutral data. The backend decides how to load shader sources,
 * create temporary targets, and execute passes. The global registry is used by the Java API, XML/XAML,
 * and future StylePack resolvers as the shared store for standard and custom effects.</p>
 */
@WikiPage(
        title = "UiPostEffectRegistry",
        slug = "ui-post-effect-registry",
        category = "<key:ui.post.effect.registry.category>",
        summary = "<key:ui.post.effect.registry.summary>",
        order = 60
)
@WikiSection(
        title = "<key:ui.post.effect.registry.section.overview.title>",
        markdown = "<key:ui.post.effect.registry.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:ui.post.effect.registry.example.register.title>",
        code = "<key:ui.post.effect.registry.example.register.code>",
        order = 20
)
@AiDoc(
        summary = "Registry repository storing named post-effect definitions accessible by string identifier.",
        purpose = "Acts as a central repository for built-in, modded, and StylePack post-processing effects.",
        useWhen = {"Registering custom effects or resolving effect pipelines by name."},
        related = {"UiPostEffectDefinition", "UiPostEffects", "UiPostEffectChain"}
)
public final class UiPostEffectRegistry {
    private static final UiPostEffectRegistry GLOBAL = new UiPostEffectRegistry();

    private final LinkedHashMap<String, UiPostEffectDefinition> definitions = new LinkedHashMap<>();

    /**
     * @return global effects registry
     */
    @WikiMethod(
            title = "<key:ui.post.effect.registry.method.global.title>",
            summary = "<key:ui.post.effect.registry.method.global.summary>"
    )
    @WikiReturn("<key:ui.post.effect.registry.method.global.return>")
    public static UiPostEffectRegistry global() {
        return GLOBAL;
    }

    private static String normalizeId(String id) {
        String normalized = id == null ? "" : id.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    /**
     * Registers a definition by its id. Re-registering an existing id replaces the previous entry.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.registry.method.register.title>",
            summary = "<key:ui.post.effect.registry.method.register.summary>"
    )
    @WikiReturn("<key:ui.post.effect.registry.method.register.return>")
    public synchronized UiPostEffectRegistry register(
            @WikiParameter(description = "<key:ui.post.effect.registry.method.register.definition>") UiPostEffectDefinition definition) {
        if (definition == null) return this;
        definitions.put(definition.id(), definition.copy());
        return this;
    }

    /**
     * Removes an effect from the registry.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.registry.method.unregister.title>",
            summary = "<key:ui.post.effect.registry.method.unregister.summary>"
    )
    @WikiReturn("<key:ui.post.effect.registry.method.unregister.return>")
    public synchronized boolean unregister(
            @WikiParameter(description = "<key:ui.post.effect.registry.method.unregister.id>") String id) {
        String normalized = normalizeId(id);
        return normalized != null && definitions.remove(normalized) != null;
    }

    /**
     * Finds a definition by id.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.registry.method.find.title>",
            summary = "<key:ui.post.effect.registry.method.find.summary>"
    )
    @WikiReturn("<key:ui.post.effect.registry.method.find.return>")
    public synchronized Optional<UiPostEffectDefinition> find(
            @WikiParameter(description = "<key:ui.post.effect.registry.method.find.id>") String id) {
        String normalized = normalizeId(id);
        if (normalized == null) return Optional.empty();
        UiPostEffectDefinition definition = definitions.get(normalized);
        return definition == null ? Optional.empty() : Optional.of(definition.copy());
    }

    /**
     * @return snapshot of all registered definitions
     */
    @WikiMethod(
            title = "<key:ui.post.effect.registry.method.definitions.title>",
            summary = "<key:ui.post.effect.registry.method.definitions.summary>"
    )
    @WikiReturn("<key:ui.post.effect.registry.method.definitions.return>")
    public synchronized List<UiPostEffectDefinition> definitions() {
        return definitions.values().stream()
                .map(UiPostEffectDefinition::copy)
                .toList();
    }

    /**
     * @return snapshot of registered effect ids
     */
    @WikiMethod(
            title = "<key:ui.post.effect.registry.method.ids.title>",
            summary = "<key:ui.post.effect.registry.method.ids.summary>"
    )
    @WikiReturn("<key:ui.post.effect.registry.method.ids.return>")
    public synchronized List<String> ids() {
        return List.copyOf(definitions.keySet());
    }
}
