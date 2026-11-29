package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.debug.DebugFlags;
import dev.sixik.unigui.api.debug.DebugOverlaySettings;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.debug.DebugHotkeys;

/**
 * Отладочные хоткеи для {@link MinecraftWidgetScreen} и {@link MinecraftWidgetRenderLayer}.
 *
 * <ul>
 *     <li>{@code Ctrl+Shift+P} — вкл/выкл {@link DebugFlags#PROFILER_OVERLAY};</li>
 *     <li>{@code Alt+Shift+P} — вкл/выкл {@link DebugFlags#TRACY_PROFILER};</li>
 *     <li>{@code Ctrl+Shift+Plus} / {@code Ctrl+Shift+Equal} — увеличить
 *     {@link DebugOverlaySettings#scale() scale} дебаг-оверлея;</li>
 *     <li>{@code Ctrl+Shift+Minus} / {@code Ctrl+Shift+Numpad -} — уменьшить scale.</li>
 * </ul>
 *
 * <p>GLFW не отдаёт '+'/ '-' как отдельные key codes: на основном ряду это
 * {@code EQUAL} ({@code Shift+=} даёт '+') и {@code MINUS}. Поэтому обе клавиши
 * принимаются в обоих вариантах плюс keypad-эквиваленты.</p>
 *
 * <p>Коды клавиш и модификаторы — коды GLFW из ядра. Бэкенд
 * переводит в них события своей версии. Helper не зависит от Minecraft и GLFW:
 * логика матчинга покрыта {@code DebugHotkeysSelfTest} без запуска игры.</p>
 */
public final class MinecraftDebugHotkeys {
    /**
     * Шаг изменения scale дебаг-оверлея за одно нажатие.
     */
    public static final float SCALE_STEP = DebugHotkeys.SCALE_STEP;

    private MinecraftDebugHotkeys() {
    }

    /**
     * Применяет отладочный хоткей, если нажатие ему соответствует.
     *
     * @param context   контекст экрана; хоткеи применяются только к {@link DefaultUIContext}
     * @param keyCode   GLFW key code
     * @param modifiers GLFW modifier bitmask ({@code GLFW_MOD_CONTROL} и т.п.)
     * @param pressed   {@code true} для keyPressed, {@code false} для keyReleased;
     *                  действие выполняется один раз на нажатие, без auto-repeat
     * @return {@code true}, если нажатие поглощено хоткеем
     */
    public static boolean handle(UIContext context,
                                 int keyCode, int modifiers, boolean pressed) {
        return pressed && DebugHotkeys.apply(context, keyCode, modifiers);
    }

    /**
     * Проверяет, соответствует ли нажатие одному из отладочных хоткеев, без выполнения действия.
     *
     * <p>Нужно экрану, чтобы поглощать auto-repeat нажатия, не дёргая тоггл по второму разу.</p>
     *
     * @param keyCode   GLFW key code
     * @param modifiers GLFW modifier bitmask
     * @return {@code true}, если нажатие соответствует отладочному хоткею
     */
    public static boolean matches(int keyCode, int modifiers) {
        return DebugHotkeys.matches(keyCode, modifiers);
    }
}
