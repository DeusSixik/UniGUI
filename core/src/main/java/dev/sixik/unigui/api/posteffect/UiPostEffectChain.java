package dev.sixik.unigui.api.posteffect;

import dev.sixik.unigui.api.docs.*;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collections;
import java.util.List;

/**
 * Reference to a PostEffect pipeline for a UI layer.
 *
 * <p>A chain can be empty, reference a registered effect id, or hold an inline list of passes.
 * The backend resolves passes at render time and falls back to a no-op if the id is unknown.</p>
 */
@WikiPage(
        title = "UiPostEffectChain",
        slug = "ui-post-effect-chain",
        category = "<key:ui.post.effect.chain.category>",
        summary = "<key:ui.post.effect.chain.summary>",
        order = 20
)
@WikiSection(
        title = "<key:ui.post.effect.chain.section.overview.title>",
        markdown = "<key:ui.post.effect.chain.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:ui.post.effect.chain.example.create.title>",
        code = "<key:ui.post.effect.chain.example.create.code>",
        order = 20
)
@AiDoc(
        summary = "Immutable pipeline reference encapsulating post-processing shader passes for a UI layer.",
        purpose = "Allows layers to reference named effects by ID or attach inline shader passes with lazy backend resolution.",
        useWhen = {"Attaching post-processing effects to UniRenderLayer or passing to UiPostEffectRenderer."},
        related = {"UiPostEffects", "UiPostEffectDefinition", "UniRenderLayer"}
)
public final class UiPostEffectChain {
    private static final UiPostEffectChain NONE = new UiPostEffectChain(null, List.of());

    private final String effectId;
    private final List<UiPostEffectPass> passes;

    private UiPostEffectChain(String effectId, List<UiPostEffectPass> passes) {
        this.effectId = normalizeOptionalId(effectId);
        this.passes = copyPasses(passes);
    }

    /**
     * @return chain without post-processing
     */
    @WikiMethod(
            title = "<key:ui.post.effect.chain.method.none.title>",
            summary = "<key:ui.post.effect.chain.method.none.summary>"
    )
    @WikiReturn("<key:ui.post.effect.chain.method.none.return>")
    public static UiPostEffectChain none() {
        return NONE;
    }

    /**
     * Creates a chain referencing a registered effect id.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.chain.method.of_id.title>",
            summary = "<key:ui.post.effect.chain.method.of_id.summary>"
    )
    @WikiReturn("<key:ui.post.effect.chain.method.of_id.return>")
    public static UiPostEffectChain of(
            @WikiParameter(description = "<key:ui.post.effect.chain.method.of_id.effect_id>") String effectId) {
        String normalized = normalizeOptionalId(effectId);
        return normalized == null ? none() : new UiPostEffectChain(normalized, List.of());
    }

    /**
     * Creates a chain from a definition.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.chain.method.of_definition.title>",
            summary = "<key:ui.post.effect.chain.method.of_definition.summary>"
    )
    @WikiReturn("<key:ui.post.effect.chain.method.of_definition.return>")
    public static UiPostEffectChain of(
            @WikiParameter(description = "<key:ui.post.effect.chain.method.of_definition.definition>") UiPostEffectDefinition definition) {
        return definition == null ? none() : new UiPostEffectChain(null, definition.passes());
    }

    /**
     * Creates an inline chain from passes.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.chain.method.of_passes.title>",
            summary = "<key:ui.post.effect.chain.method.of_passes.summary>"
    )
    @WikiReturn("<key:ui.post.effect.chain.method.of_passes.return>")
    public static UiPostEffectChain of(
            @WikiParameter(description = "<key:ui.post.effect.chain.method.of_passes.passes>") List<UiPostEffectPass> passes) {
        return passes == null || passes.isEmpty() ? none() : new UiPostEffectChain(null, passes);
    }

    private static List<UiPostEffectPass> copyPasses(List<UiPostEffectPass> passes) {
        if (passes == null || passes.isEmpty()) return List.of();
        ObjectArrayList<UiPostEffectPass> copy = new ObjectArrayList<>(passes.size());
        for (UiPostEffectPass pass : passes) {
            if (pass != null) {
                copy.add(pass.copy());
            }
        }
        return copy.isEmpty() ? List.of() : Collections.unmodifiableList(copy);
    }

    private static String normalizeOptionalId(String id) {
        String normalized = id == null ? "" : id.trim();
        return normalized.isEmpty() || "none".equalsIgnoreCase(normalized) ? null : normalized;
    }

    /**
     * @return {@code true} if the chain contains no post-processing
     */
    @WikiMethod(
            title = "<key:ui.post.effect.chain.method.is_none.title>",
            summary = "<key:ui.post.effect.chain.method.is_none.summary>"
    )
    @WikiReturn("<key:ui.post.effect.chain.method.is_none.return>")
    public boolean isNone() {
        return effectId == null && passes.isEmpty();
    }

    /**
     * @return effect id, or {@code null} if the chain is inline or none
     */
    @WikiMethod(
            title = "<key:ui.post.effect.chain.method.effect_id.title>",
            summary = "<key:ui.post.effect.chain.method.effect_id.summary>"
    )
    @WikiReturn("<key:ui.post.effect.chain.method.effect_id.return>")
    public String effectId() {
        return effectId;
    }

    /**
     * @return inline passes if the chain was not created from an id
     */
    @WikiMethod(
            title = "<key:ui.post.effect.chain.method.inline_passes.title>",
            summary = "<key:ui.post.effect.chain.method.inline_passes.summary>"
    )
    @WikiReturn("<key:ui.post.effect.chain.method.inline_passes.return>")
    public List<UiPostEffectPass> inlinePasses() {
        return passes;
    }

    /**
     * Resolves the chain into a list of passes via the specified registry.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.chain.method.resolve.title>",
            summary = "<key:ui.post.effect.chain.method.resolve.summary>"
    )
    @WikiReturn("<key:ui.post.effect.chain.method.resolve.return>")
    public List<UiPostEffectPass> resolve(
            @WikiParameter(description = "<key:ui.post.effect.chain.method.resolve.registry>") UiPostEffectRegistry registry) {
        if (!passes.isEmpty()) return passes;
        if (effectId == null) return List.of();
        UiPostEffectRegistry source = registry == null ? UiPostEffectRegistry.global() : registry;
        return source.find(effectId).map(UiPostEffectDefinition::passes).orElse(List.of());
    }

    /**
     * @return independent copy of the chain
     */
    @WikiMethod(
            title = "<key:ui.post.effect.chain.method.copy.title>",
            summary = "<key:ui.post.effect.chain.method.copy.summary>"
    )
    @WikiReturn("<key:ui.post.effect.chain.method.copy.return>")
    public UiPostEffectChain copy() {
        if (this == NONE) return NONE;
        return new UiPostEffectChain(effectId, passes);
    }
}
