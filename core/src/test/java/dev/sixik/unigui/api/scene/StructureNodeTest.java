package dev.sixik.unigui.api.scene;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.math.Aabb;
import dev.sixik.unigui.api.math.MutableMat4;
import dev.sixik.unigui.api.math.MutableQuat;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.math.Ray;
import dev.sixik.unigui.widgets.rendering.Scene3D;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Общая логика {@link StructureNode} на платформе со строковыми состояниями.
 */
class StructureNodeTest {
    @AfterEach
    void uninstall() {
        ScenePlatform.install(null);
    }

    @Test
    void setBlock_atSectionCorner_invalidatesNearbySectionsAndScene() {
        StructureNode structure = new StructureNode(new FakePlatform());
        structure.setBlock(15, 15, 15, "minecraft:stone");
        structure.setBlock(16, 16, 16, "minecraft:stone");
        structure.setBlock(32, 32, 32, "minecraft:stone");
        Scene scene = new Scene().addRoot(structure);
        var sections = structure.sections().iterator();
        StructureNode.Section changed = sections.next();
        StructureNode.Section diagonal = sections.next();
        StructureNode.Section far = sections.next();
        long changedBefore = changed.revision();
        long diagonalBefore = diagonal.revision();
        long farBefore = far.revision();
        long sceneBefore = scene.revision();

        structure.setBlock(15, 15, 15, "minecraft:glass");
        structure.setBlock(15, 15, 15, "minecraft:glass");

        assertEquals(changedBefore + 1, changed.revision());
        assertEquals(diagonalBefore + 1, diagonal.revision());
        assertEquals(farBefore, far.revision());
        assertEquals(sceneBefore + 1, scene.revision());
        assertEquals("minecraft:glass", structure.block(15, 15, 15));

        structure.setBlock(15, 15, 15, "minecraft:air");
        assertEquals(2, structure.sections().size());
        assertNull(structure.block(15, 15, 15));
        assertEquals(diagonalBefore + 2, diagonal.revision());
        assertEquals(2, structure.blockCount());
    }

    @Test
    void cells_useLocalIndicesForNegativeCoordinates() {
        StructureNode structure = new StructureNode(new FakePlatform()).setBlock(-1, -17, 5, "minecraft:dirt");
        StructureNode.Section section = structure.sections().iterator().next();
        int index = StructureNode.Section.index(-1, -17, 5);

        assertEquals(-16, section.minBlockX());
        assertEquals(-32, section.minBlockY());
        assertEquals(0, section.minBlockZ());
        assertEquals("minecraft:dirt", section.state(index));
        assertEquals(-1, section.minBlockX() + StructureNode.Section.localX(index));
        assertEquals(-17, section.minBlockY() + StructureNode.Section.localY(index));
        assertEquals(5, section.minBlockZ() + StructureNode.Section.localZ(index));
        assertEquals(1, section.blockCount());
    }

    @Test
    void positions_outsideMinecraftRange_areRejectedAndReadAsEmpty() {
        StructureNode structure = new StructureNode(new FakePlatform());

        assertThrows(IllegalArgumentException.class, () -> structure.setBlock(0, 2048, 0, "minecraft:stone"));
        assertThrows(IllegalArgumentException.class, () -> structure.setBlock(1 << 25, 0, 0, "minecraft:stone"));
        structure.setBlock(StructureNode.MIN_HORIZONTAL, StructureNode.MIN_Y, StructureNode.MAX_HORIZONTAL, "minecraft:stone");
        assertEquals("minecraft:stone",
                structure.block(StructureNode.MIN_HORIZONTAL, StructureNode.MIN_Y, StructureNode.MAX_HORIZONTAL));
        assertNull(structure.block(0, 5000, 0));
    }

