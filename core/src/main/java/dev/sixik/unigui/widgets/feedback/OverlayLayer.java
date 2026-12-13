package dev.sixik.unigui.widgets.feedback;


import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.Event;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.WidgetEvent;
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
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.PanelWidget;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.xaml.XamlWidget;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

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
public final class OverlayLayer extends PanelWidget {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.OVERLAY_LAYER;

    private final WindowManager windowManager = new WindowManager(this);
    private final Map<Widget, Integer> overlayZ = new IdentityHashMap<>();
    private final MutableColor modalScrimColor = new MutableColor(0.0f, 0.0f, 0.0f, 0.48f);
    private Widget content;
    private WidgetRender modalScrimRenderer;
    private int nextOverlayZ = 1;

    @AiDoc(summary = "Constructs an empty OverlayLayer.")
    @WikiMethod(summary = "<key:overlay.layer.method.ctorDefault>")
    public OverlayLayer() {
    }

    @AiDoc(summary = "Constructs an OverlayLayer hosting the specified base content widget.")
    @WikiMethod(summary = "<key:overlay.layer.method.ctorContent>")
    public OverlayLayer(
            @WikiParameter(description = "<key:overlay.layer.param.content>")
            Widget content
    ) {
        content(content);
        applyQueuedMutations();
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
        invalidate(dev.sixik.unigui.api.core.InvalidationFlags.VISUAL);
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
        if (this.content != null) {
            removeChild(this.content);
        }
        this.content = content;
        if (content != null) {
            addChild(content);
        }
        return this;
    }

    @AiDoc(summary = "Adds a floating widget to the top of the overlay layer.")
    @WikiMethod(summary = "<key:overlay.layer.method.addOverlay>")
    @WikiReturn("<key:overlay.layer.return.this>")
    public OverlayLayer addOverlay(
            @WikiParameter(description = "<key:overlay.layer.param.overlay>")
            Widget overlay
    ) {
        if (overlay != null && overlay != content) {
            if (overlay instanceof WidgetBase base) {
                base.layout(style -> style.position(PositionType.ABSOLUTE));
            }
            overlayZ.putIfAbsent(overlay, nextOverlayZ++);
            if (overlay instanceof WindowWidget window) {
                windowManager.register(window);
            }
            addChild(overlay);
        }
        return this;
    }

    @AiDoc(summary = "Removes a floating widget from the overlay layer.")
    @WikiMethod(summary = "<key:overlay.layer.method.removeOverlay>")
    @WikiReturn("<key:overlay.layer.return.this>")
    public OverlayLayer removeOverlay(
            @WikiParameter(description = "<key:overlay.layer.param.overlay>")
            Widget overlay
    ) {
        if (overlay != null && overlay != content) {
            if (overlay instanceof WindowWidget window) {
                windowManager.unregister(window);
            }
            overlayZ.remove(overlay);
            removeChild(overlay);
        }
        return this;
    }

    @AiDoc(summary = "Removes all floating overlays currently displayed.")
    @WikiMethod(summary = "<key:overlay.layer.method.clearOverlays>")
    @WikiReturn("<key:overlay.layer.return.this>")
    public OverlayLayer clearOverlays() {
        java.util.List<Widget> overlays = new java.util.ArrayList<>();
        for (Widget child : children()) {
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
    @AiDoc(summary = "Flushes pending overlay additions and removals immediately.")
    @WikiMethod(summary = "<key:overlay.layer.method.applyQueuedMutations>")
    public void applyQueuedMutations() {
        super.applyQueuedMutations();
        enforceOverlayOrder();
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
    protected void renderChildren(RenderContext context) {
        applyQueuedMutations();
        WindowWidget topModal = windowManager.topModalWindow();
        boolean scrimRendered = false;
        for (Widget child : children()) {
            if (child.visibility() != Visibility.VISIBLE) continue;
            if (topModal != null && child == topModal && !scrimRendered) {
                renderModalScrim(context);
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
        for (Widget child : children()) {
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
        mutableLayoutBounds().set(bounds);
        if (visibility() == Visibility.COLLAPSED) return;
        applyQueuedMutations();
        MutableRect hostBounds = AbsoluteLayoutEngine.contentBounds(this, bounds);
        if (content != null && content.visibility() != Visibility.COLLAPSED) {
            StackPanel.arrangeChild(content,
                    hostBounds.x(), hostBounds.y(), hostBounds.width(), hostBounds.height());
        }
        for (Widget child : children()) {
            if (child == content || child.visibility() == Visibility.COLLAPSED) continue;
            if (child instanceof OverlayHostAware hostAware) {
                hostAware.arrangeInHost(hostBounds);
            } else {
                AbsoluteLayoutEngine.arrange(child, hostBounds);
            }
        }
    }

    private void closeOverlaysOutside(Widget target) {
        for (Widget child : children()) {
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
        reorderChildren((left, right) -> {
            int rankCompare = Integer.compare(overlayRank(left), overlayRank(right));
            if (rankCompare != 0) return rankCompare;
            return Integer.compare(overlayZ(left), overlayZ(right));
        });
    }

    private int overlayRank(Widget widget) {
        return widget == content ? 0 : 1;
    }

    private void renderModalScrim(RenderContext context) {
        DrawScope draw = new DrawScope(context, transform(), layoutBounds());
        if (modalScrimRenderer != null) {
            modalScrimRenderer.render(draw, this);
            return;
        }
        WidgetRender styled = styleRenderOverride();
        if (styled != null) {
            styled.render(draw, this);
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
    }

    int overlayZ(Widget overlay) {
        return overlayZ.getOrDefault(overlay, 0);
    }
}
