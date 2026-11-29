package dev.sixik.unigui.api.layout.v3;

import dev.sixik.unigui.api.layout.LayoutConstraints;
import dev.sixik.unigui.api.layout.LayoutStyle;

/**
 * Converts mutable {@code LayoutStyle} and legacy {@code LayoutConstraints} into V3 snapshots.
 */
public final class LayoutStyleMapper {
    /**
     * Prevents instantiation; static conversion helpers only.
     */
    private LayoutStyleMapper() {
    }

    /**
     * Converts a mutable style into an immutable V3 snapshot.
     */
    public static LayoutStyleSnapshot from(LayoutStyle style) {
        return LayoutStyleSnapshot.from(style);
    }

    /**
     * Converts legacy constraints into an immutable V3 snapshot.
     */
    public static LayoutStyleSnapshot from(LayoutConstraints constraints) {
        return LayoutStyleSnapshot.from(constraints);
    }

    /**
     * Converts a style into a V3 snapshot, falling back to legacy constraints when {@code style} is {@code null}.
     */
    public static LayoutStyleSnapshot from(LayoutStyle style, LayoutConstraints fallbackConstraints) {
        if (style != null) {
            return LayoutStyleSnapshot.from(style);
        }
        return LayoutStyleSnapshot.from(fallbackConstraints);
    }
}