    @Test
    void platform_isTakenFromInstalledOneOnFirstWrite() {
        StructureNode structure = new StructureNode();
        assertThrows(IllegalStateException.class, () -> structure.setBlock(0, 0, 0, "minecraft:stone"));
        assertNull(structure.platform());

        FakePlatform platform = new FakePlatform();
        ScenePlatform.install(platform);
        structure.setBlock(0, 0, 0, "minecraft:stone");
        ScenePlatform.install(new FakePlatform());
        structure.setBlock(1, 0, 0, "minecraft:stone");

        assertSame(platform, structure.platform());
        assertEquals(2, platform.blockCalls);
    }

    @Test
    void invalidOrUnavailableBlocks_areReported() {
        FakePlatform platform = new FakePlatform();
        StructureNode structure = new StructureNode(platform);

        assertThrows(IllegalArgumentException.class, () -> structure.setBlock(0, 0, 0, "minecraft:missing"));
        assertThrows(IllegalArgumentException.class, () -> structure.setBlock(0, 0, 0, "bad id["));
        platform.ready = false;
        assertThrows(IllegalStateException.class, () -> structure.setBlock(0, 0, 0, "minecraft:stone"));
        assertEquals(0, structure.blockCount());
    }

    @Test
    void nativeBlocks_passThroughPlatformWithMetadata() {
        StructureNode structure = new StructureNode(new FakePlatform());
        structure.setBlock(0, 0, 0, (Object) "wool", 14).setBlock(1, 0, 0, (Object) "stone");

        assertEquals("native:wool@14", structure.block(0, 0, 0));
        assertEquals("native:stone", structure.block(1, 0, 0));
    }

    @Test
    void blockEntities_areCreatedAtTheirPositionAndKeptForCompatibleStates() {
        FakePlatform platform = new FakePlatform();
        StructureNode structure = new StructureNode(platform);
        structure.setBlock(3, 4, 5, "minecraft:chest[facing=north]");
        Object entity = structure.blockEntity(3, 4, 5);
        structure.setBlock(3, 4, 5, "minecraft:chest[facing=south]");
        StructureNode.Section section = structure.sections().iterator().next();

        assertSame(entity, structure.blockEntity(3, 4, 5));
        assertEquals(List.of("3,4,5", "3,4,5"), platform.blockEntityPositions);
        assertEquals(1, section.blockEntityCount());

        Object loaded = new Object();
        structure.setBlockEntity(3, 4, 5, loaded);
        assertSame(loaded, structure.blockEntity(3, 4, 5));
        assertThrows(IllegalArgumentException.class, () -> structure.setBlockEntity(0, 0, 0, loaded));

        structure.removeBlock(3, 4, 5);
        assertNull(structure.blockEntity(3, 4, 5));
        assertEquals(0, structure.sections().size());
    }

    /** Проверяет границы для picking и отсечения после удаления крайнего блока. */
    @Test
    void bounds_whenRemovingOuterBlocks_shrinksAndClears() {
        StructureNode structure = new StructureNode(new FakePlatform());
        assertNull(structure.bounds());

        structure.setBlock(-2, -1, 0, "minecraft:stone").setBlock(16, 2, 4, "minecraft:stone");
        assertEquals(new Aabb(-2, -1, 0, 17, 3, 5), structure.bounds());
        structure.removeBlock(-2, -1, 0);
        assertEquals(new Aabb(16, 2, 4, 17, 3, 5), structure.bounds());
        structure.setBlock(16, 2, 4, "minecraft:air");
        assertNull(structure.bounds());
    }

    /** Проверяет отсечение слоёв, изменение границ и перестроение граней на стыке секций. */
    @Test
    void setTopVisibleY_atSectionBoundary_updatesVisibleBlocksAndBounds() {
        StructureNode structure = new StructureNode(new FakePlatform());
        structure.setBlock(0, 15, 0, "minecraft:stone").setBlock(0, 16, 0, "minecraft:stone");
        var sections = structure.sections().iterator();
        var lower = sections.next();
        var upper = sections.next();
        long lowerRevision = lower.revision();
        long upperRevision = upper.revision();

        structure.setTopVisibleY(15);
        assertEquals("minecraft:stone", structure.block(0, 16, 0));
        assertNull(structure.visibleBlock(0, 16, 0));
        assertEquals("minecraft:stone", structure.visibleBlock(0, 15, 0));
        assertEquals(new Aabb(0, 15, 0, 1, 16, 1), structure.bounds());
        assertEquals(lowerRevision + 1, lower.revision());
        assertEquals(upperRevision + 1, upper.revision());
        structure.setTopVisibleY(Integer.MIN_VALUE);
        assertNull(structure.bounds());
        structure.setTopVisibleY(Integer.MAX_VALUE);
        assertEquals(new Aabb(0, 15, 0, 1, 17, 1), structure.bounds());
    }

