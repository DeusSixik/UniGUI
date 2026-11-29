package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.docs.*;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Keyboard state for the current UI context.
 *
 * <p>Routed {@code KeyPressedEvent}/{@code KeyReleasedEvent} work well for discrete actions, while
 * game-style controls inside UI require polling: each {@code tick(...)} asks whether a key is
 * held down. This class tracks both kinds of state:</p>
 *
 * <ul>
 *     <li>{@link #isDown(int)} — the key is currently held down;</li>
 *     <li>{@link #wasPressed(int)} — the key was pressed since the previous UI frame;</li>
 *     <li>{@link #wasReleased(int)} — the key was released since the previous UI frame.</li>
 * </ul>
 *
 * <p>The backend updates state from native input callbacks and calls {@link #endFrame()} at the
 * end of each frame so one-shot edge flags do not repeat indefinitely. If a key is quickly pressed
 * and released between two frames, the next tick sees both {@code wasPressed} and
 * {@code wasReleased}, while {@code isDown} is already {@code false}.</p>
 */
@AiDoc(
        summary = "Per-context polled keyboard state tracking held keys and single-frame press/release edges.",
        purpose = "Supports continuous key polling inside Widget.tick(FrameContext) alongside routed key events.",
        useWhen = {"Checking held keys or frame-level key transitions during tick updates."},
        criticalRules = {
                "The host runtime must call `endFrame()` at the end of every UI frame to clear `wasPressed`/`wasReleased` flags.",
                "Use `KeyboardState.NONE` when keyboard input is unsupported; it safely ignores all mutations."
        },
        related = {"UIContext", "InputHandle", "KeyCodes"}
)
@WikiPage(
        title = "KeyboardState",
        slug = "keyboard-state",
        category = "<key:core.input.category>",
        summary = "<key:keyboard.state.summary>",
        order = 30)
@WikiSection(title = "<key:keyboard.state.section.overview.title>", markdown = "<key:keyboard.state.section.overview.body>", order = 10)
@WikiExample(title = "<key:keyboard.state.example.basic.title>", code = "<key:keyboard.state.example.basic.code>", order = 10)
@WikiLink(label = "UIContext", target = "page:ui-context")
@WikiLink(label = "InputHandle", target = "page:input-handle")
public class KeyboardState {
    /**
     * No-op state for minimal runtimes without keyboard input.
     */
    public static final KeyboardState NONE = new KeyboardState(false);

    private final Set<Integer> downKeys = new HashSet<>();
    private final Set<Integer> pressedKeys = new HashSet<>();
    private final Set<Integer> releasedKeys = new HashSet<>();
    private final boolean mutable;

    /**
     * Creates a standard mutable keyboard state.
     */
    public KeyboardState() {
        this(true);
    }

    private KeyboardState(boolean mutable) {
        this.mutable = mutable;
    }

    private static boolean validKey(int keyCode) {
        return keyCode >= 0;
    }

    /**
     * Marks a key as pressed.
     *
     * <p>Repeated native key-repeat events do not produce a new {@link #wasPressed(int)} edge
     * while the key is already down.</p>
     *
     * @param keyCode backend key code, typically a GLFW or Minecraft key code
     */
    @AiDoc(section = "State Updates", sectionOrder = 10, order = 10,
            summary = "Records a key press and sets the frame pressed edge if the key was not already down.")
    public void press(int keyCode) {
        if (!mutable || !validKey(keyCode)) return;
        if (downKeys.add(keyCode)) {
            pressedKeys.add(keyCode);
        }
    }

    /**
     * Marks a key as released.
     *
     * @param keyCode backend key code, typically a GLFW or Minecraft key code
     */
    @AiDoc(section = "State Updates", sectionOrder = 10, order = 20,
            summary = "Records a key release and sets the frame released edge if the key was down.")
    public void release(int keyCode) {
        if (!mutable || !validKey(keyCode)) return;
        if (downKeys.remove(keyCode)) {
            releasedKeys.add(keyCode);
        }
    }

    /**
     * Checks whether a key is currently held down.
     *
     * @param keyCode key code
     * @return {@code true} if the key is in the down state
     */
    @AiDoc(section = "Polling Queries", sectionOrder = 20, order = 10,
            summary = "Returns true while the specified key is held down.")
    public boolean isDown(int keyCode) {
        return validKey(keyCode) && downKeys.contains(keyCode);
    }

    /**
     * Checks whether a key was pressed since the last frame.
     *
     * @param keyCode key code
     * @return {@code true} only until the next {@link #endFrame()}
     */
    @AiDoc(section = "Polling Queries", sectionOrder = 20, order = 20,
            summary = "Returns true if the key transitioned to down during the current frame.")
    public boolean wasPressed(int keyCode) {
        return validKey(keyCode) && pressedKeys.contains(keyCode);
    }

    /**
     * Checks whether a key was released since the last frame.
     *
     * @param keyCode key code
     * @return {@code true} only until the next {@link #endFrame()}
     */
    @AiDoc(section = "Polling Queries", sectionOrder = 20, order = 30,
            summary = "Returns true if the key transitioned to up during the current frame.")
    public boolean wasReleased(int keyCode) {
        return validKey(keyCode) && releasedKeys.contains(keyCode);
    }

    /**
     * Checks whether any of the given keys is currently held down.
     *
     * @param keyCodes key codes to check
     * @return {@code true} if at least one key is down
     */
    public boolean isAnyDown(int... keyCodes) {
        if (keyCodes == null) return false;
        for (int keyCode : keyCodes) {
            if (isDown(keyCode)) return true;
        }
        return false;
    }

    /**
     * Checks whether all of the given keys are currently held down.
     *
     * @param keyCodes key codes to check
     * @return {@code true} if every key is down
     */
    public boolean areAllDown(int... keyCodes) {
        if (keyCodes == null || keyCodes.length == 0) return false;
        for (int keyCode : keyCodes) {
            if (!isDown(keyCode)) return false;
        }
        return true;
    }

    /**
     * @return number of currently held keys
     */
    public int downCount() {
        return downKeys.size();
    }

    /**
     * @return immutable snapshot of currently held key codes
     */
    public Set<Integer> downKeys() {
        return downKeys.isEmpty() ? Set.of() : Collections.unmodifiableSet(new HashSet<>(downKeys));
    }

    /**
     * Clears one-shot pressed/released edge flags at the end of a UI frame.
     */
    @AiDoc(section = "Lifecycle", sectionOrder = 30, order = 10,
            summary = "Clears per-frame pressed and released edge sets at the end of a UI frame.")
    public void endFrame() {
        if (!mutable) return;
        pressedKeys.clear();
        releasedKeys.clear();
    }

    /**
     * Resets all state, for example when closing a screen or losing input focus.
     */
    @AiDoc(section = "Lifecycle", sectionOrder = 30, order = 20,
            summary = "Clears all down, pressed, and released key states.")
    public void clear() {
        if (!mutable) return;
        downKeys.clear();
        pressedKeys.clear();
        releasedKeys.clear();
    }
}