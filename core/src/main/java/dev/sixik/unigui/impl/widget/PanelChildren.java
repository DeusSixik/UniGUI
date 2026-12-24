package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.LayoutSize;
import dev.sixik.unigui.api.layout.Overflow;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.layout.AbsoluteLayoutEngine;
import dev.sixik.unigui.impl.layout.SlotLayout;
import dev.sixik.unigui.impl.layout.ZOrder;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;


/**
 * Дочерние элементы панели. Общая реализация для обычных и оформленных контейнеров.
 * Очередь, снимок и обход существуют только у владельца списка.
 */
public final class PanelChildren {
    private final WidgetBase owner;

    public PanelChildren(WidgetBase owner) {
        this.owner = owner;
    }

    private static final ThreadLocal<RectView> RENDER_CULL_BOUNDS = new ThreadLocal<>();
    private static final ThreadLocal<RectView> TICK_CULL_BOUNDS = new ThreadLocal<>();

    private final List<Widget> children = new ObjectArrayList<>();
    private final List<Widget> childrenView = Collections.unmodifiableList(children);
    /**
     * Очередь отложенных изменений, чтобы не менять список детей во время обхода.
     */
    private final Queue<ChildMutation> mutations = new ConcurrentLinkedQueue<>();
    /**
     * Кэшированный массив для горячих циклов tick/render/layout.
     */
    private static final Widget[] EMPTY = new Widget[0];
    private Widget[] childSnapshot = EMPTY;
    private boolean childSnapshotDirty;

    public static RectView pushRenderCullBounds(RectView bounds) {
        RectView previous = RENDER_CULL_BOUNDS.get();
        RectView next = previous == null ? copyRect(bounds) : intersection(previous, bounds);
        RENDER_CULL_BOUNDS.set(next);
        return previous;
    }

    public static void restoreRenderCullBounds(RectView previous) {
        if (previous == null) {
            RENDER_CULL_BOUNDS.remove();
        } else {
            RENDER_CULL_BOUNDS.set(previous);
        }
    }

    public static RectView pushTickCullBounds(RectView bounds) {
        RectView previous = TICK_CULL_BOUNDS.get();
        RectView next = previous == null ? copyRect(bounds) : intersection(previous, bounds);
        TICK_CULL_BOUNDS.set(next);
        return previous;
    }

    public static void restoreTickCullBounds(RectView previous) {
        if (previous == null) {
            TICK_CULL_BOUNDS.remove();
        } else {
            TICK_CULL_BOUNDS.set(previous);
        }
    }

    private static RectView copyRect(RectView bounds) {
        if (bounds == null) return new MutableRect();
        return new MutableRect(bounds.x(), bounds.y(), bounds.width(), bounds.height());
    }

    private static RectView intersection(RectView first, RectView second) {
        if (first == null) return copyRect(second);
        if (second == null) return copyRect(first);

        float left = Math.max(first.x(), second.x());
        float top = Math.max(first.y(), second.y());
        float right = Math.min(first.x() + first.width(), second.x() + second.width());
        float bottom = Math.min(first.y() + first.height(), second.y() + second.height());
        return new MutableRect(left, top, Math.max(0.0f, right - left), Math.max(0.0f, bottom - top));
    }

    private static boolean visibleIn(Widget child, RectView clip) {
        return intersects(child.layoutBounds(), clip)
                || child instanceof SurfaceWidget<?> surface && surface.effectsIntersect(clip);
    }

    private static boolean intersects(RectView bounds, RectView cullBounds) {
        if (bounds == null || cullBounds == null) return true;
        return bounds.x() < cullBounds.x() + cullBounds.width()
                && bounds.x() + bounds.width() > cullBounds.x()
                && bounds.y() < cullBounds.y() + cullBounds.height()
                && bounds.y() + bounds.height() > cullBounds.y();
    }