    /** Проверяет время открытия слоёв и сохранение конечного среза. */
    @Test
    void playAssembly_withNegativeAndHiddenLayers_revealsOnlyTheRequestedSlice() {
        Scene3D viewport = new Scene3D();
        StructureNode structure = new StructureNode(new FakePlatform());
        structure.setBlock(0, -2, 0, "minecraft:stone").setBlock(0, 0, 0, "minecraft:stone")
                .setBlock(0, 4, 0, "minecraft:stone");
        viewport.scene().addRoot(structure);
        structure.playAssembly(viewport, 0.75f, 2);

        assertNull(structure.bounds());
        viewport.tick(new FrameContext(1, 0.25f, 0, FramePhase.ANIMATION));
        assertEquals(-2, structure.topVisibleY());
        assertEquals(new Aabb(0, -2, 0, 1, -1, 1), structure.bounds());
        viewport.tick(new FrameContext(2, 0.25f, 0, FramePhase.ANIMATION));
        assertEquals(-1, structure.topVisibleY());
        viewport.tick(new FrameContext(3, 0.25f, 0, FramePhase.ANIMATION));
        assertEquals(2, structure.topVisibleY());
        assertEquals(new Aabb(0, -2, 0, 1, 1, 1), structure.bounds());
        assertNull(structure.visibleBlock(0, 4, 0));
    }

    /** Проверяет замену активной анимации мгновенным показом и проверку аргументов. */
    @Test
    void playAssembly_whenReplacedWithZeroDuration_keepsNewLimit() {
        Scene3D viewport = new Scene3D();
        StructureNode structure = new StructureNode(new FakePlatform()).setBlock(0, 0, 0, "minecraft:stone");
        assertThrows(IllegalArgumentException.class, () -> structure.playAssembly(viewport, 1, 0));
        viewport.scene().addRoot(structure);
        assertThrows(IllegalArgumentException.class, () -> structure.playAssembly(viewport, Float.NaN, 0));
        structure.playAssembly(viewport, 1, 0);
        structure.playAssembly(viewport, 0, -5);

        viewport.tick(new FrameContext(1, 0.25f, 0, FramePhase.ANIMATION));
        assertEquals(-5, structure.topVisibleY());
    }

    /** Проверяет дальность от мировых границ и совместимость с послойным просмотром. */
    @Test
    void distantMesh_forTransformedStructure_switchesByWorldDistanceAndRespectsSlice() {
        Mesh3D proxy = new Mesh3D(new float[]{0, 0, 0, 2, 0, 0, 0, 1, 0}, null, null, null, new int[]{0, 1, 2});
        StructureNode structure = new StructureNode(new FakePlatform()).setBlock(0, 0, 0, "minecraft:stone")
                .setBlock(1, 0, 0, "minecraft:stone").setDistantMesh(proxy, null, 3);
        structure.setPosition(10, 0, 20).setRotation(new MutableQuat().setYawPitch(Math.PI / 2, 0)).setScale(2, 1, 1);
        MutableMat4 world = structure.worldMatrix(new MutableMat4());
        MutableVec3 eye = new MutableVec3(10, 0.5f, 14);

        assertNull(structure.distantMesh(eye, world));
        eye.set(10, 0.5f, 12);
        var distant = structure.distantMesh(eye, world);
        assertSame(proxy, distant.mesh());
        assertSame(Material.DEFAULT, distant.material());
        assertNull(structure.distantMesh(null, world));
        structure.setTopVisibleY(0);
        assertNull(structure.distantMesh(eye, world));
        structure.setTopVisibleY(Integer.MAX_VALUE).removeBlock(1, 0, 0);
        assertNull(structure.distantMesh(eye, world));
    }

