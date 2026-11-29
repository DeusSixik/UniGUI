package dev.sixik.unigui.api.layout;

/**
 * Distributes flex lines along the cross axis of a wrapping container.
 *
 * <p>Equivalent to CSS {@code align-content}. Applies when a container wraps children onto
 * multiple lines; a single line retains {@code align-items} behavior.</p>
 */
public enum AlignContent {
    /**
     * Stretches lines to fill all available space along the cross axis.
     */
    STRETCH,
    /**
     * Packs lines at the start of the cross axis.
     */
    START,
    /**
     * Packs lines at the center of the cross axis.
     */
    CENTER,
    /**
     * Packs lines at the end of the cross axis.
     */
    END,
    /**
     * Distributes free space between lines with no outer edge spacing.
     */
    SPACE_BETWEEN,
    /**
     * Distributes free space around lines with half-size spacing on the outer edges.
     */
    SPACE_AROUND,
    /**
     * Distributes free space evenly around lines with equal spacing on the outer edges.
     */
    SPACE_EVENLY
}
