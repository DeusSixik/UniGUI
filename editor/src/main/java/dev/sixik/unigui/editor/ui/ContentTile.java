package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.Alignment;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.api.text.TextOverflowMode;
import dev.sixik.unigui.widgets.interaction.Button;

import java.util.function.BooleanSupplier;

/**
 * Ячейка обозревателя: в сетке большая картинка с подписью под ней, в списке строка со значком слева. Подпись, которая не
 * поместилась, кончается многоточием, а целиком её показывает подсказка.
 */
final class ContentTile extends Button {
    /** Высота подписи под картинкой. */
    static final float LABEL = 16.0f;
    /** Отступ картинки от края ячейки. */
    static final float INSET = 5.0f;
    /** Сторона картинки в списке. */
    static final float LIST_ICON = 14.0f;

    /** Список ячеек свой выбор не рисует: выбранной себя показывает ячейка. */
    static final WidgetRender NO_SELECTION = WidgetRender.of(VirtualListView.class, (draw, list) -> { });

    private static final WidgetRender RENDERER = WidgetRender.of(Button.class, (draw, button) -> {
        if (button instanceof ContentTile tile) tile.paint(draw);
    });

    private final Widget picture;
    private final Widget caption;
    private final boolean list;
    private final BooleanSupplier selected;

    /**
     * @param text     полная подпись
     * @param picture  картинка
     * @param caption  подпись или поле переименования вместо неё; {@code null} — обычная подпись
     * @param list     вид строкой
     * @param selected выбрана ли ячейка сейчас
     */
    ContentTile(String text, Widget picture, Widget caption, boolean list, BooleanSupplier selected) {
        super(text);
        this.picture = picture;
        this.caption = caption == null ? label(text, list) : caption;
        this.list = list;
        this.selected = selected;
        themeEnabled(false);
        focusRingVisible(false);
        focusable(false);
        renderer(RENDERER);
        layout(style -> style.sizePercent(100.0f, 100.0f));
        // Щелчок по картинке — щелчок по ячейке: выключенный виджет указатель не ловит.
        if (picture instanceof WidgetBase base) base.enabled(false);
        addChild(picture);
        addChild(this.caption);
        applyQueuedMutations();
    }

    private static Label label(String text, boolean list) {
        Label label = new Label(text);
        label.wrap(false);
        label.overflowMode(TextOverflowMode.ELLIPSIS);
        label.textAlignment(list ? Alignment.START : Alignment.CENTER);
        label.color(EditorStyles.TEXT_PRIMARY);
        label.enabled(false);
        return label;
    }

    /** @return {@code true}, если подпись не поместилась */
    boolean shortened() {
        return caption instanceof Label label && label.isTextTruncated();
    }

    @Override
    public void measure(LayoutContext context) {
        super.measure(context);
        picture.measure(context);
        caption.measure(context);
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        float x = bounds.x();
        float y = bounds.y();
        float w = bounds.width();
        float h = bounds.height();
        if (list) {
            place(x + 6.0f, y + (h - LIST_ICON) * 0.5f, LIST_ICON);
            float left = LIST_ICON + 12.0f;
            caption.arrange(new MutableRect(x + left, y, Math.max(0.0f, w - left - 4.0f), h));
            return;
        }
        float size = Math.max(0.0f, Math.min(w - INSET * 2.0f, h - LABEL - INSET * 2.0f));
        place(x + (w - size) * 0.5f, y + INSET, size);
        caption.arrange(new MutableRect(x + 2.0f, y + h - LABEL - 2.0f, Math.max(0.0f, w - 4.0f), LABEL));
    }

    /** Виджет игры рисует предмет внутри своих полей, поэтому занимает свой размер вокруг середины квадрата. */
    private void place(float x, float y, float size) {
        if (picture instanceof Picture) {
            picture.arrange(new MutableRect(x, y, size, size));
            return;
        }
        float w = Math.max(size, picture.desiredSize().width());
        float h = Math.max(size, picture.desiredSize().height());
        picture.arrange(new MutableRect(x + (size - w) * 0.5f, y + (size - h) * 0.5f, w, h));
    }

    private void paint(DrawScope draw) {
        RectView b = layoutBounds();
        boolean on = selected.getAsBoolean();
        if (on || hovered()) {
            draw.roundedRectFilled(b.x(), b.y(), b.width(), b.height(), list ? 0.0f : EditorStyles.RADIUS,
                    on ? EditorStyles.SELECTION_BLUE : EditorStyles.BG_HEADER);
        }
    }
}
