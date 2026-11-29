package dev.sixik.unigui.api.layout;

/**
 * Legacy per-axis area alignment retained for backward compatibility.
 */
public enum Alignment {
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
     * Stretches the item to fill all available space along the axis.
     */
    STRETCH
}
