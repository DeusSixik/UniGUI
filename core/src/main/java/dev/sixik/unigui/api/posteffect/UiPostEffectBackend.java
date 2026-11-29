package dev.sixik.unigui.api.posteffect;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.render.RenderBackend;
import dev.sixik.unigui.api.render.RenderTarget;

/**
 * Optional capability for backends that support executing a UI PostEffect chain.
 *
 * <p>This interface is separated from {@link RenderBackend} so legacy or simple backends can keep
 * only the direct render path. Invoking through {@link UiPostEffectRenderer} automatically falls back to
 * standard {@link RenderBackend#render(DrawList, RenderTarget)} if the backend does not support effects.</p>
 */
@AiDoc(
        summary = "Optional capability interface for RenderBackend implementations that execute post-processing pipelines.",
        purpose = "Allows graphics backends to declare support for multi-pass shaders and offscreen ping-pong buffers.",
        useWhen = {"Implementing custom graphics backends with post-processing support."},
        related = {"RenderBackend", "UiPostEffectRenderer", "UiPostEffectChain"}
)
public interface UiPostEffectBackend {
    /**
     * @return {@code true} if the backend can execute post-processing passes
     */
    default boolean supportsPostEffects() {
        return false;
    }

    /**
     * Renders the draw list to the screen/active target with the post effect applied.
     */
    default void renderWithPostEffect(DrawList drawList, UiLayerBounds bounds, UiPostEffectChain chain) {
        renderWithPostEffect(drawList, bounds, chain, null);
    }

    /**
     * Renders the draw list into the specified target with the post effect applied.
     */
    default void renderWithPostEffect(DrawList drawList, UiLayerBounds bounds, UiPostEffectChain chain, RenderTarget target) {
        if (this instanceof RenderBackend backend) {
            backend.render(drawList, target);
            return;
        }
        throw new UnsupportedOperationException("Post effects are not supported by this backend");
    }
}
