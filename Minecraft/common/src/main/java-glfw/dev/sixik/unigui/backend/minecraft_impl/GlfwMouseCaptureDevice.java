package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.input.MouseCapture;
import dev.sixik.unigui.api.math.MutableVec2;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;

import java.util.function.LongSupplier;

/**
 * Uses GLFW's unbounded virtual cursor while Minecraft keeps its screen open.
 */
final class GlfwMouseCaptureDevice implements MouseCapture.Device {
    /**
     * Supplier for the current window handle.
     */
    private final LongSupplier windowHandle;
    /**
     * Native handle while the lock is owned.
     */
    private long window;
    /**
     * Cursor mode to restore when the lock ends.
     */
    private int previousMode;
    /**
     * Last virtual cursor X in window coordinates.
     */
    private double x;
    /**
     * Last virtual cursor Y in window coordinates.
     */
    private double y;

    /**
     * Creates a GLFW cursor device.
     *
     * @param windowHandle current window supplier, returning zero when unavailable
     */
    GlfwMouseCaptureDevice(LongSupplier windowHandle) {
        this.windowHandle = windowHandle;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean lock() {
        long handle = windowHandle.getAsLong();
        if (handle == 0 || GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) == GLFW.GLFW_FALSE) return false;
        previousMode = GLFW.glfwGetInputMode(handle, GLFW.GLFW_CURSOR);
        if (previousMode == GLFW.GLFW_CURSOR_DISABLED) return false;
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        if (GLFW.glfwGetInputMode(handle, GLFW.GLFW_CURSOR) != GLFW.GLFW_CURSOR_DISABLED) return false;
        window = handle;
        read(null);
        return true;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void unlock() {
        long handle = window;
        window = 0;
        if (handle != 0 && handle == windowHandle.getAsLong()
                && GLFW.glfwGetInputMode(handle, GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_DISABLED) {
            GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, previousMode);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean locked() {
        return window != 0 && window == windowHandle.getAsLong()
                && GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) != GLFW.GLFW_FALSE
                && GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_DISABLED;
    }

    /**
     * Reads displacement from successive GLFW virtual positions.
     *
     * @param out displacement in window coordinates, or null to reset the baseline
     */
    @Override
    public void read(MutableVec2 out) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var currentX = stack.mallocDouble(1);
            var currentY = stack.mallocDouble(1);
            GLFW.glfwGetCursorPos(window, currentX, currentY);
            double nextX = currentX.get(0);
            double nextY = currentY.get(0);
            if (out != null) out.set((float) (nextX - x), (float) (nextY - y));
            x = nextX;
            y = nextY;
        }
    }
}
