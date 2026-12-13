package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

/**
 * Immutable size value in pixels, percent, auto, or intrinsic units used by layout styles.
 */
@AiDoc(
        summary = "Immutable dimension specification (`AUTO`, `PIXELS`, `PERCENT`, `CONTENT`, `MIN_CONTENT`, `MAX_CONTENT`, `FIT_CONTENT`).",
        purpose = "Represents requested dimensions, min/max bounds, `flexBasis`, and position insets in `LayoutStyle`.",
        criticalRules = "Negative or non-finite numeric values for `PIXELS`, `PERCENT`, and `FIT_CONTENT` are clamped to `0`.",
        related = {"SizeUnit", "LayoutStyle"})
@WikiPage(
        title = "SizeValue",
        slug = "size-value",
        category = "<key:layout.style.category>",
        summary = "<key:size.value.summary>",
        order = 30)
@WikiSection(title = "<key:size.value.section.overview.title>", markdown = "<key:size.value.section.overview.body>", order = 10)
@WikiLink(label = "LayoutStyle", target = "page:layout-style")
public record SizeValue(SizeUnit unit, float value) {
    public static final SizeValue AUTO = new SizeValue(SizeUnit.AUTO, 0.0f);

    public SizeValue {
        unit = unit == null ? SizeUnit.AUTO : unit;
        value = unit == SizeUnit.PIXELS || unit == SizeUnit.PERCENT || unit == SizeUnit.FIT_CONTENT
                ? sanitize(value)
                : 0.0f;
    }

    /**
     * Returns the shared automatic size value.
     */
    public static SizeValue auto() {
        return AUTO;
    }

    /**
     * Creates a non-negative size value in pixels.
     */
    public static SizeValue px(float value) {
        return new SizeValue(SizeUnit.PIXELS, value);
    }

    /**
     * Creates a non-negative percentage size value.
     */
    public static SizeValue percent(float value) {
        return new SizeValue(SizeUnit.PERCENT, value);
    }

    /**
     * Creates a content-based size value computed from measured content.
     */
    public static SizeValue content() {
        return new SizeValue(SizeUnit.CONTENT, 0.0f);
    }

    /**
     * Creates a minimum intrinsic content size value.
     */
    public static SizeValue minContent() {
        return new SizeValue(SizeUnit.MIN_CONTENT, 0.0f);
    }

    /**
     * Creates a maximum intrinsic content size value.
     */
    public static SizeValue maxContent() {
        return new SizeValue(SizeUnit.MAX_CONTENT, 0.0f);
    }

    /**
     * Creates a content-based size clamped by a pixel limit:
     * {@code min(max-content, max(min-content, limit))}.
     *
     * @param pixels pixel limit
     */
    public static SizeValue fitContent(float pixels) {
        return new SizeValue(SizeUnit.FIT_CONTENT, pixels);
    }

    private static float sanitize(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }

    public boolean isAuto() {
        return unit == SizeUnit.AUTO;
    }

    public boolean isPixels() {
        return unit == SizeUnit.PIXELS;
    }

    public boolean isPercent() {
        return unit == SizeUnit.PERCENT;
    }

    public boolean isContent() {
        return unit == SizeUnit.CONTENT;
    }

    public boolean isMinContent() {
        return unit == SizeUnit.MIN_CONTENT;
    }

    public boolean isMaxContent() {
        return unit == SizeUnit.MAX_CONTENT;
    }

    public boolean isFitContent() {
        return unit == SizeUnit.FIT_CONTENT;
    }

    public boolean isIntrinsic() {
        return unit == SizeUnit.MIN_CONTENT || unit == SizeUnit.MAX_CONTENT || unit == SizeUnit.FIT_CONTENT;
    }
}
