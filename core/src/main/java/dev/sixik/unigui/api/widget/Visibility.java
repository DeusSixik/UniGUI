package dev.sixik.unigui.api.widget;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

/**
 * Participation mode of a widget in the layout, render, input, and focus pipelines.
 *
 * <p>Visibility is broader than a plain boolean. Sometimes a control must be hidden visually while
 * keeping its reserved space in layout, and other times it must be removed from the flow
 * completely. This enum captures both scenarios so the layout engine and input system make
 * consistent decisions.</p>
 *
 * @see Widget#visibility()
 * @see Widget#visible()
 */
@AiDoc(
        summary = "Widget participation mode controlling layout space, rendering, and input/focus handling (VISIBLE, HIDDEN, COLLAPSED).",
        purpose = "Distinguishes between hiding a widget visually while preserving its layout footprint (HIDDEN) and excluding it completely (COLLAPSED).",
        useWhen = {"Toggling widget visibility via Widget.visibility(...) or inspecting layout/input eligibility."},
        related = {"Widget"}
)
@WikiPage(
        title = "Visibility",
        slug = "visibility",
        category = "<key:widget.base.category>",
        summary = "<key:visibility.summary>",
        order = 50)
@WikiSection(title = "<key:visibility.section.overview.title>", markdown = "<key:visibility.section.overview.body>", order = 10)
@WikiLink(label = "Widget", target = "page:widget")
@WikiLink(label = "WidgetBase", target = "page:widget-base")
public enum Visibility {
    /**
     * The widget is measured, arranged, rendered, and eligible to receive input and focus.
     */
    VISIBLE,

    /**
     * The widget keeps its space in layout, but is neither rendered nor able to receive input/focus.
     */
    HIDDEN,

    /**
     * The widget is excluded from layout, not rendered, and cannot receive input/focus.
     */
    COLLAPSED
}