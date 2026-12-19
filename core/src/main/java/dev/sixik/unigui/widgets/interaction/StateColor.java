package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.impl.widget.WidgetBase;

/**
 * Сохраняет исходный цвет отдельно от результата каскада. Внешний код может
 * читать и менять один и тот же MutableColor на протяжении жизни контрола.
 */
final class StateColor implements Runnable {
    final MutableColor value;
    private final WidgetBase owner;
    private float r, g, b, a;
    private boolean resolving;

    StateColor(WidgetBase owner, float r, float g, float b, float a) {
        this.owner = owner;
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
        value = new MutableColor(r, g, b, a).onChanged(this);
    }

    @Override
    public void run() {
        if (resolving) return;
        r = value.r();
        g = value.g();
        b = value.b();
        a = value.a();
        owner.invalidate(InvalidationFlags.VISUAL);
    }

    void resolve(ColorView color) {
        resolve(color, color == null ? a : color.a());
    }

    void resolve(ColorView color, float alpha) {
        resolving = true;
        try {
            if (color == null) value.set(r, g, b, a);
            else value.set(color.r(), color.g(), color.b(), alpha);
        } finally {
            resolving = false;
        }
    }
}
