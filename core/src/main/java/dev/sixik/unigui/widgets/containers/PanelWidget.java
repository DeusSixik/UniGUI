package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.layout.AbsoluteLayoutEngine;
import dev.sixik.unigui.impl.widget.PanelChildren;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.xaml.XamlWidget;

import java.util.Comparator;
import java.util.List;

/**
 * Базовый контейнер для виджетов с несколькими дочерними элементами.
 *
 * <p>{@code PanelWidget} отвечает за владение детьми: назначает parent,
 * прокидывает {@link UIContext}, вызывает {@code measure/arrange/tick/render}
 * и корректно освобождает дочерние виджеты при очистке. Мутации списка детей
 * ставятся в очередь, поэтому {@link #addChild(Widget)} и
 * {@link #removeChild(Widget)} безопасно вызывать во время обработки событий
 * или render/tick-прохода.</p>
 *
 * <p>Дефолтная раскладка ведёт себя как stack/overlay: все обычные дети
 * получают content-bounds контейнера с учётом margin/alignment, а absolute-дети
 * раскладываются через {@link AbsoluteLayoutEngine}. Специализированные
 * контейнеры переопределяют только measurement/arrange, сохраняя общий
 * механизм владения и рендера детей.</p>
 *
 * @see StackPanel
 * @see Box
 */
@AiDoc(
        summary = "Base container for multi-child widgets managing hierarchy, deferred mutations, and rendering order.",
        purpose = "Manages child collections with a thread-safe mutation queue, cached snapshot arrays for hot loops, "
                + "and coordinate/UIContext propagation. Provides default stack/overlay layout.",
        useWhen = {
                "Extend to implement custom multi-child containers.",
                "Safely add, remove, or clear children during event handling or rendering without concurrent modification."
        },
        criticalRules = {
                "Mutations (addChild, removeChild, clearChildren) are deferred and applied via applyQueuedMutations().",
                "Subclasses overriding measure/arrange/paintChildren should call applyQueuedMutations() first.",
                "childSnapshot() provides an allocation-free array view of children for hot tick/render loops."
        },
        related = {"StackPanel", "Box", "SurfaceWidget", "WidgetBase"},
        examples = @AiDoc.Example(
                title = "Basic container usage",
                code = "PanelWidget panel = new PanelWidget();\npanel.addChild(new Label(\"Item\"));"))
@WikiPage(
        title = "<key:panel.widget.title>",
        slug = "panel-widget",
        category = "<key:panel.widget.category>",
        summary = "<key:panel.widget.summary>",
        order = 10)
@WikiSection(title = "<key:panel.widget.section.overview.title>",
        markdown = "<key:panel.widget.section.overview.body>", order = 10)
@WikiSection(title = "<key:panel.widget.section.mutations.title>",
        markdown = "<key:panel.widget.section.mutations.body>", order = 20)
@WikiExample(title = "<key:panel.widget.example.basic.title>",
        code = "<key:panel.widget.example.basic.code>", order = 10)
@WikiLink(label = "SurfaceWidget", target = "page:surface-widget")
@WikiLink(label = "StackPanel", target = "page:stack-panel")
@XamlWidget("Panel")
public class PanelWidget extends WidgetBase implements ChildContainer {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.PANEL_WIDGET;

    private final PanelChildren content = new PanelChildren(this);

    /**
     * Добавляет дочерний виджет в конец списка.
     *
     * <p>Фактическое добавление выполняется при ближайшем
     * {@link #applyQueuedMutations()}. Повторное добавление того же экземпляра
     * игнорируется.</p>
     *
     * @param child виджет для добавления; {@code null} игнорируется
     */
    @WikiMethod(order = 10, title = "<key:panel.widget.method.add_child.title>", summary = "<key:panel.widget.method.add_child.summary>")
    @AiDoc(section = "Children", sectionOrder = 10, order = 10, summary = "Enqueues child widget addition to hierarchy.")
    @Override
    public void addChild(@WikiParameter(description = "<key:panel.widget.method.add_child.param.child>") Widget child) {
        content.add(child);
    }

