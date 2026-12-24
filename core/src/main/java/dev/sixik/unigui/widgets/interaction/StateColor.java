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
    private final float r, g, b, a;
    private MutableColor declared;
    private boolean resolving;
    private int revision;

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
        declare(value);
    }

    /** Локальное объявление не меняется при применении цвета из темы. */
    ColorView declared() {
        return declared;
    }

    /** Изменения локального цвета для кэшей, которые рисуют его вне владельца. */
    int revision() {
        return revision;
    }

    void declare(ColorView color) {
        revision++;
        if (color == null) {
            declared = null;
        } else {
            if (declared == null) declared = new MutableColor();
            declared.set(color);
            if (color != value) resolve(color);
        }
        owner.invalidate(InvalidationFlags.VISUAL);
    }

    void resolve(ColorView color) {
        resolve(color, color == null ? a : color.a());
    }

    void resolve(ColorView color, float alpha) {
        resolving = true;
        try {
            if (color == null && declared != null) value.set(declared);
            else if (color == null) value.set(r, g, b, a);
            else value.set(color.r(), color.g(), color.b(), alpha);
        } finally {
            resolving = false;
        }
    }
}
