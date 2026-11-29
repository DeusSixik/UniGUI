package dev.sixik.unigui.api.layout.v3;

import java.util.Objects;

/**
 * Stable identifier associating a layout result with a widget or synthetic node.
 */
public record LayoutNodeId(String value) {
    public LayoutNodeId {
        value = Objects.requireNonNull(value, "value").trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("LayoutNodeId cannot be empty");
        }
    }

    public static LayoutNodeId of(String value) {
        return new LayoutNodeId(value);
    }

    public static LayoutNodeId root() {
        return new LayoutNodeId("root");
    }

    @Override
    public String toString() {
        return value;
    }
}
