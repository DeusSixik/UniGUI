package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * V2 flex layout alignment used by {@code alignItems} and {@code alignSelf}.
 */
@AiDoc(
        summary = "Cross-axis alignment for flex and grid containers (`alignItems`) and individual children (`alignSelf`).",
        purpose = "Controls how items are aligned perpendicular to the main axis or within their grid cell.",
        related = {"LayoutStyle", "AlignContent", "Justify"})
public enum Align {
    /**
     * Inherits the parent's alignment where supported.
     */
    AUTO,
    /**
     * Aligns or places the item at the start of the available area.
     */
    START,
    /**
     * Aligns or places the item at the center of the available area.
     */
    CENTER,
    /**
     * Aligns or places the item at the end of the available area.
     */
    END,
    /**
     * Aligns the item along the first-line baseline.
     */
    BASELINE,
    /**
     * Stretches the item to fill all available space along the cross axis.
     */
    STRETCH
}
