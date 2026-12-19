package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.WidgetState;

/** Цвета одной части контрола. Тема действует до первой явной смены цвета. */
final class ToggleColors {
    final MutableColor on;
    final MutableColor off;
    private boolean onChanged;
    private boolean offChanged;

    ToggleColors(MutableColor on, MutableColor off, Runnable invalidate) {
        this.on = on;
        this.off = off;
        on.onChanged(() -> {
            onChanged = true;
            invalidate.run();
        });
        off.onChanged(() -> {
            offChanged = true;
            invalidate.run();
        });
    }

    <S> S override(StyleKey<S> key, WidgetState state) {
        if (state.contains(WidgetState.CHECKED) && onChanged) return key.type().cast(on);
        if (!state.contains(WidgetState.CHECKED) && offChanged) return key.type().cast(off);
        return null;
    }
}
