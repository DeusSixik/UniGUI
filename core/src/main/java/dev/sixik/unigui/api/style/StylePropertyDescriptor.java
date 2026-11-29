package dev.sixik.unigui.api.style;

import java.util.Objects;

/**
 * Metadata for a declarative style property used by XML serialization and the editor inspector.
 *
 * <p>A descriptor binds together a typed {@link StyleKey}, human-readable labels, and a
 * {@link StyleValueCodec}. This lets the editor display the property in the right category,
 * parse its XML value, and serialize it back without knowing the concrete Java type.</p>
 *
 * @param key          typed property key
 * @param displayName  property label for the inspector UI
 * @param category     property group in the inspector
 * @param defaultValue default value for newly created styles
 * @param codec        codec for XML/string serialization
 * @param description  short property description for tooltip/help UI
 * @param <T>          Java type of the property value
 */
public record StylePropertyDescriptor<T>(StyleKey<T> key,
                                         String displayName,
                                         String category,
                                         T defaultValue,
                                         StyleValueCodec<T> codec,
                                         String description) {
    /**
     * Normalizes labels and validates required descriptor fields.
     */
    public StylePropertyDescriptor {
        key = Objects.requireNonNull(key, "key");
        displayName = normalize(displayName, key.id());
        category = normalize(category, "General");
        codec = Objects.requireNonNull(codec, "codec");
        description = normalize(description, "");
    }

    private static String normalize(String value, String fallback) {
        String normalized = value == null ? "" : value.trim();
        return normalized.isEmpty() ? fallback : normalized;
    }

    /**
     * Parses a string value from XML or editor input.
     *
     * @param value string value
     * @return typed property value
     */
    public T parse(String value) {
        return codec.parse(value);
    }

    /**
     * Formats a property value for XML or editor output.
     *
     * @param value property value
     * @return string representation or empty string for {@code null}
     */
    public String format(Object value) {
        if (value == null) return "";
        return codec.format(key.type().cast(value));
    }
}