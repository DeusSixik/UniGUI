package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.widget.Widget;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Routes normalized pointer and keyboard input into one UniGUI widget tree.
 */
@AiDoc(
        summary = "Backend entry point that routes normalized pointer, scroll, and keyboard input into a widget tree.",
        purpose = "Coordinates hit testing, pointer capture, hover tracking, focus traversal, and routed event dispatch.",
        useWhen = {"Forwarding window or Minecraft input callbacks to a UniGUI widget root."},
        criticalRules = {
                "Primary pointer release clears pointer capture for that pointer ID after dispatching PointerReleasedEvent.",
                "Scroll events refresh hover under the stationary pointer."
        },
        related = {"UIContext", "HitTester", "FocusManager", "HoverManager", "KeyboardState"}
)
@WikiPage(
        title = "InputHandle",
        slug = "input-handle",
        category = "<key:core.input.category>",
        summary = "<key:input.handle.summary>",
        order = 40)
@WikiSection(title = "<key:input.handle.section.overview.title>", markdown = "<key:input.handle.section.overview.body>", order = 10)
@WikiLink(label = "UIContext", target = "page:ui-context")
@WikiLink(label = "FocusManager", target = "page:focus-manager")
@WikiLink(label = "HoverManager", target = "page:hover-manager")
@WikiLink(label = "KeyboardState", target = "page:keyboard-state")
public final class InputHandle {
    private final Widget root;
    private final UIContext context;
    /**
     * Кнопки, нажатые и ещё не отпущенные (указатель 0), и последнее место указателя.
     */
    private final EnumSet<PointerButton> held = EnumSet.noneOf(PointerButton.class);
    private float lastX;
    private float lastY;

    public InputHandle(Widget root, UIContext context) {
        this.root = Objects.requireNonNull(root, "root");
        this.context = Objects.requireNonNull(context, "context");
    }

    private static FocusDirection focusDirection(int keyCode) {
        return switch (keyCode) {
            case KeyCodes.UP -> FocusDirection.UP;
            case KeyCodes.DOWN -> FocusDirection.DOWN;
            case KeyCodes.LEFT -> FocusDirection.LEFT;
            case KeyCodes.RIGHT -> FocusDirection.RIGHT;
            default -> null;
        };
    }

    @AiDoc(section = "Pointer Input", sectionOrder = 10, order = 10,
            summary = "Updates hover and dispatches a PointerMovedEvent to the captured or hit widget.")
    public boolean pointerMoved(float x, float y, int pointerId) {
        if (pointerId == 0) {
            lastX = x;
            lastY = y;
        }
        Widget captured = context.capturedPointer(pointerId);
        if (captured != null) {
            HitTestResult local = context.hitTester().localPoint(root, captured, x, y)
                    .orElse(new HitTestResult(captured, x, y, x, y));
            context.hoverManager().updateHover(captured, x, y, local.localX(), local.localY(), pointerId);
            return context.routedEvents().dispatch(new PointerMovedEvent(captured, x, y,
                    local.localX(), local.localY(), pointerId));
        }

        Optional<HitTestResult> hit = context.hitTester().hitTest(root, x, y);
        if (hit.isEmpty()) {
            context.hoverManager().clearHover();
            return false;
        }
        HitTestResult result = hit.get();
        context.hoverManager().updateHover(result.widget(), x, y, result.localX(), result.localY(), pointerId);
        return context.routedEvents().dispatch(new PointerMovedEvent(result.widget(), x, y,
                result.localX(), result.localY(), pointerId));
    }

    @AiDoc(section = "Pointer Input", sectionOrder = 10, order = 20,
            summary = "Hit-tests the root, updates focus to the nearest focusable ancestor, and dispatches PointerPressedEvent.")
    public boolean pointerPressed(float x, float y, int pointerId, PointerButton button) {
        pointerMoved(x, y, pointerId);
        if (pointerId == 0) held.add(button);
        Optional<HitTestResult> hit = context.hitTester().hitTest(root, x, y);
        if (hit.isEmpty()) {
            context.focusManager().clearFocus();
            return false;
        }
        HitTestResult result = hit.get();
        Widget focusTarget = nearestFocusable(result.widget());
        if (focusTarget == null) context.focusManager().clearFocus();
        else context.focusManager().requestFocus(focusTarget);
        return context.routedEvents().dispatch(new PointerPressedEvent(result.widget(), x, y,
                result.localX(), result.localY(), pointerId, button));
    }

    @AiDoc(section = "Pointer Input", sectionOrder = 10, order = 30,
            summary = "Dispatches PointerReleasedEvent and clears pointer capture on primary button release.")
    public boolean pointerReleased(float x, float y, int pointerId, PointerButton button) {
        pointerMoved(x, y, pointerId);
        if (pointerId == 0) held.remove(button);
        Widget captured = context.capturedPointer(pointerId);
        Optional<HitTestResult> hit = captured == null
                ? context.hitTester().hitTest(root, x, y)
                : context.hitTester().localPoint(root, captured, x, y);
        boolean consumed = false;
        if (hit.isPresent()) {
            HitTestResult result = hit.get();
            consumed = context.routedEvents().dispatch(new PointerReleasedEvent(result.widget(), x, y,
                    result.localX(), result.localY(), pointerId, button));
        }
        if (button == PointerButton.PRIMARY) context.clearPointerCapture(pointerId);
        return consumed;
    }

