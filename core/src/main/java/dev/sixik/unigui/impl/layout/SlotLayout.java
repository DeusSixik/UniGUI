package dev.sixik.unigui.impl.layout;

import dev.sixik.unigui.api.layout.*;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.layout.flex.FlexSolver;
import dev.sixik.unigui.impl.layout.flex.FlexStyleViews;

/**
 * Общее размещение по слотам для не-flex контейнеров (stack, dock, grid, split, панели).
 *
 * <p>Один ребёнок размещается в одном прямоугольном слоте с учётом его отступа, предпочитаемого/min/max
 * размеров и выравнивания. В отличие от устаревших копий на float работает напрямую с {@link LayoutStyle},
 * поэтому процентные размеры вычисляются вместо отката к запасным. Математика соответствует веб-блочной
 * модели: {@code STRETCH} с {@code auto} заполняет слот, иначе желаемый размер ограничивается
 * min/max и размером слота.</p>
 */
public final class SlotLayout {
    private SlotLayout() {
    }

    /** Returns the child's live layout style or the default slot settings for an empty slot. */
    public static LayoutStyle childStyleOf(Widget child) {
        return child == null ? new LayoutStyle() : child.layoutStyle();
    }

    /**
     * Возвращает фиксированный отступ ребёнка из его стиля раскладки.
     *
     * <p>Автоматические стороны здесь обращаются в ноль: внутреннее измерение никогда не поглощает
     * свободное место. Распределение свободного места автоматическим отступам происходит в
     * {@link #placeChild} и flex-ядре.</p>
     *
     * @param child дочерний виджет
     * @return фиксированные отступы, никогда {@code null}
     */
    public static EdgeInsets marginOf(Widget child) {
        LayoutStyle style = childStyleOf(child);
        if (style == null) {
            return EdgeInsets.ZERO;
        }
        return fixedMargins(style);
    }

    /**
     * Возвращает пиксельные отступы с обнулёнными автоматическими сторонами.
     *
     * @param style стиль раскладки
     * @return фиксированные отступы
     */
    public static EdgeInsets fixedMargins(LayoutStyle style) {
        if (style == null) {
            return EdgeInsets.ZERO;
        }
        EdgeInsets margin = style.margin();
        AutoMargins auto = style.marginAuto();
        if (auto == null || !auto.any()) {
            return margin;
        }
        return new EdgeInsets(
                auto.left() ? 0.0f : margin.left(),
                auto.top() ? 0.0f : margin.top(),
                auto.right() ? 0.0f : margin.right(),
                auto.bottom() ? 0.0f : margin.bottom());
    }

    /**
     * Размещает один виджет в слоте с учётом отступа, размеров и выравнивания.
     *
     * @param child      размещаемый виджет
     * @param slotX      x слота
     * @param slotY      y слота
     * @param slotWidth  ширина слота
     * @param slotHeight высота слота
     */
    public static void arrangeChild(Widget child, float slotX, float slotY, float slotWidth, float slotHeight) {
        if (child == null) {
            return;
        }
        child.arrange(placeChild(child, slotX, slotY, slotWidth, slotHeight));
    }

    /**
     * Вычисляет размещённый прямоугольник без раскладки, для адаптеров с пакетными результатами.
     *
     * @param child      размещаемый виджет
     * @param slotX      x слота
     * @param slotY      y слота
     * @param slotWidth  ширина слота
     * @param slotHeight высота слота
     * @return размещённый прямоугольник в координатах слота
     */
    public static MutableRect placeChild(Widget child, float slotX, float slotY, float slotWidth, float slotHeight) {
        LayoutStyle style = childStyleOf(child);
        EdgeInsets margin = style.margin();
        AutoMargins auto = style.marginAuto();
        float marginLeft = auto.left() ? 0.0f : margin.left();
        float marginTop = auto.top() ? 0.0f : margin.top();
        float marginRight = auto.right() ? 0.0f : margin.right();
        float marginBottom = auto.bottom() ? 0.0f : margin.bottom();
        float innerX = slotX + marginLeft;
        float innerY = slotY + marginTop;
        float innerWidth = Math.max(0.0f, slotWidth - marginLeft - marginRight);
        float innerHeight = Math.max(0.0f, slotHeight - marginTop - marginBottom);
        float measuredWidth = child == null ? 0.0f : child.desiredSize().width();
        float measuredHeight = child == null ? 0.0f : child.desiredSize().height();
        float childWidth = slotSize(child, style, true, innerWidth, measuredWidth);
        float childHeight = slotSize(child, style, false, innerHeight, measuredHeight);
        float ratio = style.aspectRatio();
        if (Float.isFinite(ratio) && ratio > 0.0f) {
            boolean widthAuto = style.width().isAuto() || style.width().isContent();
            boolean heightAuto = style.height().isAuto() || style.height().isContent();
            if (widthAuto && !heightAuto) {
                childWidth = resolveAxis(child, style, true, innerWidth, childHeight * ratio);
            } else if (heightAuto && !widthAuto) {
                childHeight = resolveAxis(child, style, false, innerHeight, childWidth / ratio);
            }
        }
        float freeWidth = Float.isFinite(innerWidth) ? Math.max(0, innerWidth - childWidth) : 0;
        float freeHeight = Float.isFinite(innerHeight) ? Math.max(0, innerHeight - childHeight) : 0;
        float childX;
        if (auto.left() && auto.right()) {
            childX = innerX + freeWidth * 0.5f;
        } else if (auto.left()) {
            childX = innerX + freeWidth;
        } else {
            childX = align(innerX, innerWidth, childWidth, style.horizontalAlignment());
        }
        float childY;
        if (auto.top() && auto.bottom()) {
            childY = innerY + freeHeight * 0.5f;
        } else if (auto.top()) {
            childY = innerY + freeHeight;
        } else {
            childY = align(innerY, innerHeight, childHeight, style.verticalAlignment());
        }
        if (style.position() == PositionType.RELATIVE) {
            childX += FlexSolver.relativeOffsetX(FlexStyleViews.of(style), slotWidth);
            childY += FlexSolver.relativeOffsetY(FlexStyleViews.of(style), slotHeight);
        }
        return new MutableRect(childX, childY, childWidth, childHeight);
    }

