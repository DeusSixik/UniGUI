package dev.sixik.unigui.backend.minecraft_impl;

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

import java.util.concurrent.TimeUnit;

/** Times the budget selection performed once per terrain rebuild before GPU upload. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class TerrainPackingPlanBenchmark {
    /** Number of opaque sections in small and large preview zones. */
    @Param({"2048", "12000"})
    public int sections;
    /** Combined vertex and index budget in bytes. */
    private static final long BUDGET_BYTES = 256L * 1024 * 1024;
    /** Per-section vertex and index bytes. */
    private long[] bytes;
    /** Local lower block heights in column-major chunk order. */
    private int[] bottomY;
    /** Total vertex and index bytes across the input sections. */
    private long total;

    /** Creates synthetic vertical columns of 16 sections of 32 KiB each. */
    @Setup
    public void setup() {
        bytes = new long[sections];
        bottomY = new int[sections];
        total = 0;
        for (int i = 0; i < sections; i++) {
            bytes[i] = 32 * 1024;
            bottomY[i] = -64 + (i % 16) * 16;
            total += bytes[i];
        }
    }

    /** @return whether the previous policy would use any GPU batches */
    @Benchmark
    public boolean requireWholeTerrain() {
        long used = 0;
        for (long size : bytes) {
            used += size;
            if (used > BUDGET_BYTES) return false;
        }
        return true;
    }

    /** @return resident sections under the current policy */
    @Benchmark
    public boolean[] selectResidentSections() {
        return TerrainPackingPlan.select(bytes, bottomY, total, BUDGET_BYTES);
    }
}
