package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutConstraints;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.LayoutSize;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.layout.SlotLayout;
import dev.sixik.unigui.impl.layout.flex.FlexSolver;
import dev.sixik.unigui.impl.layout.flex.FlexStyleViews;
import dev.sixik.unigui.impl.widget.PanelChildren;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.xaml.XamlProperty;

import java.util.List;

/**
 * Раскладка двух групп у противоположных краёв строки. Владелец определяет
 * содержимое групп и разрешённые операции над ними.
 *
 * @param <T> конкретный тип строки
 */
public abstract class RowLayout<T extends RowLayout<T>> extends WidgetBase {
    private final PanelChildren parts = new PanelChildren(this);

    /**
     * Дефолтная высота строки в пикселях UI-пространства.
     */
    public static final float DEFAULT_ROW_HEIGHT = 24.0f;
    /**
     * Дефолтное расстояние между группами и элементами.
     */
    public static final float DEFAULT_GAP = 8.0f;

    private float rowHeight = DEFAULT_ROW_HEIGHT;
    private float gap = DEFAULT_GAP;
    private float leftWidth = LayoutConstraints.AUTO;
    private float rightWidth = LayoutConstraints.AUTO;

    protected abstract T self();

    protected abstract List<Widget> leftWidgets();

    protected abstract List<Widget> rightWidgets();

    protected float leftGap() { return 0; }

    protected float rightGap() { return 0; }

    protected final void replacePart(Widget previous, Widget next) {
        parts.replacePart(previous, next);
    }

    private static GroupMeasure measureGroup(List<Widget> widgets,
                                             float availableWidth,
                                             float availableHeight,
                                             float itemGap,
                                             float preferredWidth,
                                             float scale) {
        float groupAvailableWidth = LayoutConstraints.isAuto(preferredWidth)
                ? availableWidth
                : Math.min(Math.max(0.0f, preferredWidth), Math.max(0.0f, availableWidth));
        LayoutContext childContext = new LayoutContext(groupAvailableWidth, availableHeight, scale);
        for (Widget widget : widgets) {
            if (widget.visibility() != Visibility.COLLAPSED) {
                widget.measure(childContext);
            }
        }
        return groupFromDesired(widgets, itemGap, preferredWidth, availableWidth);
    }

    private static GroupMeasure groupFromDesired(List<Widget> widgets,
                                                 float itemGap,
                                                 float preferredWidth,
                                                 float availableWidth) {
        float width = 0.0f;
        float height = 0.0f;
        int count = 0;
        for (Widget widget : widgets) {
            if (widget.visibility() == Visibility.COLLAPSED) continue;
            EdgeInsets margin = SlotLayout.marginOf(widget);
            if (count > 0) width += itemGap;
            width += widget.desiredSize().width() + margin.horizontal();
            height = Math.max(height, widget.desiredSize().height() + margin.vertical());
            count++;
        }
        if (count > 0 && !LayoutConstraints.isAuto(preferredWidth)) {
            width = Math.max(width, preferredWidth);
        }
        width = Math.min(width, Math.max(0.0f, availableWidth));
        return new GroupMeasure(width, height, count);
    }

    private static void arrangeGroup(List<Widget> widgets,
                                     float slotX,
                                     float slotY,
                                     float slotWidth,
                                     float slotHeight,
                                     float itemGap,
                                     float preferredWidth,
                                     boolean alignEnd) {
        if (slotWidth <= 0.0f) {
            arrangeCollapsed(widgets, slotX, slotY);
            return;
        }
        GroupMeasure measured = groupFromDesired(widgets, itemGap, LayoutConstraints.AUTO, Float.POSITIVE_INFINITY);
        if (measured.count() == 0) return;

        boolean singleExplicit = measured.count() == 1 && !LayoutConstraints.isAuto(preferredWidth);
        float cursor = slotX;
        if (alignEnd && !singleExplicit) {
            cursor += Math.max(0.0f, slotWidth - measured.width());
        }

        for (Widget widget : widgets) {
            if (widget.visibility() == Visibility.COLLAPSED) continue;
            EdgeInsets margin = SlotLayout.marginOf(widget);
            float availableForChild = Math.max(0.0f, slotWidth - margin.horizontal());
            float childWidth = singleExplicit
                    ? availableForChild
                    : Math.min(availableForChild, widget.desiredSize().width());
            float childHeight = Math.min(Math.max(0.0f, slotHeight - margin.vertical()), widget.desiredSize().height());
            float childX = cursor + margin.left();
            float childY = slotY + margin.top() + Math.max(0.0f, slotHeight - margin.vertical() - childHeight) * 0.5f;
            dev.sixik.unigui.api.layout.LayoutStyle childStyle = SlotLayout.childStyleOf(widget);
            childX += FlexSolver.relativeOffsetX(FlexStyleViews.of(childStyle), slotWidth);
            childY += FlexSolver.relativeOffsetY(FlexStyleViews.of(childStyle), slotHeight);
            widget.arrange(new MutableRect(childX, childY, childWidth, childHeight));
            cursor += childWidth + margin.horizontal() + itemGap;
        }
    }

