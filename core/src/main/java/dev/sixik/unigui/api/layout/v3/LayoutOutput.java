package dev.sixik.unigui.api.layout.v3;

import java.util.*;

/**
 * Ordered set of results from a single V3 layout computation pass.
 */
public final class LayoutOutput {
    /**
     * Root node identifier for the layout pass.
     */
    private final LayoutNodeId rootId;
    /**
     * Layout results keyed by node identifier.
     */
    private final Map<LayoutNodeId, LayoutResult> results;

    /**
     * Creates pass output with a root identifier and result map.
     */
    public LayoutOutput(LayoutNodeId rootId, Map<LayoutNodeId, LayoutResult> results) {
        this.rootId = Objects.requireNonNull(rootId, "rootId");
        this.results = Collections.unmodifiableMap(new LinkedHashMap<>(
                results == null ? Map.of() : results));
    }

    /**
     * Creates an output builder for the given root node.
     */
    public static Builder builder(LayoutNodeId rootId) {
        return new Builder(rootId);
    }

    /**
     * Returns the layout result for the root node.
     */
    public LayoutResult rootResult() {
        return result(rootId);
    }

    /**
     * Returns the layout result for the given node identifier, or {@code null}.
     */
    public LayoutResult result(LayoutNodeId id) {
        return results.get(id);
    }

    /**
     * Returns all layout results keyed by node identifier.
     */
    public Map<LayoutNodeId, LayoutResult> results() {
        return results;
    }

    /**
     * Returns layout results in tree traversal order.
     */
    public Collection<LayoutResult> orderedResults() {
        return results.values();
    }

    public static final class Builder {
        /**
         * Root node identifier of the output being built.
         */
        private final LayoutNodeId rootId;
        /**
         * Accumulated results keyed by node identifier.
         */
        private final LinkedHashMap<LayoutNodeId, LayoutResult> results = new LinkedHashMap<>();

        /**
         * Creates an output builder for the given root node.
         */
        private Builder(LayoutNodeId rootId) {
            this.rootId = Objects.requireNonNull(rootId, "rootId");
        }

        /**
         * Adds a node result; {@code null} is ignored.
         */
        public Builder add(LayoutResult result) {
            if (result != null) {
                results.put(result.id(), result);
            }
            return this;
        }

        /**
         * Returns an already-added result for the identifier, or {@code null}.
         */
        public LayoutResult peek(LayoutNodeId id) {
            return results.get(id);
        }

        /**
         * Builds an immutable output from the accumulated results.
         */
        public LayoutOutput build() {
            return new LayoutOutput(rootId, results);
        }
    }
}
