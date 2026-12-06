package dev.sixik.unigui.impl.debug;

import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.debug.DebugFlags;
import dev.sixik.unigui.api.debug.DebugOverlaySettings;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.impl.core.DefaultUIContext;

/**
 * Shared debug key bindings for game-version screen backends.
 */
public final class DebugHotkeys {
    public static final float SCALE_STEP = 0.25f;

    private DebugHotkeys() {
    }

    /**
     * Checks whether a key chord is bound to a profiler or an overlay scale adjustment.
     *
     * @param keyCode   normalized key code
     * @param modifiers normalized modifier bits
     * @return whether the key chord matches
     */
    public static boolean matches(int keyCode, int modifiers) {
        if (keyCode == KeyCodes.P) return profilerFlag(modifiers) != DebugFlags.NONE;
        if (!KeyModifiers.has(modifiers, KeyModifiers.CONTROL)
                || !KeyModifiers.has(modifiers, KeyModifiers.SHIFT)) return false;
        return keyCode == KeyCodes.EQUAL || keyCode == KeyCodes.KEYPAD_ADD
                || keyCode == KeyCodes.MINUS || keyCode == KeyCodes.KEYPAD_SUBTRACT;
    }

    /**
     * Applies a binding once per physical press while consuming key-repeat callbacks.
     *
     * @param context   destination UI context
     * @param keyCode   normalized key code
     * @param modifiers normalized modifier bits
     * @return true if the event was consumed
     */
    public static boolean handle(UIContext context, int keyCode, int modifiers) {
        if (!matches(keyCode, modifiers) || !(context instanceof DefaultUIContext)) return false;
        boolean firstPress = !context.keyboard().isDown(keyCode);
        context.keyboard().press(keyCode);
        if (!firstPress) return true;
        return apply(context, keyCode, modifiers);
    }

    /**
     * Applies one matching key press after the backend has filtered repeats.
     *
     * @param context   destination UI context
     * @param keyCode   normalized key code
     * @param modifiers normalized modifier bits
     * @return true if the press was handled
     */
    public static boolean apply(UIContext context, int keyCode, int modifiers) {
        if (!matches(keyCode, modifiers) || !(context instanceof DefaultUIContext target)) return false;

        if (keyCode == KeyCodes.P) {
            int flags = target.debugFlags();
            int profiler = profilerFlag(modifiers);
            if (DebugFlags.has(flags, profiler)) {
                target.disableDebugFlags(profiler);
            } else {
                target.debugFlags((flags & ~(DebugFlags.PROFILER_OVERLAY | DebugFlags.TRACY_PROFILER)) | profiler);
            }
            return true;
        }

        float delta = keyCode == KeyCodes.EQUAL || keyCode == KeyCodes.KEYPAD_ADD
                ? SCALE_STEP : -SCALE_STEP;
        DebugOverlaySettings settings = target.debugOverlaySettings();
        settings.scale(settings.scale() + delta);
        return true;
    }

    /**
     * Selects the profiler requested by an exact modifier combination.
     *
     * @param modifiers normalized modifier bits
     * @return selected debug flag, or NONE if no profiler binding matches
     */
    private static int profilerFlag(int modifiers) {
        int combination = modifiers & (KeyModifiers.CONTROL | KeyModifiers.SHIFT | KeyModifiers.ALT | KeyModifiers.SUPER);
        return switch (combination) {
            case KeyModifiers.CONTROL | KeyModifiers.SHIFT -> DebugFlags.PROFILER_OVERLAY;
            case KeyModifiers.ALT | KeyModifiers.SHIFT -> DebugFlags.TRACY_PROFILER;
            default -> DebugFlags.NONE;
        };
    }
}
