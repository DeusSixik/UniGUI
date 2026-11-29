package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.*;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Mutable vector path builder for {@link DrawCommandType#PATH}.
 *
 * <p>The path stores a sequence of {@link Element}s: move, line, quadratic, cubic, and close. It does not
 * perform tessellation itself; the backend or {@link RenderContext} decides how to convert the path into
 * draw commands. {@link DrawList} holds one shared path builder for an ImGui-style API, while widgets may
 * allocate standalone {@code VectorPath} instances for reuse.</p>
 */
@AiDoc(
        summary = "Mutable 2D vector path builder supporting lines, quadratic/cubic beziers, arcs, rects, and subpath closing.",
        purpose = "Records sequence of path instructions for vector rendering, stroke outlining, or geometry tessellation.",
        useWhen = {
                "Constructing arbitrary 2D vector shapes via DrawScope or DrawList#path.",
                "Defining complex clipping paths or custom icons."
        },
        criticalRules = {
                "VectorPath does not perform its own tessellation; commands are submitted to DrawList as PATH commands.",
                "When using the shared DrawList#path builder, invoke DrawList#pathClear() after use."
        },
        related = {"DrawList", "DrawCommand", "DrawScope"}
)
@WikiPage(
        title = "VectorPath",
        slug = "vector-path",
        category = "<key:core.render.category>",
        summary = "<key:vector.path.summary>",
        order = 60)
@WikiSection(title = "<key:vector.path.section.overview.title>", markdown = "<key:vector.path.section.overview.body>", order = 10)
@WikiExample(title = "<key:vector.path.example.basic.title>", code = "<key:vector.path.example.basic.code>", order = 10)
@WikiLink(label = "DrawScope", target = "page:draw-scope")
@WikiLink(label = "DrawList", target = "page:draw-list")
@WikiLink(label = "Paint", target = "page:paint")
public final class VectorPath {
    private final ObjectArrayList<Element> elements = new ObjectArrayList<>();
    private final List<Element> elementsView = Collections.unmodifiableList(elements);
    private Runnable onChanged;

    /**
     * Appends a move-to element.
     *
     * @param x X coordinate
     * @param y Y coordinate
     * @return this path for fluent configuration
     */
    public VectorPath moveTo(float x, float y) {
        elements.add(Element.moveTo(x, y));
        changed();
        return this;
    }

    /**
     * Appends a line-to element.
     *
     * @param x X coordinate of the line end
     * @param y Y coordinate of the line end
     * @return this path for fluent configuration
     */
    public VectorPath lineTo(float x, float y) {
        elements.add(Element.lineTo(x, y));
        changed();
        return this;
    }

    /**
     * Appends a quadratic Bezier element.
     *
     * @param controlX control point X coordinate
     * @param controlY control point Y coordinate
     * @param x        end point X coordinate
     * @param y        end point Y coordinate
     * @return this path for fluent configuration
     */
    public VectorPath quadraticTo(float controlX, float controlY, float x, float y) {
        elements.add(Element.quadraticTo(controlX, controlY, x, y));
        changed();
        return this;
    }

    /**
     * Appends a cubic Bezier element.
     *
     * @param controlX1 first control point X
     * @param controlY1 first control point Y
     * @param controlX2 second control point X
     * @param controlY2 second control point Y
     * @param x         end point X
     * @param y         end point Y
     * @return this path for fluent configuration
     */
    public VectorPath cubicTo(float controlX1, float controlY1, float controlX2, float controlY2, float x, float y) {
        elements.add(Element.cubicTo(controlX1, controlY1, controlX2, controlY2, x, y));
        changed();
        return this;
    }

    /**
     * Closes the current contour.
     *
     * @return this path for fluent configuration
     */
    public VectorPath close() {
        elements.add(Element.close());
        changed();
        return this;
    }

    /**
     * Clears the path.
     *
     * @return this path for fluent configuration
     */
    public VectorPath clear() {
        if (elements.isEmpty()) return this;
        elements.clear();
        changed();
        return this;
    }

    /**
     * Replaces the path contents with elements from another path.
     *
     * @param other source of elements
     * @return this path for fluent configuration
     */
    public VectorPath set(VectorPath other) {
        Objects.requireNonNull(other, "other");
        elements.clear();
        elements.addAll(other.elements);
        changed();
        return this;
    }

    /**
     * @return unmodifiable view of path elements
     */
    public List<Element> elements() {
        return elementsView;
    }

    /**
     * Returns the raw backing array of the fastutil list for hot backend loops.
     *
     * @return backing array; read only the first {@link #size()} elements
     */
    public Object[] elementElements() {
        return elements.elements();
    }

    /**
     * @return {@code true} if the path contains no elements
     */
    public boolean isEmpty() {
        return elements.isEmpty();
    }

    /**
     * @return number of path elements
     */
    public int size() {
        return elements.size();
    }

    /**
     * Assigns a change callback for the path.
     *
     * @param onChanged callback or {@code null}
     * @return this path for fluent configuration
     */
    public VectorPath onChanged(Runnable onChanged) {
        this.onChanged = onChanged;
        return this;
    }

    /**
     * @return independent copy of the path without the callback
     */
    public VectorPath copy() {
        VectorPath copy = new VectorPath();
        copy.elements.addAll(elements);
        return copy;
    }

    private void changed() {
        if (onChanged != null) onChanged.run();
    }

    /**
     * Path element verb type.
     */
    public enum Verb {
        /**
         * Move the cursor without drawing a line.
         */
        MOVE_TO,
        /**
         * Append a straight line segment.
         */
        LINE_TO,
        /**
         * Append a quadratic Bezier curve.
         */
        QUADRATIC_TO,
        /**
         * Append a cubic Bezier curve.
         */
        CUBIC_TO,
        /**
         * Close the current contour.
         */
        CLOSE
    }

    /**
     * Single element of a vector path.
     *
     * <p>Fields {@code x1/y1}, {@code x2/y2}, and {@code x3/y3} carry different meanings depending on
     * {@link #verb()}: for line/move the first pair is used, for quadratic the control and end points,
     * and for cubic two control pairs and the end point.</p>
     */
    public static final class Element {
        private final Verb verb;
        private final float x1;
        private final float y1;
        private final float x2;
        private final float y2;
        private final float x3;
        private final float y3;

        private Element(Verb verb, float x1, float y1, float x2, float y2, float x3, float y3) {
            this.verb = Objects.requireNonNull(verb, "verb");
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.x3 = x3;
            this.y3 = y3;
        }

        /**
         * @param x cursor X position
         * @param y cursor Y position
         * @return move-to element
         */
        public static Element moveTo(float x, float y) {
            return new Element(Verb.MOVE_TO, x, y, 0.0f, 0.0f, 0.0f, 0.0f);
        }

        /**
         * @param x end point X
         * @param y end point Y
         * @return line-to element
         */
        public static Element lineTo(float x, float y) {
            return new Element(Verb.LINE_TO, x, y, 0.0f, 0.0f, 0.0f, 0.0f);
        }

        /**
         * @param controlX control point X coordinate
         * @param controlY control point Y coordinate
         * @param x        end point X
         * @param y        end point Y
         * @return quadratic element
         */
        public static Element quadraticTo(float controlX, float controlY, float x, float y) {
            return new Element(Verb.QUADRATIC_TO, controlX, controlY, x, y, 0.0f, 0.0f);
        }

        /**
         * @param controlX1 first control point X
         * @param controlY1 first control point Y
         * @param controlX2 second control point X
         * @param controlY2 second control point Y
         * @param x         end point X
         * @param y         end point Y
         * @return cubic element
         */
        public static Element cubicTo(float controlX1, float controlY1, float controlX2, float controlY2, float x, float y) {
            return new Element(Verb.CUBIC_TO, controlX1, controlY1, controlX2, controlY2, x, y);
        }

        /**
         * @return close element
         */
        public static Element close() {
            return new Element(Verb.CLOSE, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        }

        /**
         * @return element verb type
         */
        public Verb verb() {
            return verb;
        }

        /**
         * @return first X coordinate of the element
         */
        public float x1() {
            return x1;
        }

        /**
         * @return first Y coordinate of the element
         */
        public float y1() {
            return y1;
        }

        /**
         * @return second X coordinate of the element
         */
        public float x2() {
            return x2;
        }

        /**
         * @return second Y coordinate of the element
         */
        public float y2() {
            return y2;
        }

        /**
         * @return third X coordinate of the element
         */
        public float x3() {
            return x3;
        }

        /**
         * @return third Y coordinate of the element
         */
        public float y3() {
            return y3;
        }
    }
}