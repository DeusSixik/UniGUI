package dev.sixik.unigui.api.backend;

import dev.sixik.unigui.api.input.ClipboardService;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.input.MemoryClipboardService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Контекст без явного буфера обмена копирует в системный буфер, который дала игра. */
final class SystemClipboardTest {
    @AfterEach
    void cleanup() {
        UniGuiRuntime.uninstall();
    }

    @Test
    void aDefaultContextUsesTheClipboardOfTheGame() {
        DefaultUIContext context = new DefaultUIContext();
        context.clipboard().setText("local");
        assertEquals("local", context.clipboard().getText(), "works without a game");

        ClipboardService system = new MemoryClipboardService();
        UniGuiRuntime.install(new UniGuiBackend() {
            @Override
            public void openScreen(UniScreen screen) {
            }

            @Override
            public ClipboardService clipboard() {
                return system;
            }
        });
        context.clipboard().setText("shared");
        assertEquals("shared", system.getText());
        system.setText("from another program");
        assertEquals("from another program", context.clipboard().getText());
    }
}
