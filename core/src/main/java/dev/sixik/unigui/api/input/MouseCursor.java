package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Standard mouse cursor shapes supported by UI backends.
 */
@AiDoc(
        summary = "Standard mouse cursor shapes exposed by UniGUI backends.",
        purpose = "Lets widgets request a consistent cursor shape (pointer, text, resize handles) independent of the windowing library.",
        useWhen = {"Returning a cursor shape from Widget.cursor() or applying a cursor in a host backend."},
        related = {"InputHandle", "HoverManager"}
)
public enum MouseCursor {
    DEFAULT,
    POINTER,
    TEXT,
    CROSSHAIR,
    RESIZE_HORIZONTAL,
    RESIZE_VERTICAL,
    /**
     * Diagonal resize along the northwest-southeast axis (top-left and bottom-right corners).
     */
    RESIZE_NWSE,
    /**
     * Diagonal resize along the northeast-southwest axis (top-right and bottom-left corners).
     */
    RESIZE_NESW
}
