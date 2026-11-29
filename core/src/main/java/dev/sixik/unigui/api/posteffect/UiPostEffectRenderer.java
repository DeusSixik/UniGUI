package dev.sixik.unigui.api.posteffect;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.render.RenderBackend;
import dev.sixik.unigui.api.render.RenderTarget;

import java.util.Objects;

/**
 * Helper for rendering a layer with optional PostEffect fallback.
 *
 * <p>Callers that do not want to know the concrete backend can always invoke this class. If the chain
 * is empty or the backend does not support post-processing, the layer is rendered normally.</p>
 */
@WikiPage(
        title = "UiPostEffectRenderer",
        slug = "ui-post-effect-renderer",
        category = "<key:ui.post.effect.renderer.category>",
        summary = "<key:ui.post.effect.renderer.summary>",
        order = 90
)
@WikiSection(
        title = "<key:ui.post.effect.renderer.section.overview.title>",
        markdown = "<key:ui.post.effect.renderer.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:ui.post.effect.renderer.example.render.title>",
        code = "<key:ui.post.effect.renderer.example.render.code>",
        order = 20
)
@AiDoc(
        summary = "Rendering dispatcher executing post-processed draw lists with transparent fallback.",
        purpose = "Dispatches rendering to UiPostEffectBackend when available, falling back to direct render when unsupported or chain is empty.",
        useWhen = {"Rendering a DrawList subject to potential post-processing filters."},
        related = {"UiPostEffectBackend", "UiPostEffectChain", "UiLayerBounds"}
)
public final class UiPostEffectRenderer {
    private UiPostEffectRenderer() {
    }

    /**
     * Renders the layer to the screen/active target.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.renderer.method.render_default.title>",
            summary = "<key:ui.post.effect.renderer.method.render_default.summary>"
    )
    public static void render(
            @WikiParameter(description = "<key:ui.post.effect.renderer.method.render_default.backend>") RenderBackend backend,
            @WikiParameter(description = "<key:ui.post.effect.renderer.method.render_default.draw_list>") DrawList drawList,
            @WikiParameter(description = "<key:ui.post.effect.renderer.method.render_default.bounds>") UiLayerBounds bounds,
            @WikiParameter(description = "<key:ui.post.effect.renderer.method.render_default.chain>") UiPostEffectChain chain) {
        render(backend, drawList, bounds, chain, null);
    }

    /**
     * Renders the layer into the specified target or screen.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.renderer.method.render_target.title>",
            summary = "<key:ui.post.effect.renderer.method.render_target.summary>"
    )
    public static void render(
            @WikiParameter(description = "<key:ui.post.effect.renderer.method.render_target.backend>") RenderBackend backend,
            @WikiParameter(description = "<key:ui.post.effect.renderer.method.render_target.draw_list>") DrawList drawList,
            @WikiParameter(description = "<key:ui.post.effect.renderer.method.render_target.bounds>") UiLayerBounds bounds,
            @WikiParameter(description = "<key:ui.post.effect.renderer.method.render_target.chain>") UiPostEffectChain chain,
            @WikiParameter(description = "<key:ui.post.effect.renderer.method.render_target.target>") RenderTarget target) {
        Objects.requireNonNull(backend, "backend");
        if (chain == null || chain.isNone() || !(backend instanceof UiPostEffectBackend postBackend)
                || !postBackend.supportsPostEffects()) {
            backend.render(drawList, target);
            return;
        }
        postBackend.renderWithPostEffect(drawList, bounds, chain, target);
    }
}
