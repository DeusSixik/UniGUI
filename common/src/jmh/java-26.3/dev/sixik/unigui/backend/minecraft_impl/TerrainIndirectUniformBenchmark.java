package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.math.MutableMat4;
import dev.sixik.unigui.api.scene.AmbientLight;
import dev.sixik.unigui.api.scene.DirectionalLight;
import dev.sixik.unigui.api.scene.Material;
import dev.sixik.unigui.impl.render.SceneMeshData;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.TimeUnit;

/** Measures CPU uniform packing for opaque terrain with a single material. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class TerrainIndirectUniformBenchmark {
    /** Approximately the number of opaque draws removed in the moving-camera Overworld run. */
    private static final int MESHES = 1500;
    /** Representative scene-context uniform inputs. */
    private final AmbientLight ambient = new AmbientLight(0xDCEBFF, 0.62f);
    /** Preview directional light. */
    private final DirectionalLight light = new DirectionalLight(-0.65f, -1, 0.48f, 0xFFF3DE, 0.92f);
    /** Static terrain transform. */
    private final MutableMat4 world = new MutableMat4();
    /** Camera projection times view and world. */
    private final MutableMat4 clip = new MutableMat4();
    /** Reusable destination sized for all direct draws. */
    private final ByteBuffer uniforms = ByteBuffer.allocateDirect(MESHES * SceneMeshData.UNIFORM_BYTES)
            .order(ByteOrder.nativeOrder());

    /** @return bytes written for one uniform block per section mesh */
    @Benchmark
    public int directUniforms() {
        uniforms.clear();
        for (int i = 0; i < MESHES; i++) indirectUniformBlock();
        return uniforms.position();
    }

    /** @return bytes written for a single indirect color material batch */
    @Benchmark
    public int indirectUniforms() {
        uniforms.clear();
        indirectUniformBlock();
        return uniforms.position();
    }

    /** Packs the scene data that is shared by all opaque ranges of a material. */
    private void indirectUniformBlock() {
        SceneMeshData.writeUniform(uniforms, clip, world, Material.DEFAULT, ambient, light, 1, 1, true, false, false);
    }
}
