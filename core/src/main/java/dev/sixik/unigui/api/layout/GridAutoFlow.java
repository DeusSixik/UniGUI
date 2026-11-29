package dev.sixik.unigui.api.layout;

/**
 * Auto-placement order for grid items without explicit positions.
 */
public enum GridAutoFlow {
    /**
     * Fills rows sequentially, creating implicit rows as needed.
     */
    ROW,
    /**
     * Fills columns sequentially, creating implicit columns as needed.
     */
    COLUMN,
    /**
     * Row-major order that backfills earlier gaps left by spanning items.
     */
    ROW_DENSE,
    /**
     * Column-major order that backfills earlier gaps left by spanning items.
     */
    COLUMN_DENSE
}
