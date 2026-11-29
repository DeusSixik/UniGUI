package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.scene.Mesh3D;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the CPU-side layouts consumed by the terrain compute shaders.
 */
final class TerrainIndirectDataTest {
    /**
     * Verifies dimension rounding and verifies that partial edge tiles survive every reduction.
     *
     * @param width    depth width in pixels
     * @param height   depth height in pixels
     * @param expected expected width, height and offset triples
     */
    @ParameterizedTest
    @CsvSource({"1, 1, '1 1 0'", "17, 8, '3 1 0 2 1 3 1 1 5'",
            "17, 25, '3 4 0 2 2 12 1 1 16'", "8, 33, '1 5 0 1 3 5 1 2 8 1 1 10'"})
    void layoutPyramid_oddDimensions_keepPartialTiles(int width, int height, String expected) {
        int[] layout = new int[TerrainIndirectData.MAX_LEVELS * 3];
        int levels = TerrainIndirectData.layoutPyramid(width, height, layout);
        int[] values = Arrays.stream(expected.split(" ")).mapToInt(Integer::parseInt).toArray();
        assertEquals(values.length / 3, levels);
        assertArrayEquals(values, Arrays.copyOf(layout, values.length));
    }

    /**
     * Verifies std430 offsets and the units of the indirect firstIndex and baseVertex fields.
     */
    @Test
    void writeCandidate_nonzeroOffsets_alignsBoundsAndDrawRange() {
        var mesh = new Mesh3D(new float[]{-2, 1, 2, 4, 3, 7, 3, -1, 0}, null, null, null, new int[]{0, 1, 2});
        ByteBuffer bytes = ByteBuffer.allocate(TerrainIndirectData.CANDIDATE_BYTES + Integer.BYTES)
                .order(ByteOrder.nativeOrder()).position(Integer.BYTES);
        TerrainIndirectData.writeCandidate(bytes, mesh, 21, 12);
        assertEquals(bytes.capacity(), bytes.position());
        assertEquals(-2f, bytes.getFloat(4), 0f);
        assertEquals(-1f, bytes.getFloat(8), 0f);
        assertEquals(0f, bytes.getFloat(12), 0f);
        assertEquals(4f, bytes.getFloat(20), 0f);
        assertEquals(3f, bytes.getFloat(24), 0f);
        assertEquals(7f, bytes.getFloat(28), 0f);
        assertEquals(3, bytes.getInt(36));
        assertEquals(21, bytes.getInt(40));
        assertEquals(12, bytes.getInt(44));
        assertEquals(0, bytes.getInt(48));
    }
}
