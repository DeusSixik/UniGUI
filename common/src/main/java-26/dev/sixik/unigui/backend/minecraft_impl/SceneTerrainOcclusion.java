package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.math.*;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.api.scene.StructureNode;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Collection;
import java.util.WeakHashMap;

/**
 * Finds terrain sections that a perspective camera could see through connected non-opaque cells.
 */
final class SceneTerrainOcclusion {
    /**
     * Bounds the dense section grid, including empty sections between occupied ones.
     */
    private static final int MAX_SECTIONS = 32 * 32 * 32;
    /**
     * Bounds the near-plane safety scan to this many cells per axis.
     */
    private static final int MAX_NEAR_SPAN = 4;
    /**
     * Margin in local block units for rounding at near-plane cell boundaries.
     */
    private static final double CLIP_MARGIN = 1e-5;
    /**
     * The cache does not retain a structure or its scene after the viewport releases it.
     */
    private final WeakHashMap<StructureNode, GridCache> grids = new WeakHashMap<>();
    /**
     * Cached flood fills for section identity and revision, even when the scene grid changes.
     */
    private final WeakHashMap<StructureNode.Section, SectionCache> sections = new WeakHashMap<>();
    /**
     * Shared voxel flood-fill workspace used on the render thread.
     */
    private final TerrainSectionLinks.Builder builder = new TerrainSectionLinks.Builder();
    /**
     * World-to-structure affine transform.
     */
    private final MutableMat4 inverseWorld = new MutableMat4();
    /**
     * Canonical clip space to structure-local homogeneous coordinates.
     */
    private final MutableMat4 inverseClip = new MutableMat4();
    /**
     * Camera position in structure-local block units.
     */
    private final MutableVec3 cameraLocal = new MutableVec3();

    /**
     * Accepts only full opaque model blocks as occluders. Other cells can connect sections.
     *
     * @param value platform block state or null for air
     * @return true if the cell can block a visibility path
     */
    static boolean isOpaque(Object value) {
        return value instanceof BlockState state && state.isSolidRender()
                && state.getRenderShape() == RenderShape.MODEL && state.getFluidState().isEmpty();
    }

    /**
     * Resolves a conservative visible set for a camera with a valid origin inside the terrain.
     *
     * @param structure      terrain with opaque models that occupy their entire cell
     * @param world          structure-local to world transform
     * @param viewProjection world to canonical clip space, with near depth at -1
     * @param eye            world-space perspective camera position
     * @return cached visibility, or null when frustum-only rendering is required
     */
    Grid visible(StructureNode structure, Mat4View world, Mat4View viewProjection, Vec3View eye) {
        Aabb bounds = structure.bounds();
        if (bounds == null || !inverseWorld.setInverse(world) || !inverseWorld.transformPoint(eye, cameraLocal)
                || cameraLocal.x() < bounds.minX() || cameraLocal.x() >= bounds.maxX()
                || cameraLocal.y() < bounds.minY() || cameraLocal.y() >= bounds.maxY()
                || cameraLocal.z() < bounds.minZ() || cameraLocal.z() >= bounds.maxZ()) return null;

        Scene scene = structure.scene();
        if (scene == null) return null;
        GridCache cached = grids.get(structure);
        if (cached == null || !cached.scene.refersTo(scene) || cached.revision != scene.revision()) {
            cached = new GridCache(new WeakReference<>(scene), scene.revision(), createGrid(structure));
            grids.put(structure, cached);
        }
        Grid grid = cached.grid;
        if (grid == null) return null;
        int x = (int) Math.floor(cameraLocal.x());
        int y = (int) Math.floor(cameraLocal.y());
        int z = (int) Math.floor(cameraLocal.z());
        int start = grid.index(x >> 4, y >> 4, z >> 4);
        if (start < 0 || grid.isOpaque(x, y, z) || !nearPlaneClear(grid, world, viewProjection)) return null;
        int exits = grid.linksAt(start).fromCell(StructureNode.Section.index(x, y, z));
        grid.traverse(start, exits);
        return grid;
    }

