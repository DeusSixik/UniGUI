package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.math.Transform;

/**
 * Snapshot of a parent widget's transform for draw commands emitted by descendants.
 *
 * <p>RenderContext maintains a stack of such layers so child draw commands can be recorded in
 * root-space while the backend still knows which parent transforms must be applied visually.</p>
 */
@AiDoc(
        summary = "Pooled snapshot pairing widget layout bounds with a 2D Transform for hierarchical command transforms.",
        purpose = "Preserves ancestor transform stacks on recorded DrawCommands without allocating per-frame objects.",
        useWhen = {
                "Inspecting hierarchical transforms attached to a DrawCommand in a RenderBackend.",
                "Copying or mutating transform stack entries inside RenderContext."
        },
        related = {"DrawCommand", "RenderContext", "Transform", "RectView"}
)
public final class TransformLayer {
    private final MutableRect bounds = new MutableRect();
    private final Transform transform = new Transform();

    /**
     * Creates a transform layer.
     *
     * @param bounds    bounds of the widget to which the transform is bound
     * @param transform layer transform
     */
    public TransformLayer(RectView bounds, Transform transform) {
        set(bounds, transform);
    }

    /**
     * Writes layer state into an existing instance without allocating temporary objects.
     *
     * @param bounds    widget bounds; {@code null} means empty bounds
     * @param transform transform; {@code null} means default identity transform
     * @return this layer
     */
    public TransformLayer set(RectView bounds, Transform transform) {
        if (bounds == null) {
            this.bounds.set(0.0f, 0.0f, 0.0f, 0.0f);
        } else {
            this.bounds.set(bounds);
        }
        if (transform == null) {
            resetTransform();
        } else {
            this.transform.copyFrom(transform);
        }
        return this;
    }

    /**
     * Copies state into an existing layer without allocating new objects.
     *
     * @param source state source; {@code null} clears the layer
     * @return this layer
     */
    public TransformLayer copyFrom(TransformLayer source) {
        if (source == null) {
            bounds.set(0.0f, 0.0f, 0.0f, 0.0f);
            resetTransform();
            return this;
        }
        bounds.set(source.bounds);
        transform.copyFrom(source.transform);
        return this;
    }

    private void resetTransform() {
        transform.position().set(0.0f, 0.0f);
        transform.scale().set(1.0f, 1.0f);
        transform.pivot().set(0.0f, 0.0f);
        transform.setRotationDegrees(0.0f);
    }

    /**
     * @return layer bounds
     */
    public RectView bounds() {
        return bounds;
    }

    /**
     * @return layer transform
     */
    public Transform transform() {
        return transform;
    }

    /**
     * @return independent copy of the layer
     */
    public TransformLayer copy() {
        return new TransformLayer(bounds, transform);
    }
}
