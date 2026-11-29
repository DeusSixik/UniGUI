package dev.sixik.unigui.impl.debug;

import dev.sixik.unigui.api.debug.DebugFlags;
import dev.sixik.unigui.api.debug.ProfileScope;
import dev.sixik.unigui.api.debug.UiProfiler;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

import java.util.concurrent.TimeUnit;

/** Measures the overhead of a pair of nested render scopes with profiling enabled and disabled. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class FrameProfilerBenchmark {
    /** Whether the UI emits timing samples. */
    @Param({"false", "true"})
    public boolean enabled;
    /** Reused context with the same profiling flag for the duration of the trial. */
    private DefaultUIContext ui;
    /** Input to the benchmark's simulated render work. */
    private int payload;

    /** Initializes the UI and profiling mode for the trial. */
    @Setup
    public void setup() {
        ui = new DefaultUIContext().debugFlags(enabled ? DebugFlags.PROFILER_OVERLAY : DebugFlags.NONE);
        payload = 42;
    }

    /**
     * Measures opening and closing one parent scope and one child scope.
     *
     * @param blackhole consumes the simulated render value
     */
    @Benchmark
    public void nestedScopes(Blackhole blackhole) {
        UiProfiler profiler = UiProfiler.active(ui);
        profiler.beginFrame(0L);
        try (ProfileScope render = profiler.scope("renderBackend")) {
            try (ProfileScope batches = profiler.scope("UI2D.submitBatches")) {
                blackhole.consume(payload);
            }
        }
    }
}
