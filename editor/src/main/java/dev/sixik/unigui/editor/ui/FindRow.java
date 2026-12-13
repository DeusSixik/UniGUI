package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.interaction.Button;

import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Строка результатов поиска: файл или найденное в нём место. Совпавшая часть текста подсвечена.
 */
final class FindRow extends Button {
    /**
     * Высота строки.
     */
    static final float HEIGHT = 18.0f;

    private static final float ICON = 11.0f;
    private static final float INDENT = 18.0f;
    private static final WidgetRender RENDERER = WidgetRender.of(Button.class, (draw, button) -> {
        if (button instanceof FindRow row) row.paint(draw);
    });

    private final UiIcon icon;
    private final ColorView tint;
    private final String note;
    private final String where;
    private final String query;
    private final boolean file;
    private final BooleanSupplier selected;

    /**
     * @param title    имя файла или найденного места
     * @param icon     значок
     * @param tint     цвет значка
     * @param note     приглушённый текст за именем: папка файла или совпавшее свойство
     * @param where    подпись справа: граф, вид записи или число находок
     * @param query    искомый текст в нижнем регистре
     * @param file     {@code true} у строки файла: находки идут под ней с отступом
     * @param selected выбрана ли строка
     */
    FindRow(String title, UiIcon icon, ColorView tint, String note, String where, String query, boolean file,
            BooleanSupplier selected) {
        super(title);
        this.icon = icon;
        this.tint = tint;
        this.note = note;
        this.where = where;
        this.query = query;
        this.file = file;
        this.selected = selected;
        themeEnabled(false);
        focusRingVisible(false);
        focusable(false);
        renderer(RENDERER);
        layout(style -> style.widthPercent(100.0f).height(HEIGHT).flexShrink(0.0f));
    }

    private void paint(DrawScope draw) {
        RectView b = layoutBounds();
        if (b.width() <= 0.0f || b.height() <= 0.0f) return;
        boolean on = selected.getAsBoolean();
        if (on || hovered()) {
            draw.rectFilled(b.x(), b.y(), b.width(), b.height(), on ? EditorStyles.SELECTION_BLUE : EditorStyles.BG_HEADER);
        }
        float x = b.x() + 6.0f + (file ? 0.0f : INDENT);
        icon.draw(draw, x, b.y() + (b.height() - ICON) * 0.5f, ICON, on ? EditorStyles.TEXT_BOLD : tint);
        x += ICON + 5.0f;
        float right = b.x() + b.width() - 10.0f;
        ColorView quiet = on ? EditorStyles.TEXT_PRIMARY : EditorStyles.TEXT_MUTED;
        if (!where.isEmpty()) {
            float width = TextEngine.measureLineWidth(draw.context(), RichText.plain(where));
            right -= width;
            text(draw, where, right, right + width, quiet, false);
            right -= 8.0f;
        }
        x = text(draw, text(), x, right, on || file ? EditorStyles.TEXT_BOLD : EditorStyles.TEXT_PRIMARY, true);
        if (!note.isEmpty()) text(draw, note, x + 8.0f, right, quiet, !file);
    }

    /**
     * @return правый край текста
     */
    private float text(DrawScope draw, String value, float x, float right, ColorView color, boolean marked) {
        RectView b = layoutBounds();
        if (right <= x) return x;
        RichText text = RichText.plain(value);
        float width = TextEngine.measureLineWidth(draw.context(), text);
        float height = TextEngine.measureTextHeight(draw.context(), text);
        float y = b.y() + Math.max(0.0f, b.height() - height) * 0.5f;
        draw.pushTextClip(x, b.y(), right - x, b.height());
        try {
            int at = marked && !query.isEmpty() ? value.toLowerCase(Locale.ROOT).indexOf(query) : -1;
            if (at >= 0 && at + query.length() <= value.length()) {
                float from = TextEngine.measureLineWidth(draw.context(), RichText.plain(value.substring(0, at)));
                float to = TextEngine.measureLineWidth(draw.context(), RichText.plain(value.substring(0, at + query.length())));
                draw.roundedRectFilled(x + from - 1.0f, y - 1.0f, to - from + 2.0f, height + 2.0f, 2.0f, EditorStyles.FOUND);
            }
            TextEngine.drawInline(draw, text, x, y, width, height, Paint.fill(color));
        } finally {
            draw.popClip();
        }
        return Math.min(right, x + width);
    }
}
