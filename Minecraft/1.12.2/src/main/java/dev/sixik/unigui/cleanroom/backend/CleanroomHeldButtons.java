package dev.sixik.unigui.cleanroom.backend;

import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.PointerButton;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

/**
 * Досылает отпускание кнопок, которое не пришло: окно потеряло фокус посреди перетаскивания, а LWJGL 2 в этом
 * случае события отпускания не присылает. Вызывается каждый кадр.
 */
final class CleanroomHeldButtons {
    private CleanroomHeldButtons() {
    }

    static void releaseLost(InputHandle input) {
        if (!input.anyButtonHeld()) return;
        input.releaseHeldButtons(CleanroomHeldButtons::stillDown);
    }

    private static boolean stillDown(PointerButton button) {
        if (!Display.isActive()) return false;
        int index = switch (button) {
            case PRIMARY -> 0;
            case SECONDARY -> 1;
            case MIDDLE -> 2;
            case BACK -> 3;
            case FORWARD -> 4;
            default -> -1;
        };
        return index < 0 || index >= Mouse.getButtonCount() || Mouse.isButtonDown(index);
    }
}
