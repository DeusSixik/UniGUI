package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.docs.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Grid track sizing: fixed length, percentage, flexible fraction, content-sized,
 * or a minmax range between two such values.
 *
 * <p>Corresponds to the UniGUI-supported subset of CSS {@code <track-size>} for grid containers.
 * Instances are created with static factory methods; {@link #repeat(int, GridTrack)} expands
 * {@code repeat()} shorthands into a plain track list.</p>
 */
@AiDoc(
        summary = "Grid track sizing specification (`Fixed`, `Percent`, `Flex`, `Auto`, `MinMax`).",
        purpose = "Defines column and row track sizes for `LayoutStyle` grid templates and auto-track rules.",
        useWhen = "Configuring `gridTemplateColumns`, `gridTemplateRows`, `gridAutoColumns`, or `gridAutoRows`.",
        criticalRules = {
                "Negative or non-finite values in `Fixed`, `Percent`, and `Flex` are clamped to `0`.",
                "`repeat(count, track)` expands into a `List<GridTrack>`; counts below `1` yield an empty list."
        },
        related = {"LayoutStyle", "GridAutoFlow"})
@WikiPage(
        title = "GridTrack",
        slug = "grid-track",
        category = "<key:layout.style.category>",
        summary = "<key:grid.track.summary>",
        order = 20)
@WikiSection(title = "<key:grid.track.section.overview.title>", markdown = "<key:grid.track.section.overview.body>", order = 10)
@WikiExample(title = "<key:grid.track.example.basic.title>", code = "<key:grid.track.example.basic.code>", order = 10)
@WikiLink(label = "LayoutStyle", target = "page:layout-style")
public sealed interface GridTrack permits GridTrack.Fixed, GridTrack.Percent, GridTrack.Flex, GridTrack.Auto, GridTrack.MinMax {
    /**
     * Creates a fixed track in pixels.
     *
     * @param pixels track size
     * @return track
     */
    static GridTrack px(float pixels) {
        return new Fixed(pixels);
    }

    /**
     * Creates a percentage track.
     *
     * @param percent track size in percent
     * @return track
     */
    static GridTrack percent(float percent) {
        return new Percent(percent);
    }

    /**
     * Creates a flexible fractional track.
     *
     * @param weight fraction weight factor
     * @return track
     */
    static GridTrack fr(float weight) {
        return new Flex(weight);
    }

    /**
     * Creates a content-sized track.
     *
     * @return track
     */
    static GridTrack auto() {
        return new Auto();
    }

    /**
     * Creates a track bounded by minimum and maximum sizes.
     *
     * @param min minimum track size
     * @param max maximum track size
     * @return track
     */
    static GridTrack minmax(GridTrack min, GridTrack max) {
        return new MinMax(min, max);
    }

    /**
     * Expands a {@code repeat()} shorthand into a list of tracks.
     *
     * @param count repetition count; values below 1 yield an empty list
     * @param track track to repeat
     * @return list of {@code count} copies of the track
     */
    static List<GridTrack> repeat(int count, GridTrack track) {
        List<GridTrack> output = new ArrayList<>(Math.max(0, count));
        GridTrack safe = track == null ? new Auto() : track;
        for (int index = 0; index < count; index++) {
            output.add(safe);
        }
        return output;
    }

    private static float sanitize(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }

    /**
     * Parses a single track token such as {@code 100px}, {@code 50%}, {@code 1fr},
     * {@code auto}, or {@code minmax(100px, 1fr)}.
     *
     * @param token single track token
     * @return parsed track
     * @throws IllegalArgumentException for unrecognized tokens
     */
    static GridTrack parse(String token) {
        Objects.requireNonNull(token, "token");
        String normalized = token.trim();
        if (normalized.equalsIgnoreCase("auto")) {
            return new Auto();
        }
        if (normalized.endsWith("%")) {
            return new Percent(Float.parseFloat(normalized.substring(0, normalized.length() - 1).trim()));
        }
        if (normalized.endsWith("fr")) {
            return new Flex(Float.parseFloat(normalized.substring(0, normalized.length() - 2).trim()));
        }
        if (normalized.regionMatches(true, 0, "minmax(", 0, 7) && normalized.endsWith(")")) {
            String inner = normalized.substring(7, normalized.length() - 1);
            int comma = inner.indexOf(',');
            if (comma < 0) {
                throw new IllegalArgumentException("Expected minmax(min, max), got: " + token);
            }
            return new MinMax(parse(inner.substring(0, comma)), parse(inner.substring(comma + 1)));
        }
        if (normalized.endsWith("px")) {
            return new Fixed(Float.parseFloat(normalized.substring(0, normalized.length() - 2).trim()));
        }
        return new Fixed(Float.parseFloat(normalized));
    }

    /**
     * Fixed track in pixels.
     *
     * @param pixels track size; negative values become zero
     */
    record Fixed(float pixels) implements GridTrack {
        public Fixed {
            pixels = sanitize(pixels);
        }
    }

    /**
     * Percentage of the grid content size.
     *
     * @param percent track size in percent, where 100 represents the full content size
     */
    record Percent(float percent) implements GridTrack {
        public Percent {
            percent = sanitize(percent);
        }
    }

    /**
     * Flexible share of remaining free space.
     *
     * @param weight fraction weight factor; values below zero become zero
     */
    record Flex(float weight) implements GridTrack {
        public Flex {
            weight = sanitize(weight);
        }
    }

    /**
     * Content-sized track: adapts to the largest item placed in it.
     */
    record Auto() implements GridTrack {
    }

    /**
     * Track bounded by minimum and maximum sizes.
     *
     * @param min minimum track size
     * @param max maximum track size
     */
    record MinMax(GridTrack min, GridTrack max) implements GridTrack {
        public MinMax {
            min = min == null ? new Auto() : min;
            max = max == null ? new Auto() : max;
        }
    }
}
