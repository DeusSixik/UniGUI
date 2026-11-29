package dev.sixik.unigui.editorkit.scene;

import dev.sixik.unigui.api.math.MutableQuat;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.api.scene.SceneNode;
import dev.sixik.unigui.editorkit.EditorHistory;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneTransformHistoryTest {
    @Test
    void committedEditWithRemovedTarget_restoresOnlyChangedPropertiesOnSurvivingTargets() {
        SceneNode first = new SceneNode(), second = new SceneNode();
        Scene scene = new Scene().addRoot(first).addRoot(second);
        EditorHistory history = new EditorHistory(8);
        SceneTransformHistory<SceneNode> transforms = new SceneTransformHistory<>(scene, history);
        AtomicInteger refreshes = new AtomicInteger();
        transforms.onRestored(refreshes::incrementAndGet);

        var edit = transforms.begin(List.of(first, second));
        first.setPosition(1, 2, 3);
        second.setPosition(4, 5, 6);
        assertTrue(edit.commit());
        assertFalse(edit.commit());
        second.detach();
        first.setScale(2, 2, 2);
        assertTrue(history.undo());
        assertEquals(0, first.position(new MutableVec3()).x(), 0.0);
        assertEquals(2, first.scale(new MutableVec3()).x(), 0.0);
        assertEquals(4, second.position(new MutableVec3()).x(), 0.0);
        assertTrue(history.redo());
        assertEquals(1, first.position(new MutableVec3()).x(), 0.0);
        assertEquals(2, refreshes.get());
    }

    @Test
    void canceledAndTemporaryEdits_keepTheExistingUndoBranch() {
        SceneNode node = new SceneNode();
        Scene scene = new Scene().addRoot(node);
        EditorHistory history = new EditorHistory(8);
        SceneTransformHistory<SceneNode> transforms = new SceneTransformHistory<>(scene, history);
        var committed = transforms.begin(List.of(node));
        node.setPosition(3, 0, 0);
        assertTrue(committed.commit());
        assertFalse(transforms.begin(List.of(node)).commit());

        transforms.recordingWhen(() -> false);
        var canceled = transforms.begin(List.of(node));
        node.setRotation(new MutableQuat().setAxisAngle(new MutableVec3(0, 1, 0), 0.5));
        canceled.cancel();
        assertEquals(1, node.rotation(new MutableQuat()).w(), 0.0);
        assertFalse(canceled.commit());

        var temporary = transforms.begin(List.of(node));
        node.setPosition(6, 0, 0);
        assertFalse(temporary.commit());
        assertEquals(6, node.position(new MutableVec3()).x(), 0.0);
        assertTrue(history.undo());
        assertEquals(0, node.position(new MutableVec3()).x(), 0.0);
        assertFalse(history.undo());
    }
}