    /** Проверяет свободные ячейки, срез высоты и координаты видимого блока. */
    @Test
    void pick_onSparseStructure_findsNearestVisibleCell() {
        StructureNode structure = new StructureNode(new FakePlatform());
        structure.setBlock(0, 0, 0, "minecraft:stone")
                .setBlock(0, 0, -17, "minecraft:stone")
                .setBlock(2, 0, 0, "minecraft:stone");
        Camera3D camera = new Camera3D().setViewport(100, 100).setOrthographic(4, 0.1f, 40);
        new OrbitCameraController(camera, new MutableVec3(1.5f, 0.5f, 0), 5);
        var picker = new ScenePicker();
        var cell = new MutableVec3();
        Scene scene = new Scene().addRoot(structure);

        assertNull(picker.pick(scene, camera, 50, 50, cell));
        assertSame(structure, picker.pick(scene, camera, 25, 50, cell));
        assertEquals(0, cell.z(), 0);
        structure.removeBlock(0, 0, 0);
        assertSame(structure, picker.pick(scene, camera, 25, 50, cell));
        assertEquals(-17, cell.z(), 0);
        structure.setTopVisibleY(-1);
        assertNull(picker.pick(scene, camera, 25, 50, cell));
    }

    /** Checks tie order at a voxel corner and includes cells touched only along a face. */
    @Test
    void pick_onGridBoundaries_preservesClosedCellIntersectionsAndTieOrder() {
        StructureNode structure = new StructureNode(new FakePlatform())
                .setBlock(0, 1, 0, "minecraft:stone")
                .setBlock(1, 0, 0, "minecraft:stone");
        Ray ray = new Ray();
        MutableVec3 cell = new MutableVec3();
        ray.set(new MutableVec3(0.5f, 0.5f, 0), 1, 1, 0);
        assertEquals(Math.sqrt(0.5), structure.intersectPickBounds(ray, 0, 1, cell), Math.ulp(1.0));
        assertArrayEquals(new float[]{1, 0, 0}, new float[]{cell.x(), cell.y(), cell.z()}, 0.0f);

        structure.setBlock(16, -1, -1, "minecraft:stone").setBlock(15, -1, -1, "minecraft:stone");
        ray.set(new MutableVec3(16, 0, 2), 0, 0, -1);
        assertEquals(2, structure.intersectPickBounds(ray, 0, 2, cell), 0.0);
        assertArrayEquals(new float[]{16, -1, -1}, new float[]{cell.x(), cell.y(), cell.z()}, 0.0f);
        assertEquals(Double.POSITIVE_INFINITY, structure.intersectPickBounds(ray, 0, Math.nextDown(2.0), cell), 0.0);

        ray.set(new MutableVec3(16, 0, 0), 1, 0, 0);
        assertEquals(0, structure.intersectPickBounds(ray, 0, 0, cell), 0.0);
        assertArrayEquals(new float[]{16, -1, -1}, new float[]{cell.x(), cell.y(), cell.z()}, 0.0f);
    }

    /** Checks local hit coordinates and world-space clipping through the public picker. */
    @Test
    void pick_withMirroredNonuniformScale_respectsCameraClipPlanes() {
        StructureNode structure = new StructureNode(new FakePlatform()).setBlock(1, 2, 3, "minecraft:stone");
        structure.setPosition(3, 3, -4).setScale(2, 1, -3);
        Scene scene = new Scene().addRoot(structure);
        float fov = (float) (Math.PI / 3);
        Camera3D camera = new Camera3D().setViewport(100, 100).setPosition(6, 5.5f, 0)
                .setPerspective(fov, 0.1f, 12);
        ScenePicker picker = new ScenePicker();
        MutableVec3 cell = new MutableVec3();

        assertNull(picker.pick(scene, camera, 50, 50, cell));
        camera.setPerspective(fov, 0.1f, 20);
        assertSame(structure, picker.pick(scene, camera, 50, 50, cell));
        assertArrayEquals(new float[]{1, 2, 3}, new float[]{cell.x(), cell.y(), cell.z()}, 0.0f);
        camera.setPerspective(fov, 17, 20);
        assertNull(picker.pick(scene, camera, 50, 50, cell));
    }

