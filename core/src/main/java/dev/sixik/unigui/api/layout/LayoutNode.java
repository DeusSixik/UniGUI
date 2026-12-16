package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.layout.LayoutConstraints;
import dev.sixik.unigui.api.layout.LayoutSize;
import dev.sixik.unigui.api.layout.LayoutStyle;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable node in a layout input tree.
 */
public final class LayoutNode {
    /**
     * Node identifier in the layout tree.
     */
    private final LayoutNodeId id;
    /**
     * Debug node name for logs and tree dumps.
     */
    private final String debugName;
    /**
     * Node style snapshot, immutable for the duration of a layout pass.
     */
    private final LayoutStyleSnapshot style;
    /**
     * Leaf content measurement function; NONE if measurement is not needed.
     */
    private final LayoutMeasureFunc measureFunc;
    /**
     * Content baseline measured from the cross-start edge of the border box, or {@code NaN}.
     */
    private final float baseline;
    /**
     * Minimum content size for intrinsic layout, or {@code null}.
     */
    private final LayoutSize minContentSize;
    /**
     * Maximum content size for intrinsic layout, or {@code null}.
     */
    private final LayoutSize maxContentSize;
    /**
     * Child nodes in the layout tree.
     */
    private final List<LayoutNode> children;

    /**
     * Creates a node from the accumulated builder state.
     */
    private LayoutNode(Builder builder) {
        this.id = Objects.requireNonNull(builder.id, "id");
        this.debugName = builder.debugName == null || builder.debugName.isBlank()
                ? id.value()
                : builder.debugName;
        this.style = builder.style == null ? LayoutStyleSnapshot.defaults() : builder.style;
        this.measureFunc = builder.measureFunc == null ? LayoutMeasureFunc.NONE : builder.measureFunc;
        this.baseline = builder.baseline;
        this.minContentSize = builder.minContentSize;
        this.maxContentSize = builder.maxContentSize;
        validateChildren(builder.children);
        this.children = List.copyOf(builder.children);
    }

    private static void validateChildren(List<LayoutNode> children) {
        Set<LayoutNodeId> ids = new HashSet<>();
        Set<LayoutNode> identities = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (LayoutNode child : children) {
            if (!ids.add(child.id())) {
                throw new IllegalArgumentException("Duplicate child layout node id: " + child.id());
            }
            if (!identities.add(child)) {
                throw new IllegalArgumentException("Layout node is attached more than once: " + child.id());
            }
        }
    }

    /**
     * Creates a node builder with the given string identifier.
     */
    public static Builder builder(String id) {
        return builder(LayoutNodeId.of(id));
    }

    /**
     * Creates a node builder with the given identifier.
     */
    public static Builder builder(LayoutNodeId id) {
        return new Builder(id);
    }

