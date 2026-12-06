package dev.sixik.unigui.widgets.rendering;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.MutableVec2;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.math.Transform;
import dev.sixik.unigui.api.render.ImageFit;
import dev.sixik.unigui.api.render.TexturePlacement;

/**
 * Maps coordinates between the logical canvas, physical texture and widget rectangle.
 */
final class SceneViewport {
    /**
     * Latest widget bounds in layout coordinates.
     */
    private final MutableRect bounds = new MutableRect();
    /**
     * Texture placement with the displayed UV range.
     */
    private TexturePlacement placement;
    /**
     * Texture fit mode.
     */
    private ImageFit fit;
    /**
     * Texture width in physical pixels.
     */
    private int width;
    /**
     * Texture height in physical pixels.
     */
    private int height;
    /**
     * Logical canvas width.
     */
    private float canvasWidth;
    /**
     * Logical canvas height.
     */
    private float canvasHeight;
    /**
     * 3D pass width in physical pixels.
     */
    private float passWidth;
    /**
     * 3D pass height in physical pixels.
     */
    private float passHeight;
    /**
     * Revision of the coordinate mapping.
     */
    private long revision;

    /**
     * Creates an uninitialized mapping for the first layout pass.
     */
    SceneViewport() {
    }

    /**
     * Updates texture placement and 3D pass dimensions from the render-to-texture configuration.
     *
     * @param rect widget bounds in layout coordinates.
     * @param fit  texture fit mode.
     * @param size logical canvas and physical target dimensions.
     */
    void update(RectView rect, ImageFit fit, RenderToTexture.TargetSize size) {
        float nextPassWidth = Math.min(size.width(), size.logicalWidth() * size.coordinateScale());
        float nextPassHeight = Math.min(size.height(), size.logicalHeight() * size.coordinateScale());
        boolean placementChanged = placement == null || width != size.width() || height != size.height()
                || this.fit != fit || bounds.x() != rect.x() || bounds.y() != rect.y()
                || bounds.width() != rect.width() || bounds.height() != rect.height();
        if (!placementChanged && passWidth == nextPassWidth && passHeight == nextPassHeight
                && canvasWidth == size.logicalWidth() && canvasHeight == size.logicalHeight()) {
            return;
        }
        revision++;
        canvasWidth = size.logicalWidth();
        canvasHeight = size.logicalHeight();
        passWidth = nextPassWidth;
        passHeight = nextPassHeight;
        if (placementChanged) {
            width = size.width();
            height = size.height();
            bounds.set(rect);
            this.fit = fit;
            placement = TexturePlacement.fit(width, height, bounds, fit);
        }
    }

    /**
     * Maps a widget-local point to the canvas. Interpolates UVs within the placed texture and scales
     * each UV by its texture dimension divided by the corresponding 3D pass dimension.
     *
     * @param x   widget-local X.
     * @param y   widget-local Y.
     * @param out result in logical canvas units.
     * @return true for a point in the displayed canvas area.
     */
    boolean toCanvas(float x, float y, MutableVec2 out) {
        float nx = (x + bounds.x() - placement.x()) / placement.width();
        float ny = (y + bounds.y() - placement.y()) / placement.height();
        if (!(nx >= 0 && nx <= 1 && ny >= 0 && ny <= 1)) return false;
        float u = (placement.u() + nx * placement.uWidth()) * width / passWidth;
        float v = (placement.v() + ny * placement.vHeight()) * height / passHeight;
        if (!(u >= 0 && u <= 1 && v >= 0 && v <= 1)) return false;
        out.set(u * canvasWidth, v * canvasHeight);
        return true;
    }

    /**
     * Inverts the texture placement for a pointer captured by a canvas tool. The mapping uses
     * {@code canvasX = (u + nx * uWidth) * width / passWidth * canvasWidth}, where {@code nx}
     * is the pointer's fraction across the placed image and {@code u} and {@code uWidth}
     * describe that image's UV interval. The vertical axis uses the corresponding V values.
     *
     * @param x            widget-local X in UI units
     * @param y            widget-local Y in UI units
     * @param out          mapped point in logical canvas units
     * @param allowOutside whether to extrapolate outside the visible canvas for a captured drag
     * @return true if the point could be mapped
     */
    boolean toOverlayCanvas(float x, float y, MutableVec2 out, boolean allowOutside) {
        if (fit == ImageFit.STRETCH && canvasWidth == bounds.width() && canvasHeight == bounds.height()
                && Math.abs(passWidth - width) <= 1.0f && Math.abs(passHeight - height) <= 1.0f) {
            if (!allowOutside && !(x >= 0 && x <= canvasWidth && y >= 0 && y <= canvasHeight)) return false;
            if (!Float.isFinite(x) || !Float.isFinite(y)) return false;
            out.set(x, y);
            return true;
        }
        if (!(placement.width() > 0 && placement.height() > 0 && passWidth > 0 && passHeight > 0)) return false;
        float imageX = x + (bounds.x() - placement.x());
        float imageY = y + (bounds.y() - placement.y());
        // Multiply by the canvas units per UI unit to preserve exact coordinates at 1:1 scale.
        float cx = placement.u() * width / passWidth * canvasWidth
                + imageX * (canvasWidth / placement.width()) * (width / passWidth) * placement.uWidth();
        float cy = placement.v() * height / passHeight * canvasHeight
                + imageY * (canvasHeight / placement.height()) * (height / passHeight) * placement.vHeight();
        if (!allowOutside && !(imageX >= 0 && imageX <= placement.width() && imageY >= 0
                && imageY <= placement.height() && cx >= 0 && cx <= canvasWidth && cy >= 0 && cy <= canvasHeight)) {
            return false;
        }
        if (allowOutside && (!Float.isFinite(cx) || !Float.isFinite(cy))) return false;
        out.set(cx, cy);
        return true;
    }

