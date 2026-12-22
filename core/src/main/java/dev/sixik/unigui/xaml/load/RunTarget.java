package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.RichTextSpan;
import dev.sixik.unigui.api.text.TextRun;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.TextWidget;
import dev.sixik.unigui.widgets.interaction.ButtonBase;
import dev.sixik.unigui.xaml.TextRuns;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.schema.LoadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Приёмник односторонней привязки. У каждого фрагмента есть постоянный индекс, даже при пустом значении. */
record RunTarget(Caption caption, int index) implements PropertyTarget {
    /** Первичные значения приходят синхронно. Публикуем начальную подпись целиком за один раз. */
    static final class Caption {
        final List<RichTextSpan> spans = new ArrayList<>();
        final Widget widget;
        boolean ready;

        Caption(Widget widget) {
            this.widget = widget;
        }

        void publish() {
            var text = RichText.ofSpans(spans);
            if (widget instanceof TextWidget label) label.richText(text);
            else ((ButtonBase<?>) widget).richText(text);
        }
    }

    static void install(Widget widget, TextRuns runs, LoadContext load, MarkupExtensionRegistry extensions,
                        ExtensionContext context) {
        var caption = new Caption(widget);
        for (var run : runs.runs()) {
            int index = caption.spans.size();
            caption.spans.add(run.span(load::font, load.textures(), ""));
            if (!run.dynamic()) continue;
            var use = run.source();
            var handler = extensions.find(use.name()).orElseThrow(
                    () -> new IllegalArgumentException("Unknown Run expression '" + run.kind() + "'"));
            handler.apply(context, use, new RunTarget(caption, index));
        }
        caption.ready = true;
        caption.publish();
    }

    @Override public Widget widget() { return caption.widget; }
    @Override public String name() { return "RichText.Run[" + index + "].text"; }
    @Override public String describe() { return caption.widget.getClass().getSimpleName() + "." + name(); }
    @Override public boolean bindable() { return true; }
    @Override public Class<?> valueType() { return String.class; }
    @Override public Class<?> bindingType() { return Object.class; }
    @Override public EventSubscription observe(Consumer<Object> onChange) { return null; }

    @Override
    public void setValue(Object value) {
        setText(value == null ? "" : ParamType.text(value));
    }

    @Override
    public void setText(String text) {
        var before = (TextRun) caption.spans.get(index);
        var next = before.withText(text);
        if (next == before) return;
        caption.spans.set(index, next);
        if (caption.ready) caption.publish();
    }
}
