package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.widget.PanelChildren;

import java.util.List;

/**
 * Кнопка с внутренними частями, которыми управляет конкретный контрол.
 * По умолчанию части занимают общий слот, как у панели. Для особой геометрии
 * переопределите {@link #arrangeParts(RectView)}.
 */
public abstract class CompositeButton extends Button {
    private final PanelChildren parts = new PanelChildren(this);

    protected CompositeButton(String text) {
        super(text);
    }

    /** Заменяет часть, отсоединяя прежнюю без уничтожения. Для пустого слота передайте null. */
    protected final void replacePart(Widget previous, Widget next) {
        parts.replacePart(previous, next);
    }

    @Override
    public void measure(LayoutContext context) {
        super.measure(context);
        for (Widget part : parts.childSnapshot()) part.measure(context);
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        arrangeParts(bounds);
    }

    protected void arrangeParts(RectView bounds) {
        parts.arrange(bounds);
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
}