    /** Compares grid traversal with exhaustive closed-box intersections at non-integral and exact grid positions. */
    @Test
    void pick_onRandomRays_matchesExhaustiveCellScan() {
        var random = new Random(480729);
        StructureNode structure = new StructureNode(new FakePlatform());
        for (int i = 0; i < 1200; i++) {
            structure.setBlock(random.nextInt(41) - 20, random.nextInt(33) - 16, random.nextInt(41) - 20, "minecraft:stone");
        }
        Ray ray = new Ray();
        MutableVec3 origin = new MutableVec3();
        for (int i = 0; i < 3500; i++) {
            structure.setTopVisibleY(i % 13 == 0 ? random.nextInt(33) - 16 : Integer.MAX_VALUE);
            origin.set((random.nextInt(101) - 50) * 0.5f, (random.nextInt(81) - 40) * 0.5f,
                    (random.nextInt(101) - 50) * 0.5f);
            if (ray.set(origin, random.nextInt(7) - 3, random.nextInt(7) - 3, random.nextInt(7) - 3)) {
                assertMatchesCellScan(structure, ray, i % 3 == 0 ? random.nextInt(25) : Double.POSITIVE_INFINITY);
            }
            if (i % 5 == 0 && ray.set(origin, random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5)) {
                assertMatchesCellScan(structure, ray, Double.POSITIVE_INFINITY);
            }
        }
    }

    /** Checks compatibility at the extremes of ray and block coordinate precision. */
    @Test
    void pick_withExtremeCoordinates_matchesExhaustiveCellScan() {
        int x = (1 << 24) + 2;
        StructureNode structure = new StructureNode(new FakePlatform())
                .setBlock(x, 0, 0, "minecraft:stone")
                .setBlock(0, 0, 0, "minecraft:stone")
                .setBlock(16, -1, -1, "minecraft:stone");
        Ray ray = new Ray();
        ray.set(new MutableVec3(x, 0.5f, 4), 0, 0, -1);
        assertMatchesCellScan(structure, ray, Double.POSITIVE_INFINITY);
        ray.set(new MutableVec3(Float.MAX_VALUE, 0.5f, 0.5f), -1, 0, 0);
        assertMatchesCellScan(structure, ray, Double.POSITIVE_INFINITY);
        ray.set(new MutableVec3(16, 0, 3), -Double.MIN_VALUE, -0.0, -1);
        assertMatchesCellScan(structure, ray, Double.POSITIVE_INFINITY);
    }

