package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.scene.Material;
import dev.sixik.unigui.api.scene.Mesh3D;
import dev.sixik.unigui.impl.render.SceneMeshData;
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

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Measures CPU staging for a localized edit to already-baked terrain. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
@State(Scope.Thread)
public class TerrainPageUpdateBenchmark {
    /** Synthetic terrain height in sections. */
    private static final int LAYERS = 8;
    /** Byte cap used by the GPU page planner. */
    private static final int PAGE_BYTES = 64 * 1024 * 1024;
    /** Horizontal preview width and depth in chunks. */
    @Param({"3", "8"})
    public int chunks;
    /** Original meshes and the snapshot with a single replaced mesh. */
    private List<Mesh3D> original, edited;
    /** Current resident plan indexed by page identity. */
    private Map<TerrainPackingPlan.PageKey, TerrainPackingPlan.Page> resident;
    /** Reusable native-order buffer initially sized for a full vertex upload. */
    private ByteBuffer staging;
    /** Alternates edits and restorations so the incremental path always updates geometry. */
    private boolean applyEdit;

    /** Sets up 256 triangles per section with a second baked identity for the edited mesh. */
    @Setup
    public void setup() {
        int vertices = 3 * 256;
        float[] positions = new float[vertices * 3];
        float[] normals = new float[positions.length];
        int[] indices = new int[vertices];
        for (int i = 0; i < vertices; i++) {
            indices[i] = i;
            positions[i * 3] = i % 3 == 1 ? 1 : 0;
            positions[i * 3 + 1] = i % 3 == 2 ? 1 : 0;
            normals[i * 3 + 2] = 1;
        }
        Mesh3D base = new Mesh3D(positions, normals, null, null, indices);
        var cells = new ArrayList<Mesh3D>(chunks * chunks * LAYERS);
        for (int i = 0; i < chunks * chunks * LAYERS; i++) cells.add(base);
        original = List.copyOf(cells);
        positions[0] = 0.25f;
        cells.set(((chunks / 2) * chunks + chunks / 2) * LAYERS, new Mesh3D(positions, normals, null, null, indices));
        edited = List.copyOf(cells);
        staging = ByteBuffer.allocateDirect(original.size() * vertices * SceneMeshData.VERTEX_BYTES).order(ByteOrder.nativeOrder());
        resident = new HashMap<>();
        for (var page : plan(original)) resident.put(page.key(), page);
        applyEdit = true;
    }

    /** @return number of bytes staged when all section meshes are packed again */
    @Benchmark
    public int repackAll() {
        var meshes = applyEdit ? edited : original;
        applyEdit = !applyEdit;
        return stage(meshes);
    }

    /** @return number of bytes staged after the current plan reuses unchanged GPU pages */
    @Benchmark
    public int repackChangedPages() {
        var meshes = applyEdit ? edited : original;
        applyEdit = !applyEdit;
        int bytes = 0;
        var next = new HashMap<TerrainPackingPlan.PageKey, TerrainPackingPlan.Page>();
        for (var page : plan(meshes)) {
            if (!page.reuses(resident.get(page.key()))) bytes += stage(page.meshes());
            next.put(page.key(), page);
        }
        resident = next;
        return bytes;
    }

    /**
     * Groups baked meshes using the production spatial page planner.
     *
     * @param meshes section meshes in horizontal region and layer order
     * @return page plans in submission order
     */
    private List<TerrainPackingPlan.Page> plan(List<Mesh3D> meshes) {
        var pages = new TerrainPackingPlan.Pages(meshes.size(), PAGE_BYTES);
        int index = 0;
        for (int z = 0; z < chunks; z++) {
            for (int x = 0; x < chunks; x++) {
                for (int y = 0; y < LAYERS; y++) {
                    pages.add((x - chunks / 2) * 16, (z - chunks / 2) * 16, Material.DEFAULT, meshes.get(index++));
                }
            }
        }
        return pages.finish();
    }

    /**
     * Serializes vertex, index and candidate data for a single geometry page.
     *
     * @param meshes meshes in indirect draw order
     * @return total written bytes
     */
    private int stage(List<Mesh3D> meshes) {
        staging.clear();
        for (Mesh3D mesh : meshes) SceneMeshData.writeVertices(mesh, staging);
        int bytes = staging.position();
        staging.clear();
        for (Mesh3D mesh : meshes) SceneMeshData.writeIndices(mesh, staging);
        bytes += staging.position();
        staging.clear();
        int firstIndex = 0, baseVertex = 0;
        for (Mesh3D mesh : meshes) {
            TerrainIndirectData.writeCandidate(staging, mesh, firstIndex, baseVertex);
            firstIndex += mesh.indexCount();
            baseVertex += mesh.vertexCount();
        }
        return bytes + staging.position();
    }
}
