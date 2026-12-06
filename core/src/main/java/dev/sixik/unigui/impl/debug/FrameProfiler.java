package dev.sixik.unigui.impl.debug;

import dev.sixik.unigui.api.debug.ProfileScope;
import dev.sixik.unigui.api.debug.ProfileScopeSnapshot;
import dev.sixik.unigui.api.debug.ProfilerSnapshot;
import dev.sixik.unigui.api.debug.UiProfiler;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FrameProfiler implements UiProfiler {
    private final Map<String, MutableScopeStats> scopes = new LinkedHashMap<>();
    private long frameIndex;
    /**
     * Generation used to discard scopes left open across a frame boundary.
     */
    private long generation;
    /**
     * Number of currently open scopes in the current frame.
     */
    private int openScopes;
    /**
     * Timestamp in nanoseconds at which the first overlapping scope opened.
     */
    private long coveredStartNanos;
    /**
     * Total time in nanoseconds covered by completed groups of overlapping scopes.
     */
    private long coveredNanos;

    private static String normalize(String name) {
        return name == null || name.isBlank() ? "scope" : name;
    }

    @Override
    public void beginFrame(long frameIndex) {
        this.frameIndex = frameIndex;
        generation++;
        openScopes = 0;
        coveredNanos = 0L;
        scopes.clear();
    }

    @Override
    public ProfileScope scope(String name) {
        long now = System.nanoTime();
        if (openScopes++ == 0) coveredStartNanos = now;
        return new ActiveScope(normalize(name), now);
    }

    @Override
    public ProfilerSnapshot snapshot() {
        List<ProfileScopeSnapshot> snapshots = new ObjectArrayList<>(scopes.size());
        for (MutableScopeStats stats : scopes.values()) {
            snapshots.add(new ProfileScopeSnapshot(stats.name, stats.calls, stats.totalNanos));
        }
        return new ProfilerSnapshot(frameIndex, snapshots);
    }

    /**
     * @return time covered by CPU scopes in nanoseconds, counting overlaps once
     */
    long coveredNanos() {
        long elapsed = openScopes == 0 ? 0L : System.nanoTime() - coveredStartNanos;
        return coveredNanos + elapsed;
    }

    private void record(String name, long nanos) {
        MutableScopeStats stats = scopes.computeIfAbsent(name, MutableScopeStats::new);
        stats.calls++;
        stats.totalNanos += Math.max(0L, nanos);
    }

    private static final class MutableScopeStats {
        private final String name;
        private int calls;
        private long totalNanos;

        private MutableScopeStats(String name) {
            this.name = name;
        }
    }

    private final class ActiveScope implements ProfileScope {
        private final String name;
        /**
         * Opening timestamp in nanoseconds.
         */
        private final long startNanos;
        /**
         * Frame generation that owns this scope.
         */
        private final long scopeGeneration = generation;
        private boolean closed;

        /**
         * Creates a scope bound to the current frame.
         *
         * @param name       normalized timing label
         * @param startNanos opening timestamp in nanoseconds
         */
        private ActiveScope(String name, long startNanos) {
            this.name = name;
            this.startNanos = startNanos;
        }

        @Override
        public void close() {
            if (closed || scopeGeneration != generation) return;
            closed = true;
            long now = System.nanoTime();
            if (--openScopes == 0) coveredNanos += now - coveredStartNanos;
            record(name, now - startNanos);
        }
    }
}
