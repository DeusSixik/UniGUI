package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.text.*;

import java.util.Objects;

/**
 * Параметры текста после разрешения каскада. Отсутствующие значения сохраняют
 * оформление каждого фрагмента RichText. Исходный текст остаётся неизменным.
 */
public final class TextStyle {
    private final Paint fill = new Paint();
    private Float size;
    private Float tracking;
    private TextTransform transform;

    /** Возвращает true, если изменились метрики или преобразование текста. */
    public boolean resolve(WidgetBase widget) {
        WidgetState state = widget.activeState();
        Float nextSize = widget.styleValue(StyleKeys.TEXT_SIZE, state, null);
        Float nextTracking = widget.styleValue(StyleKeys.TEXT_TRACKING, state, null);
        TextTransform nextTransform = widget.styleValue(StyleKeys.TEXT_TRANSFORM, state, null);
        if (Objects.equals(size, nextSize) && Objects.equals(tracking, nextTracking)
                && transform == nextTransform) return false;
        size = nextSize;
        tracking = nextTracking;
        transform = nextTransform;
        return true;
    }

    /** Borrowed for one draw call. The command recorder snapshots its color. */
    public Paint fill(ColorView color) {
        return fill.color(color);
    }

    public RichText apply(RichText source) {
        return source.inheritTextStyle(size, tracking, transform);
    }

    public float pixelSize() {
        return size == null || !Float.isFinite(size) ? TextRun.DEFAULT_PIXEL_SIZE : Math.max(1, size);
    }

    private float tracking() {
        return tracking == null || !Float.isFinite(tracking) ? 0 : Math.max(0, tracking);
    }

    public float trackingAdvance() {
        return tracking() * pixelSize();
    }

    public TextRun run(String text, FontFace font, ColorView color) {
        return new TextRun(text, font, pixelSize(), color, tracking(), transform);
    }
}
