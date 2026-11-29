package dev.sixik.unigui.api.virtualization;

import dev.sixik.unigui.api.docs.*;

/**
 * Computes the visible item index range and item offsets for a fixed-height vertical or horizontal list.
 */
@AiDoc(
        summary = "Fixed-extent row virtualizer calculating visible index ranges with configurable overscan.",
        purpose = "Limits widget creation and layout/rendering work to items intersecting the current viewport plus overscan.",
        useWhen = {"Rendering large lists or tables where every row has the same extent."},
        criticalRules = {
                "`itemExtent` is clamped to at least `1.0f` (default `18.0f` if non-finite).",
                "`scrollOffset` is automatically clamped to `[0, maxScrollOffset()]` whenever itemCount, itemExtent, or viewportExtent changes."
        },
        related = {"VirtualRange"}
)
@WikiPage(
        title = "FixedRowVirtualizer",
        slug = "fixed-row-virtualizer",
        category = "<key:core.virtualization.category>",
        summary = "<key:fixed.row.virtualizer.summary>",
        order = 10)
@WikiSection(title = "<key:fixed.row.virtualizer.section.overview.title>", markdown = "<key:fixed.row.virtualizer.section.overview.body>", order = 10)
@WikiExample(title = "<key:fixed.row.virtualizer.example.basic.title>", code = "<key:fixed.row.virtualizer.example.basic.code>", order = 10)
@WikiLink(label = "VirtualListView", target = "page:virtual-list-view")
@WikiLink(label = "VirtualTableView", target = "page:virtual-table-view")
public final class FixedRowVirtualizer {
    private int itemCount;
    private float itemExtent = 18.0f;
    private int overscan = 1;
    private float scrollOffset;
    private float viewportExtent;
    private VirtualRange visibleRange = VirtualRange.EMPTY;

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public int itemCount() {
        return itemCount;
    }

    @AiDoc(section = "Configuration", sectionOrder = 10, order = 10,
            summary = "Sets the total number of items, clamps scrollOffset, and recomputes visibleRange.")
    public FixedRowVirtualizer itemCount(int itemCount) {
        int normalized = Math.max(0, itemCount);
        if (this.itemCount == normalized) return this;
        this.itemCount = normalized;
        scrollOffset = clamp(scrollOffset, 0.0f, maxScrollOffset());
        updateVisibleRange();
        return this;
    }

    public float itemExtent() {
        return itemExtent;
    }

    @AiDoc(section = "Configuration", sectionOrder = 10, order = 20,
            summary = "Sets the uniform extent of each item in logical pixels and recomputes visibleRange.")
    public FixedRowVirtualizer itemExtent(float itemExtent) {
        float normalized = Float.isFinite(itemExtent) ? Math.max(1.0f, itemExtent) : 18.0f;
        if (this.itemExtent == normalized) return this;
        this.itemExtent = normalized;
        scrollOffset = clamp(scrollOffset, 0.0f, maxScrollOffset());
        updateVisibleRange();
        return this;
    }

    public int overscan() {
        return overscan;
    }

    @AiDoc(section = "Configuration", sectionOrder = 10, order = 30,
            summary = "Sets the number of extra off-screen items to keep materialized on each side of the viewport.")
    public FixedRowVirtualizer overscan(int overscan) {
        int normalized = Math.max(0, overscan);
        if (this.overscan == normalized) return this;
        this.overscan = normalized;
        updateVisibleRange();
        return this;
    }

    public float scrollOffset() {
        return scrollOffset;
    }

    @AiDoc(section = "Viewport & Scroll", sectionOrder = 20, order = 10,
            summary = "Updates the scroll offset (clamped to [0, maxScrollOffset()]) and recomputes visibleRange.")
    public FixedRowVirtualizer scrollOffset(float scrollOffset) {
        float normalized = clamp(scrollOffset, 0.0f, maxScrollOffset());
        if (this.scrollOffset == normalized) return this;
        this.scrollOffset = normalized;
        updateVisibleRange();
        return this;
    }

    public float viewportExtent() {
        return viewportExtent;
    }

    @AiDoc(section = "Viewport & Scroll", sectionOrder = 20, order = 20,
            summary = "Sets the visible viewport extent, clamps scrollOffset, and recomputes visibleRange.")
    public FixedRowVirtualizer viewportExtent(float viewportExtent) {
        float normalized = Float.isFinite(viewportExtent) ? Math.max(0.0f, viewportExtent) : 0.0f;
        if (this.viewportExtent == normalized) return this;
        this.viewportExtent = normalized;
        scrollOffset = clamp(scrollOffset, 0.0f, maxScrollOffset());
        updateVisibleRange();
        return this;
    }

    @AiDoc(section = "Queries", sectionOrder = 30, order = 10,
            summary = "Returns the total extent of all items (`itemCount * itemExtent`).")
    public float contentExtent() {
        return itemCount * itemExtent;
    }

    @AiDoc(section = "Queries", sectionOrder = 30, order = 20,
            summary = "Returns the maximum valid scroll offset (`max(0, contentExtent - viewportExtent)`).")
    public float maxScrollOffset() {
        return Math.max(0.0f, contentExtent() - viewportExtent);
    }

    @AiDoc(section = "Queries", sectionOrder = 30, order = 30,
            summary = "Returns the currently visible index range including overscan.")
    public VirtualRange visibleRange() {
        return visibleRange;
    }

    public int firstVisibleIndex() {
        return visibleRange.firstIndex();
    }

    public int lastVisibleIndexExclusive() {
        return visibleRange.lastIndexExclusive();
    }

    public int visibleCount() {
        return visibleRange.count();
    }

    @AiDoc(section = "Queries", sectionOrder = 30, order = 40,
            summary = "Returns the viewport-relative offset of the item at the given index.")
    public float itemOffset(int index) {
        return index * itemExtent - scrollOffset;
    }

    private void updateVisibleRange() {
        if (itemCount == 0) {
            visibleRange = VirtualRange.EMPTY;
            return;
        }

        int first = clampIndex((int) Math.floor(scrollOffset / itemExtent) - overscan);
        int visibleItems = (int) Math.ceil(viewportExtent / itemExtent) + overscan * 2 + 1;
        int last = Math.min(itemCount, first + Math.max(0, visibleItems));
        visibleRange = new VirtualRange(first, last);
    }

    private int clampIndex(int index) {
        return Math.max(0, Math.min(itemCount, index));
    }
}
