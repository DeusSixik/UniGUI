package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.math.Frustum3D;
import dev.sixik.unigui.api.math.MutableMat4;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.scene.Camera3D;
import dev.sixik.unigui.api.scene.Scene;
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

/** Compares the CPU cost of selecting sections before collecting any GPU geometry. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class TerrainOcclusionBenchmark {
    /** An 8 by 8 by 8 section volume with an enclosed room near the center. */
    private final StructureNode structure = new StructureNode(MinecraftScene.PLATFORM);
    /** Strong owner of the structure for the query lifetime. */
    private final Scene scene = new Scene().addRoot(structure);
    /** Prepared CPU-side world-to-clip volume for the fixed cave camera. */
    private final MutableMat4 viewProjection = new MutableMat4();
    /** Untransformed terrain in this benchmark. */
    private final MutableMat4 world = new MutableMat4();
    /** Camera position in world block units. */
    private final MutableVec3 eye = new MutableVec3();
    /** Frustum tested by both implementations. */
    private final Frustum3D frustum = new Frustum3D();
    /** Cached whole-structure and per-section connectivity data. */
    private final SceneTerrainOcclusion occlusion = new SceneTerrainOcclusion();

    /** Loads block states, builds an enclosed chamber, and warms visibility with the interior view. */
    @Setup
    public void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Object[] solid = new Object[StructureNode.Section.VOLUME];
        Arrays.fill(solid, Blocks.STONE.defaultBlockState());
        for (int y = -4; y < 4; y++) {
            for (int z = -4; z < 4; z++) {
                for (int x = -4; x < 4; x++) structure.setSection(x, y, z, solid);
            }
        }
        Object[] cave = solid.clone();
        for (int y = 4; y < 12; y++) {
            for (int z = 4; z < 12; z++) {
                Arrays.fill(cave, StructureNode.Section.index(4, y, z),
                        StructureNode.Section.index(12, y, z), null);
            }
        }
        structure.setSection(0, 0, 0, cave);
        Camera3D camera = new Camera3D().setViewport(960, 540).setPosition(8.5f, 8.5f, 8.5f);
        camera.viewProjection(viewProjection);
        camera.position(eye);
        frustum.set(viewProjection);
        if (withOcclusion() >= frustumOnly()) throw new IllegalStateException("Expected an occluded chamber");
    }

    /** @return section candidates using the original frustum-only path */
    @Benchmark
    public int frustumOnly() {
        int count = 0;
        for (StructureNode.Section section : structure.sections()) {
            if (frustum.intersects(section.terrainBounds(), world)) count++;
        }
        return count;
    }

    /** @return section candidates using cached occlusion followed by frustum culling */
    @Benchmark
    public int withOcclusion() {
        var visible = occlusion.visible(structure, world, viewProjection, eye);
        int count = 0;
        for (StructureNode.Section section : structure.sections()) {
            if (visible.keeps(section) && frustum.intersects(section.terrainBounds(), world)) count++;
        }
        return count;
    }
}
