package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.input.MouseCapture;
import dev.sixik.unigui.api.math.MutableVec2;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.system.MemoryStack;

/**
 * Reads SDL3 relative motion while Minecraft continues to show its screen.
 */
final class SdlMouseCaptureDevice implements MouseCapture.Device {
    /**
     * Cursor position before capture, in SDL window coordinates.
     */
    private final MutableVec2 restorePosition = new MutableVec2();
    /**
     * Handle of the SDL window while the relative mode is owned.
     */
    private long window;

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean lock() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.isWindowActive()) return false;
        long handle = minecraft.getWindow().handle();
        if (handle == 0 || SDLMouse.SDL_GetWindowRelativeMouseMode(handle)) return false;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var x = stack.mallocFloat(1);
            var y = stack.mallocFloat(1);
            SDLMouse.SDL_GetMouseState(x, y);
            restorePosition.set(x.get(0), y.get(0));
        }
        if (!SDLMouse.SDL_SetWindowRelativeMouseMode(handle, true)) return false;
        window = handle;
        SDLMouse.SDL_GetRelativeMouseState(null, null);
        return true;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void unlock() {
        long handle = window;
        window = 0;
        Minecraft minecraft = Minecraft.getInstance();
        if (handle != 0 && handle == minecraft.getWindow().handle()
                && SDLMouse.SDL_GetWindowRelativeMouseMode(handle)
                && SDLMouse.SDL_SetWindowRelativeMouseMode(handle, false) && minecraft.isWindowActive()) {
            SDLMouse.SDL_WarpMouseInWindow(handle, restorePosition.x(), restorePosition.y());
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean locked() {
        Minecraft minecraft = Minecraft.getInstance();
        return window != 0 && window == minecraft.getWindow().handle() && minecraft.isWindowActive()
                && SDLMouse.SDL_GetWindowRelativeMouseMode(window);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void read(MutableVec2 out) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var dx = stack.mallocFloat(1);
            var dy = stack.mallocFloat(1);
            SDLMouse.SDL_GetRelativeMouseState(dx, dy);
            out.set(dx.get(0), dy.get(0));
        }
    }
}
