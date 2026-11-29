package dev.sixik.unigui.api.style;

/**
 * Describes how a named style should be rendered.
 *
 * <p>A declarative backend holds only {@link Style} properties and can be fully edited as data.
 * A custom backend retains those same properties while additionally referencing a Java renderer by id.
 * This escape hatch supports custom visual effects that cannot be expressed with style properties alone.</p>
 */
public sealed interface StyleBackend permits StyleBackend.Declarative, StyleBackend.Custom {
    /**
     * Creates a declarative backend.
     *
     * @param style style properties
     * @return backend without a custom renderer
     */
    static StyleBackend declarative(Style style) {
        return new Declarative(style);
    }

    /**
     * Creates a backend referencing a custom renderer.
     *
     * @param rendererId renderer id in {@code WidgetRenderRegistry}
     * @param style      style properties
     * @return backend using a custom renderer path
     */
    static StyleBackend custom(String rendererId, Style style) {
        return new Custom(rendererId, style);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * @return style properties available to both declarative and custom renderer paths
     */
    Style style();

    /**
     * @return {@code true} if the backend uses a custom renderer id
     */
    default boolean customRenderer() {
        return false;
    }

    /**
     * @return custom renderer id or empty string
     */
    default String rendererId() {
        return "";
    }

    /**
     * Declarative backend built solely from style properties.
     */
    record Declarative(Style style) implements StyleBackend {
        /**
         * Normalizes a missing style to {@link Style#EMPTY}.
         */
        public Declarative {
            style = style == null ? Style.EMPTY : style;
        }
    }

    /**
     * Backend that pairs style properties with a Java renderer reference.
     */
    record Custom(String rendererId, Style style) implements StyleBackend {
        /**
         * Normalizes the renderer id and missing style.
         */
        public Custom {
            rendererId = normalize(rendererId);
            style = style == null ? Style.EMPTY : style;
        }

        @Override
        public boolean customRenderer() {
            return !rendererId.isEmpty();
        }
    }
}