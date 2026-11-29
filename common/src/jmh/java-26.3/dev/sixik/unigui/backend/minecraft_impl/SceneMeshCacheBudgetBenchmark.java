package dev.sixik.unigui.backend.minecraft_impl;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.concurrent.TimeUnit;

/** Measures the CPU cost of testing LRU limits with a changing terrain working set. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class SceneMeshCacheBudgetBenchmark {
    /** Sampled cache sizes, in bytes. */
    private final long[] bytes = new long[1024];
    /** Sampled mesh counts. */
    private final int[] meshes = new int[bytes.length];
    /** Ages of the oldest meshes, measured in scene renders. */
    private final long[] ages = new long[bytes.length];
    /** Index of the next sample. */
    private int next;

    /** Builds samples spanning the ordinary and packed terrain limits. */
    @Setup
    public void setup() {
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (128L + i * 17 % 380) * 1024 * 1024;
            meshes[i] = 2048 + i * 29 % 12_500;
            ages[i] = i * 11 % 1000;
        }
    }

    /** @return whether the ordinary terrain budget evicts the next sample */
    @Benchmark
    public boolean ordinaryTerrain() {
        return evict(SceneMeshCacheBudget.TERRAIN);
    }

    /** @return whether the packed terrain budget evicts the next sample */
    @Benchmark
    public boolean packedTerrain() {
        return evict(SceneMeshCacheBudget.PACKED_TERRAIN);
    }

    /**
     * Checks the next sample and wraps the cursor at the end.
     *
     * @param budget cache policy to measure
     * @return whether the sample requires an eviction
     */
    private boolean evict(SceneMeshCacheBudget budget) {
        int sample = next++;
        if (next == bytes.length) next = 0;
        return budget.needsTrimming(bytes[sample], meshes[sample])
                && budget.evictsOldest(bytes[sample], meshes[sample], ages[sample]);
    }
}
