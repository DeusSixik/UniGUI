package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.interaction.Button;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Путь показанной папки в Content Browser: значок папки, части пути через шеврон, текущая папка ярче остальных. Части,
 * которым не хватило места, прячутся с начала за «…»: текущая папка видна всегда, а под соседние поля путь не заходит.
 *
 * <p>Части получают идентификаторы {@code content.path.<папка>}, «…» — {@code content.path.more}.</p>
 */
final class PathBar extends Box {
    static final float HEIGHT = 20.0f;
    private static final float PAD = 4.0f;
    private static final float ICON = 12.0f;
    private static final float CHEVRON = 9.0f;
    private static final float GAP = 0.0f;
    private static final MutableColor HOVER = MutableColor.rgba255(255, 255, 255, 18);

    /**
     * Цвет значка: цвет показанной папки.
     */
    private final MutableColor tint = MutableColor.rgba255(0, 0, 0, 255);
    private final Widget icon = Picture.icon(EditorIcons.FOLDER, tint, 1.0f);
    private final Segment more = new Segment("…", false);
    private final List<Segment> segments = new ArrayList<>();
    private final List<Widget> chevrons = new ArrayList<>();
    private List<String> keys = List.of();
    private Consumer<String> open = key -> {
    };
    /**
     * Первая часть пути, которая поместилась; до неё всё спрятано за «…».
     */
    private int firstShown;

    PathBar() {
        background(EditorStyles.BG_INPUT);
        border(EditorStyles.BORDER_INPUT);
        radius(EditorStyles.RADIUS);
        layout(style -> style.height(HEIGHT).minWidth(0.0f)
                .overflow(dev.sixik.unigui.api.layout.Overflow.HIDDEN));
        if (icon instanceof dev.sixik.unigui.impl.widget.WidgetBase base) base.enabled(false);
        more.id("content.path.more");
        more.onClick(click -> {
            // «…» ведёт в ближайшую спрятанную папку.
            int first = firstShown;
            if (first > 0) open.accept(keys.get(first - 1));
        });
        addChild(icon);
        addChild(more);
        applyQueuedMutations();
    }

    private static float widthOf(Widget widget) {
        return widget.desiredSize().width();
    }

    private static float placeChevron(Widget chevron, float x, float y, float h) {
        chevron.arrange(new MutableRect(x, y + (h - CHEVRON) * 0.5f, CHEVRON, CHEVRON));
        return x + CHEVRON + GAP;
    }

    /**
     * Спрятанная часть уходит за край: её обрезает сам путь.
     */
    private static void hide(Widget widget) {
        widget.arrange(new MutableRect(-100000.0f, -100000.0f, 0.0f, 0.0f));
    }

