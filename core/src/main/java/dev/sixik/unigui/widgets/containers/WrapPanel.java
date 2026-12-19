package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.*;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.impl.layout.engine.FlexLayoutAdapter;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

/**
 * Flow-контейнер, который переносит детей на следующую строку или колонку.
 *
 * <p>{@code WrapPanel} использует тот же flex-адаптер, что и {@link LinearBox},
 * но включает {@code FlexWrap.WRAP}. При горизонтальной ориентации дети идут
 * слева направо и переносятся на новую строку; при вертикальной — сверху вниз
 * и переносятся в новую колонку.</p>
 *
 * <p>{@link #spacing(float)} управляет расстоянием между элементами внутри
 * одной линии, а {@link #lineSpacing(float)} — расстоянием между линиями.</p>
 *
 * <pre>{@code
 * WrapPanel tags = new WrapPanel()
 *         .spacing(4.0f)
 *         .lineSpacing(4.0f);
 * tags.addChild(new Label("alpha"));
 * tags.addChild(new Label("beta"));
 * }</pre>
 *
 * @see LinearBox
 */
@AiDoc(
        summary = "Flow container wrapping children to a new row or column when space is exceeded.",
        purpose = "Implements multi-line flex wrapping. Distinguishes item spacing from line spacing.",
        useWhen = {
                "Layout tag clouds, chips, media galleries, or dynamic tool palettes that must wrap."
        },
        criticalRules = {
                "FlexWrap is set to WRAP.",
                "spacing() governs item-to-item gap; lineSpacing() governs line-to-line gap."
        },
        related = {"LinearBox", "FlexBox", "PanelWidget"},
        examples = @AiDoc.Example(
                title = "Tag cloud",
                code = "WrapPanel tags = new WrapPanel().spacing(4.0f).lineSpacing(4.0f);"))
@WikiPage(
        title = "<key:wrap.panel.title>",
        slug = "wrap-panel",
        category = "<key:wrap.panel.category>",
        summary = "<key:wrap.panel.summary>",
        order = 100)
@WikiSection(title = "<key:wrap.panel.section.overview.title>",
        markdown = "<key:wrap.panel.section.overview.body>", order = 10)
@WikiExample(title = "<key:wrap.panel.example.chips.title>",
        code = "<key:wrap.panel.example.chips.code>", order = 10)
@WikiLink(label = "LinearBox", target = "page:linear-box")
@WikiLink(label = "FlexBox", target = "page:flex-box")
@XamlWidget("WrapPanel")
public final class WrapPanel extends PanelWidget {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.WRAP_PANEL;

    private float measuredScale = 1.0f;

    /**
     * Создаёт горизонтальный wrap-контейнер.
     */
    @WikiMethod(order = 10, title = "<key:wrap.panel.method.ctor.title>", summary = "<key:wrap.panel.method.ctor.summary>")
    @AiDoc(section = "Lifecycle", sectionOrder = 10, order = 10, summary = "Creates a WrapPanel with HORIZONTAL orientation.")
    public WrapPanel() {
        layoutStyle().flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignContent(AlignContent.START);
    }

    /**
     * Возвращает главную ось раскладки.
     *
     * @return текущая ориентация wrap-layout'а
     */
    public Orientation orientation() {
        return switch (layoutStyle().flexDirection()) {
            case ROW, ROW_REVERSE -> Orientation.HORIZONTAL;
            case COLUMN, COLUMN_REVERSE -> Orientation.VERTICAL;
        };
    }

    /**
     * Задаёт главную ось раскладки.
     *
     * @param orientation новая ориентация; {@code null} трактуется как {@link Orientation#HORIZONTAL}
     * @return этот контейнер для fluent-настройки
     */
    @XamlProperty(value = "orientation", category = "Layout", defaultValue = "horizontal", description = "Main axis used before wrapping children.")
    @WikiMethod(order = 20, title = "<key:wrap.panel.method.orientation.title>", summary = "<key:wrap.panel.method.orientation.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Layout", sectionOrder = 20, order = 20, summary = "Sets flow orientation (HORIZONTAL rows or VERTICAL columns).")
    public WrapPanel orientation(@WikiParameter(description = "<key:linear.box.method.orientation.param>") Orientation orientation) {
        Orientation normalized = orientation == null ? Orientation.HORIZONTAL : orientation;
        if (orientation() == normalized) return this;
        float rowGap = layoutStyle().rowGap();
        float columnGap = layoutStyle().columnGap();
        layoutStyle().update(style -> {
            style.flexDirection(normalized == Orientation.HORIZONTAL ? FlexDirection.ROW : FlexDirection.COLUMN);
            style.rowGap(columnGap).columnGap(rowGap);
        });
        return this;
    }

    /**
     * Возвращает расстояние между соседними элементами внутри одной линии.
     *
     * @return spacing в пикселях UI-пространства
     */
    public float spacing() {
        return orientation() == Orientation.HORIZONTAL ? layoutStyle().columnGap() : layoutStyle().rowGap();
    }

    /**
     * Задаёт расстояние между соседними элементами внутри одной линии.
     *
     * @param spacing spacing в пикселях UI-пространства; невалидные значения заменяются на {@code 0}
     * @return этот контейнер для fluent-настройки
     */
    @XamlProperty(value = "spacing", category = "Layout", defaultValue = "0", description = "Gap between children within one wrap line.")
    @WikiMethod(order = 30, title = "<key:wrap.panel.method.spacing.title>", summary = "<key:wrap.panel.method.spacing.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Layout", sectionOrder = 20, order = 30, summary = "Sets spacing between items along flow line.")
    public WrapPanel spacing(@WikiParameter(description = "<key:wrap.panel.method.spacing.param>") float spacing) {
        if (orientation() == Orientation.HORIZONTAL) layoutStyle().columnGap(spacing);
        else layoutStyle().rowGap(spacing);
        return this;
    }

    /**
     * Возвращает расстояние между wrap-линиями.
     *
     * @return line spacing в пикселях UI-пространства
     */
    public float lineSpacing() {
        return orientation() == Orientation.HORIZONTAL ? layoutStyle().rowGap() : layoutStyle().columnGap();
    }

    /**
     * Задаёт расстояние между wrap-линиями.
     *
     * @param lineSpacing line spacing в пикселях UI-пространства; невалидные значения заменяются на {@code 0}
     * @return этот контейнер для fluent-настройки
     */
    @XamlProperty(value = "lineSpacing", category = "Layout", defaultValue = "0", description = "Gap between wrapped lines.")
    @WikiMethod(order = 40, title = "<key:wrap.panel.method.line_spacing.title>", summary = "<key:wrap.panel.method.line_spacing.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Layout", sectionOrder = 20, order = 40, summary = "Sets spacing between wrapped lines/columns.")
    public WrapPanel lineSpacing(@WikiParameter(description = "<key:wrap.panel.method.line_spacing.param>") float lineSpacing) {
        if (orientation() == Orientation.HORIZONTAL) layoutStyle().rowGap(lineSpacing);
        else layoutStyle().columnGap(lineSpacing);
        return this;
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
