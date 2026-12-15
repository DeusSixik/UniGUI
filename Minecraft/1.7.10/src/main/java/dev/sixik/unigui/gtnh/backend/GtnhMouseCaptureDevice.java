package dev.sixik.unigui.gtnh.backend;

import dev.sixik.unigui.api.input.MouseCapture;
import dev.sixik.unigui.api.math.MutableVec2;
import org.lwjglx.input.Mouse;
import org.lwjglx.opengl.Display;

/** Reads relative motion through the platform's LWJGL compatibility mouse. */
final class GtnhMouseCaptureDevice implements MouseCapture.Device {
    /** Absolute X to restore when leaving the capture. */
    private int restoreX;
    /** Absolute Y to restore when leaving the capture. */
    private int restoreY;

    /** {@inheritDoc} */
    @Override
    public boolean lock() {
        if (!Display.isActive() || Mouse.isGrabbed()) return false;
        restoreX = Mouse.getX();
        restoreY = Mouse.getY();
        Mouse.setGrabbed(true);
        Mouse.lwjgl3ify$getDXFloat();
        Mouse.lwjgl3ify$getDYFloat();
        return Mouse.isGrabbed();
    }

    /** {@inheritDoc} */
    @Override
    public void unlock() {
        if (!Mouse.isGrabbed()) return;
        Mouse.setGrabbed(false);
        if (Display.isActive()) Mouse.setCursorPosition(restoreX, restoreY);
    }

    /** {@inheritDoc} */
    @Override
    public boolean locked() {
        return Display.isActive() && Mouse.isGrabbed();
    }

    /** {@inheritDoc} */
    @Override
    public void read(MutableVec2 out) {
        out.set(Mouse.lwjgl3ify$getDXFloat(), -Mouse.lwjgl3ify$getDYFloat());
    }
}
