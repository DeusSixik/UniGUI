package dev.sixik.unigui.editorkit.scene;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.MutableQuat;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.math.Vec3View;
import dev.sixik.unigui.api.scene.Scene;
import dev.sixik.unigui.api.scene.SceneNode;
import dev.sixik.unigui.editorkit.EditorHistory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * Groups live changes to local scene transforms into Undo/Redo steps. Use the same instance for
 * property fields and viewport gestures on a scene.
 *
 * @param <T> editable scene node type
 */
@AiDoc(
        summary = "Undo and redo transaction helper for local SceneNode transforms.",
        purpose = "Records one completed Inspector edit or gizmo drag while restoring surviving scene nodes safely.",
        useWhen = {"Starting a transform transaction before mutating selected nodes.",
                "Providing a custom rotation state when an Inspector stores Euler angles beside a quaternion."},
        criticalRules = {"Call commit or cancel exactly once for every transaction.",
                "Nodes removed from the scene are skipped during replay."},
        related = {"EditorHistory", "SceneEditorViewport", "SceneNode"})
@WikiPage(title = "SceneTransformHistory", slug = "scene-transform-history", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.scene-transform-history.summary>", order = 93)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.scene-transform-history.overview>", order = 10)
@WikiLink(label = "EditorHistory", target = "page:editor-history")
@WikiLink(label = "SceneEditorViewport", target = "page:scene-editor-viewport")
public final class SceneTransformHistory<T extends SceneNode> {
    /**
     * Scene whose attached nodes can be edited by this history.
     */
    private final Scene scene;
    /**
     * History shared by panels of the editor.
     */
    private final EditorHistory history;
    /**
     * Captures rotation for a node, optionally including its display angles.
     */
    private final Function<T, RotationState<T>> captureRotation;
    /**
     * Controls whether finished edits enter history.
     */
    private BooleanSupplier recording = () -> true;
    /**
     * Refreshes dependent views after restoring scene state.
     */
    private Runnable restored = () -> {
    };

    /**
     * Creates a transform history using local quaternions for orientation.
     *
     * @param scene   scene containing the edited nodes
     * @param history editor history receiving committed transforms
     */
    public SceneTransformHistory(Scene scene, EditorHistory history) {
        this(scene, history, node -> QuaternionState.capture(node));
    }

    /**
     * Creates a transform history with a custom rotation snapshot.
     *
     * @param scene           scene containing the edited nodes
     * @param history         editor history receiving committed transforms
     * @param captureRotation captures a non-null local rotation snapshot for each node
     */
    public SceneTransformHistory(Scene scene, EditorHistory history, Function<T, RotationState<T>> captureRotation) {
        this.scene = Objects.requireNonNull(scene, "scene");
        this.history = Objects.requireNonNull(history, "history");
        this.captureRotation = Objects.requireNonNull(captureRotation, "captureRotation");
    }

    /**
     * Reads the scene associated with this editor history.
     *
     * @return edited scene
     */
    Scene scene() {
        return scene;
    }

    /**
     * Controls history recording when an edit is committed. Cancellation works independently of recording.
     *
     * @param allowed whether a finished edit can enter history, such as outside a temporary play session
     */
    @WikiMethod(order = 10, summary = "Allows or suppresses committed history entries while leaving cancellation available.")
    @AiDoc(order = 10, summary = "Allows or suppresses committed history entries while leaving cancellation available.")
    public void recordingWhen(BooleanSupplier allowed) {
        recording = Objects.requireNonNull(allowed, "allowed");
    }

    /**
     * Registers the callback used after Undo, Redo and rollback of a live edit.
     *
     * @param refresh refreshes dependent editors after the complete batch
     */
    @WikiMethod(order = 20, summary = "Sets the callback for refreshing views after a rollback, undo or redo.")
    @AiDoc(order = 20, summary = "Sets the callback for refreshing views after a rollback, undo or redo.")
    public void onRestored(Runnable refresh) {
        restored = Objects.requireNonNull(refresh, "refresh");
    }

    /**
     * Captures the initial local transforms before a gesture or property edit.
     *
     * @param targets nodes to edit, with repeated nodes recorded once and nodes outside the scene ignored
     * @return transaction to commit or cancel
     */
    @WikiMethod(order = 30, summary = "Captures the starting local transform for each attached target.")
    @WikiReturn("a transaction to commit or cancel")
    @AiDoc(order = 30, summary = "Captures the starting local transform for each attached target.")
    public Edit begin(List<? extends T> targets) {
        return new Edit(targets);
    }

    /**
     * Captures the current pose in local coordinates.
     *
     * @param node attached node to capture
     * @return value snapshot of its editable transform
     */
    private Pose<T> read(T node) {
        MutableVec3 scratch = new MutableVec3();
        return new Pose<>(Vector.copy(node.position(scratch)), Objects.requireNonNull(captureRotation.apply(node)),
                Vector.copy(node.scale(scratch)));
    }

