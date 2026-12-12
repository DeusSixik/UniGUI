package dev.sixik.unigui.api.editor;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;

import java.util.Locale;
import java.util.Objects;

/**
 * Keyboard shortcut binding for an {@link EditorCommand}.
 */
@AiDoc(
        summary = "Normalized keyboard shortcut binding pairing a key code, modifier bitmask, and display shortcut text.",
        purpose = "Provides value-equality keys for CommandManager shortcut lookups and formatted shortcut labels for UI menus.",
        useWhen = {"Defining keyboard shortcuts to bind to EditorCommand instances in CommandManager."},
        criticalRules = {
                "Lowercase ASCII letters ('a'..'z') are normalized to uppercase ('A'..'Z').",
                "Equality and hashing consider only normalized `keyCode` and `modifiers`, ignoring `shortcutText`."
        },
        related = {"CommandManager", "EditorCommand", "KeyCodes", "KeyModifiers"}
)
public record KeyBinding(int keyCode, int modifiers, String shortcutText) {
    private static final int KNOWN_MODIFIERS = KeyModifiers.SHIFT
            | KeyModifiers.CONTROL
            | KeyModifiers.ALT
            | KeyModifiers.SUPER;

    public KeyBinding(int keyCode, int modifiers) {
        this(keyCode, modifiers, null);
    }

    public KeyBinding(int keyCode, int modifiers, String shortcutText) {
        this.keyCode = normalizeKeyCode(keyCode);
        this.modifiers = normalizeModifiers(modifiers);
        String normalizedText = shortcutText == null ? "" : shortcutText.trim();
        this.shortcutText = normalizedText.isEmpty()
                ? buildShortcutText(this.keyCode, this.modifiers)
                : normalizedText;
    }

    @AiDoc(section = "Factories", sectionOrder = 10, order = 10,
            summary = "Creates a KeyBinding with auto-generated shortcut text.")
    public static KeyBinding of(int keyCode, int modifiers) {
        return new KeyBinding(keyCode, modifiers);
    }

    @AiDoc(section = "Factories", sectionOrder = 10, order = 20,
            summary = "Creates a KeyBinding with explicit custom shortcut text.")
    public static KeyBinding of(int keyCode, int modifiers, String shortcutText) {
        return new KeyBinding(keyCode, modifiers, shortcutText);
    }

    @AiDoc(section = "Factories", sectionOrder = 10, order = 30,
            summary = "Creates a Ctrl+<keyCode> KeyBinding.")
    public static KeyBinding ctrl(int keyCode) {
        return of(keyCode, KeyModifiers.CONTROL);
    }

