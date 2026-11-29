package dev.sixik.unigui.api.layout;

/**
 * Per-side automatic margins for flex and slot layout.
 *
 * <p>Equivalent to CSS {@code margin: auto}: an automatic margin absorbs free space along its axis
 * instead of applying a fixed offset. On the main axis, automatic margins share free space and
 * override {@code justify-content}; on the cross axis, a pair of automatic margins centers the
 * item, while a single automatic margin pushes it to the opposite edge.</p>
 *
 * <p>Fixed pixel margins are stored in {@link EdgeInsets} via {@code LayoutStyle.margin()};
 * this type only marks which sides are automatic.</p>
 */
public record AutoMargins(boolean left, boolean top, boolean right, boolean bottom) {
    public static final AutoMargins NONE = new AutoMargins(false, false, false, false);
    public static final AutoMargins ALL = new AutoMargins(true, true, true, true);
    public static final AutoMargins HORIZONTAL = new AutoMargins(true, false, true, false);
    public static final AutoMargins VERTICAL = new AutoMargins(false, true, false, true);

    /**
     * Creates automatic margin flags for the selected sides.
     *
     * @param left   automatic left margin
     * @param top    automatic top margin
     * @param right  automatic right margin
     * @param bottom automatic bottom margin
     * @return margin flags
     */
    public static AutoMargins of(boolean left, boolean top, boolean right, boolean bottom) {
        if (!left && !top && !right && !bottom) {
            return NONE;
        }
        if (left && top && right && bottom) {
            return ALL;
        }
        return new AutoMargins(left, top, right, bottom);
    }

    /**
     * Checks whether at least one side has an automatic margin.
     *
     * @return {@code true} if at least one side is automatic
     */
    public boolean any() {
        return left || top || right || bottom;
    }

    /**
     * Counts automatic margins along the horizontal axis.
     *
     * @return 0, 1, or 2
     */
    public int horizontalCount() {
        return (left ? 1 : 0) + (right ? 1 : 0);
    }

    /**
     * Counts automatic margins along the vertical axis.
     *
     * @return 0, 1, or 2
     */
    public int verticalCount() {
        return (top ? 1 : 0) + (bottom ? 1 : 0);
    }
}
