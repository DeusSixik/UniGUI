package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.event.FocusGainedEvent;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.interaction.CodeEditor;
import net.minecraft.client.KeyboardHandler;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;

/** Драйвер dummy хранит буфер внутри SDL и не меняет буфер обмена пользователя. */
final class MinecraftClipboardServiceTest {
    private final MinecraftClipboardService clipboard = new MinecraftClipboardService(new KeyboardHandler(null));

    @BeforeAll
    static void startClipboard() {
        assertTrue(SDLHints.SDL_SetHint(SDLHints.SDL_HINT_VIDEO_DRIVER, "dummy"));
        assertTrue(SDLInit.SDL_Init(SDLInit.SDL_INIT_VIDEO), SDLError::SDL_GetError);
        assertEquals("dummy", SDLVideo.SDL_GetCurrentVideoDriver());
    }

    @AfterAll
    static void stopClipboard() {
        SDLInit.SDL_Quit();
        SDLHints.SDL_ResetHint(SDLHints.SDL_HINT_VIDEO_DRIVER);
    }

    @Test
    void codeEditorCopiesCutsAndPastesLargeUnicodeSelections() {
        String text = "Привет 🚀\n".repeat(32768);
        CodeEditor editor = new CodeEditor(text);
        editor.setUiContextInternal(new DefaultUIContext(clipboard));
        try {
            editor.handle(new FocusGainedEvent(editor, null));
            editor.handle(new KeyPressedEvent(editor, KeyCodes.A, 0, KeyModifiers.CONTROL));
            editor.handle(new KeyPressedEvent(editor, KeyCodes.C, 0, KeyModifiers.CONTROL));
            assertEquals(text, clipboard.getText());
            assertEquals(text, editor.text());
            clipboard.setText("short");
            editor.handle(new KeyPressedEvent(editor, KeyCodes.X, 0, KeyModifiers.CONTROL));
            assertEquals(text, clipboard.getText());
            assertEquals("", editor.text());
            editor.handle(new KeyPressedEvent(editor, KeyCodes.V, 0, KeyModifiers.CONTROL));
            assertEquals(text, editor.text());
        } finally {
            editor.dispose();
        }
    }

    @Test
    void usesAvailableStackBytesIncludingTheUtf8Terminator() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            stack.nmalloc(1, stack.getPointer() - 128);
            int available = stack.getPointer();
            for (String text : new String[]{"a".repeat(127), "a".repeat(128), "界".repeat(50), "ok"}) {
                clipboard.setText(text);
                assertEquals(available, stack.getPointer());
                assertEquals(text, clipboard.getText());
            }
            clipboard.setText(null);
            clipboard.setText("");
            assertEquals("ok", clipboard.getText());
        }
    }
}