    /**
     * Maps overlay commands from canvas coordinates into layout coordinates and clips them to the
     * visible part of the pass. For X, {@code layoutX = x0 + sx * canvasX}, with
     * {@code x0 = placement.x - u * placement.width / uWidth} and
     * {@code sx = (placement.width / uWidth) * (passWidth / width) / canvasWidth}.
     * The Y transform uses the corresponding height and V values.
     *
     * @param transform output with canvas origin and scale in layout units
     * @param clip      output intersection of the placed image and the canvas in layout coordinates
     * @return true when the mapped canvas has a visible area
     */
    boolean overlayGeometry(Transform transform, MutableRect clip) {
        if (!(placement.width() > 0 && placement.height() > 0 && passWidth > 0 && passHeight > 0)) return false;
        float imageWidth = placement.width() / placement.uWidth();
        float imageHeight = placement.height() / placement.vHeight();
        float x = placement.x() - placement.u() * imageWidth;
        float y = placement.y() - placement.v() * imageHeight;
        float drawnWidth = imageWidth * (passWidth / width);
        float drawnHeight = imageHeight * (passHeight / height);
        float left = Math.max(x, placement.x());
        float top = Math.max(y, placement.y());
        float clipWidth = Math.min(x + drawnWidth, placement.x() + placement.width()) - left;
        float clipHeight = Math.min(y + drawnHeight, placement.y() + placement.height()) - top;
        if (!(clipWidth > 0 && clipHeight > 0)) return false;
        transform.position().set(x, y);
        transform.scale().set(drawnWidth / canvasWidth, drawnHeight / canvasHeight);
        clip.set(left, top, clipWidth, clipHeight);
        return true;
    }

    /**
     * Maps a canvas point through UVs to layout coordinates.
     *
     * @param x   canvas X.
     * @param y   canvas Y.
     * @param out result in layout coordinates.
     * @return true for a point in the displayed canvas area.
     */
    boolean fromCanvas(float x, float y, MutableVec2 out) {
        if (!(x >= 0 && x <= canvasWidth && y >= 0 && y <= canvasHeight
                && placement.width() > 0 && placement.height() > 0)) {
            return false;
        }
        float nx = (x / canvasWidth * passWidth / width - placement.u()) / placement.uWidth();
        float ny = (y / canvasHeight * passHeight / height - placement.v()) / placement.vHeight();
        if (!(nx >= 0 && nx <= 1 && ny >= 0 && ny <= 1)) return false;
        out.set(placement.x() + nx * placement.width(), placement.y() + ny * placement.height());
        return true;
    }

    /**
     * Converts horizontal UI displacement to canvas displacement.
     *
     * @param dx X displacement in UI units.
     * @return X displacement in canvas units.
     */
    float canvasDeltaX(float dx) {
        return dx * placement.uWidth() / placement.width() * width / passWidth * canvasWidth;
    }

    /**
     * Converts vertical UI displacement to canvas displacement.
     *
     * @param dy Y displacement in UI units.
     * @return Y displacement in canvas units.
     */
    float canvasDeltaY(float dy) {
        return dy * placement.vHeight() / placement.height() * height / passHeight * canvasHeight;
    }

    /**
     * Reads the placement and size revision.
     *
     * @return revision of the mapping between canvas and widget.
     */
    long revision() {
        return revision;
    }

    /**
     * Reads the logical canvas height.
     *
     * @return height in UI units.
     */
    float canvasHeight() {
        return canvasHeight;
    }

    /**
     * Reads the logical canvas width.
     *
     * @return width in UI units
     */
    float canvasWidth() {
        return canvasWidth;
    }
}
