package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.docs.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Bounded Undo/Redo history for edits that have already been applied on the UI thread.
 */
@AiDoc(summary = "Bounded undo and redo for applied editor operations.",
        purpose = "Apply an operation to the model before calling recordApplied. Supply paired undo and redo callbacks, optionally with an availability predicate for removed targets. Group live edits into a single record when the gesture or field edit completes. The history is intended for UI-thread use.",
        related = {"EditorInspector", "SceneTransformHistory"})
@WikiPage(title = "EditorHistory", slug = "editor-history", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.editor-history.summary>", order = 90)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.editor-history.overview>", order = 10)
@WikiLink(label = "EditorInspector", target = "page:editor-inspector")
@WikiLink(label = "SceneTransformHistory", target = "page:scene-transform-history")
public final class EditorHistory {
    /**
     * Maximum number of retained edits.
     */
    private final int capacity;
    /**
     * Edits in chronological order.
     */
    private final List<Edit> edits = new ArrayList<>();
    /**
     * Index of the first unapplied edit.
     */
    private int cursor;
    /**
     * Whether an edit action is currently running.
     */
    private boolean applying;

    /**
     * Creates an empty history with a retention limit.
     *
     * @param capacity maximum number of retained edits
     * @throws IllegalArgumentException if the capacity is less than one
     */
    public EditorHistory(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("History capacity must be positive");
        this.capacity = capacity;
    }

    /**
     * Records an edit without running its actions. Drops the redo branch and, at capacity, the oldest edit.
     *
     * @param undo action restoring the previous state
     * @param redo action restoring the edited state
     * @throws IllegalStateException if an Undo or Redo action is currently running
     */
    public void recordApplied(Runnable undo, Runnable redo) {
        recordApplied(undo, redo, () -> true);
    }

    /**
     * Records an applied edit whose targets may be removed independently from this history.
     * Undo and Redo skip edits whose availability predicate returns false.
     *
     * @param undo      action restoring the previous state
     * @param redo      action restoring the edited state
     * @param available side-effect-free predicate that remains false once an edit becomes unavailable
     * @throws IllegalStateException if an Undo or Redo action is currently running
     */
    @WikiMethod(order = 10, summary = "Stores an applied operation and checks its availability before replay.")
    @AiDoc(order = 10, summary = "Stores an applied operation and checks its availability before replay.")
    public void recordApplied(Runnable undo, Runnable redo, BooleanSupplier available) {
        if (applying) throw new IllegalStateException("Cannot record an edit while applying history");
        Edit edit = new Edit(Objects.requireNonNull(undo, "undo"), Objects.requireNonNull(redo, "redo"),
                Objects.requireNonNull(available, "available"));
        edits.subList(cursor, edits.size()).clear();
        if (edits.size() == capacity) edits.remove(0);
        edits.add(edit);
        cursor = edits.size();
    }

    /**
     * Checks for an available Undo entry.
     *
     * @return whether a previous state can be restored
     */
    public boolean canUndo() {
        return !applying && find(cursor - 1, -1) >= 0;
    }

    /**
     * Checks for an available Redo entry.
     *
     * @return whether an undone edit can be reapplied
     */
    public boolean canRedo() {
        return !applying && find(cursor, 1) >= 0;
    }

    /**
     * Restores the previous edit. The cursor moves only when its action completes successfully.
     *
     * @return whether an edit was undone
     */
    @WikiMethod(order = 20, summary = "Runs the latest available undo operation.")
    @WikiReturn("whether an operation ran")
    @AiDoc(order = 20, summary = "Runs the latest available undo operation.")
    public boolean undo() {
        if (applying) return false;
        int index = find(cursor - 1, -1);
        return index >= 0 && apply(edits.get(index).undo(), index);
    }

    /**
     * Reapplies the next edit. The cursor advances only when its action completes successfully.
     *
     * @return whether an edit was redone
     */
    @WikiMethod(order = 30, summary = "Reapplies the latest available redo operation.")
    @WikiReturn("whether an operation ran")
    @AiDoc(order = 30, summary = "Reapplies the latest available redo operation.")
    public boolean redo() {
        if (applying) return false;
        int index = find(cursor, 1);
        return index >= 0 && apply(edits.get(index).redo(), index + 1);
    }

    /**
     * Searches the available entries in the given direction.
     *
     * @param start first position to consider
     * @param step  direction through history, either -1 or 1
     * @return first available edit in that direction, or -1
     */
    private int find(int start, int step) {
        for (int i = start; i >= 0 && i < edits.size(); i += step) {
            if (edits.get(i).available().getAsBoolean()) return i;
        }
        return -1;
    }

    /**
     * Runs a restoration before advancing the history cursor.
     *
     * @param action     state restoration action
     * @param nextCursor history position after successful restoration
     * @return true after successful restoration
     */
    private boolean apply(Runnable action, int nextCursor) {
        applying = true;
        try {
            action.run();
            cursor = nextCursor;
            return true;
        } finally {
            applying = false;
        }
    }

    /**
     * Actions that restore the two sides of an edit.
     *
     * @param undo      action restoring the previous state
     * @param redo      action restoring the edited state
     * @param available whether the edited model still accepts this edit
     */
    private record Edit(Runnable undo, Runnable redo, BooleanSupplier available) {
    }
}
