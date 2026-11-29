package dev.sixik.unigui.cleanroom.backend;

import dev.sixik.unigui.api.input.MouseCapture;
import dev.sixik.unigui.api.math.MutableVec2;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

/**
 * Reads relative motion through the platform's LWJGL compatibility mouse.
 */
final class CleanroomMouseCaptureDevice implements MouseCapture.Device {
    /**
     * Absolute X to restore when leaving the capture.
     */
    private int restoreX;
    /**
     * Absolute Y to restore when leaving the capture.
     */
    private int restoreY;

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean lock() {
        if (!Display.isActive() || Mouse.isGrabbed()) return false;
        restoreX = Mouse.getX();
        restoreY = Mouse.getY();
        Mouse.setGrabbed(true);
        Mouse.getDX();
        Mouse.getDY();
        return Mouse.isGrabbed();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void unlock() {
        if (!Mouse.isGrabbed()) return;
        Mouse.setGrabbed(false);
        if (Display.isActive()) Mouse.setCursorPosition(restoreX, restoreY);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean locked() {
        return Display.isActive() && Mouse.isGrabbed();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void read(MutableVec2 out) {
        out.set(Mouse.getDX(), -Mouse.getDY());
    }
}
