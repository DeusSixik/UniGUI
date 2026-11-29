package dev.sixik.unigui.impl.debug;

import dev.sixik.unigui.api.debug.ProfileScope;
import dev.sixik.unigui.api.debug.ProfileScopeSnapshot;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies reporting when CPU zones are nested or extend across a frame boundary.
 */
class FrameProfilerTest {
    /**
     * Child scopes keep their own measurements and contribute to coverage through their parent.
     */
    @Test
    void nestedScopes_countCoveredTimeOnce() {
        FrameProfiler profiler = new FrameProfiler();
        profiler.beginFrame(1);
        try (ProfileScope outer = profiler.scope("render")) {
            try (ProfileScope inner = profiler.scope("batch")) {
                // Opening and closing both scopes is sufficient to check coverage.
            }
        }
        try (ProfileScope independent = profiler.scope("layout")) {
            // Independent work contributes separately.
        }

        List<ProfileScopeSnapshot> scopes = profiler.snapshot().scopes();
        assertEquals(List.of("batch", "render", "layout"), scopes.stream().map(ProfileScopeSnapshot::name).toList());
        assertEquals(scopes.get(1).totalNanos() + scopes.get(2).totalNanos(), profiler.coveredNanos());
    }

    /**
     * Repeated closes and an outstanding scope from a preceding frame leave coverage intact.
     */
    @Test
    void scopeClose_staleOrRepeated_doesNotAffectCurrentFrame() {
        FrameProfiler profiler = new FrameProfiler();
        profiler.beginFrame(1);
        ProfileScope stale = profiler.scope("stale");
        profiler.beginFrame(2);
        ProfileScope current = profiler.scope("current");
        stale.close();
        current.close();
        current.close();

        List<ProfileScopeSnapshot> scopes = profiler.snapshot().scopes();
        assertEquals(1, scopes.size());
        assertEquals("current", scopes.get(0).name());
        assertEquals(1, scopes.get(0).calls());
        assertEquals(scopes.get(0).totalNanos(), profiler.coveredNanos());
    }
}
