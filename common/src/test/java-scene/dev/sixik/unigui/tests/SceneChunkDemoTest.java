package dev.sixik.unigui.tests;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.input.*;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.MutableVec2;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.scene.ScenePlatform;
import dev.sixik.unigui.api.scene.StructureNode;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.backend.minecraft_impl.ChunkPreviewData;
import dev.sixik.unigui.backend.minecraft_impl.MinecraftScene;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.rendering.RenderToTexture;
import dev.sixik.unigui.widgets.rendering.Scene3D;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies UI state, seed parsing, chunk mesh population, and WASD camera movement
 * for {@link SceneChunkDemo}.
 */
final class SceneChunkDemoTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ScenePlatform.install(MinecraftScene.PLATFORM);
    }

    private static void assertNotEqualsVec(MutableVec3 a, MutableVec3 b) {
        float dx = Math.abs(a.x() - b.x());
        float dy = Math.abs(a.y() - b.y());
        float dz = Math.abs(a.z() - b.z());
        assertTrue(dx + dy + dz > 1e-4f, "Expected camera position to change after WASD movement");
    }

    @Test
    void outsideWorldShowsCenteredNeedOpenInWorldOverlay() {
        SceneChunkDemo demo = new SceneChunkDemo(false, false);
        DefaultUIContext ui = new DefaultUIContext();
        demo.setUiContextInternal(ui);
        demo.measure(new LayoutContext(640, 360));
        demo.arrange(new MutableRect(0, 0, 640, 360));

        assertEquals(Visibility.VISIBLE, demo.centerOverlay().visibility());
        assertEquals("Need open in world", demo.centerMessageLabel().text());
        assertTrue(demo.centerOverlay().layoutBounds().width() > 0.0f);
        assertTrue(demo.centerOverlay().layoutBounds().height() > 0.0f);
    }

    @Test
    void appliesGeneratedChunkAndMovesCameraWithWasd() {
        SceneChunkDemo demo = new SceneChunkDemo(true, false);
        DefaultUIContext ui = new DefaultUIContext();
        demo.setUiContextInternal(ui);
        InputHandle input = new InputHandle(demo, ui);
        demo.measure(new LayoutContext(800, 480));
        demo.arrange(new MutableRect(0, 0, 800, 480));

        assertEquals(Visibility.COLLAPSED, demo.centerOverlay().visibility());

        int sizeX = 48;
        int sizeZ = 48;
        int height = 16;
        Object[] firstBlocks = new Object[StructureNode.Section.VOLUME];
        firstBlocks[0] = Blocks.STONE.defaultBlockState();
        firstBlocks[StructureNode.Section.index(1, 1, 1)] = Blocks.GRASS_BLOCK.defaultBlockState();
        ChunkPreviewData firstChunk = new ChunkPreviewData(1, -2, sizeX, sizeZ, 42L, -16, height, 64, 2, 12L,
                List.of(new StructureNode.SectionUpdate(-1, -1, -1, firstBlocks)));

        demo.applyGeneratedChunk(firstChunk);
        StructureNode firstNode = demo.activeChunkNode();
        assertNotNull(firstNode);
        assertTrue(demo.viewport().scene().roots().contains(firstNode));
        assertEquals(RenderToTexture.UpdateMode.ON_CHANGE, demo.viewport().updateMode());
        assertEquals(Scene3D.MouseCaptureMode.TOGGLE, demo.viewport().mouseCaptureMode());
        assertEquals(PointerButton.SECONDARY, demo.viewport().mouseCaptureButton());
        assertTrue(firstNode.terrainRendering());
        assertTrue(firstNode.occlusionCulling());
        assertEquals(Blocks.GRASS_BLOCK.defaultBlockState(), firstNode.block(-15, -15, -15));

        Object[] secondBlocks = new Object[StructureNode.Section.VOLUME];
        secondBlocks[0] = Blocks.DEEPSLATE.defaultBlockState();
        ChunkPreviewData secondChunk = new ChunkPreviewData(2, 3, sizeX, sizeZ, 999L, 0, height, 68, 1, 8L,
                List.of(new StructureNode.SectionUpdate(-1, 0, -1, secondBlocks)));

        MutableVec3 before = demo.viewport().camera().position(new MutableVec3());
        demo.applyGeneratedChunk(secondChunk);
        assertSame(firstNode, demo.activeChunkNode());
        assertTrue(demo.viewport().scene().roots().contains(firstNode));
        assertEquals(1, firstNode.blockCount());
        assertNull(firstNode.block(-15, -15, -15));
        assertEquals(Blocks.DEEPSLATE.defaultBlockState(), firstNode.block(-16, 0, -16));
        var section = firstNode.sections().iterator().next();
        long revision = demo.viewport().scene().revision();
        demo.applyGeneratedChunk(secondChunk);
        assertSame(section, firstNode.sections().iterator().next());
        assertEquals(revision, demo.viewport().scene().revision());
        MutableVec3 refreshed = demo.viewport().camera().position(new MutableVec3());
        assertEquals(before.x(), refreshed.x());
        assertEquals(before.y(), refreshed.y());
        assertEquals(before.z(), refreshed.z());

        input.keyPressed(KeyCodes.W, 0, 0);
        demo.tick(new FrameContext(1, 0.05f, 0, FramePhase.ANIMATION));
        input.keyReleased(KeyCodes.W, 0, 0);
        MutableVec3 after = demo.viewport().camera().position(new MutableVec3());

        assertNotEqualsVec(before, after);
    }

    /**
     * Wheel events still change flight speed when the cursor is locked and outside the viewport.
     */
    @Test
    void capturedMouseWheel_adjustsFlightSpeed() {
        SceneChunkDemo demo = new SceneChunkDemo(true, false);
        DefaultUIContext ui = new DefaultUIContext();
        demo.setUiContextInternal(ui);
        demo.measure(new LayoutContext(800, 480));
        demo.arrange(new MutableRect(0, 0, 800, 480));
        MouseCapture capture = new MouseCapture(demo, ui, new CaptureDevice());
        ui.mouseCapture(capture);

        Scene3D viewport = demo.viewport();
        var bounds = viewport.layoutBounds();
        var input = new InputHandle(demo, ui);
        assertTrue(input.pointerPressed(bounds.x() + bounds.width() / 2, bounds.y() + bounds.height() / 2,
                0, PointerButton.SECONDARY));
        assertTrue(viewport.mouseCaptured());
        float initialSpeed = viewport.flySpeed();

        assertTrue(capture.scroll(-10, -10, 0, 1, KeyModifiers.CONTROL));
        assertEquals(initialSpeed * 1.2f, viewport.flySpeed(), 0.0001f);
        assertTrue(capture.scroll(-10, -10, 0, -1, KeyModifiers.CONTROL));
        assertEquals(initialSpeed, viewport.flySpeed(), 0.0001f);
        assertTrue(viewport.mouseCaptured());
    }

    @Test
    void parseSeedSupportsNumericAndStringSeeds() {
        assertEquals(1234567890123L, SceneChunkDemo.parseSeed(" 1234567890123 "));
        assertEquals(-42L, SceneChunkDemo.parseSeed("-42"));
        assertEquals("my-world-seed".hashCode(), SceneChunkDemo.parseSeed("my-world-seed"));
    }

    @Test
    void parseZoneSizeSupportsLatinCyrillicAndSingleValues() {
        assertArrayEquals(new int[]{3, 3}, SceneChunkDemo.parseZoneSize("3x3"));
        assertArrayEquals(new int[]{3, 5}, SceneChunkDemo.parseZoneSize("3х5"));
        assertArrayEquals(new int[]{3, 20}, SceneChunkDemo.parseZoneSize(" 3 x 20 "));
        assertArrayEquals(new int[]{7, 7}, SceneChunkDemo.parseZoneSize("7"));
        assertArrayEquals(new int[]{1, 32}, SceneChunkDemo.parseZoneSize("0x99"));
        assertArrayEquals(new int[]{3, 3}, SceneChunkDemo.parseZoneSize("invalid"));
    }

    /**
     * Stand-in for a focused window for tests that exercise scroll routing.
     */
    private static final class CaptureDevice implements MouseCapture.Device {
        /**
         * Tracks whether the test window owns the cursor.
         */
        private boolean locked;

        /**
         * {@inheritDoc}
         */
        @Override
        public boolean lock() {
            locked = true;
            return true;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public void unlock() {
            locked = false;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public boolean locked() {
            return locked;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public void read(MutableVec2 out) {
            out.set(0);
        }
    }
}
