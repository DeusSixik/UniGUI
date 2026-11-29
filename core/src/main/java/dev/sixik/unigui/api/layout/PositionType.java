package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Selects positioning inside or outside the layout flow.
 */
@AiDoc(
        summary = "Selects normal-flow (`STATIC`, `RELATIVE`) or out-of-flow (`ABSOLUTE`, `FIXED`) widget positioning.",
        purpose = "Controls whether a widget participates in flex/grid flow and how edge insets offset or anchor it.",
        criticalRules = {
                "`ABSOLUTE` removes the widget from normal flow and anchors it to the parent content area.",
                "In the current implementation, `FIXED` behaves relative to the nearest layout host, not the screen viewport."
        },
        related = {"LayoutStyle"})
public enum PositionType {
    /**
     * Normal flow; edge insets are ignored.
     */
    STATIC,
    /**
     * Participates in normal flow, then shifts by {@code left/top}
     * without affecting sibling layout.
     */
    RELATIVE,
    /**
     * Positioned relative to the parent's content area using insets and dimensions.
     */
    ABSOLUTE,
    /**
     * Out of flow like {@code ABSOLUTE} in the current version: positioned
     * relative to the nearest host rather than the viewport. True viewport
     * anchoring is handled via overlay hosts.
     */
    FIXED
}