    @AiDoc(section = "Pointer Input", sectionOrder = 10, order = 40,
            summary = "Dispatches ScrollEvent to the hit widget and refreshes hover under the stationary pointer.")
    public boolean pointerScrolled(float x, float y, float deltaX, float deltaY,
                                   int modifiers, int pointerId) {
        Optional<HitTestResult> hit = context.hitTester().hitTest(root, x, y);
        if (hit.isEmpty()) return false;
        HitTestResult result = hit.get();
        boolean consumed = context.routedEvents().dispatch(new ScrollEvent(result.widget(), x, y,
                result.localX(), result.localY(), deltaX, deltaY, modifiers));
        refreshHover(x, y, pointerId);
        return consumed;
    }

    /**
     * Recomputes hover state under a stationary cursor.
     *
     * <p>Scrolling moves content beneath the mouse without emitting {@code PointerMoved}; without
     * refreshing, hover (and anything derived from it, such as tooltips) would remain on the
     * item that scrolled away from under the cursor.</p>
     *
     * @param x         cursor X coordinate in root space
     * @param y         cursor Y coordinate in root space
     * @param pointerId pointer identifier
     */
    private void refreshHover(float x, float y, int pointerId) {
        if (context.capturedPointer(pointerId) != null) return;
        Optional<HitTestResult> hit = context.hitTester().hitTest(root, x, y);
        if (hit.isEmpty()) {
            context.hoverManager().clearHover();
            return;
        }
        HitTestResult result = hit.get();
        context.hoverManager().updateHover(result.widget(), x, y, result.localX(), result.localY(), pointerId);
    }

    @AiDoc(section = "Keyboard Input", sectionOrder = 20, order = 10,
            summary = "Updates KeyboardState, dispatches KeyPressedEvent to the focused widget, and falls back to tab/directional focus traversal.")
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        context.keyboard().press(keyCode);
        Widget focused = context.focusManager().focusedWidget();
        if (focused != null && context.routedEvents().dispatch(new KeyPressedEvent(focused, keyCode, scanCode, modifiers))) {
            return true;
        }
        if (keyCode == KeyCodes.TAB) {
            return KeyModifiers.has(modifiers, KeyModifiers.SHIFT)
                    ? context.focusManager().focusPrevious(root)
                    : context.focusManager().focusNext(root);
        }
        FocusDirection direction = focusDirection(keyCode);
        return direction != null && context.focusManager().focusDirectional(root, direction);
    }

    @AiDoc(section = "Keyboard Input", sectionOrder = 20, order = 20,
            summary = "Updates KeyboardState and dispatches KeyReleasedEvent to the focused widget.")
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        context.keyboard().release(keyCode);
        Widget focused = context.focusManager().focusedWidget();
        return focused != null && context.routedEvents().dispatch(
                new KeyReleasedEvent(focused, keyCode, scanCode, modifiers));
    }

    @AiDoc(section = "Keyboard Input", sectionOrder = 20, order = 30,
            summary = "Dispatches a Unicode TextInputEvent to the focused widget.")
    public boolean textInput(int codePoint, int modifiers) {
        Widget focused = context.focusManager().focusedWidget();
        return focused != null && context.routedEvents().dispatch(new TextInputEvent(focused, codePoint, modifiers));
    }

    /**
     * Dispatches one legacy key callback, which may contain both a key and printable text.
     */
    @AiDoc(section = "Keyboard Input", sectionOrder = 20, order = 40,
            summary = "Dispatches a legacy combined key/character callback into keyPressed and textInput.")
    public boolean keyTyped(int codePoint, int keyCode, int scanCode, int modifiers) {
        boolean handled = keyCode >= 0 && keyPressed(keyCode, scanCode, modifiers);
        if (codePoint >= 32) {
            handled = textInput(codePoint, modifiers) || handled;
        }
        return handled;
    }

    @AiDoc(section = "Lifecycle", sectionOrder = 30, order = 10,
            summary = "Releases held buttons, then clears hover, focus, keyboard state, and primary pointer capture.")
    public void clear() {
        releaseHeldButtons();
        context.hoverManager().clearHover();
        context.focusManager().clearFocus();
        context.keyboard().clear();
        context.clearPointerCapture(0);
    }

    /**
     * @return есть ли нажатая и ещё не отпущенная кнопка
     */
    public boolean anyButtonHeld() {
        return !held.isEmpty();
    }

    /**
     * Отпускает все нажатые кнопки в последнем месте указателя: виджет, который тянули, заканчивает перетаскивание.
     * Вызывается, когда экран закрывается или окно теряет фокус и настоящее отпускание уже не придёт.
     *
     * @return обработал ли кто-нибудь отпускание
     */
    @AiDoc(section = "Lifecycle", sectionOrder = 30, order = 20,
            summary = "Releases every held button at the last pointer position, for focus loss or screen close.")
    public boolean releaseHeldButtons() {
        return releaseHeldButtons(button -> false);
    }

    /**
     * Отпускает нажатые кнопки, которые на самом деле уже не нажаты. Бэкенд зовёт каждый кадр с опросом мыши,
     * если событие отпускания может потеряться.
     *
     * @param stillDown нажата ли кнопка сейчас
     * @return обработал ли кто-нибудь отпускание
     */
    public boolean releaseHeldButtons(Predicate<PointerButton> stillDown) {
        boolean consumed = false;
        for (PointerButton button : EnumSet.copyOf(held.isEmpty() ? EnumSet.noneOf(PointerButton.class) : held)) {
            if (!stillDown.test(button)) consumed |= pointerReleased(lastX, lastY, 0, button);
        }
        return consumed;
    }

    private Widget nearestFocusable(Widget widget) {
        for (Widget current = widget; current != null; current = current.parent()) {
            if (current.enabled() && current.visible() && current.focusable()) return current;
        }
        return null;
    }
}
