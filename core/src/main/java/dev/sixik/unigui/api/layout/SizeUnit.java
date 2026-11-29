package dev.sixik.unigui.api.layout;

public enum SizeUnit {
    /**
     * Automatic size: computed from content or parent constraints.
     */
    AUTO,
    /**
     * Fixed size in UI pixels.
     */
    PIXELS,
    /**
     * Percentage of the parent's available size.
     */
    PERCENT,
    /**
     * Content-based size computed from measured content; see {@code flex-basis: content}.
     */
    CONTENT,
    /**
     * Minimum content size based on intrinsic minimum width.
     */
    MIN_CONTENT,
    /**
     * Maximum content size based on intrinsic maximum width.
     */
    MAX_CONTENT,
    /**
     * Content-based size clamped by a pixel limit.
     */
    FIT_CONTENT
}
