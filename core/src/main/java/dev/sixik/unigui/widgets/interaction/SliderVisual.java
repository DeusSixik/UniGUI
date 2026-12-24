package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.xaml.schema.Template;

/** Координаты вдоль оси и долю заполнения передаёт Slider. */
final class SliderVisual extends ControlVisual {
    private final Widget track;
    private final Widget fill;
    private final Widget thumb;
    private final MutableRect rect = new MutableRect();
    private boolean arranged;
    private boolean vertical;
    private float length;
    private long styleVersion;
    private Float localTrack, localThumb;

    SliderVisual(Slider slider, Template template) {
        super(slider, template);
        try {
            var nodes = template.node().children().get(0).children();
            var widgets = root.children();
            if (nodes.size() != widgets.size()) throw new IllegalArgumentException("Invalid Slider template children.");
            Widget rail = null, progress = null, handle = null;
            for (int i = 0; i < nodes.size(); i++) {
                switch (nodes.get(i).attributeText("Part", "")) {
                    case "Track" -> rail = widgets.get(i);
                    case "Fill" -> progress = widgets.get(i);
                    case "Thumb" -> handle = widgets.get(i);
                }
            }
            if (rail == null || handle == null) throw new IllegalArgumentException("Slider needs Track and Thumb.");
            track = rail;
            fill = progress;
            thumb = handle;
        } catch (RuntimeException failure) {
            close();
            throw failure;
        }
    }

    @Override
    void arrange(RectView bounds, float scale) {
        super.arrange(bounds, scale);
        arranged = false;
    }

    void position(Slider slider, boolean vertical, float length) {
        // Локальные размеры хранятся отдельно от таблиц стилей. Сброс через null также меняет геометрию.
        long version = slider.currentRenderStyleVersion() * 128 + slider.activeState().mask();
        if (arranged && this.vertical == vertical && this.length == length && styleVersion == version
                && localTrack == slider.trackThickness() && localThumb == slider.thumbThickness()) return;
        this.vertical = vertical;
        this.length = length;
        styleVersion = version;
        localTrack = slider.trackThickness();
        localThumb = slider.thumbThickness();
        RectView bounds = slider.layoutBounds();
        float x = bounds.x(), y = bounds.y(), width = bounds.width(), height = bounds.height();
        float cross = vertical ? width : height;
        float rail = automatic(track, vertical) ? slider.trackSize(cross) : dimension(track, vertical, cross, 0);
        float bar = fill == null ? 0 : dimension(fill, vertical, cross, rail);
        float knob = automatic(thumb, !vertical) ? slider.knobSize() : 0;
        float w = dimension(thumb, true, width, vertical ? Math.max(1, width - 4) : knob);
        float h = dimension(thumb, false, height, vertical ? knob : Math.max(1, height - 4));
        if (vertical) {
            float tip = y + height - length;
            track.arrange(rect.set(x + (width - rail) / 2, y, rail, height));
            if (fill != null) fill.arrange(rect.set(x + (width - bar) / 2, tip, bar, length));
            thumb.arrange(rect.set(x + (width - w) / 2, tip - h / 2, w, h));
        } else {
            track.arrange(rect.set(x, y + (height - rail) / 2, width, rail));
            if (fill != null) fill.arrange(rect.set(x, y + (height - bar) / 2, length, bar));
            thumb.arrange(rect.set(x + length - w / 2, y + (height - h) / 2, w, h));
        }
        arranged = true;
    }

    private static boolean automatic(Widget child, boolean width) {
        var style = child.layoutStyle();
        return (width ? style.width() : style.height()).isAuto();
    }

    private static float dimension(Widget child, boolean width, float available, float fallback) {
        if (automatic(child, width)) return fallback;
        return width ? StackPanel.preferredWidth(child, available) : StackPanel.preferredHeight(child, available);
    }
}
