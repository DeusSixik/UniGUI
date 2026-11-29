package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.math.MutableMat4;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.scene.Camera3D;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.api.scene.StructureNode;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks viewport-independent voxel connectivity and camera-specific visibility without a GPU. */
final class SceneTerrainOcclusionTest {
    /** Initializes vanilla block states for the real opacity predicate. */
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A cell in one half of a divided tunnel cannot reach the other entrance. */
    @Test
    void sectionLinks_disconnectedTunnels_doNotConnectOppositeFaces() {
        Object[] stone = solidSection();
        for (int x = 0; x < 16; x++) if (x != 7) stone[StructureNode.Section.index(x, 8, 8)] = null;
        StructureNode structure = new StructureNode(MinecraftScene.PLATFORM).setSection(0, 0, 0, stone);
        StructureNode.Section section = structure.sections().iterator().next();
        var builder = new TerrainSectionLinks.Builder();
        var full = builder.build(section, 15);
        assertEquals(1, full.fromFace(0));
        assertEquals(2, full.fromFace(1));
        assertEquals(1, full.fromCell(StructureNode.Section.index(4, 8, 8)));
        assertEquals(2, full.fromCell(StructureNode.Section.index(12, 8, 8)));

        var sliced = builder.build(section, 8);
        int allExceptBottom = 0b111011;
        assertEquals(allExceptBottom, sliced.fromFace(0));
        assertEquals(allExceptBottom, sliced.fromFace(1));
    }

    /** A wall remains visible and changing blocks in it invalidates the cached camera visibility. */
    @Test
    void visible_closedWall_keepsTheWallAndRevealsBehindItAfterAnEdit() {
        StructureNode structure = corridor();
        var scene = new Scene().addRoot(structure);
        Camera3D camera = new Camera3D().setPosition(-8.5f, 8.5f, 8.5f);
        var test = new SceneTerrainOcclusion();
        var sections = structure.sections().iterator();
        var origin = sections.next();
        var wall = sections.next();
        var hidden = sections.next();
        var before = visible(test, scene, structure, camera);
        assertNotNull(before);
        assertTrue(before.keeps(origin));
        assertTrue(before.keeps(wall));
        assertFalse(before.keeps(hidden));
        assertSame(before, visible(test, scene, structure, camera));

        for (int x = 0; x < 16; x++) structure.removeBlock(x, 8, 8);
        var after = visible(test, scene, structure, camera);
        assertNotNull(after);
        assertTrue(after.keeps(hidden));
    }

    /** A path that goes east and then doubles back west cannot be followed by a view ray. */
    @Test
    void visible_windingRoute_skipsSectionsThatRequireBacktracking() {
        StructureNode structure = new StructureNode(MinecraftScene.PLATFORM);
        Object[] stone = solidSection();
        structure.setBlock(0, 0, 0, Blocks.STONE.defaultBlockState());
        for (int z = 1; z <= 3; z++) {
            for (int x = 0; x <= (z == 3 ? 0 : 2); x++) structure.setSection(x, 0, z, stone);
        }
        var target = structure.sections().stream()
                .filter(section -> section.minBlockX() == 0 && section.minBlockZ() == 48).findFirst().orElseThrow();
        var scene = new Scene().addRoot(structure);
        var camera = new Camera3D().setPosition(8.5f, 8.5f, 8.5f);
        var visible = visible(new SceneTerrainOcclusion(), scene, structure, camera);
        assertNotNull(visible);
        assertFalse(visible.keeps(target));
    }

    /** A camera entering a solid cell or clipping through a wall uses frustum-only rendering. */
    @Test
    void visible_outsideOrNearPlaneTouchesOpaqueBlock_returnsFallback() {
        StructureNode structure = corridor().setPosition(10, 2, -3);
        var scene = new Scene().addRoot(structure);
        var test = new SceneTerrainOcclusion();
        var camera = new Camera3D().setPosition(1.5f, 10.5f, 5.5f);
        assertNotNull(visible(test, scene, structure, camera));
        assertNull(visible(test, scene, structure, camera.setPosition(1.5f, 10.5f, 5.01f)));
        assertNull(visible(test, scene, structure, camera.setPosition(1.5f, 9.5f, 5.5f)));
        assertNull(visible(test, scene, structure, camera.setPosition(1.5f, 21f, 5.5f)));
    }

    /** Glass, water and partial blocks remain open to conservative graph traversal. */
    @Test
    void isOpaque_acceptsOnlyFullOpaqueModels() {
        assertTrue(SceneTerrainOcclusion.isOpaque(Blocks.STONE.defaultBlockState()));
        assertFalse(SceneTerrainOcclusion.isOpaque(Blocks.WATER.defaultBlockState()));
        assertFalse(SceneTerrainOcclusion.isOpaque(Blocks.GLASS.defaultBlockState()));
        assertFalse(SceneTerrainOcclusion.isOpaque(Blocks.STONE_SLAB.defaultBlockState()));
        assertFalse(SceneTerrainOcclusion.isOpaque(Blocks.BARRIER.defaultBlockState()));
        assertFalse(SceneTerrainOcclusion.isOpaque(null));
    }

    /** @return three contiguous sections with a west tunnel and two solid sections east of it */
    private static StructureNode corridor() {
        Object[] tunnel = solidSection();
        for (int x = 0; x < 16; x++) tunnel[StructureNode.Section.index(x, 8, 8)] = null;
        return new StructureNode(MinecraftScene.PLATFORM).setSection(-1, 0, 0, tunnel)
                .setSection(0, 0, 0, solidSection())
                .setSection(1, 0, 0, solidSection());
    }

    /** @return a new section full of stone */
    private static Object[] solidSection() {
        Object[] section = new Object[StructureNode.Section.VOLUME];
        Arrays.fill(section, Blocks.STONE.defaultBlockState());
        return section;
    }

    /**
     * Runs the color-pass query for a test camera.
     *
     * @param test the visibility cache under test
     * @param scene enclosing scene kept alive for the duration of the query
     * @param structure terrain used for visibility
     * @param camera view to query
     * @return visible grid or frustum-only fallback
     */
    private static SceneTerrainOcclusion.Grid visible(SceneTerrainOcclusion test, Scene scene,
                                                       StructureNode structure, Camera3D camera) {
        assertSame(scene, structure.scene());
        return test.visible(structure, structure.worldMatrix(new MutableMat4()),
                camera.viewProjection(new MutableMat4()), camera.position(new MutableVec3()));
    }
}
