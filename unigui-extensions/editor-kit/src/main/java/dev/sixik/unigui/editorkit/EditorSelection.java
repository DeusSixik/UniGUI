package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.utils.reactive.SignalSubscription;
import dev.sixik.unigui.api.utils.reactive.TypedSignal;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Shares an ordered selection and one active item between views on the UI thread.
 *
 * @param <T> selectable model item, compared using value equality
 */
@AiDoc(summary = "Ordered shared selection and primary item.",
        purpose = "Share one selection between the views that edit the same model. set(items, active) removes duplicates by equality and puts the active item last. With a null active, the last selected item becomes active. Subscribers receive the current state immediately. Close subscriptions when their views are discarded.",
        related = {"EditorHierarchy", "EditorInspector", "SceneEditorViewport"})
@WikiPage(title = "EditorSelection", slug = "editor-selection", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.editor-selection.summary>", order = 50)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.editor-selection.overview>", order = 10)
@WikiLink(label = "EditorHierarchy", target = "page:editor-hierarchy")
@WikiLink(label = "EditorInspector", target = "page:editor-inspector")
@WikiLink(label = "SceneEditorViewport", target = "page:scene-editor-viewport")
public final class EditorSelection<T> {
    /**
     * Current selection and its UI subscribers.
     */
    private final TypedSignal<State<T>> state = new TypedSignal<>(new State<>(List.of(), null));

    /**
     * Creates an initially empty selection.
     */
    public EditorSelection() {
    }

    /**
     * Reads the current selection.
     *
     * @return immutable selection at the time of the call
     */
    @WikiMethod(order = 10, summary = "Reads the immutable ordered selection and active item.")
    @WikiReturn("the current selection snapshot")
    @AiDoc(order = 10, summary = "Reads the immutable ordered selection and active item.")
    public State<T> state() {
        return state.get();
    }

    /**
     * Replaces the selection. Duplicate items are collapsed and the active item is placed last.
     * An omitted active item defaults to the last item in the supplied order.
     *
     * @param items  selected items in selection order
     * @param active explicit active item, or null to use the last item
     * @throws NullPointerException if the list or any item in it is null
     */
    @WikiMethod(order = 20, summary = "Replaces the selection and moves the active item to the end.")
    @AiDoc(order = 20, summary = "Replaces the selection and moves the active item to the end.")
    public void set(List<? extends T> items, T active) {
        LinkedHashSet<T> ordered = new LinkedHashSet<>(items);
        if (active != null) {
            ordered.remove(active);
            ordered.add(active);
        }
        List<T> next = List.copyOf(ordered);
        T primary = next.isEmpty() ? null : next.get(next.size() - 1);
        state.set(new State<>(next, primary));
    }

    /**
     * Immediately sends the current state and observes each subsequent change.
     *
     * @param listener receives immutable selections on the UI thread
     * @return subscription used to detach the view
     */
    @WikiMethod(order = 30, summary = "Observes the current state immediately and subsequent changes.")
    @WikiReturn("a subscription to close when the view is disposed")
    @AiDoc(order = 30, summary = "Observes the current state immediately and subsequent changes.")
    public SignalSubscription subscribe(Consumer<? super State<T>> listener) {
        Objects.requireNonNull(listener, "listener");
        return state.subscribe(listener::accept);
    }

    /**
     * Immutable selection state exposed to views.
     *
     * @param items  ordered selection
     * @param active item used for primary editing, or null when the selection is empty
     * @param <T>    selectable model item
     */
    public record State<T>(List<T> items, T active) {
        /**
         * Copies the selection so readers can retain it across changes.
         *
         * @param items  ordered selection
         * @param active item used for primary editing
         */
        public State {
            items = List.copyOf(items);
        }
    }
}
