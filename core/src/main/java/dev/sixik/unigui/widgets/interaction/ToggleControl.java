package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.event.CheckedChangedEvent;
import dev.sixik.unigui.api.event.EventListener;
import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.utils.reactive.BooleanSignal;
import dev.sixik.unigui.api.utils.reactive.SignalSubscription;
import dev.sixik.unigui.api.widget.Widget;

/** Двоичное представление состояния переключателя для привязок и разметки. */
public interface ToggleControl extends Widget {
    boolean checked();
    ToggleControl checked(boolean checked);
    ToggleControl silentChecked(boolean checked);
    MutableColor checkedBackground();
    MutableColor uncheckedBackground();

    default EventSubscription onCheckedChanged(EventListener<? super CheckedChangedEvent> listener) {
        return on(CheckedChangedEvent.TYPE, listener);
    }

    default SignalSubscription bindChecked(BooleanSignal signal) {
        SignalSubscription source = signal.subscribe(this::checked);
        EventSubscription target = onCheckedChanged(event -> signal.set(event.newValue()));
        return () -> {
            target.close();
            source.close();
        };
    }
}