    private static void arrangeCollapsed(List<Widget> widgets, float x, float y) {
        for (Widget widget : widgets) {
            if (widget.visibility() != Visibility.COLLAPSED) {
                widget.arrange(new MutableRect(x, y, 0.0f, 0.0f));
            }
        }
    }

    private static float subtractAvailable(float available, float amount) {
        if (!Float.isFinite(available)) return Float.POSITIVE_INFINITY;
        return Math.max(0.0f, available - Math.max(0.0f, amount));
    }

    protected static float normalizeGap(float value, float fallback) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : fallback;
    }

    private static float normalizeSizeOrAuto(float value, float fallback) {
        if (LayoutConstraints.isAuto(value)) return LayoutConstraints.AUTO;
        if (Float.isFinite(value)) return Math.max(0.0f, value);
        return fallback;
    }

    private static boolean bothAuto(float a, float b) {
        return LayoutConstraints.isAuto(a) && LayoutConstraints.isAuto(b);
    }

    /**
     * Возвращает предпочитаемую высоту строки.
     *
     * @return высота строки или {@link LayoutConstraints#AUTO}
     */
    public float rowHeight() {
        return rowHeight;
    }

    /**
     * Задаёт предпочитаемую высоту строки.
     *
     * @param rowHeight высота строки; {@link LayoutConstraints#AUTO} оставляет высоту по содержимому
     * @return эта строка для fluent-настройки
     */
    @XamlProperty(value = "rowHeight", category = "Layout", defaultValue = "24", description = "Preferred row height or auto.")
    @WikiMethod(order = 50, title = "<key:panel.row.widget.method.row_height.title>", summary = "<key:panel.row.widget.method.row_height>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Sizing", sectionOrder = 20, order = 50, summary = "Sets preferred row height in UI pixels.")
    public T rowHeight(@WikiParameter(description = "<key:panel.row.widget.param.row_height>") float rowHeight) {
        float normalized = normalizeSizeOrAuto(rowHeight, DEFAULT_ROW_HEIGHT);
        if (this.rowHeight == normalized || bothAuto(this.rowHeight, normalized)) return self();
        this.rowHeight = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Возвращает расстояние между левой и правой группами.
     *
     * @return gap между группами
     */
    public float gap() {
        return gap;
    }

    /**
     * Задаёт расстояние между левой и правой группами.
     *
     * @param gap gap в пикселях UI-пространства; невалидные значения заменяются дефолтом
     * @return эта строка для fluent-настройки
     */
    @XamlProperty(value = "gap", category = "Layout", defaultValue = "8", description = "Gap between left and right widget groups.")
    @WikiMethod(order = 60, title = "<key:panel.row.widget.method.gap.title>", summary = "<key:panel.row.widget.method.gap>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Sizing", sectionOrder = 20, order = 60, summary = "Sets the distance between groups.")
    public T gap(@WikiParameter(description = "<key:panel.row.widget.param.gap>") float gap) {
        float normalized = normalizeGap(gap, DEFAULT_GAP);
        if (this.gap == normalized) return self();
        this.gap = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Возвращает предпочитаемую ширину левой группы.
     *
     * @return ширина или {@link LayoutConstraints#AUTO}
     */
    public float leftWidth() {
        return leftWidth;
    }

    /**
     * Задаёт предпочитаемую ширину левой группы.
     *
     * @param leftWidth ширина группы или {@link LayoutConstraints#AUTO}
     * @return эта строка для fluent-настройки
     */
    @XamlProperty(value = "leftWidth", category = "Layout", defaultValue = "auto", description = "Preferred width of the left widget group.")
    public T leftWidth(float leftWidth) {
        float normalized = normalizeSizeOrAuto(leftWidth, LayoutConstraints.AUTO);
        if (this.leftWidth == normalized || bothAuto(this.leftWidth, normalized)) return self();
        this.leftWidth = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Возвращает предпочитаемую ширину правой группы.
     *
     * @return ширина или {@link LayoutConstraints#AUTO}
     */
    public float rightWidth() {
        return rightWidth;
    }

    /**
     * Задаёт предпочитаемую ширину правой группы.
     *
     * @param rightWidth ширина группы или {@link LayoutConstraints#AUTO}
     * @return эта строка для fluent-настройки
     */
    @XamlProperty(value = "rightWidth", category = "Layout", defaultValue = "auto", description = "Preferred width of the right widget group.")
    public T rightWidth(float rightWidth) {
        float normalized = normalizeSizeOrAuto(rightWidth, LayoutConstraints.AUTO);
        if (this.rightWidth == normalized || bothAuto(this.rightWidth, normalized)) return self();
        this.rightWidth = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return self();
    }

    @Override
    public List<Widget> children() {
        return parts.children();
    }

    @Override
    public void setUiContextInternal(UIContext context) {
        super.setUiContextInternal(context);
        parts.updateContext(context);
    }

    @Override
    protected void paintChildren(DrawScope draw, boolean custom) {
        parts.renderChildren(draw.context());
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        parts.tick(frame);
    }

    @Override
    public void dispose() {
        parts.dispose();
        super.dispose();
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(LayoutSize.ZERO);
            return;
        }

        EdgeInsets padding = layoutStyle().padding();
        float availableWidth = subtractAvailable(context == null ? Float.POSITIVE_INFINITY : context.availableWidth(), padding.horizontal());
        float availableHeight = subtractAvailable(context == null ? Float.POSITIVE_INFINITY : context.availableHeight(), padding.vertical());

        float scale = context == null ? 1.0f : context.scale();
        GroupMeasure left = measureGroup(leftWidgets(), availableWidth, availableHeight, leftGap(), leftWidth, scale);
        GroupMeasure right = measureGroup(rightWidgets(), availableWidth, availableHeight, rightGap(), rightWidth, scale);
        float contentGap = left.width() > 0.0f && right.width() > 0.0f ? gap : 0.0f;
        float contentWidth = left.width() + contentGap + right.width();
        float contentHeight = Math.max(left.height(), right.height());
        if (!LayoutConstraints.isAuto(rowHeight)) {
            contentHeight = Math.max(contentHeight, rowHeight);
        }

        setDesiredSize(resolveDesiredSize(context,
                contentWidth + padding.horizontal(),
                contentHeight + padding.vertical()));
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        if (visibility() == Visibility.COLLAPSED) return;

        EdgeInsets padding = layoutStyle().padding();
        float contentX = bounds.x() + padding.left();
        float contentY = bounds.y() + padding.top();
        float contentWidth = Math.max(0.0f, bounds.width() - padding.horizontal());
        float contentHeight = Math.max(0.0f, bounds.height() - padding.vertical());

        GroupMeasure left = groupFromDesired(leftWidgets(), leftGap(), leftWidth, contentWidth);
        GroupMeasure right = groupFromDesired(rightWidgets(), rightGap(), rightWidth, contentWidth);
        float contentGap = left.width() > 0.0f && right.width() > 0.0f ? gap : 0.0f;
        float rightSlotWidth = Math.min(right.width(), contentWidth);
        float leftAvailable = Math.max(0.0f, contentWidth - rightSlotWidth - contentGap);
        float leftSlotWidth = Math.min(left.width(), leftAvailable);
        float rightX = contentX + Math.max(0.0f, contentWidth - rightSlotWidth);

        arrangeGroup(leftWidgets(), contentX, contentY, leftSlotWidth, contentHeight, leftGap(), leftWidth, false);
        arrangeGroup(rightWidgets(), rightX, contentY, rightSlotWidth, contentHeight, rightGap(), rightWidth, true);
    }

    private record GroupMeasure(float width, float height, int count) {
    }
}
