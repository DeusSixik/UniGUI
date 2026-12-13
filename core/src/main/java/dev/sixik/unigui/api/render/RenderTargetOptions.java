package dev.sixik.unigui.api.render;

import java.util.Objects;

/**
 * Immutable creation parameters for an offscreen render target.
 *
 * <p>Options specify whether a depth buffer is required, whether the target should be cleared before rendering,
 * and which debug name to show in backend tools. Equality covers all fields so options can serve as a key
 * in render target caches.</p>
 */
public record RenderTargetOptions(boolean useDepth, boolean clearBeforeRender, String debugName) {
    /**
     * Color-only target without a depth buffer.
     */
    public static final RenderTargetOptions COLOR = new RenderTargetOptions(false, true, "color");

    /**
     * Target with both color and depth buffers.
     */
    public static final RenderTargetOptions COLOR_DEPTH = new RenderTargetOptions(true, true, "color_depth");

    /**
     * Creates target options.
     *
     * @param useDepth          whether a depth buffer is needed
     * @param clearBeforeRender whether to clear the target before each render pass
     * @param debugName         name for diagnostics/backend tooling
     */
    public RenderTargetOptions(boolean useDepth, boolean clearBeforeRender, String debugName) {
        this.useDepth = useDepth;
        this.clearBeforeRender = clearBeforeRender;
        this.debugName = debugName == null || debugName.isBlank() ? "render_target" : debugName;
    }

    /**
     * @return {@code true} if the target should have a depth buffer
     */
    @Override
    public boolean useDepth() {
        return useDepth;
    }

    /**
     * @return {@code true} if the backend should clear the target before a render pass
     */
    @Override
    public boolean clearBeforeRender() {
        return clearBeforeRender;
    }

    /**
     * @return target debug name
     */
    @Override
    public String debugName() {
        return debugName;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) return true;
        if (!(object instanceof RenderTargetOptions matchedRenderTargetOptions1)) return false;
        return useDepth == matchedRenderTargetOptions1.useDepth()
                && clearBeforeRender == matchedRenderTargetOptions1.clearBeforeRender()
                && Objects.equals(debugName, matchedRenderTargetOptions1.debugName());
    }

}