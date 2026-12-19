package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.*;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.impl.layout.engine.FlexLayoutAdapter;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.xaml.XamlProperty;

/**
 * Общая одномерная раскладка. Составные контролы сами создают свои части,
 * а {@link LinearBox} разрешает пользователю добавлять и перемещать детей.
 *
 * @param <T> конкретный виджет
 */
public abstract class LinearLayout<T extends LinearLayout<T>> extends SurfacePanel<T> {
    private float measuredScale = 1.0f;

    protected LinearLayout(Orientation orientation) {
        layoutStyle().flexDirection(orientation == Orientation.HORIZONTAL ? FlexDirection.ROW : FlexDirection.COLUMN);
        // Поверхность по умолчанию выключена: LinearBox исторически прозрачный
        // контейнер, и тема не должна его перекрашивать.
        themeEnabled(false);
    }

    /**
     * Возвращает направление раскладки детей.
     *
     * @return горизонтальная или вертикальная ориентация
     */
    public Orientation orientation() {
        return switch (layoutStyle().flexDirection()) {
            case ROW, ROW_REVERSE -> Orientation.HORIZONTAL;
            case COLUMN, COLUMN_REVERSE -> Orientation.VERTICAL;
        };
    }

    /**
     * Меняет направление раскладки детей.
     *
     * <p>При смене направления контейнер обновляет flex-настройки своего
     * {@code LayoutStyle} и инвалидирует layout.</p>
     *
     * @param orientation новое направление; {@code null} трактуется как {@link Orientation#VERTICAL}
     * @return этот контейнер для fluent-настройки
     */
    @XamlProperty(value = "orientation", category = "Layout", defaultValue = "vertical", description = "Main axis used to arrange children.")
    @WikiMethod(order = 20, title = "<key:linear.box.method.orientation.title>", summary = "<key:linear.box.method.orientation.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Layout", sectionOrder = 20, order = 20, summary = "Sets orientation (HORIZONTAL or VERTICAL) and updates flex direction.")
    public T orientation(@WikiParameter(description = "<key:linear.box.method.orientation.param>") Orientation orientation) {
        Orientation normalized = orientation == null ? Orientation.VERTICAL : orientation;
        if (orientation() == normalized) return self();
        float gap = spacing();
        layoutStyle().update(style -> {
            style.flexDirection(normalized == Orientation.HORIZONTAL ? FlexDirection.ROW : FlexDirection.COLUMN);
            style.spacing(normalized, gap);
        });
        return self();
    }

    /**
     * Возвращает расстояние между соседними детьми на главной оси.
     *
     * @return spacing в пикселях UI-пространства
     */
    public float spacing() {
        return orientation() == Orientation.HORIZONTAL ? layoutStyle().columnGap() : layoutStyle().rowGap();
    }

    /**
     * Задаёт расстояние между соседними детьми на главной оси.
     *
     * @param spacing spacing в пикселях UI-пространства
     * @return этот контейнер для fluent-настройки
     */
    @XamlProperty(value = "spacing", category = "Layout", defaultValue = "0", description = "Gap between adjacent children on the main axis.")
    @WikiMethod(order = 30, title = "<key:linear.box.method.spacing.title>", summary = "<key:linear.box.method.spacing.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Layout", sectionOrder = 20, order = 30, summary = "Sets uniform gap between adjacent children along main axis.")
    public T spacing(@WikiParameter(description = "<key:linear.box.method.spacing.param>") float spacing) {
        if (orientation() == Orientation.HORIZONTAL) layoutStyle().columnGap(spacing);
        else layoutStyle().rowGap(spacing);
        return self();
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(LayoutSize.ZERO);
            return;
        }
        applyQueuedMutations();
        measuredScale = context == null ? 1.0f : context.scale();
        LayoutStyle style = layoutStyle();
        LayoutSize measured = FlexLayoutAdapter.measure(
                children(), context, style.flexDirection(), style.flexWrap(),
                style.rowGap(), style.columnGap(), style);
        setDesiredSize(resolveDesiredSize(context, measured.width(), measured.height()));
    }

    @Override
    public void arrange(RectView bounds) {
        commitLayoutBounds(bounds);
        if (visibility() == Visibility.COLLAPSED) return;
        applyQueuedMutations();
        LayoutStyle style = layoutStyle();
        FlexLayoutAdapter.arrange(
                children(), bounds, style.flexDirection(), style.flexWrap(),
                style.rowGap(), style.columnGap(), style, measuredScale);
    }
}