    /**
     * Validates that every node in the tree has a unique identifier and a single parent.
     *
     * @param root tree root
     */
    public static void validateTree(LayoutNode root) {
        Objects.requireNonNull(root, "root");
        validateTree(root, root.id().value(), new java.util.HashMap<>(),
                java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
    }

    private static void validateTree(LayoutNode node,
                                     String path,
                                     java.util.Map<LayoutNodeId, String> paths,
                                     java.util.Set<LayoutNode> visited) {
        Objects.requireNonNull(node, "node");
        if (!visited.add(node)) {
            throw new IllegalArgumentException("Layout node is attached more than once at " + path);
        }
        String previous = paths.putIfAbsent(node.id(), path);
        if (previous != null) {
            throw new IllegalArgumentException("Duplicate layout node id " + node.id()
                    + " at " + previous + " and " + path);
        }
        for (int index = 0; index < node.children().size(); index++) {
            LayoutNode child = node.children().get(index);
            validateTree(child, path + "/" + index + ":" + child.id().value(), paths, visited);
        }
    }

    /**
     * Returns the node identifier.
     */
    public LayoutNodeId id() {
        return id;
    }

    /**
     * Returns the debug name of the node.
     */
    public String debugName() {
        return debugName;
    }

    /**
     * Returns the node style snapshot.
     */
    public LayoutStyleSnapshot style() {
        return style;
    }

    /**
     * Returns the leaf content measurement function.
     */
    public LayoutMeasureFunc measureFunc() {
        return measureFunc;
    }

    /**
     * Returns the content baseline from the cross-start edge of the border box, or {@code NaN}.
     */
    public float baseline() {
        return baseline;
    }

    /**
     * Returns the minimum content size, or {@code null}.
     */
    public LayoutSize minContentSize() {
        return minContentSize;
    }

    /**
     * Returns the maximum content size, or {@code null}.
     */
    public LayoutSize maxContentSize() {
        return maxContentSize;
    }

    /**
     * Returns the child nodes associated with this node.
     */
    public List<LayoutNode> children() {
        return children;
    }

    /**
     * Checks whether this node is a leaf (has no children).
     */
    public boolean leaf() {
        return children.isEmpty();
    }

    public static final class Builder {
        /**
         * Identifier of the node being built.
         */
        private final LayoutNodeId id;
        /**
         * Accumulated child nodes.
         */
        private final List<LayoutNode> children = new ObjectArrayList<>();
        /**
         * Debug name; defaults to the node identifier.
         */
        private String debugName;
        /**
         * Style snapshot; defaults to the default style.
         */
        private LayoutStyleSnapshot style;
        /**
         * Leaf measurement function; defaults to {@code NONE}.
         */
        private LayoutMeasureFunc measureFunc;
        /**
         * Content baseline from the cross-start edge of the border box, or {@code NaN}.
         */
        private float baseline = Float.NaN;
        /**
         * Minimum content size for intrinsic layout, or {@code null}.
         */
        private LayoutSize minContentSize;
        /**
         * Maximum content size for intrinsic layout, or {@code null}.
         */
        private LayoutSize maxContentSize;

        /**
         * Creates a builder for a node with the given identifier.
         */
        private Builder(LayoutNodeId id) {
            this.id = Objects.requireNonNull(id, "id");
        }

        /**
         * Sets the debug name of the node.
         */
        public Builder debugName(String debugName) {
            this.debugName = debugName;
            return this;
        }

        /**
         * Sets the node style snapshot.
         */
        public Builder style(LayoutStyleSnapshot style) {
            this.style = style == null ? LayoutStyleSnapshot.defaults() : style;
            return this;
        }

        /**
         * Sets the node style from a mutable {@code LayoutStyle}.
         */
        public Builder style(LayoutStyle style) {
            return style(LayoutStyleMapper.from(style));
        }

        /**
         * Sets the node style from legacy constraints.
         */
        public Builder legacyConstraints(LayoutConstraints constraints) {
            return style(LayoutStyleMapper.from(constraints));
        }

        /**
         * Measures element or text size in a given layout context.
         */
        public Builder measure(LayoutMeasureFunc measureFunc) {
            this.measureFunc = measureFunc == null ? LayoutMeasureFunc.NONE : measureFunc;
            return this;
        }

        /**
         * Sets the content baseline from the cross-start edge of the border box.
         */
        public Builder baseline(float baseline) {
            this.baseline = baseline;
            return this;
        }

        /**
         * Sets the minimum content size for intrinsic layout.
         */
        public Builder minContentSize(LayoutSize minContentSize) {
            this.minContentSize = minContentSize;
            return this;
        }

        /**
         * Sets the maximum content size for intrinsic layout.
         */
        public Builder maxContentSize(LayoutSize maxContentSize) {
            this.maxContentSize = maxContentSize;
            return this;
        }

        /**
         * Adds a child node; {@code null} is ignored.
         */
        public Builder child(LayoutNode child) {
            if (child != null) {
                children.add(child);
            }
            return this;
        }

        /**
         * Adds multiple child nodes; a {@code null} collection is ignored.
         */
        public Builder children(Collection<LayoutNode> children) {
            if (children != null) {
                for (LayoutNode child : children) {
                    /** Adds the next child node. */
                    child(child);
                }
            }
            return this;
        }

        /**
         * Builds an immutable node from the accumulated state.
         */
        public LayoutNode build() {
            return new LayoutNode(this);
        }
    }
}
