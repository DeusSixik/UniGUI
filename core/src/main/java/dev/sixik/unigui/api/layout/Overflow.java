package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Controls clipping and scrolling of child content along each axis.
 */
@AiDoc(
        summary = "Per-axis clipping and scroll behavior (`VISIBLE`, `HIDDEN`, `SCROLL`, `AUTO`).",
        purpose = "Determines whether overflowing content renders outside bounds, is clipped, or enables scrolling in `ScrollView`.",
        criticalRules = "If one axis is `VISIBLE` and the other is not, the `VISIBLE` axis resolves to `AUTO`.",
        related = {"LayoutStyle", "ScrollView"})
public enum Overflow {
    /**
     * Content may render outside the widget bounds.
     */
    VISIBLE,
    /**
     * Content is clipped without scrolling.
     */
    HIDDEN,
    /**
     * {@code ScrollView} always enables scrolling along this axis.
     */
    SCROLL,
    /**
     * {@code ScrollView} enables scrolling only when content exceeds the viewport.
     */
    AUTO;

    /**
     * Computes effective horizontal overflow according to the axis combination rule.
     *
     * <p>Per spec, if one axis is {@code visible} and the other is not, {@code visible}
     * computes to {@code auto}.</p>
     *
     * @param overflowX overflow along X
     * @param overflowY overflow along Y
     * @return effective overflow along X
     */
    public static Overflow effectiveHorizontal(Overflow overflowX, Overflow overflowY) {
        Overflow x = overflowX == null ? VISIBLE : overflowX;
        Overflow y = overflowY == null ? VISIBLE : overflowY;
        return x == VISIBLE && y != VISIBLE ? AUTO : x;
    }

    /**
     * Computes effective vertical overflow according to the axis combination rule.
     *
     * @param overflowX overflow along X
     * @param overflowY overflow along Y
     * @return effective overflow along Y
     */
    public static Overflow effectiveVertical(Overflow overflowX, Overflow overflowY) {
        Overflow x = overflowX == null ? VISIBLE : overflowX;
        Overflow y = overflowY == null ? VISIBLE : overflowY;
        return y == VISIBLE && x != VISIBLE ? AUTO : y;
    }
}
