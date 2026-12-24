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
    private java.util.function.Function<String, FontFace> resolver;
    private FontFace font;
    private String reportedFont;
    private Float size;
    private Float tracking;
    private TextTransform transform;

    /** Идентификатор хранится в правиле, а гарнитура принадлежит паку виджета. */
    public void fontResolver(java.util.function.Function<String, FontFace> resolver) {
        this.resolver = resolver;
    }

    private FontFace resolveFont(WidgetBase widget, WidgetState state) {
        String id = widget.styleValue(StyleKeys.TEXT_FONT, state, null);
        if (id == null) return null;
        if (widget instanceof FontTarget target && target.fontFace() != null && id.equals(target.fontFace().id()))
            return target.fontFace();
        FontFace face = null;
        String problem = null;
        try {
            if (resolver != null) face = resolver.apply(id);
        } catch (IllegalArgumentException invalid) {
            problem = invalid.getMessage();
        }
        if (face == null && problem == null) face = Fonts.global().find(id);
        if (face != null) reportedFont = null;
        else if (!id.equals(reportedFont)) {
            reportedFont = id;
            dev.sixik.unigui.api.backend.UniGuiRuntime.logger(TextStyle.class).warn(
                    "Cannot apply text.font '{}' to {}: {}", id, widget.getClass().getSimpleName(),
                    problem == null ? "unknown font" : problem);
        }
        return face;
    }

    /** Возвращает true, если изменились метрики или преобразование текста. */
    public boolean resolve(WidgetBase widget) {
        WidgetState state = widget.activeState();
        FontFace nextFont = resolveFont(widget, state);
        Float nextSize = widget.styleValue(StyleKeys.TEXT_SIZE, state, null);
        Float nextTracking = widget.styleValue(StyleKeys.TEXT_TRACKING, state, null);
        TextTransform nextTransform = widget.styleValue(StyleKeys.TEXT_TRANSFORM, state, null);
        if (font == nextFont && Objects.equals(size, nextSize) && Objects.equals(tracking, nextTracking)
                && transform == nextTransform) return false;
        font = nextFont;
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
        if (font != null) source = source.mapTextRuns(run -> run.font() == null ? run.withFont(font) : run);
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
        return new TextRun(text, font == null ? this.font : font, pixelSize(), color, tracking(), transform);
    }
}
