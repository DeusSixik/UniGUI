package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Distributes flex or grid items along the main axis.
 */
@AiDoc(
        summary = "Main-axis item distribution for flex and grid containers (`justifyContent`).",
        purpose = "Controls how children and remaining free space are arranged along the container's main axis.",
        related = {"LayoutStyle", "Align", "AlignContent"})
public enum Justify {
    /**
     * Aligns or places items at the start of the available area.
     */
    START,
    /**
     * Aligns or places items at the center of the available area.
     */
    CENTER,
    /**
     * Aligns or places items at the end of the available area.
     */
    END,
    /**
     * Distributes free space between items with no outer edge spacing.
     */
    SPACE_BETWEEN,
    /**
     * Distributes free space around items with half-size spacing on the outer edges.
     */
    SPACE_AROUND,
    /**
     * Distributes free space evenly around items with equal spacing on the outer edges.
     */
    SPACE_EVENLY
}