    /**
     * Tests the local AABB of the eye and all four near-plane corners. Each corner is
     * {@code ((P * V * M)^-1 * (sx, sy, -1, 1)) / w}, where {@code sx, sy} are ±1,
     * {@code P * V} is viewProjection, {@code M} is world, and {@code w} is the result's homogeneous component.
     * If it touches a solid cell, clipping could expose disconnected geometry behind that cell.
     *
     * @param grid           section data used to check cells in the near-plane volume
     * @param world          local-to-world matrix
     * @param viewProjection world-to-clip matrix
     * @return true if the segment from the eye to any near-plane point stays in non-opaque cells
     */
    private boolean nearPlaneClear(Grid grid, Mat4View world, Mat4View viewProjection) {
        inverseClip.setProduct(viewProjection, world);
        if (!inverseClip.setInverse(inverseClip)) return false;
        double minX = cameraLocal.x(), maxX = minX;
        double minY = cameraLocal.y(), maxY = minY;
        double minZ = cameraLocal.z(), maxZ = minZ;
        for (int sy = -1; sy <= 1; sy += 2) {
            for (int sx = -1; sx <= 1; sx += 2) {
                double w = inverseClip.transformComponent(3, sx, sy, -1, 1);
                if (!(w > 0) || !Double.isFinite(w)) return false;
                double x = inverseClip.transformComponent(0, sx, sy, -1, 1) / w;
                double y = inverseClip.transformComponent(1, sx, sy, -1, 1) / w;
                double z = inverseClip.transformComponent(2, sx, sy, -1, 1) / w;
                if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return false;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
            }
        }
        if (maxX - minX >= MAX_NEAR_SPAN - 1 || maxY - minY >= MAX_NEAR_SPAN - 1
                || maxZ - minZ >= MAX_NEAR_SPAN - 1) return false;
        for (int y = (int) Math.floor(minY - CLIP_MARGIN); y <= (int) Math.floor(maxY + CLIP_MARGIN); y++) {
            for (int z = (int) Math.floor(minZ - CLIP_MARGIN); z <= (int) Math.floor(maxZ + CLIP_MARGIN); z++) {
                for (int x = (int) Math.floor(minX - CLIP_MARGIN); x <= (int) Math.floor(maxX + CLIP_MARGIN); x++) {
                    if (grid.isOpaque(x, y, z)) return false;
                }
            }
        }
        return true;
    }

    /**
     * Builds a section grid for the current layer cutoff. Missing sections are open space.
     *
     * @param structure source of section references and the visible layer cutoff
     * @return grid bounded by occupied sections, or null if empty or beyond the dense grid budget
     */
    private Grid createGrid(StructureNode structure) {
        Collection<StructureNode.Section> source = structure.sections();
        int topY = structure.topVisibleY();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (StructureNode.Section section : source) {
            if (section.minBlockY() > topY) continue;
            int x = section.minBlockX() >> 4, y = section.minBlockY() >> 4, z = section.minBlockZ() >> 4;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }
        if (minX > maxX) return null;
        int width = maxX - minX + 1, height = maxY - minY + 1, depth = maxZ - minZ + 1;
        if ((long) width * height * depth > MAX_SECTIONS) return null;
        Grid grid = new Grid(minX, minY, minZ, width, height, depth, topY);
        for (StructureNode.Section section : source) {
            if (section.minBlockY() <= topY) {
                grid.contents[grid.index(section.minBlockX() >> 4, section.minBlockY() >> 4,
                        section.minBlockZ() >> 4)] = section;
            }
        }
        return grid;
    }

