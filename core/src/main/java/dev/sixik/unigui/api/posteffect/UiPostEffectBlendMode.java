package dev.sixik.unigui.api.posteffect;

import dev.sixik.unigui.api.docs.*;

/**
 * Blending mode for a single PostEffect pass.
 *
 * <p>In the first slice, the backend uses this mode as a hint for the shader draw command.
 * Most post-processing passes should write into an empty temporary target using {@link #REPLACE}.</p>
 */
@WikiPage(
        title = "UiPostEffectBlendMode",
        slug = "ui-post-effect-blend-mode",
        category = "<key:ui.post.effect.blend.mode.category>",
        summary = "<key:ui.post.effect.blend.mode.summary>",
        order = 70
)
@WikiSection(
        title = "<key:ui.post.effect.blend.mode.section.overview.title>",
        markdown = "<key:ui.post.effect.blend.mode.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:ui.post.effect.blend.mode.example.inspect.title>",
        code = "<key:ui.post.effect.blend.mode.example.inspect.code>",
        order = 20
)
@AiDoc(
        summary = "Enumerates framebuffer blending modes for post-processing passes (REPLACE, ALPHA_BLEND, ADDITIVE).",
        purpose = "Informs the graphics backend whether alpha blending or additive equation should be applied.",
        useWhen = {"Configuring blend modes on a UiPostEffectPass."},
        related = {"UiPostEffectPass"}
)
public enum UiPostEffectBlendMode {
    /**
     * Pass replaces the target contents. This is the default mode for ping-pong post-processing.
     */
    REPLACE(false),

    /**
     * Pass blends using standard alpha blending.
     */
    ALPHA_BLEND(true),

    /**
     * Additive mode reserved for backends that support separate blend equations.
     */
    ADDITIVE(true);

    private final boolean blendEnabled;

    UiPostEffectBlendMode(boolean blendEnabled) {
        this.blendEnabled = blendEnabled;
    }

    /**
     * @return {@code true} if the backend should enable blending for the pass
     */
    @WikiMethod(
            title = "<key:ui.post.effect.blend.mode.method.blend_enabled.title>",
            summary = "<key:ui.post.effect.blend.mode.method.blend_enabled.summary>"
    )
    @WikiReturn("<key:ui.post.effect.blend.mode.method.blend_enabled.return>")
    public boolean blendEnabled() {
        return blendEnabled;
    }
}