    /**
     * Синхронно заменяет внутреннюю часть на том же месте. При ошибке проверки
     * прежняя часть остаётся подключённой. Значение null означает пустой слот.
     */
    public void replacePart(Widget previous, Widget next) {
        if (previous == next) return;
        int index = previous == null ? children.size() : children.indexOf(previous);
        if (index < 0) throw new IllegalArgumentException("Unknown child part");
        ChildSlot.prepare(owner, next);
        if (previous != null) applyRemove(previous);
        if (next != null) {
            children.add(index, next);
            childSnapshotDirty = true;
            ChildSlot.attach(owner, next);
        }
        owner.invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    public void add(Widget child) {
        if (child == null) return;
        mutations.add(new ChildMutation(ChildMutationType.ADD, child));
        owner.invalidate(InvalidationFlags.LAYOUT);
    }

    public void insert(int index, Widget child) {
        if (child == null) return;
        mutations.add(new ChildMutation(ChildMutationType.INSERT, child, index));
        owner.invalidate(InvalidationFlags.LAYOUT);
    }

    public void remove(Widget child) {
        if (child == null) return;
        mutations.add(new ChildMutation(ChildMutationType.REMOVE, child));
        owner.invalidate(InvalidationFlags.LAYOUT);
    }

    public void clear() {
        mutations.add(new ChildMutation(ChildMutationType.CLEAR, null));
        owner.invalidate(InvalidationFlags.LAYOUT);
    }

    public void applyQueuedMutations() {
        ChildMutation mutation;
        while ((mutation = mutations.poll()) != null) {
            switch (mutation.type) {
                case ADD -> applyAdd(mutation.child);
                case INSERT -> applyInsert(mutation.index, mutation.child);
                case REMOVE -> applyRemove(mutation.child);
                case CLEAR -> applyClear();
            }
        }
    }

    public void updateContext(UIContext uiContext) {
        for (Widget child : childSnapshot()) {
            if (child instanceof WidgetBase base) {
                base.setUiContextInternal(uiContext);
            }
        }
    }

    public List<Widget> children() {
        return childrenView;
    }

    public void measure(LayoutContext context) {
        if (owner.visibility() == Visibility.COLLAPSED) {
            owner.setDesiredSize(LayoutSize.ZERO);
            return;
        }
        LayoutContext childContext = AbsoluteLayoutEngine.contentContext(owner, context);
        float desiredWidth = 0.0f;
        float desiredHeight = 0.0f;
        for (Widget child : childSnapshot()) {
            if (child.visibility() != Visibility.COLLAPSED) {
                child.measure(childContext);
                if (AbsoluteLayoutEngine.isAbsolute(child)) continue;
                EdgeInsets margin = SlotLayout.marginOf(child);
                desiredWidth = Math.max(desiredWidth, child.desiredSize().width() + margin.horizontal());
                desiredHeight = Math.max(desiredHeight, child.desiredSize().height() + margin.vertical());
            }
        }
        EdgeInsets padding = owner.layoutStyle().padding();
        owner.setDesiredSize(owner.resolveDesiredSize(context,
                desiredWidth + padding.horizontal(),
                desiredHeight + padding.vertical()));
    }

    public void arrange(RectView bounds) {
        if (owner.visibility() == Visibility.COLLAPSED) return;
        MutableRect contentBounds = AbsoluteLayoutEngine.contentBounds(owner, bounds);
        for (Widget child : childSnapshot()) {
            if (child.visibility() != Visibility.COLLAPSED) {
                if (AbsoluteLayoutEngine.isAbsolute(child)) {
                    AbsoluteLayoutEngine.arrange(child, contentBounds);
                } else {
                    StackPanel.arrangeChild(child,
                            contentBounds.x(), contentBounds.y(),
                            contentBounds.width(), contentBounds.height());
                }
            }
        }
    }

    public void renderChildren(RenderContext context) {
        context.pushTransform(owner.layoutBounds(), owner.transform());
        try {
            renderContents(context);
        } finally {
            context.popTransform();
        }
    }

    private void renderContents(RenderContext context) {
        boolean clipsChildren = owner.layoutStyle().overflowX() != Overflow.VISIBLE
                || owner.layoutStyle().overflowY() != Overflow.VISIBLE;
        if (clipsChildren) {
            context.pushClip(
                    owner.layoutBounds().x(),
                    owner.layoutBounds().y(),
                    owner.layoutBounds().width(),
                    owner.layoutBounds().height());
        }
        try {
            RectView cullBounds = RENDER_CULL_BOUNDS.get();
            for (Widget child : ZOrder.paintSnapshot(childSnapshot())) {
                if (child.visibility() != Visibility.VISIBLE) continue;
                if (cullBounds != null && !visibleIn(child, cullBounds)) continue;
                child.renderCached(context);
            }
        } finally {
            if (clipsChildren) {
                context.popClip();
            }
        }
    }

    public void tick(FrameContext frame) {
        if (owner.visibility() != Visibility.VISIBLE) return;
        RectView cullBounds = TICK_CULL_BOUNDS.get();
        for (Widget child : childSnapshot()) {
            if (child.visibility() == Visibility.VISIBLE) {
                if (cullBounds != null && !visibleIn(child, cullBounds)) continue;
                child.tick(frame);
            }
        }
    }

    public void dispose() {
        applyQueuedMutations();
        applyClear();
    }

    /**
     * Возвращает стабильный snapshot детей для горячих циклов.
     *
     * <p>Snapshot пересоздаётся только после изменения списка детей. Это
     * снижает количество iterator/allocation в tick/render/layout-проходах.</p>
     *
     * @return массив детей в текущем порядке обхода
     */
    public Widget[] childSnapshot() {
        if (childSnapshotDirty) {
            childSnapshot = children.toArray(new Widget[children.size()]);
            childSnapshotDirty = false;
        }
        return childSnapshot;
    }

    /**
     * Меняет порядок детей без смены parent/UI context.
     *
     * <p>Метод полезен для overlay-контейнеров, которым нужно сортировать детей
     * по z-index перед render-проходом.</p>
     *
     * @param comparator comparator нового порядка; {@code null} игнорируется
     */
    public void reorderChildren(Comparator<? super Widget> comparator) {
        if (comparator != null && children.size() > 1) {
            children.sort(comparator);
            childSnapshotDirty = true;
        }
    }

    private void applyAdd(Widget child) {
        applyInsert(children.size(), child);
    }

    private void applyInsert(int index, Widget child) {
        if (children.contains(child)) return;
        ChildSlot.prepare(owner, child);
        children.add(Math.max(0, Math.min(index, children.size())), child);
        childSnapshotDirty = true;
        ChildSlot.attach(owner, child);
    }

    private void applyRemove(Widget child) {
        if (!children.remove(child)) return;
        childSnapshotDirty = true;
        ChildSlot.detach(child);
    }

    private void applyClear() {
        Widget[] previous = childSnapshot();
        children.clear();
        childSnapshot = EMPTY;
        childSnapshotDirty = false;
        for (Widget child : previous) {
            ChildSlot.detach(child);
            child.dispose();
        }
    }

    private enum ChildMutationType {
        ADD,
        INSERT,
        REMOVE,
        CLEAR
    }

    private record ChildMutation(ChildMutationType type, Widget child, int index) {
            private ChildMutation(ChildMutationType type, Widget child) {
                this(type, child, -1);
            }

    }
}
