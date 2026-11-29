package dev.sixik.unigui.editorkit.scene;

import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.ImageFit;
import dev.sixik.unigui.api.scene.Mesh3D;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.api.scene.SceneNode;
import dev.sixik.unigui.editorkit.EditorHistory;
import dev.sixik.unigui.editorkit.EditorSelection;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.rendering.Scene3D;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneEditorViewportTest {
    /** Tolerance for float screen projection and unprojection in scene units. */
    private static final float EPSILON = 1e-4f;

    @Test
    void picking_resolvesOwnerAndSharesSelectionWithOtherPanels() {
        Fixture f = new Fixture(false);
        f.editor.tool(null);
        SceneNode child = new SceneNode().setMesh(new Mesh3D(new float[]{-1, -1, 0, 1, -1, 0, 0, 1, 0},
                null, null, null, new int[]{0, 1, 2}));
        f.node.addChild(child);
        MutableVec3 center = new MutableVec3();
        assertTrue(f.viewport.camera().project(new MutableVec3(), center));
        RectView bounds = f.viewport.layoutBounds();
        f.click(bounds.x() + center.x(), bounds.y() + center.y());
        assertSame(f.node, f.selection.state().active());
        f.click(bounds.x() + 4, bounds.y() + 4);
        assertNull(f.selection.state().active());
    }

    @Test
    void dragInLetterboxedViewport_commitsOneTransformAndUsesTheSharedHistory() {
        Fixture f = new Fixture(true);
        f.selection.set(List.of(f.node), f.node);
        f.beginDrag();
        float changed = f.node.position(new MutableVec3()).x();
        assertTrue(changed > 0.25f);
        f.input.pointerReleased(f.endX, f.endY, 0, PointerButton.PRIMARY);
        assertFalse(f.editor.dragging());
        assertNull(f.ui.capturedPointer(0));
        assertTrue(f.history.undo());
        assertEquals(0, f.node.position(new MutableVec3()).x(), EPSILON);
        assertFalse(f.history.undo());
        assertTrue(f.history.redo());
        assertEquals(changed, f.node.position(new MutableVec3()).x(), EPSILON);
    }

    @Test
    void interruptedGesture_releasesCaptureAndRestoresTheInitialPose() {
        Fixture f = new Fixture(false);
        f.selection.set(List.of(f.node), f.node);
        f.beginDrag();
        assertTrue(f.input.keyPressed(KeyCodes.ESCAPE, 0, 0));
        f.input.keyReleased(KeyCodes.ESCAPE, 0, 0);
        f.input.pointerReleased(f.endX, f.endY, 0, PointerButton.PRIMARY);
        assertEquals(0, f.node.position(new MutableVec3()).x(), EPSILON);
        assertFalse(f.history.canUndo());

        f.beginDrag();
        f.ui.clearPointerCapture(0);
        f.editor.tick(null);
        assertEquals(0, f.node.position(new MutableVec3()).x(), EPSILON);
        assertFalse(f.editor.dragging());

        f.beginDrag();
        f.editor.setUiContextInternal(null);
        assertFalse(f.editor.dragging());
        assertNull(f.ui.capturedPointer(0));
        assertEquals(0, f.node.position(new MutableVec3()).x(), EPSILON);
        assertFalse(f.history.canUndo());
    }

    @Test
    void fixedPreview_sharesTheEditedSceneWithAnIndependentCamera() {
        Fixture f = new Fixture(false);
        Scene3D preview = SceneEditorViewport.fixedPreview(f.scene, widget -> widget.camera().setPosition(1, 2, 3));
        DefaultUIContext ui = new DefaultUIContext();
        preview.setUiContextInternal(ui);
        preview.arrange(new MutableRect(0, 0, 300, 180));
        InputHandle input = new InputHandle(preview, ui);
        assertSame(f.scene, preview.scene());
        assertEquals(Scene3D.CameraMode.FIXED, preview.cameraMode());
        f.node.setPosition(2, 0, 0);
        f.viewport.camera().setPosition(4, 5, 6);
        input.pointerPressed(20, 20, 0, PointerButton.PRIMARY);
        input.pointerMoved(100, 70, 0);
        input.pointerReleased(100, 70, 0, PointerButton.PRIMARY);
        input.pointerScrolled(60, 90, 0, 1, 0, 0);
        MutableVec3 camera = preview.camera().position(new MutableVec3());
        assertEquals(1, camera.x(), EPSILON);
        assertEquals(2, camera.y(), EPSILON);
        assertEquals(3, camera.z(), EPSILON);
        assertEquals(2, preview.scene().roots().get(0).position(new MutableVec3()).x(), EPSILON);
    }

    /** Owns one scene and a viewport mounted at a nonzero origin. */
    private static final class Fixture {
        final SceneNode node = new SceneNode();
        final Scene scene = new Scene().addRoot(node);
        final EditorHistory history = new EditorHistory(8);
        final EditorSelection<SceneNode> selection = new EditorSelection<>();
        final DefaultUIContext ui = new DefaultUIContext();
        final Scene3D viewport = new Scene3D(scene);
        final SceneEditorViewport<SceneNode> editor;
        final InputHandle input;
        float endX;
        float endY;

        Fixture(boolean letterbox) {
            if (letterbox) viewport.canvasSize(300, 300).fit(ImageFit.CONTAIN);
            viewport.orbit().setOrbit(new MutableVec3(), 7, 0.45, 0.3);
            editor = new SceneEditorViewport<>(viewport, selection, hit -> node, new SceneTransformHistory<>(scene, history));
            editor.setUiContextInternal(ui);
            editor.measure(new LayoutContext(480, 300));
            editor.arrange(new MutableRect(30, 20, 480, 300));
            input = new InputHandle(editor, ui);
        }

        void click(float x, float y) {
            input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
            input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
        }

        void beginDrag() {
            MutableVec3 center = new MutableVec3(), right = new MutableVec3(), tip = new MutableVec3();
            assertTrue(viewport.camera().project(new MutableVec3(), center));
            assertTrue(viewport.camera().unproject(center.x() + 62, center.y(), center.z(), right));
            float radius = (float) Math.hypot(Math.hypot(right.x(), right.y()), right.z());
            assertTrue(viewport.camera().project(new MutableVec3(radius, 0, 0), tip));
            RectView bounds = viewport.layoutBounds();
            float offsetX = viewport.fit() == ImageFit.CONTAIN ? 90 : 0;
            float x = bounds.x() + offsetX + tip.x();
            float y = bounds.y() + tip.y();
            endX = x + (tip.x() - center.x()) * 0.5f;
            endY = y + (tip.y() - center.y()) * 0.5f;
            input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
            assertSame(viewport, ui.capturedPointer(0));
            assertTrue(editor.dragging());
            input.pointerMoved(endX, endY, 0);
            assertTrue(node.position(new MutableVec3()).x() > 0.25f);
        }
    }
}
