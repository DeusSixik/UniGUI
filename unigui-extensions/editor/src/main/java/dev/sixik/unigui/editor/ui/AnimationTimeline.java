package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.CanvasWidget;
import dev.sixik.unigui.xaml.animation.AnimationDefinition;
import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.animation.Curves;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Шкала времени: линейка с бегунком и дорожки, собранные по виджетам. Рисует и переводит движения указателя в действия,
 * а документ меняет владелец.
 */
final class AnimationTimeline {
    /**
     * Шаг, к которому прилипают бегунок и ключи.
     */
    static final float SNAP = 0.05f;
    /**
     * Ширина столбца с именами дорожек.
     */
    private static final float LABELS = 136.0f;
    private static final float RULER = 18.0f;
    private static final float ROW = 17.0f;
    private static final float PAD = 8.0f;
    private static final float KEY_SIZE = 4.0f;
    private static final float KEY_REACH = 6.0f;
    private static final float[] SPANS = {1.0f, 2.0f, 3.0f, 5.0f, 10.0f, 20.0f, 30.0f, 60.0f, 120.0f, 300.0f, 600.0f};
    private final AnimationView view;
    private final Actions actions;
    private final CanvasWidget ruler = new CanvasWidget();
    private final CanvasWidget rows = new CanvasWidget();
    private final VBox root = new VBox();
    private List<Row> shown = List.of();
    private float span = 1.0f;
    private float duration;
    private KeyRef selected;
    private boolean scrubbing;
    private KeyRef dragged;
    private float draggedTo;
    AnimationTimeline(AnimationView view, Actions actions) {
        this.view = view;
        this.actions = actions;
        ruler.id("timeline.ruler");
        ruler.layout(style -> style.widthPercent(100.0f).height(RULER).flexShrink(0.0f));
        ruler.onDraw(draw -> drawRuler(EditorStyles.scope(draw, ruler)));
        rows.id("timeline.rows");
        rows.onDraw(draw -> drawRows(EditorStyles.scope(draw, rows)));
        listen(ruler);
        listen(rows);
        ScrollView scroll = new ScrollView(rows);
        EditorStyles.styleScroll(scroll);
        scroll.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f));
        root.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f));
        root.addChild(ruler);
        root.addChild(scroll);
        root.applyQueuedMutations();
    }

    /**
     * Место указателя в раскладке: прокрутка сдвигает холст, не меняя его границ.
     */
    private static float x(CanvasWidget canvas, PointerEvent event) {
        return canvas.layoutBounds().x() + event.localX();
    }

    private static void diamond(DrawScope draw, float x, float y, float size, ColorView color) {
        // Значок рисуется в квадрате 16×16 с полудиагональю 5.4.
        float box = size * 16.0f / 5.4f;
        EditorIcons.KEY_SET.draw(draw, x - box * 0.5f, y - box * 0.5f, box, color);
    }

    private static void text(DrawScope draw, String text, float x, float y, float height, float width, ColorView color) {
        RichText rich = RichText.plain(text);
        float own = TextEngine.measureTextHeight(draw.context(), rich);
        draw.pushTextClip(x, y, width, height);
        try {
            TextEngine.drawInline(draw, rich, x, y + Math.max(0.0f, height - own) * 0.5f,
                    TextEngine.measureLineWidth(draw.context(), rich), own, Paint.fill(color));
        } finally {
            draw.popClip();
        }
    }

    /**
     * @return виджет шкалы
     */
    Widget widget() {
        return root;
    }

    /**
     * Показывает анимацию.
     *
     * @param animation анимация
     */
    void show(AnimationDefinition animation) {
        List<Row> next = new ArrayList<>();
        LinkedHashSet<String> targets = new LinkedHashSet<>();
        for (AnimationDefinition.Track track : animation.tracks()) targets.add(track.target());
        for (String target : targets) {
            next.add(new Row(target, null, null));
            for (AnimationDefinition.Track track : animation.tracks()) {
                if (track.target().equals(target)) next.add(new Row(target, track.property(), track));
            }
        }
        shown = next;
        duration = animation.duration();
        if (selected != null && shown.stream().noneMatch(row -> selected.on(row) && row.track.key(selected.time).isPresent())) {
            selected = null;
        }
        fit();
        float height = Math.max(1, shown.size()) * ROW;
        rows.layout(style -> style.widthPercent(100.0f).height(height).flexShrink(0.0f));
        redraw();
    }

    /**
     * Пока указатель держит ключ или бегунок, масштаб не меняется: иначе цель убегала бы из-под указателя.
     */
    private void fit() {
        if (scrubbing || dragged != null) return;
        float needed = Math.max(duration * 1.1f, view.time());
        span = SPANS[SPANS.length - 1];
        for (float candidate : SPANS) {
            if (candidate >= needed) {
                span = candidate;
                break;
            }
        }
        while (span < needed) span *= 2.0f;
    }

    /**
     * @return выбранный ключ или {@code null}
     */
    KeyRef selected() {
        return selected;
    }

    /**
     * @param key ключ, который теперь выбран, или {@code null}
     */
    void selected(KeyRef key) {
        selected = key;
        redraw();
    }

    /**
     * Перерисовывает шкалу: сдвинулся бегунок или включилась запись.
     */
    void redraw() {
        fit();
        ruler.redraw();
        rows.redraw();
    }

    // ------------------------------------------------------------------ указатель

    private void listen(CanvasWidget canvas) {
        // С фокусом на шкале Delete убирает ключ, а не выбранный виджет.
        canvas.focusable(true);
        canvas.on(KeyPressedEvent.TYPE, event -> {
            if (event.keyCode() != KeyCodes.DELETE && event.keyCode() != KeyCodes.BACKSPACE) return;
            actions.delete();
            event.cancel();
        });
        canvas.on(PointerPressedEvent.TYPE, event -> {
            if (event.button() == PointerButton.SECONDARY) {
                if (canvas == rows) menu(event);
                event.cancel();
                return;
            }
            if (event.button() != PointerButton.PRIMARY) return;
            press(canvas, event);
            if ((scrubbing || dragged != null) && canvas.uiContext() != null) {
                canvas.uiContext().capturePointer(event.pointerId(), canvas);
            }
            event.cancel();
        });
        canvas.on(PointerMovedEvent.TYPE, event -> drag(x(canvas, event)));
        canvas.on(PointerReleasedEvent.TYPE, event -> {
            if (canvas.uiContext() != null) canvas.uiContext().releasePointer(event.pointerId(), canvas);
            release();
        });
    }

    private void press(CanvasWidget canvas, PointerEvent event) {
        float x = x(canvas, event);
        Row row = canvas == rows ? rowAt(event.localY()) : null;
        if (row != null) {
            KeyRef key = keyAt(row, x);
            if (key != null) {
                actions.select(key);
                dragged = key;
                draggedTo = key.time;
                return;
            }
            if (x < left() - PAD) {
                actions.row(row.target, row.property);
                return;
            }
        }
        if (x < left() - PAD) return;
        scrubbing = true;
        actions.scrubbing(true);
        actions.seek(timeAt(x));
    }

    private void drag(float x) {
        if (scrubbing) {
            actions.seek(timeAt(x));
        } else if (dragged != null) {
            // Дрожание руки при щелчке ключ не двигает.
            if (draggedTo == dragged.time && Math.abs(x - x(dragged.time)) < 3.0f) return;
            draggedTo = timeAt(x);
            rows.redraw();
        }
    }

    private void release() {
        KeyRef key = dragged;
        float to = draggedTo;
        boolean scrubbed = scrubbing;
        dragged = null;
        scrubbing = false;
        if (scrubbed) actions.scrubbing(false);
        if (key != null && to != key.time) actions.move(key, to);
        redraw();
    }

    private void menu(PointerPressedEvent event) {
        Row row = rowAt(event.localY());
        float x = x(rows, event);
        if (row == null) return;
        actions.menu(row.target, row.property, keyAt(row, x), timeAt(x), event.rootX(), event.rootY());
    }

    private Row rowAt(float y) {
        int index = (int) Math.floor(y / ROW);
        return index < 0 || index >= shown.size() ? null : shown.get(index);
    }

    private KeyRef keyAt(Row row, float x) {
        if (row.track == null) return null;
        KeyRef nearest = null;
        float best = KEY_REACH;
        for (AnimationDefinition.Key key : row.track.keys()) {
            float distance = Math.abs(x(key.time()) - x);
            if (distance > best) continue;
            best = distance;
            nearest = new KeyRef(row.target, row.property, key.time());
        }
        return nearest;
    }

    private float left() {
        return ruler.layoutBounds().x() + LABELS + PAD;
    }

    // ------------------------------------------------------------------ геометрия

    private float scale() {
        return Math.max(1.0f, ruler.layoutBounds().width() - LABELS - PAD * 3.0f) / span;
    }

    /**
     * @param seconds время
     * @return координата на экране
     */
    float x(float seconds) {
        return left() + seconds * scale();
    }

    private float timeAt(float x) {
        float seconds = Math.max(0.0f, Math.min(span, (x - left()) / scale()));
        return AnimationEdits.round(Math.round(seconds / SNAP) * SNAP);
    }

    private void drawRuler(DrawScope draw) {
        RectView b = ruler.layoutBounds();
        draw.rectFilled(b.x(), b.y(), b.width(), b.height(), EditorStyles.BG_HEADER);
        float end = x(duration);
        if (duration > 0.0f)
            draw.rectFilled(left(), b.y() + b.height() - 2.0f, end - left(), 2.0f, EditorStyles.TAB_ACCENT);
        float step = step();
        for (int i = 0; i * step <= span + 0.001f; i++) {
            float at = x(i * step);
            draw.rectFilled(at, b.y() + b.height() - 6.0f, 1.0f, 6.0f, EditorStyles.TEXT_MUTED);
            text(draw, AnimationEdits.number(i * step), at + 3.0f, b.y(), b.height() - 2.0f, 40.0f, EditorStyles.TEXT_LABEL);
            for (int part = 1; part < 5 && (i + part / 5.0f) * step <= span; part++) {
                draw.rectFilled(x((i + part / 5.0f) * step), b.y() + b.height() - 3.0f, 1.0f, 3.0f, EditorStyles.BORDER_BUTTON);
            }
        }
        float head = x(view.time());
        ColorView color = headColor();
        draw.rectFilled(head - 4.0f, b.y() + 2.0f, 9.0f, 8.0f, color);
        EditorIcons.CHEVRON_DOWN.draw(draw, head - 5.5f, b.y() + 7.0f, 12.0f, color);
        draw.rectFilled(head, b.y() + 8.0f, 1.0f, b.height() - 8.0f, color);
    }

    // ------------------------------------------------------------------ рисование

    /**
     * Подписи линейки не должны слипаться.
     */
    private float step() {
        for (float candidate : new float[]{0.1f, 0.2f, 0.25f, 0.5f, 1.0f, 2.0f, 5.0f, 10.0f, 30.0f, 60.0f, 120.0f}) {
            if (candidate * scale() >= 44.0f) return candidate;
        }
        return 300.0f;
    }

    private void drawRows(DrawScope draw) {
        RectView b = rows.layoutBounds();
        for (int i = 0; i < shown.size(); i++) {
            Row row = shown.get(i);
            float y = b.y() + i * ROW;
            boolean head = row.property == null;
            if (head) draw.rectFilled(b.x(), y, b.width(), ROW, EditorStyles.BG_PANEL);
            boolean chosen = selected != null && selected.on(row);
            if (chosen) draw.rectFilled(b.x(), y, LABELS, ROW, EditorStyles.ACCENT_SOFT);
            float labelX = b.x() + (head ? 8.0f : 20.0f);
            text(draw, head ? row.target : row.property, labelX, y, ROW, b.x() + LABELS - labelX - 4.0f,
                    head ? EditorStyles.TEXT_BOLD : EditorStyles.TEXT_PRIMARY);
            draw.rectFilled(b.x(), y + ROW - 1.0f, b.width(), 1.0f, EditorStyles.BORDER_SUBTLE);
            if (row.track != null) drawTrack(draw, row, y + ROW * 0.5f);
        }
        draw.rectFilled(b.x() + LABELS, b.y(), 1.0f, b.height(), EditorStyles.BORDER_SUBTLE);
        draw.rectFilled(x(view.time()), b.y(), 1.0f, b.height(), headColor());
    }

    private void drawTrack(DrawScope draw, Row row, float y) {
        List<AnimationDefinition.Key> keys = row.track.keys();
        if (keys.isEmpty()) return;
        for (int i = 1; i < keys.size(); i++) {
            float from = x(timeOf(row, keys.get(i - 1)));
            float to = x(timeOf(row, keys.get(i)));
            // Скачок держит прежнее значение до самого ключа: полоса между ключами у него тусклая.
            draw.rectFilled(Math.min(from, to), y - 1.0f, Math.abs(to - from), 2.0f,
                    Curves.step(keys.get(i).easing()) ? EditorStyles.BORDER_BUTTON : EditorStyles.TAB_ACCENT);
        }
        for (AnimationDefinition.Key key : keys) {
            boolean chosen = Objects.equals(selected, new KeyRef(row.target, row.property, key.time()));
            float x = x(timeOf(row, key)) + 0.5f;
            float outer = KEY_SIZE + (chosen ? 2.5f : 1.0f);
            diamond(draw, x, y, outer, chosen ? EditorStyles.TEXT_BOLD : EditorStyles.BG_WORKSPACE);
            diamond(draw, x, y, KEY_SIZE, EditorStyles.WARNING_YELLOW);
        }
    }

    /**
     * Перетаскиваемый ключ рисуется там, где его отпустят.
     */
    private float timeOf(Row row, AnimationDefinition.Key key) {
        return dragged != null && dragged.on(row) && dragged.time == key.time() ? draggedTo : key.time();
    }

    private ColorView headColor() {
        return view.recording() ? EditorStyles.ERROR_RED : EditorStyles.INFO_BLUE;
    }

    /**
     * Что автор делает со шкалой.
     */
    interface Actions {
        /**
         * Бегунок взяли или отпустили.
         */
        void scrubbing(boolean value);

        /**
         * Бегунок поставили в новый момент.
         */
        void seek(float seconds);

        /**
         * Нажали на ключ.
         */
        void select(KeyRef key);

        /**
         * Ключ перетащили.
         */
        void move(KeyRef key, float to);

        /**
         * Нажали Delete: убрать выбранный ключ.
         */
        void delete();

        /**
         * Нажали на имя виджета или дорожки; {@code property} равно {@code null} у строки виджета.
         */
        void row(String target, String property);

        /**
         * Открыли меню ключа, дорожки или виджета; у строки виджета {@code property} равно {@code null}.
         */
        void menu(String target, String property, KeyRef key, float seconds, float x, float y);
    }

    /**
     * Ключ на шкале.
     *
     * @param target   имя виджета
     * @param property свойство
     * @param time     время
     */
    record KeyRef(String target, String property, float time) {
        private boolean on(Row row) {
            return target.equals(row.target) && property.equals(row.property);
        }
    }

    private record Row(String target, String property, AnimationDefinition.Track track) {
    }
}
