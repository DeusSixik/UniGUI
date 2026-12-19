package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.MouseCursor;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.style.Style;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.widgets.WidgetStyles;
import dev.sixik.unigui.widgets.core.Orientation;

/**
 * Интерактивный разделитель, встроенный в {@link SplitPanel}.
 *
 * <p>{@code Splitter} не предназначен для самостоятельного добавления в UI: его
 * создаёт владелец {@link SplitPanel}. Виджет отвечает за cursor feedback,
 * pointer capture и drag-события, а фактическое изменение layout'а делегирует
 * владельцу.</p>
 *
 * @see SplitPanel
 */
@AiDoc(
        summary = "Interactive draggable divider widget embedded between the two panes of a SplitPanel.",
        purpose = "Provides mouse hover feedback, pointer capture, and drag-to-resize behavior for SplitPanel while visually rendering a split handle.",
        useWhen = {
                "Managed internally by SplitPanel; not intended for standalone instantiation in UI hierarchies."
        },
        criticalRules = {
                "Do not instantiate Splitter directly or add it manually to arbitrary containers; it is managed by SplitPanel.",
                "Captures pointer events during dragging and computes new splitRatio values delegated to its owning SplitPanel."
        },
        related = {"SplitPanel"})
public final class Splitter extends SurfaceWidget<Splitter> {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.SPLITTER;

    private final SplitPanel owner;
    private final MutableColor handleColor = new MutableColor(0.25f, 0.78f, 1.0f, 0.55f);
    private boolean dragging;
    private int dragPointer;

    Splitter(SplitPanel owner) {
        this.owner = owner;
        handleColor.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        applyComponentStyleDefaults(WidgetStyles.Splitter.DEFAULT);
    }

    /**
     * Возвращает стандартный стиль дорожки разделителя, уступающий стилям темы и экземпляра.
     *
     * @return стандартные значения оформления компонента разделителя
     */
    @Override
    protected Style defaultStyle() {
        return WidgetStyles.Splitter.DEFAULT;
    }

    /**
     * Возвращает, находится ли splitter в процессе drag resize.
     *
     * @return {@code true}, пока primary pointer удерживает разделитель
     */
    public boolean dragging() {
        return dragging;
    }

    /**
     * Возвращает live-цвет handle'а разделителя.
     *
     * @return изменяемый цвет центрального handle'а
     */
    public MutableColor handleColor() {
        return handleColor;
    }

    @Override
    public MouseCursor mouseCursorAt(float localX, float localY) {
        return owner.orientation() == Orientation.HORIZONTAL
                ? MouseCursor.RESIZE_HORIZONTAL
                : MouseCursor.RESIZE_VERTICAL;
    }

    @Override
    protected WidgetState styleState() {
        WidgetState state = super.styleState();
        return dragging ? state.and(WidgetState.PRESSED) : state;
    }

    @Override
    public void handle(Event event) {
        if (visibility() != Visibility.VISIBLE || !enabled()) return;
        super.handle(event);
        if (event.isCancelled()) return;
        if (event instanceof PointerEvent pointerEvent && pointerEvent.phase() == EventPhase.CAPTURE) return;

        if (event instanceof PointerPressedEvent pointer && !dragging && pointer.button() == PointerButton.PRIMARY) {
            dragPointer = pointer.pointerId();
            dragging = true;
            invalidateStyleState();
            UIContext context = uiContext();
            if (context != null) {
                context.focusManager().requestFocus(owner);
                context.capturePointer(pointer.pointerId(), this);
            }
            owner.beginSplitterDrag(pointer.rootX(), pointer.rootY());
            event.cancel();
        } else if (event instanceof PointerMovedEvent pointer && dragging && pointer.pointerId() == dragPointer) {
            owner.dragSplitterTo(pointer.rootX(), pointer.rootY());
            event.cancel();
        } else if (event instanceof PointerReleasedEvent pointer && pointer.button() == PointerButton.PRIMARY && dragging && pointer.pointerId() == dragPointer) {
            owner.dragSplitterTo(pointer.rootX(), pointer.rootY());
            cancelDrag();
            event.cancel();
        }
    }

    void cancelDrag() {
        if (!dragging) return;
        dragging = false;
        invalidateStyleState();
        if (uiContext() != null) uiContext().releasePointer(dragPointer, this);
    }

    @Override
    public Splitter enabled(boolean enabled) {
        if (!enabled) cancelDrag();
        super.enabled(enabled);
        return this;
    }

    @Override
    public Splitter visibility(Visibility visibility) {
        super.visibility(visibility);
        if (visibility() != Visibility.VISIBLE) cancelDrag();
        return this;
    }

    @Override
    public void setUiContextInternal(UIContext context) {
        if (uiContext() != context) cancelDrag();
        super.setUiContextInternal(context);
    }

    @Override
    protected void paintContent(DrawScope draw) {
        float x = layoutBounds().x();
        float y = layoutBounds().y();
        float width = layoutBounds().width();
        float height = layoutBounds().height();
        if (owner.orientation() == Orientation.HORIZONTAL) {
            float handleWidth = Math.max(1.0f, Math.min(2.0f, width));
            draw.roundedRect(
                    x + (width - handleWidth) * 0.5f,
                    y + 3.0f,
                    handleWidth,
                    Math.max(1.0f, height - 6.0f),
                    handleWidth * 0.5f,
                    Paint.fill(handleColor));
        } else {
            float handleHeight = Math.max(1.0f, Math.min(2.0f, height));
            draw.roundedRect(
                    x + 3.0f,
                    y + (height - handleHeight) * 0.5f,
                    Math.max(1.0f, width - 6.0f),
                    handleHeight,
                    handleHeight * 0.5f,
                    Paint.fill(handleColor));
        }
    }
}
