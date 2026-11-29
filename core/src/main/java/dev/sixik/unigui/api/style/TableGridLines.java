package dev.sixik.unigui.api.style;

/**
 * Set of grid lines drawn by {@code VirtualTableView} between cells.
 */
public enum TableGridLines {
    /**
     * Both horizontal and vertical dividers.
     */
    BOTH,
    /**
     * Horizontal dividers between rows only.
     */
    HORIZONTAL,
    /**
     * Vertical dividers between columns only.
     */
    VERTICAL,
    /**
     * No grid lines are drawn; rows are distinguished by background only.
     */
    NONE;

    /**
     * Returns whether horizontal row dividers are drawn.
     *
     * @return {@code true} if a line is drawn between rows
     */
    public boolean horizontal() {
        return this == BOTH || this == HORIZONTAL;
    }

    /**
     * Returns whether vertical column dividers are drawn.
     *
     * @return {@code true} if a line is drawn between columns
     */
    public boolean vertical() {
        return this == BOTH || this == VERTICAL;
    }
}
