package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;
import dev.sixik.unigui.api.widget.Widget;

/**
 * Tracks the currently hovered widget and updates pointer hover transitions.
 */
@AiDoc(
        summary = "Service tracking which widget is currently under the pointer.",
        purpose = "Maintains hover state and dispatches hover enter/exit transitions when pointer hit targets change.",
        useWhen = {"Querying hovered state on widgets or updating hover from InputHandle."},
        criticalRules = {"Use `HoverManager.NONE` when hover tracking is unavailable."},
        related = {"InputHandle", "UIContext", "MouseCursor"}
)
@WikiPage(
        title = "HoverManager",
        slug = "hover-manager",
        category = "<key:core.input.category>",
        summary = "<key:hover.manager.summary>",
        order = 20)
@WikiSection(title = "<key:hover.manager.section.overview.title>", markdown = "<key:hover.manager.section.overview.body>", order = 10)
@WikiLink(label = "UIContext", target = "page:ui-context")
@WikiLink(label = "InputHandle", target = "page:input-handle")
public interface HoverManager {
    HoverManager NONE = new HoverManager() {
    };

    @AiDoc(section = "Hover State", sectionOrder = 10, order = 10,
            summary = "Returns the currently hovered widget, or null if none.")
    default Widget hoveredWidget() {
        return null;
    }

    @AiDoc(section = "Hover State", sectionOrder = 10, order = 20,
            summary = "Returns true if the given widget is currently hovered.")
    default boolean isHovered(Widget widget) {
        return widget != null && hoveredWidget() == widget;
    }

    @AiDoc(section = "Hover Updates", sectionOrder = 20, order = 10,
            summary = "Updates hover tracking to the specified widget at the given root and local pointer coordinates.")
    default void updateHover(Widget widget, float rootX, float rootY, float localX, float localY, int pointerId) {
    }

    @AiDoc(section = "Hover Updates", sectionOrder = 20, order = 20,
            summary = "Clears the current hover state.")
    default void clearHover() {
    }
}
