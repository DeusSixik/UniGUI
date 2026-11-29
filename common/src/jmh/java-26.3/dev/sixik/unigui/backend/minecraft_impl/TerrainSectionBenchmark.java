package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.scene.StructureNode;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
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

import java.util.Arrays;
import java.util.concurrent.TimeUnit;

/** Compares the old per-block import with the section-based import for a solid terrain layer. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class TerrainSectionBenchmark {
    /** One full 4096-cell block section as returned by the generator. */
    private final Object[] cells = new Object[StructureNode.Section.VOLUME];

    /** Loads native block states and fills the sample section. */
    @Setup
    public void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Arrays.fill(cells, Blocks.STONE.defaultBlockState());
    }

    /** @return a new structure populated by individual edits */
    @Benchmark
    public StructureNode importBlocks() {
        StructureNode node = new StructureNode(MinecraftScene.PLATFORM);
        for (int index = 0; index < cells.length; index++) {
            node.setBlock(StructureNode.Section.localX(index), StructureNode.Section.localY(index),
                    StructureNode.Section.localZ(index), cells[index]);
        }
        return node;
    }

    /** @return a new structure populated in one section update */
    @Benchmark
    public StructureNode importSection() {
        return new StructureNode(MinecraftScene.PLATFORM).setSection(0, 0, 0, cells);
    }
}
