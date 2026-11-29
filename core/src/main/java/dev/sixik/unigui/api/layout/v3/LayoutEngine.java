package dev.sixik.unigui.api.layout.v3;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Stable contract for the internal V3 layout engine implementation.
 *
 * <p>UniGUI's public API must depend on this abstraction rather than on a concrete
 * Yoga/Taffy binding. This keeps the internal layout backend replaceable while widgets
 * continue to operate against UniGUI's own layout model.</p>
 */
@AiDoc(
        summary = "Stable V3 layout backend contract computing node positions and sizes from a `LayoutNode` tree.",
        purpose = "Decouples widgets and UI trees from the concrete layout solver implementation.",
        related = {"LayoutNode", "LayoutInput", "LayoutOutput", "LayoutResult"})
public interface LayoutEngine {
    /**
     * Computes layout for the entire tree starting from the root node.
     */
    LayoutOutput compute(LayoutNode root, LayoutInput input);
}
