package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Backend contract for measuring and positioning a layout tree.
 *
 * <p>Layout backends operate on UniGUI layout nodes and return logical UI bounds. They do
 * not depend on a specific widget implementation or platform API.</p>
 */
@AiDoc(
        summary = "Backend contract for measuring layout nodes and computing their positions and sizes.",
        purpose = "Lets layout implementations operate on the same immutable input and output types.",
        related = {"LayoutNode", "LayoutInput", "LayoutOutput", "LayoutResult"})
public interface LayoutEngine {
    /**
     * Measures the desired size of the root without assigning child bounds.
     */
    LayoutSize measure(LayoutNode root, LayoutInput input);

    /**
     * Computes layout for the entire tree starting from the root node.
     */
    LayoutOutput compute(LayoutNode root, LayoutInput input);
}
