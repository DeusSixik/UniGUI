package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

/**
 * Widget interaction state for which a {@link StylePack} or {@link Style} can define property overrides.
 *
 * <p>The state is selected by the widget itself before reading style values and building its
 * {@code RenderPlan}. If no override exists for the state, lookup typically falls back to
 * {@link #NORMAL}.</p>
 */
@AiDoc(
        summary = "Interaction and visual states used to look up per-state style property overrides.",
        purpose = "Allows a single `Style` or `StylePack` rule to vary colors, borders, and other properties across hover, press, focus, selection, and disabled states.",
        useWhen = {
                "Read a state-dependent property via `Style.get(key, state, fallback)`.",
                "Store a state override in `MutableStyle.put(key, state, value)` or XML `<State>`."
        },
        criticalRules = {
                "Widgets select the active `WidgetState` before resolving style properties.",
                "Lookups typically fall back to `NORMAL` when no override is defined for the requested state."
        },
        related = {"Style", "MutableStyle", "StylePack"})
@WikiPage(
        title = "WidgetState",
        slug = "widget-state",
        category = "<key:core.styling.category>",
        summary = "<key:widget.state.summary>",
        order = 70)
@WikiSection(title = "<key:widget.state.section.overview.title>", markdown = "<key:widget.state.section.overview.body>", order = 10)
@WikiLink(label = "Style", target = "page:style")
@WikiLink(label = "MutableStyle", target = "page:mutable-style")
@WikiLink(label = "StylePack", target = "page:style-pack")
public enum WidgetState {
    /**
     * Default state with no active interaction.
     */
    NORMAL,
    /**
     * Pointer is hovering over the widget.
     */
    HOVERED,
    /**
     * Widget is pressed or in the pressed phase of interaction.
     */
    PRESSED,
    /**
     * Widget is disabled and should not respond to input.
     */
    DISABLED,
    /**
     * Widget holds keyboard focus.
     */
    FOCUSED,
    /**
     * Widget or row is selected.
     */
    SELECTED,
    /**
     * Checked state for checkbox, radio, or toggle controls.
     */
    CHECKED
}