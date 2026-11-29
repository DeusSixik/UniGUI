package dev.sixik.unigui.api.render;

/**
 * Render target whose lifecycle is managed by UniGUI/runtime.
 *
 * <p>A managed target can be resized and closed. It is used for offscreen rendering, cached subtrees,
 * blur/composite passes, and other scenarios where the backend allocates a temporary framebuffer.</p>
 */
public interface ManagedRenderTarget extends RenderTarget, AutoCloseable {
    /**
     * Resizes the target.
     *
     * @param width  new width in backend pixels
     * @param height new height in backend pixels
     */
    void resize(int width, int height);

    /**
     * @return {@code true} if the target has already been disposed
     */
    boolean isDisposed();

    /**
     * Releases backend resources of the target.
     */
    @Override
    void close();
}