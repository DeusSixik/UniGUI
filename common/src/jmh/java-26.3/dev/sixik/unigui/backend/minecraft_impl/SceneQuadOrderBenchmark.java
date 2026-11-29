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

/** Measures depth sorting of a section-sized fluid surface as the camera turns. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 3, time = 1)
@Fork(1)
public class SceneQuadOrderBenchmark {
    /** Yaw step from the preceding camera view, in degrees. */
    @Param({"1.25", "137"})
    public double yawStep;
    /** Fluid index ordering carried over between frames. */
    private SceneQuadOrder order;
    /** Horizontal view coefficients for one complete sequence of camera poses. */
    private final double[] x = new double[1440], z = new double[1440];
    /** Index of the next camera pose. */
    private int frame;

    /** Builds two layers of quads over a 16 by 16 section and prepares the camera path. */
    @Setup
    public void setup() {
        var builder = new SceneBlockMeshes.MeshBuilder(0, 0, 0);
        for (int cellZ = 0; cellZ < 16; cellZ++) {
            for (int cellX = 0; cellX < 16; cellX++) {
                for (int layer = 0; layer < 2; layer++) {
                    builder.addVertex(cellX, layer, cellZ);
                    builder.addVertex(cellX, layer, cellZ + 1);
                    builder.addVertex(cellX + 1, layer, cellZ + 1);
                    builder.addVertex(cellX + 1, layer, cellZ);
                }
            }
        }
        order = new SceneQuadOrder(builder.build());
        for (int i = 0; i < x.length; i++) {
            double angle = Math.toRadians(i * yawStep);
            x[i] = Math.sin(angle);
            z[i] = Math.cos(angle);
        }
    }

    /**
     * Orders the fluid quads for a new camera angle with a constant downward pitch.
     *
     * @return whether the draw needs a new index upload
     */
    @Benchmark
    public boolean sort() {
        int pose = frame++;
        if (frame == x.length) frame = 0;
        return order.update(x[pose], 0.5, z[pose]);
    }
}
