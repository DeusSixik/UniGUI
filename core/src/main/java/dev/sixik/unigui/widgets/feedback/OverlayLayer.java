package dev.sixik.unigui.widgets.feedback;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.Event;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.WidgetEvent;
import dev.sixik.unigui.api.input.HitTestChildren;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.LayoutSize;
import dev.sixik.unigui.api.layout.PositionType;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.impl.layout.AbsoluteLayoutEngine;
import dev.sixik.unigui.impl.widget.PanelChildren;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.xaml.XamlWidget;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Root-level overlay host that renders overlay children above a normal content widget.
 */
@XamlWidget("OverlayLayer")
@AiDoc(summary = "Top-level overlay host managing modal and non-modal popups, tooltips, context menus, and floating WindowWidget instances.")
@WikiPage(
        title = "OverlayLayer",
        slug = "overlay-layer",
        category = "<key:feedback.category>",
        summary = "<key:overlay.layer.summary>"
)
@WikiSection(
        title = "<key:wiki.section.overview.title>",
        markdown = "<key:overlay.layer.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:overlay.layer.example.basic.title>",
        code = "OverlayLayer overlay = new OverlayLayer(mainContent);\noverlay.addOverlay(toastWidget);"
)
@WikiLink(
        label = "WindowManager",
        target = "page:window-manager",
        description = "<key:window.manager.summary>"
)
@WikiLink(
        label = "WindowWidget",
        target = "page:window-widget",
        description = "<key:window.widget.summary>"
)
public final class OverlayLayer extends WidgetBase implements HitTestChildren {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.OVERLAY_LAYER;

    private final PanelChildren layers = new PanelChildren(this);
    private final Set<Widget> transientOverlays = Collections.newSetFromMap(new IdentityHashMap<>());
    private final WindowManager windowManager = new WindowManager(this);
    private final Map<Widget, Integer> overlayZ = new IdentityHashMap<>();
    private final MutableColor modalScrimColor = new MutableColor(0.0f, 0.0f, 0.0f, 0.48f);
    private Widget content;
    private WidgetRender modalScrimRenderer;
    private boolean isolated;
    private int nextOverlayZ = 1;

    @AiDoc(summary = "Constructs an empty OverlayLayer.")
    @WikiMethod(summary = "<key:overlay.layer.method.ctorDefault>")
    public OverlayLayer() {
        modalScrimColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
    }

    @AiDoc(summary = "Constructs an OverlayLayer hosting the specified base content widget.")
    @WikiMethod(summary = "<key:overlay.layer.method.ctorContent>")
    public OverlayLayer(
            @WikiParameter(description = "<key:overlay.layer.param.content>")
            Widget content
    ) {
        this();
        content(content);
        applyQueuedMutations();
    }

    /**
     * Создаёт слой для вложенного экрана с собственной системой координат.
     * Всплывающие списки внутри экрана остаются в нём при наличии внешнего слоя.
     */
    public static OverlayLayer isolated(Widget content) {
        var layer = new OverlayLayer();
        layer.isolated = true;
        return layer.content(content);
    }

    /** Находит самый верхний слой до границы вложенного экрана включительно. */
    public static OverlayLayer topmost(Widget owner) {
        OverlayLayer result = null;
        for (Widget current = owner; current != null; current = current.parent()) {
            if (current instanceof OverlayLayer layer) {
                result = layer;
                if (layer.isolated) break;
            }
        }
        return result;
    }

    private static boolean isDescendantOrSelf(Widget widget, Widget ancestor) {
        Widget current = widget;
        while (current != null) {
            if (current == ancestor) return true;
            current = current.parent();
        }
        return false;
    }

    private static boolean isPopupInteractionTarget(Widget target, Popup popup) {
        return isDescendantOrSelf(target, popup)
                || isDescendantOrSelf(target, popup.anchor());
    }

    private static WindowWidget windowAncestor(Widget widget) {
        Widget current = widget;
        while (current != null) {
            if (current instanceof WindowWidget window) return window;
            current = current.parent();
        }
        return null;
    }

