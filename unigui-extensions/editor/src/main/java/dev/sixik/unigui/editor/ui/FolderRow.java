package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.interaction.Button;

import java.util.function.BooleanSupplier;

/**
 * Строка дерева папок: отступ по вложенности, стрелка, залитая папка и имя; выбранная залита на всю ширину.
 */
final class FolderRow extends Button {
    private static final float HEIGHT = 16.0f;
    private static final float INDENT = 11.0f;
    private static final float ARROW = 9.0f;
    private static final float ICON = 12.0f;

    private static final WidgetRender RENDERER = WidgetRender.of(Button.class, (draw, button) -> {
        if (button instanceof FolderRow row) row.paint(draw);
    });

    private final int depth;
    private final BooleanSupplier selected;
    private final Button toggle;
    private final ColorView tint;
    /**
     * Шрифт, которым рисует backend: раскладка его не знает, поэтому строка запоминает его при отрисовке.
     */
    private dev.sixik.unigui.api.text.FontFace face;

    /**
     * @param key      ключ папки
     * @param depth    вложенность
     * @param open     раскрыта ли папка; {@code null}, если раскрывать нечего
     * @param selected показана ли папка справа
     * @param tint     цвет значка папки
     */
    FolderRow(String key, int depth, Boolean open, BooleanSupplier selected, ColorView tint) {
        super(ContentTree.title(key));
        this.tint = tint;
        this.depth = depth;
        this.selected = selected;
        flat(this);
        renderer(RENDERER);
        // Ширину строка меряет сама: длинное имя глубокой папки расширяет дерево, и его можно прокрутить вбок.
        layout(style -> style.height(HEIGHT).flexShrink(0.0f));
        toggle = open == null ? null : new Button("");
        if (toggle == null) return;
        flat(toggle);
        UiIcon arrow = open ? EditorIcons.CHEVRON_DOWN : EditorIcons.CHEVRON_RIGHT;
        toggle.renderer(WidgetRender.of(Button.class, (draw, button) -> {
            RectView b = button.layoutBounds();
            arrow.draw(draw, b.x() + (b.width() - ARROW) * 0.5f, b.y() + (b.height() - ARROW) * 0.5f, ARROW,
                    button.hovered() ? EditorStyles.TEXT_BOLD : EditorStyles.TEXT_LABEL);
        }));
        addChild(toggle);
        applyQueuedMutations();
    }

    private static void flat(Button button) {
        button.themeEnabled(false);
        button.focusRingVisible(false);
        button.focusable(false);
    }

    /**
     * @return стрелка или {@code null}, если вложенных папок нет
     */
    Button toggle() {
        return toggle;
    }

    @Override
    public void measure(LayoutContext context) {
        super.measure(context);
        if (toggle != null) toggle.measure(context);
        setDesiredSize(new dev.sixik.unigui.api.layout.LayoutSize(width(), HEIGHT));
    }

    /**
     * @return ширина отступа, стрелки, значка и имени
     */
    float width() {
        return 2.0f + depth * INDENT + ARROW + 4.0f + ICON + 4.0f
                + TextEngine.measureLineWidth(RichText.plain(text()), face) + 8.0f;
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        if (toggle != null)
            toggle.arrange(new MutableRect(bounds.x() + 2.0f + depth * INDENT, bounds.y(), ARROW + 3.0f, bounds.height()));
    }

    private void paint(DrawScope draw) {
        syncFace(draw);
        RectView b = layoutBounds();
        boolean on = selected.getAsBoolean();
        if (on || hovered()) {
            draw.rectFilled(b.x(), b.y(), b.width(), b.height(), on ? EditorStyles.SELECTION_BLUE : EditorStyles.BG_HEADER);
        }
        float x = b.x() + 2.0f + depth * INDENT + ARROW + 4.0f;
        EditorIcons.FOLDER.draw(draw, x, b.y() + (b.height() - ICON) * 0.5f, ICON, tint);
        RichText name = RichText.plain(text());
        float left = x + ICON + 4.0f;
        float height = TextEngine.measureTextHeight(draw.context(), name);
        draw.pushTextClip(left, b.y(), Math.max(0.0f, b.x() + b.width() - left), b.height());
        try {
            TextEngine.drawInline(draw, name, left, b.y() + Math.max(0.0f, b.height() - height) * 0.5f,
                    TextEngine.measureLineWidth(draw.context(), name), height,
                    Paint.fill(on ? EditorStyles.TEXT_BOLD : EditorStyles.TEXT_PRIMARY));
        } finally {
            draw.popClip();
        }
    }

    /**
     * Первый замер идёт по приблизительной ширине символа; узнав шрифт, строка меряется заново.
     */
    private void syncFace(DrawScope draw) {
        var backend = draw.context().backend();
        var now = backend == null ? null : backend.defaultTextFace();
        if (now == face) return;
        face = now;
        invalidate(dev.sixik.unigui.api.core.InvalidationFlags.LAYOUT);
    }
}
