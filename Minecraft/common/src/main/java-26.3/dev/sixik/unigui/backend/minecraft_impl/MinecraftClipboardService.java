package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.api.input.ClipboardService;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLClipboard;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Objects;

/** Системный буфер обмена Minecraft 26.3 с оконным бэкендом SDL. */
public final class MinecraftClipboardService implements ClipboardService {
    private final KeyboardHandler keyboard;

    public MinecraftClipboardService() {
        this(Minecraft.getInstance());
    }

    public MinecraftClipboardService(Minecraft minecraft) {
        this(Objects.requireNonNull(minecraft, "minecraft").keyboardHandler);
    }

    MinecraftClipboardService(KeyboardHandler keyboard) {
        this.keyboard = Objects.requireNonNull(keyboard, "keyboard");
    }

    @Override
    public String getText() {
        return keyboard.getClipboard();
    }

    @Override
    public void setText(String text) {
        if (text == null || text.isEmpty()) return;
        // Ванильная перегрузка SDL с CharSequence кодирует строку на стеке LWJGL.
        // На один char нужно до трёх байт UTF-8, ещё один байт занимает завершающий ноль.
        if (3L * text.length() + 1 <= MemoryStack.stackGet().getPointer()) {
            keyboard.setClipboard(text);
            return;
        }

        ByteBuffer utf8 = MemoryUtil.memUTF8(text, true);
        try {
            if (!SDLClipboard.SDL_SetClipboardText(utf8)) {
                UniGuiRuntime.logger(MinecraftClipboardService.class)
                        .error("Failed to set clipboard: {}", SDLError.SDL_GetError());
            }
        } finally {
            MemoryUtil.memFree(utf8);
        }
    }
}