    @AiDoc(summary = "Returns the primary base content widget hosted underneath all overlays.")
    @WikiMethod(summary = "<key:overlay.layer.method.contentGet>")
    @WikiReturn("<key:overlay.layer.return.content>")
    public Widget content() {
        return content;
    }

    @AiDoc(summary = "Returns the WindowManager controller governing floating windows.")
    @WikiMethod(summary = "<key:overlay.layer.method.windows>")
    @WikiReturn("<key:overlay.layer.return.windowManager>")
    public WindowManager windows() {
        return windowManager;
    }

    @AiDoc(summary = "Synonym returning the WindowManager controller.")
    @WikiMethod(summary = "<key:overlay.layer.method.windowManager>")
    @WikiReturn("<key:overlay.layer.return.windowManager>")
    public WindowManager windowManager() {
        return windowManager;
    }

    @AiDoc(summary = "Returns the mutable background scrim tint color displayed beneath modal dialogs.")
    @WikiMethod(summary = "<key:overlay.layer.method.modalScrimColor>")
    @WikiReturn("<key:overlay.layer.return.modalScrimColor>")
    public MutableColor modalScrimColor() {
        return modalScrimColor;
    }

    @AiDoc(summary = "Returns the custom modal scrim background renderer, or null if default.")
    @WikiMethod(summary = "<key:overlay.layer.method.modalScrimRendererGet>")
    @WikiReturn("<key:overlay.layer.return.modalScrimRenderer>")
    public WidgetRender modalScrimRenderer() {
        return modalScrimRenderer;
    }

