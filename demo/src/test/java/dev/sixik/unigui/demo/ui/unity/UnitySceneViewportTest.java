package dev.sixik.unigui.demo.ui.unity;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.render.RenderBackend;
import dev.sixik.unigui.api.render.RenderTarget;
import dev.sixik.unigui.api.render.RenderTargetOptions;
import dev.sixik.unigui.api.render.Scene3DRenderer;
import dev.sixik.unigui.api.render.VectorPath;
import dev.sixik.unigui.api.scene.Mesh3D;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.render.SimpleRenderTarget;
import dev.sixik.unigui.widgets.rendering.Scene3D;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static dev.sixik.unigui.demo.ui.unity.UnityEditorHierarchyView.GameObjectType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the separation between the cached 3D pass and the editor overlay.
 */
class UnitySceneViewportTest {
    /**
     * Hover and selection redraw the overlay while the shaded target is reused.
     */
    @Test
    void shadedSelectionAndHover_reuseSceneTexture() {
        ViewportHarness h = new ViewportHarness();
        h.render();
        assertEquals(1, h.backend.scenePasses);
        assertEquals(0, h.screen.commands().stream().filter(UnitySceneViewportTest::isOutline).count());

        MutableVec3 center = new MutableVec3();
        assertTrue(h.viewport.camera().project(new MutableVec3(), center));
        var bounds = h.viewport.layoutBounds();
        h.input.pointerMoved(bounds.x() + center.x(), bounds.y() + center.y(), 0);
        assertSame(h.cube, h.viewport.hoveredNode());
        h.render();
        DrawCommand hover = h.screen.commands().stream()
                .filter(UnitySceneViewportTest::isOutline).findFirst().orElseThrow();
        assertEquals(1.4f, hover.paint().strokeWidth(), 1e-6f);
        assertEquals(1, h.backend.scenePasses);

        h.view.selectObject(h.cube);
        h.render();
        List<DrawCommand> commands = h.screen.commands();
        DrawCommand selection = commands.stream().filter(UnitySceneViewportTest::isOutline).findFirst().orElseThrow();
        assertEquals(2.4f, selection.paint().strokeWidth(), 1e-6f);
        assertEquals(List.of(VectorPath.Verb.MOVE_TO, VectorPath.Verb.LINE_TO, VectorPath.Verb.LINE_TO,
                        VectorPath.Verb.LINE_TO, VectorPath.Verb.LINE_TO, VectorPath.Verb.LINE_TO, VectorPath.Verb.CLOSE),
                selection.path().elements().stream().map(VectorPath.Element::verb).toList());
        assertEquals(DrawCommandType.TEXTURE, commands.get(0).type());
        assertEquals(DrawCommandType.PUSH_CLIP, commands.get(1).type());
        assertEquals(DrawCommandType.POP_CLIP, commands.get(commands.size() - 1).type());
        var offset = selection.transformStack().get(selection.transformStack().size() - 1).transform().position();
        assertEquals(bounds.x(), offset.x(), 1e-6f);
        assertEquals(bounds.y(), offset.y(), 1e-6f);
        assertEquals(1, h.backend.scenePasses);
        assertEquals(0, h.backend.offscreenCommands);

        h.view.selectTool(UnitySceneToolbar.Tool.ROTATE);
        h.render();
        assertEquals(1, h.backend.scenePasses);
        h.view.selectTool(UnitySceneToolbar.Tool.HAND);
        h.input.pointerMoved(0, 0, 0);
        h.render();
        assertEquals(1, h.backend.scenePasses);
        assertEquals(1, h.screen.commands().stream().filter(UnitySceneViewportTest::isOutline).count());
        assertTrue(h.screen.commands().stream().noneMatch(command -> command.type() == DrawCommandType.CIRCLE));

        h.view.selectObject(null);
        h.render();
        assertEquals(1, h.backend.scenePasses);
        assertTrue(h.screen.commands().stream().noneMatch(UnitySceneViewportTest::isOutline));

        h.viewport.orbit().setOrbit(new MutableVec3(), 8, 0.8, 0.6);
        h.viewport.tick(new FrameContext(0, 0, 0, FramePhase.ANIMATION));
        h.render();
        assertEquals(2, h.backend.scenePasses);
    }

