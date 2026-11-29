package dev.sixik.unigui.api.widget.render;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Semantic role of a visual widget.
 *
 * <p>A role describes the purpose of a widget rather than the shape of its surface. For example,
 * a checkbox may use a rectangular background, but that does not make it a regular button.</p>
 */
@AiDoc(
        summary = "Semantic widget role enum used to validate renderer-to-widget compatibility in WidgetRenderRegistry.",
        purpose = "Prevents mismatched custom renderers (e.g., applying a button renderer to a checkbox) while allowing UNSPECIFIED legacy compatibility.",
        useWhen = {"Specifying WidgetRender#role() or registering/resolving renderers in WidgetRenderRegistry."},
        related = {"WidgetRender", "WidgetRenderRegistry"}
)
public enum WidgetRole {
    /**
     * Compatible renderer with no declared semantic role.
     */
    UNSPECIFIED,
    BUTTON,
    CHECKBOX,
    RADIO_BUTTON,
    TOGGLE_BUTTON,
    TOGGLE_SWITCH,
    TOOL_BUTTON,
    ICON_BUTTON,
    HOLD_BUTTON,
    SLIDER,
    TEXT_INPUT,
    PANEL,
    POPUP,
    CANVAS,
    DISPLAY;

    /**
     * Checks whether a registered role is compatible with this expected role.
     * A legacy renderer with {@link #UNSPECIFIED} is accepted for transitional compatibility.
     */
    public boolean accepts(WidgetRole registeredRole) {
        return this == UNSPECIFIED
                || registeredRole == null
                || registeredRole == UNSPECIFIED
                || this == registeredRole;
    }
}
