package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.math.Aabb;
import dev.sixik.unigui.api.math.MutableMat4;
import dev.sixik.unigui.api.scene.AmbientLight;
import dev.sixik.unigui.api.scene.DirectionalLight;
import dev.sixik.unigui.api.scene.DirectionalShadows;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.api.scene.SceneNode;
import dev.sixik.unigui.api.scene.StructureNode;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies native scene capture policy for material and directional-shadow passes. */
final class MinecraftScene3DRendererTest {
    /** Initializes vanilla registries before constructing native block mesh caches. */
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    /** Ensures opt-in terrain does not cache shadows from unrelated or animated scene geometry. */
    @Test
    void hasStaticTerrainCaster_requiresOneTerrainRootWithoutChildren() {
        StructureNode terrain = new StructureNode();
        Scene scene = new Scene().addRoot(terrain);

        assertFalse(MinecraftScene3DRenderer.hasStaticTerrainCaster(scene));
        terrain.setTerrainRendering(true);
        assertTrue(MinecraftScene3DRenderer.hasStaticTerrainCaster(scene));

        SceneNode extra = new SceneNode();
        scene.addRoot(extra);
        assertFalse(MinecraftScene3DRenderer.hasStaticTerrainCaster(scene));
        scene.removeRoot(extra);
        terrain.addChild(extra);
        assertFalse(MinecraftScene3DRenderer.hasStaticTerrainCaster(scene));
    }

    /** Receiver-side changes can shade with the same directional depth map. */
    @Test
    void terrainShadowKey_afterColorChanges_reusesDepthMap() {
        StructureNode terrain = new StructureNode().setTerrainRendering(true);
        Scene scene = new Scene().addRoot(terrain);
        SceneBlockMeshes meshes = new SceneBlockMeshes();
        var light = new DirectionalLight(1, -2, 1, 0xFFFFFF, 1);
        var settings = new DirectionalShadows(0, 0, 0, 128);
        var key = MinecraftScene3DRenderer.TerrainShadowKey.capture(terrain, meshes, 5, light, settings);
        var colorLight = new DirectionalLight(1, -2, 1, 0xCDF444, 0.25f);
        var newBias = new DirectionalShadows(0, 0, 0, 128, settings.resolution(), 0.005f, 0.25f);
        long revision = scene.revision();

        scene.setAmbientLight(new AmbientLight(0x444444, 0.5f)).setMaterialTime(12)
                .setDirectionalLight(colorLight).setDirectionalShadows(newBias);
        terrain.setReceiveShadow(false);

        assertTrue(scene.revision() > revision);
        assertTrue(key.matches(terrain, meshes, 5, colorLight, newBias, new MutableMat4()));
    }

    /** Verifies invalidation for the other depth-map inputs, independently of scene redraw revisions. */
    @Test
    void terrainShadowKey_afterCasterOrProjectionChanges_requiresNewDepthMap() {
        StructureNode terrain = new StructureNode().setTerrainRendering(true);
        SceneBlockMeshes meshes = new SceneBlockMeshes();
        var light = new DirectionalLight(1, -2, 1, 0xFFFFFF, 1);
        var settings = new DirectionalShadows(0, 0, 0, 128);
        var key = MinecraftScene3DRenderer.TerrainShadowKey.capture(terrain, meshes, 5, light, settings);
        var scratch = new MutableMat4();

        assertFalse(key.matches(terrain, meshes, 6, light, settings, scratch));
        assertFalse(key.matches(terrain, new SceneBlockMeshes(true), 5, light, settings, scratch));
        assertFalse(key.matches(terrain, meshes, 5, new DirectionalLight(0, -1, 0, 0xFFFFFF, 1), settings, scratch));
        assertFalse(key.matches(terrain, meshes, 5, light, new DirectionalShadows(1, 0, 0, 128), scratch));
        assertFalse(key.matches(terrain, meshes, 5, light, new DirectionalShadows(0, 0, 0, 128, 512, 0, 1), scratch));

        terrain.setVisible(false);
        assertFalse(key.matches(terrain, meshes, 5, light, settings, scratch));
        terrain.setVisible(true).setCastShadow(false);
        assertFalse(key.matches(terrain, meshes, 5, light, settings, scratch));
        terrain.setCastShadow(true);
        terrain.setPosition(1, 0, 0);
        assertFalse(key.matches(terrain, meshes, 5, light, settings, scratch));
        terrain.setPosition(0, 0, 0).setBounds(new Aabb(-1, -1, -1, 1, 1, 1));
        assertFalse(key.matches(terrain, meshes, 5, light, settings, scratch));
        terrain.setBounds(null);
        assertTrue(key.matches(terrain, meshes, 5, light, settings, scratch));
        terrain.setTopVisibleY(7);
        assertFalse(key.matches(terrain, meshes, 5, light, settings, scratch));
    }
    /**
     * Keeps supported native models on the shadow-aware surface path after an effect ends.
     *
     * @param surfaceEffects backend native surface support
     * @param hasEffect      node effect state
     * @param shadowPass     shadow-map collection state
     * @param shadowsActive  color-pass shadow-map state
     * @param expected       expected capture result
     */
    @ParameterizedTest
    @CsvSource({
            "false, false, false, false, false",
            "false, true,  true,  true,  false",
            "true,  false, false, false, false",
            "true,  true,  false, false, true",
            "true,  false, true,  false, true",
            "true,  false, false, true,  true"
    })
    void shouldCaptureNative_shadowAwarePolicy(boolean surfaceEffects, boolean hasEffect,
                                               boolean shadowPass, boolean shadowsActive, boolean expected) {
        boolean actual = MinecraftScene3DRenderer.shouldCaptureNative(
                surfaceEffects, hasEffect, shadowPass, shadowsActive);
        assertEquals(expected, actual);
    }
}