    /**
     * Parses a chord such as {@code Ctrl+Shift+S}, {@code Delete} or {@code F5}; case and spaces are ignored.
     *
     * @param text chord with one key and any modifiers (Ctrl, Shift, Alt, Cmd/Super/Meta)
     * @return binding that keeps the given text as its label
     * @throws IllegalArgumentException if the text is blank, has no key, has two keys or an unknown key
     */
    @AiDoc(section = "Factories", sectionOrder = 10, order = 40,
            summary = "Parses chord text such as Ctrl+Shift+S and rejects unknown keys.")
    public static KeyBinding parse(String text) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("shortcut must not be blank");
        int mods = 0;
        Integer key = null;
        for (String raw : text.split("\\+")) {
            String token = raw.trim().toUpperCase(Locale.ROOT);
            if (token.isEmpty()) throw new IllegalArgumentException("Bad shortcut '" + text + "'");
            switch (token) {
                case "CTRL", "CONTROL" -> mods |= KeyModifiers.CONTROL;
                case "SHIFT" -> mods |= KeyModifiers.SHIFT;
                case "ALT" -> mods |= KeyModifiers.ALT;
                case "CMD", "SUPER", "META" -> mods |= KeyModifiers.SUPER;
                default -> {
                    if (key != null) throw new IllegalArgumentException("Shortcut '" + text + "' has two keys");
                    key = parseKey(token, text);
                }
            }
        }
        if (key == null) throw new IllegalArgumentException("Shortcut '" + text + "' has no key");
        return new KeyBinding(key, mods, text);
    }

    private static int parseKey(String token, String whole) {
        if (token.length() == 1) {
            char c = token.charAt(0);
            if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) return c; // GLFW letter and digit codes equal ASCII
        }
        return switch (token) {
            case "ENTER", "RETURN" -> KeyCodes.ENTER;
            case "ESC", "ESCAPE" -> KeyCodes.ESCAPE;
            case "TAB" -> KeyCodes.TAB;
            case "SPACE" -> KeyCodes.SPACE;
            case "BACKSPACE" -> KeyCodes.BACKSPACE;
            case "DELETE", "DEL" -> KeyCodes.DELETE;
            case "UP" -> KeyCodes.UP;
            case "DOWN" -> KeyCodes.DOWN;
            case "LEFT" -> KeyCodes.LEFT;
            case "RIGHT" -> KeyCodes.RIGHT;
            case "HOME" -> KeyCodes.HOME;
            case "END" -> KeyCodes.END;
            case "PAGEUP" -> KeyCodes.PAGE_UP;
            case "PAGEDOWN" -> KeyCodes.PAGE_DOWN;
            default -> {
                if (token.matches("F([1-9]|1[0-2])")) {
                    yield 290 + Integer.parseInt(token.substring(1)) - 1; // GLFW_KEY_F1 = 290
                }
                throw new IllegalArgumentException("Unknown key '" + token + "' in shortcut '" + whole + "'");
            }
        };
    }

    private static int normalizeKeyCode(int keyCode) {
        if (keyCode >= 'a' && keyCode <= 'z') return Character.toUpperCase(keyCode);
        return keyCode;
    }

    private static int normalizeModifiers(int modifiers) {
        return modifiers & KNOWN_MODIFIERS;
    }

    private static String buildShortcutText(int keyCode, int modifiers) {
        StringBuilder builder = new StringBuilder();
        appendModifier(builder, modifiers, KeyModifiers.CONTROL, "Ctrl");
        appendModifier(builder, modifiers, KeyModifiers.SHIFT, "Shift");
        appendModifier(builder, modifiers, KeyModifiers.ALT, "Alt");
        appendModifier(builder, modifiers, KeyModifiers.SUPER, "Super");
        if (!builder.isEmpty()) builder.append('+');
        builder.append(keyText(keyCode));
        return builder.toString();
    }

    private static void appendModifier(StringBuilder builder, int modifiers, int mask, String label) {
        if (!KeyModifiers.has(modifiers, mask)) return;
        if (!builder.isEmpty()) builder.append('+');
        builder.append(label);
    }

    private static String keyText(int keyCode) {
        return switch (keyCode) {
            case KeyCodes.ENTER, KeyCodes.KEYPAD_ENTER -> "Enter";
            case KeyCodes.TAB -> "Tab";
            case KeyCodes.ESCAPE -> "Esc";
            case KeyCodes.SPACE -> "Space";
            case KeyCodes.BACKSPACE -> "Backspace";
            case KeyCodes.DELETE -> "Delete";
            case KeyCodes.LEFT -> "Left";
            case KeyCodes.RIGHT -> "Right";
            case KeyCodes.UP -> "Up";
            case KeyCodes.DOWN -> "Down";
            case KeyCodes.PAGE_UP -> "Page Up";
            case KeyCodes.PAGE_DOWN -> "Page Down";
            case KeyCodes.HOME -> "Home";
            case KeyCodes.END -> "End";
            case KeyCodes.F2 -> "F2";
            default -> printableKeyText(keyCode);
        };
    }

    private static String printableKeyText(int keyCode) {
        if (keyCode >= 'A' && keyCode <= 'Z') return Character.toString((char) keyCode);
        if (keyCode >= '0' && keyCode <= '9') return Character.toString((char) keyCode);
        return "Key " + keyCode;
    }

    @AiDoc(section = "Matching", sectionOrder = 20, order = 10,
            summary = "Returns true if the normalized keyCode and modifiers match this binding.")
    public boolean matches(int keyCode, int modifiers) {
        return this.keyCode == normalizeKeyCode(keyCode)
                && this.modifiers == normalizeModifiers(modifiers);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof KeyBinding binding)) return false;
        return keyCode == binding.keyCode && modifiers == binding.modifiers;
    }

    @Override
    public int hashCode() {
        return Objects.hash(keyCode, modifiers);
    }

    @Override
    public String toString() {
        return shortcutText;
    }
}