    /**
     * Changes in selected wire colors cause a fresh 3D pass.
     *
     * @param mode draw mode with 3D wire edges
     */
    @ParameterizedTest
    @EnumSource(value = UnitySceneViewOptions.DrawMode.class, names = {"WIREFRAME", "SHADED_WIREFRAME"})
    void wireframeSelection_refreshesSceneTexture(UnitySceneViewOptions.DrawMode mode) {
        ViewportHarness h = new ViewportHarness();
        h.view.updateOptions(options -> options.drawMode = mode);
        h.render();
        h.view.selectObject(h.cube);
        h.render();
        assertEquals(2, h.backend.scenePasses);
        h.render();
        assertEquals(2, h.backend.scenePasses);
    }

    /**
     * A clipped vertex leaves the remaining rim as an open chain.
     */
    @Test
    void clippedSilhouette_openEdgesRemainJoined() {
        Scene3D viewport = new Scene3D();
        viewport.arrange(new MutableRect(0, 0, 200, 120));
        viewport.camera().setPerspective(1.0f, 0.5f, 10);
        viewport.camera().setPosition(0, 0, 0);
        UnitySceneObject object = new UnitySceneObject("Clipped plane", GameObjectType.EMPTY);
        object.setMesh(new Mesh3D(new float[]{-1, -1, -2, 1, -1, -2, 1, 1, -0.25f, -1, 1, -2},
                null, null, null, new int[]{0, 1, 2, 0, 2, 3}));
        DrawList screen = new DrawList();
        new UnitySceneOverlay(viewport).paintOutlines(new DefaultRenderContext(screen), List.of(object), null);
        assertEquals(1, screen.size());
        assertEquals(List.of(VectorPath.Verb.MOVE_TO, VectorPath.Verb.LINE_TO, VectorPath.Verb.LINE_TO),
                screen.commands().get(0).path().elements().stream().map(VectorPath.Element::verb).toList());
    }

    /**
     * @param command screen command generated by the viewport
     * @return whether the command draws an outline stroke
     */
    private static boolean isOutline(DrawCommand command) {
        return command.type() == DrawCommandType.PATH && command.paint().isStroke();
    }

    /**
     * A viewport at a nonzero origin, with input routing and retained drawing enabled.
     */
    private static final class ViewportHarness {
        final Scene scene = new Scene();
        final UnitySceneObject cube = new UnitySceneObject("Cube", GameObjectType.CUBE);
        final UnityEditorSceneView view = new UnityEditorSceneView(scene, null, ignored -> {
        }, ignored -> {
        });
        final Scene3D viewport = view.viewport();
        final DefaultUIContext ui = new DefaultUIContext();
        final InputHandle input = new InputHandle(viewport, ui);
        final Backend backend = new Backend();
        final DrawList screen = new DrawList();
        final DefaultRenderContext context = new DefaultRenderContext(screen).backend(backend);

        ViewportHarness() {
            scene.addRoot(cube);
            viewport.setUiContextInternal(ui);
            viewport.arrange(new MutableRect(30, 20, 200, 120));
        }

        /**
         * Composites one frame through the same retained entry point as the editor.
         */
        void render() {
            screen.clear();
            viewport.renderCached(context);
        }
    }

    /**
     * Counts 3D passes and offscreen UI commands without requiring Minecraft.
     */
    private static final class Backend implements RenderBackend {
        int scenePasses;
        int offscreenCommands;

        @Override
        public RenderTarget createRenderTarget(int width, int height, RenderTargetOptions options) {
            return new SimpleRenderTarget(width, height);
        }

        @Override
        public Scene3DRenderer scene3D() {
            return (target, scene, camera, width, height, clearColor, partialTick) -> scenePasses++;
        }

        @Override
        public void beginFrame(FrameContext frame) {
        }

        @Override
        public void render(DrawList drawList, RenderTarget target) {
            offscreenCommands += drawList.size();
        }

        @Override
        public void endFrame() {
        }
    }
}
