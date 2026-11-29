package dev.sixik.unigui.api.style;

/**
 * Shape of the sort direction indicator in a {@code VirtualTableView} header.
 *
 * <p>The indicator is drawn using {@code DrawScope} vector primitives, so it does not depend on
 * the font or on the presence of {@code ^}/{@code v} glyphs in the font atlas.</p>
 */
public enum TableSortIndicatorStyle {
    /**
     * Outlined chevron: pointing up for ascending and down for descending.
     */
    CHEVRON,
    /**
     * Filled triangle pointing up or down.
     */
    TRIANGLE
}