    /**
     * @param path  папки от корня до показанной
     * @param title подпись папки
     * @param open  переход в папку по щелчку
     * @param color цвет значка
     */
    void show(List<String> path, Function<String, String> title, Consumer<String> open, ColorView color) {
        tint.set(color);
        this.keys = List.copyOf(path);
        this.open = open;
        for (Segment segment : segments) removeChild(segment);
        for (Widget chevron : chevrons) removeChild(chevron);
        segments.clear();
        chevrons.clear();
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            Segment segment = new Segment(title.apply(key), i == keys.size() - 1);
            segment.id("content.path." + key);
            segment.onClick(click -> open.accept(key));
            segments.add(segment);
            addChild(segment);
            if (i > 0) {
                Widget chevron = Picture.icon(EditorIcons.CHEVRON_RIGHT, EditorStyles.TEXT_MUTED, 1.0f);
                if (chevron instanceof dev.sixik.unigui.impl.widget.WidgetBase base) base.enabled(false);
                chevrons.add(chevron);
                addChild(chevron);
            }
        }
        applyQueuedMutations();
    }

    /**
     * @return части пути, которые сейчас видны; нужно тестам
     */
    List<String> shown() {
        return keys.subList(Math.min(firstShown, keys.size()), keys.size());
    }

    @Override
    public void measure(LayoutContext context) {
        super.measure(context);
        LayoutContext free = new LayoutContext(Float.POSITIVE_INFINITY, HEIGHT);
        for (Widget child : children()) child.measure(free);
        // Ширину задаёт место в строке: путь не растягивает панель, а прячет лишнее.
        setDesiredSize(resolveDesiredSize(context, 0.0f, HEIGHT));
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        float x = bounds.x() + PAD;
        float y = bounds.y();
        float h = bounds.height();
        float right = bounds.x() + bounds.width() - PAD;
        icon.arrange(new MutableRect(x, y + (h - ICON) * 0.5f, ICON, ICON));
        x += ICON + 3.0f;

        // С конца: текущая папка видна всегда, перед ней столько папок, сколько влезает.
        float room = right - x;
        float used = width(segments.size() - 1);
        int first = segments.size() - 1;
        while (first > 0) {
            float next = used + width(first - 1) + CHEVRON + GAP * 2.0f;
            boolean hidesSome = first - 1 > 0;
            float moreWidth = hidesSome ? widthOf(more) + CHEVRON + GAP * 2.0f : 0.0f;
            if (next + moreWidth > room) break;
            used = next;
            first--;
        }
        firstShown = Math.max(0, first);
        hide(more);
        for (Widget chevron : chevrons) hide(chevron);
        if (firstShown > 0) {
            x = place(more, x, y, h);
            x = placeChevron(chevrons.get(firstShown - 1), x, y, h);
        }
        for (int i = 0; i < segments.size(); i++) {
            Segment segment = segments.get(i);
            if (i < firstShown) {
                hide(segment);
                continue;
            }
            if (i > firstShown) x = placeChevron(chevrons.get(i - 1), x, y, h);
            float w = Math.min(widthOf(segment), Math.max(0.0f, right - x));
            segment.arrange(new MutableRect(x, y + 2.0f, w, h - 4.0f));
            x += w + GAP;
        }
    }

    private float width(int index) {
        return index < 0 ? 0.0f : widthOf(segments.get(index));
    }

    private float place(Segment segment, float x, float y, float h) {
        float w = widthOf(segment);
        segment.arrange(new MutableRect(x, y + 2.0f, w, h - 4.0f));
        return x + w + GAP;
    }

    /**
     * Часть пути: подпись без рамки, под указателем подсвечивается.
     */
    private static final class Segment extends Button {
        private static final WidgetRender RENDERER = WidgetRender.of(Button.class, (draw, button) -> {
            if (button instanceof Segment segment) segment.paint(draw);
        });
        private final boolean current;
        /**
         * Шрифт backend'а: раскладка его не знает, часть пути запоминает его при отрисовке и меряется заново.
         */
        private dev.sixik.unigui.api.text.FontFace face;

        Segment(String text, boolean current) {
            super(text);
            this.current = current;
            themeEnabled(false);
            focusRingVisible(false);
            focusable(false);
            renderer(RENDERER);
            textPaddingX(4.0f);
            layout(style -> style.height(HEIGHT - 4.0f).flexShrink(0.0f));
        }

        @Override
        public void measure(LayoutContext context) {
            // Ширина по подписи: у кнопки по умолчанию есть наименьшая ширина, и части стояли бы неровно.
            float width = TextEngine.measureLineWidth(RichText.plain(text()), face) + 6.0f;
            setDesiredSize(new dev.sixik.unigui.api.layout.LayoutSize(width, HEIGHT - 4.0f));
        }

        private void paint(DrawScope draw) {
            var backend = draw.context().backend();
            var now = backend == null ? null : backend.defaultTextFace();
            if (now != face) {
                face = now;
                invalidate(dev.sixik.unigui.api.core.InvalidationFlags.LAYOUT);
            }
            RectView b = layoutBounds();
            if (b.width() <= 0.0f || b.height() <= 0.0f) return;
            if (hovered()) draw.roundedRectFilled(b.x(), b.y(), b.width(), b.height(), 3.0f, HOVER);
            ColorView color = current || hovered() ? EditorStyles.TEXT_BOLD : EditorStyles.TEXT_LABEL;
            RichText rich = RichText.plain(text());
            float textWidth = TextEngine.measureLineWidth(draw.context(), rich);
            float textHeight = TextEngine.measureTextHeight(draw.context(), rich);
            draw.pushTextClip(b.x(), b.y(), b.width(), b.height());
            try {
                TextEngine.drawInline(draw, rich, b.x() + 3.0f, b.y() + Math.max(0.0f, b.height() - textHeight) * 0.5f,
                        textWidth, textHeight, Paint.fill(color));
            } finally {
                draw.popClip();
            }
        }
    }
}
