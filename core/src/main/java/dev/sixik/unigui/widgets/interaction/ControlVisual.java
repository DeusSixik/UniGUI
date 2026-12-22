package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.xaml.load.ButtonTemplate;
import dev.sixik.unigui.xaml.load.PropertyTarget;
import dev.sixik.unigui.xaml.load.SliderTemplate;
import dev.sixik.unigui.xaml.schema.Template;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Декоративное дерево с собственной сессией и односторонними привязками к владельцу. */
class ControlVisual implements AutoCloseable {
    private final Template.Instance instance;
    final StackPanel root;
    final List<Widget> children;
    private final List<Binding> bindings = new ArrayList<>();

    ControlVisual(Widget owner, Template template) {
        instance = template.instantiate(Map.of("TemplateBinding", (context, use, target) -> {
            String name = owner instanceof Slider ? SliderTemplate.binding(use, target.valueType())
                    : ButtonTemplate.binding(use, target.valueType());
            var binding = new Binding(name, target);
            binding.update(owner);
            bindings.add(binding);
        }));
        if (!(instance.widget() instanceof StackPanel panel)) {
            close();
            throw new IllegalArgumentException("ControlTemplate root must be a StackPanel.");
        }
        root = panel;
        children = List.of(root);
        try {
            root.applyQueuedMutations();
            decorative(root);
        } catch (RuntimeException failure) {
            close();
            throw failure;
        }
    }

    private static void decorative(Widget widget) {
        if (widget instanceof WidgetBase base) base.focusable(false);
        for (var child : widget.children()) decorative(child);
    }

    void update(Widget owner) {
        for (int i = 0; i < bindings.size(); i++) bindings.get(i).update(owner);
    }

    private static final class Binding {
        final String name;
        final PropertyTarget target;
        private MutableColor color;
        private String text;
        private int previous;
        private boolean initialized;

        Binding(String name, PropertyTarget target) {
            this.name = name;
            this.target = target;
        }

        void update(Widget owner) {
            if (name.equals("enabled")) {
                int flag = owner.enabled() ? 1 : 0;
                if (initialized && previous == flag) return;
                target.setValue(target.valueType() == String.class ? Boolean.toString(owner.enabled()) : owner.enabled());
                previous = flag;
                initialized = true;
                return;
            }
            if (owner instanceof Button button) {
                switch (name) {
                    case "text" -> {
                        if (!button.text().equals(text)) {
                            target.setValue(button.text());
                            text = button.text();
                        }
                    }
                    case "background" -> color(button.templateBackground());
                    case "borderColor" -> color(button.borderColor());
                    case "textColor" -> color(button.textColor());
                    default -> throw new IllegalStateException(name);
                }
                return;
            }
            Slider slider = (Slider) owner;
            switch (name) {
                case "trackColor" -> { color(slider.renderedTrackColor()); return; }
                case "fillColor" -> { color(slider.renderedFillColor()); return; }
                case "knobColor" -> { color(slider.renderedKnobColor()); return; }
            }
            float number = switch (name) {
                case "value" -> slider.value();
                case "min" -> slider.min();
                case "max" -> slider.max();
                case "step" -> slider.step();
                default -> throw new IllegalStateException(name);
            };
            int bits = Float.floatToIntBits(number);
            if (initialized && previous == bits) return;
            if (target.valueType() == String.class) {
                target.setValue(number == (int) number ? Integer.toString((int) number) : Float.toString(number));
            } else target.setValue(number);
            previous = bits;
            initialized = true;
        }

        private void color(ColorView value) {
            if (color != null && color.r() == value.r() && color.g() == value.g()
                    && color.b() == value.b() && color.a() == value.a()) return;
            if (color == null) color = new MutableColor();
            target.setValue(color.set(value));
        }
    }

    void arrange(RectView bounds, float scale) {
        root.measureCached(new LayoutContext(bounds.width(), bounds.height(), scale));
        root.arrange(bounds);
    }

    @Override
    public void close() {
        instance.close();
        instance.widget().dispose();
    }
}