    @AiDoc(summary = "Sets a custom modal scrim background renderer.")
    @WikiMethod(summary = "<key:overlay.layer.method.modalScrimRendererSet>")
    @WikiReturn("<key:overlay.layer.return.this>")
    public OverlayLayer modalScrimRenderer(
            @WikiParameter(description = "<key:overlay.layer.param.modalScrimRenderer>")
            WidgetRender modalScrimRenderer
    ) {
        if (this.modalScrimRenderer == modalScrimRenderer) return this;
        this.modalScrimRenderer = modalScrimRenderer;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(summary = "Replaces the primary base content widget.")
    @WikiMethod(summary = "<key:overlay.layer.method.contentSet>")
    @WikiReturn("<key:overlay.layer.return.this>")
    public OverlayLayer content(
            @WikiParameter(description = "<key:overlay.layer.param.content>")
            Widget content
    ) {
        if (this.content == content) return this;
        layers.replacePart(this.content, content);
        this.content = content;
        enforceOverlayOrder();
        return this;
    }

    @AiDoc(summary = "Adds a floating widget to the top of the overlay layer.")
    @WikiMethod(summary = "<key:overlay.layer.method.addOverlay>")
    @WikiReturn("<key:overlay.layer.return.this>")
    public OverlayLayer addOverlay(
            @WikiParameter(description = "<key:overlay.layer.param.overlay>")
            Widget overlay
    ) {
        if (overlay != null && overlay != content && !overlayZ.containsKey(overlay)) {
            layers.replacePart(null, overlay);
            if (overlay instanceof WidgetBase base) {
                base.layout(style -> style.position(PositionType.ABSOLUTE));
            }
            overlayZ.putIfAbsent(overlay, nextOverlayZ++);
            if (overlay instanceof WindowWidget window) {
                windowManager.register(window);
            }
            enforceOverlayOrder();
        }
        return this;
    }

    /** Attaches an overlay owned and recreated by another control. */
    public OverlayLayer addTransientOverlay(Widget overlay) {
        addOverlay(overlay);
        if (overlayZ.containsKey(overlay)) transientOverlays.add(overlay);
        return this;
    }

    /** Returns the content and explicitly added overlays in display order. */
    public List<Widget> persistentChildren() {
        if (transientOverlays.isEmpty()) return children();
        return children().stream().filter(child -> !transientOverlays.contains(child)).toList();
    }

    @AiDoc(summary = "Removes a floating widget from the overlay layer.")
    @WikiMethod(summary = "<key:overlay.layer.method.removeOverlay>")
    @WikiReturn("<key:overlay.layer.return.this>")
    public OverlayLayer removeOverlay(
            @WikiParameter(description = "<key:overlay.layer.param.overlay>")
            Widget overlay
    ) {
        if (overlay != null && overlayZ.containsKey(overlay)) {
            if (overlay instanceof WindowWidget window) {
                windowManager.unregister(window);
            }
            transientOverlays.remove(overlay);
            overlayZ.remove(overlay);
            layers.replacePart(overlay, null);
        }
        return this;
    }

    @AiDoc(summary = "Removes all floating overlays currently displayed.")
    @WikiMethod(summary = "<key:overlay.layer.method.clearOverlays>")
    @WikiReturn("<key:overlay.layer.return.this>")
    public OverlayLayer clearOverlays() {
        java.util.List<Widget> overlays = new java.util.ArrayList<>();
        for (Widget child : layers.childSnapshot()) {
            if (child != content) {
                overlays.add(child);
            }
        }
        for (Widget overlay : overlays) {
            removeOverlay(overlay);
        }
        return this;
    }

    @Override
    public List<Widget> children() {
        return layers.children();
    }

    @Override
    public void setUiContextInternal(UIContext context) {
        super.setUiContextInternal(context);
        layers.updateContext(context);
    }

    @Override
    public void tick(FrameContext frame) {
        if (visibility() != Visibility.VISIBLE) return;
        super.tick(frame);
        layers.tick(frame);
    }

    @Override
    public void dispose() {
        for (var window : List.copyOf(windowManager.windows())) windowManager.unregister(window);
        transientOverlays.clear();
        overlayZ.clear();
        content = null;
        layers.dispose();
        super.dispose();
    }

    public void applyQueuedMutations() {
        layers.applyQueuedMutations();
    }

    @Override
    public void handle(Event event) {
        WindowWidget topModal = windowManager.topModalWindow();
        if (topModal != null
                && event instanceof WidgetEvent widgetEvent
                && widgetEvent.phase() == EventPhase.CAPTURE
                && !isDescendantOrSelf(widgetEvent.target(), topModal)
                && !aboveModal(widgetEvent.target(), topModal)) {
            event.cancel();
            return;
        }
        if (event instanceof PointerPressedEvent pointer
                && pointer.phase() == EventPhase.CAPTURE) {
            if (pointer.button() == PointerButton.PRIMARY) {
                WindowWidget window = windowAncestor(pointer.target());
                if (window != null && window.opened()) {
                    windowManager.activate(window);
                }
            }
            closeOverlaysOutside(pointer.target());
        }
        super.handle(event);
    }

    /**
     * Слой, открытый поверх модального окна (палитра цвета, выпадающий список, меню из этого окна), лежит выше него и
     * получает ввод: модальное окно отсекает только то, что под ним.
     */
    private boolean aboveModal(Widget target, WindowWidget topModal) {
        Widget overlay = target;
        while (overlay != null && overlay.parent() != this) overlay = overlay.parent();
        if (overlay == null || overlay == content) return false;
        List<Widget> layers = children();
        return layers.indexOf(overlay) > layers.indexOf(topModal);
    }

    @Override
    public List<Widget> hitTestChildren(float x, float y) {
        WindowWidget modal = windowManager.topModalWindow();
        List<Widget> ordered = children();
        int start = modal == null ? -1 : ordered.indexOf(modal);
        return start <= 0 ? ordered : ordered.subList(start, ordered.size());
    }

    @Override
    protected void paintChildren(DrawScope draw, boolean custom) {
        RenderContext context = draw.context();
        applyQueuedMutations();
        WindowWidget topModal = windowManager.topModalWindow();
        boolean scrimRendered = false;
        for (Widget child : layers.childSnapshot()) {
            if (child.visibility() != Visibility.VISIBLE) continue;
            if (topModal != null && child == topModal && !scrimRendered) {
                renderModalScrim(draw);
                scrimRendered = true;
            }
            renderChildWithInheritedTransform(context, child);
        }
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(LayoutSize.ZERO);
            return;
        }

        applyQueuedMutations();
        LayoutContext childContext = AbsoluteLayoutEngine.contentContext(this, context);
        float desiredWidth = 0.0f;
        float desiredHeight = 0.0f;
        if (content != null && content.visibility() != Visibility.COLLAPSED) {
            content.measure(childContext);
            desiredWidth = content.desiredSize().width();
            desiredHeight = content.desiredSize().height();
        }
        for (Widget child : layers.childSnapshot()) {
            if (child != content && child.visibility() != Visibility.COLLAPSED) {
                child.measure(childContext);
            }
        }
        var padding = layoutStyle().padding();
        setDesiredSize(resolveDesiredSize(context,
                desiredWidth + padding.horizontal(),
                desiredHeight + padding.vertical()));
    }

