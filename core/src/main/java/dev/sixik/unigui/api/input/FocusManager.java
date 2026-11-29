package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.widget.Widget;

/**
 * Manages keyboard focus and tab/directional navigation within a widget tree.
 */
@AiDoc(
        summary = "Service managing keyboard focus state and tab/directional focus traversal across a widget tree.",
        purpose = "Tracks the currently focused widget and provides programmatic, tab-order, and directional focus navigation.",
        useWhen = {"Querying or changing keyboard focus from widgets or InputHandle."},
        criticalRules = {"Use `FocusManager.NONE` in runtimes without focus tracking instead of returning null."},
        related = {"InputHandle", "FocusDirection", "UIContext"}
)
@WikiPage(
        title = "FocusManager",
        slug = "focus-manager",
        category = "<key:core.input.category>",
        summary = "<key:focus.manager.summary>",
        order = 10)
@WikiSection(title = "<key:focus.manager.section.overview.title>", markdown = "<key:focus.manager.section.overview.body>", order = 10)
@WikiExample(title = "<key:focus.manager.example.basic.title>", code = "<key:focus.manager.example.basic.code>", order = 10)
@WikiLink(label = "UIContext", target = "page:ui-context")
@WikiLink(label = "InputHandle", target = "page:input-handle")
@WikiLink(label = "HoverManager", target = "page:hover-manager")
public interface FocusManager {
    FocusManager NONE = new FocusManager() {
    };

    @AiDoc(section = "Focus State", sectionOrder = 10, order = 10,
            summary = "Returns the currently focused widget, or null if none is focused.")
    default Widget focusedWidget() {
        return null;
    }

    @AiDoc(section = "Focus State", sectionOrder = 10, order = 20,
            summary = "Returns true if the specified widget currently holds keyboard focus.")
    default boolean isFocused(Widget widget) {
        return widget != null && focusedWidget() == widget;
    }

    @AiDoc(section = "Focus Control", sectionOrder = 20, order = 10,
            summary = "Requests keyboard focus for the specified widget, or clears focus if null.")
    default void requestFocus(Widget widget) {
    }

    @AiDoc(section = "Focus Control", sectionOrder = 20, order = 20,
            summary = "Clears keyboard focus so no widget is focused.")
    default void clearFocus() {
        requestFocus(null);
    }

    @AiDoc(section = "Navigation", sectionOrder = 30, order = 10,
            summary = "Moves focus to the next focusable widget in tab order.")
    default boolean focusNext(Widget root) {
        return moveFocus(root, 1);
    }

    @AiDoc(section = "Navigation", sectionOrder = 30, order = 20,
            summary = "Moves focus to the previous focusable widget in tab order.")
    default boolean focusPrevious(Widget root) {
        return moveFocus(root, -1);
    }

    default boolean moveFocus(Widget root, int direction) {
        return false;
    }

    @AiDoc(section = "Navigation", sectionOrder = 30, order = 30,
            summary = "Moves focus to the nearest focusable widget in the given geometric direction.")
    default boolean focusDirectional(Widget root, FocusDirection direction) {
        return false;
    }

    default boolean focusUp(Widget root) {
        return focusDirectional(root, FocusDirection.UP);
    }

    default boolean focusDown(Widget root) {
        return focusDirectional(root, FocusDirection.DOWN);
    }

    default boolean focusLeft(Widget root) {
        return focusDirectional(root, FocusDirection.LEFT);
    }

    default boolean focusRight(Widget root) {
        return focusDirectional(root, FocusDirection.RIGHT);
    }
}
