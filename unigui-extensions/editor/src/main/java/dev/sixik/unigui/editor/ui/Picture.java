package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.widgets.containers.Box;

/**
 * Нарисованная картинка ячейки или поля: занимает ровно отведённый ей квадрат.
 */
abstract class Picture extends Box {
    Picture() {
        themeEnabled(false);
        boxVisualEnabled(false);
    }

    /**
     * @param icon  значок
     * @param color цвет
     * @param share какую часть квадрата занимает значок
     * @return картинка со значком
     */
    static Picture icon(UiIcon icon, ColorView color, float share) {
        return new Picture() {
            @Override
            void paint(DrawScope draw, RectView b) {
                float size = Math.min(b.width(), b.height()) * share;
                icon.draw(draw, b.x() + (b.width() - size) * 0.5f, b.y() + (b.height() - size) * 0.5f, size, color);
            }
        };
    }

    abstract void paint(DrawScope draw, RectView bounds);

    @Override
    protected void renderContent(RenderContext context) {
        RectView b = layoutBounds();
        if (b.width() > 0.0f && b.height() > 0.0f) paint(new DrawScope(context, transform(), b), b);
    }
}
