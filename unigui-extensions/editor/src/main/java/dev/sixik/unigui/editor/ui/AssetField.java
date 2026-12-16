package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.dnd.DropController;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.edit.GameAssets;

import java.util.function.Consumer;

/**
 * Поле ассета: картинка, имя и стрелка списка. Щелчок открывает {@link AssetPicker}, а из Content Browser ассет можно
 * просто бросить на поле. Одно и то же поле стоит в инспекторе, у переменных и параметров и на пинах графа.
 */
final class AssetField extends Button {
    private static final float HEIGHT = 24.0f;
    private static final float ARROW = 9.0f;
    private static final float PAD = 3.0f;
    private static final WidgetRender RENDERER = WidgetRender.of(Button.class, (draw, button) -> {
        if (button instanceof AssetField field) field.paint(draw);
    });

    private final EditorContext context;
    private final GameAssets.Kind kind;
    private final String empty;
    private final Consumer<String> chosen;
    private final DropController drop;
    private String value;
    private Widget picture;
    private AssetPicker picker;

    /**
     * @param context контекст редактора
     * @param id      идентификатор поля
     * @param kind    какой ассет сюда ставится
     * @param value   поставленное имя или пустая строка
     * @param empty   подпись пустого поля
     * @param chosen  получает новое имя; пустая строка сбрасывает значение
     */
    AssetField(EditorContext context, String id, GameAssets.Kind kind, String value, String empty, Consumer<String> chosen) {
        super("");
        this.context = context;
        this.kind = kind;
        this.empty = empty;
        this.chosen = chosen;
        if (id != null) id(id);
        themeEnabled(false);
        focusRingVisible(false);
        focusable(false);
        renderer(RENDERER);
        layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f).height(HEIGHT));
        onClick(click -> open());
        drop = DropController.attach(this).accepts(Assets.PAYLOAD_TYPE)
                .accepts(payload -> Assets.dropped(payload, kind).isPresent())
                .onDragEnter(event -> invalidate(InvalidationFlags.VISUAL))
                .onDragLeave(event -> invalidate(InvalidationFlags.VISUAL))
                .onDrop(event -> Assets.dropped(event.payload(), kind).ifPresent(this::choose));
        value(value);
    }

    /**
     * @return вид ассета, который принимает поле
     */
    GameAssets.Kind kind() {
        return kind;
    }

    /**
     * @return поставленное имя или пустая строка
     */
    String value() {
        return value;
    }

    /**
     * Показывает другое имя, ничего не записывая.
     */
    void value(String next) {
        value = next == null ? "" : next;
        Widget fresh = value.isEmpty() ? Picture.icon(Assets.icon(kind), EditorStyles.TEXT_MUTED, 0.75f)
                : Assets.of(context).preview(new Assets.Ref(kind, value), HEIGHT - PAD * 2.0f);
        if (fresh instanceof WidgetBase base) base.enabled(false);
        if (picture != null) removeChild(picture);
        picture = fresh;
        addChild(picture);
        applyQueuedMutations();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    private void choose(String next) {
        if (next.equals(value)) return;
        value(next);
        chosen.accept(next);
    }

    private void open() {
        RectView b = layoutBounds();
        picker = new AssetPicker(Assets.of(context), kind, value, this::choose);
        picker.openAt(context.require(OverlayLayer.class), b.x(), b.y() + b.height() + 2.0f);
    }

    /**
     * @return открытый список или {@code null}; нужно тестам
     */
    AssetPicker picker() {
        return picker;
    }

    @Override
    public void measure(LayoutContext layout) {
        super.measure(layout);
        picture.measure(layout);
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        float size = bounds.height() - PAD * 2.0f;
        // Превью строится под обычную высоту поля; в низком поле (пин ноды) оно сжимается, а не вылезает.
        float w = picture instanceof Picture ? size : Math.min(size, Math.max(1.0f, picture.desiredSize().width()));
        float h = picture instanceof Picture ? size : Math.min(size, Math.max(1.0f, picture.desiredSize().height()));
        picture.arrange(new MutableRect(bounds.x() + PAD + (size - w) * 0.5f, bounds.y() + PAD + (size - h) * 0.5f, w, h));
    }

    private void paint(DrawScope draw) {
        RectView b = layoutBounds();
        if (b.width() <= 0.0f || b.height() <= 0.0f) return;
        boolean dropping = drop.hovering();
        draw.roundedRectFilled(b.x(), b.y(), b.width(), b.height(), EditorStyles.RADIUS,
                dropping ? EditorStyles.ACCENT_SOFT : hovered() ? EditorStyles.BG_BUTTON_HOVER : EditorStyles.BG_INPUT);
        draw.roundedRectStroke(b.x(), b.y(), b.width(), b.height(), EditorStyles.RADIUS,
                dropping ? EditorStyles.TAB_ACCENT : EditorStyles.BORDER_INPUT, 1.0f);
        EditorIcons.CHEVRON_DOWN.draw(draw, b.x() + b.width() - ARROW - 4.0f, b.y() + (b.height() - ARROW) * 0.5f, ARROW,
                EditorStyles.TEXT_LABEL);
        RichText name = RichText.plain(value.isEmpty() ? empty : new Assets.Ref(kind, value).title());
        float left = b.x() + b.height() + 3.0f;
        float height = TextEngine.measureTextHeight(draw.context(), name);
        draw.pushTextClip(left, b.y(), Math.max(0.0f, b.x() + b.width() - ARROW - 7.0f - left), b.height());
        try {
            TextEngine.drawInline(draw, name, left, b.y() + Math.max(0.0f, b.height() - height) * 0.5f,
                    TextEngine.measureLineWidth(draw.context(), name), height,
                    Paint.fill(value.isEmpty() ? EditorStyles.TEXT_MUTED : EditorStyles.TEXT_PRIMARY));
        } finally {
            draw.popClip();
        }
    }
}
