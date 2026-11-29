package dev.sixik.unigui.api.widget;

import dev.sixik.unigui.api.math.RectView;

/**
 * Hook for containers whose children's actual screen bounds differ from their layout bounds.
 *
 * <p>The layout engine places a widget into one rectangle, but the render pipeline may additionally
 * apply a scroll offset, zoom, canvas transform, or clipping. Editor overlays, selection boxes,
 * hierarchy previews, and hit diagnostics sometimes require these visual bounds rather than the
 * raw post-arrange bounds. A container can implement this interface and return an adjusted
 * rectangle for its descendant.</p>
 *
 * <p>If the method returns {@code null}, the caller must keep the passed bounds unchanged. This
 * allows attaching the mapper selectively without affecting ordinary containers.</p>
 */
public interface RenderedBoundsMapper {
    /**
     * Transforms a child's arranged bounds into the bounds actually visible on screen.
     *
     * @param child  direct or nested descendant whose visual bounds are requested
     * @param bounds arranged bounds of the child in root/screen coordinates
     * @return visual bounds, or {@code null} if no transformation is needed
     */
    RectView renderedBoundsForChild(Widget child, RectView bounds);
}