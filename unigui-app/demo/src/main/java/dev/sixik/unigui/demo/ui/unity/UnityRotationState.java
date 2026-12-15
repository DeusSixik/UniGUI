package dev.sixik.unigui.demo.ui.unity;

import dev.sixik.unigui.api.math.MutableQuat;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.editorkit.scene.SceneTransformHistory;

/**
 * Retains both the node's local quaternion and the exact angles shown by Unity's Inspector.
 *
 * @param x quaternion X component
 * @param y quaternion Y component
 * @param z quaternion Z component
 * @param w quaternion W component
 * @param pitch local X angle in degrees
 * @param yaw local Y angle in degrees
 * @param roll local Z angle in degrees
 */
record UnityRotationState(float x, float y, float z, float w, float pitch, float yaw, float roll)
        implements SceneTransformHistory.RotationState<UnitySceneObject> {
    /**
     * Captures the current orientation and its editable representation.
     *
     * @param object Unity demo object
     * @return rotation and display angles for Undo and Redo
     */
    static UnityRotationState capture(UnitySceneObject object) {
        MutableQuat quaternion = object.rotation(new MutableQuat());
        MutableVec3 degrees = object.angles();
        return new UnityRotationState(quaternion.x(), quaternion.y(), quaternion.z(), quaternion.w(),
                degrees.x(), degrees.y(), degrees.z());
    }

    @Override
    public void restore(UnitySceneObject object) {
        object.restoreRotation(new MutableQuat().set(x, y, z, w), new MutableVec3(pitch, yaw, roll));
    }
}