    /**
     * Compares a grid traversal against closed AABBs using the original section and cell order.
     *
     * @param structure structure containing the candidate cells
     * @param ray normalized local ray
     * @param limit inclusive maximum hit distance in scene units
     */
    private static void assertMatchesCellScan(StructureNode structure, Ray ray, double limit) {
        MutableVec3 actual = new MutableVec3(7, 8, 9);
        MutableVec3 expected = new MutableVec3(7, 8, 9);
        double best = Double.POSITIVE_INFINITY;
        for (StructureNode.Section section : structure.sections()) {
            int x = section.minBlockX(), y = section.minBlockY(), z = section.minBlockZ();
            int upperY = (int) Math.min((long) structure.topVisibleY() + 1, y + 16);
            double sectionEntry = ray.intersectAabb(x, y, z, x + 16, upperY, z + 16);
            if (sectionEntry > limit || sectionEntry >= best) continue;
            for (int index = 0; index < StructureNode.Section.VOLUME; index++) {
                if (section.state(index) == null) continue;
                int bx = x + StructureNode.Section.localX(index);
                int by = y + StructureNode.Section.localY(index);
                int bz = z + StructureNode.Section.localZ(index);
                if (by >= upperY) continue;
                double distance = ray.intersectAabb(bx, by, bz, bx + 1, by + 1, bz + 1);
                if (distance <= limit && distance < best) {
                    best = distance;
                    expected.set(bx, by, bz);
                }
            }
        }
        var origin = ray.origin(new MutableVec3());
        var direction = ray.direction(new MutableVec3());
        // Both implementations derive the distance from the same cell plane and divide at double precision.
        assertEquals(best, structure.intersectPickBounds(ray, 0, limit, actual), 0.0,
                () -> "origin=" + origin + ", direction=" + direction + ", limit=" + limit);
        assertArrayEquals(new float[]{expected.x(), expected.y(), expected.z()}, new float[]{actual.x(), actual.y(), actual.z()},
                0.0f, () -> "origin=" + origin + ", direction=" + direction + ", limit=" + limit);
    }

    @Test
    void sections_viewIsReadOnly() {
        StructureNode structure = new StructureNode(new FakePlatform()).setBlock(0, 0, 0, "minecraft:stone");
        assertThrows(UnsupportedOperationException.class, () -> structure.sections().clear());
    }

    /** Checks the independent cache revision, including geometry changes at a block entity boundary. */
    @Test
    void blockGeometryRevision_tracksBakingInputsAndIgnoresSceneProperties() {
        StructureNode structure = new StructureNode(new FakePlatform()).setBlock(15, 0, 0, "minecraft:chest")
                .setBlock(16, 0, 0, "minecraft:stone");
        Scene scene = new Scene().addRoot(structure);
        long geometry = structure.blockGeometryRevision();
        structure.setPosition(1, 2, 3).setOcclusionCulling(true);
        structure.setReceiveShadow(false);
        scene.setMaterialTime(1);
        assertEquals(geometry, structure.blockGeometryRevision());
        var neighbor = List.copyOf(structure.sections()).get(1);
        long neighborRevision = neighbor.revision();
        structure.setBlockEntity(15, 0, 0, new Object());
        assertEquals(++geometry, structure.blockGeometryRevision());
        assertEquals(neighborRevision + 1, neighbor.revision());
        structure.setTopVisibleY(0).setTerrainRendering(true);
        geometry += 2;
        assertEquals(geometry, structure.blockGeometryRevision());
        var edit = sectionUpdate(1, 0, 0, "minecraft:dirt");
        structure.applySections(List.of(edit));
        structure.applySections(List.of(edit));
        assertEquals(geometry + 1, structure.blockGeometryRevision());
    }

    /** Checks replacement, removal and mesh invalidation at a negative section boundary. */
    @Test
    void setSection_whenReplacingBlocks_preservesCompatibleEntitiesAndInvalidatesNeighborsOnce() {
        StructureNode structure = new StructureNode(new FakePlatform());
        structure.setBlock(0, -1, -1, "minecraft:stone");
        structure.setBlock(-1, -1, -1, "minecraft:chest[facing=north]");
        Object entity = structure.blockEntity(-1, -1, -1);
        StructureNode.Section neighbor = structure.sections().iterator().next();
        long revision = neighbor.revision();
        Scene scene = new Scene().addRoot(structure);
        long sceneRevision = scene.revision();
        Object[] blocks = new Object[StructureNode.Section.VOLUME];
        int cell = StructureNode.Section.index(-1, -1, -1);
        blocks[cell] = "minecraft:chest[facing=south]";
        blocks[0] = "minecraft:dirt";

        structure.setSection(-1, -1, -1, blocks);
        structure.setSection(-1, -1, -1, blocks);
        blocks[0] = "minecraft:air";

        assertEquals(revision + 1, neighbor.revision());
        assertEquals(sceneRevision + 1, scene.revision());
        assertEquals(3, structure.blockCount());
        assertSame(entity, structure.blockEntity(-1, -1, -1));
        assertEquals("minecraft:dirt", structure.block(-16, -16, -16));
        assertEquals(new Aabb(-18, -18, -18, 2, 2, 2), structure.sections().stream().toList().get(1).terrainBounds());

        blocks[cell] = null;
        structure.setSection(-1, -1, -1, blocks);
        assertEquals(1, structure.blockCount());
        assertEquals(1, structure.sections().size());
        assertNull(structure.blockEntity(-1, -1, -1));
        assertThrows(IllegalArgumentException.class, () -> structure.setSection(0, Integer.MAX_VALUE, 0, blocks));
        assertThrows(IllegalArgumentException.class, () -> structure.setSection(0, 0, 0, new Object[1]));
    }

