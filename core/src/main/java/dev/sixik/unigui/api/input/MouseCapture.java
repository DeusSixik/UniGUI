package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.event.ScrollEvent;
import dev.sixik.unigui.api.math.MutableVec2;
import dev.sixik.unigui.api.widget.Widget;

import java.util.Objects;

/**
 * Routes a screen's relative mouse motion to one widget while the native cursor is locked.
 * All calls run on the owning UI thread.
 */
public final class MouseCapture {
    /**
     * Root hosting the widget that owns the cursor.
     */
    private final Widget root;
    /**
     * Context used to verify focus and detect competing pointer gestures.
     */
    private final UIContext context;
    /**
     * Native relative mouse input for this screen.
     */
    private final Device device;
    /**
     * Reused result for motion in native window units.
     */
    private final MutableVec2 delta = new MutableVec2();
    /**
     * The captured widget, or null if the cursor is free.
     */
    private Widget owner;
    /**
     * Non-null only during a capture session.
     */
    private Motion motion;
    /**
     * Button that started the current session.
     */
    private PointerButton button;
    /**
     * Whether the next press ends the session. Hold sessions end on release.
     */
    private boolean toggle;
    /**
     * Buttons whose presses were handled by capture and whose releases still need to be consumed.
     */
    private int capturedButtons;
    /**
     * Whether Escape was pressed to end capture and is still held.
     */
    private boolean escapeHeld;

    /**
     * Creates a capture controller for a screen.
     *
     * @param root    root widget of the screen
     * @param context screen input context
     * @param device  window-specific pointer implementation
     */
    public MouseCapture(Widget root, UIContext context, Device device) {
        this.root = Objects.requireNonNull(root, "root");
        this.context = Objects.requireNonNull(context, "context");
        this.device = Objects.requireNonNull(device, "device");
    }

    /**
     * Locks the native cursor for an eligible, focused widget.
     *
     * @param widget requesting widget
     * @param button button that started capture
     * @param toggle true to end on the next press, false to end on release
     * @param motion receives mouse deltas while captured
     * @return true if the widget acquired the lock
     */
    public boolean acquire(Widget widget, PointerButton button, boolean toggle, Motion motion) {
        Objects.requireNonNull(motion, "motion");
        Objects.requireNonNull(button, "button");
        if (active() || !eligible(widget) || !device.lock()) return false;
        this.owner = widget;
        this.motion = motion;
        this.button = button;
        this.toggle = toggle;
        capturedButtons |= 1 << button.ordinal();
        context.hoverManager().clearHover();
        return true;
    }

    /**
     * @param widget widget to check
     * @return true while that widget owns the native cursor
     */
    public boolean owns(Widget widget) {
        return owner != null && owner == widget;
    }

    /**
     * Checks the current session and frees the cursor if the window or widget lost focus.
     *
     * @return true while relative input is active
     */
    public boolean active() {
        if (owner == null) return false;
        if (!device.locked()) context.keyboard().clear();
        else if (eligible(owner)) return true;
        cancel();
        return false;
    }

    /**
     * Consumes button input during relative mouse capture and processes the gesture's terminating edge.
     *
     * @param button  button that changed state
     * @param pressed true on a press, false on a release
     * @return true if the event belonged to the captured session
     */
    public boolean button(PointerButton button, boolean pressed) {
        int mask = 1 << button.ordinal();
        boolean wasCaptured = (capturedButtons & mask) != 0;
        boolean active = active();
        if (pressed && active) capturedButtons |= mask;
        else capturedButtons &= ~mask;
        if (active && button == this.button && pressed == toggle) cancel();
        return active || (!pressed && wasCaptured);
    }

    /**
     * Releases capture on Escape and consumes repeats until the key comes up.
     *
     * @param pressed true on key down, false on key up
     * @return true if Escape was handled by capture
     */
    public boolean escape(boolean pressed) {
        if (pressed) {
            if (!escapeHeld && !cancel()) return false;
            escapeHeld = true;
            return true;
        }
        boolean consumed = escapeHeld;
        escapeHeld = false;
        return consumed;
    }

    /**
     * Sends accumulated motion to the capture owner.
     *
     * @param scaleX logical UI units per native horizontal unit
     * @param scaleY logical UI units per native vertical unit
     */
    public void poll(float scaleX, float scaleY) {
        if (!active()) return;
        delta.set(0);
        device.read(delta);
        float dx = delta.x() * scaleX;
        float dy = delta.y() * scaleY;
        if (Float.isFinite(dx) && Float.isFinite(dy) && (dx != 0 || dy != 0)) motion.move(dx, dy);
    }

    /**
     * Routes wheel input to the captured widget because a locked cursor no longer hit-tests its screen position.
     *
     * @param rootX     horizontal pointer coordinate in root UI units
     * @param rootY     vertical pointer coordinate in root UI units
     * @param deltaX    horizontal wheel displacement
     * @param deltaY    vertical wheel displacement
     * @param modifiers active keyboard modifiers
     * @return true when an active capture routed the event
     */
    public boolean scroll(float rootX, float rootY, float deltaX, float deltaY, int modifiers) {
        if (!active()) return false;
        Widget target = owner;
        var local = context.hitTester().localPoint(root, target, rootX, rootY)
                .orElseGet(() -> new HitTestResult(
                        target, rootX, rootY,
                        rootX - target.layoutBounds().x(), rootY - target.layoutBounds().y()));
        context.routedEvents().dispatch(new ScrollEvent(target, rootX, rootY, local.localX(), local.localY(),
                deltaX, deltaY, modifiers));
        return true;
    }

    /**
     * Releases the cursor if still owned by the given widget.
     *
     * @param widget widget ending its capture
     */
    public void release(Widget widget) {
        if (owns(widget)) cancel();
    }

    /**
     * Releases the native cursor, for example on Escape or screen close.
     *
     * @return true if a capture session ended
     */
    public boolean cancel() {
        if (owner == null) return false;
        owner = null;
        motion = null;
        button = null;
        device.unlock();
        return true;
    }

    /**
     * Clears all capture and input state when a screen closes or resets its input.
     */
    public void clear() {
        cancel();
        capturedButtons = 0;
        escapeHeld = false;
    }

    /**
     * Checks focus, attachment and effective visibility through the widget's parent chain.
     *
     * @param widget proposed or current owner
     * @return true if the screen can route relative input to the widget
     */
    private boolean eligible(Widget widget) {
        if (widget == null || !context.focusManager().isFocused(widget) || context.capturedPointer(0) != null)
            return false;
        for (Widget current = widget; current != null; current = current.parent()) {
            if (!current.visible() || !current.enabled()) return false;
            if (current == root) return true;
        }
        return false;
    }

    /**
     * Receives motion in logical UI units, with positive Y pointing down.
     */
    @FunctionalInterface
    public interface Motion {
        /**
         * Applies relative mouse movement.
         *
         * @param dx horizontal displacement
         * @param dy vertical displacement
         */
        void move(float dx, float dy);
    }

    /**
     * Native cursor operations used by a screen implementation.
     */
    public interface Device {
        /**
         * Enters relative mouse mode and discards stale movement.
         *
         * @return true if the cursor was locked
         */
        boolean lock();

        /**
         * Restores the native cursor mode owned by the screen before the lock.
         */
        void unlock();

        /**
         * @return true if the lock is active and the window has input focus
         */
        boolean locked();

        /**
         * Reads movement since the previous sample.
         *
         * @param out destination in native window units with positive Y pointing down
         */
        void read(MutableVec2 out);
    }
}
