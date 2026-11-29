package dev.sixik.unigui.api.render;

/**
 * Render destination into which a backend can output a draw list.
 *
 * <p>A render target may represent the screen, an offscreen framebuffer, or a backend-specific texture target.
 * The public contract exposes only its dimensions and color texture so the result can be reused
 * as a standard {@link TextureHandle}.</p>
 */
public interface RenderTarget {
    /**
     * @return target width in backend pixels
     */
    int width();

    /**
     * @return target height in backend pixels
     */
    int height();

    /**
     * @return color texture of the target
     */
    TextureHandle colorTexture();
}