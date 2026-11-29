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

/** Times CPU range bookkeeping when the fence queue returns spans in a fragmented terrain page. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class TerrainBufferRangesBenchmark {
    /** Number of disjoint free spans. */
    @Param({"64", "256"})
    public int holes;
    /** Size of an allocation separating each pair of holes, in bytes. */
    private static final int LIVE_BYTES = 16 * 1024;
    /** A page with small holes followed by one large enough for the benchmark request. */
    private TerrainBufferRanges ranges;

    /** Prepares alternating 4 KiB holes and live spans with a larger hole at the end. */
    @Setup
    public void setup() {
        int holeBytes = 4 * 1024;
        ranges = new TerrainBufferRanges(holes * (LIVE_BYTES + holeBytes) + LIVE_BYTES);
        for (int i = 0; i < holes; i++) {
            ranges.take(holeBytes);
            ranges.take(LIVE_BYTES);
        }
        for (int i = 0; i < holes; i++) ranges.release(i * (LIVE_BYTES + holeBytes), holeBytes);
    }

    /** @return offset reserved and recycled for a 16 KiB mesh */
    @Benchmark
    public int reuseFragmentedPage() {
        int offset = ranges.take(LIVE_BYTES);
        ranges.release(offset, LIVE_BYTES);
        return offset;
    }
}
