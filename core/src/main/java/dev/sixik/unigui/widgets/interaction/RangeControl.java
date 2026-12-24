package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.widgets.TrackWidget;

/**
 * Общий ввод для ползунка и полосы прокрутки. Перетаскивание принадлежит
 * указателю, который его начал. Потеря контекста или доступности отменяет его.
 *
 * @param <T> конкретный контрол
 */
public abstract class RangeControl<T extends RangeControl<T>> extends TrackWidget<T> implements StylePart.Preview {
    private Float thumbRadius;
    private WidgetState previewState;
    private int dragPointer = -1;

    protected RangeControl(float r, float g, float b, float a) {
        super(r, g, b, a);
        focusable(true);
    }

    /** Локальный радиус скругления бегунка. */
    public Float thumbRadius() {
        return thumbRadius;
    }

    /** Задаёт скругление бегунка. Значение null возвращает радиус из стиля. */
    public T thumbRadius(Float value) {
        thumbRadius = value;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    @Override
    public void previewStyleState(WidgetState state) {
        if (state == previewState) return;
        if (state != null && !StylePart.INTERACTION_STATES.contains(state)) {
            throw new IllegalArgumentException("Unsupported range state " + state);
        }
        previewState = state;
        invalidateStyleState();
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (StyleKeys.THUMB_RADIUS.equals(key)) return key.type().cast(thumbRadius);
        return super.instanceStyleValue(key, state);
    }

    /** При просмотре рисуем выбранный кадр без перенастройки реальных переходов. */
    protected final boolean previewingState() {
        return previewState != null;
    }

    public boolean dragging() {
        return dragPointer >= 0;
    }

    @Override
    protected WidgetState styleState() {
        if (previewState != null) return previewState;
        WidgetState state = super.styleState();
        return dragging() ? state.and(WidgetState.PRESSED) : state;
    }

    protected abstract void updateFromPointer(float rootX, float rootY);

    protected abstract void handleRangeKey(KeyPressedEvent key);

    @Override
    public void handle(Event event) {
        if (visibility() != Visibility.VISIBLE || !enabled()) return;
        super.handle(event);
        if (event instanceof PointerEvent pointer && pointer.phase() == EventPhase.CAPTURE) return;
        if (event instanceof PointerReleasedEvent up && dragging() && up.pointerId() == dragPointer
                && up.button() == PointerButton.PRIMARY) {
            try {
                if (!event.isCancelled()) updateFromPointer(up.rootX(), up.rootY());
            } finally {
                cancelDrag();
            }
            event.cancel();
            return;
        }
        if (event.isCancelled() || !enabled() || visibility() != Visibility.VISIBLE) return;
        if (event instanceof PointerPressedEvent down && !dragging() && down.button() == PointerButton.PRIMARY) {
            UIContext context = uiContext();
            if (context != null) {
                context.focusManager().requestFocus(this);
                if (uiContext() != context || !enabled() || visibility() != Visibility.VISIBLE) return;
                context.capturePointer(down.pointerId(), this);
            }
            dragPointer = down.pointerId();
            invalidateStyleState();
            updateFromPointer(down.rootX(), down.rootY());
            event.cancel();
        } else if (event instanceof PointerMovedEvent move && dragging() && move.pointerId() == dragPointer) {
            updateFromPointer(move.rootX(), move.rootY());
            event.cancel();
        } else if (event instanceof KeyPressedEvent key && key.phase() == EventPhase.TARGET
                && uiContext() != null && uiContext().focusManager().isFocused(this)) {
            handleRangeKey(key);
        }
    }

    protected final void cancelDrag() {
        if (!dragging()) return;
        int pointer = dragPointer;
        dragPointer = -1;
        if (uiContext() != null) uiContext().releasePointer(pointer, this);
        invalidateStyleState();
    }

    @Override
    public T enabled(boolean enabled) {
        if (!enabled) cancelDrag();
        super.enabled(enabled);
        return self();
    }

    @Override
    public T visibility(Visibility visibility) {
        super.visibility(visibility);
        if (visibility() != Visibility.VISIBLE) cancelDrag();
        return self();
    }

    @Override
    public void setUiContextInternal(UIContext context) {
        if (context != uiContext()) cancelDrag();
        super.setUiContextInternal(context);
    }

    @Override
    public void dispose() {
        cancelDrag();
        super.dispose();
    }
}
