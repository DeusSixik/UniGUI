package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Popup;

/**
 * Всплывающее окно у места в тексте: держит невидимый якорь и само подключается к слою поверх интерфейса.
 */
final class CodePopup {
    static final float ROW_HEIGHT = 14.0f;
    static final float PADDING = 5.0f;

    private final Anchor anchor = new Anchor();
    private final Popup popup = new Popup();
    private OverlayLayer layer;

    CodePopup(Widget content) {
        popup.anchor(anchor).content(content).padding(EdgeInsets.all(2.0f)).offset(0.0f, 2.0f).closeOnOutsideClick(true);
    }

    /**
     * Рисует строку по центру высоты и обрезает её по ширине.
     */
    static void text(DrawScope draw, RichText text, float x, float y, float width, float height, ColorView color) {
        if (width <= 0.0f || text.isEmpty()) return;
        float own = TextEngine.measureTextHeight(draw.context(), text);
        draw.pushTextClip(x, y, width, height);
        try {
            TextEngine.drawInline(draw, text, x, y + Math.max(0.0f, height - own) * 0.5f,
                    TextEngine.measureLineWidth(draw.context(), text), own, Paint.fill(color));
        } finally {
            draw.popClip();
        }
    }

    Popup popup() {
        return popup;
    }

    boolean opened() {
        return layer != null && popup.opened();
    }

    /**
     * Ставит якорь: окно встанет под ним, а если места нет — над ним.
     */
    void anchor(float x, float y, float width, float height) {
        anchor.update(x, y, width, height);
        popup.invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    /**
     * Открывает окно в слое.
     *
     * @param target слой; {@code null} означает, что показать окно негде
     */
    void open(OverlayLayer target) {
        if (layer != target) {
            detach();
            layer = target;
            if (target != null) target.addOverlay(popup);
        }
        popup.open(target != null);
    }

    void close() {
        popup.close();
        detach();
    }

    private void detach() {
        if (layer == null) return;
        OverlayLayer previous = layer;
        layer = null;
        previous.removeOverlay(popup);
    }

    private static final class Anchor extends WidgetBase {
        private float width = 1.0f;
        private float height = 1.0f;

        private void update(float x, float y, float nextWidth, float nextHeight) {
            width = Math.max(1.0f, nextWidth);
            height = Math.max(1.0f, nextHeight);
            mutableLayoutBounds().set(x, y, width, height);
            setDesiredSize(width, height);
        }

        @Override
        public void measure(LayoutContext context) {
            setDesiredSize(width, height);
        }

        @Override
        public void arrange(RectView bounds) {
            mutableLayoutBounds().set(bounds);
        }
    }
}
