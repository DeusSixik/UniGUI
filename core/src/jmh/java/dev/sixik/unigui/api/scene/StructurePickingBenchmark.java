package dev.sixik.unigui.api.scene;

import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.math.Ray;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

/** Compares the original cell scan and current picking on dense and sparse previews. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Thread)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class StructurePickingBenchmark {
    /** Number of chunks along each horizontal axis. */
    @Param({"3", "8"})
    public int chunks;
    /** Whether the ray hits a solid surface or misses the occupied cells in sparse sections. */
    @Param({"surface", "miss"})
    public String scenario;
    /** Structure containing eight section layers in either scenario. */
    private StructureNode structure;
    /** Ray aimed through the terrain surface near the center. */
    private final Ray ray = new Ray();
    /** Reused output in structure-local block coordinates. */
    private final MutableVec3 cell = new MutableVec3();
    /** Distance from the ray origin to the preview bounds, in local scene units. */
    private double entry;

    /** Prepares terrain and the ray before measuring the narrow phase. */
    @Setup
    public void setup() {
        structure = new StructureNode(new ScenePlatform() {
            /** {@inheritDoc} */
            @Override
            public Object resolveBlock(BlockSpec spec) {
                return spec.text();
            }

            /** {@inheritDoc} */
            @Override
            public Object nativeBlock(Object block, int meta) {
                return block;
            }
        });
        Object[] cells = new Object[StructureNode.Section.VOLUME];
        boolean surface = "surface".equals(scenario);
        if (surface) Arrays.fill(cells, "stone");
        else cells[0] = "stone";
        var updates = new ArrayList<StructureNode.SectionUpdate>();
        for (int z = 0; z < chunks; z++) {
            for (int x = 0; x < chunks; x++) {
                for (int y = 0; y < 8; y++) updates.add(new StructureNode.SectionUpdate(x, y, z, cells));
            }
        }
        structure.applySections(updates);
        ray.set(new MutableVec3(chunks * 8 + 0.25f, 160, chunks * 8 + 9.75f), 0.05, -1, -0.2);
        var bounds = structure.bounds();
        entry = ray.intersectAabb(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ());
        double expected = scanCells();
        if (Double.isFinite(expected) != surface || expected != pickCells()) {
            throw new IllegalStateException("Unexpected benchmark pick in " + scenario);
        }
    }

    /** @return local hit distance using the original scan of every cell in intersected sections */
    @Benchmark
    public double scanCells() {
        double nearest = Double.POSITIVE_INFINITY;
        for (StructureNode.Section section : structure.sections()) {
            int x = section.minBlockX(), y = section.minBlockY(), z = section.minBlockZ();
            double sectionDistance = ray.intersectAabb(x, y, z, x + 16, y + 16, z + 16);
            if (sectionDistance >= nearest) continue;
            for (int index = 0; index < StructureNode.Section.VOLUME; index++) {
                if (section.state(index) == null) continue;
                int bx = x + StructureNode.Section.localX(index);
                int by = y + StructureNode.Section.localY(index);
                int bz = z + StructureNode.Section.localZ(index);
                double distance = ray.intersectAabb(bx, by, bz, bx + 1, by + 1, bz + 1);
                if (distance < nearest) {
                    nearest = distance;
                    cell.set(bx, by, bz);
                }
            }
        }
        return nearest;
    }

    /** @return local hit distance using the scene's structure picking path */
    @Benchmark
    public double pickCells() {
        return structure.intersectPickBounds(ray, entry, Double.POSITIVE_INFINITY, cell);
    }
}
