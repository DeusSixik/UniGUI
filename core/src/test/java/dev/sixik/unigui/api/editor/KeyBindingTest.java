package dev.sixik.unigui.api.editor;

import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class KeyBindingTest {
    @Test
    void chordsMatchOnlyTheExactModifiers() {
        KeyBinding save = KeyBinding.parse("Ctrl+S");
        assertTrue(save.matches(KeyCodes.S, KeyModifiers.CONTROL));
        assertFalse(save.matches(KeyCodes.S, 0));
        assertFalse(save.matches(KeyCodes.S, KeyModifiers.CONTROL | KeyModifiers.SHIFT), "extra modifier");
        assertFalse(save.matches(KeyCodes.A, KeyModifiers.CONTROL));

        KeyBinding redo = KeyBinding.parse("ctrl + shift + z");
        assertTrue(redo.matches(KeyCodes.Z, KeyModifiers.CONTROL | KeyModifiers.SHIFT));
        assertFalse(redo.matches(KeyCodes.Z, KeyModifiers.CONTROL));
    }

    @Test
    void namedAndFunctionKeysAreRecognised() {
        assertTrue(KeyBinding.parse("Delete").matches(KeyCodes.DELETE, 0));
        assertTrue(KeyBinding.parse("Del").matches(KeyCodes.DELETE, 0));
        assertTrue(KeyBinding.parse("Alt+Enter").matches(KeyCodes.ENTER, KeyModifiers.ALT));
        assertTrue(KeyBinding.parse("F5").matches(294, 0), "GLFW_KEY_F5");
        assertTrue(KeyBinding.parse("Ctrl+1").matches('1', KeyModifiers.CONTROL));
        assertTrue(KeyBinding.parse("Cmd+Up").matches(KeyCodes.UP, KeyModifiers.SUPER));
    }

    @Test
    void mistakesAreRejectedWithTheOffendingText() {
        assertThrows(IllegalArgumentException.class, () -> KeyBinding.parse(""));
        assertThrows(IllegalArgumentException.class, () -> KeyBinding.parse("Ctrl"));
        assertThrows(IllegalArgumentException.class, () -> KeyBinding.parse("Ctrl+S+D"));
        IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
                () -> KeyBinding.parse("Ctrl+Banana"));
        assertTrue(unknown.getMessage().contains("Banana".toUpperCase()), unknown.getMessage());
        assertThrows(IllegalArgumentException.class, () -> KeyBinding.parse("F13"));
        assertThrows(IllegalArgumentException.class, () -> KeyBinding.parse("Ctrl++S"));
    }
}
