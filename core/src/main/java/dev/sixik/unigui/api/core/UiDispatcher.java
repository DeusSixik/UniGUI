package dev.sixik.unigui.api.core;

/**
 * Task execution queue on the UI thread.
 *
 * <p>Most of the UI API must be mutated from a single thread. The dispatcher gives the backend a
 * way to safely accept tasks from anywhere, execute them on the UI thread, and defer work to the
 * next frame when needed. Each implementation decides whether to run a task synchronously when
 * called from the UI thread.</p>
 */
public interface UiDispatcher {
    /**
     * @return {@code true} if the current thread is the UI thread of this runtime
     */
    boolean isUiThread();

    /**
     * Schedules an action on the UI thread.
     *
     * @param action action to run; implementations may ignore {@code null} or throw
     */
    void execute(Runnable action);

    /**
     * Schedules an action for the start of the next UI frame.
     *
     * @param action action that cannot safely execute during the current frame phase
     */
    void executeNextFrame(Runnable action);

    /**
     * Executes queued tasks that are now safe to apply.
     */
    void drain();
}