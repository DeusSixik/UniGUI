package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.LayoutSize;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.layout.engine.SplitLayoutAdapter;
import dev.sixik.unigui.impl.widget.ChildSlot;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

import java.util.List;

/**
 * Контейнер из двух областей с перетаскиваемым разделителем.
 *
 * <p>{@code SplitPanel} держит два пользовательских слота: {@link #first()} и
 * {@link #second()}. Между ними всегда находится внутренний {@link Splitter},
 * который получает pointer capture во время drag'а и меняет
 * {@link #splitRatio(float)}.</p>
 *
 * <p>При горизонтальной ориентации первая область слева, вторая справа. При
 * вертикальной ориентации первая область сверху, вторая снизу. Минимальные
 * размеры слотов задаются через {@link #minFirstSize(float)} и
 * {@link #minSecondSize(float)}.</p>
 *
 * <pre>{@code
 * SplitPanel split = new SplitPanel(sidebar, editor)
 *         .orientation(Orientation.HORIZONTAL)
 *         .splitRatio(0.28f)
 *         .minFirstSize(96.0f)
 *         .minSecondSize(160.0f);
 * }</pre>
 */
@AiDoc(
        summary = "Two-pane container separated by an interactive draggable splitter for dynamic resizing.",
        purpose = "Allows users to adjust relative dimensions of two adjacent panes along a horizontal or vertical axis.",
        useWhen = {
                "Building master-detail layouts, collapsible sidebars, or split code/preview windows.",
                "Let users interactively drag a divider handle to resize two adjacent content panes."
        },
        criticalRules = {
                "Manages two child slots (first and second) with an internal Splitter widget between them.",
                "splitRatio is normalized between 0.0 and 1.0, respecting minFirstSize and minSecondSize limits.",
                "Orientation.HORIZONTAL places the first pane on the left; Orientation.VERTICAL places it on top."
        },
        related = {"PanelWidget", "DockPanel", "HBox"},
        examples = @AiDoc.Example(
                title = "Horizontal split panel",
                code = "SplitPanel split = new SplitPanel(treeWidget, editorWidget)\n        .orientation(Orientation.HORIZONTAL)\n        .splitRatio(0.28f)\n        .minFirstSize(120.0f);"))
@WikiPage(
        title = "<key:split.panel.title>",
        slug = "split-panel",
        category = "<key:split.panel.category>",
        summary = "<key:split.panel.summary>",
        order = 130)
@WikiSection(title = "<key:split.panel.section.overview.title>",
        markdown = "<key:split.panel.section.overview.body>", order = 10)
@WikiSection(title = "<key:split.panel.section.resizing.title>",
        markdown = "<key:split.panel.section.resizing.body>", order = 20)
@WikiExample(title = "<key:split.panel.example.basic.title>",
        code = "<key:split.panel.example.basic.code>", order = 10)
@WikiLink(label = "PanelWidget", target = "page:panel-widget")
@WikiLink(label = "DockPanel", target = "page:dock-panel")
@WikiLink(label = "HBox", target = "page:hbox")
@XamlWidget("SplitPanel")
public class SplitPanel extends WidgetBase {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.SPLIT_PANEL;

    private final Splitter splitter = new Splitter(this);
    private List<Widget> parts = List.of(splitter);
    private Widget first;
    private Widget second;
    private Orientation orientation = Orientation.HORIZONTAL;
    private float splitRatio = 0.5f;
    private float layoutScale = 1.0f;
    private float splitterThickness = 5.0f;
    private float minFirstSize = 32.0f;
    private float minSecondSize = 32.0f;
    private float dragStartRoot;
    private float dragStartRatio;

    /**
     * Создаёт пустую split-панель с внутренним splitter'ом.
     */
    public SplitPanel() {
        splitter.setParentInternal(this);
    }

    /**
     * Создаёт split-панель с двумя начальными областями.
     *
     * @param first  виджет первой области
     * @param second виджет второй области
     */
    public SplitPanel(Widget first, Widget second) {
        this();
        if (first != null && first == second) throw new IllegalArgumentException("Split panes must be distinct");
        first(first);
        second(second);
    }

    private static float sanitizeMin(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }

    private static float finiteOr(float value, float fallback) {
        return Float.isFinite(value) && value > 0.0f ? value : fallback;
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) return 0.5f;
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    /**
     * Возвращает виджет первой области.
     *
     * @return первый слот или {@code null}
     */
    public Widget first() {
        return first;
    }

    /**
     * Заменяет виджет первой области.
     *
     * @param first новый первый виджет или {@code null}
     * @return эта split-панель для fluent-настройки
     */
    @WikiMethod(order = 10, title = "<key:split.panel.method.first.title>", summary = "<key:split.panel.method.first>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Panes", sectionOrder = 10, order = 10, summary = "Sets widget in first slot (left or top).")
    public SplitPanel first(@WikiParameter(description = "<key:split.panel.param.first>") Widget first) {
        if (this.first == first) return this;
        if (first != null && first == second) throw new IllegalArgumentException("Split panes must be distinct");
        ChildSlot.prepare(this, first);
        Widget previous = this.first;
        this.first = first;
        replacePane(previous, first);
        return this;
    }