    /** Checks that overlapping neighborhoods invalidate each affected section only once per batch. */
    @Test
    void applySections_invalidatesOnlyChangedSectionsAndTheirNeighbors() {
        FakePlatform platform = new FakePlatform();
        StructureNode structure = new StructureNode(platform)
                .setBlock(0, 0, 0, "minecraft:chest[facing=north]")
                .setBlock(16, 0, 0, "minecraft:stone")
                .setBlock(16, 16, 16, "minecraft:stone")
                .setBlock(64, 0, 0, "minecraft:stone");
        Scene scene = new Scene().addRoot(structure);
        long revision = scene.revision();
        var before = List.copyOf(structure.sections());
        long[] sectionRevisions = before.stream().mapToLong(StructureNode.Section::revision).toArray();
        Object entity = structure.blockEntity(0, 0, 0);
        var chest = sectionUpdate(0, 0, 0, "minecraft:chest[facing=south]");
        var dirt = sectionUpdate(1, 0, 0, "minecraft:dirt");

        structure.applySections(List.of(chest, dirt));

        var after = List.copyOf(structure.sections());
        for (int i = 0; i < 3; i++) assertEquals(sectionRevisions[i] + 1, after.get(i).revision());
        assertSame(before.get(2), after.get(2));
        assertSame(before.get(3), after.get(3));
        assertEquals(sectionRevisions[3], after.get(3).revision());
        assertSame(entity, structure.blockEntity(0, 0, 0));
        assertEquals("minecraft:dirt", structure.block(16, 0, 0));
        assertEquals(revision + 1, scene.revision());
        assertEquals(4, structure.blockCount());

        dirt.blocks()[1] = "minecraft:air";
        structure.applySections(List.of(dirt, chest, StructureNode.SectionUpdate.remove(9, 0, 0)));
        assertEquals(after, List.copyOf(structure.sections()));
        assertEquals(sectionRevisions[2] + 1, after.get(2).revision());
        assertEquals(revision + 1, scene.revision());
        assertEquals(List.of("0,0,0", "0,0,0"), platform.blockEntityPositions);

        structure.applySections(List.of(StructureNode.SectionUpdate.remove(1, 0, 0)));
        assertNull(structure.block(16, 0, 0));
        assertEquals(3, structure.blockCount());
        assertEquals(sectionRevisions[2] + 2, after.get(2).revision());
        assertEquals(sectionRevisions[3], after.get(3).revision());
        assertEquals(revision + 2, scene.revision());
    }

