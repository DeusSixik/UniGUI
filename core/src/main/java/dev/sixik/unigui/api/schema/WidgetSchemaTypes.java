package dev.sixik.unigui.api.schema;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.Xaml;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

public final class WidgetSchemaTypes {

    public static final WidgetSchema XAML = new WidgetSchema() {

        @Override
        public ResultData save(Widget root) {
            return new ResultData(Format.STRING, Xaml.save(root));
        }

        @Contract("_, null -> fail")
        @Override
        protected @NotNull Widget load(Format format, Object input) {
            checkFormat(format);

            if(!format.check(input)) {
                throw new IllegalArgumentException("Unsupported input class: " + input.getClass() + ". Required String.");
            }

            return Xaml.load(input.toString());
        }

        @Override
        public Format format() {
            return Format.STRING;
        }
    };

    public static final WidgetSchema BAML = new WidgetSchema() {

        @Override
        public ResultData save(Widget root) {
            return new ResultData(Format.BYTE, Xaml.saveBaml(root));
        }

        @Contract("_, null -> fail")
        @Override
        protected @NotNull Widget load(Format format, Object input) {
            checkFormat(format);

            if(!format.check(input)) {
                throw new IllegalArgumentException("Unsupported input class: " + input.getClass() + ". Required byte[].");
            }

            return Xaml.load((byte[]) input);
        }

        @Override
        public Format format() {
            return Format.BYTE;
        }
    };
}
