package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.containers.ScrollView;

import java.util.List;

/**
 * Внутренняя часть составного контрола. Смена содержимого синхронная, чтобы
 * только что подключённый редактор сразу мог получить фокус.
 * Владелец сам определяет геометрию и срок жизни отсоединённой части.
 */
public final class ChildSlot {
    private final WidgetBase owner;
    private List<Widget> view = List.of();

    public ChildSlot(WidgetBase owner) {
        this.owner = owner;
    }

    public WidgetBase get() {
        return view.isEmpty() ? null : (WidgetBase) view.get(0);
    }

    public List<Widget> children() {
        return view;
    }

    public void set(WidgetBase next) {
        WidgetBase previous = get();
        if (previous == next) return;
        prepare(owner, next);
        view = next == null ? List.of() : List.of(next);
        detach(previous);
        attach(owner, next);
        owner.invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    /** Проверяется до смены слота, чтобы ошибочный вызов оставил прежнее содержимое на месте. */
    public static void validate(Widget owner, Widget next) {
        if (next == null) return;
        for (Widget node = owner; node != null; node = node.parent()) {
            if (node == next) throw new IllegalArgumentException("Child would create a cycle");
        }
        Widget previous = next.parent();
        if (previous == owner || previous != null && !(previous instanceof ChildContainer)
                && !(previous instanceof ScrollView scroll && scroll.content() == next)) {
            throw new IllegalArgumentException("Child already belongs to a managed slot");
        }
    }

    public static void prepare(Widget owner, Widget next) {
        if (next == null) return;
        validate(owner, next);
        Widget previous = next.parent();
        if (previous != null) {
            if (previous instanceof ChildContainer container) {
                container.removeChild(next);
                container.applyQueuedMutations();
            } else if (previous instanceof ScrollView scroll && scroll.content() == next) {
                scroll.content(null);
            }
        }
        if (next.parent() != null) throw new IllegalArgumentException("Child already belongs to a managed slot");
    }

    public static void attach(Widget owner, Widget child) {
        if (child instanceof WidgetBase base) {
            base.setParentInternal(owner);
            base.setUiContextInternal(owner.uiContext());
        }
    }

    public static void detach(Widget child) {
        if (child instanceof WidgetBase base) {
            base.setParentInternal(null);
            base.setUiContextInternal(null);
        }
    }

    public void updateContext(UIContext context) {
        if (get() != null) get().setUiContextInternal(context);
    }

    public void tick(FrameContext frame) {
        WidgetBase child = get();
        if (child != null && owner.visibility() == Visibility.VISIBLE && child.visibility() == Visibility.VISIBLE) {
            child.tick(frame);
        }
    }

    public void render(RenderContext context) {
        owner.renderChildWithInheritedTransform(context, get());
    }
}
