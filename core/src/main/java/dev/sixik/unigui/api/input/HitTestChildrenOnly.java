package dev.sixik.unigui.api.input;

/**
 * Marks a container whose own bounds must not become a hit-test target.
 *
 * <p>The hit tester continues traversing the container's children, but returns no hit
 * when the pointer lies outside all children. This is useful for full-screen overlay hosts
 * that contain a smaller interactive panel.</p>
 */
public interface HitTestChildrenOnly {
}