    /**
     * Возвращает виджет второй области.
     *
     * @return второй слот или {@code null}
     */
    public Widget second() {
        return second;
    }

    /**
     * Заменяет виджет второй области.
     *
     * @param second новый второй виджет или {@code null}
     * @return эта split-панель для fluent-настройки
     */
    @WikiMethod(order = 20, title = "<key:split.panel.method.second.title>", summary = "<key:split.panel.method.second>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Panes", sectionOrder = 10, order = 20, summary = "Sets widget in second slot (right or bottom).")
    public SplitPanel second(@WikiParameter(description = "<key:split.panel.param.second>") Widget second) {
        if (this.second == second) return this;
        if (second != null && second == first) throw new IllegalArgumentException("Split panes must be distinct");
        ChildSlot.prepare(this, second);
        Widget previous = this.second;
        this.second = second;
        replacePane(previous, second);
        return this;
    }

    /**
     * Возвращает внутренний разделитель.
     *
     * @return splitter, управляющий drag resize
     */
    public Splitter splitter() {
        return splitter;
    }

    /**
     * Возвращает ориентацию split'а.
     *
     * @return горизонтальная или вертикальная ориентация
     */
    public Orientation orientation() {
        return orientation;
    }

    /**
     * Задаёт ориентацию split'а.
     *
     * @param orientation новая ориентация; {@code null} трактуется как {@link Orientation#HORIZONTAL}
     * @return эта split-панель для fluent-настройки
     */
    @XamlProperty(value = "orientation", category = "Layout", defaultValue = "horizontal", description = "Split axis; horizontal places slots left/right, vertical places top/bottom.")
    @WikiMethod(order = 30, title = "<key:split.panel.method.orientation.title>", summary = "<key:split.panel.method.orientation>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Layout", sectionOrder = 20, order = 30, summary = "Sets split orientation (HORIZONTAL or VERTICAL).")
    public SplitPanel orientation(@WikiParameter(description = "<key:split.panel.param.orientation>") Orientation orientation) {
        Orientation normalized = orientation == null ? Orientation.HORIZONTAL : orientation;
        if (this.orientation == normalized) return this;
        this.orientation = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Возвращает долю доступной области, занимаемую первым слотом.
     *
     * @return ratio в диапазоне {@code [0, 1]}
     */
    public float splitRatio() {
        return splitRatio;
    }

    /**
     * Задаёт долю доступной области, занимаемую первым слотом.
     *
     * <p>Значение зажимается в диапазон {@code [0, 1]}, а итоговая геометрия
     * дополнительно ограничивается {@link #minFirstSize()} и
     * {@link #minSecondSize()}.</p>
     *
     * @param splitRatio новая доля первого слота
     * @return эта split-панель для fluent-настройки
     */
    @WikiMethod(order = 40, title = "<key:split.panel.method.split_ratio.title>", summary = "<key:split.panel.method.split_ratio>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Layout", sectionOrder = 20, order = 40, summary = "Sets split fraction for first slot (0.0 to 1.0).")
    public SplitPanel splitRatio(@WikiParameter(description = "<key:split.panel.param.split_ratio>") float splitRatio) {
        float normalized = clamp01(splitRatio);
        if (this.splitRatio == normalized) return this;
        this.splitRatio = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Задаёт split ratio тем же clamped-путём, что и {@link #splitRatio(float)}.
     *
     * <p>Метод оставлен как удобная точка для внутренних/controlled обновлений
     * и сейчас не отличается по invalidation-поведению от обычного setter'а.</p>
     *
     * @param splitRatio новая доля первого слота
     * @return эта split-панель для fluent-настройки
     */
    @XamlProperty(value = "splitRatio", category = "Layout", defaultValue = "0.5", description = "Fraction of available space assigned to the first slot.")
    public SplitPanel silentSplitRatio(float splitRatio) {
        return splitRatio(splitRatio);
    }

    /**
     * Возвращает толщину разделителя.
     *
     * @return толщина splitter'а в пикселях UI-пространства
     */
    public float splitterThickness() {
        return splitterThickness;
    }

    /**
     * Задаёт толщину разделителя.
     *
     * @param splitterThickness толщина в пикселях; минимум {@code 1}
     * @return эта split-панель для fluent-настройки
     */
    @XamlProperty(value = "splitterThickness", category = "Layout", defaultValue = "5", description = "Splitter thickness in UI pixels.")
    public SplitPanel splitterThickness(float splitterThickness) {
        float normalized = Float.isFinite(splitterThickness) ? Math.max(1.0f, splitterThickness) : 5.0f;
        if (this.splitterThickness == normalized) return this;
        this.splitterThickness = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Возвращает минимальный размер первой области на главной оси.
     *
     * @return минимальная ширина или высота первого слота
     */
    public float minFirstSize() {
        return minFirstSize;
    }

    /**
     * Задаёт минимальный размер первой области на главной оси.
     *
     * @param minFirstSize минимальный размер; невалидные значения заменяются на {@code 0}
     * @return эта split-панель для fluent-настройки
     */
    @XamlProperty(value = "minFirstSize", category = "Layout", defaultValue = "32", description = "Minimum size of the first slot on the split axis.")
    @WikiMethod(order = 50, title = "<key:split.panel.method.min_first_size.title>", summary = "<key:split.panel.method.min_first_size>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Constraints", sectionOrder = 30, order = 50, summary = "Sets minimum pixel size for first pane.")
    public SplitPanel minFirstSize(@WikiParameter(description = "<key:split.panel.param.min_first_size>") float minFirstSize) {
        this.minFirstSize = sanitizeMin(minFirstSize);
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Возвращает минимальный размер второй области на главной оси.
     *
     * @return минимальная ширина или высота второго слота
     */
    public float minSecondSize() {
        return minSecondSize;
    }

    /**
     * Задаёт минимальный размер второй области на главной оси.
     *
     * @param minSecondSize минимальный размер; невалидные значения заменяются на {@code 0}
     * @return эта split-панель для fluent-настройки
     */
    @XamlProperty(value = "minSecondSize", category = "Layout", defaultValue = "32", description = "Minimum size of the second slot on the split axis.")
    @WikiMethod(order = 60, title = "<key:split.panel.method.min_second_size.title>", summary = "<key:split.panel.method.min_second_size>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Constraints", sectionOrder = 30, order = 60, summary = "Sets minimum pixel size for second pane.")
    public SplitPanel minSecondSize(@WikiParameter(description = "<key:split.panel.param.min_second_size>") float minSecondSize) {
        this.minSecondSize = sanitizeMin(minSecondSize);
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Возвращает, находится ли разделитель в состоянии drag'а.
     *
     * @return {@code true}, пока пользователь перетаскивает splitter
     */
    public boolean dragging() {
        return splitter.dragging();
    }

    private void replacePane(Widget previous, Widget next) {
        if (first == null) parts = second == null ? List.of(splitter) : List.of(second, splitter);
        else parts = second == null ? List.of(first, splitter) : List.of(first, second, splitter);
        ChildSlot.detach(previous);
        ChildSlot.attach(this, next);
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    @Override
    public List<Widget> children() {
        return parts;
    }

    @Override
    public void setUiContextInternal(UIContext context) {
        super.setUiContextInternal(context);
        for (Widget part : parts) {
            if (part instanceof WidgetBase child) child.setUiContextInternal(context);
        }
    }

    @Override
    public void tick(FrameContext frame) {
        if (visibility() != Visibility.VISIBLE) return;
        super.tick(frame);
        List<Widget> active = parts;
        for (int i = 0; i < active.size(); i++) {
            Widget part = active.get(i);
            if (part.visibility() == Visibility.VISIBLE) part.tick(frame);
        }
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(LayoutSize.ZERO);
            return;
        }
        float fallbackWidth = orientation == Orientation.HORIZONTAL ? 200.0f : 120.0f;
        float fallbackHeight = orientation == Orientation.HORIZONTAL ? 120.0f : 160.0f;
        float width = finiteOr(context == null ? Float.NaN : context.availableWidth(), fallbackWidth);
        float height = finiteOr(context == null ? Float.NaN : context.availableHeight(), fallbackHeight);
        layoutScale = context == null ? 1.0f : context.scale();
        LayoutSize desired = resolveDesiredSize(context, width, height);
        SplitLayoutAdapter.measure(first, second, splitter,
                desired.width(), desired.height(),
                layoutScale,
                orientation, splitRatio, splitterThickness, minFirstSize, minSecondSize);
        setDesiredSize(desired);
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        if (visibility() == Visibility.COLLAPSED) return;
        SplitLayoutAdapter.arrange(first, second, splitter, bounds, layoutScale,
                orientation, splitRatio, splitterThickness, minFirstSize, minSecondSize);
    }

    @Override
    protected void paintChildren(DrawScope draw, boolean custom) {
        RenderContext context = draw.context();
        renderChildWithInheritedTransform(context, first);
        renderChildWithInheritedTransform(context, second);
        renderChildWithInheritedTransform(context, splitter);
    }

    void beginSplitterDrag(float rootX, float rootY) {
        dragStartRoot = orientation == Orientation.HORIZONTAL ? rootX : rootY;
        dragStartRatio = splitRatio;
    }

    void dragSplitterTo(float rootX, float rootY) {
        float current = orientation == Orientation.HORIZONTAL ? rootX : rootY;
        float total = orientation == Orientation.HORIZONTAL ? layoutBounds().width() : layoutBounds().height();
        float available = Math.max(1.0f, total - splitterThickness);
        splitRatio(dragStartRatio + (current - dragStartRoot) / available);
    }

    @Override
    public void dispose() {
        splitter.cancelDrag();
        List<Widget> previous = parts;
        parts = List.of();
        first = second = null;
        for (Widget part : previous) {
            ChildSlot.detach(part);
            part.dispose();
        }
        super.dispose();
    }
}
