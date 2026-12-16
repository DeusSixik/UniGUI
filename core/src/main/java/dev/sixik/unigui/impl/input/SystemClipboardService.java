package dev.sixik.unigui.impl.input;

import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.api.input.ClipboardService;

/**
 * Буфер обмена системы, который даёт игра. Пока она его не дала (тесты, запуск без игры), текст хранится в памяти.
 */
public final class SystemClipboardService implements ClipboardService {
    private final ClipboardService fallback = new MemoryClipboardService();

    private ClipboardService current() {
        ClipboardService system = UniGuiRuntime.clipboard();
        return system == null ? fallback : system;
    }

    @Override
    public String getText() {
        return current().getText();
    }

    @Override
    public void setText(String text) {
        current().setText(text);
    }
}
