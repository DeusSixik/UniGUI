package dev.sixik.unigui.api.selection;

import dev.sixik.unigui.api.docs.*;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collections;
import java.util.List;

/**
 * Index-based selection model supporting single and multiple selection modes with an anchor index.
 */
@AiDoc(
        summary = "Mutable index selection model supporting single/multiple modes, range selection, and list mutation shifts.",
        purpose = "Manages selected item indices and anchor tracking for lists, tables, and virtualized views.",
        useWhen = {"Tracking selected row or item indices in list/table widgets or editor views."},
        criticalRules = {
                "Call `shiftForInsert`, `shiftForRemove`, or `retainWithin` when the underlying item collection changes.",
                "`selectedIndex()` returns `-1` when nothing is selected."
        },
        related = {"SelectionMode"}
)
@WikiPage(
        title = "IndexSelectionModel",
        slug = "index-selection-model",
        category = "<key:core.selection.category>",
        summary = "<key:index.selection.model.summary>",
        order = 10)
@WikiSection(title = "<key:index.selection.model.section.overview.title>", markdown = "<key:index.selection.model.section.overview.body>", order = 10)
@WikiExample(title = "<key:index.selection.model.example.basic.title>", code = "<key:index.selection.model.example.basic.code>", order = 10)
@WikiLink(label = "VirtualListView", target = "page:virtual-list-view")
@WikiLink(label = "VirtualTableView", target = "page:virtual-table-view")
public final class IndexSelectionModel {
    private final IntLinkedOpenHashSet selected = new IntLinkedOpenHashSet();
    private SelectionMode mode = SelectionMode.SINGLE;
    private int anchorIndex = -1;
    private List<Integer> selectedIndicesView = Collections.emptyList();
    private boolean selectedIndicesDirty = true;

    public SelectionMode mode() {
        return mode;
    }

    @AiDoc(section = "Configuration", sectionOrder = 10, order = 10,
            summary = "Sets the selection mode (SINGLE or MULTIPLE), collapsing selection to the first item if switching to SINGLE.")
    public IndexSelectionModel mode(SelectionMode mode) {
        SelectionMode normalized = mode == null ? SelectionMode.SINGLE : mode;
        if (this.mode == normalized) return this;
        this.mode = normalized;
        if (normalized == SelectionMode.SINGLE && selected.size() > 1) {
            int first = selectedIndex();
            selected.clear();
            if (first >= 0) {
                selected.add(first);
            }
            markSelectedIndicesDirty();
        }
        return this;
    }

    public int anchorIndex() {
        return anchorIndex;
    }

    @AiDoc(section = "Queries", sectionOrder = 20, order = 10,
            summary = "Returns the first selected index, or -1 if the selection is empty.")
    public int selectedIndex() {
        return selected.isEmpty() ? -1 : selected.iterator().nextInt();
    }

    @AiDoc(section = "Queries", sectionOrder = 20, order = 20,
            summary = "Returns an unmodifiable view of all currently selected indices in insertion order.")
    public List<Integer> selectedIndices() {
        if (selectedIndicesDirty) {
            if (selected.isEmpty()) {
                selectedIndicesView = Collections.emptyList();
            } else {
                List<Integer> indices = new ObjectArrayList<>(selected.size());
                IntIterator iterator = selected.iterator();
                while (iterator.hasNext()) {
                    indices.add(iterator.nextInt());
                }
                selectedIndicesView = Collections.unmodifiableList(indices);
            }
            selectedIndicesDirty = false;
        }
        return selectedIndicesView;
    }

    @AiDoc(section = "Queries", sectionOrder = 20, order = 30,
            summary = "Returns true if the given index is currently selected.")
    public boolean isSelected(int index) {
        return selected.contains(index);
    }

    @AiDoc(section = "Selection Mutation", sectionOrder = 30, order = 10,
            summary = "Replaces the current selection with a single index, or clears selection if negative.")
    public boolean select(int index) {
        if (index < 0) return clear();
        boolean changed = selected.size() != 1 || !selected.contains(index);
        anchorIndex = index;
        if (!changed) return false;
        selected.clear();
        selected.add(index);
        markSelectedIndicesDirty();
        return true;
    }

    @AiDoc(section = "Selection Mutation", sectionOrder = 30, order = 20,
            summary = "Toggles the given index in MULTIPLE mode, or selects it in SINGLE mode.")
    public boolean toggle(int index) {
        if (index < 0) return false;
        if (mode == SelectionMode.SINGLE) {
            return select(index);
        }
        if (!selected.remove(index)) {
            selected.add(index);
        }
        anchorIndex = index;
        markSelectedIndicesDirty();
        return true;
    }