    @Override
    public void arrange(RectView bounds) {
        commitLayoutBounds(bounds);
        if (visibility() == Visibility.COLLAPSED) return;
        applyQueuedMutations();
        MutableRect hostBounds = AbsoluteLayoutEngine.contentBounds(this, bounds);
        if (content != null && content.visibility() != Visibility.COLLAPSED) {
            StackPanel.arrangeChild(content,
                    hostBounds.x(), hostBounds.y(), hostBounds.width(), hostBounds.height());
        }
        for (Widget child : layers.childSnapshot()) {
            if (child == content || child.visibility() == Visibility.COLLAPSED) continue;
            if (child instanceof OverlayHostAware hostAware) {
                hostAware.arrangeInHost(hostBounds);
            } else {
                AbsoluteLayoutEngine.arrange(child, hostBounds);
            }
        }
    }

    private void closeOverlaysOutside(Widget target) {
        for (Widget child : layers.childSnapshot()) {
            if (child instanceof Popup popup
                    && popup.opened()
                    && popup.closeOnOutsideClick()
                    && !isPopupInteractionTarget(target, popup)) {
                popup.close();
            } else if (child instanceof WindowWidget window
                    && window.opened()
                    && window.closeOnOutsideClick()
                    && !isDescendantOrSelf(target, window)) {
                window.close();
            } else if (child instanceof ContextMenu contextMenu
                    && contextMenu.opened()
                    && contextMenu.closeOnOutsideClick()
                    && !contextMenu.isMenuInteractionTarget(target)) {
                contextMenu.close();
            } else if (child instanceof OverlayDismissable dismissable
                    && dismissable.isOpenOverlay()
                    && dismissable.dismissOnOutsideClick()
                    && !dismissable.isInteractionTarget(target)) {
                dismissable.dismiss();
            }
        }
    }

    private void enforceOverlayOrder() {
        layers.reorderChildren((left, right) -> {
            int rankCompare = Integer.compare(overlayRank(left), overlayRank(right));
            if (rankCompare != 0) return rankCompare;
            return Integer.compare(overlayZ(left), overlayZ(right));
        });
    }

    private int overlayRank(Widget widget) {
        return widget == content ? 0 : 1;
    }

    private void renderModalScrim(DrawScope draw) {
        if (modalScrimRenderer != null) {
            modalScrimRenderer.render(draw, this);
            return;
        }
        if (windowManager.topModalWindow() == null) return;
        float width = layoutBounds().width();
        float height = layoutBounds().height();
        if (width <= 0.0f || height <= 0.0f) return;
        draw.rect(layoutBounds().x(), layoutBounds().y(), width, height, Paint.fill(modalScrimColor));
    }

    void bringOverlayToFront(Widget overlay) {
        if (overlay == null || overlay == content) return;
        overlayZ.put(overlay, nextOverlayZ++);
        enforceOverlayOrder();
        windowManager.invalidateOrder();
        invalidate(InvalidationFlags.VISUAL);
    }

    int overlayZ(Widget overlay) {
        return overlayZ.getOrDefault(overlay, 0);
    }
}
