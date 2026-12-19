package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.utils.reactive.BooleanSignal;
import dev.sixik.unigui.api.widget.CheckboxState;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.interaction.*;
import dev.sixik.unigui.xaml.Xaml;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ButtonBehaviorTest {
    @Test
    void indicatorsShareActivationWithoutPushButtonPresentation() {
        for (ButtonBase<?> control : List.of(new Checkbox(), new ToggleSwitch(), new RadioButton())) {
            assertFalse(Button.class.isInstance(control));
            for (var method : control.getClass().getMethods()) {
                assertFalse(List.of("chevronVisible", "chevronUp", "textAlignment").contains(method.getName()));
            }
            var ui = new DefaultUIContext();
            control.setUiContextInternal(ui);
            control.arrange(new MutableRect(0, 0, 120, 36));
            int[] clicks = {0};
            control.onClick(event -> clicks[0]++);
            control.handle(new PointerPressedEvent(control, 5, 5, 5, 5, 1, PointerButton.PRIMARY));
            control.handle(new PointerPressedEvent(control, 5, 5, 5, 5, 2, PointerButton.PRIMARY));
            control.handle(new PointerReleasedEvent(control, 5, 5, 5, 5, 2, PointerButton.PRIMARY));
            assertTrue(control.pressed());
            assertSame(control, ui.capturedPointer(1));
            control.enabled(false);
            assertNull(ui.capturedPointer(1));
            assertFalse(control.pressed());
            assertEquals(0, clicks[0]);
            control.enabled(true);
            ui.focusManager().requestFocus(control);
            ui.routedEvents().dispatch(new KeyPressedEvent(control, KeyCodes.SPACE, 0, 0));
            assertEquals(1, clicks[0]);
            assertTrue(control instanceof RadioButton radio ? radio.checked() : ((ToggleControl) control).checked());
        }
    }

    @Test
    void keyboardAndClickCycleOneCheckboxStateAtATime() {
        var box = Xaml.load("<Checkbox triState='true'>Select</Checkbox>", Checkbox.class);
        assertEquals("Select", box.text());
        var ui = new DefaultUIContext();
        box.setUiContextInternal(ui);
        ui.focusManager().requestFocus(box);
        box.click();
        assertEquals(CheckboxState.CHECKED, box.state());
        ui.routedEvents().dispatch(new KeyPressedEvent(box, KeyCodes.ENTER, 0, 0));
        assertEquals(CheckboxState.INDETERMINATE, box.state());
        box.click();
        assertEquals(CheckboxState.UNCHECKED, box.state());
    }

    @Test
    void toggleBindingWorksInBothDirectionsAndCanBeRemoved() {
        for (ToggleControl toggle : List.of(new Checkbox(), new ToggleSwitch(), new ToggleButton())) {
            var signal = new BooleanSignal(false);
            try (var binding = toggle.bindChecked(signal)) {
                signal.set(true);
                assertTrue(toggle.checked());
                toggle.checked(false);
                assertFalse(signal.get());
            }
            signal.set(true);
            assertFalse(toggle.checked());
        }
    }
}