    /** Checks explicit removals, omitted sections, the block count and the cached bounds after import. */
    @Test
    void replaceSections_removesOmittedSectionsAndAcceptsAnEmptySnapshot() {
        var left = sectionUpdate(-2, 0, 0, "minecraft:stone");
        var right = sectionUpdate(2, 0, 0, "minecraft:dirt");
        StructureNode structure = new StructureNode(new FakePlatform()).replaceSections(List.of(left, right));
        Scene scene = new Scene().addRoot(structure);
        long revision = scene.revision();
        assertEquals(new Aabb(-32, 0, 0, 33, 1, 1), structure.bounds());

        structure.applySections(List.of(StructureNode.SectionUpdate.remove(-2, 0, 0)));
        var remaining = structure.sections().iterator().next();
        assertEquals(new Aabb(32, 0, 0, 33, 1, 1), structure.bounds());
        assertEquals(1, structure.blockCount());
        structure.replaceSections(List.of(right));
        assertSame(remaining, structure.sections().iterator().next());
        assertEquals(revision + 1, scene.revision());

        structure.replaceSections(List.of(left));
        assertNull(structure.block(32, 0, 0));
        assertEquals(new Aabb(-32, 0, 0, -31, 1, 1), structure.bounds());
        assertEquals(1, structure.blockCount());
        structure.replaceSections(List.of());
        structure.replaceSections(List.of());
        assertNull(structure.bounds());
        assertEquals(0, structure.blockCount());
        assertEquals(0, structure.sections().size());
        assertEquals(revision + 3, scene.revision());
    }

    /** Checks that invalid input is rejected before committing blocks or updating existing block entities. */
    @Test
    void applySections_rejectsInvalidInputBeforeApplyingAnyEdits() {
        FakePlatform platform = new FakePlatform();
        StructureNode structure = new StructureNode(platform).setBlock(0, 0, 0, "minecraft:chest[facing=north]");
        Scene scene = new Scene().addRoot(structure);
        long revision = scene.revision();
        var section = structure.sections().iterator().next();
        var changed = sectionUpdate(0, 0, 0, "minecraft:chest[facing=south]");

        assertThrows(IllegalArgumentException.class,
                () -> structure.applySections(List.of(changed, StructureNode.SectionUpdate.remove(0, 0, 0))));
        var invalid = sectionUpdate(1, 0, 0, "minecraft:invalid_native_state");
        assertThrows(IllegalArgumentException.class, () -> structure.replaceSections(List.of(changed, invalid)));
        assertThrows(IllegalArgumentException.class, () -> StructureNode.SectionUpdate.remove(0, Integer.MAX_VALUE, 0));
        assertThrows(IllegalArgumentException.class, () -> new StructureNode.SectionUpdate(0, 0, 0, new Object[1]));

        assertSame(section, structure.sections().iterator().next());
        assertEquals("minecraft:chest[facing=north]", structure.block(0, 0, 0));
        assertEquals(List.of("0,0,0"), platform.blockEntityPositions);
        assertEquals(revision, scene.revision());
    }

    /**
     * Creates an update with one occupied cell at the section origin.
     *
     * @param x section X
     * @param y section Y
     * @param z section Z
     * @param state input block state for the first cell
     * @return the replacement update
     */
    private static StructureNode.SectionUpdate sectionUpdate(int x, int y, int z, String state) {
        Object[] cells = new Object[StructureNode.Section.VOLUME];
        cells[0] = state;
        return new StructureNode.SectionUpdate(x, y, z, cells);
    }

    /**
     * Платформа на строках: состояние — текст блока, воздух — {@code minecraft:air}, block entity есть у сундуков.
     */
    private static final class FakePlatform implements ScenePlatform {
        private int blockCalls;
        private boolean ready = true;
        private final List<String> blockEntityPositions = new ArrayList<>();

        @Override
        public Object resolveBlock(BlockSpec spec) {
            blockCalls++;
            if (spec.id().contains("missing")) throw new IllegalArgumentException("Unknown block: " + spec);
            return ready ? spec.text() : null;
        }

        @Override
        public Object nativeBlock(Object block, int meta) {
            if ("minecraft:invalid_native_state".equals(block)) throw new IllegalArgumentException("Invalid native state");
            if (block instanceof String state && state.startsWith("minecraft:")) return state;
            return "native:" + block + (meta >= 0 ? "@" + meta : "");
        }

        @Override
        public boolean isAirBlock(Object state) {
            return state.equals("minecraft:air");
        }

        @Override
        public Object blockEntity(Object state, Object previous, int x, int y, int z) {
            if (!state.toString().startsWith("minecraft:chest")) return null;
            blockEntityPositions.add(x + "," + y + "," + z);
            return previous != null ? previous : new Object();
        }
    }
}
