package dev.sixik.unigui.api.schema;

import dev.sixik.unigui.api.widget.Widget;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

import java.util.function.Function;

public abstract class WidgetSchema {

    public enum Format {
        STRING(obj -> obj instanceof CharSequence),
        BYTE(obj -> obj instanceof byte[] || obj instanceof Byte[]);

        final Function<Object, Boolean> condition;

        Format(Function<Object, Boolean> condition) {
            this.condition = condition;
        }

        public final boolean check(Object obj) {
            return condition.apply(obj);
        }
    }

    public abstract ResultData save(Widget root);

    @Contract("null -> fail")
    public final @NotNull Widget load(Object input) {
        final Widget out = load(format(), input);
        if(out == null) {
            throw new RuntimeException("Failed to load Widget.");
        }

        return out;
    }

    @Contract("_, null -> fail")
    protected abstract @NotNull Widget load(Format format, Object input);

    public abstract Format format();

    protected final void checkFormat(Format format) {
        if (format != format()) {
            throw new IllegalArgumentException("Unsupported format: " + format + ". Required " + format().name().toUpperCase() + ".");
        }
    }

    public record ResultData(Format format, @NotNull Object value) {

        public ResultData {
            if(value == null) {
                throw new NullPointerException("Value must not be null");
            }

            switch (format) {
                case STRING -> {
                    if(!(value instanceof CharSequence)) {
                        throw new IllegalArgumentException("Format STRING expected.");
                    }
                }
                case BYTE -> {
                    if(!(value instanceof byte[] || value instanceof Byte[])) {
                        throw new IllegalArgumentException("Format BYTE expected.");
                    }
                }
            }
        }
    }
}
