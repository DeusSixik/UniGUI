package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/**
 * Converts a declarative style property value between XML text and a typed Java value.
 *
 * <p>A codec is attached to a {@link StylePropertyDescriptor}, enabling a single editor/XML
 * pipeline to handle numbers, colors, enums, and future custom types uniformly.</p>
 *
 * @param <T> Java type of the property value
 */
public interface StyleValueCodec<T> {
    /**
     * Creates a codec from parser and formatter functions.
     *
     * @param parser    parsing function
     * @param formatter formatting function
     * @param <T>       Java value type
     * @return new codec
     */
    static <T> StyleValueCodec<T> of(Function<String, T> parser, Function<T, String> formatter) {
        Objects.requireNonNull(parser, "parser");
        Objects.requireNonNull(formatter, "formatter");
        return new StyleValueCodec<>() {
            @Override
            public T parse(String value) {
                return parser.apply(value == null ? "" : value.trim());
            }

            @Override
            public String format(T value) {
                return value == null ? "" : formatter.apply(value);
            }
        };
    }

    /**
     * @return codec for plain strings
     */
    static StyleValueCodec<String> string() {
        return of(value -> value, value -> value);
    }

    /**
     * @return codec for {@link Float} values
     */
    static StyleValueCodec<Float> floatingPoint() {
        return of(value -> {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("Expected floating point value.");
            }
            return Float.parseFloat(value.trim());
        }, value -> {
            if (value == null) return "";
            if (!Float.isFinite(value)) return "0";
            String text = Float.toString(value);
            return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
        });
    }

    /**
     * @return codec for RGBA/HEX colors
     */
    static StyleValueCodec<ColorView> color() {
        return of(MutableColor::fromHex, value -> {
            if (value == null) return "";
            return MutableColor.rgba(value.r(), value.g(), value.b(), value.a()).toHexString(true);
        });
    }

    /**
     * Creates a codec for enum values.
     *
     * @param type enum class
     * @param <E>  enum type
     * @return codec accepting {@code kebab-case}, {@code dot.case}, and {@code UPPER_CASE}
     */
    static <E extends Enum<E>> StyleValueCodec<E> enumCodec(Class<E> type) {
        Objects.requireNonNull(type, "type");
        return of(value -> {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("Expected " + type.getSimpleName() + " value.");
            }
            String normalized = value.trim()
                    .replace('-', '_')
                    .replace('.', '_')
                    .toUpperCase(Locale.ROOT);
            return Enum.valueOf(type, normalized);
        }, value -> value == null ? "" : value.name());
    }

    /**
     * Parses a string into a typed value.
     *
     * @param value string from XML or editor input
     * @return typed value
     */
    T parse(String value);

    /**
     * Formats a value back into an XML or editor string.
     *
     * @param value property value
     * @return string representation
     */
    String format(T value);
}