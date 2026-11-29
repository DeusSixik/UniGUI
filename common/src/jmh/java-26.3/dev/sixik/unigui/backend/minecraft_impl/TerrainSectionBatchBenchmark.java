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
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Measures client-side section import after terrain generation, with one edited cell per refresh. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 1, jvmArgsAppend = {"-Xms512m", "-Xmx1g"})
public class TerrainSectionBatchBenchmark {
    /** Height of the synthetic terrain in sections. */
    private static final int SECTION_LAYERS = 8;

    /** Number of chunks along each horizontal axis. */
    @Param({"3", "8"})
    public int chunks;

    /** Original snapshot and snapshot with one altered cell. */
    private List<StructureNode.SectionUpdate> original, edited;
    /** Single-section updates corresponding to the two snapshots. */
    private List<StructureNode.SectionUpdate> originalDelta, editedDelta;
    /** Persistent structure, initially populated with the original snapshot. */
    private StructureNode node;
    /** Whether the next measured import applies the edited version. */
    private boolean applyEdit;

    /** Builds both input versions before measurement and populates the initial structure. */
    @Setup
    public void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Object[] stone = new Object[StructureNode.Section.VOLUME];
        Arrays.fill(stone, Blocks.STONE.defaultBlockState());
        Object[] altered = stone.clone();
        altered[StructureNode.Section.index(8, 8, 8)] = Blocks.DIRT.defaultBlockState();
        var sections = new ArrayList<StructureNode.SectionUpdate>();
        for (int z = 0; z < chunks; z++) {
            for (int x = 0; x < chunks; x++) {
                for (int y = 0; y < SECTION_LAYERS; y++) {
                    sections.add(new StructureNode.SectionUpdate(x, y, z, stone));
                }
            }
        }
        int middle = chunks / 2;
        int changedIndex = (middle * chunks + middle) * SECTION_LAYERS + SECTION_LAYERS / 2;
        var changed = new StructureNode.SectionUpdate(middle, SECTION_LAYERS / 2, middle, altered);
        original = List.copyOf(sections);
        originalDelta = List.of(sections.set(changedIndex, changed));
        edited = List.copyOf(sections);
        editedDelta = List.of(changed);
        node = new StructureNode(MinecraftScene.PLATFORM).replaceSections(original);
        applyEdit = true;
    }

    /** @return a fresh structure populated section by section, as in the original demo */
    @Benchmark
    public StructureNode rebuild() {
        StructureNode fresh = new StructureNode(MinecraftScene.PLATFORM);
        for (StructureNode.SectionUpdate section : applyEdit ? edited : original) {
            fresh.setSection(section.x(), section.y(), section.z(), section.blocks());
        }
        applyEdit = !applyEdit;
        return fresh;
    }

    /** @return the persistent structure refreshed from a full snapshot containing an edit */
    @Benchmark
    public StructureNode replaceChangedSnapshot() {
        node.replaceSections(applyEdit ? edited : original);
        applyEdit = !applyEdit;
        return node;
    }

    /** @return the persistent structure refreshed from a single-section edit */
    @Benchmark
    public StructureNode applyChangedSection() {
        node.applySections(applyEdit ? editedDelta : originalDelta);
        applyEdit = !applyEdit;
        return node;
    }

    /** @return the persistent structure after applying the same full snapshot again */
    @Benchmark
    public StructureNode replaceIdenticalSnapshot() {
        return node.replaceSections(original);
    }
}