    /**
     * Вставляет дочерний виджет на заданную позицию.
     *
     * <p>Индекс зажимается в допустимый диапазон при применении queued mutation.</p>
     *
     * @param index желаемая позиция вставки
     * @param child виджет для вставки; {@code null} игнорируется
     */
    @WikiMethod(order = 20, title = "<key:panel.widget.method.insert_child.title>", summary = "<key:panel.widget.method.insert_child.summary>")
    @AiDoc(section = "Children", sectionOrder = 10, order = 20, summary = "Enqueues child widget insertion at specific index.")
    @Override
    public void insertChild(@WikiParameter(description = "<key:panel.widget.method.insert_child.param.index>") int index,
                            @WikiParameter(description = "<key:panel.widget.method.add_child.param.child>") Widget child) {
        content.insert(index, child);
    }

    /**
     * Удаляет дочерний виджет из контейнера.
     *
     * <p>При фактическом удалении у {@link WidgetBase}-ребёнка сбрасываются
     * parent и UI context. Если виджет не является ребёнком, операция не меняет
     * состояние контейнера.</p>
     *
     * @param child виджет для удаления; {@code null} игнорируется
     */
    @WikiMethod(order = 30, title = "<key:panel.widget.method.remove_child.title>", summary = "<key:panel.widget.method.remove_child.summary>")
    @AiDoc(section = "Children", sectionOrder = 10, order = 30, summary = "Enqueues child removal and detachment.")
    @Override
    public void removeChild(@WikiParameter(description = "<key:panel.widget.method.remove_child.param.child>") Widget child) {
        content.remove(child);
    }

    /**
     * Удаляет и dispose'ит всех детей контейнера.
     */
    @WikiMethod(order = 40, title = "<key:panel.widget.method.clear_children.title>", summary = "<key:panel.widget.method.clear_children.summary>")
    @AiDoc(section = "Children", sectionOrder = 10, order = 40, summary = "Enqueues removal and disposal of all child widgets.")
    @Override
    public void clearChildren() {
        content.clear();
    }

    /**
     * Применяет все отложенные изменения списка детей.
     *
     * <p>Контейнеры вызывают этот метод перед layout/render/tick-проходами.
     * Если наследник напрямую зависит от актуального списка детей, он должен
     * вызвать этот метод перед чтением {@link #children()} или
     * {@link #childSnapshot()}.</p>
     */
    @Override
    public void applyQueuedMutations() {
        content.applyQueuedMutations();
    }

    @Override
    public void setUiContextInternal(UIContext uiContext) {
        super.setUiContextInternal(uiContext);
        content.updateContext(uiContext);
    }

    /**
     * Возвращает неизменяемое live-представление дочерних виджетов.
     *
     * @return список детей в порядке layout/render обхода
     */
    @Override
    @WikiMethod(order = 50, title = "<key:widget.method.children.title>", summary = "<key:widget.method.children.summary>")
    @WikiReturn("<key:widget.method.children.return>")
    @AiDoc(section = "Children", sectionOrder = 10, order = 50, summary = "Returns unmodifiable view of active child widgets.")
    public List<Widget> children() {
        return content.children();
    }

    @Override
    public void measure(LayoutContext context) {
        applyQueuedMutations();
        content.measure(context);
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        applyQueuedMutations();
        content.arrange(bounds);
    }

    @Override
    protected void paintChildren(DrawScope draw, boolean custom) {
        renderChildren(draw.context());
    }

    /** Draws the managed panel children into a supplied context, including offscreen passes. */
    protected final void renderChildren(RenderContext context) {
        applyQueuedMutations();
        content.renderChildren(context);
    }

    @Override
    public void tick(FrameContext frame) {
        if (visibility() != Visibility.VISIBLE) return;
        super.tick(frame);
        applyQueuedMutations();
        content.tick(frame);
    }

    @Override
    public void dispose() {
        content.dispose();
        super.dispose();
    }

    /**
     * Возвращает стабильный snapshot детей для горячих циклов.
     *
     * <p>Snapshot пересоздаётся только после изменения списка детей. Это
     * снижает количество iterator/allocation в tick/render/layout-проходах.</p>
     *
     * @return массив детей в текущем порядке обхода
     */
    protected final Widget[] childSnapshot() {
        return content.childSnapshot();
    }

    /**
     * Меняет порядок детей без смены parent/UI context.
     *
     * <p>Метод полезен для overlay-контейнеров, которым нужно сортировать детей
     * по z-index перед render-проходом.</p>
     *
     * @param comparator comparator нового порядка; {@code null} игнорируется
     */
    protected final void reorderChildren(Comparator<? super Widget> comparator) {
        content.reorderChildren(comparator);
    }
}