    @AiDoc(section = "Selection Mutation", sectionOrder = 30, order = 30,
            summary = "Selects the contiguous range between anchorIndex and the given index in MULTIPLE mode.")
    public boolean selectRange(int index) {
        if (index < 0) return clear();
        if (mode == SelectionMode.SINGLE || anchorIndex < 0) {
            return select(index);
        }
        IntLinkedOpenHashSet next = new IntLinkedOpenHashSet();
        int start = Math.min(anchorIndex, index);
        int end = Math.max(anchorIndex, index);
        for (int current = start; current <= end; current++) {
            next.add(current);
        }
        return replace(next);
    }

    @AiDoc(section = "Selection Mutation", sectionOrder = 30, order = 40,
            summary = "Clears all selected indices and resets the anchor index to -1.")
    public boolean clear() {
        anchorIndex = -1;
        if (selected.isEmpty()) return false;
        selected.clear();
        markSelectedIndicesDirty();
        return true;
    }

    @AiDoc(section = "Model Synchronization", sectionOrder = 40, order = 10,
            summary = "Removes any selected indices outside [0, count) and adjusts the anchor if needed.")
    public boolean retainWithin(int count) {
        int maxExclusive = Math.max(0, count);
        boolean changed = false;
        IntIterator iterator = selected.iterator();
        while (iterator.hasNext()) {
            int index = iterator.nextInt();
            if (index < 0 || index >= maxExclusive) {
                iterator.remove();
                changed = true;
            }
        }
        if (anchorIndex >= maxExclusive) {
            anchorIndex = selected.isEmpty() ? -1 : selected.iterator().nextInt();
        }
        if (changed) {
            markSelectedIndicesDirty();
        }
        return changed;
    }

    /**
     * Shifts selected indices after inserting items into the underlying model.
     *
     * <p>Every index {@code i >= index} becomes {@code i + count}; the anchor index is shifted
     * by the same rule. Selection order is preserved.</p>
     *
     * @param index index of the first inserted item
     * @param count number of inserted items; non-positive values do nothing
     * @return {@code true} if the set of selected indices changed
     */
    @AiDoc(section = "Model Synchronization", sectionOrder = 40, order = 20,
            summary = "Shifts selected indices and anchor right after inserting items into the model.")
    public boolean shiftForInsert(int index, int count) {
        if (count <= 0) return false;
        if (anchorIndex >= index) {
            anchorIndex += count;
        }
        if (selected.isEmpty()) return false;
        IntLinkedOpenHashSet shifted = new IntLinkedOpenHashSet(selected.size());
        boolean changed = false;
        IntIterator iterator = selected.iterator();
        while (iterator.hasNext()) {
            int current = iterator.nextInt();
            if (current >= index) {
                current += count;
                changed = true;
            }
            shifted.add(current);
        }
        if (!changed) return false;
        selected.clear();
        selected.addAll(shifted);
        markSelectedIndicesDirty();
        return true;
    }

    /**
     * Updates selection after removing a range of items from the underlying model.
     *
     * <p>Indices inside {@code [index, index + count)} are removed, and indices to the right of
     * the range are shifted left by {@code count}. An anchor inside the removed range resets to
     * the first remaining selected index.</p>
     *
     * @param index index of the first removed item
     * @param count number of removed items; non-positive values do nothing
     * @return {@code true} if the set of selected indices changed
     */
    @AiDoc(section = "Model Synchronization", sectionOrder = 40, order = 30,
            summary = "Removes deleted indices and shifts subsequent indices left after model removals.")
    public boolean shiftForRemove(int index, int count) {
        if (count <= 0) return false;
        int end = index + count;
        boolean anchorRemoved = anchorIndex >= index && anchorIndex < end;
        if (anchorIndex >= end) {
            anchorIndex -= count;
        }
        boolean changed = false;
        if (!selected.isEmpty()) {
            IntLinkedOpenHashSet shifted = new IntLinkedOpenHashSet(selected.size());
            IntIterator iterator = selected.iterator();
            while (iterator.hasNext()) {
                int current = iterator.nextInt();
                if (current >= index && current < end) {
                    changed = true;
                    continue;
                }
                if (current >= end) {
                    current -= count;
                    changed = true;
                }
                shifted.add(current);
            }
            if (changed) {
                selected.clear();
                selected.addAll(shifted);
                markSelectedIndicesDirty();
            }
        }
        if (anchorRemoved) {
            anchorIndex = selected.isEmpty() ? -1 : selected.iterator().nextInt();
        }
        return changed;
    }

    private boolean replace(IntLinkedOpenHashSet nextSelection) {
        if (selected.equals(nextSelection)) return false;
        selected.clear();
        IntIterator iterator = nextSelection.iterator();
        while (iterator.hasNext()) {
            int index = iterator.nextInt();
            if (index >= 0) {
                selected.add(index);
                if (mode == SelectionMode.SINGLE) break;
            }
        }
        markSelectedIndicesDirty();
        return true;
    }

    private void markSelectedIndicesDirty() {
        selectedIndicesDirty = true;
    }
}
