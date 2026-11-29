package dev.sixik.unigui.demo.ui.terrain;

import dev.sixik.unigui.api.scene.Mesh3D;

import java.util.List;

/** Samples a procedural height field into one indexed mesh for the editor preview. */
final class TerrainMesh {
    /** Number of unit cells in each horizontal direction, covering X and Z from -20 to +20. */
    static final int SIDE = 40;

    /**
     * Stores the settings used for one mesh build.
     *
     * @param seed integer selecting a deterministic noise lattice
     * @param frequency lattice cells per scene unit
     * @param amplitude starting height range in scene units
     * @param multipliers dimensionless gains in order from the output back to the source
     */
    record HeightField(int seed, double frequency, double amplitude, List<Double> multipliers) {
        /** Zero elevation shown when the preview has no connected noise source. */
        static final HeightField FLAT = new HeightField(0, 0, 0, List.of());

        /**
         * Blends two octaves with {@code h = amplitude * (2 * n1 + n2) / 3}, where n1 and n2
         * use the configured frequency and twice that frequency. Applies each modifier in graph
         * order and limits its resulting elevation to ±24 scene units to keep the preview framed.
         *
         * @param x horizontal scene X coordinate
         * @param z horizontal scene Z coordinate
         * @return elevation in scene units
         */
        float sample(double x, double z) {
            if (amplitude == 0) return 0;
            double u = x * frequency, v = z * frequency;
            double height = amplitude * (2 * noise(seed, u, v) + noise(seed + 1, u * 2, v * 2)) / 3;
            for (int i = multipliers.size() - 1; i >= 0; i--) {
                height = Math.max(-24, Math.min(24, height * multipliers.get(i)));
            }
            return (float) height;
        }
    }

    /** Prevents construction of this stateless mesh builder. */
    private TerrainMesh() {}

    /**
     * Builds a centered unit grid with two upward-facing triangles in each cell. The normal is
     * the unit vector in direction {@code (-dx, 1, -dz)}, where dx and dz are the slope along
     * each axis from adjacent samples. Interior samples cover two units and edges cover one.
     *
     * @param field settings used to sample the elevation of each vertex
     * @return mesh with positions, smooth normals, elevation colors and triangle indices
     */
    static Mesh3D build(HeightField field) {
        int stride = SIDE + 1;
        int count = stride * stride;
        float[] positions = new float[count * 3];
        float[] normals = new float[positions.length];
        int[] colors = new int[count];
        int[] indices = new int[SIDE * SIDE * 6];
        for (int z = 0; z <= SIDE; z++) {
            for (int x = 0; x <= SIDE; x++) {
                int vertex = z * stride + x;
                int offset = vertex * 3;
                int worldX = x - SIDE / 2, worldZ = z - SIDE / 2;
                float height = field.sample(worldX, worldZ);
                positions[offset] = worldX;
                positions[offset + 1] = height;
                positions[offset + 2] = worldZ;
                colors[vertex] = color(height);
            }
        }
        int index = 0;
        for (int z = 0; z <= SIDE; z++) {
            for (int x = 0; x <= SIDE; x++) {
                int vertex = z * stride + x;
                int offset = vertex * 3;
                int left = Math.max(0, x - 1), right = Math.min(SIDE, x + 1);
                int near = Math.max(0, z - 1), far = Math.min(SIDE, z + 1);
                float dx = (positions[(z * stride + left) * 3 + 1] - positions[(z * stride + right) * 3 + 1])
                        / (right - left);
                float dz = (positions[(near * stride + x) * 3 + 1] - positions[(far * stride + x) * 3 + 1])
                        / (far - near);
                float inverseLength = (float) (1 / Math.sqrt(dx * dx + 1 + dz * dz));
                normals[offset] = dx * inverseLength;
                normals[offset + 1] = inverseLength;
                normals[offset + 2] = dz * inverseLength;
                if (x < SIDE && z < SIDE) {
                    indices[index++] = vertex;
                    indices[index++] = vertex + stride;
                    indices[index++] = vertex + 1;
                    indices[index++] = vertex + 1;
                    indices[index++] = vertex + stride;
                    indices[index++] = vertex + stride + 1;
                }
            }
        }
        return new Mesh3D(positions, normals, null, colors, indices);
    }

    /**
     * Shades elevation from low teal to grass and then stone. The normalized mix factor is
     * {@code clamp((height + 8) / 16, 0, 1)} across the color ramp.
     *
     * @param height vertex elevation in scene units
     * @return opaque ARGB color
     */
    private static int color(float height) {
        float t = Math.max(0, Math.min(1, (height + 8) / 16));
        int red = Math.round(34 + 147 * t);
        int green = Math.round(89 + 80 * t);
        int blue = Math.round(101 - 33 * t + 49 * t * t);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    /**
     * Interpolates the four corners of a noise lattice cell. Each axis uses
     * {@code w = t * t * (3 - 2 * t)}, where t is the fractional coordinate within the cell.
     *
     * @param seed integer lattice seed
     * @param u horizontal X in lattice cells
     * @param v horizontal Z in lattice cells
     * @return smooth value in [-1, 1]
     */
    private static double noise(int seed, double u, double v) {
        int x = (int) Math.floor(u), z = (int) Math.floor(v);
        double s = u - x, t = v - z;
        s = s * s * (3 - 2 * s);
        t = t * t * (3 - 2 * t);
        double a = lattice(seed, x, z), b = lattice(seed, x + 1, z);
        double c = lattice(seed, x, z + 1), d = lattice(seed, x + 1, z + 1);
        double near = a + (b - a) * s, far = c + (d - c) * s;
        return near + (far - near) * t;
    }

    /**
     * Hashes integer lattice coordinates and a seed with 32-bit overflow, then maps the
     * upper 24 bits to a reproducible value by {@code value = bits / 8388608 - 1}.
     *
     * @param seed integer lattice seed
     * @param x lattice X coordinate
     * @param z lattice Z coordinate
     * @return value in [-1, 1)
     */
    private static double lattice(int seed, int x, int z) {
        int hash = seed ^ (x * 0x9E3779B9) ^ (z * 0x85EBCA6B);
        // Constants from the MurmurHash3 32-bit finalizer distribute adjacent lattice keys.
        hash = (hash ^ (hash >>> 16)) * 0x85EBCA6B;
        hash = (hash ^ (hash >>> 13)) * 0xC2B2AE35;
        hash ^= hash >>> 16;
        return (hash >>> 8) / 8388608.0 - 1;
    }
}