    /**
     * Restores the requested side of an edit on all surviving targets.
     *
     * @param changes model differences from the edit
     * @param redo    whether to restore the edited values
     */
    private void restore(List<Change<T>> changes, boolean redo) {
        for (Change<T> change : changes) {
            if (change.node.scene() != scene) continue;
            Pose<T> value = redo ? change.after : change.before;
            Pose<T> other = redo ? change.before : change.after;
            value.restoreChanges(change.node, other);
        }
        restored.run();
    }

    /**
     * Stores a node's local orientation and any editor-specific display state. Implementations
     * should be immutable and have value equality so unchanged orientations produce no edit.
     *
     * @param <T> editable scene node type
     */
    public interface RotationState<T extends SceneNode> {
        /**
         * Restores the saved orientation and its representation in the editor.
         *
         * @param node scene node to restore
         */
        void restore(T node);
    }

    /**
     * Stores the initial state of an edited node.
     *
     * @param node edited node
     * @param pose starting pose
     * @param <T>  editable scene node type
     */
    private record Target<T extends SceneNode>(T node, Pose<T> pose) {
    }

    /**
     * Stores the two sides of an applied local transform edit.
     *
     * @param node   edited node
     * @param before starting pose
     * @param after  edited pose
     * @param <T>    editable scene node type
     */
    private record Change<T extends SceneNode>(T node, Pose<T> before, Pose<T> after) {
    }

    /**
     * Stores the local transform properties edited by the tools.
     *
     * @param position translation in scene units
     * @param rotation immutable rotation state
     * @param scale    scale factors
     * @param <T>      editable scene node type
     */
    private record Pose<T extends SceneNode>(Vector position, RotationState<T> rotation, Vector scale) {
        /**
         * Restores only the transform properties that changed in the original edit.
         *
         * @param node  node to restore
         * @param other opposite side of the edit
         */
        void restoreChanges(T node, Pose<T> other) {
            if (!position.equals(other.position)) node.setPosition(position.x, position.y, position.z);
            if (!rotation.equals(other.rotation)) rotation.restore(node);
            if (!scale.equals(other.scale)) node.setScale(scale.x, scale.y, scale.z);
        }
    }

    /**
     * Stores the components of a local quaternion.
     *
     * @param x   quaternion X component
     * @param y   quaternion Y component
     * @param z   quaternion Z component
     * @param w   quaternion W component
     * @param <T> editable scene node type
     */
    private record QuaternionState<T extends SceneNode>(float x, float y, float z, float w)
            implements RotationState<T> {
        /**
         * Copies the current rotation.
         *
         * @param node node whose orientation to capture
         * @param <T>  editable scene node type
         * @return immutable local quaternion
         */
        static <T extends SceneNode> QuaternionState<T> capture(T node) {
            MutableQuat value = node.rotation(new MutableQuat());
            return new QuaternionState<>(value.x(), value.y(), value.z(), value.w());
        }

        @Override
        public void restore(T node) {
            node.setRotation(new MutableQuat().set(x, y, z, w));
        }
    }

    /**
     * Stores three translation or scale components with value equality.
     *
     * @param x X component
     * @param y Y component
     * @param z Z component
     */
    private record Vector(float x, float y, float z) {
        /**
         * Copies a mutable vector's components.
         *
         * @param source vector to copy
         * @return immutable components
         */
        static Vector copy(Vec3View source) {
            return new Vector(source.x(), source.y(), source.z());
        }
    }

    /**
     * One live edit. Commit or cancel it once after the application has applied its updates.
     */
    public final class Edit {
        /**
         * Initial local transforms of the targets. Null once the edit is finished.
         */
        private List<Target<T>> before = new ArrayList<>();

        /**
         * Captures each valid target in selection order.
         *
         * @param nodes selected nodes at the beginning of the edit
         */
        private Edit(List<? extends T> nodes) {
            for (T node : new LinkedHashSet<>(nodes)) {
                if (node.scene() == scene) before.add(new Target<>(node, read(node)));
            }
        }

        /**
         * Finishes the edit and records one history entry if a target changed and recording is enabled.
         *
         * @return true if the edit was recorded
         */
        public boolean commit() {
            if (before == null) return false;
            if (!recording.getAsBoolean()) {
                before = null;
                return false;
            }
            List<Change<T>> changes = finish();
            if (changes.isEmpty()) return false;
            history.recordApplied(() -> restore(changes, false), () -> restore(changes, true),
                    () -> changes.stream().anyMatch(change -> change.node.scene() == scene));
            return true;
        }

        /**
         * Rolls back the changed transforms and closes the edit without recording it.
         */
        public void cancel() {
            if (before == null) return;
            List<Change<T>> changes = finish();
            if (!changes.isEmpty()) restore(changes, false);
        }

        /**
         * Finishes capturing an applied edit and retains only changed targets still in the scene.
         *
         * @return changed targets and both sides of the edit
         */
        private List<Change<T>> finish() {
            List<Target<T>> captured = before;
            before = null;
            List<Change<T>> changes = new ArrayList<>();
            for (Target<T> target : captured) {
                if (target.node.scene() != scene) continue;
                Pose<T> after = read(target.node);
                if (!target.pose.equals(after)) changes.add(new Change<>(target.node, target.pose, after));
            }
            return changes;
        }
    }
}
