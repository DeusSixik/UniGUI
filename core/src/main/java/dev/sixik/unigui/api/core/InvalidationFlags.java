package dev.sixik.unigui.api.core;

import dev.sixik.unigui.api.docs.*;

/**
 * Bit flags used by a widget to notify the runtime which parts of its state must be recomputed.
 *
 * <p>Invalidation is split by cost. Changing text or dimensions typically requires layout,
 * changing color only requires visual invalidation, and updating a texture or atlas requires the
 * texture path. Flags can be combined with bitwise OR.</p>
 *
 * <pre>{@code
 * widget.invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
 * if (InvalidationFlags.has(widget.invalidationFlags(), InvalidationFlags.LAYOUT)) {
 *     // Measure/arrange must be re-run.
 * }
 * }</pre>
 */
@AiDoc(
        summary = "Bitmask flags indicating which widget state layers (layout, visual, texture) require recalculation.",
        purpose = "Minimizes per-frame work by separating expensive layout passes from visual or texture-only updates.",
        useWhen = {"Invalidating a widget after property changes or inspecting pending invalidation bits."},
        criticalRules = {
                "Combine flags with bitwise OR (`|`) and test with `InvalidationFlags.has(flags, flag)`.",
                "Use `VISUAL` for color/opacity changes and reserve `LAYOUT` for changes affecting size or child placement."
        },
        related = {"UIContext", "Widget"}
)
@WikiPage(
        title = "InvalidationFlags",
        slug = "invalidation-flags",
        category = "<key:core.runtime.category>",
        summary = "<key:invalidation.flags.summary>",
        order = 50)
@WikiSection(title = "<key:invalidation.flags.section.overview.title>", markdown = "<key:invalidation.flags.section.overview.body>", order = 10)
@WikiExample(title = "<key:invalidation.flags.example.basic.title>", code = "<key:invalidation.flags.example.basic.code>", order = 10)
@WikiLink(label = "WidgetBase", target = "page:widget-base")
@WikiLink(label = "UIContext", target = "page:ui-context")
public final class InvalidationFlags {
    /**
     * No recalculations requested.
     */
    public static final int NONE = 0;

    /**
     * Measure and arrange must be re-run for the widget or subtree.
     */
    public static final int LAYOUT = 1;

    /**
     * Visual representation must be rebuilt without necessarily running layout.
     */
    public static final int VISUAL = 1 << 1;

    /**
     * Texture-dependent resources or cached texture state must be updated.
     */
    public static final int TEXTURE = 1 << 2;

    /**
     * Full invalidation of layout, visual, and texture paths.
     */
    public static final int ALL = LAYOUT | VISUAL | TEXTURE;

    private InvalidationFlags() {
    }

    /**
     * Checks whether a specific flag is set in a bitmask.
     *
     * @param flags bitmask of invalidation flags
     * @param flag  flag or combination of flags to test
     * @return {@code true} if all bits of {@code flag} are present in {@code flags}
     */
    @AiDoc(section = "Helpers", sectionOrder = 10, order = 10,
            summary = "Tests whether all bits of a given flag mask are set in the provided bitmask.")
    public static boolean has(int flags, int flag) {
        return (flags & flag) == flag;
    }
}