    /**
     * Retrieves voxel connectivity and builds it on demand when geometry or the cutoff changes.
     *
     * @param section occupied section, or null for open air
     * @param topY    inclusive visible Y in block units
     * @return links for this revision
     */
    private TerrainSectionLinks links(StructureNode.Section section, int topY) {
        if (section == null) return TerrainSectionLinks.OPEN;
        int lastLayer = (int) Math.min(15L, (long) topY - section.minBlockY());
        SectionCache cached = sections.get(section);
        if (cached != null && cached.revision == section.revision() && cached.lastLayer == lastLayer)
            return cached.links;
        var links = builder.build(section, lastLayer);
        sections.put(section, new SectionCache(section.revision(), lastLayer, links));
        return links;
    }

    /**
     * @param scene    weak owner identity
     * @param revision revision of scene content when the grid was populated
     * @param grid     section grid, or null when it would exceed the capacity
     */
    private record GridCache(WeakReference<Scene> scene, long revision, Grid grid) {
    }

    /**
     * @param revision  section geometry revision
     * @param lastLayer last eligible local Y, inclusive
     * @param links     open voxel connectivity
     */
    private record SectionCache(long revision, int lastLayer, TerrainSectionLinks links) {
    }

    /**
     * Dense local grid and allocation-free traversal state for one structure.
     */
    final class Grid {
        /**
         * First section on each axis in structure-local section coordinates.
         */
        private final int minX, minY, minZ;
        /**
         * Section count along each axis and the size of one horizontal plane.
         */
        private final int width, height, depth, plane;
        /**
         * Inclusive visible layer in block units.
         */
        private final int topY;
        /**
         * Sections in Y/Z/X order, with null indicating empty space.
         */
        private final StructureNode.Section[] contents;
        /**
         * Per-grid references to lazily resolved connectivity, indexed the same way as contents.
         */
        private final TerrainSectionLinks[] connectivity;
        /**
         * One bit for each visited entrance face.
         */
        private final byte[] arrived;
        /**
         * One bit for each exit face queued from this section.
         */
        private final byte[] sent;
        /**
         * Marks reached sections and adjacent sections whose models can overhang.
         */
        private final boolean[] keep;
        /**
         * Queue of packed section indices and incoming faces.
         */
        private final int[] queue;
        /**
         * Start section and its open face mask for the most recent visibility traversal.
         */
        private int lastStart = -1, lastExits;

        /**
         * Preallocates traversal storage sized to one visit per section and entrance face.
         *
         * @param minX   minimum section X
         * @param minY   minimum section Y
         * @param minZ   minimum section Z
         * @param width  section count along X
         * @param height section count along Y
         * @param depth  section count along Z
         * @param topY   inclusive visible block Y
         */
        private Grid(int minX, int minY, int minZ, int width, int height, int depth, int topY) {
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.width = width;
            this.height = height;
            this.depth = depth;
            this.plane = width * depth;
            this.topY = topY;
            int cells = plane * height;
            contents = new StructureNode.Section[cells];
            connectivity = new TerrainSectionLinks[cells];
            arrived = new byte[cells];
            sent = new byte[cells];
            keep = new boolean[cells];
            queue = new int[cells * TerrainSectionLinks.FACE_COUNT + 1];
        }

        /**
         * Computes the index {@code ((y-minY)*depth + z-minZ)*width + x-minX}.
         *
         * @param x section X
         * @param y section Y
         * @param z section Z
         * @return array index or -1 outside the grid
         */
        private int index(int x, int y, int z) {
            x -= minX;
            y -= minY;
            z -= minZ;
            return x < 0 || x >= width || y < 0 || y >= height || z < 0 || z >= depth
                    ? -1 : y * plane + z * width + x;
        }

        /**
         * Reads a single cell for the near-plane safety check.
         *
         * @param x local block X
         * @param y local block Y
         * @param z local block Z
         * @return whether the visible cell is opaque
         */
        private boolean isOpaque(int x, int y, int z) {
            int i = index(x >> 4, y >> 4, z >> 4);
            return y <= topY && i >= 0 && contents[i] != null
                    && SceneTerrainOcclusion.isOpaque(contents[i].state(StructureNode.Section.index(x, y, z)));
        }