    /**
     * Вычисляет внешнюю предпочитаемую ширину с учётом горизонтального отступа.
     *
     * @param child    виджет
     * @param fallback размер, если измеренный размер ещё неизвестен
     * @return предпочитаемая ширина с отступом
     */
    public static float preferredWidth(Widget child, float fallback) {
        if (child == null) {
            return 0.0f;
        }
        return preferred(child, childStyleOf(child), true, fallback);
    }

    /**
     * Вычисляет внешнюю предпочитаемую высоту с учётом вертикального отступа.
     *
     * @param child    виджет
     * @param fallback размер, если измеренный размер ещё неизвестен
     * @return предпочитаемая высота с отступом
     */
    public static float preferredHeight(Widget child, float fallback) {
        if (child == null) {
            return 0.0f;
        }
        return preferred(child, childStyleOf(child), false, fallback);
    }

    /**
     * Возвращает измеренную внешнюю ширину с учётом горизонтального отступа.
     *
     * @param child виджет
     * @return желаемая ширина с отступом
     */
    public static float outerDesiredWidth(Widget child) {
        if (child == null) {
            return 0.0f;
        }
        return child.desiredSize().width() + marginOf(child).horizontal();
    }

    /**
     * Возвращает измеренную внешнюю высоту с учётом вертикального отступа.
     *
     * @param child виджет
     * @return желаемая высота с отступом
     */
    public static float outerDesiredHeight(Widget child) {
        if (child == null) {
            return 0.0f;
        }
        return child.desiredSize().height() + marginOf(child).vertical();
    }

    private static float preferred(Widget child, LayoutStyle style, boolean horizontal, float available) {
        EdgeInsets margin = fixedMargins(style);
        SizeValue size = horizontal ? style.width() : style.height();
        SizeValue opposite = horizontal ? style.height() : style.width();
        float measured = horizontal ? child.desiredSize().width() : child.desiredSize().height();
        float ratio = style.aspectRatio();
        float fallback = measuredOrFallback(measured, available);
        if ((size.isAuto() || size.isContent()) && Float.isFinite(ratio) && ratio > 0 && opposite.isPixels()) {
            float counterpart = resolveAxis(child, style, !horizontal, Float.POSITIVE_INFINITY, opposite.value());
            fallback = horizontal ? counterpart * ratio : counterpart / ratio;
        }
        return (horizontal ? margin.horizontal() : margin.vertical())
                + resolveAxis(child, style, horizontal, available, fallback);
    }

    private static float slotSize(Widget child, LayoutStyle style, boolean horizontal, float available, float measured) {
        SizeValue size = horizontal ? style.width() : style.height();
        Alignment alignment = horizontal ? style.horizontalAlignment() : style.verticalAlignment();
        boolean stretch = alignment == Alignment.STRETCH && size.isAuto() && Float.isFinite(available);
        float fallback = stretch ? available : measuredOrFallback(measured, available);
        float result = resolveAxis(child, style, horizontal, available, fallback);
        return stretch ? result : Math.min(available, result);
    }

    static float resolveAxis(Widget child, LayoutStyle style, boolean horizontal, float available, float fallback) {
        SizeValue size = horizontal ? style.width() : style.height();
        SizeValue min = horizontal ? style.minWidth() : style.minHeight();
        SizeValue max = horizontal ? style.maxWidth() : style.maxHeight();
        float lower = 0;
        float upper = fallback;
        if (size.isIntrinsic() || min.isIntrinsic() || max.isIntrinsic()) {
            LayoutSize minimum = child.minContentSize();
            LayoutSize maximum = child.maxContentSize();
            lower = horizontal ? minimum.width() : minimum.height();
            upper = horizontal ? maximum.width() : maximum.height();
        }
        return FlexSolver.resolveAxis(size, min, max, available, fallback, lower, upper, Float.POSITIVE_INFINITY);
    }

    static float align(float start, float available, float size, Alignment alignment) {
        if (!Float.isFinite(available)) return start;
        return switch (alignment == null ? Alignment.STRETCH : alignment) {
            case START, STRETCH, BASELINE -> start;
            case CENTER -> start + (available - size) * 0.5f;
            case END -> start + available - size;
        };
    }

    private static float measuredOrFallback(float measured, float fallback) {
        return measured > 0 || !Float.isFinite(fallback) ? measured : fallback;
    }
}
