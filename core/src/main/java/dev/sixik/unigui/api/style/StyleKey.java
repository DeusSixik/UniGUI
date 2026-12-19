package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.Objects;

/**
 * Typed key for a single style property.
 *
 * <p>A key consists of a string id used in XML and the editor, and a Java type that guards
 * the runtime against storing values of an incompatible class. Two keys are equal only if both
 * their id and type match.</p>
 *
 * <pre>{@code
 * StyleKey<Float> radius = StyleKey.of("radius", Float.class);
 * }</pre>
 *
 * @param <T> Java type of the property value
 */
@AiDoc(
        summary = "Typed identifier pairing a string property id with its Java value `Class<T>`.",
        purpose = "Provides type-safe reads and writes in `Style` and `MutableStyle` without casting untyped maps.",
        useWhen = {
                "Read or write a built-in property from `StyleKeys`.",
                "Define a custom typed style property via `StyleKey.of(id, type)`."
        },
        criticalRules = {
                "Two `StyleKey` instances are equal only when both `id` and `type` match.",
                "Prefer built-in constants in `StyleKeys` over creating duplicate keys for standard properties."
        },
        related = {"StyleKeys", "StyleKeyRegistry", "StylePropertyDescriptor", "Style"})
public final class StyleKey<T> {
    private final String id;
    private final Class<T> type;

    private StyleKey(String id, Class<T> type) {
        this.id = Objects.requireNonNull(id, "id");
        this.type = Objects.requireNonNull(type, "type");
    }

    /**
     * Creates a new property key.
     *
     * @param id   stable string property id
     * @param type Java type of the property value
     * @param <T>  Java type of the property value
     * @return typed key
     */
    public static <T> StyleKey<T> of(String id, Class<T> type) {
        return new StyleKey<>(id, type);
    }

    /**
     * @return string property id for XML, StylePack, and the inspector
     */
    public String id() {
        return id;
    }

    /**
     * @return Java type of the property value
     */
    public Class<T> type() {
        return type;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof StyleKey<?> styleKey)) return false;
        return id.equals(styleKey.id) && type.equals(styleKey.type);
    }

    @Override
    public int hashCode() {
        return 31 * id.hashCode() + type.hashCode();
    }

    @Override
    public String toString() {
        return "StyleKey[" + id + "]";
    }
}