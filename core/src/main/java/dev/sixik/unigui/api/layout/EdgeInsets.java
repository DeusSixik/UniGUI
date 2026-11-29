package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

/**
 * Non-negative four-sided spacing insets used for widget margin and container padding.
 */
@AiDoc(
        summary = "Immutable non-negative spacing values for left, top, right, and bottom edges.",
        purpose = "Represents outer margin or inner padding in UI pixels.",
        criticalRules = {
                "Negative or non-finite values are clamped to `0`.",
                "Factory helpers follow `(left, top, right, bottom)` in the constructor, while `css(...)` overloads follow CSS clockwise shorthand `(top, right, bottom, left)`."
        },
        related = {"LayoutStyle", "AutoMargins"})
@WikiPage(
        title = "EdgeInsets",
        slug = "edge-insets",
        category = "<key:layout.style.category>",
        summary = "<key:edge.insets.summary>",
        order = 40)
@WikiSection(title = "<key:edge.insets.section.overview.title>", markdown = "<key:edge.insets.section.overview.body>", order = 10)
@WikiLink(label = "LayoutStyle", target = "page:layout-style")
public record EdgeInsets(float left, float top, float right, float bottom) {
    public static final EdgeInsets ZERO = new EdgeInsets(0.0f, 0.0f, 0.0f, 0.0f);

    public EdgeInsets {
        left = sanitize(left);
        top = sanitize(top);
        right = sanitize(right);
        bottom = sanitize(bottom);
    }

    public static EdgeInsets all(float value) {
        return new EdgeInsets(value, value, value, value);
    }

    public static EdgeInsets symmetric(float horizontal, float vertical) {
        return new EdgeInsets(horizontal, vertical, horizontal, vertical);
    }

    /**
     * One-value CSS shorthand: all four sides.
     */
    public static EdgeInsets css(float all) {
        return all(all);
    }

    /**
     * Two-value CSS shorthand: vertical, horizontal.
     */
    public static EdgeInsets css(float vertical, float horizontal) {
        return symmetric(horizontal, vertical);
    }

    /**
     * Three-value CSS shorthand: top, horizontal, bottom.
     */
    public static EdgeInsets css(float vertical, float horizontal, float bottom) {
        return css(vertical, horizontal, bottom, horizontal);
    }

    /**
     * Four-value CSS shorthand: top, right, bottom, left.
     */
    public static EdgeInsets css(float top, float right, float bottom, float left) {
        return new EdgeInsets(left, top, right, bottom);
    }

    private static float sanitize(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }

    public float horizontal() {
        return left + right;
    }

    public float vertical() {
        return top + bottom;
    }
}