        /**
         * Resolves links once for this grid revision.
         *
         * @param id index of an in-bounds section
         * @return local connectivity for the section or shared open connectivity for air
         */
        private TerrainSectionLinks linksAt(int id) {
            TerrainSectionLinks result = connectivity[id];
            if (result == null) connectivity[id] = result = links(contents[id], topY);
            return result;
        }

        /**
         * Follows open paths to adjacent sections. A reached wall is kept even when no route crosses it.
         * Matching entrance cells at a section boundary is optional for conservatism, so each exit
         * can enter any opening on the opposite face. A straight ray moves monotonically along each
         * axis, so traversal may move out from the start or stay on its plane along that axis.
         *
         * @param start      index of the camera section
         * @param startExits mask of faces connected to the camera cell
         */
        private void traverse(int start, int startExits) {
            if (start == lastStart && startExits == lastExits) return;
            Arrays.fill(arrived, (byte) 0);
            Arrays.fill(sent, (byte) 0);
            Arrays.fill(keep, false);
            int tail = 1;
            int startFace = TerrainSectionLinks.FACE_COUNT;
            int startX = start % width, startY = start / plane, startZ = (start % plane) / width;
            queue[0] = (start << 3) | startFace;
            for (int head = 0; head < tail; head++) {
                int id = queue[head] >>> 3, face = queue[head] & 7;
                keep[id] = true;
                int exits = face == startFace ? startExits : linksAt(id).fromFace(face);
                int unsent = exits & ~sent[id];
                if (face != startFace && unsent == 0) continue;
                int x = id % width, y = id / plane, z = (id % plane) / width;
                if (sent[id] == 0) keepOverhangs(x, y, z);
                sent[id] |= (byte) exits;
                if (x != startX) unsent &= ~(1 << (x > startX ? 0 : 1));
                if (y != startY) unsent &= ~(1 << (y > startY ? 2 : 3));
                if (z != startZ) unsent &= ~(1 << (z > startZ ? 4 : 5));
                while (unsent != 0) {
                    int side = Integer.numberOfTrailingZeros(unsent);
                    unsent &= unsent - 1;
                    int next = switch (side) {
                        case 0 -> x > 0 ? id - 1 : -1;
                        case 1 -> x + 1 < width ? id + 1 : -1;
                        case 2 -> y > 0 ? id - plane : -1;
                        case 3 -> y + 1 < height ? id + plane : -1;
                        case 4 -> z > 0 ? id - width : -1;
                        default -> z + 1 < depth ? id + width : -1;
                    };
                    int entry = side ^ 1;
                    if (next < 0 || (arrived[next] & (1 << entry)) != 0) continue;
                    arrived[next] |= (byte) (1 << entry);
                    queue[tail++] = (next << 3) | entry;
                }
            }
            lastStart = start;
            lastExits = startExits;
        }

        /**
         * Keeps geometry in the one-section shell around a reached open section. Models can protrude up to
         * two blocks across faces, edges and corners under the terrain rendering contract.
         *
         * @param x grid-relative section X
         * @param y grid-relative section Y
         * @param z grid-relative section Z
         */
        private void keepOverhangs(int x, int y, int z) {
            int firstX = Math.max(0, x - 1), lastX = Math.min(width - 1, x + 1);
            for (int ny = Math.max(0, y - 1); ny <= Math.min(height - 1, y + 1); ny++) {
                for (int nz = Math.max(0, z - 1); nz <= Math.min(depth - 1, z + 1); nz++) {
                    int row = ny * plane + nz * width;
                    Arrays.fill(keep, row + firstX, row + lastX + 1, true);
                }
            }
        }

        /**
         * Reads camera visibility for the section before its mesh is baked or collected.
         *
         * @param section candidate section with visible layers
         * @return true if its geometry could be visible
         */
        boolean keeps(StructureNode.Section section) {
            int i = index(section.minBlockX() >> 4, section.minBlockY() >> 4, section.minBlockZ() >> 4);
            return i < 0 || keep[i];
        }
    }
}
