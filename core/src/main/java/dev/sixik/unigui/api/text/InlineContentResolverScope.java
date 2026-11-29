package dev.sixik.unigui.api.text;

/**
 * Scope of the active {@link InlineContentResolver}.
 *
 * <p>Returned by {@link InlineContentResolvers#push(InlineContentResolver)} and intended to be
 * closed via try-with-resources. Closing restores the previous resolver so nested XML loads
 * or demo blocks do not leak into neighboring widgets.</p>
 *
 * <pre>{@code
 * try (InlineContentResolverScope ignored = InlineContentResolvers.push(myResolver)) {
 *     Label label = new Label("Cost: {item:minecraft:diamond}");
 * }
 * }</pre>
 */
public final class InlineContentResolverScope implements AutoCloseable {
    private final InlineContentResolver previous;
    private boolean closed;

    InlineContentResolverScope(InlineContentResolver previous) {
        this.previous = previous;
    }

    /**
     * Closes the scope and restores the resolver that was active prior to {@code push(...)}.
     */
    @Override
    public void close() {
        if (closed) return;
        closed = true;
        InlineContentResolvers.restore(previous);
    }
}
