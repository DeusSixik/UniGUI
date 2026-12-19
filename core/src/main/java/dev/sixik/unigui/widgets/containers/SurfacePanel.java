package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.widget.PanelChildren;

import java.util.List;

/**
 * Общий обход и раскладка частей виджета с поверхностью. Свободный список детей открывает {@link ChildContainer}.
 *
 * @param <T> конкретный тип панели для цепочек вызовов
 */
public abstract class SurfacePanel<T extends SurfacePanel<T>> extends SurfaceWidget<T> {
    protected final PanelChildren parts = new PanelChildren(this);

    /** Подключает внутреннюю часть до первого обхода дерева. */
    protected final void addPart(Widget child) {
        parts.add(child);
        parts.applyQueuedMutations();
    }

    protected final void removePart(Widget child) {
        parts.remove(child);
        parts.applyQueuedMutations();
    }

    public void applyQueuedMutations() {
        parts.applyQueuedMutations();
    }

    @Override
    public void setUiContextInternal(UIContext uiContext) {
        super.setUiContextInternal(uiContext);
        parts.updateContext(uiContext);
    }

    @Override
    public List<Widget> children() {
        return parts.children();
    }

    @Override
    public void measure(LayoutContext context) {
        applyQueuedMutations();
        parts.measure(context);
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        applyQueuedMutations();
        parts.arrange(bounds);
    }

    @Override
    protected void paintChildren(DrawScope draw, boolean custom) {
        applyQueuedMutations();
        parts.renderChildren(draw.context());
    }

    @Override
    public void tick(FrameContext frame) {
        if (visibility() != Visibility.VISIBLE) return;
        super.tick(frame);
        applyQueuedMutations();
        parts.tick(frame);
    }

    @Override
    public void dispose() {
        parts.dispose();
        super.dispose();
    }
}
