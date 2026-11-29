package dev.sixik.unigui.api.debug;

import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.AiDoc;

@AiDoc(
        summary = "Frame profiler abstraction exposed by `UIContext`.",
        purpose = "Creates named, closeable timing scopes without coupling UI code to the built-in profiler implementation.",
        useWhen = "Instrument custom widget, layout, or rendering work that should appear in profiler snapshots.",
        criticalRules = {
                "Always close the `ProfileScope`, preferably with try-with-resources, or the timing sample remains incomplete.",
                "Call `beginFrame` once at the frame boundary before opening scopes when implementing a profiler.",
                "`NOOP` is safe and intentionally produces empty snapshots."
        },
        related = {"ProfileScope", "ProfilerSnapshot", "UIContext"},
        examples = @AiDoc.Example(
                title = "Time custom work",
                code = """
                        try (ProfileScope ignored = context.profiler().scope("custom-layout")) {
                            performLayout();
                        }
                        """))
public interface UiProfiler {
    UiProfiler NOOP = name -> ProfileScope.NOOP;

    /**
     * Selects the profiler for optional render instrumentation.
     *
     * @param context UI context that owns the render work, or null for detached content
     * @return the context profiler while a profiling flag is active, or the shared no-op profiler
     */
    static UiProfiler active(UIContext context) {
        return context == null || (context.debugFlags() & (DebugFlags.PROFILER_OVERLAY | DebugFlags.TRACY_PROFILER)) == 0
                ? NOOP : context.profiler();
    }

    default void beginFrame(long frameIndex) {
    }

    @AiDoc(section = "Instrumentation", sectionOrder = 10, order = 10,
            summary = "Opens a named timing scope that must be closed after the measured work.")
    ProfileScope scope(String name);

    @AiDoc(section = "Reading", sectionOrder = 20, order = 10,
            summary = "Returns the latest immutable profiler snapshot.")
    default ProfilerSnapshot snapshot() {
        return ProfilerSnapshot.EMPTY;
    }
}
